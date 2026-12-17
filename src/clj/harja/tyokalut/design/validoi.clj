(ns harja.tyokalut.design.validoi
  "Validoi design-dokumentin EDN-tekstiä ilman tiedostojen muuttamista.
  Käyttö: lein design validoi [--esimerkki] <polku.edn|->  (ks. harja.tyokalut.design)."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [harja.ui.perus.design-sopimus :as ds])
  (:import (java.nio.charset StandardCharsets)
           (java.nio.file Files)))

(defn- virhe [koodi polku viesti korjaus]
  {:koodi koodi
   :polku polku
   :vakavuus :virhe
   :viesti viesti
   :korjaus korjaus})

(defn lue-tiedosto [polku]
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

(defn lue-syote [polku stdin]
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

(def ^:private esimerkin-pakolliset-avaimet #{:id :nimi :kuvaus :puu})
(def ^:private esimerkin-avaimet (conj esimerkin-pakolliset-avaimet :pilottisivu))

(defn- esimerkkisivu? [arvo]
  (and (map? arvo)
    (every? #(contains? arvo %) esimerkin-pakolliset-avaimet)
    (every? esimerkin-avaimet (keys arvo))))

(defn- mahdollinen-esimerkkisivu? [arvo]
  (and (map? arvo) (contains? arvo :puu)
    (some #(contains? arvo %) [:id :nimi :kuvaus])
    (every? esimerkin-avaimet (keys arvo))))

(defn suorita
  "Validoi komentoriviargumentit ja palauttaa :koodi, :tuloste sekä tarvittaessa :virheet.
  `stdin` on funktio, joka palauttaa vakiosyötteen tekstinä; se mahdollistaa deterministiset testit."
  [argumentit stdin]
  (let [esimerkki? (and (= 2 (count argumentit)) (= "--esimerkki" (first argumentit)))]
    (cond
      (or (= "ero" (first argumentit)) (not (or (= 1 (count argumentit)) esimerkki?)))
      {:koodi 2
       :tuloste "Käyttö: lein design validoi [--esimerkki] <polku.edn|->"}

      :else
      (try
        (let [teksti (lue-syote (if esimerkki? (second argumentit) (first argumentit)) stdin)
              luettu (ds/lue-edn teksti)
              sivu (:arvo luettu)
              vaaran-muotoinen? (and esimerkki? (empty? (:virheet luettu)) (not (esimerkkisivu? sivu)))
              dokumentti (if (and esimerkki? (esimerkkisivu? sivu))
                           (pr-str {:formaattiversio (:formaattiversio (ds/katalogi)) :puu (:puu sivu)})
                           teksti)
              {:keys [virheet varoitukset]} (if (and esimerkki? (seq (:virheet luettu)))
                                              luettu
                                              (ds/tarkista dokumentti))
              vihje (when (and (not esimerkki?) (mahdollinen-esimerkkisivu? sivu))
                      "Onko tämä esimerkkisivu? Käytä --esimerkki.")
              varoitusteksti (when (seq varoitukset)
                               (str "Varoitukset:\n" (tulosta-virheet varoitukset)))]
          (if vaaran-muotoinen?
            {:koodi 2 :tuloste "Esimerkkisivulla on oltava :id, :nimi, :kuvaus ja :puu; valinnainen avain on :pilottisivu."}
            {:koodi (if (seq virheet) 1 0)
             :virheet virheet
             :varoitukset varoitukset
             :tuloste (str/join "\n" (remove nil?
                                       [(if (seq virheet)
                                          (tulosta-virheet virheet)
                                          "OK: design-dokumentti on kelvollinen.")
                                        vihje varoitusteksti]))}))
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
            {:koodi 2 :virheet [v] :tuloste (rivi v)}))))))

(defn -main [& argumentit]
  (let [{:keys [koodi tuloste json?]} (suorita argumentit #(slurp *in*))]
    (binding [*out* (if (or json? (zero? koodi)) *out* *err*)]
      (print tuloste)
      (when-not json? (println))
      (flush))
    (shutdown-agents)
    (System/exit koodi)))
