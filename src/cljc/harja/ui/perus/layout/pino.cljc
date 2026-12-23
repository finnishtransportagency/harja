(ns harja.ui.perus.layout.pino
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

(defn pino
  "Asettaa elementit allekkain ja hakee niiden oletusvälin :vali-sanastosta"
  [{:keys [data-cy luokka vali] :as asetukset} & lapset]
  (asetusvalidointi/varmista! :pino asetukset)
  (into [:div {:class (apurit/luokat "ui-pino" (sanasto/luokka :vali vali) luokka)
               :data-cy data-cy}]
    lapset))
