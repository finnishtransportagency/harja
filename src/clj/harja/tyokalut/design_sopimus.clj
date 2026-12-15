(ns harja.tyokalut.design-sopimus
  "Generoi design-sopimuksen tuotokset kanonisesta tokenidatasta.
  Käyttö: lein design generoi [--tarkista] | katalogi [polku]  (ks. harja.tyokalut.design)
  `generoi` kirjoittaa vain muuttuneet tiedostot. `generoi --tarkista` ei kirjoita mitään ja päättyy
  koodiin 1, jos tuotos puuttuu tai on vanhentunut. Käyttövirheet päättyvät koodiin 2."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [harja.ui.perus.design-sopimus :as ds]
            [harja.ui.perus.tokenit :as tokenit])
  (:import (java.nio.charset StandardCharsets)
           (java.nio.file Files)))

(def ^:private less-polku "dev-resources/less/muuttujat/tokenit-generoitu.less")

(def ^:private json-hakemisto "resources/json/design-sopimus/")
(def katalogi-polku (str json-hakemisto "katalogi.json"))

(defn- escape [^String s]
  (let [sb (StringBuilder. "\"")]
    (doseq [c s]
      (case c
        \" (.append sb "\\\"")
        \\ (.append sb "\\\\")
        \newline (.append sb "\\n")
        \return (.append sb "\\r")
        \tab (.append sb "\\t")
        (if (< (int c) 32)
          (.append sb (format "\\u%04x" (int c)))
          (.append sb c))))
    (str (.append sb "\""))))

(defn json-teksti
  "Deterministinen JSON: kaksi välilyöntiä, LF ja lajitellut avaimet.
  Tukee merkkijonoja, kokonaislukuja, totuusarvoja ja nullia."
  ([x] (str (json-teksti x 0) "\n"))
  ([x taso]
   (let [sisennys (fn [n] (apply str (repeat (* 2 n) \space)))]
     (cond
       (nil? x) "null"
       (string? x) (escape x)
       (integer? x) (str x)
       (boolean? x) (str x)
       (map? x) (if (empty? x)
                  "{}"
                  (str "{\n"
                       (str/join ",\n"
                                 (for [[k v] (sort-by (comp name key) x)]
                                   (str (sisennys (inc taso)) (escape (name k)) ": " (json-teksti v (inc taso)))))
                       "\n" (sisennys taso) "}"))
       (sequential? x) (if (empty? x)
                         "[]"
                         (str "[\n"
                              (str/join ",\n" (for [v x] (str (sisennys (inc taso)) (json-teksti v (inc taso)))))
                              "\n" (sisennys taso) "]"))
       :else (throw (ex-info "JSON-tuotos ei tue tyyppiä" {:arvo x}))))))

(defn sha256 [^String sisalto]
  (let [md (java.security.MessageDigest/getInstance "SHA-256")]
    (apply str (map #(format "%02x" (bit-and % 0xff)) (.digest md (.getBytes sisalto StandardCharsets/UTF_8))))))

(defn json-tuotokset
  "{polku sisältö} katalogille."
  []
  (let [sisalto (ds/katalogi)
        tunniste (str "sha256:" (sha256 (json-teksti sisalto)))]
    {katalogi-polku (json-teksti (assoc sisalto "sisaltotunniste" tunniste))}))

(defn tuotokset
  "Palauttaa {suhteellinen-polku sisältö-merkkijono} kaikille generoiduille tiedostoille."
  []
  (when-let [virheet (seq (tokenit/validoi))]
    (throw (ex-info "Tokenidata on virheellinen" {:virheet (vec virheet)})))
  (merge {less-polku (tokenit/less-tiedosto)} (json-tuotokset)))

(defn- tavut ^bytes [^String sisalto]
  (.getBytes sisalto StandardCharsets/UTF_8))

(defn- levyn-tavut [polku]
  (let [f (io/file polku)]
    (when (.exists f)
      (Files/readAllBytes (.toPath f)))))

(defn ajantasalla? [polku sisalto]
  (some-> (levyn-tavut polku) (java.util.Arrays/equals (tavut sisalto))))

(defn vanhentuneet
  "Polut, joiden levyllä oleva sisältö ei vastaa odotettua."
  [tuotokset]
  (vec (sort (keep (fn [[polku sisalto]] (when-not (ajantasalla? polku sisalto) polku)) tuotokset))))

(defn kirjoita!
  "Kirjoittaa vain muuttuneet tuotokset. Palauttaa kirjoitettujen polkujen vektorin."
  [tuotokset]
  (vec (for [polku (vanhentuneet tuotokset)]
         (do (io/make-parents polku)
             (Files/write (.toPath (io/file polku)) (tavut (get tuotokset polku))
                          (make-array java.nio.file.OpenOption 0))
             polku))))

(defn suorita
  "Palauttaa {:koodi n :viesti merkkijono}."
  ([komento tuotokset] (suorita komento tuotokset nil))
  ([komento tuotokset polku]
   (cond
     (and polku (not= komento "export")) {:koodi 2 :viesti "Polku sallitaan vain katalogi-komennolle"}
     (= komento "export") (let [sisalto (get tuotokset katalogi-polku)]
                             (if polku
                               (do (io/make-parents polku)
                                   (Files/write (.toPath (io/file polku)) (tavut sisalto)
                                                (make-array java.nio.file.OpenOption 0))
                                   {:koodi 0 :viesti (str "Katalogi kirjoitettu: " polku)})
                               {:koodi 0 :viesti sisalto :json? true}))
     (= komento "kirjoita") {:koodi 0 :viesti (str "Kirjoitettu: " (pr-str (kirjoita! tuotokset)))}
     (= komento "tarkista") (if-let [polut (seq (vanhentuneet tuotokset))]
                              {:koodi 1
                               :viesti (str "Vanhentunut tai puuttuva tuotos: " (str/join ", " polut)
                                            "\nKorjaa komennolla: lein design generoi")}
                              {:koodi 0 :viesti "Design-sopimuksen tuotokset ovat ajantasalla."})
     :else {:koodi 2 :viesti "Tuntematon tai puuttuva alikomento. Käyttö: lein design generoi [--tarkista] | katalogi [polku]"})))

(defn -main [& [komento polku & loput]]
  (let [{:keys [koodi viesti json?]} (if (seq loput)
                                      {:koodi 2 :viesti "Liikaa argumentteja"}
                                      (try (suorita komento (tuotokset) polku)
                                           (catch Exception e {:koodi 1 :viesti (str (ex-message e) " " (ex-data e))})))]
    (binding [*out* (if (zero? koodi) *out* *err*)]
      (if json?
        (do (.write System/out (tavut viesti)) (.flush System/out))
        (println viesti)))
    (shutdown-agents)
    (System/exit koodi)))
