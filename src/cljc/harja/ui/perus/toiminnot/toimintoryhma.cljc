(ns harja.ui.perus.toiminnot.toimintoryhma
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

(defn toimintoryhma
  "Ryhmittelee käyttöpaikan toimintopainikkeet."
  [{:keys [data-cy luokka] :as asetukset} & toiminnot]
  (asetusvalidointi/varmista! :toimintoryhma asetukset)
  (into [:div {:class (apurit/luokat "ui-toimintoryhma" luokka)
               :data-cy data-cy}]
    toiminnot))
