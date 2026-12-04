(ns harja.palvelin.ajastetut-tehtavat.tieturvallisuuspeitto
  (:require [clojure.spec.alpha :as s]
            [com.stuartsierra.component :as component]
            [harja.kyselyt.ajastetut-tehtavat-kyselyt :as ajastetut-tehtavat-kyselyt]
            [harja.kyselyt.kayttajat :as kayttajat-kyselyt]
            [harja.kyselyt.lukot :as lukot-kyselyt]
            [harja.kyselyt.tieturvallisuuspeitto :as q]
            [harja.palvelin.tyokalut.ajastettu-tehtava :as ajastettu-tehtava]
              [harja.palvelin.tyokalut.jatkuva-ajo :as jatkuva-ajo]
            [harja.palvelin.tyokalut.lukot :as lukot]
            [taoensso.timbre :as log]))

(def +laskentaversio+ 1)
(def +lukon-vanhenemisaika-sekunteina+ (* 3 60 60))
(def +oletus-erankoko+ 25)
(def +historiatayton-ajotyyppi+ "tieturvallisuuspeiton_historiataytto")

(s/def ::pituus (s/and number? #(<= 0 %)))
(s/def ::maara nat-int?)
(s/def ::vaadittu_pituus ::pituus)
(s/def ::tarkka_pituus ::pituus)
(s/def ::toleroitu_pituus ::pituus)
(s/def ::tarkka_pois_suljettu_pituus ::pituus)
(s/def ::toleroitu_pois_suljettu_pituus ::pituus)
(s/def ::tarkastuksia ::maara)
(s/def ::api_tarkastuksia ::maara)
(s/def ::ui_tarkastuksia ::maara)
(s/def ::puutteellisia_tarkastuksia ::maara)
(s/def ::laskennan_tila
  #{"valmis" "puutteellinen" "ei-vaadittua-verkkoa" "ei-tarkastuksia"})
(s/def ::tarkastusten_muutos (s/nilable nat-int?))
(s/def ::verkko_luotu (s/nilable inst?))
(s/def ::urakka-id pos-int?)
(s/def ::evk-id pos-int?)
(s/def ::hoitokauden-alkuvuosi
  (s/and int? #(>= % 2023)))
(s/def ::erankoko (s/and pos-int? #(<= % 1000)))
(s/def ::jakso-alku inst?)
(s/def ::jakso-loppu inst?)
(s/def ::kohde #{:kaikki :urakka :elinvoimakeskus})
(s/def ::maksimikesto-sekunteina
       (s/and int?
              #(<= jatkuva-ajo/+minimi-aikabudjetti-sekunteina+
                   %
                   jatkuva-ajo/+maksimi-aikabudjetti-sekunteina+)))
(s/def ::ajon-rajaus
  (s/keys :opt-un [::urakka-id ::evk-id ::hoitokauden-alkuvuosi ::erankoko]))
(s/def ::historiatayton-rajaus
       (s/and
        (s/keys :req-un [::kohde ::maksimikesto-sekunteina]
                :opt-un [::urakka-id ::evk-id ::hoitokauden-alkuvuosi])
        (fn [{:keys [kohde urakka-id evk-id] :as tiedot}]
            (and (every? #{:kohde :maksimikesto-sekunteina :urakka-id :evk-id
                           :hoitokauden-alkuvuosi}
                         (keys tiedot))
                 (case kohde
                       :kaikki (and (nil? urakka-id) (nil? evk-id))
                       :urakka (and (pos-int? urakka-id) (nil? evk-id))
                       :elinvoimakeskus (and (pos-int? evk-id) (nil? urakka-id))
                       false)))))
(s/def ::laskentatulos
  (s/keys :req-un [::vaadittu_pituus ::tarkka_pituus ::toleroitu_pituus
                   ::tarkka_pois_suljettu_pituus ::toleroitu_pois_suljettu_pituus
                   ::tarkastuksia ::api_tarkastuksia ::ui_tarkastuksia
                   ::puutteellisia_tarkastuksia ::laskennan_tila]
          :opt-un [::tarkastusten_muutos ::verkko_luotu]))
(s/def ::laskettava-jakso
  (s/keys :req-un [::urakka-id ::jakso-alku ::jakso-loppu]))

(defn muodosta-historiatayton-aloitus [rajaus]
      (when-not (s/valid? ::historiatayton-rajaus rajaus)
                (throw (ex-info "Tieturvallisuuspeiton historiatäytön rajaus ei vastaa sopimusta"
                                {:selitys (s/explain-data ::historiatayton-rajaus rajaus)})))
      (jatkuva-ajo/muodosta-aloitus
       {:ajotyyppi +historiatayton-ajotyyppi+
        :suoritustapa :historiataytto
        :maksimikesto-sekunteina (:maksimikesto-sekunteina rajaus)
        :rajaus (dissoc rajaus :maksimikesto-sekunteina)}))

(defn- varmista-laskettava-jakso! [jakso]
  (when-not (s/valid? ::laskettava-jakso jakso)
    (throw (ex-info "Tieturvallisuuspeiton laskettava jakso ei vastaa odotettua muotoa"
                    {:selitys (s/explain-data ::laskettava-jakso jakso)})))
  jakso)

(defn- varmista-laskentatulos! [tulos]
  (when-not (s/valid? ::laskentatulos tulos)
    (throw (ex-info "Tieturvallisuuspeiton laskentatulos ei vastaa odotettua muotoa"
                    {:selitys (s/explain-data ::laskentatulos tulos)})))
  (when (or (> (:tarkka_pituus tulos) (:vaadittu_pituus tulos))
            (> (:toleroitu_pituus tulos) (:vaadittu_pituus tulos))
            (> (:tarkka_pituus tulos) (:toleroitu_pituus tulos)))
    (throw (ex-info "Tieturvallisuuspeiton laskennan invariantti rikkoutui"
                    {:tulos tulos})))
  tulos)

(defn- hae-integraatiokayttajan-id! [db]
   (let [integraatiokayttaja
             (first
              (kayttajat-kyselyt/hae-kayttaja-kayttajanimella
                  db {:kayttajanimi "Integraatio"}))]
     (when-not (:id integraatiokayttaja)
                      (throw
                       (ex-info
                        "Integraatiokäyttäjää ei löytynyt tieturvallisuuspeiton laskentaan"
                        {})))
            (:id integraatiokayttaja)))

(defn- hae-laskettavat-jaksot!
       [db laskenta-aika
        {:keys [urakka-id evk-id hoitokauden-alkuvuosi]}]
       (->>
         (q/hae-laskettavat-jaksot
                                db
                                {:laskenta_aika laskenta-aika
                                 :laskentaversio +laskentaversio+
                                 :urakka_annettu (some? urakka-id)
                                 :urakka_id urakka-id
                                 :evk_annettu (some? evk-id)
                                 :evk_id evk-id
                                 :hoitovuosi_annettu (some? hoitokauden-alkuvuosi)
                                 :hoitokauden_alkuvuosi hoitokauden-alkuvuosi})
         (mapv varmista-laskettava-jakso!)))

(defn- kasittele-jakso!
       [db integraatiokayttaja-id
        {:keys [urakka-id jakso-alku jakso-loppu]}]
         (try
           (let [tulos (varmista-laskentatulos!
                         (first
                           (q/laske-urakan-jakso
                             db {:urakka_id urakka-id
                                 :jakso_alku jakso-alku
                                 :jakso_loppu jakso-loppu
                                 :karttageometriat false})))]
             (q/tallenna-urakan-jakso!
               db
               (merge tulos
                 {:laskentaversio +laskentaversio+
                  :jakso_alku jakso-alku
                  :jakso_loppu jakso-loppu
                  :urakka_id urakka-id
                      :luoja integraatiokayttaja-id})))
           (catch Exception e
             (throw
               (ex-info
                 "Tieturvallisuuspeiton urakka-jakson laskenta epäonnistui"
                 {:urakka-id urakka-id
                  :jakso-alku jakso-alku
                  :jakso-loppu jakso-loppu}
                 e)))))

(defn laske-laskettavat-jaksot
      ([db laskenta-aika]
       (laske-laskettavat-jaksot db laskenta-aika {}))
      ([db laskenta-aika
        rajaus]
       (laske-laskettavat-jaksot db laskenta-aika rajaus (constantly nil)))
      ([db laskenta-aika
        {:keys [urakka-id evk-id hoitokauden-alkuvuosi erankoko] :as rajaus}
        edistyminen-fn]
       (when-not (instance? java.util.Date laskenta-aika)
                 (throw (ex-info "Laskenta-aika ei ole päivämäärä" {:laskenta-aika laskenta-aika})))
       (when-not (s/valid? ::ajon-rajaus rajaus)
                 (throw (ex-info "Tieturvallisuuspeiton ajon rajaus ei vastaa odotettua muotoa"
                                 {:selitys (s/explain-data ::ajon-rajaus rajaus)})))
       (let [integraatiokayttajan-id (hae-integraatiokayttajan-id! db)]
            (let [laskettavat-jaksot (hae-laskettavat-jaksot!
                                      db laskenta-aika
                                      {:urakka-id urakka-id
                                       :evk-id evk-id
                                       :hoitokauden-alkuvuosi
                                       hoitokauden-alkuvuosi})
                  laskettavia-yhteensa (count laskettavat-jaksot)
                  kasiteltavat-jaksot (cond->> laskettavat-jaksot
                                               erankoko (take erankoko))]
                 (edistyminen-fn
                  {:kasitelty-maara 0
                   :laskettavia-yhteensa laskettavia-yhteensa
                   :laskettavia-jaljella laskettavia-yhteensa})
                 (doseq [[indeksi {:keys [urakka-id jakso-alku jakso-loppu]}]
                         (map-indexed vector kasiteltavat-jaksot)]
                        (kasittele-jakso!
                         db integraatiokayttajan-id
                         {:urakka-id urakka-id
                          :jakso-alku jakso-alku
                          :jakso-loppu jakso-loppu})
                        (edistyminen-fn
                         {:kasitelty-maara (inc indeksi)
                          :laskettavia-yhteensa laskettavia-yhteensa
                          :laskettavia-jaljella (- laskettavia-yhteensa (inc indeksi))}))
       (count kasiteltavat-jaksot)))))

(def +lukon-tunniste+ "tieturvallisuuspeiton_laskenta")

(defn aja-tieturvallisuuspeitto
  ([db]
   (aja-tieturvallisuuspeitto db {}))
  ([db {:keys [urakka-id evk-id hoitokauden-alkuvuosi] :as rajaus}]
   (when-not (s/valid? ::ajon-rajaus rajaus)
     (throw (ex-info "Tieturvallisuuspeiton ajon rajaus ei vastaa odotettua muotoa"
                     {:selitys (s/explain-data ::ajon-rajaus rajaus)})))
   (let [lukko-saatu? (atom false)
         tulos (atom {:tila :lukossa})]
     (try
       (lukot/yrita-ajaa-lukon-kanssa
         db
         +lukon-tunniste+
         (fn []
           (reset! lukko-saatu? true)
           (let [ajo-id (:id
                          (ajastetut-tehtavat-kyselyt/aloita-tieturvallisuuspeiton-paivitys<!
                            db
                            {:urakka_id urakka-id
                             :evk_id evk-id
                             :hoitokauden_alkuvuosi hoitokauden-alkuvuosi}))
                  edistyminen (atom {:kasitelty-maara 0
                                     :laskettavia-yhteensa nil
                                     :laskettavia-jaljella nil})
                  paivita-edistyminen!
                  (fn [{:keys [kasitelty-maara] :as uusi-edistyminen}]
                    (reset! edistyminen uusi-edistyminen)
                    (when (or (zero? kasitelty-maara)
                             (zero? (mod kasitelty-maara 10)))
                      (ajastetut-tehtavat-kyselyt/paivita-tieturvallisuuspeiton-paivityksen-edistyminen!
                        db
                        {:id ajo-id
                         :kasitelty_maara kasitelty-maara})))]
             (try
               (let [maara (laske-laskettavat-jaksot
                            db
                            (java.util.Date.)
                            rajaus
                            paivita-edistyminen!)]
                 (ajastetut-tehtavat-kyselyt/paata-tieturvallisuuspeiton-paivitys!
                   db
                   {:id ajo-id
                    :onnistunut true
                    :virhe nil
                    :kasitelty_maara maara})
                 (reset! tulos (merge
                                 {:tila :ok
                                  :kasitelty-maara maara}
                                 (into {}
                                   (remove (comp nil? val))
                                   (select-keys @edistyminen
                                     [:laskettavia-yhteensa
                                      :laskettavia-jaljella]))))
                 (log/info "Tieturvallisuuspeiton laskenta käsitteli" maara "urakka-jaksoa."))
               (catch Exception e
                 (log/error e "Tieturvallisuuspeiton päivitys epäonnistui")
                 (ajastetut-tehtavat-kyselyt/paata-tieturvallisuuspeiton-paivitys!
                   db
                   {:id ajo-id
                    :onnistunut false
                    :virhe (str e)
                    :kasitelty_maara (:kasitelty-maara @edistyminen)})
                 (throw e)))))
         +lukon-vanhenemisaika-sekunteina+)
       @tulos
       (finally
         (when @lukko-saatu?
           (lukot-kyselyt/avaa-lukko? db +lukon-tunniste+)))))))

(defn aja-tieturvallisuuspeiton-historiataytto [db rajaus]
      (let [aloitus (muodosta-historiatayton-aloitus rajaus)
            laskenta-aika (java.util.Date.)
            integraatiokayttajan-id (delay (hae-integraatiokayttajan-id! db))
            adapteri
            {:lukon-tunniste +lukon-tunniste+
             :lukon-vanhenemisaika-sekunteina
             +lukon-vanhenemisaika-sekunteina+
             :hae-tyot
             (fn [ajo-db tyorajaus]
                 (hae-laskettavat-jaksot!
                  ajo-db laskenta-aika tyorajaus))
             :kasittele-tyo
             (fn [ajo-db tyoyksikko]
                 (kasittele-jakso!
                  ajo-db @integraatiokayttajan-id tyoyksikko))
             :kuvaa-tyo
             #(select-keys
               % [:urakka-id :jakso-alku :jakso-loppu])}]
           (jatkuva-ajo/aja! db aloitus adapteri)))

(defn- ajasta [db]
  ;; Mittausjakso on 14 vuorokautta. Päivittäinen käynnistys hakee vain
  ;; laskemattomat tai tarkastusdatan vuoksi vanhentuneet jaksot ja mahdollistaa
  ;; nopean uudelleenyrityksen.
  (ajastettu-tehtava/ajasta-paivittain
    [2 30 0]
    (fn [_]
      (aja-tieturvallisuuspeitto db {:erankoko +oletus-erankoko+}))))

(defrecord TieturvallisuuspeitonLaskenta []
  component/Lifecycle
  (start [{db :db :as this}]
    (assoc this ::poista-ajastus (ajasta db)))
  (stop [{poista ::poista-ajastus :as this}]
    (poista)
    (dissoc this ::poista-ajastus)))
