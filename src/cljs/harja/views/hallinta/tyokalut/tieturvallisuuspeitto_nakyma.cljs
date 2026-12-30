(ns harja.views.hallinta.tyokalut.tieturvallisuuspeitto-nakyma
  (:require [cljs.spec.alpha :as s]
            [harja.domain.ajastukset :as ajastukset-domain]
            [harja.domain.tieturvallisuuspeitto :as peitto-domain]
            [harja.pvm :as pvm]
            [harja.tiedot.hallinta.tyokalut.ajastukset-tiedot :as ajastukset-tiedot]
            [harja.ui.ajon-hallinta :as ajon-hallinta]
            [harja.ui.napit :as napit]
            [harja.ui.yleiset :refer [ajax-loader-pieni livi-pudotusvalikko]]))

(defn- kesto-teksti [millisekunnit]
  (when (some? millisekunnit)
    (let [sekunnit (js/Math.round (/ millisekunnit 1000))]
      (if (>= sekunnit 60)
        (str (js/Math.floor (/ sekunnit 60)) " min " (mod sekunnit 60) " s")
        (str sekunnit " s")))))

(defn- arvo-tai-ei-tietoa
  "Puuttuvalle arvolle näytetään UI-sopimuksen mukainen tila eikä paljasta yksikköä."
  [arvo yksikko]
  (if (some? arvo)
    (str arvo yksikko)
    "Ei tietoa"))

(defn- kokonaisedistyminen-teksti [ajo]
  (let [kasitelty-maara (:kasitelty-maara ajo)
        jaljella-olevat-jaksot (get-in ajo [:mittaus :jaljella-olevat-jaksot])]
    (if (and (number? kasitelty-maara)
          (number? jaljella-olevat-jaksot))
      (let [yhteensa (+ kasitelty-maara jaljella-olevat-jaksot)]
        (if (zero? yhteensa)
          "Kaikki rajauksen jaksot on käsitelty"
          (let [prosentti (js/Math.round (* 100 (/ kasitelty-maara yhteensa)))]
            (str kasitelty-maara " / " yhteensa " jaksoa (" prosentti " %)"))))
      "Ei tietoa")))

(defn- historiatayton-rajaus-teksti
  [kohde valittu-urakka valittu-evk valittu-hoitovuosi]
  (str "Rajaus: "
    (case kohde
      :urakka (str "urakka " (or (:nimi valittu-urakka) "Ei valittua urakkaa"))
      :elinvoimakeskus (str "elinvoimakeskus "
                         (or (:evk-nimi valittu-evk) "Ei valittua elinvoimakeskusta"))
      "kaikki")
    ", "
    (if (or (nil? valittu-hoitovuosi)
          (= ajastukset-domain/+kaikki-hoitovuodet+ valittu-hoitovuosi))
      "Kaikki hoitovuodet"
      (pvm/hoitokausi-str-alkuvuodesta valittu-hoitovuosi))))

(defn- ajohistorian-rajaus-teksti [{:keys [urakka-nimi evk-nimi rajaus]}]
  (cond
    urakka-nimi (str "Urakka: " urakka-nimi)
    evk-nimi (str "EVK: " evk-nimi)
    (= "urakka" (some-> (:kohde rajaus) name)) "Urakka"
    :else "Kaikki"))

(defn- ajohistorian-edistyminen-teksti [{:keys [kasitelty-maara mittaus]}]
  (let [jaljella (:jaljella-olevat-jaksot mittaus)]
    (str (or kasitelty-maara 0) " jaksoa"
      (when (some? jaljella) (str ", jäljellä " jaljella)))))

(def ^:private ajohistorian-sarakkeet
  [{:otsikko "Aloitettu"
    :arvo #(pvm/pvm-aika-sek (:kaynnistetty %))}
   {:otsikko "Rajaus"
    :arvo ajohistorian-rajaus-teksti}
   {:otsikko "Hoitovuosi"
    :arvo #(if-let [vuosi (:hoitokauden-alkuvuosi %)]
             (pvm/hoitokausi-str-alkuvuodesta vuosi)
             "Kaikki")}
   {:otsikko "Tila"
    :arvo #(ajon-hallinta/tila-teksti (:tila %) nil)}
   {:otsikko "Käsitelty"
    :arvo ajohistorian-edistyminen-teksti}
   {:otsikko "Kesto"
    :arvo #(or (kesto-teksti (get-in % [:mittaus :kesto-ms])) "Ei tietoa")}
   {:otsikko "Tauko-kerroin"
    :arvo #(arvo-tai-ei-tietoa (get-in % [:rajaus :taukokerroin]) "")}])

(defn- jakso-teksti
  "Näyttää jakson urakan, ajanjakson, datatilan, tarkastukset ja keston."
  [jakso]
  (str "urakka " (arvo-tai-ei-tietoa (:urakka-id jakso) "") ", "
    (arvo-tai-ei-tietoa (:jakso-alku jakso) "") " – " (arvo-tai-ei-tietoa (:jakso-loppu jakso) "") ", "
    "tila " (arvo-tai-ei-tietoa (:tila jakso) "") ", "
    "tarkastuksia " (arvo-tai-ei-tietoa (:tarkastuksia jakso) "") ", "
    "kesto " (or (kesto-teksti (:kesto-ms jakso)) "Ei tietoa")))

(defn- ajon-tila-teksti [{:keys [kaynnissa? viimeisin-yritys]}]
  (cond
    kaynnissa? "Ajo käynnissä"
    (nil? viimeisin-yritys) "Ajoa ei ole vielä tehty"
    (true? (:onnistunut viimeisin-yritys)) "Onnistui"
    (false? (:onnistunut viimeisin-yritys)) "Epäonnistui"
    :else "Ajo käynnissä"))

(defn paivitys
  [e! {:keys [haku-kaynnissa? laskenta-kaynnissa? kaynnissa? urakat valittu-urakka-id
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
      :kuvaus "Tieturvallisuuspeitto päivitetään automaattisesti joka yö klo 2.30. Tässä voit käynnistää päivityksen käsin toiminnan testaamista varten."}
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
        [:div {:style {:display "flex"
                       :align-items "center"
                       :gap "1rem"}}
         (when (some? laskettavia-yhteensa)
           [ajon-hallinta/tietorivi
            {:data-cy "tieturvallisuuspeiton-laskettavat"
             :otsikko "Laskettavia jaksoja: "}
            laskettavia-yhteensa])
         [napit/yleinen-toissijainen
          "Laske laskettavat jaksot"
          #(e! (ajastukset-tiedot/->LaskeLaskettavatJaksot))
          {:data-cy "laske-laskettavat-jaksot"
           :disabled (or laskenta-kaynnissa? kaynnissa?)}]
         (when laskenta-kaynnissa?
           [ajax-loader-pieni "Lasketaan..."])]
        [:div {:style {:font-size "0.875rem"}}
         "Määrän laskenta on raskas tietokantakysely, joten se tehdään vain tästä painikkeesta."]
        (when (some? laskettavia-jaljella)
          [ajon-hallinta/tietorivi
           {:data-cy "tieturvallisuuspeiton-jaljella"
            :otsikko "Seuraaviin ajoihin jäi: "}
           laskettavia-jaljella])])
     [:div {:class "tieturvallisuuspeiton-paivityksen-rajaukset"}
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
              valittu-hoitovuosi maksimikesto-minuutteina taukokerroin
              urakat elinvoimakeskukset minimikesto-minuutteina
              maksimiaika-minuutteina viimeisin-ajo virheviesti ajohistoria
              kattavuus]}]
  (let [valittu-kohde (first (filter #(= kohde (:id %))
                               ajastukset-domain/+historiatayton-kohteet+))
        mittaus (:mittaus viimeisin-ajo)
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
      "Erillinen, jatkettava historiatäyttö. Tavallinen yöajo ei käynnistä sitä automaattisesti. Pysäytys vaikuttaa vasta käynnissä olevan jakson valmistuttua. Yksittäinen jakso keskeytetään automaattisesti 10 minuutin jälkeen. Jakson jälkeen odotetaan jakson kesto kerrottuna valitulla kertoimella (enintään minuutti), jotta tietokannan kuorma pysyy kohtuullisena. Kerroin 0 poistaa tauon. Tauko pidentää ajon kestoa ja kuluttaa ajon aikabudjettia."}
     [ajon-hallinta/tila
      {:data-cy "tieturvallisuuspeiton-historiatayton-tila"
       :tila (:tila viimeisin-ajo)
       :kaynnissa? kaynnissa?}]
     [ajon-hallinta/tietorivi
      {:data-cy "tieturvallisuuspeiton-historiatayton-edistyminen"
       :otsikko "Edistyminen: "}
      (kokonaisedistyminen-teksti viimeisin-ajo)]
     [ajon-hallinta/tietorivi
      {:data-cy "tieturvallisuuspeiton-historiatayton-rajaus"
       :otsikko ""}
      (historiatayton-rajaus-teksti kohde valittu-urakka valittu-evk valittu-hoitovuosi)]
     [ajon-hallinta/ajohistoria
      {:data-cy "tieturvallisuuspeiton-historiatayton-ajohistoria"
       :otsikko "Aiemmat ajot (viimeisimmät 20)"
       :sarakkeet ajohistorian-sarakkeet
       :rivit ajohistoria}]
     [ajon-hallinta/kattavuus
      (assoc kattavuus
        :data-cy "tieturvallisuuspeiton-historiatayton-kattavuus"
        :tarkista! #(e! (ajastukset-tiedot/->HaeKattavuus)))]
     (when mittaus
       [:div {:data-cy "tieturvallisuuspeiton-historiatayton-mittaus"
              :style {:display "flex"
                      :flex-direction "column"
                      :gap "0.25rem"}}
        [ajon-hallinta/tietorivi
         {:data-cy "tieturvallisuuspeiton-historiatayton-tarkastukset"
          :otsikko "Tarkastukset: "}
         (:tarkastuksia mittaus)]
        [ajon-hallinta/tietorivi
         {:data-cy "tieturvallisuuspeiton-historiatayton-nopeus"
          :otsikko "Nopeus: "}
         (arvo-tai-ei-tietoa (:tarkastuksia-sekunnissa mittaus) " tarkastusta/s")]
        [ajon-hallinta/tietorivi
         {:data-cy "tieturvallisuuspeiton-historiatayton-kesto"
          :otsikko "Kesto: "}
         (kesto-teksti (:kesto-ms mittaus))]
        [ajon-hallinta/tietorivi
         {:data-cy "tieturvallisuuspeiton-historiatayton-jaljella"
          :otsikko "Jäljellä: "}
         (arvo-tai-ei-tietoa (:jaljella-olevat-jaksot mittaus) " jaksoa")]
        (when-let [jakso (:viimeisin-jakso mittaus)]
          [ajon-hallinta/tietorivi
           {:data-cy "tieturvallisuuspeiton-historiatayton-viimeisin-jakso"
            :otsikko "Viimeisin onnistunut jakso: "}
           (jakso-teksti jakso)])
        (when-let [virhe (:viimeisin-virhe mittaus)]
          [ajon-hallinta/tietorivi
           {:data-cy "tieturvallisuuspeiton-historiatayton-viimeisin-virhe"
            :otsikko "Viimeisin epäonnistunut jakso: "}
           (jakso-teksti virhe)])
        (when (:arvio-jaljella-ms mittaus)
          [ajon-hallinta/tietorivi
           {:data-cy "tieturvallisuuspeiton-historiatayton-arvio"
            :otsikko "Arvio jäljellä: "}
           (kesto-teksti (:arvio-jaljella-ms mittaus))])])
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
         :format-fn #(if (= ajastukset-domain/+kaikki-hoitovuodet+ %)
                       "Kaikki hoitovuodet"
                       (pvm/hoitokausi-str-alkuvuodesta %))
         :valitse-fn
         #(e!
            (ajastukset-tiedot/->ValitseHistoriataytonHoitovuosi %))
         :disabled kaynnissa?
         :vayla-tyyli? true}
        (into [ajastukset-domain/+kaikki-hoitovuodet+] hoitovuodet)]]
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
                        (js/parseInt arvo 10)))))}]]
      [:div {:data-cy "historiatayton-taukokerroin"
             :style {:display "flex"
                     :flex-direction "column"}}
       [:label "Tauko jaksojen välillä (x jakson kesto)"]
       [:input {:data-cy "historiatayton-taukokerroin-kentta"
                :type "number"
                :min 0
                :max peitto-domain/+maksimi-taukokerroin+
                :step 0.5
                :value (if (some? taukokerroin) taukokerroin "")
                :disabled kaynnissa?
                :on-change
                #(e!
                   (ajastukset-tiedot/->ValitseHistoriataytonTaukokerroin
                    (let [arvo (.-value (.-target %))]
                      (when (seq arvo)
                        (js/parseFloat arvo)))))}]]]
     [ajon-hallinta/ohjaimet
      {:data-cy "tieturvallisuuspeiton-historiatayton-ohjaimet"
       :kaynnissa? kaynnissa?
       :pysaytys-pyydetty? pysaytys-pyydetty?
       :voi-kaynnistaa? (and rajaus-valmis? maksimi-kelvollinen?
                          (s/valid? ::peitto-domain/taukokerroin taukokerroin))
       :kaynnista! #(e!
                      (ajastukset-tiedot/->AjaTieturvallisuuspeitonHistoriataytto))
       :pysayta! #(e!
                    (ajastukset-tiedot/->PysaytaTieturvallisuuspeitonHistoriataytto))
       :kaynnistysteksti "Käynnistä tai jatka historiatäyttöä"}]]))

(defn jumittunut-ajo
  "Vapautus on tarkoitettu tilanteeseen, jossa palvelin on kaatunut kesken ajon eikä ajo enää etene.
  Palvelin ei vapauta ajoa, jos sitä suoritetaan oikeasti."
  [e! {:keys [vapautus-kaynnissa?] :as app}]
  (when (or (get-in app [:tieturvallisuuspeitto :kaynnissa?])
          (get-in app [:tieturvallisuuspeiton-historiataytto :kaynnissa?]))
    [:div {:data-cy "tieturvallisuuspeiton-jumittunut-ajo"
           :style {:display "flex"
                   :align-items "center"
                   :gap "1rem"}}
     [napit/yleinen-toissijainen
      "Vapauta jumittunut ajo"
      #(e! (ajastukset-tiedot/->VapautaJumittunutTieturvallisuuspeitonAjo))
      {:data-cy "vapauta-jumittunut-tieturvallisuuspeiton-ajo"
       :disabled vapautus-kaynnissa?}]
     [:span "Käytä vain, jos ajo näyttää olevan käynnissä, vaikka se ei etene. Jos ajo on oikeasti käynnissä, käytä Pysäytä-painiketta."]]))
