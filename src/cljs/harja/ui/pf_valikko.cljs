(ns harja.ui.pf-valikko
  (:require [reagent.core :as r]
            [patternfly.react]))


(def ^:private pudotusvalikko
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "Dropdown")))

(def ^:private valikkonappi
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "MenuToggle")))

(def ^:private patternfly-valintalista
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "DropdownList")))

(def ryhma
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "DropdownGroup")))


(defn valintalista [asetukset & lapset]
  (let [luokat (str "pf-v6-u-m-0 pf-v6-u-px-0"
                (when-let [lisaluokat (:className asetukset)]
                  (str " " lisaluokat)))
        asetukset (assoc (merge {:role "menu"} asetukset) :className luokat)]
    (into [patternfly-valintalista asetukset] lapset)))


(defn valinta [{:keys [teksti valittu? valitse!]}]
  [:li.pf-v6-c-menu__list-item {:role "none"}
   [:button.pf-v6-c-menu__item
    {:type "button"
     :role "menuitemradio"
     :tab-index -1
     :title teksti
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
        nappi (js/React.createRef)
        nappi-id (str id "-nappi")
        valikko-id (str id "-valinnat")
        sulje! (fn []
                 (reset! auki? false)
                 (some-> (aget nappi "current") .focus))]

    (fn [{:keys [teksti luokka aria-label disabled?]} sisalto]
      [:span.pf-v6-u-min-width {:id id :class luokka}
       [pudotusvalikko
        {:id valikko-id
         :isOpen @auki?
         :isScrollable true
         :role "menu"
         :shouldFocusFirstItemOnOpen true
         :onOpenChange #(reset! auki? %)
         :aria-labelledby nappi-id
         :popperProps {:preventOverflow true :maxWidth "100vw"}
         :toggle {:toggleRef nappi
                  :toggleNode (r/as-element
                                [valikkonappi
                                 {:id nappi-id
                                  :key nappi-id
                                  :ref nappi
                                  :variant "plainText"
                                  :size "sm"
                                  :title teksti
                                  :aria-label aria-label
                                  :aria-haspopup "menu"
                                  :aria-controls (when @auki? valikko-id)
                                  :isExpanded @auki?
                                  :isDisabled disabled?
                                  :onClick #(swap! auki? not)}
                                 teksti])}}

        (sisalto sulje!)]])))
