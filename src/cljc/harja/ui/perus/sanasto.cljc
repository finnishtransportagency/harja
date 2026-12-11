(ns harja.ui.perus.sanasto
  "Jaettujen komponenttiasetusten nimetyt arvot ja CSS-luokat."
  (:require [clojure.string :as str]))

(def ^:private savyt
  "Jaettu merkitysjoukko. `:savy` ja `:reuna` lisäävät siihen arvon `:ei`."
  #{:neutraali :info :onnistui :varoitus :virhe})

(def ^:private tasaukset
  "Jaettu tasausten perusjoukko. Kukin tasaussanasto lisää siihen omat arvonsa."
  #{:alku :keskelle :loppu})

(defn- asteikko
  "Asteikkosanasto: `:jarjestys` (pienimmästä suurimpaan) määrää myös `:arvot`-joukon."
  [{:keys [jarjestys] :as sanasto}]
  (assoc sanasto :arvot (set jarjestys)))

(def sanastot
  {:vali (asteikko
           {:kuvaus "Komponenttien ja ryhmien välin askel (4/8/16/24 px)."
            :omistaja :jaettu
            :less "sanasto.less"
            :jarjestys [:minimi :pieni :keski :suuri]
            :oletus :keski})
   :sailio-leveys (asteikko
                    {:kuvaus "Sailion leveys: pieni, keski, suuri tai täysi."
                     :omistaja :sailio
                     :less "sanasto.less"
                     :jarjestys [:pieni :keski :suuri :taysi]
                     :oletus :suuri})
   :savy {:kuvaus "Komponentin tilan väri: ei, neutraali, info, varoitus, onnistui tai virhe."
          :omistaja :jaettu
          :less "sanasto.less"
          :arvot (conj savyt :ei)
          :oletus :ei}
   :reuna {:kuvaus "Komponentin reunan väri: ei, neutraali, info, varoitus, onnistui tai virhe."
           :omistaja :jaettu
           :less "sanasto.less"
           :arvot (conj savyt :ei)
           :oletus :ei}
   :leveys (asteikko
             {:kuvaus "Lohkon leveys vanhemman sisällä: pieni, keski, suuri, sisältö tai täysi."
              :omistaja :jaettu
              :less "sanasto.less"
              :jarjestys [:pieni :keski :suuri :sisalto :taysi]
              :oletus :taysi})
   :ikoni {:kuvaus "Rendererin ratkaisema ikonitunnus nappiin, linkkiin, ikoniin ja info-laatikkoon."
           :omistaja :jaettu
           :toteutus :renderoija
           :arvot #{:lisaa :vahvista :peruuta :lataa :raportti :huomio}
           :oletus nil}
   :tekstityyli {:kuvaus "Tekstin tyyli: perus tai alaotsikko."
                 :omistaja :jaettu
                 :less "sanasto.less"
                 :arvot #{:perus :alaotsikko}
                 :oletus :perus}
   :tekstivari {:kuvaus "Tekstin semanttinen väri: perus, toissijainen, varoitus, onnistui tai virhe."
                :omistaja :jaettu
                :less "sanasto.less"
                :arvot #{:perus :toissijainen :varoitus :onnistui :virhe}
                :oletus :perus}
   :merkki-muoto {:kuvaus "Merkin muoto: pilleri tai tunniste."
                  :omistaja :merkki
                  :less "sanasto.less"
                  :arvot #{:pilleri :tunniste}
                  :oletus :pilleri}
   ;; Nappivariantit kääntyvät nykyisiksi nappi-luokiksi: (luokat "nappi" :nappivariantti :myonteinen).
   :nappivariantti {:kuvaus "Napin väri ja tyyli. Legacy-silta, jota ei ole vielä portattu."
                    :omistaja :legacy
                    :less "napit.less"
                    :etuliite "nappi"
                    :arvot #{:ensisijainen :toissijainen :reunaton :myonteinen :kielteinen :varoitus}
                    :oletus :ensisijainen}
   :tekstintasaus {:kuvaus "Tekstin vaakatasaus: alku, keskelle tai loppu."
                   :omistaja :jaettu
                   :less "sanasto.less"
                   :arvot tasaukset
                   :oletus :alku}
   :paatasaus {:kuvaus "Vaakasuuntainen tasaus lasten välillä: alku, keskelle, loppu tai välein."
               :omistaja :jaettu
               :less "sanasto.less"
               :arvot (conj tasaukset :valiin)
               :oletus :alku}
   :ristitasaus {:kuvaus "Pystysuuntainen tasaus rivin sisällä: alku, keskelle, loppu tai venytä."
                 :omistaja :jaettu
                 :less "sanasto.less"
                 :arvot (conj tasaukset :venyta)
                 :oletus :keskelle}
   :tietolista-otsikkoleveys (asteikko
                               {:kuvaus "Tietolistan otsikkopalstan leveys: pieni, keski tai suuri."
                                :omistaja :tietolista
                                :less "sanasto.less"
                                :jarjestys [:pieni :keski :suuri]
                                :oletus :keski})
   :ruudukko-jako {:kuvaus "Ruudukon sarakejako: tasainen tai suhde (esim. 2-1). 1-4 on kapea sivupalkki ja sisältö."
                   :omistaja :ruudukko
                   :less "sanasto.less"
                   :arvot #{:tasainen :1-4 :2-1 :5-7 :7-5}
                   :oletus :tasainen}})

(defn toteutus
  "Sanaston toteutustapa. LESS on oletus; renderoija-sanasto ei tarvitse LESS-luokkia."
  [sanasto-id]
  (or (:toteutus (get sanastot sanasto-id)) :less))

(defn etuliite
  "Sanaston LESS-luokkien etuliite: `ui-<nimi>`, ellei sanasto määritä `:etuliite`-arvoa (legacy)."
  [sanasto-id]
  (let [{:keys [arvot etuliite]} (get sanastot sanasto-id)]
    (assert (some? arvot) (str "Tuntematon sanasto: " sanasto-id))
    (or etuliite (str "ui-" (name sanasto-id)))))

(defn arvo?
  "Kertoo, kuuluuko `arvo` sanastoon. Tuntematon sanasto on virhe."
  [sanasto-id arvo]
  (let [{:keys [arvot]} (get sanastot sanasto-id)]
    (assert (some? arvot) (str "Tuntematon sanasto: " sanasto-id))
    (contains? arvot arvo)))

(defn jarjestetyt-arvot
  "Sanaston arvot esitysjärjestyksessä: asteikko pienimmästä suurimpaan, muut aakkosjärjestyksessä."
  [{:keys [arvot jarjestys]}]
  (or jarjestys (vec (sort-by name arvot))))

(defn variaatiot
  "Palauttaa sanastokartasta vakaassa järjestyksessä tarkastelun variaatio-ohjaimet.
  Asteikkosanaston arvot ovat pienimmästä suurimpaan, muiden aakkosjärjestyksessä."
  [sanastokartta]
  (->> sanastokartta
    (sort-by key)
    (mapv (fn [[asetus sanasto-id]]
            (let [{:keys [arvot oletus] :as sanasto} (get sanastot sanasto-id)
                  arvot (jarjestetyt-arvot sanasto)]
              (assert (some? arvot) (str "Tuntematon sanasto: " sanasto-id))
              {:asetus asetus
               :sanasto sanasto-id
               :arvot arvot
               :oletus (or oletus (first arvot))})))))

(defn- arvo [sanasto annettu-arvo]
  (let [{:keys [arvot oletus]} (get sanastot sanasto)
        arvo (or annettu-arvo oletus)]
    (assert (some? arvot) (str "Tuntematon sanasto: " sanasto))
    (assert (contains? arvot arvo) (str "Tuntematon arvo sanastolle " sanasto ": " arvo))
    arvo))

(defn luokka
  "Palauttaa yhden sanaston CSS-luokan. Arvon puuttuessa käytetään sanaston oletusta."
  ([sanasto]
   (luokka sanasto nil))
  ([sanasto annettu-arvo]
   (str (etuliite sanasto) "-" (name (arvo sanasto annettu-arvo)))))

(defn luokat
  "Palauttaa useamman sanaston luokat välilyönnillä erotettuna.
  `sanastot` on kartta asetus → sanasto ja `asetukset` kartta asetus → annettu arvo."
  [sanastot asetukset]
  (->> sanastot
    (map (fn [[asetus sanasto]]
           (luokka sanasto (get asetukset asetus))))
    (str/join " ")))

(defn nappi-luokka
  "Palauttaa napin variantin CSS-luokan."
  [variantti]
  (str "nappi-" (name (arvo :nappivariantti variantti))))
