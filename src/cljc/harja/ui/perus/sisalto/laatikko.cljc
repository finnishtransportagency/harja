(ns harja.ui.perus.sisalto.laatikko
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

(defn laatikko
  "Yleinen sisältölaatikko, jonka pinta, reuna, sisennys ja leveys ovat nimettyjä arvoja."
  [{:keys [data-cy luokka] :as asetukset} & sisalto]
  (asetusvalidointi/varmista! :laatikko asetukset)
  (into [:div {:class (apurit/luokat "ui-laatikko"
                         (sanasto/luokat {:savy :savy
                                          :sisennys :sisennys
                                          :vali :vali
                                          :leveys :leveys
                                          :reuna :reuna}
                           asetukset)
                         luokka)
               :data-cy data-cy}]
    sisalto))
