(ns harja.ui.perus.sisalto.tietolista
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]))

(defn tietolista
  "Semanttinen otsikko-arvo-lista. Vain nil-arvoiset rivit jätetään pois."
  [{:keys [rivit data-cy luokka otsikkoleveys tiivis? viivat?]
    :or {otsikkoleveys :keski tiivis? false viivat? true}
    :as asetukset}]
  {:pre [(vector? rivit)
         (every? #(and (map? %)
                    (contains? % :otsikko)
                    (some? (:otsikko %))
                    (contains? % :arvo)
                    (or (nil? (:sisennys %))
                        (sanasto/arvo? :vali (:sisennys %)))
                    (boolean? (:korostettu? % false)))
           rivit)
         (sanasto/arvo? :tietolista-otsikkoleveys otsikkoleveys)
         (boolean? tiivis?)
         (boolean? viivat?)]}
  (into [:dl {:class (apurit/luokat "ui-tietolista"
                       (sanasto/luokat {:otsikkoleveys :tietolista-otsikkoleveys
                                        :arvojen-tasaus :tekstintasaus}
                         asetukset)
                       (when tiivis? "ui-tietolista-tiivis")
                       (when-not viivat? "ui-tietolista-ilman-viivoja")
                       luokka)
              :data-cy data-cy}]
    (mapcat
      (fn [indeksi {:keys [otsikko arvo sisennys korostettu?]
                    :or {korostettu? false}}]
        (when (some? arvo)
          (let [riviluokat (apurit/luokat
                             (when sisennys
                               (apurit/luokat "ui-tietolista-rivi-sisennys"
                                 (sanasto/luokka :vali sisennys)))
                             (when korostettu? "ui-tietolista-rivi-korostettu"))]
            [^{:key (str "otsikko-" indeksi)}
             [:dt {:class (apurit/luokat "ui-tietolista-otsikko" riviluokat)} otsikko]
             ^{:key (str "arvo-" indeksi)}
             [:dd {:class (apurit/luokat "ui-tietolista-arvo" riviluokat)} arvo]])))
      (range)
      rivit)))
