(ns harja.ui.perus.layout.osio
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

(defn osio
  "Otsikollinen, semanttinen sisältöalue. Käyttöpaikka antaa vakaan id:n."
  [{:keys [id otsikko otsikkotaso vali data-cy luokka]
    :or {otsikkotaso 2}
    :as asetukset} & sisalto]
  (asetusvalidointi/varmista! :osio asetukset)
  (let [otsikko-id (str id "-otsikko")
        otsikkotagi (keyword (str "h" (int otsikkotaso)))]
    [:section {:id id
               :class (apurit/luokat "ui-osio" (sanasto/luokka :vali vali) luokka)
               :aria-labelledby otsikko-id
               :data-cy (or data-cy id)}
     [otsikkotagi {:id otsikko-id :class "ui-osio-otsikko"} otsikko]
     ;; Jos sisältönä on vain nil tai false, tyhjä div jättäisi otsikon alle turhan välin
     (when (some identity sisalto)
       (into [:div {:class "ui-osio-sisalto"}] sisalto))]))
