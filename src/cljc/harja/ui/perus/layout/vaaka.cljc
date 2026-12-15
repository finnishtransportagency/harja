(ns harja.ui.perus.layout.vaaka
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

(defn vaaka
  "Vaakasuuntainen asettelu, joka omistaa lasten välit, rivityksen ja tasaukset.

  Väli on nimetty tokeni `:pieni`, `:keski` tai `:suuri`."
  [{:keys [data-cy luokka vali rivita? tasaus ristitasaus]
    :or {vali :keski rivita? false}
    :as asetukset} & lapset]
  (asetusvalidointi/varmista! :vaaka asetukset)
  (into [:div {:class (apurit/luokat "ui-vaaka"
                        (sanasto/luokka :vali vali)
                        (when rivita? "ui-vaaka-rivita")
                        (sanasto/luokka :paatasaus tasaus)
                        (sanasto/luokka :ristitasaus ristitasaus)
                        luokka)
               :data-cy data-cy}]
    lapset))
