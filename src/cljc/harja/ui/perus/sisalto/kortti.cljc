(ns harja.ui.perus.sisalto.kortti
  (:require [clojure.string :as str]
            [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.sisalto.merkki :as merkki]))

(def ^:private kortti-merkki-avaimet #{:teksti :savy :muoto})
(def ^:private kortti-merkki-sijainnit #{:oikealle :otsikon-jalkeen})

(defn kortti
  "Kokoava sisältöalue otsakkeelle, sisällölle, valinnaiselle toiminnolle ja alatunnisteelle.

  Avattava kortti on kontrolloitu: käyttöpaikka omistaa `:auki?`-tilan ja saa uuden arvon
  `:vaihda-fn`-callbackilta."
  [{:keys [id otsikko otsikkotaso kuvaus toiminto alatunniste data-cy luokka
           avattava? auki? vaihda-fn reuna sisennys vali merkki-sijainti]
    merkki-asetukset :merkki
    :or {sisennys :keski
         vali :keski
         otsikkotaso 3
         avattava? false
         reuna :ei
         merkki-sijainti :oikealle} :as asetukset} & sisalto]
  {:pre [(and (string? id) (not (str/blank? id)))
         (and (integer? otsikkotaso) (<= 1 otsikkotaso 6))
         (sanasto/arvo? :sisennys sisennys)
         (sanasto/arvo? :vali vali)
         (boolean? avattava?)
         (kortti-merkki-sijainnit merkki-sijainti)
         (or (nil? merkki-asetukset)
             (and (map? merkki-asetukset)
                  (every? kortti-merkki-avaimet (keys merkki-asetukset))
                  (string? (:teksti merkki-asetukset))))
         (or (not avattava?)
             (and (some? otsikko)
                  (boolean? auki?)
                  (fn? vaihda-fn)))]}
  (let [otsikko-id (when otsikko (str id "-otsikko"))
        otsikkotagi (keyword (str "h" otsikkotaso))
        avauspainike-id (when avattava? (str id "-avauspainike"))
        sisalto-id (str id "-sisalto")
        data-cy-avaus (when avattava? (str (or data-cy id) "-avauspainike"))
        merkki-otsikon-jalkeen? (and merkki-asetukset
                                     otsikko
                                     (= :otsikon-jalkeen merkki-sijainti))
        merkki-elementti (when merkki-asetukset
                           [merkki/merkki (merge {:id (str id "-merkki")
                                           :data-cy (str (or data-cy id) "-merkki")}
                                     merkki-asetukset)])
        otsikko-elementti (when otsikko
                            [otsikkotagi {:id otsikko-id :class "ui-kortti-otsikko"}
                             (if avattava?
                               [:button {:id avauspainike-id
                                         :type "button"
                                         :class "ui-kortti-avauspainike"
                                         :aria-expanded auki?
                                         :aria-controls sisalto-id
                                         :data-cy data-cy-avaus
                                         :on-click (fn [_] (vaihda-fn (not auki?)))}
                                [:span {:class "ui-kortti-avausikoni"
                                        :aria-hidden true}
                                 [:img {:class "ui-kortti-avausikoni-kuva"
                                        :src (str "images/harja-icons/navigation/"
                                               (if auki? "up" "down")
                                               ".svg")
                                        :alt ""
                                        :aria-hidden true}]]
                                otsikko]
                               otsikko)])]
    [:article {:id id
               :class (apurit/luokat "ui-kortti"
                         (sanasto/luokat {:savy :savy :reuna :reuna
                                          :sisennys :sisennys :vali :vali}
                                         asetukset)
                         (when avattava? "ui-kortti-avattava")
                         (when avattava? (if auki? "ui-kortti-auki" "ui-kortti-kiinni"))
                         (when merkki-otsikon-jalkeen? "ui-kortti-merkki-otsikon-jalkeen")
                         luokka)
               :aria-labelledby otsikko-id
               :data-cy (or data-cy id)}
     (when (or otsikko kuvaus toiminto merkki-asetukset)
       [:header {:class "ui-kortti-otsake"}
        [:div {:class "ui-kortti-otsake-sisalto"}
         (if merkki-otsikon-jalkeen?
           [:div {:class "ui-kortti-otsikkorivi"}
            otsikko-elementti
            merkki-elementti]
           otsikko-elementti)
         (when kuvaus
           [:p {:class "ui-kortti-kuvaus"} kuvaus])]
        (when (or toiminto (and merkki-asetukset (not merkki-otsikon-jalkeen?)))
          [:div {:class "ui-kortti-toiminto"}
           (when-not merkki-otsikon-jalkeen?
             merkki-elementti)
           toiminto])])
     (into [:div {:id sisalto-id
                  :class "ui-kortti-sisalto"
                  :hidden (and avattava? (not auki?))}]
       sisalto)
     (when alatunniste
       [:footer {:class "ui-kortti-alatunniste"} alatunniste])]))
