(ns harja.tyokalut.design.katalogi
  "Katalogin deterministinen JSON-vienti ja sisällön tiiviste."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [harja.ui.perus.design-sopimus :as ds])
  (:import (java.nio.charset StandardCharsets)
           (java.nio.file Files)))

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

(defn suorita
  "Vie tuotosten katalogin stdoutiin tai annettuun polkuun."
  [tuotokset polku]
  (let [sisalto (get tuotokset katalogi-polku)]
    (if polku
      (do (io/make-parents polku)
          (Files/write (.toPath (io/file polku)) (.getBytes ^String sisalto StandardCharsets/UTF_8)
            (make-array java.nio.file.OpenOption 0))
          {:koodi 0 :viesti (str "Katalogi kirjoitettu: " polku)})
      {:koodi 0 :viesti sisalto :json? true})))
