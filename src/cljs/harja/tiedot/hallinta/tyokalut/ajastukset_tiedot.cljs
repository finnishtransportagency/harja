(ns harja.tiedot.hallinta.tyokalut.ajastukset-tiedot
  "Ajastusten ui controlleri."
  (:require [cljs.core.async :refer [>! alts! chan timeout]]
            [reagent.core :refer [atom] :as reagent]
            [tuck.core :as tuck]
            [harja.domain.ajastukset :as ajastukset-domain]
            [harja.domain.tieturvallisuuspeitto :as peitto-domain]
            [harja.tyokalut.tuck :as tuck-apurit]
            [harja.ui.viesti :as viesti])
  (:require-macros [cljs.core.async.macros :refer [go go-loop]]))

(def tila (atom {:kustannusarvioidut-tyot-toteumiksi-kaynnissa false
                 :vapautus-kaynnissa? false
                 :tieturvallisuuspeitto
                 {:haku-kaynnissa? false
                  :kaynnissa? false
                  :urakat []
                  :valittu-urakka-id nil
                  :valittu-hoitovuosi nil
                  :erankoko nil
                  :laskettavia-yhteensa nil
                  :laskettavia-jaljella nil
                  :laskenta-kaynnissa? false
                  :viimeisin-yritys nil
                  :viimeisin-onnistunut nil
                  :virheviesti nil}
                 :tieturvallisuuspeiton-historiataytto
                 {:kaynnissa? false
                  :pysaytys-pyydetty? false
                  :kohde :kaikki
                  :valittu-urakka-id nil
                  :valittu-evk-id nil
                  :valittu-hoitovuosi ajastukset-domain/+kaikki-hoitovuodet+
                  :maksimikesto-minuutteina nil
                  :taukokerroin peitto-domain/+oletus-taukokerroin+
                  :urakat []
                  :elinvoimakeskukset []
                  :minimikesto-minuutteina 1
                  :maksimiaika-minuutteina 1440
                  :aloitustiedot-ladattu? false
                  :viimeisin-ajo nil
                  :virheviesti nil}}))

(defrecord AjaKustannusarvioidutTyotToteumiksi [])
(defrecord AjaKustannusarvioidutTyotToteumiksiOnnistui [vastaus])
(defrecord AjaKustannusarvioidutTyotToteumiksiEpaonnistui [vastaus])

(defrecord AjaKasitteleUrakatMaksueriksi [])
(defrecord AjaKasitteleUrakatMaksueriksiOnnistui [vastaus])
(defrecord AjaKasitteleUrakatMaksueriksiEpaonnistui [vastaus])

(defrecord HaeTieturvallisuuspeitonAjotiedot [laskettavat?])
(defrecord HaeTieturvallisuuspeitonAjotiedotOnnistui [vastaus])
(defrecord HaeTieturvallisuuspeitonAjotiedotEpaonnistui [vastaus])
(defrecord AloitaAjastustenTilaseuranta [])
(defrecord LopetaAjastustenTilaseuranta [])
(defrecord ValitseTieturvallisuuspeitonUrakka [urakka-id])
(defrecord ValitseTieturvallisuuspeitonHoitovuosi [hoitovuosi])
(defrecord ValitseTieturvallisuuspeitonErankoko [erankoko])
(defrecord AjaTieturvallisuuspeitto [])
(defrecord AjaTieturvallisuuspeittoOnnistui [vastaus])
(defrecord AjaTieturvallisuuspeittoEpaonnistui [vastaus])
(defrecord ValitseHistoriataytonKohde [kohde])
(defrecord ValitseHistoriataytonUrakka [urakka-id])
(defrecord ValitseHistoriataytonElinvoimakeskus [evk-id])
(defrecord ValitseHistoriataytonHoitovuosi [hoitovuosi])
(defrecord ValitseHistoriataytonMaksimiaika [minuutit])
(defrecord ValitseHistoriataytonTaukokerroin [kerroin])
(defrecord AjaTieturvallisuuspeitonHistoriataytto [])
(defrecord AjaTieturvallisuuspeitonHistoriatayttoOnnistui [vastaus])
(defrecord AjaTieturvallisuuspeitonHistoriatayttoEpaonnistui [vastaus])
(defrecord PysaytaTieturvallisuuspeitonHistoriataytto [])
(defrecord PysaytaTieturvallisuuspeitonHistoriatayttoOnnistui [vastaus])
(defrecord PysaytaTieturvallisuuspeitonHistoriatayttoEpaonnistui [vastaus])
(defrecord HaeKattavuus [])
(defrecord HaeKattavuusOnnistui [vastaus])
(defrecord HaeKattavuusEpaonnistui [vastaus])
(defrecord LaskeLaskettavatJaksot [])
(defrecord LaskeLaskettavatJaksotOnnistui [vastaus])
(defrecord LaskeLaskettavatJaksotEpaonnistui [vastaus])
(defrecord VapautaJumittunutTieturvallisuuspeitonAjo [])
(defrecord VapautaJumittunutTieturvallisuuspeitonAjoOnnistui [vastaus])
(defrecord VapautaJumittunutTieturvallisuuspeitonAjoEpaonnistui [vastaus])

(defn- hae-tieturvallisuuspeiton-ajotiedot!
  "Laskettavien jaksojen määrä on raskas laskea, joten se haetaan vain pyydettäessä."
  ([laskettavat?]
   (hae-tieturvallisuuspeiton-ajotiedot!
     laskettavat?
     ->HaeTieturvallisuuspeitonAjotiedotOnnistui
     ->HaeTieturvallisuuspeitonAjotiedotEpaonnistui))
  ([laskettavat? onnistui epaonnistui]
   (tuck-apurit/post!
     :hae-tieturvallisuuspeiton-ajotiedot
     {:laskettavat? laskettavat?}
     {:onnistui onnistui
      :epaonnistui epaonnistui
      :paasta-virhe-lapi? true})))

(defn- historiatayton-aloitustiedot [historiataytto]
  (let [{:keys [kohde valittu-urakka-id valittu-evk-id
                valittu-hoitovuosi maksimikesto-minuutteina taukokerroin]}
        historiataytto]
    (cond-> {:kohde kohde
             :maksimikesto-sekunteina
             (* 60 (or maksimikesto-minuutteina 0))}
      (some? taukokerroin) (assoc :taukokerroin taukokerroin)
      (= :urakka kohde) (assoc :urakka-id valittu-urakka-id)
      (= :elinvoimakeskus kohde) (assoc :evk-id valittu-evk-id)
      (and valittu-hoitovuosi
        (not= ajastukset-domain/+kaikki-hoitovuodet+ valittu-hoitovuosi))
      (assoc :hoitokauden-alkuvuosi valittu-hoitovuosi))))

(defn- kattavuuden-pyynto [historiataytto]
  (merge
    {:tyyppi peitto-domain/+historiatayton-ajotyyppi+}
    (select-keys (historiatayton-aloitustiedot historiataytto)
      [:urakka-id :evk-id :hoitokauden-alkuvuosi])))

(defn- palauta-historiarajaus [historiataytto vastaus]
  (let [kaytettava-historiatila? (not (:aloitustiedot-ladattu?
                                       historiataytto))
        viimeisin-ajo (:viimeisin-historiataytto vastaus)
        rajaus (:rajaus viimeisin-ajo)
        kohde (when (:kohde rajaus) (keyword (:kohde rajaus)))
        maksimikesto
        (some-> (:maksimikesto-sekunteina viimeisin-ajo) (/ 60))
        oletus-maksimiaika
        (some-> (:oletus-historiatayton-maksimikesto-sekunteina vastaus)
          (/ 60))]
    (-> historiataytto
      (merge
        {:kaynnissa? (ajastukset-domain/historiatayton-kaynnissa?
                       viimeisin-ajo)
         :pysaytys-pyydetty? false
         :urakat (:urakat vastaus)
         :elinvoimakeskukset (:elinvoimakeskukset vastaus)
         :minimikesto-minuutteina
         (quot (:historiatayton-minimikesto-sekunteina vastaus) 60)
         :maksimiaika-minuutteina
         (quot (:historiatayton-maksimikesto-sekunteina vastaus) 60)
         :aloitustiedot-ladattu? true
         :viimeisin-ajo viimeisin-ajo
         :ajohistoria (:historiataytto-ajohistoria vastaus)
         :virheviesti nil})
      (cond->
        (and kaytettava-historiatila? kohde)
        (assoc
          :kohde kohde
          :valittu-urakka-id (:urakka-id rajaus)
          :valittu-evk-id (:evk-id rajaus)
          :valittu-hoitovuosi
          (or (:hoitokauden-alkuvuosi rajaus)
            ajastukset-domain/+kaikki-hoitovuodet+))
        (and kaytettava-historiatila? (some? (:taukokerroin rajaus)))
        (assoc :taukokerroin (:taukokerroin rajaus))
        (and kaytettava-historiatila?
          (or maksimikesto oletus-maksimiaika))
        (assoc :maksimikesto-minuutteina
          (or maksimikesto oletus-maksimiaika))))))

(extend-protocol tuck/Event

  AjaKustannusarvioidutTyotToteumiksi
  (process-event [_ app]
    (js/console.log "AjaKustannusarvioidutTyotToteumiksi")
    (tuck-apurit/post! :aja-kustannusarviot-toteumiksi
      {}
      {:onnistui ->AjaKustannusarvioidutTyotToteumiksiOnnistui
       :epaonnistui ->AjaKustannusarvioidutTyotToteumiksiEpaonnistui
       :paasta-virhe-lapi? true})
    (assoc app :kustannusarvioidut-tyot-toteumiksi-kaynnissa true))

  AjaKustannusarvioidutTyotToteumiksiOnnistui
  (process-event [_ app]
    (js/console.log "AjaKustannusarvioidutTyotToteumiksiOnnistui")
    (viesti/nayta-toast! "Kustannusarvioidut työt ajettu toteumiksi!" :onnistui)
    (assoc app :kustannusarvioidut-tyot-toteumiksi-kaynnissa false))

  AjaKustannusarvioidutTyotToteumiksiEpaonnistui
  (process-event [_ app]
    (viesti/nayta-toast! "Ajo epäonnistui!" :varoitus viesti/viestin-nayttoaika-pitka)
    (assoc app :kustannusarvioidut-tyot-toteumiksi-kaynnissa false))

  AjaKasitteleUrakatMaksueriksi
  (process-event [_ app]
    (js/console.log "AjaKasitteleUrakatMaksueriksi")
    (tuck-apurit/post! :aja-kasittele-maksuerat
      {}
      {:onnistui ->AjaKasitteleUrakatMaksueriksiOnnistui
       :epaonnistui ->AjaKasitteleUrakatMaksueriksiEpaonnistui
       :paasta-virhe-lapi? true})
    (assoc app :maksuerat-kaynnissa true))

  AjaKasitteleUrakatMaksueriksiOnnistui
  (process-event [_ app]
    (do
      (js/console.log "AjaKasitteleUrakatMaksueriksiOnnistui")
      (viesti/nayta-toast! "Maksuerät alustettu!" :onnistui)
      (assoc app :maksuerat-kaynnissa false)))

  AjaKasitteleUrakatMaksueriksiEpaonnistui
  (process-event [_ app]
    (do
      (viesti/nayta-toast! "Ajo epäonnistui!" :varoitus viesti/viestin-nayttoaika-pitka)
      (assoc app :maksuerat-kaynnissa false)))

  HaeTieturvallisuuspeitonAjotiedot
  (process-event [{:keys [laskettavat?]} app]
    (hae-tieturvallisuuspeiton-ajotiedot! (boolean laskettavat?))
    (assoc-in app [:tieturvallisuuspeitto :haku-kaynnissa?] true))

  HaeTieturvallisuuspeitonAjotiedotOnnistui
  (process-event [{:keys [vastaus]} app]
    (let [viimeisin-yritys (:viimeisin-yritys vastaus)
          kaynnissa? (and (some? viimeisin-yritys)
                       (nil? (:onnistunut viimeisin-yritys)))
          kaynnissa-tilat #{"aloitettu" "kaynnissa"}
          ajo-paattyi? (or (and (get-in app [:tieturvallisuuspeitto :kaynnissa?])
                             (not kaynnissa?))
                         (and (contains? kaynnissa-tilat
                                (get-in app [:tieturvallisuuspeiton-historiataytto :viimeisin-ajo :tila]))
                           (not (contains? kaynnissa-tilat
                                  (get-in vastaus [:viimeisin-historiataytto :tila])))))]
      (-> app
        (update :tieturvallisuuspeitto
          merge
          {:haku-kaynnissa? false
           :kaynnissa? kaynnissa?
           :urakat (:urakat vastaus)
           :erankoko (or (get-in app
                           [:tieturvallisuuspeitto :erankoko])
                       (:oletus-erankoko vastaus))
           ;; Laskettavien jaksojen määrä on raskas laskea, joten sitä ei haeta itse. Ajon päätyttyä vanha määrä ei enää pidä paikkaansa.
           :laskettavia-yhteensa (cond
                                   (contains? vastaus :laskettavia-yhteensa) (:laskettavia-yhteensa vastaus)
                                   ajo-paattyi? nil
                                   :else (get-in app [:tieturvallisuuspeitto :laskettavia-yhteensa]))
           :viimeisin-yritys viimeisin-yritys
           :viimeisin-onnistunut (:viimeisin-onnistunut vastaus)
           :virheviesti nil})
        (update :tieturvallisuuspeiton-historiataytto
          palauta-historiarajaus vastaus))))

  HaeTieturvallisuuspeitonAjotiedotEpaonnistui
  (process-event [_ app]
    (viesti/nayta-toast! "Ajotietojen haku epäonnistui."
      :varoitus viesti/viestin-nayttoaika-pitka)
    (assoc-in app [:tieturvallisuuspeitto :haku-kaynnissa?] false))

  AloitaAjastustenTilaseuranta
  (process-event [_ app]
    (let [lopetus-kanava (chan)]
      (tuck/action!
        (fn [e!]
          (go-loop []
            (e! (->HaeTieturvallisuuspeitonAjotiedot false))
            (when-not (first (alts! [lopetus-kanava (timeout 5000)]))
              (recur)))))
      (assoc app :ajastusten-tilaseurannan-lopetus-kanava lopetus-kanava)))

  LopetaAjastustenTilaseuranta
  (process-event [_ app]
    (when-let [lopetus-kanava (:ajastusten-tilaseurannan-lopetus-kanava app)]
      (go (>! lopetus-kanava true)))
    (dissoc app :ajastusten-tilaseurannan-lopetus-kanava))

  ValitseTieturvallisuuspeitonUrakka
  (process-event [{:keys [urakka-id]} app]
    (update app :tieturvallisuuspeitto
      assoc
      :valittu-urakka-id urakka-id
      :valittu-hoitovuosi nil
      :virheviesti nil))

  ValitseTieturvallisuuspeitonHoitovuosi
  (process-event [{:keys [hoitovuosi]} app]
    (assoc-in app [:tieturvallisuuspeitto :valittu-hoitovuosi] hoitovuosi))

  ValitseTieturvallisuuspeitonErankoko
  (process-event [{:keys [erankoko]} app]
    (assoc-in app [:tieturvallisuuspeitto :erankoko] erankoko))

  AjaTieturvallisuuspeitto
  (process-event [_ app]
    (let [{:keys [valittu-urakka-id valittu-hoitovuosi erankoko]}
          (:tieturvallisuuspeitto app)]
      (tuck-apurit/post!
        :aja-tieturvallisuuspeitto
        {:urakka-id valittu-urakka-id
         :hoitokauden-alkuvuosi valittu-hoitovuosi
         :erankoko erankoko}
        {:onnistui ->AjaTieturvallisuuspeittoOnnistui
         :epaonnistui ->AjaTieturvallisuuspeittoEpaonnistui
         :paasta-virhe-lapi? true})
      (update app :tieturvallisuuspeitto
        assoc
        :kaynnissa? true
        :virheviesti nil)))

  AjaTieturvallisuuspeittoOnnistui
  (process-event [{:keys [vastaus]} app]
    (case (:tila vastaus)
      :ok
      (viesti/nayta-toast!
        (str "Tieturvallisuuspeiton päivitys onnistui. "
          (:kasitelty-maara vastaus) " käsiteltyä jaksoa, "
          (:laskettavia-jaljella vastaus) " jäljellä.")
        :onnistui)

      :lukossa
      (viesti/nayta-toast!
        "Tieturvallisuuspeiton päivitys on jo käynnissä."
        :varoitus viesti/viestin-nayttoaika-pitka)

      :virhe
      (viesti/nayta-toast!
        (:viesti vastaus)
        :varoitus viesti/viestin-nayttoaika-pitka))
    (hae-tieturvallisuuspeiton-ajotiedot! false)
    (update app :tieturvallisuuspeitto
      assoc
      :haku-kaynnissa? true
      :kaynnissa? false
      :laskettavia-jaljella (:laskettavia-jaljella vastaus)
      :virheviesti (:viesti vastaus)))

  AjaTieturvallisuuspeittoEpaonnistui
  (process-event [_ app]
    (let [virheviesti "Tieturvallisuuspeiton päivitys epäonnistui. Tarkista palvelinloki."]
      (viesti/nayta-toast! virheviesti :varoitus viesti/viestin-nayttoaika-pitka)
      (update app :tieturvallisuuspeitto
        assoc
        :kaynnissa? false
        :virheviesti virheviesti)))

  ValitseHistoriataytonKohde
  (process-event [{:keys [kohde]} app]
    (update app :tieturvallisuuspeiton-historiataytto
      assoc
      :kohde kohde
      :valittu-urakka-id nil
      :valittu-evk-id nil
      :valittu-hoitovuosi ajastukset-domain/+kaikki-hoitovuodet+
      :virheviesti nil))

  ValitseHistoriataytonUrakka
  (process-event [{:keys [urakka-id]} app]
    (update app :tieturvallisuuspeiton-historiataytto
      assoc
      :valittu-urakka-id urakka-id
      :valittu-hoitovuosi ajastukset-domain/+kaikki-hoitovuodet+
      :virheviesti nil))

  ValitseHistoriataytonElinvoimakeskus
  (process-event [{:keys [evk-id]} app]
    (update app :tieturvallisuuspeiton-historiataytto
      assoc
      :valittu-evk-id evk-id
      :valittu-hoitovuosi ajastukset-domain/+kaikki-hoitovuodet+
      :virheviesti nil))

  ValitseHistoriataytonHoitovuosi
  (process-event [{:keys [hoitovuosi]} app]
    (assoc-in app
      [:tieturvallisuuspeiton-historiataytto :valittu-hoitovuosi]
      hoitovuosi))

  ValitseHistoriataytonMaksimiaika
  (process-event [{:keys [minuutit]} app]
    (assoc-in app
      [:tieturvallisuuspeiton-historiataytto :maksimikesto-minuutteina]
      minuutit))

  ValitseHistoriataytonTaukokerroin
  (process-event [{:keys [kerroin]} app]
    (assoc-in app
      [:tieturvallisuuspeiton-historiataytto :taukokerroin]
      kerroin))

  AjaTieturvallisuuspeitonHistoriataytto
  (process-event [_ app]
    (tuck-apurit/post!
      :aja-tieturvallisuuspeiton-historiataytto
      (historiatayton-aloitustiedot
        (:tieturvallisuuspeiton-historiataytto app))
      {:onnistui ->AjaTieturvallisuuspeitonHistoriatayttoOnnistui
       :epaonnistui ->AjaTieturvallisuuspeitonHistoriatayttoEpaonnistui
       :paasta-virhe-lapi? true})
    (update app :tieturvallisuuspeiton-historiataytto
      assoc
      :kaynnissa? true
      :pysaytys-pyydetty? false
      :virheviesti nil))

  AjaTieturvallisuuspeitonHistoriatayttoOnnistui
  (process-event [{:keys [vastaus]} app]
    (case (:tila vastaus)
      :aloitettu
      (viesti/nayta-toast!
        "Tieturvallisuuspeiton historiatäyttö käynnistettiin."
        :onnistui)

      :valmis
      (viesti/nayta-toast!
        "Tieturvallisuuspeiton historiatäyttö valmistui."
        :onnistui)

      :budjetti-taynna
      (viesti/nayta-toast!
        "Historiatäytön aikabudjetti täyttyi. Voit jatkaa samalla rajauksella."
        :varoitus viesti/viestin-nayttoaika-pitka)

      :pysaytetty
      (viesti/nayta-toast!
        "Historiatäyttö pysäytettiin."
        :varoitus viesti/viestin-nayttoaika-pitka)

      :lukossa
      (viesti/nayta-toast!
        "Tieturvallisuuspeiton ajo on jo käynnissä."
        :varoitus viesti/viestin-nayttoaika-pitka)

      :virhe
      (viesti/nayta-toast!
        (:viesti vastaus)
        :varoitus viesti/viestin-nayttoaika-pitka))
    (when-not (= :aloitettu (:tila vastaus))
      (hae-tieturvallisuuspeiton-ajotiedot! false))
    (update app :tieturvallisuuspeiton-historiataytto
      assoc
      :kaynnissa? (= :aloitettu (:tila vastaus))
      :pysaytys-pyydetty? false
      :virheviesti (:viesti vastaus)))

  AjaTieturvallisuuspeitonHistoriatayttoEpaonnistui
  (process-event [_ app]
    (let [virheviesti "Historiatäytön käynnistys epäonnistui. Tarkista palvelinloki."]
      (viesti/nayta-toast!
        virheviesti
        :varoitus
        viesti/viestin-nayttoaika-pitka)
      (update app :tieturvallisuuspeiton-historiataytto
        assoc
        :kaynnissa? false
        :virheviesti virheviesti)))

  PysaytaTieturvallisuuspeitonHistoriataytto
  (process-event [_ app]
    (tuck-apurit/post!
      :pysayta-tieturvallisuuspeiton-historiataytto
      {}
      {:onnistui ->PysaytaTieturvallisuuspeitonHistoriatayttoOnnistui
       :epaonnistui ->PysaytaTieturvallisuuspeitonHistoriatayttoEpaonnistui
       :paasta-virhe-lapi? true})
    (assoc-in app
      [:tieturvallisuuspeiton-historiataytto :pysaytys-pyydetty?]
      true))

  PysaytaTieturvallisuuspeitonHistoriatayttoOnnistui
  (process-event [{:keys [vastaus]} app]
    (case (:tila vastaus)
      :pysaytys-pyydetty
      (viesti/nayta-toast! "Pysäytys toteutetaan seuraavan jakson jälkeen."
        :onnistui)

      :ei-kaynnissa
      (viesti/nayta-toast! "Historiatäyttö ei ole enää käynnissä."
        :varoitus viesti/viestin-nayttoaika-pitka))
    (hae-tieturvallisuuspeiton-ajotiedot! false)
    (if (= :ei-kaynnissa (:tila vastaus))
      (assoc-in app
        [:tieturvallisuuspeiton-historiataytto :kaynnissa?]
        false)
      app))

  PysaytaTieturvallisuuspeitonHistoriatayttoEpaonnistui
  (process-event [_ app]
    (viesti/nayta-toast!
      "Historiatäytön pysäytys epäonnistui."
      :varoitus
      viesti/viestin-nayttoaika-pitka)
    (assoc-in app
      [:tieturvallisuuspeiton-historiataytto :pysaytys-pyydetty?]
      false))

  HaeKattavuus
  (process-event [_ app]
    (tuck-apurit/post!
      :hae-ajon-kattavuus
      (kattavuuden-pyynto (:tieturvallisuuspeiton-historiataytto app))
      {:onnistui ->HaeKattavuusOnnistui
       :epaonnistui ->HaeKattavuusEpaonnistui
       :paasta-virhe-lapi? true})
    (update-in app [:tieturvallisuuspeiton-historiataytto :kattavuus]
      assoc :kaynnissa? true :virhe? false))

  HaeKattavuusOnnistui
  (process-event [{:keys [vastaus]} app]
    (assoc-in app [:tieturvallisuuspeiton-historiataytto :kattavuus]
      (if (= :aikakatkaisu (:virhe vastaus))
        {:kaynnissa? false
         :virhe? true
         :virheviesti "Tarkistus keskeytyi aikarajaan. Rajaa kohdetta tai hoitovuotta ja yritä uudelleen."}
        {:kaynnissa? false
         :virhe? false
         :rivit (:rivit vastaus)
         :yhteenveto (:yhteenveto vastaus)})))

  HaeKattavuusEpaonnistui
  (process-event [_ app]
    (viesti/nayta-toast! "Kattavuuden tarkistus epäonnistui. Tarkista palvelinloki."
      :varoitus viesti/viestin-nayttoaika-pitka)
    (update-in app [:tieturvallisuuspeiton-historiataytto :kattavuus]
      assoc :kaynnissa? false :virhe? true))

  LaskeLaskettavatJaksot
  (process-event [_ app]
    (hae-tieturvallisuuspeiton-ajotiedot!
      true
      ->LaskeLaskettavatJaksotOnnistui
      ->LaskeLaskettavatJaksotEpaonnistui)
    (assoc-in app [:tieturvallisuuspeitto :laskenta-kaynnissa?] true))

  LaskeLaskettavatJaksotOnnistui
  (process-event [{:keys [vastaus]} app]
    (update app :tieturvallisuuspeitto
      assoc
      :laskenta-kaynnissa? false
      :laskettavia-yhteensa (:laskettavia-yhteensa vastaus)))

  LaskeLaskettavatJaksotEpaonnistui
  (process-event [_ app]
    (viesti/nayta-toast! "Laskettavien jaksojen määrän laskenta epäonnistui."
      :varoitus viesti/viestin-nayttoaika-pitka)
    (assoc-in app [:tieturvallisuuspeitto :laskenta-kaynnissa?] false))

  VapautaJumittunutTieturvallisuuspeitonAjo
  (process-event [_ app]
    (tuck-apurit/post!
      :vapauta-jumittunut-tieturvallisuuspeiton-ajo
      {}
      {:onnistui ->VapautaJumittunutTieturvallisuuspeitonAjoOnnistui
       :epaonnistui ->VapautaJumittunutTieturvallisuuspeitonAjoEpaonnistui
       :paasta-virhe-lapi? true})
    (assoc app :vapautus-kaynnissa? true))

  VapautaJumittunutTieturvallisuuspeitonAjoOnnistui
  (process-event [{:keys [vastaus]} app]
    (case (:tila vastaus)
      :vapautettu
      (viesti/nayta-toast! "Jumittunut ajo vapautettiin. Voit käynnistää ajon uudelleen."
        :onnistui)

      :ajo-kaynnissa
      (viesti/nayta-toast!
        "Ajo on oikeasti käynnissä, joten sitä ei vapautettu. Käytä Pysäytä-painiketta."
        :varoitus viesti/viestin-nayttoaika-pitka))
    (hae-tieturvallisuuspeiton-ajotiedot! false)
    (cond-> (assoc app :vapautus-kaynnissa? false)
      (= :vapautettu (:tila vastaus))
      (-> (update :tieturvallisuuspeitto assoc :kaynnissa? false)
        (update :tieturvallisuuspeiton-historiataytto
          assoc :kaynnissa? false :pysaytys-pyydetty? false))))

  VapautaJumittunutTieturvallisuuspeitonAjoEpaonnistui
  (process-event [_ app]
    (viesti/nayta-toast! "Ajon vapautus epäonnistui."
      :varoitus viesti/viestin-nayttoaika-pitka)
    (assoc app :vapautus-kaynnissa? false)))
