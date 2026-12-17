(ns harja.ui.perus.layout.ruudukko
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

(defn ruudukko
  "Responsiivinen 1–6-palstainen grid, joka tukee nimettyjä epäsymmetrisiä jakoja."
  [{:keys [data-cy luokka palstoja vali]
    :or {palstoja 2 vali :keski}
    :as asetukset} & lapset]
  (asetusvalidointi/varmista! :ruudukko asetukset)
  (into [:div {:class (apurit/luokat "ui-ruudukko"
                        (str "ui-ruudukko-palstoja-" (int palstoja))
                        (sanasto/luokat {:jako :ruudukko-jako} asetukset)
                        (sanasto/luokka :vali vali)
                        luokka)
               :data-cy data-cy}]
    lapset))
