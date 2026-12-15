(ns harja.tyokalut.design-dokumentti
  "Validoi design-dokumentin JSON-tekstiä ilman tiedostojen muuttamista.
  Käyttö: lein design validoi <polku.json|->  (ks. harja.tyokalut.design)."
  (:require [cheshire.core :as json]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [harja.tyokalut.design-sopimus :as vienti]
            [harja.tyokalut.design-sopimusero :as ero]
            [harja.ui.perus.design-sopimus :as ds])
  (:import (java.nio.charset StandardCharsets)
           (java.nio.file Files)))

(defn- virhe [koodi polku viesti korjaus]
  {:koodi koodi
   :polku polku
   :vakavuus :virhe
   :viesti viesti
   :korjaus korjaus})

(defn- lue-tiedosto [polku]
  (let [tiedosto (io/file polku)]
    (when-not (.isFile tiedosto)
      (throw (ex-info (str "Tiedostoa ei löytynyt: " polku)
               {:koodi :tiedosto-puuttuu :polku polku})))
    (when (> (Files/size (.toPath tiedosto)) (:tavut ds/rajat))
      (throw (ex-info (str "Tiedosto ylittää kokorajan " (:tavut ds/rajat) " tavua")
               {:koodi :liian-suuri :polku polku})))
    (let [tavut (Files/readAllBytes (.toPath tiedosto))]
      (when (> (alength tavut) (:tavut ds/rajat))
        (throw (ex-info (str "Tiedosto ylittää kokorajan " (:tavut ds/rajat) " tavua")
                 {:koodi :liian-suuri :polku polku})))
      (String. tavut StandardCharsets/UTF_8))))

(defn- lue-syote [polku stdin]
  (if (= "-" polku)
    (let [teksti (stdin)]
      (when (> (alength (.getBytes ^String teksti StandardCharsets/UTF_8)) (:tavut ds/rajat))
        (throw (ex-info (str "Vakiosyöte ylittää kokorajan " (:tavut ds/rajat) " tavua")
                 {:koodi :liian-suuri :polku ""})))
      teksti)
    (lue-tiedosto polku)))

(defn- rivi [virhe]
  (let [{:keys [koodi polku viesti korjaus]} virhe
        siisti #(str/replace (str %) #"\s+" " ")]
    (str (name koodi) " " (siisti polku) " " (siisti viesti) " Korjaus: " (siisti korjaus))))

(defn- tulosta-virheet [virheet]
  (str/join "\n" (map rivi virheet)))

(defn- tunnuslista? [x]
  (and (vector? x) (every? string? x) (= (count x) (count (set x)))))

(defn- asetus? [x]
  (and (map? x) (string? (get x "tyyppi"))
    (or (not (contains? x "arvot")) (tunnuslista? (get x "arvot")))
    (or (not (contains? x "sanasto")) (string? (get x "sanasto")))
    (or (not (contains? x "oletus")) (nil? (get x "oletus")) (string? (get x "oletus")))))

(defn- sanasto? [x]
  (and (map? x) (tunnuslista? (get x "arvot"))
    (string? (get x "oletus"))
    (or (not (contains? x "sidonnat"))
      (and (map? (get x "sidonnat"))
        (every? #(or (string? %) (and (map? %) (every? string? (vals %))))
          (vals (get x "sidonnat")))))))

(defn- turvallinen-katalogi [teksti]
  (let [tehdas (doto (com.fasterxml.jackson.core.JsonFactory.)
                 (.enable com.fasterxml.jackson.core.JsonParser$Feature/STRICT_DUPLICATE_DETECTION))]
    (with-open [parseri (.createParser tehdas ^String teksti)]
      (loop [syvyys 0]
        (when-let [token (.nextToken parseri)]
          (let [uusi (+ syvyys (cond (.isStructStart token) 1 (.isStructEnd token) -1 :else 0))]
            (when (> uusi (:syvyys ds/rajat))
              (throw (ex-info "Katalogi ylittää syvyysrajan." {})))
            (recur uusi)))))
    (let [arvot (doall (json/parsed-seq (java.io.StringReader. teksti) false))
          k (first arvot)
          komponentit (get k "komponentit")]
      (when-not (and (= 1 (count arvot)) (map? k)
                  (= (get (ds/katalogi) "formaattiversio") (get k "formaattiversio"))
                  (map? (get k "tokenit")) (map? (get k "sanastot"))
                  (vector? komponentit)
                  (every? #(and (map? %) (string? (get % "id"))
                             (map? (get % "asetukset"))
                             (every? asetus? (vals (get % "asetukset")))
                             (tunnuslista? (get % "sallitutVanhemmat"))) komponentit)
                  (= (count komponentit) (count (set (map #(get % "id") komponentit))))
                  (every? #(and (map? %) (string? (get % "tyyppi"))
                             (or (string? (get % "arvo")) (string? (get % "viittaus"))))
                    (vals (get k "tokenit")))
                  (every? sanasto? (vals (get k "sanastot"))))
        (throw (ex-info "Vertailukatalogi ei ole tuetun muotoinen." {})))
      k)))

(defn- json-yhteensopiva [x]
  (cond
    (keyword? x) (name x)
    (map? x) (into {} (map (fn [[k v]] [(name k) (json-yhteensopiva v)]) x))
    (sequential? x) (mapv json-yhteensopiva x)
    :else x))

(defn- eroraportti [argumentit stdin]
  (let [[_ polku vanha-polku] argumentit
        teksti (lue-syote polku stdin)
        virheet (:virheet (ds/tarkista teksti))
        nykyinen (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku))
        vanha (when (and vanha-polku (.isFile (io/file vanha-polku)))
                (turvallinen-katalogi (lue-tiedosto vanha-polku)))
        este? (some #{:liian-iso :liian-syva :json-syntaksi :duplikaattiavain
                      :liian-monta-solmua :tuntematon-formaattiversio} (map :koodi virheet))
        dokumentti (when-not este? (json/parse-string teksti))
        tunniste (get dokumentti "sisaltotunniste")
        vanha-tunniste (get vanha "sisaltotunniste")
        laskettu (when vanha-tunniste
                   (str "sha256:" (vienti/sha256 (vienti/json-teksti (dissoc vanha "sisaltotunniste")))))
        vaaran-katalogin-tunniste? (and vanha-tunniste (not= vanha-tunniste laskettu))
        vaaran-dokumentin-tunniste? (and (string? tunniste) (string? vanha-tunniste)
                                      (not= tunniste vanha-tunniste))
        raportti {"vertailupohja" (if vanha "annettu" "puuttuu")
                  "sisaltotunniste" (when dokumentti
                                      {"tila" (cond (nil? tunniste) "puuttuu"
                                                (not (string? tunniste)) "virheellinen"
                                                (= tunniste (get nykyinen "sisaltotunniste")) "sama"
                                                :else "poikkeaa")
                                       "vanha" (when (string? tunniste) tunniste)
                                       "nykyinen" (get nykyinen "sisaltotunniste")})
                  "erot" (if vanha (ero/vertaile vanha nykyinen) [])
                  "vertailurajoitteet" (cond-> (if vanha (ero/vertailurajoitteet vanha nykyinen) [])
                                         (and vanha-polku (not vanha))
                                         (conj {"koodi" "vertailupohja-puuttuu"
                                                "ohje" "Tarkista vanhan katalogin tiedostopolku."})
                                         vaaran-katalogin-tunniste?
                                         (conj {"koodi" "vertailupohjan-sisalto-poikkeaa"
                                                "ohje" "Vertailupohjan tunniste ei vastaa sen sisältöä."})
                                         vaaran-dokumentin-tunniste?
                                         (conj {"koodi" "vertailupohjan-tunniste-poikkeaa"
                                                "ohje" "Vertailupohja ei vastaa dokumentin tunnistetta."})
                                         (and vanha dokumentti (or (nil? tunniste) (nil? vanha-tunniste)))
                                         (conj {"koodi" "vertailupohjan-yhteys-varmistamaton"
                                                "ohje" "Varmista, että katalogi kuuluu dokumenttiin."}))
                  "havainnot" (into (mapv (fn [v]
                                            (cond-> (assoc (json-yhteensopiva v) "odotus" (:korjaus v))
                                              (= :tuntematon-formaattiversio (:koodi v))
                                              (assoc "korjaus" "Älä vaihda vain versionumeroa; selvitä formaatin muunnos ennen validointia.")))
                                      virheet)
                                (if (and vanha dokumentti (not vaaran-katalogin-tunniste?)
                                      (not vaaran-dokumentin-tunniste?))
                                  (ero/dokumentin-vaikutukset vanha nykyinen dokumentti) []))}]
    {:koodi (if (seq virheet) 1 0) :json? true :tuloste (vienti/json-teksti raportti)}))

(defn suorita
  "Validoi komentoriviargumentit ja palauttaa :koodi, :tuloste sekä tarvittaessa :virheet.
  `stdin` on funktio, joka palauttaa vakiosyötteen tekstinä; se mahdollistaa deterministiset testit."
  [argumentit stdin]
  (cond
    (and (= "ero" (first argumentit)) (<= 2 (count argumentit) 3))
    (try
      (eroraportti argumentit stdin)
      (catch clojure.lang.ExceptionInfo e
        (if (= :liian-suuri (:koodi (ex-data e)))
          {:koodi 1 :json? true
           :tuloste (vienti/json-teksti {"havainnot" [{"koodi" "liian-suuri" "polku" ""
                                                       "odotus" (str "Enintään " (:tavut ds/rajat) " tavua")
                                                       "korjaus" "Pienennä syötettä."}]})}
          {:koodi 2 :json? true
           :tuloste (vienti/json-teksti {"virhe" (ex-message e)
                                         "ohje" "Tarkista tiedostot ja vertailukatalogin formaatti."})}))
      (catch Exception e
        {:koodi 2 :json? true
         :tuloste (vienti/json-teksti {"virhe" "Syötettä tai vertailukatalogia ei voitu lukea."
                                       "ohje" "Tarkista tiedostot, JSON ja vertailukatalogin formaatti."})}))

    (or (= "ero" (first argumentit)) (not= 1 (count argumentit)))
    {:koodi 2
     :tuloste "Käyttö: lein design validoi <polku.json|-> | ero <polku.json|-> [vanha-katalogi.json]"}

    :else
    (try
      (let [teksti (lue-syote (first argumentit) stdin)
            {:keys [virheet]} (ds/tarkista teksti)]
        (if (seq virheet)
          {:koodi 1 :virheet virheet :tuloste (tulosta-virheet virheet)}
          {:koodi 0 :virheet [] :tuloste "OK: design-dokumentti on kelvollinen."}))
      (catch clojure.lang.ExceptionInfo e
        (let [{:keys [koodi polku]} (ex-data e)
              v (virhe (or koodi :tiedosto) (or polku "") (ex-message e)
                  (if (= :liian-suuri koodi)
                    "Pienennä dokumenttia."
                    "Tarkista tiedostopolku ja käyttöoikeudet."))]
          {:koodi (if (= :liian-suuri koodi) 1 2) :virheet [v] :tuloste (rivi v)}))
      (catch Exception e
        (let [v (virhe :tiedosto "" (or (ex-message e) "Syötettä ei voitu lukea.")
                  "Tarkista syöte ja tiedostopolku.")]
          {:koodi 2 :virheet [v] :tuloste (rivi v)})))))

(defn -main [& argumentit]
  (let [{:keys [koodi tuloste json?]} (suorita argumentit #(slurp *in*))]
    (binding [*out* (if (or json? (zero? koodi)) *out* *err*)]
      (print tuloste)
      (when-not json? (println))
      (flush))
    (shutdown-agents)
    (System/exit koodi)))
