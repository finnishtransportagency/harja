(ns harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.sanastot
  "Sanastojen koontinäkymä komponenttien tarkastelusivulla."
  (:require [clojure.string :as str]
            [reagent.core :as r]
            [harja.ui.kentat :as kentat]
            [harja.ui.napit :as napit]
            [harja.ui.perus :as ui]
            [harja.ui.yleiset :as yleiset]
            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.ui.perus.sanasto :as sanasto]))

(defn- nimeksi [avain]
  (if (some? avain)
    (name avain)
    ""))

(defn- nimi [avain]
  (-> avain nimeksi (str/replace "-" " ")))

(defn- komponentit-kayttavat [sanasto-id]
  (->> (filter #(some #{sanasto-id} (vals (:sanastot %)))
         rekisteri/komponentit)
    (sort-by :nimi)))

(defn- arvo-merkki [sanasto-id arvo]
  [ui/merkki {:id (str "ui-sanasto-arvo-" (nimeksi sanasto-id) "-" (nimeksi arvo))
              :teksti (str ":" (nimeksi arvo))
              :savy :neutraali
              :muoto :tunniste}])

(defn- oletus-teksti [oletus]
  (if (some? oletus)
    (str ":" (nimeksi oletus))
    "Ei oletusta"))

(def ^:private omistaja-tekstit
  {:jaettu "Jaettu"
   :komponentti "Komponentti"
   :legacy "Legacy"})

(defn- omistaja-arvo [sanasto-id omistaja]
  [:span {:data-cy (str "ui-sanasto-omistaja-" (nimeksi sanasto-id))}
   (get omistaja-tekstit omistaja (nimeksi omistaja))])

(defn- less-arvo [sanasto-id less]
  [:span {:data-cy (str "ui-sanasto-less-" (nimeksi sanasto-id))}
   less])

(defn- sanasto-kortti [sanasto-id {:keys [arvot oletus kuvaus omistaja less] :as sanasto} avaa-komponentti!]
  (let [komponentit (komponentit-kayttavat sanasto-id)
        id (str "ui-sanasto-" (nimeksi sanasto-id))]
    [ui/kortti {:id id
                :otsikko (nimi sanasto-id)
                :otsikkotaso 5
                :kuvaus kuvaus
                :merkki {:teksti (str (count komponentit) " komponenttia")
                         :savy (if (seq komponentit) :onnistui :varoitus)}
                :data-cy id}
     [ui/pino {:vali :pieni}
      [ui/tekstirooli {:teksti "Oletusarvo ja sallitut arvot"
                       :tyyli :alaotsikko}]
      [ui/tietolista {:rivit [{:otsikko "Omistaja" :arvo [omistaja-arvo sanasto-id omistaja]}
                              {:otsikko "LESS" :arvo [less-arvo sanasto-id less]}
                              {:otsikko "Oletus" :arvo [:code (oletus-teksti oletus)]}
                              {:otsikko "Arvoja" :arvo (count arvot)}]
                      :tiivis? true
                      :data-cy (str id "-tiedot")}]
      [ui/vaaka {:vali :pieni
                 :rivita? true
                 :data-cy (str id "-arvot")}
       (for [arvo (sanasto/jarjestetyt-arvot sanasto)]
         ^{:key arvo}
         [arvo-merkki sanasto-id arvo])]
      [ui/pino {:vali :pieni
                :data-cy (str id "-komponentit")}
       [ui/tekstirooli {:teksti "Käyttävät komponentit"
                        :tyyli :alaotsikko}]
       (if (seq komponentit)
         (into [ui/pino {:vali :pieni}]
           (for [{:keys [id nimi]} komponentit]
             ^{:key id}
             [yleiset/linkki nimi #(avaa-komponentti! id) {:block? true}]))
         [ui/tekstirooli {:teksti "Sanastoa ei ole merkitty komponenttirekisteriin."}])]]]))

(defn- osumat [haku]
  ;; Haku "sävy" löytää :savy ja "ruudukko jako" löytää :ruudukko-jako
  (let [haku (-> haku str/trim str/lower-case
               (str/replace "ä" "a")
               (str/replace "ö" "o")
               (str/replace "-" " "))]
    (filter #(str/includes? (nimi %) haku)
      (keys sanasto/sanastot))))

(defn- omistaja-ryhma [omistaja]
  (cond
    (= :jaettu omistaja) :yleiset
    (= :legacy omistaja) :legacy
    :else :komponentin-omat))

(defn- ryhmitellyt-sanastot [sanasto-idt]
  (->> sanasto-idt
    (group-by #(omistaja-ryhma (get-in sanasto/sanastot [% :omistaja])))
    (sort-by (fn [[ryhma _]]
               ({:yleiset 0
                 :komponentin-omat 1
                 :legacy 2}
                ryhma)))
    (map (fn [[ryhma sanasto-idt]] [ryhma (sort-by name sanasto-idt)]))))

(defn- ryhma-otsikko [ryhma]
  (case ryhma
    :yleiset "Yleiset"
    :legacy "Legacy"
    :komponentin-omat "Komponentin omat"))

(def ^:private sanastojen-kategoriat
  {:vali :asettelu
   :paatasaus :asettelu
   :ristitasaus :asettelu
   :ruudukko-jako :asettelu
   :sailio-leveys :mitat
   :leveys :mitat
   :tietolista-otsikkoleveys :mitat
   :savy :varit
   :reuna :varit
   :tekstivari :varit
   :tekstityyli :teksti
   :tekstintasaus :teksti
   :merkki-muoto :muoto
   :nappivariantti :muoto})

(def ^:private kategoriat
  [[:asettelu "Asettelu ja välistys"]
   [:mitat "Mitat ja leveydet"]
   [:varit "Värit ja tilat"]
   [:teksti "Teksti"]
   [:muoto "Muoto ja variantit"]
   [:muut "Muut"]])

(defn- sanastoryhma [ryhma sanasto-idt avaa-komponentti!]
  (let [ankkuri (str "ui-sanastot-osio-" (name ryhma))
        tunnetut-kategoriat (set (map first kategoriat))
        sanastot-kategorioittain (group-by (fn [sanasto-id]
                                             (let [kategoria (get sanastojen-kategoriat sanasto-id)]
                                               (if (contains? tunnetut-kategoriat kategoria)
                                                 kategoria
                                                 :muut)))
                                   sanasto-idt)]
    [ui/osio {:id ankkuri
              :otsikko (ryhma-otsikko ryhma)
              :otsikkotaso 3
              :data-cy ankkuri}
     (into [ui/pino {:vali :suuri
                     :data-cy (str ankkuri "-kortit")}]
       (for [[kategoria otsikko] kategoriat
             :let [sanastot (get sanastot-kategorioittain kategoria)]
             :when (seq sanastot)
             :let [kategoria-ankkuri (str ankkuri "-" (name kategoria))]]
         ^{:key kategoria}
         [ui/osio {:id kategoria-ankkuri
                   :otsikko otsikko
                   :otsikkotaso 4
                   :data-cy kategoria-ankkuri}
          [ui/ruudukko {:jako :tasainen
                        :vali :keski}
           (for [sanasto-id sanastot]
             ^{:key sanasto-id}
             [sanasto-kortti sanasto-id (get sanasto/sanastot sanasto-id) avaa-komponentti!])]]))]))

(defn sivu [avaa-komponentti!]
  (r/with-let [haku (r/atom "")]
    (let [sanastot (sort-by name (osumat @haku))]
      [ui/sailio {:leveys :taysi
                  :sisareuna :pieni
                  :data-cy "ui-sanastot-sivu"}
       [ui/pino {:vali :suuri
                 :data-cy "ui-sanastot-osio"}
        [ui/suodatinrivi {:data-cy "ui-sanastot-suodattimet"}
         [ui/suodatin {:id "ui-sanastot-haku"
                       :otsikko "Hae sanastoa"
                       :leveys :suuri
                       :data-cy "ui-sanastot-haku"}
          (fn [{:keys [id]}]
            [kentat/tee-kentta {:tyyppi :string
                                :elementin-id id
                                :placeholder "Esimerkiksi sävy"}
             haku])]
         (when (seq @haku)
           [napit/nappi "Tyhjennä"
            #(reset! haku "")
            {:variantti :reunaton
             :data-cy "ui-sanastot-haku-tyhjenna"}])]
        [ui/tekstirooli {:teksti (str (count sanastot)
                                   (if (= 1 (count sanastot))
                                     " sanasto"
                                     " sanastoa"))
                         :tyyli :alaotsikko
                         :data-cy "ui-sanastot-tulosmaara"}]
        (if (seq sanastot)
          (into [ui/pino {:vali :suuri
                          :data-cy "ui-sanastot-ryhmat"}]
            (for [[ryhma ryhman-sanastot] (ryhmitellyt-sanastot sanastot)]
              ^{:key ryhma}
              [sanastoryhma ryhma ryhman-sanastot avaa-komponentti!]))
          [ui/tilaviesti {:tila :onnistui
                          :viesti "Hakuehdolla ei löytynyt sanastoja."
                          :data-cy "ui-sanastot-ei-osumia"}])]])))
