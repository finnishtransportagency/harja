(ns harja.ui.perus.sanasto
  "Jaettujen komponenttiasetusten nimetyt arvot ja CSS-luokat."
  (:require [clojure.string :as str]))

(def sanastot
  {:vali {:kuvaus "Komponenttien ja ryhmien välin askel (8/16/24 px)."
          :omistaja :jaettu
          :less "sanasto.less"
          :arvot #{:pieni :keski :suuri}
          :oletus :keski}
   :sivuleveys {:kuvaus "Sailion leveys: pieni, keski, suuri tai täysi."
                :omistaja :jaettu
                :less "sanasto.less"
                :arvot #{:pieni :keski :suuri :taysi}
                :oletus :suuri}
   :savy {:kuvaus "Komponentin tilan väri: ei, neutraali, info, varoitus, onnistui tai virhe."
          :omistaja :jaettu
          :less "sanasto.less"
          :arvot #{:ei :neutraali :info :varoitus :onnistui :virhe}
          :oletus :ei}
   :reuna {:kuvaus "Komponentin reunan väri: ei, neutraali, info, varoitus, onnistui tai virhe."
           :omistaja :jaettu
           :less "sanasto.less"
           :arvot #{:ei :neutraali :info :varoitus :onnistui :virhe}
           :oletus :ei}
   :kenttaleveys {:kuvaus "Kentän leveys: pieni, keski, suuri, sisältö tai täysi."
                  :omistaja :jaettu
                  :less "sanasto.less"
                  :arvot #{:pieni :keski :suuri :sisalto :taysi}
                  :oletus :taysi}
   :tekstityyli {:kuvaus "Tekstin tyyli: perus tai alaotsikko."
                 :omistaja :jaettu
                 :less "sanasto.less"
                 :arvot #{:perus :alaotsikko}
                 :oletus :perus}
   :merkkimuoto {:kuvaus "Merkin muoto: pilleri tai tunniste."
                 :omistaja :jaettu
                 :less "sanasto.less"
                 :arvot #{:pilleri :tunniste}
                 :oletus :pilleri}
   ;; Nappivariantit kääntyvät nykyisiksi nappi-luokiksi: (luokat "nappi" :nappivariantti :myonteinen).
   :nappivariantti {:kuvaus "Napin väri ja tyyli. Legacy-silta, jota ei ole vielä portattu."
                    :omistaja :legacy
                    :less "napit.less"
                    :arvot #{:ensisijainen :toissijainen :reunaton :myonteinen :kielteinen :varoitus}
                    :oletus :ensisijainen}
   :tekstintasaus {:kuvaus "Tekstin vaakatasaus: alku, keskelle tai loppu."
                   :omistaja :jaettu
                   :less "sanasto.less"
                   :arvot #{:alku :keskelle :loppu}
                   :oletus :alku}
   :paatasaus {:kuvaus "Vaakasuuntainen tasaus lasten välillä: alku, keskelle, loppu tai välein."
               :omistaja :jaettu
               :less "sanasto.less"
               :arvot #{:alku :keskelle :loppu :valiin}
               :oletus :alku}
   :ristitasaus {:kuvaus "Pystysuuntainen tasaus rivin sisällä: alku, keskelle, loppu tai venytä."
                 :omistaja :jaettu
                 :less "sanasto.less"
                 :arvot #{:alku :keskelle :loppu :venyta}
                 :oletus :keskelle}
   :otsikkoleveys {:kuvaus "Tietolistan otsikkopalstan leveys: pieni, keski tai suuri."
                   :omistaja :jaettu
                   :less "sanasto.less"
                   :arvot #{:pieni :keski :suuri}
                   :oletus :keski}
   :ruudukkojako {:kuvaus "Ruudukon sarakejako: tasainen tai suhde (esim. 2-1)."
                  :omistaja :jaettu
                  :less "sanasto.less"
                  :arvot #{:tasainen :2-1 :5-7 :7-5}
                  :oletus :tasainen}})

(defn variaatiot
  "Palauttaa sanastokartasta vakaassa järjestyksessä tarkastelun variaatio-ohjaimet."
  [sanastokartta]
  (->> sanastokartta
    (sort-by key)
    (mapv (fn [[asetus sanasto-id]]
            (let [{:keys [arvot oletus]} (get sanastot sanasto-id)]
              (assert (some? arvot) (str "Tuntematon sanasto: " sanasto-id))
              {:asetus asetus
               :sanasto sanasto-id
               :arvot (vec (sort-by name arvot))
               :oletus oletus})))))

(defn- arvo [sanasto annettu-arvo]
  (let [{:keys [arvot oletus]} (get sanastot sanasto)
        arvo (or annettu-arvo oletus)]
    (assert (some? arvot) (str "Tuntematon sanasto: " sanasto))
    (assert (contains? arvot arvo) (str "Tuntematon arvo sanastolle " sanasto ": " arvo))
    arvo))

(defn luokat
  "Palauttaa sanaston CSS-luokan. Arvon puuttuessa käytetään sanaston oletusta.

  Kolmiargumenttinen muoto säilyttää komponentin nykyisen luokkaetuliitteen."
  ([sanasto]
   (luokat sanasto nil))
  ([sanasto annettu-arvo]
   (if (map? sanasto)
     (->> sanasto
       (map (fn [[asetus sanasto-id]]
              (luokat sanasto-id (get annettu-arvo asetus))))
       (str/join " "))
     (str "ui-" (name sanasto) "-" (name (arvo sanasto annettu-arvo)))))
  ([luokka-etuliite sanasto annettu-arvo]
   (str luokka-etuliite "-" (name (arvo sanasto annettu-arvo)))))
