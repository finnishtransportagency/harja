(ns harja.ui.perus.sisalto.laatikko
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

(defn laatikko
  "Yleinen sisältölaatiko, jonka pinta, reuna, sisennys ja leveys ovat nimettyjä arvoja."
  [{:keys [data-cy luokka reuna] :or {reuna :ei} :as asetukset} & sisalto]
  (asetusvalidointi/varmista! :laatikko asetukset)
  (into [:div {:class (apurit/luokat "ui-laatikko"
                        (sanasto/luokat {:savy :savy
                                         :sisennys :sisennys
                                         :ylasisennys :ylasisennys
                                         :oikeasisennys :oikeasisennys
                                         :alasisennys :alasisennys
                                         :vasensisennys :vasensisennys
                                         :vali :vali
                                         :leveys :leveys}
                          asetukset)
                        (sanasto/luokka :reuna reuna)
                        luokka)
               :data-cy data-cy}]
    sisalto))
