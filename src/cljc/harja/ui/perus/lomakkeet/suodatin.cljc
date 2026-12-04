(ns harja.ui.perus.lomakkeet.suodatin
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.lomakkeet.apurit :as lomake-apurit]
            [harja.ui.perus.sanasto :as sanasto]))

(defn suodatin
  "Suodattimen label ja kenttä. Otsikko on valinnainen, esim. checkboxilla label on kentän oma.

  Kenttä on hiccup tai funktio, joka saa `{:id ...}`."
  [{:keys [otsikko id data-cy luokka] :as asetukset} kentta]
  [:div {:class (apurit/luokat "ui-suodatin"
                  (sanasto/luokat {:leveys :kenttaleveys} asetukset)
                  (when-not otsikko "ui-suodatin-ilman-otsikkoa")
                  luokka)
         :data-cy (or data-cy id)}
   (when otsikko
     [:label {:for id} otsikko])
   (lomake-apurit/kentan-sisalto kentta {:id id})])
