(ns harja.ui.perus.layout.sailio
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

(defn sailio
  "Rajaa sivusisällön leveyden ja vaakasuuntaisen sisäreunan nimettyjen tokenien avulla.

  Kun `keskita?` on tosi, säiliö keskitetään vaakasuunnassa. Oletuksena se ei aseta marginaaleja."
  [{:keys [data-cy luokka leveys sisareuna keskita?]
    :or {leveys :suuri sisareuna :keski keskita? false}
    :as asetukset} & sisalto]
  (asetusvalidointi/varmista! :sailio asetukset)
  (into [:div {:class (apurit/luokat "ui-sailio"
                         (sanasto/luokka :sailio-leveys leveys)
                         (sanasto/luokka :vali sisareuna)
                         (when keskita? "ui-sailio-keskita")
                         luokka)
               :data-cy data-cy}]
    sisalto))
