(ns harja.views.main
  "Harjan päänäkymä"
  (:require [patternfly.react]
            [clojure.string :as str]
            [reagent.core :as r :refer [atom]]
            [cljs.core.async :refer [put! close! chan timeout]]

            [harja.tiedot.istunto :as istunto]
            [harja.ui.komponentti :as komp]
            [harja.ui.yleiset :refer [ajax-loader livi-pudotusvalikko]]
            [harja.ui.dom :as dom]
            [harja.ui.modal :as modal]
            [harja.ui.palaute :as palaute]
            [harja.ui.patternfly :as pf]
            [harja.ui.teemavalitsin :as teemavalitsin]
            [harja.ui.viesti :refer [viesti-container toast-viesti-container]]
            [harja.tiedot.navigaatio :as nav]
            [harja.tiedot.navigaatio.reitit :as reitit]
            [harja.tiedot.hairioilmoitukset :as hairiotiedot]
            [harja.views.haku :as haku]
            [harja.views.murupolku :as murupolku]
            [harja.views.urakkarajaukset :as urakkarajaukset]

            [harja.views.urakat :as urakat]
            [harja.views.info :as info]
            [harja.views.urakkatilanne.kojelauta :as kojelauta]
            [harja.views.raportit :as raportit]
            [harja.views.tilannekuva.tilannekuva :as tilannekuva]
            [harja.views.ilmoitukset.tieliikenneilmoitukset :as ilmoitukset]
            [harja.views.kartta :as kartta]
            [harja.views.hallinta :as hallinta]
            [harja.views.about :as about]
            [harja.views.tierekisteri :as tierekisteri]
            [harja.views.tieluvat.tielupa-nakyma :as tieluvat]

            [harja.asiakas.kommunikaatio :as k]
            [harja.domain.oikeudet :as oikeudet]
            [harja.domain.hairioilmoitus :as hairio]
            [harja.asiakas.tapahtumat :as t]
            [harja.ui.viesti :as viesti]
            [harja.ui.ikonit :as ikonit]
            [harja.pvm :as pvm]
            [harja.ui.napit :as napit]
            [harja.ui.kartta-debug :refer [kartta-layers]]
            [harja.ui.debug :as debug]
            [harja.ui.saavutettavuus :as saavutettavuus])
  (:require-macros [cljs.core.async.macros :refer [go go-loop]]))

(def ^:private sivupohja
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "Page")))

(def ^:private sivupalkki
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "PageSidebar")))

(def ^:private sivupalkin-sisalto
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "PageSidebarBody")))

(def ^:private valikon-avauspainike
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "PageToggleButton")))

(def ^:private navigaatio
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "Nav")))

(def ^:private navigaatiolista
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "NavList")))

(def ^:private navigaatiolinkki
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "NavItem")))

(defn kayttajatiedot [kayttaja & [suorita!]]
  (let [{:keys [etunimi sukunimi]} @kayttaja
        kayttajainfo [:button.pf-v6-c-button.pf-m-plain
                      {:type "button"
                       :id "kayttajatiedot-linkki"
                       :on-click #(let [avaa! (fn [] (haku/nayta-kayttaja @kayttaja))]
                                    (if suorita! (suorita! avaa!) (avaa!)))}
                      [ikonit/ikoni-ja-teksti (ikonit/harja-icon-navigation-user) (str etunimi " " sukunimi)]]]
    (if-not (istunto/testikaytto-mahdollista?)
      kayttajainfo

      (let [testikayttaja @istunto/testikayttaja]
        [:span
         (if testikayttaja
           [:span.alert-warning "TESTIKÄYTTÖ"]
           kayttajainfo)
         [livi-pudotusvalikko {:valinta testikayttaja
                               :class "testikaytto-alasveto"
                               :title "Järjestelmän vastuuhenkilönä voit testata Harjaa myös muissa rooleissa."
                               :format-fn #(if %
                                             (:kuvaus %)
                                             (str "- Ei testikäyttäjänä -"))
                               :valitse-fn istunto/aseta-testikayttaja!}
          (concat [nil] @istunto/testikayttajat)]]))))

(defn harja-info [sivu & [suorita!]]
  [:a.pf-v6-c-button.pf-m-plain
   {:id "info"
    :href "#info"
    :aria-current (when (= sivu :info) "page")
    :on-click #(do
                 (.preventDefault %)
                 (if suorita!
                   (suorita! (fn [] (nav/vaihda-sivu! :info)))
                   (nav/vaihda-sivu! :info)))}

   [ikonit/ikoni-ja-teksti (ikonit/livicon-info-circle) "Info"]])

(defn- mobiiliselain? []
  (some #(re-matches % (str/lower-case js/window.navigator.userAgent))
    [#".*android.*" #".*ipad.*"]))

(defn- sivulinkki [sivu aktiivinen otsikko ikoni]
  [navigaatiolinkki {:to "#"
                     :itemId (name sivu)
                     :isActive (= sivu aktiivinen)
                     :preventDefault true
                     :icon (r/as-element [:span {:aria-hidden true} [ikoni]])
                     :onClick #(nav/vaihda-sivu! sivu)}
   otsikko])

(defn- ylapalkin-ponnahdus
  "Palauttaa fokuksen ennen ponnahdusikkunasta valitun toiminnon suorittamista."
  [otsikko ikoni sisalto & [asetukset]]
  (r/with-let [seuraava-toiminto (atom nil)]
    [pf/ponnahdusikkuna
     (merge {:aria-label otsikko
             :position "bottom-end"
             :hasAutoWidth true
             :maxWidth "100vw"
             :showClose false
             :withFocusTrap true
             :onHidden #(when-let [suorita! @seuraava-toiminto]
                          (reset! seuraava-toiminto nil)
                          (r/after-render suorita!))
             :bodyContent (fn [sulje!]
                            (r/as-element
                              (sisalto (fn [toiminto]
                                         (reset! seuraava-toiminto toiminto)
                                         (sulje!)))))}
       asetukset)
     [:button.pf-v6-c-button.pf-m-plain
      {:type "button" :aria-label otsikko :title otsikko}
      [:span {:aria-hidden true} [ikoni]]]]))

(defn- ylapalkin-toiminnot [sivu suorita!]
  [pf/jousto {:direction {:default "column" :lg "row"}
              :alignItems {:default "alignItemsFlexStart" :lg "alignItemsCenter"}}
   [harja-info sivu suorita!]
   [palaute/palaute-linkki suorita!]
   [kayttajatiedot istunto/kayttaja suorita!]])

(defn header [sivu]
  ;; PatternFlyn lg-rajan alapuolella tekstikenttä ja toiminnot avataan painikkeista.
  (let [tiivis? (< @dom/leveys 992)]
    [:header#harja-header.pf-v6-c-masthead.pf-m-display-inline.pf-m-inset-sm.pf-m-inset-md-on-md
     [:div.pf-v6-c-masthead__main
      [:span.pf-v6-c-masthead__toggle
       [valikon-avauspainike {:aria-label "Päänavigaation näyttäminen"
                              :aria-controls "paanavigaatio"
                              :isHamburgerButton true}]]

      [:div.pf-v6-c-masthead__brand
       [:a.pf-v6-c-masthead__logo.pf-v6-l-flex.pf-m-align-items-center.pf-m-space-items-none
        {:href "#"
         :style {"--pf-v6-c-masthead__logo--Width" "6rem"}
         :on-click #(do
                      (.preventDefault %)
                      (nav/siirry-sivulle-ja-nollaa-parametrit! :urakat :yleiset))}

        [:img.harjan-logo-vaalea
         {:src "images/harja_logo_soft.svg"
          :alt "Harja"
          :width 96}]
        [:img.harjan-logo-tumma
         {:src "images/harja_logo_soft_invert.svg"
          :alt "Harja"
          :width 96}]]]]

     [:div.pf-v6-c-masthead__content.pf-v6-l-flex.pf-m-nowrap.pf-m-align-items-center
      (when-not tiivis? [haku/haku])

      [:div.pf-v6-l-flex.pf-m-nowrap.pf-m-align-right.pf-m-align-items-center.pf-m-space-items-none
       (if tiivis?
         [:<>
          [ylapalkin-ponnahdus "Hae Harjasta" ikonit/livicon-search
           (fn [suorita!] [haku/haku suorita!])
           {:minWidth "min(32rem, calc(100vw - 1rem))"
            :maxWidth "calc(100vw - 1rem)"}]
          [ylapalkin-ponnahdus "Muut toiminnot" ikonit/harja-icon-navigation-more
           (fn [suorita!] [ylapalkin-toiminnot sivu suorita!])]]
         [ylapalkin-toiminnot sivu nil])
       (when (k/kehitysymparistossa?)
         [teemavalitsin/valitsin])]]]))

(defn- paanavigaatio [sivu]
  [sivupalkki {:id "paanavigaatio"}
   [sivupalkin-sisalto
    [navigaatio {:aria-label "Päänavigaatio"}
     [navigaatiolista {:id "sivut" :className "pf-v6-u-m-0 pf-v6-u-p-0"}
      (when (oikeudet/urakat)
        [sivulinkki :urakat sivu "Urakat" ikonit/harja-icon-navigation-folder])

      (when (oikeudet/raportit)
        [sivulinkki :raportit sivu "Raportit" ikonit/harja-icon-misc-document])

      (when (oikeudet/tilannekuva)
        [sivulinkki :tilannekuva sivu "Tilannekuva" ikonit/harja-icon-misc-map])

      (when (oikeudet/ilmoitukset)
        [sivulinkki :ilmoitukset sivu "Ilmoitukset" ikonit/harja-icon-navigation-notifications])

      (when (and (oikeudet/tieluvat) (istunto/ominaisuus-kaytossa? :tienpidon-luvat))
        [sivulinkki :tienpidon-luvat sivu "Tienpidon luvat" ikonit/harja-icon-road-road])

      (when (oikeudet/urakkatilanne)
        [sivulinkki :urakoiden-tilanne sivu "Urakoiden tilanne" ikonit/harja-icon-misc-graph])

      (when (oikeudet/hallinta)
        [sivulinkki :hallinta sivu "Hallinta" ikonit/harja-icon-navigation-settings])]]]])

(defn ladataan []
  [:div {:style {:position "absolute" :top "50%" :left "50%"}}
   [:div {:style {:position "relative" :left "-50px" :top "-20px"}}
    [ajax-loader "Ladataan..." {:luokka "ladataan-harjaa"}]]])

(defn yleinen-varoituspalkki
  "Näyttää yleisluontoisen varoituspalkin selaimen ylänurkassa.
  Ottaa varoitustekstin ja mahdollisia optioita:

  nayta-pisteanimaatio?     Näytetäänkö kolmen pisteen animaatio varoitustekstin perässä? Oletuksena false.
  linkki                    Varoitustekstin perässä olevan linkin teksti
  linkki-fn                 Linkin suoritusfunktio"
  ([varoitusteksti] (yleinen-varoituspalkki varoitusteksti {}))
  ([varoitusteksti opts]
   (assert varoitusteksti "Varoitusteksti on pakollinen!")
   (let [pisteanimaation-pisteet (atom "")
         nayta-pisteanimaatio? (:nayta-pisteanimaatio? opts)
         linkki-fn (:linkki-fn opts)
         linkki (:linkki opts)]
     (komp/luo
       (komp/ulos (let [pisteanimaatio-kaynnissa (atom true)]
                    (go-loop [[teksti & tekstit] (cycle ["" "." ".." "..."])]
                      (when @pisteanimaatio-kaynnissa
                        (<! (timeout 1000))
                        (reset! pisteanimaation-pisteet teksti)
                        (recur tekstit)))
                    #(reset! pisteanimaatio-kaynnissa false)))
       (fn []
         [:div.yhteysilmoitin.yhteys-katkennut-varoitus
          [:div.yhteysilmoitin-viesti varoitusteksti
           (when nayta-pisteanimaatio?
             [:div.yhteysilmoitin-pisteet @pisteanimaation-pisteet])
           (when linkki
             [:span " "
              [:a.klikattava {:on-click linkki-fn} linkki]])]])))))

(defn yhteys-palautunut-ilmoitus []
  [:div.yhteysilmoitin.yhteys-palautunut-ilmoitus "Yhteys palautui!"])

(defn hairioilmoitus
  ([hairiotiedot] (hairioilmoitus hairiotiedot {}))
  ([hairiotiedot {:keys [margin-bottom?] :or {margin-bottom? true}}]
   (let [otsikko (hairio/tyyppi-fmt (::hairio/tyyppi hairiotiedot))
         tyyppi (::hairio/tyyppi hairiotiedot)
         tyyppi-luokka (case tyyppi
                         :tiedote "hairioilmoitin-tyyppi-tiedote"
                         "hairioilmoitin-tyyppi-hairio")
         hairio-pvm (pvm/pvm-opt (or (::hairio/alkuaika hairiotiedot) (::hairio/pvm hairiotiedot)))]
     [:div.hairioilmoitin {:class (str tyyppi-luokka (when margin-bottom? " margin-bottom-16"))}
      [:div.margin-right-32.lihavoitu
       (str otsikko " " hairio-pvm ": " (::hairio/viesti hairiotiedot))]
      [napit/sulje-ruksi #(hairiotiedot/piilota-hairioilmoitus-tyypilla! tyyppi) {:style {:margin "0px"}}]])))

(defn paasisalto [sivu korkeus]
  (let [tyypeittain @hairiotiedot/hairioilmoitukset-tyypeittain
        nayta-tyypeittain @hairiotiedot/nayta-hairioilmoitus-tyypeittain?
        hairio-ilmoitus (:hairio tyypeittain)
        tiedote-ilmoitus (:tiedote tyypeittain)
        nayta-hairio? (and hairio-ilmoitus (:hairio nayta-tyypeittain))
        nayta-tiedote? (and tiedote-ilmoitus (:tiedote nayta-tyypeittain))
        molemmat-nakyvissa? (and nayta-hairio? nayta-tiedote?)]
    [:div
     [debug/df-shell-kaikki]
     (cond
       @k/istunto-vanhentunut?
       [yleinen-varoituspalkki
        "Istunto on vanhentunut."
        {:linkki "Lataa sivu uudelleen"
         :linkki-fn #(.reload js/location)}]

       @k/yhteys-katkennut?
       [yleinen-varoituspalkki
        "Yhteys Harjaan on katkennut! Yritetään yhdistää uudelleen"
        {:nayta-pisteanimaatio? true}]

       (and (not @k/yhteys-katkennut?) @k/yhteys-palautui-hetki-sitten)
       [yhteys-palautunut-ilmoitus])

     [sivupohja {:isManagedSidebar true
                 :isContentFilled true
                 ;; Säilytetään vanhojen näkymien ja kartan käyttämä ikkunan vieritys
                 :className "pf-v6-u-h-auto pf-v6-u-pb-lg"
                 :style {:minHeight "100dvh"
                         "--pf-v6-c-page__main-container--MaxHeight" "none"
                         "--pf-v6-c-page__main-container--xs--MaxHeight" "none"
                         ;; Sivupohjan yhteinen alaväli koskee myös lasiteeman sivupalkkia.
                         "--pf-v6-c-page__sidebar-main--MarginBlockEnd--glass" "0"}
                 :masthead (r/as-element ^{:key "ylapalkki"} [header sivu])
                 :sidebar (r/as-element ^{:key "paanavigaatio"} [paanavigaatio sivu])
                 :mainContainerId "paasisalto"
                 :mainAriaLabel "Pääsisältö"}
      (when (oikeudet/urakat)
        ^{:key "urakkavalinta"}
        [:div.pf-v6-l-flex.pf-m-align-items-center.pf-m-space-items-sm.padding-horizontal-16.padding-vertical-4
         [murupolku/murupolku]
         [urakkarajaukset/urakkarajaukset]])

      (when nayta-hairio?
        ^{:key "hairioilmoitus"}
        [hairioilmoitus hairio-ilmoitus {:margin-bottom? (not molemmat-nakyvissa?)}])

      (when nayta-tiedote?
        ^{:key "tiedote"}
        [hairioilmoitus tiedote-ilmoitus])

      ^{:key "harjan-paasisalto"}
      [:div.container.sisalto
       [:div.row.row-sisalto
        [:div {:class (when-not (= sivu :tilannekuva) "col-sm-12")}
         (case sivu
           :urakat [urakat/urakat]
           :raportit [raportit/raportit]
           :info [info/info]
           :ilmoitukset [ilmoitukset/ilmoitukset]
           :tienpidon-luvat [tieluvat/tieluvat]
           :urakoiden-tilanne (when (oikeudet/urakkatilanne) [kojelauta/kojelauta])
           :hallinta (when (oikeudet/hallinta) [hallinta/hallinta])
           :tilannekuva [tilannekuva/tilannekuva]
           :about [about/about]
           :tr [tierekisteri/tierekisteri]

           ;; jos käyttäjä kirjoittaa selaimeen invalidin urlin, estetään räsähdys
           [urakat/urakat])]]]]
     [modal/modal-container]
     [viesti-container]
     [toast-viesti-container]
     ;; Aria-live containerit eri prioriteeteille  
     [saavutettavuus/aria-live-container (:polite @saavutettavuus/aria-viestit) {:kohteliaisuus "polite"}]
     [saavutettavuus/aria-live-container (:assertive @saavutettavuus/aria-viestit) {:kohteliaisuus "assertive"}]
     (when @nav/kartta-nakyvissa?
       [kartta-layers korkeus])

     ;; kartta luodaan ja liitetään DOM:iin tässä. Se asemoidaan muualla #kartan-paikka divin avulla
     ;; asetetaan alkutyyli siten, että kartta on poissa näkyvistä, jos näkymässä on kartta,
     ;; se asemoidaan mountin jälkeen
     ^{:key "kartta-container"}
     [:div#kartta-container {:style {:position "absolute"
                                     :top (- korkeus)
                                     ;; Estetään asioiden vuotaminen ulos kartalta kun kartta on avattu
                                     :overflow (if @nav/kartta-nakyvissa?
                                                 "hidden"
                                                 "visible")
                                     ;; Jos näkymässä ei ole karttaa, älä piirrä containeria ollenkaan DOMiin
                                     ;; Sotkee muuten näppäin navigointia (TAB) muissa näkymissä 
                                     :display (if (and
                                                    (= @nav/kartan-koko :hidden)
                                                    (not @nav/kartta-nakyvissa?)) "none" "block")}}
      [kartta/kartta]]]))

(defn varoita-jos-vanha-ie []
  (if dom/ei-tuettu-ie?
    (modal/nayta! {:otsikko "Käytössä vanha Internet Explorer"
                   :footer [:span
                            [:button.nappi-toissijainen {:type "button"
                                                         :on-click #(do (.preventDefault %)
                                                                      (modal/piilota!))}
                             "OK"]]}
      [:div
       [:p "Käytössäsi on vanhentunut Internet Explorer -selaimen versio. Emme voi taata, että kaikki Harjan ominaisuudet toimivat täysin oikein."]])))

(defn ei-kayttooikeutta? [kayttaja]
  (or (:poistettu kayttaja)
    (and (empty? (:roolit kayttaja))
      (empty? (:urakkaroolit kayttaja))
      (empty? (:organisaatioroolit kayttaja)))))

(defn todennus-varmistus-epaonnistui? [kayttaja]
  ;; Tarkoittaa että todennus epäonnistui, tästä laukaistaan myös slack häly: JWT-ERROR
  (boolean (contains? (:roolit kayttaja) "failed")))

(defn kuuntele-oikeusvirheita []
  (t/kuuntele! :ei-oikeutta (fn [tiedot]
                              (viesti/nayta! (:viesti tiedot)
                                :warning
                                viesti/viestin-nayttoaika-pitka))))

(defn main
  "Harjan UI:n pääkomponentti"
  []
  (varoita-jos-vanha-ie)
  (kuuntele-oikeusvirheita)
  (komp/luo
    (fn []
      (if @nav/render-lupa?
        (let [sivu (@reitit/url-navigaatio :sivu)
              aikakatkaistu? @istunto/istunto-aikakatkaistu?
              korkeus @dom/korkeus
              kayttaja @istunto/kayttaja]
          (if aikakatkaistu?
            [:div "Harjan käyttö aikakatkaistu kahden tunnin käyttämättömyyden takia. Lataa sivu uudelleen."]
            (if (nil? kayttaja)
              [ladataan]
              (cond
                (todennus-varmistus-epaonnistui? kayttaja)
                [:div.ei-kayttooikeutta-wrap
                 [:img#harja-brand-icon {:src "images/harja_logo_soft.svg"}]
                 [:div.ei-kayttooikeutta "Todennus epäonnistui. Ei käyttöoikeutta Harjaan."]]

                (ei-kayttooikeutta? kayttaja)
                [:div.ei-kayttooikeutta-wrap
                 [:img#harja-brand-icon {:src "images/harja_logo_soft.svg"}]
                 [:div.ei-kayttooikeutta "Ei käyttöoikeutta Harjaan. Ota yhteys organisaatiosi käyttövaltuusvastaavaan."]]

                :else [paasisalto sivu korkeus]))))
        [ladataan]))))
