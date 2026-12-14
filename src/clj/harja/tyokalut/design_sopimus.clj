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
(def skeema-polku (str json-hakemisto "design-dokumentti.schema.json"))
(def katalogin-skeema-polku (str json-hakemisto "katalogi.schema.json"))
(def julkaistut-polku (str json-hakemisto "julkaistut.edn"))

(def ^:private json-skeema "https://json-schema.org/draft/2020-12/schema")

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

(defn- id-uri [versio nimi] (str "urn:harja:design-sopimus:" versio ":" nimi))

(defn- asetuksen-skeema [maaritys]
  (if (= "sanasto" (get maaritys "tyyppi"))
    (sorted-map "type" "string" "enum" (get maaritys "arvot"))
    (sorted-map "type" "string" "pattern" (get maaritys "kuvio"))))

(defn design-dokumentin-skeema
  "JSON Schema 2020-12 design-dokumentille. Komponenttierottelu `if`/`then` + `const`."
  [katalogi]
  (let [versio (get katalogi "julkaisuversio")
        komponentit (get katalogi "komponentit")]
    (sorted-map
      "$schema" json-skeema
      "$id" (id-uri versio "design-dokumentti")
      "title" "Harjan design-dokumentti"
      "type" "object"
      "additionalProperties" false
      "required" ["formaattiversio" "julkaisuversio" "puu"]
      "properties" (sorted-map
                     "formaattiversio" (sorted-map "const" (get katalogi "formaattiversio"))
                     "julkaisuversio" (sorted-map "const" versio)
                     "puu" (sorted-map "type" "array" "items" (sorted-map "$ref" "#/$defs/solmu")))
      "$defs"
      (into (sorted-map
              "solmu" (sorted-map
                        "type" "object"
                        "additionalProperties" false
                        "required" ["komponentti"]
                        "properties" (sorted-map
                                       "komponentti" (sorted-map "type" "string"
                                                                 "enum" (mapv #(get % "id") komponentit))
                                       "asetukset" (sorted-map "type" "object")
                                       "lapset" (sorted-map "type" "array" "items" (sorted-map "$ref" "#/$defs/solmu")))
                        "allOf" (vec (for [k komponentit]
                                       (sorted-map
                                         "if" (sorted-map "properties" (sorted-map "komponentti" (sorted-map "const" (get k "id")))
                                                          "required" ["komponentti"])
                                         "then" (sorted-map "properties"
                                                            (sorted-map "asetukset"
                                                                        (sorted-map "$ref" (str "#/$defs/asetukset-" (get k "id"))))))))))
            (for [k komponentit]
              [(str "asetukset-" (get k "id"))
               (sorted-map "type" "object"
                           "additionalProperties" false
                           "properties" (into (sorted-map)
                                              (for [[nimi m] (get k "asetukset")]
                                                [nimi (asetuksen-skeema m)])))])))))

(defn katalogin-skeema
  "JSON Schema 2020-12 julkaistulle katalogille."
  [katalogi]
  (let [versio (get katalogi "julkaisuversio")
        merkkijono (sorted-map "type" "string")
        merkkijonot (sorted-map "type" "array" "items" merkkijono)]
    (sorted-map
      "$schema" json-skeema
      "$id" (id-uri versio "katalogi")
      "title" "Harjan design-sopimuksen katalogi"
      "type" "object"
      "additionalProperties" false
      "required" ["formaattiversio" "julkaisuversio" "tokenit" "sanastot" "komponentit"]
      "properties"
      (sorted-map
        "formaattiversio" (sorted-map "const" (get katalogi "formaattiversio"))
        "julkaisuversio" (sorted-map "const" versio)
        "tokenit" (sorted-map "type" "object"
                              "additionalProperties" (sorted-map "$ref" "#/$defs/token"))
        "sanastot" (sorted-map "type" "object"
                               "additionalProperties" (sorted-map "$ref" "#/$defs/sanasto"))
        "komponentit" (sorted-map "type" "array" "items" (sorted-map "$ref" "#/$defs/komponentti")))
      "$defs"
      (sorted-map
        "token" (sorted-map
                  "type" "object"
                  "required" ["tyyppi"]
                  "properties" (sorted-map "tyyppi" (sorted-map "enum" ["mitta" "vari"])
                                           "arvo" merkkijono
                                           "yksikko" merkkijono
                                           "viittaus" merkkijono)
                  "additionalProperties" false
                  "oneOf" [(sorted-map "required" ["arvo"]) (sorted-map "required" ["viittaus"])])
        "sanasto" (sorted-map
                    "type" "object"
                    "required" ["arvot" "oletus"]
                    "additionalProperties" false
                    "properties" (sorted-map "arvot" merkkijonot "oletus" merkkijono
                                             "sidonnat" (sorted-map "type" "object")))
        "komponentti" (sorted-map
                        "type" "object"
                        "required" ["id" "sallitutVanhemmat" "asetukset"]
                        "additionalProperties" false
                        "properties" (sorted-map "id" merkkijono
                                                 "sallitutVanhemmat" merkkijonot
                                                 "asetukset" (sorted-map "type" "object")))))))

(defn sha256 [^String sisalto]
  (let [md (java.security.MessageDigest/getInstance "SHA-256")]
    (apply str (map #(format "%02x" (bit-and % 0xff)) (.digest md (.getBytes sisalto StandardCharsets/UTF_8))))))

(defn json-tuotokset
  "{polku sisältö} katalogille ja skeemoille."
  []
  (let [k (ds/katalogi)]
    {katalogi-polku (json-teksti k)
     skeema-polku (json-teksti (design-dokumentin-skeema k))
     katalogin-skeema-polku (json-teksti (katalogin-skeema k))}))

(defn lukitusvirheet
  "Versiolukitus (R4): julkaistun version tuotosten tiivisteiden pitää täsmätä julkaistut.edn:ään."
  [julkaistut tuotokset]
  (ds/lukituksen-virheet julkaistut tokenit/julkaisuversio
                         {:katalogi (sha256 (get tuotokset katalogi-polku))
                          :skeema (sha256 (get tuotokset skeema-polku))}))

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
