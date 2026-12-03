(ns harja.views.hallinta.tyokalut.kayttoliittyma-inventaario
  (:require [tuck.core :refer [tuck]]

            [harja.ui.napit :as napit]
            [harja.ui.komponentti :as komp]
            [harja.tiedot.urakka.urakka :as urakka-tila]
            [harja.domain.kayttoliittyma-inventaario :as inventaario]
            [harja.tiedot.hallinta.tyokalut.kayttoliittyma-inventaario :as tiedot]))


(def ^:private ryhmat
  [[:nakymat "Näkymät"]
   [:komponentit "Yhteiset komponentit"]
   [:modaalit "Modaalit"]
   [:nakymakohtaiset-komponentit "Näkymäkohtaiset komponentit"]])


(defn- maara [kohteet tarkistetut haku]
  (str (when (= haku :onnistui)
         (str
           "Tarkistettu " (count (filter #(contains? tarkistetut (:id %)) kohteet)) " / "))
    (count kohteet) " kohdetta"))


(defn- kohderivi [e!
                  {:keys [haku tarkistetut tallennetaan tallennusvirheet]}
                  {:keys [id nimi sijainti]}]

  (let [tallennus-kaynnissa? (contains? tallennetaan id)
        sijainti-id (str "inventaario-sijainti-" id)]
    [:li
     [:label.body-text.kayttoliittyma-inventaario-kohde
      [:input {:type "checkbox"
               :aria-label nimi
               :aria-describedby (when (seq sijainti) sijainti-id)
               :aria-disabled (when tallennus-kaynnissa? true)
               :checked (contains? tarkistetut id)
               :disabled (not= haku :onnistui)
               :on-change #(e! (tiedot/->TallennaTarkistus id (.. % -target -checked)))}]

      [:span
       [:strong nimi]
       (when (seq sijainti)
         [:<>
          [:span.small-caption {:aria-hidden true} " · "]
          [:span.small-caption {:id sijainti-id} sijainti]])]]

     (when tallennus-kaynnissa?
       [:div.small-caption.kayttoliittyma-inventaario-tila {:role "status"} "Tallennetaan…"])

     (when (contains? tallennusvirheet id)
       [:div.kayttoliittyma-inventaario-tila {:role "alert"}
        "Merkintää ei voitu tallentaa. Yritä uudelleen."])]))


(defn- inventaariolista [e! {:keys [haku tarkistetut] :as app}]
  (let [kohteet inventaario/kohteet
        kohteet-ryhmittain (group-by :ryhma kohteet)]
    [:div.kayttoliittyma-inventaario
     [:div.kayttoliittyma-inventaario-otsikko
      [:h2 "Käyttöliittymäinventaario"]
      [:span.small-caption {:aria-live "polite"} (maara kohteet tarkistetut haku)]]

     (case haku
       :epaonnistui
       [:div
        [:p {:role "alert"} "Tallennettuja merkintöjä ei voitu hakea."]
        [napit/yleinen-toissijainen "Yritä uudelleen" #(e! (tiedot/->HaeTiedot))]]

       :kaynnissa
       [:p {:role "status"} "Haetaan tallennettuja merkintöjä…"]

       nil)

     (for [[ryhma otsikko] ryhmat
           :let [ryhman-kohteet (get kohteet-ryhmittain ryhma)]]
       ^{:key ryhma}
       [:details
        [:summary
         [:span otsikko]
         [:span.small-caption (maara ryhman-kohteet tarkistetut haku)]]
        [:ul.list-unstyled.kayttoliittyma-inventaario-lista {:role "list"}

         (for [{:keys [id] :as kohde} ryhman-kohteet]
           ^{:key id}
           [kohderivi e! app kohde])]])]))


(defn- kayttoliittyma-inventaario* [e! _app]
  (komp/luo
    (komp/sisaan #(e! (tiedot/->HaeTiedot)))
    inventaariolista))


(defn kayttoliittyma-inventaario []
  [tuck urakka-tila/hallinta-kayttoliittyma-inventaario kayttoliittyma-inventaario*])
