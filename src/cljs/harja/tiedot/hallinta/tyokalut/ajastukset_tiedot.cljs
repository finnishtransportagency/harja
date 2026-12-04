(ns harja.tiedot.hallinta.tyokalut.ajastukset-tiedot
  "Ajastusten ui controlleri."
  (:require [reagent.core :refer [atom] :as reagent]
            [tuck.core :as tuck]
            [harja.tyokalut.tuck :as tuck-apurit]
            [harja.ui.viesti :as viesti]))

(def tila (atom {:kustannusarvioidut-tyot-toteumiksi-kaynnissa false
                 :tieturvallisuuspeitto
                 {:haku-kaynnissa? false
                  :kaynnissa? false
                  :urakat []
                  :valittu-urakka-id nil
                  :valittu-hoitovuosi nil
                  :erankoko nil
                  :laskettavia-yhteensa nil
                  :laskettavia-jaljella nil
                  :viimeisin-yritys nil
                  :viimeisin-onnistunut nil
                  :virheviesti nil}}))

(defrecord AjaKustannusarvioidutTyotToteumiksi [])
(defrecord AjaKustannusarvioidutTyotToteumiksiOnnistui [vastaus])
(defrecord AjaKustannusarvioidutTyotToteumiksiEpaonnistui [vastaus])

(defrecord AjaKasitteleUrakatMaksueriksi [])
(defrecord AjaKasitteleUrakatMaksueriksiOnnistui [vastaus])
(defrecord AjaKasitteleUrakatMaksueriksiEpaonnistui [vastaus])

(defrecord HaeTieturvallisuuspeitonAjotiedot [])
(defrecord HaeTieturvallisuuspeitonAjotiedotOnnistui [vastaus])
(defrecord HaeTieturvallisuuspeitonAjotiedotEpaonnistui [vastaus])
(defrecord ValitseTieturvallisuuspeitonUrakka [urakka-id])
(defrecord ValitseTieturvallisuuspeitonHoitovuosi [hoitovuosi])
(defrecord ValitseTieturvallisuuspeitonErankoko [erankoko])
(defrecord AjaTieturvallisuuspeitto [])
(defrecord AjaTieturvallisuuspeittoOnnistui [vastaus])
(defrecord AjaTieturvallisuuspeittoEpaonnistui [vastaus])

(defn- hae-tieturvallisuuspeiton-ajotiedot! []
  (tuck-apurit/post!
    :hae-tieturvallisuuspeiton-ajotiedot
    {}
    {:onnistui ->HaeTieturvallisuuspeitonAjotiedotOnnistui
     :epaonnistui ->HaeTieturvallisuuspeitonAjotiedotEpaonnistui
     :paasta-virhe-lapi? true}))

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
  (process-event [_ app]
    (hae-tieturvallisuuspeiton-ajotiedot!)
    (assoc-in app [:tieturvallisuuspeitto :haku-kaynnissa?] true))

  HaeTieturvallisuuspeitonAjotiedotOnnistui
  (process-event [{:keys [vastaus]} app]
    (let [viimeisin-yritys (:viimeisin-yritys vastaus)
          kaynnissa? (and (some? viimeisin-yritys)
                          (nil? (:onnistunut viimeisin-yritys)))]
      (update app :tieturvallisuuspeitto
        merge
        {:haku-kaynnissa? false
         :kaynnissa? kaynnissa?
         :urakat (:urakat vastaus)
         :erankoko (or (get-in app [:tieturvallisuuspeitto :erankoko])
                       (:oletus-erankoko vastaus))
         :laskettavia-yhteensa (:laskettavia-yhteensa vastaus)
         :viimeisin-yritys viimeisin-yritys
         :viimeisin-onnistunut (:viimeisin-onnistunut vastaus)
         :virheviesti nil})))

  HaeTieturvallisuuspeitonAjotiedotEpaonnistui
  (process-event [_ app]
    (viesti/nayta-toast! "Ajotietojen haku epäonnistui."
      :varoitus viesti/viestin-nayttoaika-pitka)
    (assoc-in app [:tieturvallisuuspeitto :haku-kaynnissa?] false))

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
    (hae-tieturvallisuuspeiton-ajotiedot!)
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
        :virheviesti virheviesti))))
