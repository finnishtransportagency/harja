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

(def ^:private vali-jarjestys [:minimi :pieni :keskipieni :keski :suuri :erittain-suuri :valtava])
(def ^:private vali-sidonnat {:minimi :vali-minimi :pieni :vali-pieni :keskipieni :vali-keskipieni
                              :keski :vali-keski :suuri :vali-suuri
                              :erittain-suuri :vali-erittain-suuri :valtava :vali-valtava})

(def sanastot
  {:vali (asteikko
           {:kuvaus "Komponenttien ja ryhmien välin askel (4/8/12/16/24/32/48 px)."
            :omistaja :jaettu
            :less "sanasto.less"
            :kanavat #{"--ui-vali"}
            :jarjestys vali-jarjestys
            :sidonnat vali-sidonnat
            :oletus :keski})
   :sisennys (asteikko
               {:kuvaus "Komponentin sisäreunan askel (0/4/8/12/16/24/32/48 px)."
                :omistaja :jaettu
                :less "sanasto.less"
                :kanavat #{"--ui-sisennys"}
                :jarjestys (into [:ei] vali-jarjestys)
                :sidonnat vali-sidonnat
                :oletus :keski})
   :kortti-tiiviys {:kuvaus "Kortin tiiviys: normaali tai tiivis. Tiivis poistaa otsakkeen ja sisällön välisen sisennyksen."
                    :omistaja :kortti
                    :less "kortti.less"
                    :kanavat #{"--ui-kortti-sisalto-ylasisennys"}
                    :arvot #{:normaali :tiivis}
                    :oletus :normaali}
   :sailio-leveys (asteikko
                    {:kuvaus "Sailion leveys: pieni, keski, suuri tai täysi."
                     :omistaja :sailio
                     :less "sanasto.less"
                     :kanavat #{"--ui-sailio-leveys"}
                     :jarjestys [:pieni :keski :suuri :taysi]
                     :oletus :suuri})
   :savy {:kuvaus "Komponentin tilan väri: ei, neutraali, info, varoitus, onnistui tai virhe."
          :omistaja :jaettu
          :less "sanasto.less"
          :kanavat #{"--ui-pinta" "--ui-pinta-teksti"}
          :arvot (conj savyt :ei)
          :sidonnat {:neutraali {:tausta :savy-neutraali-tausta :teksti :savy-neutraali-teksti}}
          :oletus :ei}
   :reuna {:kuvaus "Komponentin reunan väri: ei, neutraali, info, varoitus, onnistui tai virhe."
           :omistaja :jaettu
           :less "sanasto.less"
           :kanavat #{"--ui-reuna-vari"}
           :arvot (conj savyt :ei)
           :oletus :ei}
   :leveys (asteikko
             {:kuvaus "Lohkon leveys vanhemman sisällä: pieni, keski, suuri, sisältö tai täysi."
              :omistaja :jaettu
              :less "sanasto.less"
              :kanavat #{"--ui-leveys"}
              :jarjestys [:pieni :keski :suuri :sisalto :taysi]
              :oletus :taysi})
   :ikoni {:kuvaus "Rendererin ratkaisema ikonitunnus nappiin, linkkiin, ikoniin ja info-laatikkoon."
           :omistaja :jaettu
           :toteutus :renderoija
           :kanavat #{}
           :arvot #{:lisaa :vahvista :peruuta :lataa :raportti :huomio}
           :oletus nil}
   :tekstityyli {:kuvaus "Tekstin tyyli: perus tai alaotsikko."
                 :omistaja :jaettu
                 :less "sanasto.less"
                 :kanavat #{"--ui-teksti-koko" "--ui-teksti-paino" "--ui-teksti-rivikorkeus"}
                 :arvot #{:perus :alaotsikko}
                 :oletus :perus}
   :tekstivari {:kuvaus "Tekstin semanttinen väri: perus, toissijainen, varoitus, onnistui tai virhe."
                :omistaja :jaettu
                :less "sanasto.less"
                :kanavat #{"--ui-teksti-vari"}
                :arvot #{:perus :toissijainen :varoitus :onnistui :virhe}
                :oletus :perus}
   :merkki-muoto {:kuvaus "Merkin muoto: pilleri tai tunniste."
                  :omistaja :merkki
                  :less "sanasto.less"
                  :kanavat #{"--ui-merkki-sisareuna" "--ui-merkki-reunasade" "--ui-merkki-tekstikoko"
                             "--ui-merkki-paino" "--ui-merkki-rivikorkeus"}
                  :arvot #{:pilleri :tunniste}
                  :oletus :pilleri}
   ;; Vanhat napit käyttävät CSS-luokkia kuten nappi-ensisijainen ilman ui-etuliitettä
   :nappivariantti {:kuvaus "Napin väri ja tyyli. Legacy-silta, jota ei ole vielä portattu."
                    :omistaja :legacy
                    :less "napit.less"
                    :kanavat #{}
                    :etuliite "nappi"
                    :arvot #{:ensisijainen :toissijainen :reunaton :myonteinen :kielteinen :varoitus}
                    :oletus :ensisijainen}
   :tekstintasaus {:kuvaus "Tekstin vaakatasaus: alku, keskelle tai loppu."
                   :omistaja :jaettu
                   :less "sanasto.less"
                   :kanavat #{"--ui-tekstintasaus"}
                   :arvot tasaukset
                   :oletus :alku}
   :paatasaus {:kuvaus "Vaakasuuntainen tasaus lasten välillä: alku, keskelle, loppu tai välein."
               :omistaja :jaettu
               :less "sanasto.less"
               :kanavat #{"--ui-paatasaus"}
               :arvot (conj tasaukset :valiin)
               :oletus :alku}
   :ristitasaus {:kuvaus "Pystysuuntainen tasaus rivin sisällä: alku, keskelle, loppu tai venytä."
                 :omistaja :jaettu
                 :less "sanasto.less"
                 :kanavat #{"--ui-ristitasaus"}
                 :arvot (conj tasaukset :venyta)
                 :oletus :keskelle}
   :tietolista-otsikkoleveys (asteikko
                               {:kuvaus "Tietolistan otsikkopalstan leveys: pieni, keski tai suuri."
                                :omistaja :tietolista
                                :less "sanasto.less"
                                :kanavat #{"--ui-tietolista-otsikkoleveys"}
                                :jarjestys [:pieni :keski :suuri]
                                :oletus :keski})
   :ruudukko-jako {:kuvaus "Ruudukon sarakejako: tasainen tai suhde (esim. 2-1). 1-4 on kapea sivupalkki ja sisältö."
                   :omistaja :ruudukko
                   :less "sanasto.less"
                   :kanavat #{"--ui-ruudukko-palstat"}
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
            (let [{:keys [arvot oletus] :as sanasto} (get sanastot sanasto-id)]
              (assert (some? arvot) (str "Tuntematon sanasto: " sanasto-id))
              (let [arvot (jarjestetyt-arvot sanasto)]
                {:asetus asetus
                 :sanasto sanasto-id
                 :arvot arvot
                 :oletus (if (contains? sanasto :oletus)
                           oletus
                           (first arvot))}))))))

(defn- arvo [sanasto annettu-arvo]
  (let [{:keys [arvot oletus] :as maaritys} (get sanastot sanasto)
        arvo (or annettu-arvo oletus)]
    (assert (some? arvot) (str "Tuntematon sanasto: " sanasto))
    (assert (contains? maaritys :oletus) (str "Sanastolta puuttuu :oletus: " sanasto))
    (assert (or (nil? arvo) (contains? arvot arvo))
      (str "Tuntematon arvo sanastolle " sanasto ": " arvo))
    arvo))

(defn luokka
  "Palauttaa CSS-luokan tai nil, jos sekä arvo että oletusarvo puuttuvat
  Esim. (luokka :vali) hakee oletusvälin sanastosta, joten sitä ei tarvitse toistaa joka komponentissa"
  ([sanasto]
   (luokka sanasto nil))
  ([sanasto annettu-arvo]
   (when-let [arvo (arvo sanasto annettu-arvo)]
     (str (etuliite sanasto) "-" (name arvo)))))

(defn luokat
  "Palauttaa useamman sanaston luokat välilyönnillä erotettuna.
  `sanastot` on kartta asetus → sanasto ja `asetukset` kartta asetus → annettu arvo."
  [sanastot asetukset]
  (->> sanastot
    (keep (fn [[asetus sanasto]]
            (luokka sanasto (get asetukset asetus))))
    (str/join " ")))

(defn nappi-luokka
  "Palauttaa napin variantin CSS-luokan."
  [variantti]
  (luokka :nappivariantti variantti))
