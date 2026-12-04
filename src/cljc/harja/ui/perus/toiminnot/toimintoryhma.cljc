(ns harja.ui.perus.toiminnot.toimintoryhma
  (:require [harja.ui.perus.apurit :as apurit]))

(defn toimintoryhma
  "Ryhmittelee käyttöpaikan toimintopainikkeet."
  [{:keys [data-cy luokka]} & toiminnot]
  (into [:div {:class (apurit/luokat "ui-toimintoryhma" luokka)
               :data-cy data-cy}]
    toiminnot))
