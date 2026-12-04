(ns harja.ui.perus.layout.vaaka
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]))

(def ^:private vaaka-tasaukset #{:alku :keskelle :loppu :valiin})
(def ^:private vaaka-ristitasaukset #{:alku :keskelle :loppu :venyta})

(defn vaaka
  "Vaakasuuntainen asettelu, joka omistaa lasten välit, rivityksen ja tasaukset.

  Väli on nimetty tokeni `:pieni`, `:keski` tai `:suuri`."
  [{:keys [data-cy luokka vali rivita? tasaus ristitasaus]
    :or {vali :keski rivita? false tasaus :alku ristitasaus :keskelle}} & lapset]
  {:pre [(boolean? rivita?)
         (vaaka-tasaukset tasaus)
         (vaaka-ristitasaukset ristitasaus)]}
  (into [:div {:class (apurit/luokat "ui-vaaka"
                         (sanasto/luokat :vali vali)
                         (when rivita? "ui-vaaka-rivita")
                         (str "ui-vaaka-tasaus-" (name tasaus))
                         (str "ui-vaaka-ristitasaus-" (name ristitasaus))
                         luokka)
               :data-cy data-cy}]
    lapset))
