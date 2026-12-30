(ns harja.tiedot.hallinta.tyokalut.kayttoliittyma-inventaario
  (:require [tuck.core :as tuck]
            [harja.tyokalut.tuck :as tuck-apurit]))


(defrecord HaeTiedot [])
(defrecord HakuOnnistui [tarkistetut])
(defrecord HakuEpaonnistui [vastaus])
(defrecord TallennaTarkistus [id tarkistettu?])
(defrecord TallennusOnnistui [vastaus])
(defrecord TallennusEpaonnistui [vastaus id])


(extend-protocol tuck/Event
  HaeTiedot
  (process-event [_ {:keys [haku tallennetaan] :as app}]
    (if (or (= haku :kaynnissa) (seq tallennetaan))
      app
      (tuck-apurit/post!
        (assoc app :haku :kaynnissa)
        :hae-kayttoliittyma-inventaario {}
        {:onnistui ->HakuOnnistui
         :epaonnistui ->HakuEpaonnistui})))

  HakuOnnistui
  (process-event [{:keys [tarkistetut]} app]
    (assoc app
      :haku :onnistui
      :tarkistetut (set tarkistetut)
      :tallennetaan #{}
      :tallennusvirheet #{}))

  HakuEpaonnistui
  (process-event [_ app]
    (assoc app :haku :epaonnistui))

  TallennaTarkistus
  (process-event [{:keys [id tarkistettu?]} {:keys [haku tallennetaan] :as app}]
    (if (and
          (= haku :onnistui)
          (not (contains? tallennetaan id)))
      
      (tuck-apurit/post! (-> app
                           (update :tallennetaan conj id)
                           (update :tallennusvirheet disj id))
        :tallenna-kayttoliittyma-inventaarion-tarkistus
        {:id id :tarkistettu? tarkistettu?}
        {:onnistui ->TallennusOnnistui
         :epaonnistui ->TallennusEpaonnistui
         :epaonnistui-parametrit [id]})
      app))

  TallennusOnnistui
  (process-event [{{:keys [id tarkistettu?]} :vastaus} app]
    (-> app
      (update :tallennetaan disj id)
      (update :tarkistetut (if tarkistettu? conj disj) id)))

  TallennusEpaonnistui
  (process-event [{:keys [id]} app]
    (-> app
      (update :tallennetaan disj id)
      (update :tallennusvirheet conj id))))
