(ns harja.ui.perus.lomakkeet.apurit
  (:require [clojure.string :as str]))

(defn kentan-attribuutit
  "Attribuutit, jotka komponentti antaa kentälle: id ja kuvaus-/virhe-yhteydet."
  [{:keys [id ohje virhe pakollinen? disabled?]}]
  (let [kuvaukset (cond-> []
                    ohje (conj (str id "-ohje"))
                    virhe (conj (str id "-virhe")))]
    (cond-> {:id id}
      (seq kuvaukset) (assoc :aria-describedby (str/join " " kuvaukset))
      virhe (assoc :aria-invalid true)
      pakollinen? (assoc :aria-required true)
      disabled? (assoc :disabled? true))))

(defn kentan-sisalto
  "Kenttä voi olla valmis hiccup tai funktio, joka saa komponentin johtamat attribuutit."
  [kentta attribuutit]
  (if (fn? kentta)
    (kentta attribuutit)
    kentta))

(defn otsikko-ja-pakollisuus [otsikko pakollinen?]
  [:<>
   otsikko
   (when pakollinen?
     [:span.ui-pakollinen {:aria-hidden true} " *"])])
