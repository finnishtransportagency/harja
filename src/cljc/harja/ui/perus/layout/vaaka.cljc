(ns harja.ui.perus.layout.vaaka
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

(defn vaaka
  "Asettaa elementit samalle riville ja hakee oletusvälin sekä tasaukset sanastosta"
  [{:keys [data-cy luokka vali rivita? tasaus ristitasaus]
    :or {rivita? false}
    :as asetukset} & lapset]
  (asetusvalidointi/varmista! :vaaka asetukset)
  (into [:div {:class (apurit/luokat "ui-vaaka"
                        (sanasto/luokka :vali vali)
                        (when rivita? "ui-vaaka-rivita")
                        (sanasto/luokka :paatasaus tasaus)
                        (sanasto/luokka :ristitasaus ristitasaus)
                        luokka)
               :data-cy data-cy}]
    lapset))
