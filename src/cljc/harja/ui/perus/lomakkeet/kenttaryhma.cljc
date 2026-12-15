(ns harja.ui.perus.lomakkeet.kenttaryhma
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.lomakkeet.apurit :as lomake-apurit]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

(defn kenttaryhma
  "Ryhmittelee labelin, kentän sekä valinnaisen ohjeen ja virheen.

  Kenttä on hiccup tai funktio, joka saa attribuutit `:id`, `:aria-describedby`, `:aria-invalid`,
  `:aria-required` ja `:disabled?`. Kentän pitää käyttää annettua id:tä, jotta label ja ohje
  yhdistyvät siihen. Arvo ei kuulu callback-sopimukseen: kenttä käyttää käyttöpaikan omaa arvoa
  tai callbackia."
  [{:keys [otsikko id ohje virhe pakollinen? data-cy luokka] :as asetukset} kentta]
  (asetusvalidointi/varmista! :kenttaryhma asetukset)
  [:div {:class (apurit/luokat "ui-kenttaryhma"
                  (sanasto/luokat {:leveys :leveys} asetukset)
                  luokka)
         :data-cy (or data-cy id)}
   [:label {:for id} (lomake-apurit/otsikko-ja-pakollisuus otsikko pakollinen?)]
   (lomake-apurit/kentan-sisalto kentta (lomake-apurit/kentan-attribuutit asetukset))
   (when ohje
     [:p.ui-ohje {:id (str id "-ohje")} ohje])
   (when virhe
     [:p.ui-virhe {:id (str id "-virhe") :role "alert"} virhe])])
