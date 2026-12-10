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
                :otsikkotaso 3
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
          [ui/ruudukko {:jako :tasainen
                        :vali :keski
                        :data-cy "ui-sanastot-kortit"}
           (for [sanasto-id sanastot]
             ^{:key sanasto-id}
             [sanasto-kortti sanasto-id (get sanasto/sanastot sanasto-id) avaa-komponentti!])]
          [ui/tilaviesti {:tila :onnistui
                          :viesti "Hakuehdolla ei löytynyt sanastoja."
                          :data-cy "ui-sanastot-ei-osumia"}])]])))
