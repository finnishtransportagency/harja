(ns harja.ui.teemavalitsin
  (:require [patternfly.react]
            [reagent.core :as r]
            [cljs.reader :as reader]
             
            [harja.ui.komponentti :as komp]))

(def ^:private ponnahdusikkuna
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "Popover")))

(def ^:private tallennusavain "harja.teema")
(def ^:private oletusasetukset
  {:teema :oletus
   :varitila :jarjestelma
   :kontrasti :jarjestelma})

(defonce ^:private asetukset
  (r/atom (try
            (merge oletusasetukset
              (some-> (.getItem js/localStorage tallennusavain)
                reader/read-string))
            (catch :default _ oletusasetukset))))

(defonce ^:private tumma (.matchMedia js/window "(prefers-color-scheme: dark)"))
(defonce ^:private kontrasti-enemman (.matchMedia js/window "(prefers-contrast: more)"))
(defonce ^:private pakotetut-varit (.matchMedia js/window "(forced-colors: active)"))
(defonce ^:private vahennetty-lapinakyvyys (.matchMedia js/window "(prefers-reduced-transparency: reduce)"))


(defn- paivita-teema! []
  (let [{:keys [teema varitila kontrasti]} @asetukset
        tumma? (case varitila
                 :tumma true
                 :jarjestelma (.-matches tumma)
                 false)

        korkea? (or (= kontrasti :korkea)
                  (.-matches pakotetut-varit)
                  (and (#{:jarjestelma :lasi} kontrasti)
                    (.-matches kontrasti-enemman)))

        lasi? (and (= kontrasti :lasi)
                (not korkea?)
                (not (.-matches vahennetty-lapinakyvyys)))

        luokat (.. js/document -documentElement -classList)]

    (.toggle luokat "pf-v6-theme-felt" (= teema :felt))
    (.toggle luokat "pf-v6-theme-dark" tumma?)
    (.toggle luokat "pf-v6-theme-high-contrast" (boolean korkea?))
    (.toggle luokat "pf-v6-theme-glass" lasi?)))


(defn- valitse! [avain arvo]
  (let [uudet-asetukset (swap! asetukset assoc avain arvo)]
    (paivita-teema!)
    (try
      (.setItem js/localStorage tallennusavain (pr-str uudet-asetukset))
      (catch :default _ nil))))


(defn- valintaryhma [otsikko avain vaihtoehdot]
  (let [valittu (get @asetukset avain)
        otsikko-id (str "teemavalinta-" (name avain))]
    [:div
     [:div.pf-v6-c-popover__header.pf-v6-u-mb-md
      [:div.pf-v6-c-popover__title-text {:id otsikko-id} otsikko]]

     [:div.pf-v6-c-toggle-group
      {:role "group"
       :aria-labelledby otsikko-id}
      (for [[arvo teksti] vaihtoehdot]
        (let [valittu? (= arvo valittu)]
          ^{:key arvo}
          [:div.pf-v6-c-toggle-group__item
           [:button.pf-v6-c-toggle-group__button
            {:type "button"
             :class (when valittu? "pf-m-selected")
             :aria-pressed valittu?
             :on-click #(valitse! avain arvo)}
            [:span.pf-v6-c-toggle-group__text teksti]]]))]]))


(defn- teemanappi []
  [:button.pf-v6-c-menu-toggle.pf-m-plain
   {:type "button"
    :aria-haspopup "dialog"
    :aria-label "Ulkoasu"
    :title "Ulkoasu"}

   [:span.pf-v6-c-menu-toggle__icon.harjan-teema-ikoni {:aria-hidden true}]
   [:span.pf-v6-c-menu-toggle__controls {:aria-hidden true}
    [:span.pf-v6-c-menu-toggle__toggle-icon
     [:span.livicon-chevron-down]]]])


(defn- teema-asetukset []
  [:div
   [valintaryhma "Teema" :teema
    [[:oletus "Oletus"]
     [:felt "Project Felt"]]]

   [:hr.pf-v6-c-divider.pf-v6-u-my-md]

   [valintaryhma "Väritila" :varitila
    [[:jarjestelma "Järjestelmä"]
     [:vaalea "Vaalea"]
     [:tumma "Tumma"]]]

   [:hr.pf-v6-c-divider.pf-v6-u-my-md]

   [valintaryhma "Kontrasti" :kontrasti
    [[:jarjestelma "Järjestelmä"]
     [:oletus "Oletus"]
     [:korkea "Korkea kontrasti"]
     [:lasi "Lasi"]]]])


(defn valitsin []
  (let [kyselyt [tumma
                 kontrasti-enemman
                 pakotetut-varit
                 vahennetty-lapinakyvyys]
        kuuntelija (fn [_] (paivita-teema!))]
    (komp/luo
      (komp/sisaan-ulos
        (fn []
          (paivita-teema!)
          (doseq [kysely kyselyt]
            (.addEventListener kysely "change" kuuntelija)))
        (fn []
          (doseq [kysely kyselyt]
            (.removeEventListener kysely "change" kuuntelija))))

      (fn []
        [ponnahdusikkuna
         {:id "harja-teemavalinta"
          :className "harjan-teemavalinta"
          :aria-label "Ulkoasu"
          :position "bottom-end"
          :hasAutoWidth true
          :maxWidth "100vw"
          :showClose false
          :bodyContent (r/as-element [teema-asetukset])}

         (teemanappi)]))))
