(ns harja.ui.perus.lomakkeet.suodatinrivi
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

(defn suodatinrivi
  "Rivittyvä rivi suodattimille."
  [{:keys [data-cy luokka] :as asetukset} & suodattimet]
  (asetusvalidointi/varmista! :suodatinrivi asetukset)
  (into [:div {:class (apurit/luokat "ui-suodatinrivi" luokka)
               :data-cy data-cy}]
    suodattimet))
