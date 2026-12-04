(ns harja.views.murupolku
  (:require [harja.pvm :as pvm]
            [harja.tiedot.hallintayksikot :as hal]
            [harja.tiedot.navigaatio :as nav]
            [harja.ui.pf-valikko :as pf-valikko]))

(defn- valintapolku [{:keys [id otsikko teksti valittu nykyinen? vaihda!]} vaihtoehdot]
  [:li.pf-v6-c-breadcrumb__item.pf-v6-u-min-width
   {:aria-current (when nykyinen? "location")}
   [:span.pf-v6-c-breadcrumb__item-divider {:aria-hidden true}
    [:span.livicon-chevron-right]]
   [pf-valikko/valikko
    {:id id
     :teksti teksti
     :aria-label (str otsikko ", " teksti)
     :luokka "pf-v6-c-breadcrumb__dropdown"
     :disabled? (empty? vaihtoehdot)}
    (fn [sulje!]
      [pf-valikko/valintalista {:aria-label otsikko}
       (for [[avain nimi arvo] vaihtoehdot]
         ^{:key avain}
         [pf-valikko/valinta {:teksti nimi
                              :valittu? (= avain valittu)
                              :valitse! #(do (sulje!) (vaihda! arvo))}])])]])

(defn- hallintayksikko [valittu]
  [valintapolku {:id "alasveto-hallintayksikko"
                 :otsikko "Elinvoimakeskus"
                 :teksti (or (:nimi valittu) "Valitse elinvoimakeskus")
                 :valittu (:id valittu)
                 :nykyinen? (and valittu (nil? @nav/valittu-urakka))
                 :vaihda! nav/valitse-hallintayksikko-varmistuksella!}
   (mapv (juxt :id :nimi identity) @hal/vaylamuodon-hallintayksikot)])

(defn- urakka []
  (let [valittu @nav/valittu-urakka
        nyt (pvm/nyt)
        urakat (->> @nav/suodatettu-urakkalista
                 (filter #(or (= (:id %) (:id valittu))
                            (pvm/jalkeen? (:loppupvm %) nyt)))
                 (sort-by :nimi))
        vaihtoehdot (into (if valittu [[:kaikki "Kaikki alueen urakat" nil]] [])
                      (map (juxt :id :nimi identity))
                      urakat)]
    [valintapolku {:id "alasveto-urakka"
                   :otsikko "Urakka"
                   :teksti (or (:nimi valittu)
                             (cond
                               @nav/urakka-haku-kaynnissa? "Haetaan urakoita…"
                               (empty? vaihtoehdot) "Ei urakoita"
                               :else "Valitse urakka"))
                   :valittu (:id valittu)
                   :nykyinen? (some? valittu)
                   :vaihda! nav/valitse-urakka-varmistuksella!}
     vaihtoehdot]))

(defn murupolku []
  (let [alue @nav/valittu-hallintayksikko]
    [:nav.murupolku.pf-v6-c-breadcrumb {:aria-label "Urakan murupolku"}
     [:ol.pf-v6-c-breadcrumb__list.pf-v6-u-m-0.pf-v6-u-p-0 {:role "list"}
      [:li.pf-v6-c-breadcrumb__item
       (if alue
         [:button.pf-v6-c-breadcrumb__link {:type "button"
                                            :on-click #(nav/valitse-hallintayksikko-varmistuksella! nil)}
          "Koko maa"]
         [:span.pf-v6-c-breadcrumb__link.pf-m-current {:aria-current "location"} "Koko maa"])]
      [hallintayksikko alue]
      (when alue [urakka])]]))
