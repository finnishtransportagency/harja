(ns harja.ui.perus.layout.ruudukko
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]))

(defn ruudukko
  "Responsiivinen 1–6-palstainen grid, joka tukee nimettyjä epäsymmetrisiä jakoja."
  [{:keys [data-cy luokka palstoja vali]
    :or {palstoja 2 vali :keski}
    :as asetukset} & lapset]
  {:pre [(and (integer? palstoja) (<= 1 palstoja 6))]}
  (into [:div {:class (apurit/luokat "ui-ruudukko"
                         (str "ui-ruudukko-palstoja-" palstoja)
                         (sanasto/luokat {:jako :ruudukko-jako} asetukset)
                         (sanasto/luokka :vali vali)
                         luokka)
               :data-cy data-cy}]
    lapset))
