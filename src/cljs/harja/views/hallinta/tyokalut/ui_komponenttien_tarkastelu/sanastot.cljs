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

(defn- nimi [avain]
  (-> avain name (str/replace "-" " ")))

(defn- komponentit-kayttavat [sanasto-id]
  (->> (filter #(some #{sanasto-id} (vals (:sanastot %)))
         rekisteri/komponentit)
       (sort-by :nimi)))

(defn- arvo-merkki [sanasto-id arvo]
  [ui/merkki {:id (str "ui-sanasto-arvo-" (name sanasto-id) "-" (name arvo))
              :teksti (str ":" (name arvo))
              :savy :neutraali
              :muoto :tunniste}])

(def ^:private omistaja-tekstit
  {:jaettu "Jaettu"
   :komponentti "Komponentti"
   :legacy "Legacy"})

(defn- omistaja-arvo [sanasto-id omistaja]
  [:span {:data-cy (str "ui-sanasto-omistaja-" (name sanasto-id))}
   (get omistaja-tekstit omistaja (name omistaja))])

(defn- less-arvo [sanasto-id less]
  [:span {:data-cy (str "ui-sanasto-less-" (name sanasto-id))}
   less])

(defn- sanasto-kortti [sanasto-id {:keys [arvot oletus kuvaus omistaja less] :as sanasto} avaa-komponentti!]
  (let [komponentit (komponentit-kayttavat sanasto-id)
        id (str "ui-sanasto-" (name sanasto-id))]
    [ui/kortti {:id id
                :otsikko (nimi sanasto-id)
                :otsikkotaso 4
                :kuvaus kuvaus
                :merkki {:teksti (str (count komponentit) " komponenttia")
                         :savy (if (seq komponentit) :onnistui :varoitus)}
                :data-cy id}
     [ui/pino {:vali :pieni}
      [ui/tekstirooli {:teksti "Oletusarvo ja sallitut arvot"
                       :tyyli :alaotsikko}]
      [ui/tietolista {:rivit [{:otsikko "Omistaja" :arvo [omistaja-arvo sanasto-id omistaja]}
                               {:otsikko "LESS" :arvo [less-arvo sanasto-id less]}
                               {:otsikko "Oletus" :arvo [:code (str ":" (name oletus))]}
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
  (let [haku (str/lower-case (str/trim haku))]
    (filter #(or (str/blank? haku)
                 (str/includes? (str/lower-case (name %)) haku))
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

(defn- ryhma-otsikko [ryhma sanasto-idt]
  (case ryhma
    :yleiset "Yleiset"
    :legacy "Legacy"
    :komponentin-omat (str "Komponentin omat: "
                           (->> sanasto-idt
                                (map #(get-in sanasto/sanastot [% :omistaja]))
                                distinct
                                (map #(or (:nimi (rekisteri/hae %)) (name %)))
                                sort
                                (str/join ", ")))))

(defn- sanastoryhma [ryhma sanasto-idt avaa-komponentti!]
  (let [ankkuri (str "ui-sanastot-osio-" (name ryhma))]
    [ui/osio {:id ankkuri
              :otsikko (ryhma-otsikko ryhma sanasto-idt)
              :otsikkotaso 3
              :data-cy ankkuri}
     [ui/ruudukko {:jako :tasainen
                   :vali :keski
                   :data-cy (str ankkuri "-kortit")}
      (for [sanasto-id sanasto-idt]
        ^{:key sanasto-id}
        [sanasto-kortti sanasto-id (get sanasto/sanastot sanasto-id) avaa-komponentti!])]]))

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
