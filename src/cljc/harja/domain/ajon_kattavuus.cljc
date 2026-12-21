(ns harja.domain.ajon-kattavuus
  "Ajotyypistä riippumaton kattavuuden muoto: ryhmä (esim. urakka), jonka työyksiköistä
  odotetaan tulos. `vanhentunut` on tallennettujen, mutta ajantasaisuudeltaan vanhentuneiden määrä."
  (:require [clojure.spec.alpha :as s]))

(s/def ::ryhma-id pos-int?)
(s/def ::ryhma-nimi string?)
(s/def ::odotettu nat-int?)
(s/def ::tallennettu nat-int?)
(s/def ::vanhentunut nat-int?)

(s/def ::rivi
  (s/and
    (s/keys :req-un [::ryhma-id ::ryhma-nimi ::odotettu ::tallennettu ::vanhentunut])
    (fn [{:keys [odotettu tallennettu vanhentunut]}]
      (and (<= tallennettu odotettu)
        (<= vanhentunut tallennettu)))))

(s/def ::rivit (s/coll-of ::rivi))

(defn jaljella
  "Ajamatta olevat työyksiköt: puuttuvat sekä vanhentuneet."
  [{:keys [odotettu tallennettu vanhentunut]}]
  (+ (- odotettu tallennettu) vanhentunut))

(defn yhteenveto
  [rivit]
  (let [summaa (fn [avain] (reduce + 0 (map avain rivit)))]
    {:odotettu (summaa :odotettu)
     :tallennettu (summaa :tallennettu)
     :vanhentunut (summaa :vanhentunut)
     :jaljella (reduce + 0 (map jaljella rivit))}))
