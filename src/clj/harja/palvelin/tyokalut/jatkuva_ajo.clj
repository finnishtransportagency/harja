(ns harja.palvelin.tyokalut.jatkuva-ajo
    (:require [cheshire.core :as cheshire]
              [clojure.spec.alpha :as s]
              [clojure.string :as str]
              [harja.kyselyt.ajastetut-tehtavat-kyselyt :as ajastetut-tehtavat-kyselyt]
              [harja.kyselyt.lukot :as lukot-kyselyt]
              [taoensso.timbre :as log]))

(def +minimi-aikabudjetti-sekunteina+ 60)
(def +maksimi-aikabudjetti-sekunteina+ (* 24 60 60))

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
(s/def ::adapteri
       (s/keys :req-un [::lukon-tunniste
                        ::lukon-vanhenemisaika-sekunteina
                        ::hae-tyot
                        ::kasittele-tyo]))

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
       [db ajo-id tila {:keys [kasitelty-maara onnistunut virhe valmistunut?]}]
       (ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
        db
        {:id ajo-id
         :tila (name tila)
         :onnistunut onnistunut
         :kasitelty_maara kasitelty-maara
         :virhe (:viesti virhe)
         :virhe_tiedot (when virhe (cheshire/generate-string virhe))
         :valmistunut (boolean valmistunut?)}))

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

(defn- lopputulos
       [tila kasitelty-maara tyoyksikoita-yhteensa]
       {:tila tila
        :kasitelty-maara kasitelty-maara
        :laskettavia-yhteensa tyoyksikoita-yhteensa
        :laskettavia-jaljella (- tyoyksikoita-yhteensa kasitelty-maara)})

(defn aja!
      [db aloitus {:keys [lukon-tunniste lukon-vanhenemisaika-sekunteina
                          hae-tyot kasittele-tyo kuvaa-tyo nyt-ms-fn]
                   :as adapteri
                   :or {kuvaa-tyo identity
                        nyt-ms-fn #(System/currentTimeMillis)}}]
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
                    (let [ajo-id (aloita-loki! db aloitus)
                          kaynnissa (siirry-tilaan aloitus :kaynnissa)
                          alku-ms (nyt-ms-fn)
                          kasitellyt (atom 0)]
                         (try
                          (paivita-loki!
                           db ajo-id :kaynnissa
                           {:kasitelty-maara 0 :onnistunut nil})
                          (let [tyoyksikot
                                (varmista-tyoyksikot!
                                 (hae-tyot db (:rajaus aloitus)))
                                yhteensa (count tyoyksikot)]
                               (loop [jaljella tyoyksikot
                                      kasitelty-maara 0]
                                     (cond
                                      (empty? jaljella)
                                      (let [tila (siirry-tilaan kaynnissa :valmis)]
                                           (paivita-loki!
                                            db ajo-id (:tila tila)
                                            {:kasitelty-maara kasitelty-maara
                                             :onnistunut true
                                             :valmistunut? true})
                                           (lopputulos :valmis kasitelty-maara yhteensa))

                                      (pysaytys-pyydetty? db ajo-id)
                                      (let [tila (siirry-tilaan kaynnissa :pysaytetty)]
                                           (paivita-loki!
                                            db ajo-id (:tila tila)
                                            {:kasitelty-maara kasitelty-maara
                                             :onnistunut nil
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
                                             :valmistunut? true})
                                           (lopputulos :budjetti-taynna kasitelty-maara yhteensa))

                                      :else
                                      (let [tyoyksikko (first jaljella)]
                                           (when-not (lukot-kyselyt/uudista-lukko?
                                                      db lukon-tunniste omistaja)
                                                     (throw (ex-info "Jatkuvan ajon lukkoa ei voitu uusia"
                                                                     {:tyoyksikko (kuvaa-tyo tyoyksikko)})))
                                           (try
                                            (kasittele-tyo db tyoyksikko)
                                            (catch Exception e
                                                   (throw
                                                    (ex-info "Jatkuvan ajon työyksikkö epäonnistui"
                                                             {:tyoyksikko (kuvaa-tyo tyoyksikko)}
                                                             e))))
                                           (let [uusi-maara (inc kasitelty-maara)]
                                                (reset! kasitellyt uusi-maara)
                                                (paivita-loki!
                                                 db ajo-id :kaynnissa
                                                 {:kasitelty-maara uusi-maara
                                                  :onnistunut nil})
                                                (recur (rest jaljella) uusi-maara))))))
                          (catch Exception e
                                 (paivita-loki!
                                  db ajo-id :virhe
                                  {:kasitelty-maara @kasitellyt
                                   :onnistunut false
                                   :virhe {:viesti (.getMessage e)
                                           :tyoyksikko (:tyoyksikko (ex-data e))}
                                   :valmistunut? true})
                                 (throw e))))
                    (finally
                     (when-not (lukot-kyselyt/vapauta-lukko!
                                db lukon-tunniste omistaja)
                               (log/error "Jatkuvan ajon omistamaa lukkoa ei voitu vapauttaa"
                                          {:lukon-tunniste lukon-tunniste
                                           :omistaja omistaja})))))))
