(ns harja.ui.perus.lomakkeet.suodatinrivi
  (:require [harja.ui.perus.apurit :as apurit]))

(defn suodatinrivi
  "Rivittyvä rivi suodattimille."
  [{:keys [data-cy luokka]} & suodattimet]
  (into [:div {:class (apurit/luokat "ui-suodatinrivi" luokka)
               :data-cy data-cy}]
    suodattimet))
