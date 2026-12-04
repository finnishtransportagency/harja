(ns harja.tiedot.hallinta.tyokalut.ajastukset-tiedot
  "Ajastusten ui controlleri."
    (:require [cljs.core.async :refer [>! alts! chan timeout]]
              [reagent.core :refer [atom] :as reagent]
            [tuck.core :as tuck]
              [harja.domain.ajastukset :as ajastukset-domain]
            [harja.tyokalut.tuck :as tuck-apurit]
              [harja.ui.viesti :as viesti])
    (:require-macros [cljs.core.async.macros :refer [go go-loop]]))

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
                  :virheviesti nil}
                 :tieturvallisuuspeiton-historiataytto
                 {:kaynnissa? false
                  :pysaytys-pyydetty? false
                  :kohde :kaikki
                  :valittu-urakka-id nil
                  :valittu-evk-id nil
                  :valittu-hoitovuosi nil
                  :maksimikesto-minuutteina nil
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

(defrecord HaeTieturvallisuuspeitonAjotiedot [])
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
(defrecord AjaTieturvallisuuspeitonHistoriataytto [])
(defrecord AjaTieturvallisuuspeitonHistoriatayttoOnnistui [vastaus])
(defrecord AjaTieturvallisuuspeitonHistoriatayttoEpaonnistui [vastaus])
(defrecord PysaytaTieturvallisuuspeitonHistoriataytto [])
(defrecord PysaytaTieturvallisuuspeitonHistoriatayttoOnnistui [vastaus])
(defrecord PysaytaTieturvallisuuspeitonHistoriatayttoEpaonnistui [vastaus])

(defn- hae-tieturvallisuuspeiton-ajotiedot! []
  (tuck-apurit/post!
    :hae-tieturvallisuuspeiton-ajotiedot
    {}
    {:onnistui ->HaeTieturvallisuuspeitonAjotiedotOnnistui
     :epaonnistui ->HaeTieturvallisuuspeitonAjotiedotEpaonnistui
     :paasta-virhe-lapi? true}))

(defn- historiatayton-aloitustiedot [historiataytto]
       (let [{:keys [kohde valittu-urakka-id valittu-evk-id
                     valittu-hoitovuosi maksimikesto-minuutteina]}
             historiataytto]
            (cond-> {:kohde kohde
                     :maksimikesto-sekunteina
                     (* 60 (or maksimikesto-minuutteina 0))}
                    (= :urakka kohde) (assoc :urakka-id valittu-urakka-id)
                    (= :elinvoimakeskus kohde) (assoc :evk-id valittu-evk-id)
                    valittu-hoitovuosi (assoc :hoitokauden-alkuvuosi
                                              valittu-hoitovuosi))))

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
                :virheviesti nil})
              (cond->
               (and kaytettava-historiatila? kohde)
               (assoc
                :kohde kohde
                :valittu-urakka-id (:urakka-id rajaus)
                :valittu-evk-id (:evk-id rajaus)
                :valittu-hoitovuosi
                (:hoitokauden-alkuvuosi rajaus))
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
  (process-event [_ app]
    (hae-tieturvallisuuspeiton-ajotiedot!)
    (assoc-in app [:tieturvallisuuspeitto :haku-kaynnissa?] true))

  HaeTieturvallisuuspeitonAjotiedotOnnistui
  (process-event [{:keys [vastaus]} app]
    (let [viimeisin-yritys (:viimeisin-yritys vastaus)
          kaynnissa? (and (some? viimeisin-yritys)
                          (nil? (:onnistunut viimeisin-yritys)))]
                                     (-> app
                                       (update :tieturvallisuuspeitto
        merge
        {:haku-kaynnissa? false
         :kaynnissa? kaynnissa?
         :urakat (:urakat vastaus)
                                                :erankoko (or (get-in app
                                                                      [:tieturvallisuuspeitto :erankoko])
                       (:oletus-erankoko vastaus))
         :laskettavia-yhteensa (:laskettavia-yhteensa vastaus)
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
                                                   (e! (->HaeTieturvallisuuspeitonAjotiedot))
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
                                             :virheviesti virheviesti)))

                 ValitseHistoriataytonKohde
                 (process-event [{:keys [kohde]} app]
                                (update app :tieturvallisuuspeiton-historiataytto
                                        assoc
                                        :kohde kohde
                                        :valittu-urakka-id nil
                                        :valittu-evk-id nil
                                        :valittu-hoitovuosi nil
                                        :virheviesti nil))

                 ValitseHistoriataytonUrakka
                 (process-event [{:keys [urakka-id]} app]
                                (update app :tieturvallisuuspeiton-historiataytto
                                        assoc
                                        :valittu-urakka-id urakka-id
                                        :valittu-hoitovuosi nil
                                        :virheviesti nil))

                 ValitseHistoriataytonElinvoimakeskus
                 (process-event [{:keys [evk-id]} app]
                                (update app :tieturvallisuuspeiton-historiataytto
                                        assoc
                                        :valittu-evk-id evk-id
                                        :valittu-hoitovuosi nil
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
                                          (hae-tieturvallisuuspeiton-ajotiedot!))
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
                                (hae-tieturvallisuuspeiton-ajotiedot!)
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
                                          false)))
