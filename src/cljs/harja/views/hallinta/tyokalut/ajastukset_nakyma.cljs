(ns harja.views.hallinta.tyokalut.ajastukset-nakyma
  "Työkalu kaikkien yöllisten ja muiden ajastusten käynnistämiseen käsin."
  (:require [harja.ui.debug :as debug]
            [tuck.core :refer [tuck]]
            [harja.domain.oikeudet :as oikeudet]
            [harja.pvm :as pvm]
            [harja.ui.komponentti :as komp]
            [harja.ui.napit :as napit]
            [harja.ui.yleiset :refer [livi-pudotusvalikko ajax-loader-pieni]]
            [harja.tiedot.hallinta.tyokalut.ajastukset-tiedot :as ajastukset-tiedot]))

(defn- ajon-tila-teksti [{:keys [kaynnissa? viimeisin-yritys]}]
  (cond
    kaynnissa? "Ajo käynnissä"
    (nil? viimeisin-yritys) "Ajoa ei ole vielä tehty"
    (true? (:onnistunut viimeisin-yritys)) "Onnistui"
    (false? (:onnistunut viimeisin-yritys)) "Epäonnistui"
    :else "Ajo käynnissä"))

(defn- tieturvallisuuspeiton-ajo [e! {:keys [haku-kaynnissa?
                                            kaynnissa?
                                            urakat
                                            valittu-urakka-id
                                            valittu-hoitovuosi
                                            erankoko
                                            laskettavia-yhteensa
                                            laskettavia-jaljella
                                            viimeisin-yritys
                                            viimeisin-onnistunut
                                            virheviesti]}]
  (let [valittu-urakka (first (filter #(= valittu-urakka-id (:id %)) urakat))
        erankoko-kelvollinen? (<= 1 (or erankoko 0) 1000)
        voi-ajaa? (and valittu-urakka-id
                       valittu-hoitovuosi
                       erankoko-kelvollinen?
                       (not kaynnissa?))]
    [:section {:data-cy "tieturvallisuuspeiton-paivitys"
               :style {:display "flex"
                       :flex-direction "column"
                       :gap "1rem"}}
     [:h3 "Tieturvallisuuspeiton päivitys"]
     [:div "Automaattiajo: Joka yö klo 02.30"]
     (if haku-kaynnissa?
       [ajax-loader-pieni "Haetaan ajotietoja..."]
       [:div {:style {:display "flex"
                      :flex-direction "column"
                      :gap "0.5rem"}}
        [:div {:data-cy "tieturvallisuuspeiton-viimeisin-onnistunut"}
         [:strong "Viimeisin onnistunut ajo: "]
         (if viimeisin-onnistunut
           (str (pvm/pvm-aika (:valmistunut viimeisin-onnistunut))
                ", " (:kasitelty-maara viimeisin-onnistunut)
                " käsiteltyä jaksoa")
           "Ajoa ei ole vielä tehty")]
        [:div {:data-cy "tieturvallisuuspeiton-viimeisin-yritys"}
         [:strong "Viimeisin yritys: "]
         (ajon-tila-teksti
           {:kaynnissa? kaynnissa?
            :viimeisin-yritys viimeisin-yritys})
         (when (:valmistunut viimeisin-yritys)
           (str " (" (pvm/pvm-aika (:valmistunut viimeisin-yritys)) ")"))
         (when (some? (:kasitelty-maara viimeisin-yritys))
           (str ", " (:kasitelty-maara viimeisin-yritys) " käsiteltyä jaksoa"))]
        (when-let [viesti (:virheviesti viimeisin-yritys)]
          [:div {:data-cy "tieturvallisuuspeiton-palvelinvirhe"} viesti])
        (when virheviesti
          [:div {:data-cy "tieturvallisuuspeiton-yleinen-virhe"} virheviesti])
        (when (some? laskettavia-yhteensa)
          [:div {:data-cy "tieturvallisuuspeiton-laskettavat"}
           [:strong "Laskettavia jaksoja: "]
           laskettavia-yhteensa])
        (when (some? laskettavia-jaljella)
          [:div {:data-cy "tieturvallisuuspeiton-jaljella"}
           [:strong "Seuraaviin ajoihin jäi: "]
           laskettavia-jaljella])])
     [:div {:style {:display "flex"
                    :flex-wrap "wrap"
                    :align-items "flex-end"
                    :gap "1rem"}}
      [:div {:data-cy "tieturvallisuuspeiton-urakkarajaus"}
       [:label {:style {:display "block"}} "Urakka"]
       [livi-pudotusvalikko
        {:data-cy "tieturvallisuuspeiton-urakkavalinta"
         :elementin-id "tieturvallisuuspeiton-urakka"
         :valinta valittu-urakka
         :format-fn #(or (:nimi %) "Valitse urakka")
         :valitse-fn #(e! (ajastukset-tiedot/->ValitseTieturvallisuuspeitonUrakka (:id %)))
         :disabled kaynnissa?
         :vayla-tyyli? true}
        urakat]]
      [:div {:data-cy "tieturvallisuuspeiton-hoitovuosisuodatus"}
       [:label {:style {:display "block"}} "Hoitovuosi"]
       [livi-pudotusvalikko
        {:data-cy "tieturvallisuuspeiton-hoitovuosi"
         :elementin-id "tieturvallisuuspeiton-hoitovuosi"
         :valinta valittu-hoitovuosi
         :format-fn #(if %
                       (pvm/hoitokausi-str-alkuvuodesta %)
                       "Valitse hoitovuosi")
         :valitse-fn #(e! (ajastukset-tiedot/->ValitseTieturvallisuuspeitonHoitovuosi %))
         :disabled (or kaynnissa? (nil? valittu-urakka))
         :vayla-tyyli? true}
        (or (:hoitovuodet valittu-urakka) [])]]
      [:div {:data-cy "tieturvallisuuspeiton-erankoko"
             :style {:display "flex"
                     :flex-direction "column"}}
       [:label "Erän koko"]
       [:input {:data-cy "tieturvallisuuspeiton-erankoko-kentta"
                :type "number"
                :min 1
                :max 1000
                :step 1
                :value (or erankoko "")
                :disabled kaynnissa?
                :on-change #(e!
                              (ajastukset-tiedot/->ValitseTieturvallisuuspeitonErankoko
                                (let [arvo (.-value (.-target %))]
                                  (when (seq arvo)
                                    (js/parseInt arvo 10)))))}]]
      [napit/tallenna
       "Aja päivitys"
       #(e! (ajastukset-tiedot/->AjaTieturvallisuuspeitto))
       {:data-cy "aja-tieturvallisuuspeitto"
        :disabled (not voi-ajaa?)
        :tallennus-kaynnissa? kaynnissa?}]]]))

(defn ajastukset-listattuna [e! app]
  [:div
   [tieturvallisuuspeiton-ajo e! (:tieturvallisuuspeitto app)]

   [:div.row
    [:div.col-md-6
     [:h3 "Suunniteltujen kustannusten siirto toteumiksi"]]]

   [:div.row
    [:div.col-md-6 "Harjassa on kolmenlaisia suunniteltuja (eli budjetoituja) kustannuksia, joista ei tehdä erillistä kulua. Reilusti suurin osa
   suunnitelluista summista (budjetoidut summat) tehdään kuluna harjaan. Näitä ovat mm. Hankinnat, Rahavaraukset.
   Johto- ja hallintokorvaukset, Erillishankinnat ja Hoidonjohtopalkkiot on sellaisia suunniteltuja kuluja (budjetoituja kuluja), joista ei koskaan tehdä kuluja.
   Ne lasketaan kuluksi automaattisesti. Ne löytyy siis maksueriltä, kustannusten seurannasta, välikatselmuksesta yms.
   Jotta ne voidaan löytää noissa näkymissä, ne täytyy siirtää kustannusarvoitu_tyo ja johto_ja_hallintokorvaus tauluista toteutuneet_kustannukset -tauluun.
   Tuo siirto tapahtuu automaattiesti joka kuukausi 10. päivä. Jos haluat siirtää nuo kustannukset heti, voit käynnistää tämän ajon."]]
   [:div.row {:style {:margin-top "1rem"}}
    [:div.col-md-6
     (if (:kustannusarvioidut-tyot-toteumiksi-kaynnissa app)
       [:div "Ajo käynnissä"]
       [:div [napit/tallenna "Siirrä suunnitellut kustannukset toteumiksi"
              #(e! (ajastukset-tiedot/->AjaKustannusarvioidutTyotToteumiksi))]])]]

   [:div.row
    [:div.col-md-6
     [:h3 "Maksuerien alustus hoidon urakoille"]]]
   [:div.row
    [:div.col-md-6
     "Hoidon urakoille luodaan maksuerät Sampo-integraation yhteydessä. Joskus integraatio ei ole käynnissä (esim. lokaalisti testatessa)
     tai integraatiossa on ollut ongelmia, jolloin maksueriä ei ole luotu. Tällöin voit käynnistää tämän ajon, joka luo maksuerät hoidon urakoille."]]
   [:div.row {:style {:margin-top "1rem"}}
    [:div.col-md-6
     (if (:maksuerat-kaynnissa app)
       [:div "Ajo käynnissä"]
       [:div [napit/tallenna "Muodosta maksuerät"
              #(e! (ajastukset-tiedot/->AjaKasitteleUrakatMaksueriksi))]])]]])

(defn nayta-ajastukset* [e! _app]
  (if
    (oikeudet/voi-kirjoittaa? oikeudet/hallinta-toteumatyokalu)
    (komp/luo
      (komp/sisaan
        #(e! (ajastukset-tiedot/->HaeTieturvallisuuspeitonAjotiedot)))
      (fn [e! app]
        [:div
         [debug/debug app]
         [:h2 "Aja käsin erilaisia yöllisiä ja muita ajastuksia."]
         [ajastukset-listattuna e! app]]))
    [:div "Ei oikeuksia"]))

(defn nayta-ajastukset []
  [tuck ajastukset-tiedot/tila nayta-ajastukset*])
