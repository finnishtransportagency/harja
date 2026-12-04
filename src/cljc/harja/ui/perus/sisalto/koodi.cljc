(ns harja.ui.perus.sisalto.koodi
  (:require [harja.ui.perus.apurit :as apurit]))

(defn koodi
  "Esilaskettu koodi- tai rakennetekstilohko. Teksti näytetään sellaisenaan, eikä HTML:ää tulkita.
  Pitkä rivi rullautuu lohkon sisällä, ja lohko omistaa vain sisäänsä."
  [{:keys [teksti data-cy luokka]}]
  {:pre [(string? teksti)]}
  [:pre {:class (apurit/luokat "ui-koodi" luokka)
         :data-cy data-cy}
   [:code teksti]])
