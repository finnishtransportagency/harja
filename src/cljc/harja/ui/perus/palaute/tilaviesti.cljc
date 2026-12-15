(ns harja.ui.perus.palaute.tilaviesti
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

(def tilaviestin-roolit
  "Tilaviestin tila -> ARIA-rooli. Vain virhe keskeyttää ruudunlukijan (alert)."
  {:lataus "status"
   :onnistui "status"
   :virhe "alert"})

(defn tilaviesti
  "Lataus-, onnistumis- tai virhetila käyttöpaikan antamalla viestillä.

  Säiliö renderöidään aina, jotta ruudunlukija huomaa viestin muuttumisen. Tyhjä viesti ei näy."
  [{:keys [tila viesti data-cy luokka] :as asetukset}]
  (asetusvalidointi/varmista! :tilaviesti asetukset)
  [:p {:class (apurit/luokat "ui-tilaviesti" (str "ui-tilaviesti-" (name tila)) luokka)
       :role (tilaviestin-roolit tila)
       :data-cy data-cy}
   viesti])
