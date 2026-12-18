(ns harja.ui.perus.sisalto.tekstirooli
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

(def ^:private tekstiroolin-elementit {:kappale :p :rivi :span})

(defn tekstirooli
  "Turvallinen merkkijonona annettu teksti ilman ulkomarginaalia."
  [{:keys [teksti elementti data-cy luokka]
    :or {elementti :kappale}
    :as asetukset}]
  (asetusvalidointi/varmista! :tekstirooli asetukset)
  [(get tekstiroolin-elementit elementti)
   {:class (apurit/luokat "ui-tekstirooli"
              (sanasto/luokat {:tyyli :tekstityyli
                                :vari :tekstivari}
                asetukset)
              luokka)
    :data-cy data-cy}
   teksti])
