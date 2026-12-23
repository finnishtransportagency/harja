(ns harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.portatut
  (:require [reagent.core :as r]
            [harja.ui.bootstrap :as bootstrap]
            [harja.ui.modal :as modal]
            [harja.ui.napit :as napit]
            [harja.ui.perus :as ui]
            [harja.ui.viesti :as viesti]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.kehys :as kehys]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.rekisterointi :refer [register!]]))

(defn- panel [komponentti]
  [kehys/kortti komponentti
   [:p "Esikatselu käyttää samaa Bootstrapin panel-rakennetta kuin vanhat näkymät."]
   ;; Aseta data-cy ulommalle diville, jotta Cypress löytää Bootstrapin panelin
   [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
    [bootstrap/panel {}
     "Panel-otsikko"
     [:p {:data-cy (kehys/ankkuri komponentti "-sisalto")} "Panel-sisältö"]]]])

(defn- tabs [komponentti]
  (r/with-let [aktiivinen (r/atom :perustiedot)]
    [kehys/kortti komponentti
     [:p "Aktiivinen välilehti ja valinnan callback säilyvät käyttöpaikoille."]
     [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
      [bootstrap/tabs {:active aktiivinen}
       "Perustiedot" :perustiedot [:p "Perustiedot"]
       "Historia" :historia [:p "Historia"]]]
     [:p {:data-cy (kehys/ankkuri komponentti "-tila")} (str "Valittu: " (name @aktiivinen))]]))

;; Välilehden avaimena on sen järjestysnumero, jotta samannimiset otsikot eivät törmää.
(defn- valilehdet-simulaattorissa [valilehdet]
  (->> valilehdet
    (filter #(and (string? (:otsikko %)) (string? (:teksti %))))
    (mapcat (fn [indeksi {:keys [otsikko teksti]}]
              [otsikko indeksi [:p teksti]])
      (range))))

(defn- tabs-simulaattorissa-sisalto [valilehdet]
  (r/with-let [aktiivinen (r/atom 0)]
    (let [valilehti-argumentit (valilehdet-simulaattorissa valilehdet)]
      [:div {:data-cy "ui-simulaattori-tabs"}
       (if (seq valilehti-argumentit)
         (into [bootstrap/tabs {:active aktiivinen}]
           valilehti-argumentit)
         [:p "Ei välilehtiä."])])))

(defn- tabs-simulaattorissa [solmu _tila _lapsi-fn]
  [tabs-simulaattorissa-sisalto (get-in solmu [:asetukset :valilehdet])])

(defn- navbar [komponentti]
  [kehys/kortti komponentti
   [:p "Header, vasen/oikea-itemit ja mobiilivaihtaja säilyvät."]
   [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
    ;; Pysy esikatselussa, kun käyttäjä klikkaa esimerkkilinkkiä
    [bootstrap/navbar {}
     [:span "Harja"]
     [:a {:href "#" :on-click #(.preventDefault %)} "Vasen linkki"]
     :right
     [:a {:href "#" :on-click #(.preventDefault %)} "Oikea linkki"]]]])

(defn- viesti [komponentti]
  [kehys/kortti komponentti
   [:p "Flash-viestin variantit. Näyttö tapahtuu harja.ui.viesti/nayta!-kutsulla, tässä vain ulkoasu."]
   [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
    (for [[luokka teksti] [[:success "Tallennus onnistui."]
                           [:info "Tietoja päivitetään taustalla."]
                           [:warning "Kaikkia tietoja ei voitu tallentaa."]
                           [:danger "Tallennus epäonnistui."]]]
      ^{:key (name luokka)}
      [:div.alert {:class (get viesti/+bootstrap-alert-classes+ luokka)
                   :data-cy (kehys/ankkuri komponentti "-" (name luokka))}
       teksti])]])

(defn- modaali [komponentti]
  (r/with-let [tila (r/atom :suljettu)]
    [kehys/kortti komponentti
     [:p "Otsikko ja sisältö välitetään modaalille. Sulkeminen palauttaa tilan suljettuun."]
     [napit/nappi "Avaa modal"
      #(do (reset! tila :avoin)
         (modal/nayta! {:otsikko "Esimerkkimodal"
                        :sulje-fn (fn [] (reset! tila :suljettu))}
           [:p {:data-cy (kehys/ankkuri komponentti "-sisalto")} "Modaalin sisältö."]))
      {:data-cy (kehys/ankkuri komponentti "-avaa")
       :variantti :toissijainen}]
     [:p {:data-cy (kehys/ankkuri komponentti "-tila")}
      (str "Tila: " (name @tila))]]))

(defn- dropdown-panel [komponentti]
  (r/with-let [auki? (r/atom false)]
    [kehys/kortti komponentti
     [:p "Otsikko toimii vaihtajana. Sisältö näkyy vain auki ollessa."]
     [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
      [bootstrap/dropdown-panel {:open auki? :style :primary}
       "Lisäasetukset"
       [:p {:data-cy (kehys/ankkuri komponentti "-sisalto")} "Dropdown-panelin sisältö."]]]
     [:p {:data-cy (kehys/ankkuri komponentti "-tila")}
      (if @auki? "Tila: auki" "Tila: kiinni")]]))

(defn- dropdown-panel-simulaattorissa-sisalto [otsikko lapset lapsi-fn]
  (r/with-let [auki? (r/atom false)]
    [:div {:data-cy "ui-simulaattori-dropdown-panel"}
     [bootstrap/dropdown-panel {:open auki?}
      otsikko
      [ui/pino {}
       (map-indexed (fn [indeksi lapsi]
                      ^{:key indeksi}
                      [lapsi-fn lapsi])
         lapset)]]]))

(defn- dropdown-panel-simulaattorissa [solmu _tila lapsi-fn]
  (let [otsikko (get-in solmu [:asetukset :otsikko])]
    [dropdown-panel-simulaattorissa-sisalto (when (string? otsikko) otsikko)
     (:lapset solmu)
     lapsi-fn]))

;; Simulaattorissa paneelin sisältö tulee :lapset-solmuista. :sisalto (hiccup) ja :luokka
;; jätetään huomiotta, jotta syöte ei tuo mielivaltaista markupia tai CSS-luokkia.
(defn- panel-simulaattorissa [solmu _tila lapsi-fn]
  (let [otsikko (get-in solmu [:asetukset :otsikko])]
    [:div {:data-cy "ui-simulaattori-panel"}
     [bootstrap/panel {}
      (when (string? otsikko) otsikko)
      [ui/pino {}
       (map-indexed (fn [indeksi lapsi]
                      ^{:key indeksi}
                      [lapsi-fn lapsi])
         (:lapset solmu))]]]))

(register! :dropdown-panel {:esikatselu dropdown-panel
                            :renderoi dropdown-panel-simulaattorissa})
(register! :tabs {:esikatselu tabs
                  :renderoi tabs-simulaattorissa})
(register! :navbar {:esikatselu navbar})
(register! :viesti {:esikatselu viesti})
(register! :modal {:esikatselu modaali})
(register! :panel {:esikatselu panel
                   :renderoi panel-simulaattorissa})
