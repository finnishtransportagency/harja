(ns harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.kehys
  "Tarkastelusivun runko, joka sommitellaan shared-komponenteilla.

  Ankkurit johdetaan rekisteristä (`rekisteri/ankkuri`), jotta kortin, navigaation ja
  sopimusruudun ankkurit eivät voi erota toisistaan."
  (:require [clojure.string :as str]
            [reagent.core :as r]
            [harja.ui.kentat :as kentat]
            [harja.ui.napit :as napit]
            [harja.ui.perus :as ui]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.rekisteri :as rekisteri]))

(defn ankkuri
  "Komponentin ankkuri rekisteristä, valinnaisilla päätteillä sisäisiä elementtejä varten."
  [komponentti & osat]
  (apply str (rekisteri/ankkuri komponentti) osat))

(defn bootstrap-tila-merkki [{:keys [bootstrap-tila]}]
  (let [tila (if (contains? rekisteri/bootstrap-tilat bootstrap-tila)
               bootstrap-tila
               :maarittelematta)]
    [ui/merkki {:id "ui-komponenttien-tarkastelu-bootstrap-tila"
                :muoto :tunniste
                :teksti (get-in rekisteri/bootstrap-tilat [tila :teksti])
                :savy (case tila
                        :ei-riippuvuutta :onnistui
                        :maarittelematta :neutraali
                        :varoitus)}]))

(defn legacy-paatos-merkki
  ([komponentti]
   (legacy-paatos-merkki komponentti false))
  ([komponentti lyhyt?]
   (let [paatos (rekisteri/legacy-paatos komponentti)
         teksti-avain (if lyhyt? :lyhyt-teksti :teksti)]
     [ui/merkki {:muoto :tunniste
                 :id (ankkuri komponentti
                       (if lyhyt?
                         "-legacy-paatos-valinta"
                         "-legacy-paatos"))
                 :teksti (get-in rekisteri/legacy-paatokset [paatos teksti-avain])
                 :savy (case paatos
                         :aktiivinen :onnistui
                         :legacy :varoitus
                         :neutraali)}])))

(defn kehys
  "Sivun runko: otsikko, vasemmalla navigaatio ja oikealla sisältö sekä sen alla sopimus.
  Koko leveä -tilassa navigaatio piilotetaan ja sisältö saa koko leveyden."
  [{:keys [otsikko kuvaus koko-levea?]} navigaatio sisalto sopimus]
  (let [otsake [ui/osio {:id "ui-komponenttien-tarkastelu-otsikko"
                         :otsikko otsikko
                         :otsikkotaso 1
                         :data-cy "ui-komponenttien-tarkastelu-otsake"}
                [ui/tekstirooli {:teksti kuvaus}]]
        sailion-asetukset {:leveys :taysi
                           :sisareuna :minimi
                           :data-cy "ui-komponenttien-tarkastelu-sivu"}]
    (if koko-levea?
      [ui/sailio sailion-asetukset
       [ui/pino {:vali :suuri}
        [ui/laatikko {:sisennys :suuri :vali :suuri} otsake]
        sisalto]]
      [ui/sailio sailion-asetukset
       [ui/laatikko {:sisennys :suuri :vali :suuri}
        [ui/pino {:vali :suuri}
         otsake
         [ui/ruudukko {:jako :1-4
                       :vali :keski
                       :data-cy "ui-komponenttien-tarkastelu-tyopoyta"}
          navigaatio
          [ui/pino {:vali :keski}
           sisalto
           sopimus]]]]])))

(defn- navigaatioryhma [{:keys [nimi komponentit]} valittu valitse-fn nayta-elinkaaripaatos?]
  [ui/pino {:vali :minimi}
   [ui/tekstirooli {:teksti nimi :tyyli :alaotsikko :vari :toissijainen}]

   (for [{komponentin-id :id :keys [nimi] :as komponentti} komponentit
         :let [valittu? (= komponentin-id valittu)]]
     ^{:key komponentin-id}
     [ui/vaaka {:vali :minimi :rivita? true :ristitasaus :keskelle}
      [napit/nappi nimi
       #(valitse-fn komponentin-id)
       {:aria-pressed valittu?
        :variantti (if valittu? :ensisijainen :reunaton)
        :data-cy (ankkuri komponentti "-valinta")}]
      
      (when nayta-elinkaaripaatos?
        [legacy-paatos-merkki komponentti true])])])

(defn navigaatio
  [{:keys [otsikko ryhmat valittu valitse-fn nayta-elinkaaripaatos? data-cy]
    :or {nayta-elinkaaripaatos? true
         data-cy "ui-komponenttien-tarkastelu-komponenttiluettelo"}}]
  [ui/kortti {:id data-cy
              :otsikko otsikko
              :otsikkotaso 2
              :data-cy data-cy}
   (for [{:keys [id] :as ryhma} ryhmat]
     ^{:key id}
     [navigaatioryhma ryhma valittu valitse-fn nayta-elinkaaripaatos?])])

(defn sisalto
  "Valitun komponentin otsikko ja esikatselu."
  [{:keys [id nimi kuvaus]} ryhman-nimi esikatselu]
  [ui/kortti {:id (str "ui-komponenttien-tarkastelu-sisalto-" (name (or id :nakyma)))
              :otsikko nimi
              :otsikkotaso 2
              :kuvaus kuvaus
              :merkki {:teksti ryhman-nimi :savy :neutraali :muoto :tunniste}
              :data-cy "ui-komponenttien-tarkastelu-valittu-komponentti"}
   esikatselu])

(defn kortti
  "Esikatselun kortti. Juuriankkuri tulee rekisteristä."
  [komponentti & lapset]
  (let [ankkuri (ankkuri komponentti)]
    [ui/kortti {:id (str ankkuri "-esikatselu")
                :data-cy ankkuri
                :otsikko "Esikatselu"
                :otsikkotaso 3}
     (into [ui/pino {}] lapset)]))

(defn- variaation-valitsin
  "Variaation valinta sivutilavalinnan tapaan Väylä-tyylisellä radio-ryhmällä."
  [{:keys [id nimi arvot]} valinta-atomi]
  [ui/pino {:vali :pieni}
   [ui/tekstirooli {:teksti nimi :tyyli :alaotsikko}]
   [:div {:id id
          :data-cy id
          :role "radiogroup"
          :aria-label nimi}
    [kentat/tee-kentta
     {:tyyppi :radio-group
      :vaihtoehdot (vec arvot)
      :vaihtoehto-nayta #(or (some-> % name) "ei asetettu")
      :nayta-rivina? true
      :vayla-tyyli? true}
     valinta-atomi]]])

(defn sanastovariaatiot
  "Näyttää komponentin jaettujen sanastojen interaktiiviset variaatiot.

  Renderöintifunktio saa käyttöpaikan public API:lle valmiin asetusmapin."
  [komponentti renderoi]
  (let [{:keys [id]} komponentti
        ohjaimet (sanasto/variaatiot (:sanastot komponentti))
        oletukset (into {} (map (juxt :asetus :oletus)) ohjaimet)]
    (when (seq ohjaimet)
      (r/with-let [valinnat (r/atom oletukset)]
        [ui/kortti {:id (str (ankkuri komponentti) "-variaatiot")
                    :otsikko "Variaatiot"
                    :otsikkotaso 4
                    :data-cy (str (ankkuri komponentti) "-variaatiot")}
         [ui/pino {:vali :keski}
          (doall
            (for [{:keys [asetus arvot oletus]} ohjaimet
                  :let [valitsin-id (str "ui-variaatio-" (name id) "-" (name asetus))
                        nimi (str (name asetus) " (oletus " (or (some-> oletus name) "ei asetettu") ")")]]
              ^{:key asetus}
              [variaation-valitsin
               {:id valitsin-id
                :nimi nimi
                :arvot (if (nil? oletus) (into [nil] arvot) arvot)}
               (r/cursor valinnat [asetus])]))
          [napit/nappi "Palauta oletus"
           #(reset! valinnat oletukset)
           {:variantti :toissijainen
            :data-cy (str (ankkuri komponentti) "-variaatiot-palauta")}]]
         [ui/pino {:data-cy (str (ankkuri komponentti) "-variaatio-esimerkki")}
          [renderoi (into {} (remove (comp nil? val)) @valinnat)]]]))))

(defn asetukset-lista
  [asetukset]
  [ui/tietolista
   {:data-cy "ui-komponenttien-tarkastelu-asetukset"
    :otsikkoleveys :pieni
    :tiivis? true
    :rivit (vec (for [[avain {:keys [tyyppi pakollinen? kuvaus]}] (sort-by key asetukset)]
                  {:otsikko (str avain)
                   :arvo (str tyyppi ", " (if pakollinen? "pakollinen" "valinnainen")
                           (when kuvaus (str ". " kuvaus)))}))}])

(defn sopimus
  [{:keys [asetukset] :as komponentti} & lapset]
  (into
    [ui/kortti {:id (str (rekisteri/ankkuri komponentti) "-sopimus")
                :otsikko "Komponentin sopimus"
                :otsikkotaso 2
                :data-cy "ui-komponenttien-tarkastelu-tiedot"}
     [ui/tietolista
      {:otsikkoleveys :keski
       :rivit [{:otsikko "Public API"
                :arvo [ui/koodi {:teksti (rekisteri/api-teksti komponentti)}]}
               {:otsikko "Asetukset"
                :arvo [asetukset-lista asetukset]}
               {:otsikko "Suositus"
                :arvo [:span {:data-cy "ui-komponenttien-tarkastelu-suositus"}
                       (rekisteri/suositus-teksti komponentti)]}
               {:otsikko "Elinkaaripäätös"
                :arvo [legacy-paatos-merkki komponentti]}
               {:otsikko "Korvaa"
                :arvo (if (seq (:korvaa komponentti))
                        (str/join ", " (:korvaa komponentti))
                        "Ei korvaa mitään")}
               {:otsikko "Bootstrap-tila"
                :arvo [bootstrap-tila-merkki komponentti]}
               {:otsikko "DOM-ankkuri"
                :arvo [ui/koodi {:teksti (str "data-cy=" (rekisteri/ankkuri komponentti))}]}]}]]
    lapset))
