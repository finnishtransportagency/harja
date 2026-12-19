(ns harja.ui.img-with-exif
  (:require [reagent.core :refer [atom]]

            [harja.tiedot.exif :as exif]
            [harja.ui.yleiset :refer [ajax-loader]]))

(defn- maarita-kuvan-luokat [optiot exif-orientaatio exif-luettu?]
  (if-not exif-luettu?
    (assoc optiot :class
      (str (:class optiot) " " "ladataan-exif-kuvaa"))
    (if exif-orientaatio
      (assoc optiot :class
        (str (:class optiot) " " "exif-" exif-orientaatio))
      optiot)))

(defn- kasittele-exif-tietojen-hakuvastaus! [exif-orientaatio-atom exif-luettu? exif-fn]
  (when-let [orientaatio (exif-fn "Orientation")]
    (reset! exif-orientaatio-atom orientaatio))
  (reset! exif-luettu? true))

(defn img-with-exif
  "Luo <img> kuvan, joka käännetään oikeaan orientaatioon lukemalla orientaatio kuvan EXIF-metadatasta
   ja asettamalla sitä vastaava CSS-luokka.

   Kuvan latauksen aikana näytetään ajax-loader, jottei latauksessa oleva kuva tule ensin ruudulle
   virheellisellä orientaatiolla.

   Optiot on mappi, joka annetaan <img> elementille."
  [_]
  ;; PENDING Joku kaunis päivä tätä komponenttia ei enää tarvita, vaan CSS:n
  ;; image-orientation toimii kaikkialla <3
  ;; Ks. http://caniuse.com/#feat=css-image-orientation
  (let [exif-orientaatio (atom nil)
        exif-luettu? (atom false)
        kasittele-exif! (partial kasittele-exif-tietojen-hakuvastaus! exif-orientaatio exif-luettu?)]
    (fn [{:keys [on-load] :as optiot}]
      [:span
       (when-not @exif-luettu?
         [ajax-loader])
       [:img (assoc (maarita-kuvan-luokat optiot @exif-orientaatio @exif-luettu?)
               :on-load (fn [event]
                          (when on-load
                            (on-load))
                          (exif/lue-kuvan-exif-tiedot (.-currentTarget event) kasittele-exif!)))]])))
