(ns harja.ui.pf-valilehdet
  (:require [reagent.core :as r]
            [harja.ui.ikonit :as ikonit]))


(defn- vierityksen-tila [lista]
  (let [rivi (.-parentElement lista)
        tyyli (js/getComputedStyle rivi)
        rivin-sisaleveys (- (.-clientWidth rivi)
                           (js/parseFloat (.-paddingLeft tyyli))
                           (js/parseFloat (.-paddingRight tyyli)))
        sisallon-leveys (.-scrollWidth lista)
        vierityskohta (.-scrollLeft lista)]
    ;; Vertaa sisältöä riviin, sillä painikkeet kaventavat listaa ollessaan näkyvissä.
    {:ylivuoto? (> sisallon-leveys (inc rivin-sisaleveys))
     :edellisia? (> vierityskohta 1)
     :seuraavia? (> (- sisallon-leveys (.-clientWidth lista) vierityskohta) 1)}))


(defn- nayta-valittu-valilehti! [lista]
  (when-let [valittu (.querySelector lista ".pf-v6-c-tabs__item.pf-m-current .pf-v6-c-tabs__link")]
    (let [valitun-rajat (.getBoundingClientRect valittu)
          listan-rajat (.getBoundingClientRect lista)
          vasen (- (.-left valitun-rajat) (.-left listan-rajat))
          oikea (- (.-right valitun-rajat) (.-right listan-rajat))
          siirto (cond
                   (neg? vasen) vasen
                   (pos? oikea) oikea
                   :else 0)]
      (when-not (zero? siirto)
        (.scrollBy lista #js {:left siirto :behavior "instant"})))))


(defn- vierityspainike [lista edellinen? vieritettavissa?]
  [:div.pf-v6-c-tabs__scroll-button
   [:button.pf-v6-c-button.pf-m-plain
    {:type "button"
     :aria-label (if edellinen? "Vieritä välilehtiä vasemmalle" "Vieritä välilehtiä oikealle")
     :disabled (not vieritettavissa?)
     :on-click (fn [_]
                 (let [lista @lista
                       suunta (if edellinen? -1 1)]
                   (.scrollBy lista #js {:left (* suunta (.-clientWidth lista))})))}
    [:span.pf-v6-c-button__icon {:aria-hidden true}
     (if edellinen? (ikonit/livicon-chevron-left) (ikonit/livicon-chevron-right))]]])


(defn vieritettavat-valilehdet
  "PatternFlyn vaakasuora välilehtirivi. :list-attrs välitetään listalle ja
  :active-key vastaa valittua välilehteä, joka merkitään listalla luokalla pf-m-current."
  [_ _]
  (let [lista (volatile! nil)
        aseta-lista! #(vreset! lista %)
        tila (r/atom {})
        paivita-vieritys! (fn []
                            (when-let [lista @lista]
                              (let [uusi-tila (vierityksen-tila lista)]
                                (when (not= @tila uusi-tila)
                                  (reset! tila uusi-tila)))))
        nayta-valittu! (fn []
                         (when-let [lista @lista]
                           (nayta-valittu-valilehti! lista)
                           (paivita-vieritys!)))
        koon-seuranta (js/ResizeObserver. (fn [_ _] (nayta-valittu!)))]

    (r/create-class
      {:display-name "vieritettavat-valilehdet"
       :component-did-mount (fn [_]
                              (.observe koon-seuranta @lista)
                              (.observe koon-seuranta (.-parentElement @lista))
                              (nayta-valittu!))

       :component-did-update (fn [this vanhat-args]
                               (let [vanha-avain (:active-key (second vanhat-args))
                                     uusi-avain (:active-key (second (r/argv this)))]
                                 (if (= vanha-avain uusi-avain)
                                   (paivita-vieritys!)
                                   (nayta-valittu!))))

       :component-will-unmount (fn [_] (.disconnect koon-seuranta))

       :reagent-render (fn [{:keys [as class list-attrs] :or {as :div} :as attrs} sisalto]
                         (let [{:keys [ylivuoto? edellisia? seuraavia?]} @tila]
                           [as (-> attrs
                                 (dissoc :as :list-attrs :active-key)
                                 (assoc :class (str "pf-v6-c-tabs " class (when ylivuoto? " pf-m-scrollable"))))

                            (when ylivuoto?
                              [vierityspainike lista true edellisia?])

                            (into [:ul.pf-v6-c-tabs__list.ei-marginia.ei-paddingia
                                   (assoc list-attrs
                                     :key "valilehtilista"
                                     :ref aseta-lista!
                                     :on-scroll (fn [_] (paivita-vieritys!)))]
                              sisalto)

                            (when ylivuoto?
                              [vierityspainike lista false seuraavia?])]))})))
