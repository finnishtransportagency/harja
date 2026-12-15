(ns harja.ui.perus.sisalto.merkki
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.sopimus :as sopimus]))

(defn merkki
  "Tekstimuotoinen tila- tai päätösmerkki jaetulla pintasävyllä."
  [{:keys [id teksti data-cy luokka] :as asetukset}]
  (sopimus/varmista! :merkki asetukset)
  [:span {:id id
          :class (apurit/luokat "ui-merkki"
                    (sanasto/luokat {:savy :savy :muoto :merkki-muoto} asetukset)
                    luokka)
          :data-cy (or data-cy id)}
   teksti])
