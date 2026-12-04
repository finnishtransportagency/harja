(ns harja.ui.pf-valikko
  (:require [reagent.core :as r]
            [harja.ui.dom :as dom]
            [harja.ui.komponentti :as komp]))


(defn- valintanappi [valikko nappain nykyinen]
  (let [valinnat (js/Array.from (.querySelectorAll valikko "[role=menuitemradio]"))
        maara (.-length valinnat)
        indeksi (.indexOf valinnat nykyinen)
        seuraava (case nappain
                   "ArrowDown" (inc indeksi)
                   "ArrowUp" (dec indeksi)
                   "Home" 0
                   "End" (dec maara)
                   nil)]

    (when (and (pos? maara) (some? seuraava))
      (aget valinnat (mod seuraava maara)))))


(defn- valikon-nappain! [sulje! tapahtuma]
  (if (= "Escape" (.-key tapahtuma))
    (do
      (.preventDefault tapahtuma)
      (sulje!))
    (when-let [nappi (valintanappi (.-currentTarget tapahtuma) (.-key tapahtuma) (.-target tapahtuma))]
      (.preventDefault tapahtuma)
      (.focus nappi))))


(defn- avaa-nappaimella! [avaa! tapahtuma]
  (when-let [kohde (case (.-key tapahtuma)
                     "ArrowDown" "Home"
                     "ArrowUp" "End"
                     nil)]
    (.preventDefault tapahtuma)
    (avaa! kohde)))


(defn- sovita-valikko! [valikko]
  (when valikko
    (let [oikea (.. valikko getBoundingClientRect -right)
          nakyman-leveys (.. js/document -documentElement -clientWidth)
          ylitys (max 0 (- oikea (- nakyman-leveys 8)))]

      (set! (.. valikko -style -insetInlineStart) (str (- ylitys) "px")))))


(defn valinta [{:keys [teksti valittu? valitse!]}]
  [:li.pf-v6-c-menu__list-item {:role "none"}
   [:button.pf-v6-c-menu__item
    {:type "button"
     :role "menuitemradio"
     :tab-index -1
     :aria-checked (boolean valittu?)
     :class (when valittu? "pf-m-selected")
     :on-click #(valitse!)}

    [:span.pf-v6-c-menu__item-main
     [:span.pf-v6-c-menu__item-text teksti]

     (when valittu?
       [:span.pf-v6-c-menu__item-select-icon {:aria-hidden true}
        [:span.livicon-check]])]]])


(defn valikko [{:keys [id]} _]
  (let [auki? (r/atom false)
        nappi-id (str id "-nappi")
        valikko-id (str id "-valinnat")
        piilota! #(reset! auki? false)
        sulje! (fn []
                 (piilota!)
                 (some-> (dom/elementti-idlla nappi-id) .focus))
        avaa! (fn [kohde]
                (reset! auki? true)
                (r/after-render
                  #(some-> (dom/elementti-idlla valikko-id)
                     (valintanappi kohde nil)
                     .focus)))]

    (komp/luo
      (komp/kuuntelija
        :body-klikkaus (fn [this tapahtuma]
                         (when-not
                           (dom/sisalla? this (:tapahtuma tapahtuma))
                           (piilota!)))
        :ikkunan-koko-muuttunut (fn [_ _] (piilota!)))

      (fn [{:keys [teksti luokka aria-label disabled?]} sisalto]
        [:div.harja-pf-valikko
         {:id id
          :class luokka
          :on-blur (fn [tapahtuma]
                     (let [kohde (.-relatedTarget tapahtuma)]
                       (when (and kohde (not (.contains (.-currentTarget tapahtuma) kohde)))
                         (piilota!))))}

         [:button.pf-v6-c-menu-toggle.pf-m-plain.pf-m-small
          {:id nappi-id
           :type "button"
           :title teksti
           :disabled disabled?
           :aria-label aria-label
           :aria-haspopup "menu"
           :aria-expanded @auki?
           :aria-controls (when @auki? valikko-id)
           :on-click #(if @auki? (sulje!) (avaa! "Home"))
           :on-key-down (partial avaa-nappaimella! avaa!)}

          [:span.pf-v6-c-menu-toggle__text teksti]
          [:span.pf-v6-c-menu-toggle__controls {:aria-hidden true}
           [:span.pf-v6-c-menu-toggle__toggle-icon
            [:span.livicon-chevron-down]]]]

         (when @auki?
           [:div.pf-v6-c-menu.pf-m-scrollable
            {:id valikko-id
             :ref sovita-valikko!
             :role "menu"
             :aria-labelledby nappi-id
             :on-key-down (partial valikon-nappain! sulje!)}
            [:div.pf-v6-c-menu__content (sisalto sulje!)]])]))))
