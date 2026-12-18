(ns harja.tyokalut.design.katalogi
  "Katalogin deterministinen EDN-vienti ja sisällön tiiviste."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [harja.ui.perus.design-sopimus :as ds])
  (:import (java.nio.charset StandardCharsets)
           (java.nio.file Files)))

(def katalogi-polku "resources/design-sopimus/katalogi.edn")

(defn edn-teksti
  "Deterministinen EDN: järjestetyt avaimet ja joukot, kaksi välilyöntiä ja LF."
  ([x] (str (edn-teksti x 0) "\n"))
  ([x taso]
   (let [sisennys (fn [n] (apply str (repeat (* 2 n) \space)))
         kokoelma (fn [alku loppu arvot]
                    (if (empty? arvot)
                      (str alku loppu)
                      (str alku "\n" (str/join "\n" (map #(str (sisennys (inc taso)) %) arvot))
                        "\n" (sisennys taso) loppu)))]
     (cond
       (or (nil? x) (string? x) (keyword? x) (boolean? x) (number? x)) (pr-str x)
       (map? x) (kokoelma "{" "}" (for [[k v] (sort-by (comp pr-str key) x)]
                                    (str (pr-str k) " " (edn-teksti v (inc taso)))))
       (set? x) (kokoelma "#{" "}" (map #(edn-teksti % (inc taso)) (sort-by pr-str x)))
       (vector? x) (kokoelma "[" "]" (map #(edn-teksti % (inc taso)) x))
       :else (throw (ex-info "EDN-tuotos ei tue tyyppiä" {:arvo x}))))))

(defn sha256 [^String sisalto]
  (let [md (java.security.MessageDigest/getInstance "SHA-256")]
    (apply str (map #(format "%02x" (bit-and % 0xff)) (.digest md (.getBytes sisalto StandardCharsets/UTF_8))))))

(defn sisaltotunniste
  "Laskee sha256-tunnisteen luetun, tunnisteettoman design-katalogin kanonisesta EDN:stä."
  [katalogi]
  (str "sha256:" (sha256 (edn-teksti katalogi))))

(defn- jarjesta-joukot [x]
  (cond
    (map? x) (into {} (map (fn [[k v]] [k (jarjesta-joukot v)]) x))
    (set? x) (mapv jarjesta-joukot (sort-by pr-str x))
    (vector? x) (mapv jarjesta-joukot x)
    :else x))

(defn edn-tuotokset
  "{polku sisältö} katalogille. Joukot viedään järjestettyinä vektoreina."
  []
  (let [sisalto (-> (ds/katalogi)
                  (update :komponentit
                    (fn [komponentit]
                      (mapv (fn [komponentti]
                              (into {} (remove (fn [[k v]]
                                                 (or (str/starts-with? (name k) "tuotanto")
                                                   (str/starts-with? (name k) "simulaattori")
                                                   (= k :tilat)
                                                   (and (not (contains? #{:asetukset :sallitutVanhemmat :slotit} k))
                                                     (or (nil? v) (and (coll? v) (empty? v))))))
                                         komponentti)))
                        (filter :designTuki komponentit))))
                  jarjesta-joukot)]
    {katalogi-polku (edn-teksti sisalto)}))

(defn suorita
  "Vie tuotosten katalogin stdoutiin tai annettuun polkuun."
  [tuotokset polku]
  (let [sisalto (get tuotokset katalogi-polku)]
    (if polku
      (do (io/make-parents polku)
        (Files/write (.toPath (io/file polku)) (.getBytes ^String sisalto StandardCharsets/UTF_8)
          (make-array java.nio.file.OpenOption 0))
        {:koodi 0 :viesti (str "Katalogi kirjoitettu: " polku)})
      {:koodi 0 :viesti sisalto :stdout? true})))
