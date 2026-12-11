(ns harja.ui.perus.layout.pino
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]))

(defn pino
  "Pystysuuntainen asettelu, joka omistaa lasten väliset välit.

  Väli on nimetty tokeni `:pieni`, `:keski` tai `:suuri`."
  [{:keys [data-cy luokka vali]
    :or {vali :keski}} & lapset]
  (into [:div {:class (apurit/luokat "ui-pino" (sanasto/luokka :vali vali) luokka)
               :data-cy data-cy}]
    lapset))
