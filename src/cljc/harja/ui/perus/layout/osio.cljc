(ns harja.ui.perus.layout.osio
  (:require [clojure.string :as str]
            [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]))

(defn osio
  "Otsikollinen, semanttinen sisältöalue. Käyttöpaikka antaa vakaan id:n."
  [{:keys [id otsikko otsikkotaso vali data-cy luokka]
    :or {otsikkotaso 2 vali :keski}} & sisalto]
  {:pre [(and (string? id) (not (str/blank? id)))
         (some? otsikko)
         (and (integer? otsikkotaso) (<= 1 otsikkotaso 6))]}
  (let [otsikko-id (str id "-otsikko")
        otsikkotagi (keyword (str "h" otsikkotaso))]
    [:section {:id id
               :class (apurit/luokat "ui-osio" (sanasto/luokka :vali vali) luokka)
               :aria-labelledby otsikko-id
               :data-cy (or data-cy id)}
     [otsikkotagi {:id otsikko-id :class "ui-osio-otsikko"} otsikko]
     (when (seq sisalto)
       (into [:div {:class "ui-osio-sisalto"}] sisalto))]))
