(ns harja.views.hallinta.tyokalut.tieturvallisuuspeitto-nakyma
  (:require [harja.domain.ajastukset :as ajastukset-domain]
            [harja.pvm :as pvm]
            [harja.tiedot.hallinta.tyokalut.ajastukset-tiedot :as ajastukset-tiedot]
            [harja.ui.ajon-hallinta :as ajon-hallinta]
            [harja.ui.napit :as napit]
            [harja.ui.yleiset :refer [ajax-loader-pieni livi-pudotusvalikko]]))

(defn- ajon-tila-teksti [{:keys [kaynnissa? viimeisin-yritys]}]
  (cond
    kaynnissa? "Ajo käynnissä"
    (nil? viimeisin-yritys) "Ajoa ei ole vielä tehty"
    (true? (:onnistunut viimeisin-yritys)) "Onnistui"
    (false? (:onnistunut viimeisin-yritys)) "Epäonnistui"
    :else "Ajo käynnissä"))

(defn paivitys
  [e! {:keys [haku-kaynnissa? kaynnissa? urakat valittu-urakka-id
              valittu-hoitovuosi erankoko laskettavia-yhteensa
              laskettavia-jaljella viimeisin-yritys viimeisin-onnistunut
              virheviesti]}]
  (let [valittu-urakka (first (filter #(= valittu-urakka-id (:id %)) urakat))
        erankoko-kelvollinen? (<= 1 (or erankoko 0) 1000)
        voi-ajaa? (and valittu-urakka-id
                       valittu-hoitovuosi
                       erankoko-kelvollinen?
                       (not kaynnissa?))]
    [ajon-hallinta/osio
     {:data-cy "tieturvallisuuspeiton-paivitys"
      :otsikko "Tieturvallisuuspeiton päivitys"
      :kuvaus "Automaattiajo: Joka yö klo 02.30"}
     (if haku-kaynnissa?
       [ajax-loader-pieni "Haetaan ajotietoja..."]
       [:div {:style {:display "flex"
                      :flex-direction "column"
                      :gap "0.5rem"}}
        [ajon-hallinta/tietorivi
         {:data-cy "tieturvallisuuspeiton-viimeisin-onnistunut"
          :otsikko "Viimeisin onnistunut ajo: "}
         (if viimeisin-onnistunut
           (str (pvm/pvm-aika (:valmistunut viimeisin-onnistunut))
                ", " (:kasitelty-maara viimeisin-onnistunut)
                " käsiteltyä jaksoa")
           "Ajoa ei ole vielä tehty")]
        [ajon-hallinta/tietorivi
         {:data-cy "tieturvallisuuspeiton-viimeisin-yritys"
          :otsikko "Viimeisin yritys: "}
         (str
          (ajon-tila-teksti
           {:kaynnissa? kaynnissa?
            :viimeisin-yritys viimeisin-yritys})
          (when (:valmistunut viimeisin-yritys)
            (str " (" (pvm/pvm-aika (:valmistunut viimeisin-yritys)) ")"))
          (when (some? (:kasitelty-maara viimeisin-yritys))
            (str ", " (:kasitelty-maara viimeisin-yritys)
                 " käsiteltyä jaksoa")))]
        (when-let [viesti (:virheviesti viimeisin-yritys)]
          [:div {:data-cy "tieturvallisuuspeiton-palvelinvirhe"} viesti])
        (when virheviesti
          [:div {:data-cy "tieturvallisuuspeiton-yleinen-virhe"} virheviesti])
        (when (some? laskettavia-yhteensa)
          [ajon-hallinta/tietorivi
           {:data-cy "tieturvallisuuspeiton-laskettavat"
            :otsikko "Laskettavia jaksoja: "}
           laskettavia-yhteensa])
        (when (some? laskettavia-jaljella)
          [ajon-hallinta/tietorivi
           {:data-cy "tieturvallisuuspeiton-jaljella"
            :otsikko "Seuraaviin ajoihin jäi: "}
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

(defn historiataytto
  [e! {:keys [kaynnissa? pysaytys-pyydetty?
              kohde valittu-urakka-id valittu-evk-id
              valittu-hoitovuosi maksimikesto-minuutteina
              urakat elinvoimakeskukset minimikesto-minuutteina
              maksimiaika-minuutteina viimeisin-ajo virheviesti]}]
  (let [valittu-kohde (first (filter #(= kohde (:id %))
                                     ajastukset-domain/+historiatayton-kohteet+))
        valittu-urakka (first (filter #(= valittu-urakka-id (:id %)) urakat))
        valittu-evk (first (filter #(= valittu-evk-id (:evk-id %))
                                   elinvoimakeskukset))
        hoitovuodet (ajastukset-domain/historiatayton-hoitovuodet
                     kohde valittu-urakka-id valittu-evk-id urakat)
        maksimi-kelvollinen?
        (ajastukset-domain/historiatayton-maksimiaika-kelvollinen?
         minimikesto-minuutteina
         maksimiaika-minuutteina
         maksimikesto-minuutteina)
        rajaus-valmis?
        (ajastukset-domain/historiatayton-rajaus-valmis?
         kohde valittu-urakka-id valittu-evk-id)]
    [ajon-hallinta/osio
     {:data-cy "tieturvallisuuspeiton-historiataytto"
      :otsikko "Tieturvallisuuspeiton historiatäyttö"
      :kuvaus
      "Erillinen, jatkettava historiatäyttö. Tavallinen yöajo ei käynnistä sitä automaattisesti."}
     [ajon-hallinta/tila
      {:data-cy "tieturvallisuuspeiton-historiatayton-tila"
       :tila (:tila viimeisin-ajo)
       :kaynnissa? kaynnissa?}]
     [ajon-hallinta/edistyminen
      {:data-cy "tieturvallisuuspeiton-historiatayton-edistyminen"
       :maara (:kasitelty-maara viimeisin-ajo)
       :teksti-jalkeen " jaksoa käsitelty"}]
     (when-let [virhe (ajastukset-domain/historiatayton-virhe viimeisin-ajo)]
       [:div {:data-cy "tieturvallisuuspeiton-historiatayton-jaksovirhe"}
        virhe])
     (when virheviesti
       [:div {:data-cy "tieturvallisuuspeiton-historiatayton-virhe"}
        virheviesti])
     [:div {:style {:display "flex"
                    :flex-wrap "wrap"
                    :align-items "flex-end"
                    :gap "1rem"}}
      [:div {:data-cy "historiatayton-kohde"}
       [:label {:style {:display "block"}} "Rajaus"]
       [livi-pudotusvalikko
        {:data-cy "historiatayton-kohdevalinta"
         :elementin-id "tieturvallisuuspeitto-historia-kohde"
         :valinta valittu-kohde
         :format-fn :nimi
         :valitse-fn #(e!
                       (ajastukset-tiedot/->ValitseHistoriataytonKohde
                        (:id %)))
         :disabled kaynnissa?
         :vayla-tyyli? true}
        ajastukset-domain/+historiatayton-kohteet+]]
      (when (= :urakka kohde)
        [:div {:data-cy "historiatayton-urakka"}
         [:label {:style {:display "block"}} "Urakka"]
         [livi-pudotusvalikko
          {:data-cy "historiatayton-urakkavalinta"
           :elementin-id "tieturvallisuuspeitto-historia-urakka"
           :valinta valittu-urakka
           :format-fn #(or (:nimi %) "Valitse urakka")
           :valitse-fn #(e!
                         (ajastukset-tiedot/->ValitseHistoriataytonUrakka
                          (:id %)))
           :disabled kaynnissa?
           :vayla-tyyli? true}
          urakat]])
      (when (= :elinvoimakeskus kohde)
        [:div {:data-cy "historiatayton-elinvoimakeskus"}
         [:label {:style {:display "block"}} "Elinvoimakeskus"]
         [livi-pudotusvalikko
          {:data-cy "historiatayton-elinvoimakeskusvalinta"
           :elementin-id "tieturvallisuuspeitto-historia-elinvoimakeskus"
           :valinta valittu-evk
           :format-fn #(or (:evk-nimi %) "Valitse elinvoimakeskus")
           :valitse-fn
           #(e!
             (ajastukset-tiedot/->ValitseHistoriataytonElinvoimakeskus
              (:evk-id %)))
           :disabled kaynnissa?
           :vayla-tyyli? true}
          elinvoimakeskukset]])
      [:div {:data-cy "historiatayton-hoitovuosi"}
       [:label {:style {:display "block"}} "Hoitovuosi"]
       [livi-pudotusvalikko
        {:data-cy "historiatayton-hoitovuosi-valinta"
         :elementin-id "tieturvallisuuspeitto-historia-hoitovuosi"
         :valinta valittu-hoitovuosi
         :format-fn #(if %
                       (pvm/hoitokausi-str-alkuvuodesta %)
                       "Kaikki hoitovuodet")
         :valitse-fn
         #(e!
           (ajastukset-tiedot/->ValitseHistoriataytonHoitovuosi %))
         :disabled kaynnissa?
         :vayla-tyyli? true}
        hoitovuodet]]
      [:div {:data-cy "historiatayton-maksimiaika"
             :style {:display "flex"
                     :flex-direction "column"}}
       [:label "Maksimiaika (min)"]
       [:input {:data-cy "historiatayton-maksimiaika-kentta"
                :type "number"
                :min minimikesto-minuutteina
                :max maksimiaika-minuutteina
                :step 1
                :value (or maksimikesto-minuutteina "")
                :disabled kaynnissa?
                :on-change
                #(e!
                  (ajastukset-tiedot/->ValitseHistoriataytonMaksimiaika
                   (let [arvo (.-value (.-target %))]
                     (when (seq arvo)
                       (js/parseInt arvo 10)))))}]]]
     [ajon-hallinta/ohjaimet
      {:data-cy "tieturvallisuuspeiton-historiatayton-ohjaimet"
       :kaynnissa? kaynnissa?
       :pysaytys-pyydetty? pysaytys-pyydetty?
       :voi-kaynnistaa? (and rajaus-valmis? maksimi-kelvollinen?)
       :kaynnista! #(e!
                     (ajastukset-tiedot/->AjaTieturvallisuuspeitonHistoriataytto))
       :pysayta! #(e!
                   (ajastukset-tiedot/->PysaytaTieturvallisuuspeitonHistoriataytto))
       :kaynnistysteksti "Käynnistä tai jatka historiatäyttöä"}]]))
