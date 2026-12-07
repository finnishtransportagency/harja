(ns harja.ui.pf-valilehdet
  (:require [reagent.core :as r]
            [reagent.dom :as rdom]
            [patternfly.react]))


(def ^:private valilehtikomponentti
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "Tabs")))

(def valilehti
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "Tab")))

(def valilehden-otsikko
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "TabTitleText")))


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


(defn valilehdet
  "PatternFlyn välilehdet. Pitää valitun välilehden näkyvissä myös säiliön koon muuttuessa."
  [_ _]
  (let [lista (volatile! nil)
        nayta-valittu! (fn []
                         (when-let [lista @lista]
                           (nayta-valittu-valilehti! lista)))
        koon-seuranta (js/ResizeObserver.
                        (fn [_ _]
                          (nayta-valittu!)
                          (when-let [lista @lista]
                            ;; Päivitä kirjaston painikkeet myös sivupalkin muuttaessa leveyttä.
                            (.dispatchEvent lista (js/Event. "scroll")))))]

    (r/create-class
      {:display-name "valilehdet"
       :component-did-mount (fn [this]
                              (let [rivi (rdom/dom-node this)]
                                (vreset! lista (.querySelector rivi ".pf-v6-c-tabs__list"))
                                (.observe koon-seuranta @lista)
                                (.observe koon-seuranta rivi)
                                (nayta-valittu!)))

       :component-did-update (fn [this vanhat-args]
                               (when (not=
                                       (:activeKey (second vanhat-args))
                                       (:activeKey (second (r/argv this))))
                                 (nayta-valittu!)))

       :component-will-unmount (fn [_] (.disconnect koon-seuranta))

       :reagent-render (fn [asetukset sisalto]
                         [valilehtikomponentti asetukset sisalto])})))
