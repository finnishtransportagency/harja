(ns harja.tyokalut.design-sopimus
  "Generoi design-sopimuksen tuotokset kanonisesta tokenidatasta.
  Käyttö: lein design-sopimus kirjoita | tarkista
  `kirjoita` kirjoittaa vain muuttuneet tiedostot. `tarkista` ei kirjoita mitään ja päättyy
  koodiin 1, jos tuotos puuttuu tai on vanhentunut."
  (:require [clojure.edn]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [harja.ui.perus.design-sopimus :as ds]
            [harja.ui.perus.tokenit :as tokenit])
  (:import (java.nio.charset StandardCharsets)
           (java.nio.file Files)))

(def ^:private less-polku "dev-resources/less/muuttujat/tokenit-generoitu.less")

(def ^:private json-hakemisto "resources/json/design-sopimus/")
(def katalogi-polku (str json-hakemisto "katalogi.json"))
(def julkaistut-polku (str json-hakemisto "julkaistut.edn"))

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
  "Deterministinen JSON: kaksi välilyöntiä, LF, avaimet annetussa järjestyksessä (käytä sorted-map),
  vain merkkijonoja, kokonaislukuja ja totuusarvoja. Ei riipu lokaalista eikä rivinvaihtoasetuksesta."
  ([x] (str (json-teksti x 0) "\n"))
  ([x taso]
   (let [sisennys (fn [n] (apply str (repeat (* 2 n) \space)))]
     (cond
       (string? x) (escape x)
       (integer? x) (str x)
       (boolean? x) (str x)
       (map? x) (if (empty? x)
                  "{}"
                  (str "{\n"
                       (str/join ",\n"
                                 (for [[k v] x]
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
  {katalogi-polku (json-teksti (ds/katalogi))})

(defn lukitusvirheet
  "Versiolukitus (R4): julkaistun version tuotosten tiivisteiden pitää täsmätä julkaistut.edn:ään."
  [julkaistut tuotokset]
  (ds/lukituksen-virheet julkaistut tokenit/julkaisuversio
                         {:katalogi (sha256 (get tuotokset katalogi-polku))}))

(defn- julkaistut []
  (let [f (io/file julkaistut-polku)]
    (if (.exists f) (clojure.edn/read-string (slurp f)) {})))

(defn tuotokset
  "Palauttaa {suhteellinen-polku sisältö-merkkijono} kaikille generoiduille tiedostoille."
  []
  (when-let [virheet (seq (tokenit/validoi))]
    (throw (ex-info "Tokenidata on virheellinen" {:virheet (vec virheet)})))
  (let [tuotokset (merge {less-polku (tokenit/less-tiedosto)} (json-tuotokset))]
    (when-let [virheet (seq (lukitusvirheet (julkaistut) tuotokset))]
      (throw (ex-info "Julkaisulukitus" {:virheet (vec virheet)})))
    tuotokset))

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
  [komento tuotokset]
  (case komento
    "kirjoita" {:koodi 0 :viesti (str "Kirjoitettu: " (pr-str (kirjoita! tuotokset)))}
    "tarkista" (if-let [polut (seq (vanhentuneet tuotokset))]
                 {:koodi 1
                  :viesti (str "Vanhentunut tai puuttuva tuotos: " (clojure.string/join ", " polut)
                               "\nKorjaa komennolla: lein design-sopimus kirjoita")}
                 {:koodi 0 :viesti "Design-sopimuksen tuotokset ovat ajantasalla."})
    {:koodi 1 :viesti "Anna alikomento: kirjoita tai tarkista"}))

(defn -main [& [komento & loput]]
  (let [{:keys [koodi viesti]} (if (seq loput)
                                 {:koodi 1 :viesti "Liikaa argumentteja"}
                                 (try (suorita komento (tuotokset))
                                      (catch Exception e {:koodi 1 :viesti (str (ex-message e) " " (ex-data e))})))]
    (binding [*out* (if (zero? koodi) *out* *err*)]
      (println viesti))
    (shutdown-agents)
    (System/exit koodi)))
