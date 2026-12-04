(ns harja.ui.perus.sisalto.laatikko
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]))

(defn laatikko
  "Yleinen sisältölaatiko, jonka pinta, reuna, sisennys ja leveys ovat nimettyjä arvoja."
  [{:keys [data-cy luokka reuna] :or {reuna :ei} :as asetukset} & sisalto]
  (into [:div {:class (apurit/luokat "ui-laatikko"
                         (sanasto/luokat {:savy :savy
                                          :sisennys :vali
                                          :leveys :kenttaleveys}
                           asetukset)
                         (sanasto/luokat "ui-laatikko-reuna" :savy reuna)
                         luokka)
               :data-cy data-cy}]
    sisalto))
