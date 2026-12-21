(ns harja.palvelin.tyokalut.jatkuva-ajo
  "Käsittelee adapterin hakemia työyksiköitä aikarajan ja pysäytyspyyntöjen mukaan.
  Ajo käyttää tietokantalukkoa ja tallentaa etenemisen ajolokiin. Tehtäväkohtainen
  adapteri omistaa aloituksen rajauksen, tuloksen ja mahdollisen mittauksen."
  (:require [cheshire.core :as cheshire]
            [clojure.spec.alpha :as s]
            [clojure.string :as str]
            [harja.domain.ajastukset :as ajastukset]
            [harja.kyselyt.ajastetut-tehtavat-kyselyt :as ajastetut-tehtavat-kyselyt]
            [harja.kyselyt.lukot :as lukot-kyselyt]
            [harja.palvelin.tyokalut.lukot :as lukitus]
            [taoensso.timbre :as log]))

(def +minimi-aikabudjetti-sekunteina+ ajastukset/+minimi-aikabudjetti-sekunteina+)
(def +maksimi-aikabudjetti-sekunteina+ ajastukset/+maksimi-aikabudjetti-sekunteina+)

(def +elinkaaren-tilat+
  #{:aloitettu :kaynnissa :budjetti-taynna :pysaytetty :valmis :virhe})

(def ^:private +sallitut-siirtymat+
  {:aloitettu #{:kaynnissa :virhe}
   :kaynnissa #{:budjetti-taynna :pysaytetty :valmis :virhe}})

(s/def ::tila +elinkaaren-tilat+)
(s/def ::ajotyyppi (s/and string? #(not (str/blank? %))))
(s/def ::suoritustapa #{:yoajo :historiataytto})
(s/def ::maksimikesto-sekunteina
  (s/and int?
    #(<= +minimi-aikabudjetti-sekunteina+
         %
         +maksimi-aikabudjetti-sekunteina+)))
(s/def ::rajaus map?)
(s/def ::aloitus
  (s/keys :req-un [::ajotyyppi
                   ::suoritustapa
                   ::maksimikesto-sekunteina
                   ::rajaus]))
(s/def ::lukon-tunniste (s/and string? #(not (str/blank? %))))
(s/def ::lukon-vanhenemisaika-sekunteina pos-int?)
(s/def ::hae-tyot fn?)
(s/def ::kasittele-tyo fn?)
(s/def ::ilmoita-aloituksesta! fn?)
(s/def ::aloita fn?)
(s/def ::onnistui fn?)
(s/def ::virhe fn?)
(s/def ::paata fn?)
(s/def ::tyot-haettu fn?)
(s/def ::varmista-mittaus! fn?)
(s/def ::muunna-virhe fn?)
(s/def ::muunna-lokin-rajaus fn?)
(s/def ::varmista-lokin-rajaus! fn?)
(s/def ::mittaus
  (s/keys :req-un [::aloita ::onnistui]
    :opt-un [::virhe ::paata ::tyot-haettu ::varmista-mittaus!]))
(s/def ::adapteri
  (s/keys :req-un [::lukon-tunniste
                   ::lukon-vanhenemisaika-sekunteina
                   ::hae-tyot
                   ::kasittele-tyo]
    :opt-un [::ilmoita-aloituksesta! ::mittaus ::muunna-virhe
             ::muunna-lokin-rajaus ::varmista-lokin-rajaus! ::kuvaa-tyo
             ::nyt-ms-fn]))

(defn muodosta-aloitus [tiedot]
  (when-not (s/valid? ::aloitus tiedot)
    (throw (ex-info "Jatkuvan ajon aloitus ei vastaa sopimusta"
             {:selitys (s/explain-data ::aloitus tiedot)})))
  (assoc tiedot :tila :aloitettu))

(defn siirry-tilaan [ajo tila]
  (when-not (and (s/valid? ::tila tila)
              (contains? (get +sallitut-siirtymat+ (:tila ajo)) tila))
    (throw (ex-info "Jatkuvan ajon tilasiirtymä ei ole sallittu"
             {:nykyinen-tila (:tila ajo)
              :uusi-tila tila})))
  (assoc ajo :tila tila))

(defn- varmista-adapteri! [adapteri]
  (when-not (s/valid? ::adapteri adapteri)
    (throw (ex-info "Jatkuvan ajon adapteri ei vastaa sopimusta"
             {:selitys (s/explain-data ::adapteri adapteri)})))
  adapteri)

(defn- paivita-loki!
  [db ajo-id tila {:keys [kasitelty-maara onnistunut virhe valmistunut? mittaus
                          varmista-mittaus!]}]
  (when varmista-mittaus!
    (varmista-mittaus! mittaus))
  (ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
    db
    (cond-> {:id ajo-id
             :tila (name tila)
             :onnistunut onnistunut
             :kasitelty_maara kasitelty-maara
             :virhe (:viesti virhe)
             :virhe_tiedot (when virhe (cheshire/generate-string virhe))
             :mittaus (when (some? mittaus) (cheshire/generate-string mittaus))
             :valmistunut (boolean valmistunut?)})))

(defn- varmista-lokin-rajaus! [rajaus varmista!]
  (if varmista!
    (varmista! rajaus)
    (when-not (map? rajaus)
      (throw (ex-info "Jatkuvan ajon lokirajaus ei vastaa sopimusta"
               {:kentta :loki-rajaus
                :odotettu "map"
                :todellinen-tyyppi (type rajaus)
                :rajaus rajaus}))))
  rajaus)

(defn- aloita-loki! [db {:keys [ajotyyppi suoritustapa
                                maksimikesto-sekunteina rajaus]}
                     muunna-lokin-rajaus varmista-lokin-rajaus]
  (let [lokin-rajaus (if muunna-lokin-rajaus
                       (muunna-lokin-rajaus rajaus)
                       {})
        lokin-rajaus (varmista-lokin-rajaus! lokin-rajaus varmista-lokin-rajaus)
        ajo-id (:id
                (ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo-lokilla<!
                  db
                  (merge {:tyyppi ajotyyppi
                          :suoritustapa (name suoritustapa)
                          :maksimikesto_sekunteina maksimikesto-sekunteina
                          :rajaus (cheshire/generate-string rajaus)
                          :loki-rajaus lokin-rajaus})))]
    (when-not (pos-int? ajo-id)
      (throw (ex-info "Jatkuvan ajon lokirivi ei vastaa odotettua muotoa"
               {:ajo-id ajo-id})))
    ajo-id))

(defn- pysaytys-pyydetty? [db ajo-id]
  (let [rivi (first
               (ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                 db {:id ajo-id}))]
    (when-not (and (map? rivi)
                (contains? rivi :pysaytys_pyydetty)
                (boolean? (:pysaytys_pyydetty rivi)))
      (throw (ex-info "Jatkuvan ajon pysäytystieto ei vastaa odotettua muotoa"
               {:rivi rivi
                :ajo-id ajo-id})))
    (:pysaytys_pyydetty rivi)))

(defn- varmista-tyoyksikot! [tyoyksikot]
  (when-not (s/valid? (s/coll-of map?) tyoyksikot)
    (throw (ex-info "Jatkuvan ajon adapteri palautti virheelliset työyksiköt"
             {:selitys (s/explain-data (s/coll-of map?) tyoyksikot)})))
  (vec tyoyksikot))

(defn- liita-toissijainen-virhe! [alkuperainen toissijainen]
  (.addSuppressed alkuperainen toissijainen)
  alkuperainen)

(defn- mittaus-tapahtuma [mittaus mittaus-adapter tapahtuma]
  (if-let [paivita (:onnistui mittaus-adapter)]
    (paivita mittaus tapahtuma)
    mittaus))

(defn- mittaus-virhe [mittaus mittaus-adapter tapahtuma]
  (if-let [paivita (:virhe mittaus-adapter)]
    (paivita mittaus tapahtuma)
    mittaus))

(defn- paata-mittaus [mittaus mittaus-adapter tapahtuma]
  (if-let [paata (:paata mittaus-adapter)]
    (paata mittaus tapahtuma)
    mittaus))

(defn- lopputulos
  [tila kasitelty-maara tyoyksikoita-yhteensa]
  {:tila tila
   :kasitelty-maara kasitelty-maara
   :tyoyksikoita-yhteensa tyoyksikoita-yhteensa
   :tyoyksikoita-jaljella (- tyoyksikoita-yhteensa kasitelty-maara)})

(defn aja!
  [db aloitus {:keys [lukon-tunniste lukon-vanhenemisaika-sekunteina
                      hae-tyot kasittele-tyo kuvaa-tyo nyt-ms-fn
                      ilmoita-aloituksesta!]
               :as adapteri
               :or {kuvaa-tyo identity
                    nyt-ms-fn #(System/currentTimeMillis)
                    ilmoita-aloituksesta! (fn [])}}]
  (varmista-adapteri! adapteri)
  (when-not (and (= :aloitettu (:tila aloitus))
              (s/valid? ::aloitus (dissoc aloitus :tila)))
    (throw (ex-info "Jatkuvan ajon aloitus ei vastaa käynnistettävää muotoa"
             {:aloitus aloitus})))
  (let [omistaja (lukot-kyselyt/varaa-lukko!
                   db lukon-tunniste lukon-vanhenemisaika-sekunteina)]
    (if-not omistaja
      {:tila :lukossa}
      (try
        (lukitus/aja-lukkoa-uusien
          db lukon-tunniste omistaja lukon-vanhenemisaika-sekunteina
          (fn []
            (let [ajo-id (aloita-loki! db aloitus
                           (:muunna-lokin-rajaus adapteri)
                           (:varmista-lokin-rajaus! adapteri))
                  kaynnissa (siirry-tilaan aloitus :kaynnissa)
                  alku-ms (nyt-ms-fn)
                  kasitellyt (atom 0)
                  mittaus-adapter (:mittaus adapteri)
                  mittaus (atom nil)]
              (try
                (when-let [aloita (:aloita mittaus-adapter)]
                  (reset! mittaus (aloita nil)))
                (paivita-loki!
                  db ajo-id :kaynnissa
                  {:kasitelty-maara 0
                   :onnistunut nil
                   :mittaus @mittaus
                   :varmista-mittaus! (:varmista-mittaus! mittaus-adapter)})
                (ilmoita-aloituksesta!)
                (let [tyoyksikot
                      (varmista-tyoyksikot!
                        (hae-tyot db (:rajaus aloitus)))
                      yhteensa (count tyoyksikot)]
                  (when-let [paivita (:tyot-haettu mittaus-adapter)]
                    (swap! mittaus paivita yhteensa))
                  (paivita-loki! db ajo-id :kaynnissa
                    {:kasitelty-maara 0
                     :onnistunut nil
                     :mittaus @mittaus
                     :varmista-mittaus! (:varmista-mittaus! mittaus-adapter)})
                  (loop [jaljella tyoyksikot
                         kasitelty-maara 0]
                    (cond
                      (empty? jaljella)
                      (let [tila (siirry-tilaan kaynnissa :valmis)]
                        (paivita-loki!
                          db ajo-id (:tila tila)
                          {:kasitelty-maara kasitelty-maara
                           :onnistunut true
                           :mittaus (when @mittaus
                                      (paata-mittaus
                                        @mittaus mittaus-adapter
                                        {:tila :valmis
                                         :kesto-ms (- (nyt-ms-fn) alku-ms)}))
                           :varmista-mittaus! (:varmista-mittaus! mittaus-adapter)
                           :valmistunut? true})
                        (lopputulos :valmis kasitelty-maara yhteensa))

                      (pysaytys-pyydetty? db ajo-id)
                      (let [tila (siirry-tilaan kaynnissa :pysaytetty)]
                        (paivita-loki!
                          db ajo-id (:tila tila)
                          {:kasitelty-maara kasitelty-maara
                           :onnistunut nil
                           :mittaus @mittaus
                           :varmista-mittaus! (:varmista-mittaus! mittaus-adapter)
                           :valmistunut? true})
                        (lopputulos :pysaytetty kasitelty-maara yhteensa))

                      (and (pos? kasitelty-maara)
                        (>= (- (nyt-ms-fn) alku-ms)
                            (* 1000 (:maksimikesto-sekunteina aloitus))))
                      (let [tila (siirry-tilaan kaynnissa :budjetti-taynna)]
                        (paivita-loki!
                          db ajo-id (:tila tila)
                          {:kasitelty-maara kasitelty-maara
                           :onnistunut nil
                           :mittaus @mittaus
                           :varmista-mittaus! (:varmista-mittaus! mittaus-adapter)
                           :valmistunut? true})
                        (lopputulos :budjetti-taynna kasitelty-maara yhteensa))

                      :else
                      (let [tyoyksikko (first jaljella)]
                        (when-not (lukot-kyselyt/uudista-lukko?
                                    db lukon-tunniste omistaja)
                          (throw (ex-info "Jatkuvan ajon lukkoa ei voitu uusia"
                                   {:tyoyksikko (kuvaa-tyo tyoyksikko)})))
                        (let [jakso-alku-ms (nyt-ms-fn)
                              tulos (try
                                      (kasittele-tyo db tyoyksikko)
                                      (catch Exception e
                                        (throw
                                          (ex-info "Jatkuvan ajon työyksikkö epäonnistui"
                                            {:tyoyksikko (kuvaa-tyo tyoyksikko)
                                             :kesto-ms (- (nyt-ms-fn) jakso-alku-ms)}
                                            e))))
                              uusi-maara (inc kasitelty-maara)
                              tapahtuma {:tyoyksikko tyoyksikko
                                         :tulos tulos
                                         :kasitelty-maara uusi-maara
                                         :yhteensa yhteensa
                                         :kesto-ms (- (nyt-ms-fn) jakso-alku-ms)
                                         :kokonaiskesto-ms (- (nyt-ms-fn) alku-ms)}]
                          (reset! kasitellyt uusi-maara)
                          (swap! mittaus mittaus-tapahtuma mittaus-adapter tapahtuma)
                          (paivita-loki!
                            db ajo-id :kaynnissa
                            {:kasitelty-maara uusi-maara
                             :onnistunut nil
                             :mittaus @mittaus
                             :varmista-mittaus! (:varmista-mittaus! mittaus-adapter)})
                          (recur (rest jaljella) uusi-maara))))))
                (catch Exception e
                  (let [virhedata (ex-data e)
                        tyoyksikko (:tyoyksikko virhedata)
                        virhe (try
                                (if-let [muunna-virhe (:muunna-virhe adapteri)]
                                  (muunna-virhe e tyoyksikko)
                                  {:viesti (.getMessage e)
                                   :tyoyksikko tyoyksikko})
                                (catch Exception muunnosvirhe
                                  (liita-toissijainen-virhe! e muunnosvirhe)
                                  {:viesti "Jatkuvan ajon työyksikkö epäonnistui"
                                   :tyoyksikko tyoyksikko}))
                        mittaus-virhe (try
                                        (swap! mittaus mittaus-virhe mittaus-adapter
                                          {:tyoyksikko tyoyksikko
                                           :virhe e
                                           :kesto-ms (or (:kesto-ms virhedata)
                                                       (- (nyt-ms-fn) alku-ms))
                                           :kokonaiskesto-ms (- (nyt-ms-fn) alku-ms)})
                                        @mittaus
                                        (catch Exception mittausvirhe
                                          (liita-toissijainen-virhe! e mittausvirhe)
                                          (reset! mittaus nil)
                                          nil))
                        lokiparametrit {:kasitelty-maara @kasitellyt
                                        :onnistunut false
                                        :virhe virhe
                                        :mittaus mittaus-virhe
                                        :varmista-mittaus!
                                        (:varmista-mittaus! mittaus-adapter)
                                        :valmistunut? true}]
                    (try
                      (paivita-loki! db ajo-id :virhe lokiparametrit)
                      (catch Exception lokivirhe
                        (reset! mittaus nil)
                        (try
                          (paivita-loki! db ajo-id :virhe
                            (assoc lokiparametrit :mittaus nil
                              :varmista-mittaus! nil))
                          (catch Exception toinen-lokivirhe
                            (liita-toissijainen-virhe! e toinen-lokivirhe)
                            (liita-toissijainen-virhe! lokivirhe toinen-lokivirhe)))
                        (liita-toissijainen-virhe! e lokivirhe))))
                  (throw e))))))
        (finally
          (when-not (lukot-kyselyt/vapauta-lukko!
                      db lukon-tunniste omistaja)
            (log/error "Jatkuvan ajon omistamaa lukkoa ei voitu vapauttaa"
              {:lukon-tunniste lukon-tunniste
               :omistaja omistaja})))))))
