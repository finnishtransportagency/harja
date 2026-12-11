(ns harja.ui.perus.sisalto.merkki
  (:require [clojure.string :as str]
            [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]))

(defn merkki
  "Tekstimuotoinen tila- tai päätösmerkki jaetulla pintasävyllä."
  [{:keys [id teksti data-cy luokka] :as asetukset}]
  {:pre [(and (string? id) (not (str/blank? id)))
         (and (string? teksti) (not (str/blank? teksti)))]}
  [:span {:id id
          :class (apurit/luokat "ui-merkki"
                    (sanasto/luokat {:savy :savy :muoto :merkki-muoto} asetukset)
                    luokka)
          :data-cy (or data-cy id)}
   teksti])
