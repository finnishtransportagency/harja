(ns harja.palvelin.tyokalut.jatkuva-ajo
  "Käsittelee adapterin hakemia työyksiköitä aikarajan ja pysäytyspyyntöjen mukaan.
  Ajo käyttää tietokantalukkoa ja tallentaa etenemisen ajolokiin. Mittaustiedot
  ja aloituksen rajaukset on suunniteltu tieturvallisuuspeiton laskentaa varten."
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
(s/def ::tarkastuksia nat-int?)
(s/def ::tyoyksikon-tulos
  (s/keys :req-un [::tarkastuksia]))
(s/def ::kasitellyt-jaksot nat-int?)
(s/def ::jaljella-olevat-jaksot (s/nilable nat-int?))
(s/def ::kesto-ms nat-int?)
(s/def ::viimeisin-jakso (s/nilable map?))
(s/def ::viimeisin-virhe (s/nilable map?))
(s/def ::mittaus
  (s/keys :req-un [::kasitellyt-jaksot ::jaljella-olevat-jaksot ::tarkastuksia
                   ::kesto-ms ::viimeisin-jakso ::viimeisin-virhe]))
(s/def ::ilmoita-aloituksesta! fn?)
(s/def ::mittaus? boolean?)
(s/def ::adapteri
  (s/keys :req-un [::lukon-tunniste
                   ::lukon-vanhenemisaika-sekunteina
                   ::hae-tyot
                   ::kasittele-tyo]
    :opt-un [::ilmoita-aloituksesta! ::mittaus?]))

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
  [db ajo-id tila {:keys [kasitelty-maara onnistunut virhe valmistunut? mittaus]}]
  (when (some? mittaus)
    (when-not (s/valid? ::mittaus mittaus)
      (throw (ex-info "Jatkuvan ajon mittaus ei vastaa odotettua muotoa"
               {:selitys (s/explain-data ::mittaus mittaus)}))))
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

(defn- aloita-loki! [db {:keys [ajotyyppi suoritustapa
                                maksimikesto-sekunteina rajaus]}]
  (let [{:keys [urakka-id evk-id hoitokauden-alkuvuosi]} rajaus
        ajo-id (:id
                (ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<!
                  db
                  {:tyyppi ajotyyppi
                   :suoritustapa (name suoritustapa)
                   :maksimikesto_sekunteina maksimikesto-sekunteina
                   :rajaus (cheshire/generate-string rajaus)
                   :urakka_id urakka-id
                   :hoitokauden_alkuvuosi hoitokauden-alkuvuosi
                   :evk_id evk-id}))]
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

(defn- varmista-tyoyksikon-tulos! [tulos]
  (when-not (s/valid? ::tyoyksikon-tulos tulos)
    (throw (ex-info "Jatkuvan ajon mittaustieto ei vastaa odotettua muotoa"
             {:selitys (s/explain-data ::tyoyksikon-tulos tulos)})))
  tulos)

(defn- lopputulos
  [tila kasitelty-maara tyoyksikoita-yhteensa]
  {:tila tila
   :kasitelty-maara kasitelty-maara
   :laskettavia-yhteensa tyoyksikoita-yhteensa
   :laskettavia-jaljella (- tyoyksikoita-yhteensa kasitelty-maara)})

(defn aja!
  [db aloitus {:keys [lukon-tunniste lukon-vanhenemisaika-sekunteina
                      hae-tyot kasittele-tyo kuvaa-tyo nyt-ms-fn
                      ilmoita-aloituksesta! mittaus?]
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
            (let [ajo-id (aloita-loki! db aloitus)
                  kaynnissa (siirry-tilaan aloitus :kaynnissa)
                  alku-ms (nyt-ms-fn)
                  kasitellyt (atom 0)
                  mittaus (atom {:kasitellyt-jaksot 0
                                 :jaljella-olevat-jaksot nil
                                 :tarkastuksia 0
                                 :kesto-ms 0
                                 :viimeisin-jakso nil
                                 :viimeisin-virhe nil})]
              (try
                (paivita-loki!
                  db ajo-id :kaynnissa
                  {:kasitelty-maara 0
                   :onnistunut nil
                   :mittaus (when mittaus? @mittaus)})
                (ilmoita-aloituksesta!)
                (let [tyoyksikot
                      (varmista-tyoyksikot!
                        (hae-tyot db (:rajaus aloitus)))
                      yhteensa (count tyoyksikot)]
                  (swap! mittaus assoc :jaljella-olevat-jaksot yhteensa)
                  (paivita-loki! db ajo-id :kaynnissa
                    {:kasitelty-maara 0
                     :onnistunut nil
                     :mittaus (when mittaus? @mittaus)})
                  (loop [jaljella tyoyksikot
                         kasitelty-maara 0]
                    (cond
                      (empty? jaljella)
                      (let [tila (siirry-tilaan kaynnissa :valmis)]
                        (paivita-loki!
                          db ajo-id (:tila tila)
                          {:kasitelty-maara kasitelty-maara
                           :onnistunut true
                           :mittaus (when mittaus?
                                      (assoc @mittaus
                                        :kesto-ms (- (nyt-ms-fn) alku-ms)))
                           :valmistunut? true})
                        (lopputulos :valmis kasitelty-maara yhteensa))

                      (pysaytys-pyydetty? db ajo-id)
                      (let [tila (siirry-tilaan kaynnissa :pysaytetty)]
                        (paivita-loki!
                          db ajo-id (:tila tila)
                          {:kasitelty-maara kasitelty-maara
                           :onnistunut nil
                           :mittaus (when mittaus? @mittaus)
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
                           :mittaus (when mittaus? @mittaus)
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
                                      (let [tulos (kasittele-tyo db tyoyksikko)]
                                        (if mittaus?
                                          (varmista-tyoyksikon-tulos! tulos)
                                          tulos))
                                      (catch Exception e
                                        (when mittaus?
                                          (swap! mittaus assoc
                                            :viimeisin-virhe
                                            (merge (kuvaa-tyo tyoyksikko)
                                              {:viesti "Historiatäytön jakso epäonnistui."
                                               :tila "epaonnistunut"
                                               :tarkastuksia 0
                                               :kesto-ms (- (nyt-ms-fn) jakso-alku-ms)})))
                                        (throw
                                          (ex-info "Jatkuvan ajon työyksikkö epäonnistui"
                                            {:tyoyksikko (kuvaa-tyo tyoyksikko)}
                                            e))))
                              uusi-maara (inc kasitelty-maara)
                              kuvaus (kuvaa-tyo tyoyksikko)
                              jakso (assoc kuvaus
                                      :tila (or (:tila tulos) :valmis)
                                      :tarkastuksia (or (:tarkastuksia tulos) 0)
                                      :kesto-ms (- (nyt-ms-fn) jakso-alku-ms))]
                          (reset! kasitellyt uusi-maara)
                          (swap! mittaus merge
                            {:kasitellyt-jaksot uusi-maara
                             :jaljella-olevat-jaksot (- yhteensa uusi-maara)
                             :tarkastuksia (+ (:tarkastuksia @mittaus)
                                              (or (:tarkastuksia tulos) 0))
                             :kesto-ms (- (nyt-ms-fn) alku-ms)
                             :viimeisin-jakso jakso})
                          (paivita-loki!
                            db ajo-id :kaynnissa
                            {:kasitelty-maara uusi-maara
                             :onnistunut nil
                             :mittaus (when mittaus? @mittaus)})
                          (recur (rest jaljella) uusi-maara))))))
                (catch Exception e
                  (let [tyoyksikko (:tyoyksikko (ex-data e))
                        turvallinen-virhe {:viesti "Historiatäytön jakso epäonnistui."
                                           :tyoyksikko tyoyksikko}
                        virhe (if mittaus?
                                turvallinen-virhe
                                {:viesti (.getMessage e)
                                 :tyoyksikko tyoyksikko})]
                    (when mittaus?
                      (swap! mittaus
                        (fn [m]
                          (-> m
                            (assoc :kesto-ms (- (nyt-ms-fn) alku-ms))
                            (update :viimeisin-virhe
                              #(or % turvallinen-virhe))))))
                    (paivita-loki!
                      db ajo-id :virhe
                      {:kasitelty-maara @kasitellyt
                       :onnistunut false
                       :virhe virhe
                       :mittaus (when mittaus? @mittaus)
                       :valmistunut? true}))
                  (throw e))))))
        (finally
          (when-not (lukot-kyselyt/vapauta-lukko!
                      db lukon-tunniste omistaja)
            (log/error "Jatkuvan ajon omistamaa lukkoa ei voitu vapauttaa"
              {:lukon-tunniste lukon-tunniste
               :omistaja omistaja})))))))
