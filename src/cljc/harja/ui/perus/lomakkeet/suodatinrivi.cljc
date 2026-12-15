(ns harja.ui.perus.lomakkeet.suodatinrivi
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sopimus :as sopimus]))

(defn suodatinrivi
  "Rivittyvä rivi suodattimille."
  [{:keys [data-cy luokka] :as asetukset} & suodattimet]
  (sopimus/varmista! :suodatinrivi asetukset)
  (into [:div {:class (apurit/luokat "ui-suodatinrivi" luokka)
               :data-cy data-cy}]
    suodattimet))
