(ns harja.tyokalut.design.validoi
  "Validoi design-dokumentin JSON-tekstiä ilman tiedostojen muuttamista.
  Käyttö: lein design validoi <polku.json|->  (ks. harja.tyokalut.design)."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [harja.ui.perus.design-sopimus :as ds])
  (:import (java.io InputStream)
           (java.nio.charset StandardCharsets)))

(defn- virhe [koodi polku viesti korjaus]
  {:koodi koodi
   :polku polku
   :vakavuus :virhe
   :viesti viesti
   :korjaus korjaus})

(defn- tarkista-koko [^bytes tavut polku]
  (when (> (alength tavut) (:tavut ds/rajat))
    (throw (ex-info (str (if (seq polku) "Tiedosto" "Vakiosyöte")
                      " ylittää kokorajan " (:tavut ds/rajat) " tavua")
             {:koodi :liian-suuri :polku polku}))))

(defn- lue-rajatusti [^InputStream virta polku]
  ;; Luetaan enintään kokoraja + 1 tavua, jotta liian iso syöte ei täytä muistia
  (let [tavut (.readNBytes virta (inc (:tavut ds/rajat)))]
    (tarkista-koko tavut polku)
    (String. tavut StandardCharsets/UTF_8)))

(defn lue-tiedosto [polku]
  (let [tiedosto (io/file polku)]
    (when-not (.isFile tiedosto)
      (throw (ex-info (str "Tiedostoa ei löytynyt: " polku)
               {:koodi :tiedosto-puuttuu :polku polku})))
    (with-open [virta (io/input-stream tiedosto)]
      (lue-rajatusti virta polku))))

(defn lue-syote [polku stdin]
  (if (= "-" polku)
    (let [syote (stdin)]
      (if (string? syote)
        (do (tarkista-koko (.getBytes ^String syote StandardCharsets/UTF_8) "")
          syote)
        (lue-rajatusti syote "")))
    (lue-tiedosto polku)))

(defn- rivi [virhe]
  (let [{:keys [koodi polku viesti korjaus]} virhe
        siisti #(str/replace (str %) #"\s+" " ")]
    (str (name koodi) " " (siisti polku) " " (siisti viesti) " Korjaus: " (siisti korjaus))))

(defn- tulosta-virheet [virheet]
  (str/join "\n" (map rivi virheet)))

(defn suorita
  "Tarkistaa JSON-syötteen ja palauttaa :koodi, :tuloste ja tarvittaessa :virheet
  `stdin` on funktio, joka palauttaa InputStreamin tai stringin"
  [argumentit stdin]
  (if (not= 1 (count argumentit))
    {:koodi 2 :tuloste "Käyttö: lein design validoi <polku.json|->"}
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
