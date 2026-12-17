(ns harja.tyokalut.design.validoi
  "Validoi design-dokumentin EDN-tekstiä ilman tiedostojen muuttamista.
  Käyttö: lein design validoi <polku.edn|->  (ks. harja.tyokalut.design)."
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

(defn suorita
  "Validoi komentoriviargumentit ja palauttaa :koodi, :tuloste sekä tarvittaessa :virheet.
  `stdin` on funktio, joka palauttaa vakiosyötteen tekstinä; se mahdollistaa deterministiset testit."
  [argumentit stdin]
  (cond
    (or (= "ero" (first argumentit)) (not= 1 (count argumentit)))
    {:koodi 2
     :tuloste "Käyttö: lein design validoi <polku.edn|-> | ero <polku.edn|-> [vanha-katalogi.edn]"}

    :else
    (try
      (let [teksti (lue-syote (first argumentit) stdin)
            {:keys [virheet varoitukset]} (ds/tarkista teksti)
            varoitusteksti (when (seq varoitukset)
                             (str "Varoitukset:\n" (tulosta-virheet varoitukset)))]
        {:koodi (if (seq virheet) 1 0)
         :virheet virheet
         :varoitukset varoitukset
         :tuloste (str/join "\n" (remove nil?
                                   [(if (seq virheet)
                                      (tulosta-virheet virheet)
                                      "OK: design-dokumentti on kelvollinen.")
                                    varoitusteksti]))})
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
