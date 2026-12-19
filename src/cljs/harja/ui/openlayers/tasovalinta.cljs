(ns harja.ui.openlayers.tasovalinta
  "Openlayers komponentin tasojen valintakontrolli.
  Kaikille taustakarttatasoille, jotka ovat valittavissa, lisätään
  kartalle on/off ikoninappi, josta tason saa kytkettyä päälle tai pois"
  (:require [reagent.core :as r]
            [reagent.dom :as rdom]
            [ol.control.Control]))

(defn- control [content-component]
  (let [elt (js/document.createElement "span")
        _comp (rdom/render [content-component] elt)]
    (ol.control.Control. #js {:element elt})))

(defn- tasonappi [ikoni nakyvissa? nimi vaihda!]
  [:button.ol-layer-icon.klikattava
   {:title (str (if nakyvissa? "Piilota" "Näytä") " " nimi)
    :class (if nakyvissa? "ol-layer-icon-on" "ol-layer-icon-off")
    ;; OpenLayers pysäyttää klikkauksen ennen Reactia, joten kuunnellaan sitä suoraan napista
    :ref (fn [nappi]
           (when nappi
             (set! (.-onclick nappi) vaihda!)))}
   ikoni])

(defn tasovalinta
  "Tasovalinnan komponentti. Tekee openlayers kontrollin, jossa on on/off
  nappi kaikille valittaville tasoille."
  [ol3 layers geometry-layers]
  (let [a (r/atom 0) ; vain indikoimaan reagentille uudelleenpiirron tarve
        re-render! #(swap! a inc)]
    (control
      (fn []
        @a
        [:div.ol-control.ol-layer-icons
         (doall
           (keep-indexed
             (fn [layer-index {:keys [id icon nimi]}]
               (let [the-layer (.item (.getLayers ol3) layer-index)
                     visible? (.getVisible the-layer)]
                 (when (and icon id)
                   ^{:key layer-index}
                   [tasonappi
                    icon
                    visible?
                    nimi
                    #(do
                       (.setVisible the-layer (not (.getVisible the-layer)))
                       (re-render!))])))
             layers))

         (doall
           (keep-indexed
             (fn [layer-index {:keys [id icon nimi nakyvissa-atom]}]
               (when (and icon id nakyvissa-atom)
                 ^{:key layer-index}
                 [tasonappi
                  icon
                  @nakyvissa-atom
                  nimi
                  #(do
                     (swap! nakyvissa-atom not)
                     (re-render!))]))
             geometry-layers))]))))
