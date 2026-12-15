(ns harja.ui.perus.sisalto.koodi
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

(defn koodi
  "Esilaskettu koodi- tai rakennetekstilohko. Teksti näytetään sellaisenaan, eikä HTML:ää tulkita.
  Pitkä rivi rullautuu lohkon sisällä, ja lohko omistaa vain sisäänsä."
  [{:keys [teksti data-cy luokka] :as asetukset}]
  (asetusvalidointi/varmista! :koodi asetukset)
  [:pre {:class (apurit/luokat "ui-koodi" luokka)
         :data-cy data-cy}
   [:code teksti]])
