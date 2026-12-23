(ns harja.palvelin.ajastetut-tehtavat.tieturvallisuuspeitto
  (:require [clojure.java.jdbc :as jdbc]
            [clojure.set :as set]
            [clojure.spec.alpha :as s]
            [com.stuartsierra.component :as component]
            [harja.kyselyt.ajastetut-tehtavat-kyselyt :as ajastetut-tehtavat-kyselyt]
            [harja.kyselyt.kayttajat :as kayttajat-kyselyt]
            [harja.kyselyt.lukot :as lukot-kyselyt]
            [harja.kyselyt.tieturvallisuuspeitto-kyselyt :as q]
            [harja.domain.tieturvallisuuspeitto :as peitto-domain]
            [harja.palvelin.tyokalut.ajastettu-tehtava :as ajastettu-tehtava]
            [harja.palvelin.tyokalut.jatkuva-ajo :as jatkuva-ajo]
            [harja.palvelin.tyokalut.lukot :as lukitus]
            [harja.pvm :as pvm]
            [taoensso.timbre :as log]))

(def +laskentaversio+ 1)
;; Lukon uusinta tehdään kolmanneksen välein, joten kaatuneen palvelimen lukko vapautuu enintään tässä ajassa.
(def +lukon-vanhenemisaika-sekunteina+ (* 15 60))
;; Yksittäinen jakso keskeytetään tietokannassa, ettei jumittunut kysely pidä kantaa kuormitettuna.
(def +jakson-aikakatkaisu-sekunteina+ (* 10 60))
;; Historiatäytön jakson aikaraja on oma vakionsa, jotta sitä voi nostaa ilman yöajon rajaa.
;; Pidetään toistaiseksi yöajon kanssa samana, jotta hitaat urakka-jaksot paljastuvat ja ne voidaan optimoida.
(def +historiatayton-jakson-aikakatkaisu-sekunteina+ (* 10 60))
;; Kattavuuden tarkistus käy läpi kaikkien tallennettujen jaksojen sormenjäljet, joten sillekin on aikaraja.
(def +kattavuuden-aikakatkaisu-ms+ (* 3 60 1000))
(def ^:private +kyselyn-peruutuksen-sqlstate+ "57014")
(def +oletus-erankoko+ 200)
;; Historiatäytössä jokaisen jakson jälkeen odotetaan jakson keston kerrannainen (enintään minuutti),
;; jotta kanta ei ole jatkuvasti kuormitettuna eikä ACU-skaalaus nouse. Kerroin on ajokohtainen.
(def +historiatayton-maksimitauko-ms+ (* 60 1000))

(defn historiatayton-tauko-ms [taukokerroin jakson-kesto-ms]
  (long (min +historiatayton-maksimitauko-ms+
          (* taukokerroin (max 0 jakson-kesto-ms)))))
(def +historiatayton-ajotyyppi+ peitto-domain/+historiatayton-ajotyyppi+)

(defn muodosta-historiatayton-aloitus [rajaus]
  (when-not (s/valid? ::peitto-domain/historiatayton-rajaus rajaus)
    (throw (ex-info "Tieturvallisuuspeiton historiatäytön rajaus ei vastaa sopimusta"
             {:selitys (s/explain-data ::peitto-domain/historiatayton-rajaus rajaus)})))
  (jatkuva-ajo/muodosta-aloitus
    {:ajotyyppi +historiatayton-ajotyyppi+
     :suoritustapa :historiataytto
     :maksimikesto-sekunteina (:maksimikesto-sekunteina rajaus)
     :rajaus (dissoc rajaus :maksimikesto-sekunteina)}))

(defn- varmista-laskettava-jakso! [jakso]
  (when-not (s/valid? ::peitto-domain/laskettava-jakso jakso)
    (throw (ex-info "Tieturvallisuuspeiton laskettava jakso ei vastaa odotettua muotoa"
             {:selitys (s/explain-data ::peitto-domain/laskettava-jakso jakso)})))
  jakso)

(defn- varmista-laskentatulos! [tulos]
  (when-not (s/valid? ::peitto-domain/tarkastusten_aikasumma (:tarkastusten_aikasumma tulos))
    (throw (ex-info "Tarkastusten aikasumman on oltava ei-negatiivinen luku"
             {:kentta :tarkastusten_aikasumma
              :saatu-tyyppi (some-> (:tarkastusten_aikasumma tulos) type str)})))
  (when-not (s/valid? ::peitto-domain/laskentatulos tulos)
    (throw (ex-info "Tieturvallisuuspeiton laskentatulos ei vastaa odotettua muotoa"
             {:selitys (s/explain-data ::peitto-domain/laskentatulos tulos)})))
  (when-not (peitto-domain/peittopituudet-jarjestyksessa?
              (:vaadittu_pituus tulos) (:tarkka_pituus tulos) (:toleroitu_pituus tulos))
    (throw (ex-info "Tieturvallisuuspeiton laskennan invariantti rikkoutui"
             {:tulos tulos})))
  tulos)

(defn- hae-integraatiokayttajan-id [db]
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

(defn- hae-laskettavat-jaksot
  [db laskenta-aika
   {:keys [urakka-id evk-id hoitokauden-alkuvuosi yoajon-alku]}]
  (->>
    (q/hae-laskettavat-tieturvallisuuspeiton-jaksot
      db
      {:laskenta_aika laskenta-aika
       :yoajon_alku yoajon-alku
       :laskentaversio +laskentaversio+
       :urakka_annettu (some? urakka-id)
       :urakka_id urakka-id
       :evk_annettu (some? evk-id)
       :evk_id evk-id
       :hoitovuosi_annettu (some? hoitokauden-alkuvuosi)
       :hoitokauden_alkuvuosi hoitokauden-alkuvuosi
       :peittolaskennan_alkuvuosi peitto-domain/+peittolaskennan-alkuvuosi+
       :peittolaskennan_kayttoonottopaiva peitto-domain/+peittolaskennan-kayttoonottopaiva+})
    (mapv varmista-laskettava-jakso!)))

(defn hae-kattavuus
  "Palauttaa urakkakohtaisen kattavuuden. Sisältää puuttuvat ja vanhentuneet jaksot.
  Kysely keskeytetään aikarajan jälkeen, jolloin heitetään SQLException (ks. `aikakatkaisu?`)."
  [db {:keys [urakka-id evk-id hoitokauden-alkuvuosi]}]
  (jdbc/with-db-transaction [tx db]
    ;; set_config(..., true) vaikuttaa vain tähän transaktioon.
    (jdbc/query tx ["SELECT set_config('statement_timeout', ?, true)"
                    (str +kattavuuden-aikakatkaisu-ms+)])
    (vec
      (q/hae-tieturvallisuuspeiton-kattavuus
        tx
        {:laskenta_aika (java.util.Date.)
         :laskentaversio +laskentaversio+
         :urakka_annettu (some? urakka-id)
         :urakka_id urakka-id
         :evk_annettu (some? evk-id)
         :evk_id evk-id
         :hoitovuosi_annettu (some? hoitokauden-alkuvuosi)
         :hoitokauden_alkuvuosi hoitokauden-alkuvuosi
         :peittolaskennan_alkuvuosi peitto-domain/+peittolaskennan-alkuvuosi+
         :peittolaskennan_kayttoonottopaiva peitto-domain/+peittolaskennan-kayttoonottopaiva+}))))

(defn aikakatkaisu?
  "Tosi, jos poikkeus tai sen syy on tietokannan statement_timeout-keskeytys."
  [e]
  (boolean
    (some #(and (instance? java.sql.SQLException %)
             (= +kyselyn-peruutuksen-sqlstate+ (.getSQLState ^java.sql.SQLException %)))
      (take-while some? (iterate #(.getCause ^Throwable %) e)))))

(defn- kasittele-jakso!
  [db integraatiokayttaja-id
   {:keys [urakka-id jakso-alku jakso-loppu aikakatkaisu-sekunteina]
    :or {aikakatkaisu-sekunteina +jakson-aikakatkaisu-sekunteina+}}]
  (try
    (jdbc/with-db-transaction [tx db]
      ;; set_config(..., true) vaikuttaa vain tähän transaktioon, joten muut kyselyt eivät saa aikarajaa.
      (jdbc/query tx ["SELECT set_config('statement_timeout', ?, true)"
                      (str (* 1000 aikakatkaisu-sekunteina))])
      (let [tulos (varmista-laskentatulos!
                    (first
                      (q/laske-urakan-tieturvallisuuspeitto
                        tx {:urakka_id urakka-id
                            :jakso_alku jakso-alku
                            :jakso_loppu jakso-loppu
                            :karttageometriat false})))]
        (q/tallenna-urakan-jakso!
          tx
          (merge tulos
            {:laskentaversio +laskentaversio+
             :jakso_alku jakso-alku
             :jakso_loppu jakso-loppu
             :urakka_id urakka-id
             :luoja integraatiokayttaja-id}))
        {:tarkastuksia (:tarkastuksia tulos)
         :tila (:laskennan_tila tulos)}))
    (catch Exception e
      (throw
        (ex-info
          (if (aikakatkaisu? e)
            "Tieturvallisuuspeiton urakka-jakson laskenta ylitti aikarajan"
            "Tieturvallisuuspeiton urakka-jakson laskenta epäonnistui")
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
    {:keys [urakka-id evk-id hoitokauden-alkuvuosi erankoko yoajon-alku] :as rajaus}
    edistyminen-fn]
   (when-not (instance? java.util.Date laskenta-aika)
     (throw (ex-info "Laskenta-aika ei ole päivämäärä" {:laskenta-aika laskenta-aika})))
   (when-not (s/valid? ::peitto-domain/ajon-rajaus rajaus)
     (throw (ex-info "Tieturvallisuuspeiton ajon rajaus ei vastaa odotettua muotoa"
              {:selitys (s/explain-data ::peitto-domain/ajon-rajaus rajaus)})))
   (let [integraatiokayttajan-id (hae-integraatiokayttajan-id db)]
     (let [laskettavat-jaksot (hae-laskettavat-jaksot
                                db laskenta-aika
                                {:urakka-id urakka-id
                                 :evk-id evk-id
                                 :yoajon-alku yoajon-alku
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

;; Vanhat palvelinversiot eivät käytä istuntolukkoa ja ne on pysäytettävä ennen käyttöönottoa.
(def +lukon-tunniste+ peitto-domain/+peittolaskennan-lukon-tunniste+)

(defn- vapauta-tieturvallisuuspeiton-lukko! [db omistaja]
  (when-not (lukot-kyselyt/vapauta-lukko! db +lukon-tunniste+ omistaja)
    (log/error "Tieturvallisuuspeiton lukkoa ei voitu vapauttaa"
      {:omistaja omistaja})))

(defn- aja-tieturvallisuuspeitto-lukittuna
  [db {:keys [urakka-id evk-id hoitokauden-alkuvuosi] :as rajaus}]
  (if-let [omistaja (lukot-kyselyt/varaa-lukko!
                      db +lukon-tunniste+ +lukon-vanhenemisaika-sekunteina+)]
    (let [tulos (try
                  (lukitus/aja-lukkoa-uusien
                    db +lukon-tunniste+ omistaja +lukon-vanhenemisaika-sekunteina+
                    (fn []
                      (let [alku-ns (System/nanoTime)
                            ajo-id (:id
                                    (ajastetut-tehtavat-kyselyt/aloita-tieturvallisuuspeiton-paivitys<!
                                      db
                                      {:urakka_id urakka-id
                                       :evk_id evk-id
                                       :hoitokauden_alkuvuosi hoitokauden-alkuvuosi
                                       :peittolaskennan_alkuvuosi peitto-domain/+peittolaskennan-alkuvuosi+
                                       :peittolaskennan_kayttoonottopaiva peitto-domain/+peittolaskennan-kayttoonottopaiva+}))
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
                          (let [maara (laske-laskettavat-jaksot db (java.util.Date.) rajaus paivita-edistyminen!)]
                            (ajastetut-tehtavat-kyselyt/paata-tieturvallisuuspeiton-paivitys!
                              db
                              {:id ajo-id
                               :onnistunut true
                               :virhe nil
                               :kasitelty_maara maara})
                            (log/info "Tieturvallisuuspeiton laskenta käsitteli" maara "urakka-jaksoa."
                              (assoc @edistyminen
                                :ajotapa (if (:yoajon-alku rajaus) :yoajo :kasinajo)
                                :kasitelty-maara maara
                                :kesto-ms (quot (- (System/nanoTime) alku-ns) 1000000)))
                            (merge {:tila :ok :kasitelty-maara maara}
                              (into {}
                                (remove (comp nil? val))
                                (select-keys @edistyminen [:laskettavia-yhteensa :laskettavia-jaljella]))))
                          (catch Exception e
                            (log/error e "Tieturvallisuuspeiton päivitys epäonnistui")
                            (try
                              (ajastetut-tehtavat-kyselyt/paata-tieturvallisuuspeiton-paivitys!
                                db
                                {:id ajo-id
                                 :onnistunut false
                                 :virhe (str e)
                                 :kasitelty_maara (:kasitelty-maara @edistyminen)})
                              (catch Exception paatosvirhe
                                ;; Alkuperäinen laskentavirhe on syy, joten päätöksen kirjoitusvirhe liitetään siihen.
                                (.addSuppressed e paatosvirhe)))
                            (throw e))))))
                  (catch Throwable ajovirhe
                    (try
                      (vapauta-tieturvallisuuspeiton-lukko! db omistaja)
                      (catch Throwable vapautusvirhe
                        (log/error vapautusvirhe "Tieturvallisuuspeiton lukon vapautus epäonnistui ajon virheen jälkeen")
                        (.addSuppressed ajovirhe vapautusvirhe)))
                    (throw ajovirhe)))]
      (vapauta-tieturvallisuuspeiton-lukko! db omistaja)
      tulos)
    {:tila :lukossa}))

(defn aja-tieturvallisuuspeitto
  ([db]
   (aja-tieturvallisuuspeitto db {}))
  ([db rajaus]
   (when-not (s/valid? ::peitto-domain/ajon-rajaus rajaus)
     (throw (ex-info "Tieturvallisuuspeiton ajon rajaus ei vastaa odotettua muotoa"
              {:selitys (s/explain-data ::peitto-domain/ajon-rajaus rajaus)})))
   (lukitus/aja-istuntolukolla
     db +lukon-tunniste+ #(aja-tieturvallisuuspeitto-lukittuna % rajaus))))

(s/def ::urakka_id (s/nilable pos-int?))
(s/def ::evk_id (s/nilable pos-int?))
(s/def ::hoitokauden_alkuvuosi (s/nilable int?))
(s/def ::historiatayton-lokin-rajaus
  (s/keys :req-un [::urakka_id ::evk_id ::hoitokauden_alkuvuosi]))

(defn- varmista-historiatayton-lokin-rajaus! [rajaus]
  (when-not (s/valid? ::historiatayton-lokin-rajaus rajaus)
    (throw (ex-info "Jatkuvan ajon lokirajaus ei vastaa sopimusta"
             {:rajaus rajaus
              :selitys (s/explain-data ::historiatayton-lokin-rajaus rajaus)})))
  rajaus)

(defn- varmista-historiatayton-mittaus! [mittaus]
  (when-not (and (map? mittaus)
              (every? #(contains? mittaus %) [:kasitellyt-jaksot
                                              :jaljella-olevat-jaksot
                                              :tarkastuksia
                                              :kesto-ms
                                              :viimeisin-jakso
                                              :viimeisin-virhe])
              (nat-int? (:kasitellyt-jaksot mittaus))
              (or (nil? (:jaljella-olevat-jaksot mittaus))
                (nat-int? (:jaljella-olevat-jaksot mittaus)))
              (nat-int? (:tarkastuksia mittaus))
              (nat-int? (:kesto-ms mittaus))
              (or (nil? (:viimeisin-jakso mittaus))
                (map? (:viimeisin-jakso mittaus)))
              (or (nil? (:viimeisin-virhe mittaus))
                (map? (:viimeisin-virhe mittaus))))
    (throw (ex-info "Historiatäytön mittaus ei vastaa lokisopimusta"
             {:mittaus mittaus})))
  mittaus)

(defn- aja-tieturvallisuuspeiton-historiataytto-lukittuna
  [db aloitus ilmoita-aloituksesta!]
  (let [laskenta-aika (java.util.Date.)
        integraatiokayttajan-id (delay (hae-integraatiokayttajan-id db))
        kuvaa-tyo #(-> %
                     (select-keys [:urakka-id :jakso-alku :jakso-loppu])
                     (cond->
                       (inst? (:jakso-alku %)) (update :jakso-alku pvm/sql-aika->pvm-str)
                       (inst? (:jakso-loppu %)) (update :jakso-loppu pvm/sql-aika->pvm-str)))
        adapteri
        {:lukon-tunniste +lukon-tunniste+
         :lukon-vanhenemisaika-sekunteina
         +lukon-vanhenemisaika-sekunteina+
         :tauko-ms-fn
         (let [kerroin (get-in aloitus [:rajaus :taukokerroin]
                         peitto-domain/+oletus-taukokerroin+)]
           #(historiatayton-tauko-ms kerroin %))
         :mittaus
         {:aloita (fn [_yhteensa]
                    {:kasitellyt-jaksot 0
                     :jaljella-olevat-jaksot nil
                     :tarkastuksia 0
                     :kesto-ms 0
                     :viimeisin-jakso nil
                     :viimeisin-virhe nil})
          :tyot-haettu (fn [mittaus yhteensa]
                         (assoc mittaus :jaljella-olevat-jaksot yhteensa))
          :onnistui (fn [mittaus {:keys [tyoyksikko tulos kasitelty-maara
                                         yhteensa kesto-ms kokonaiskesto-ms]}]
                      (let [kuvaus (kuvaa-tyo tyoyksikko)]
                        (merge mittaus
                          {:kasitellyt-jaksot kasitelty-maara
                           :jaljella-olevat-jaksot (- yhteensa kasitelty-maara)
                           :tarkastuksia (+ (:tarkastuksia mittaus)
                                            (or (:tarkastuksia tulos) 0))
                           :kesto-ms kokonaiskesto-ms
                           :viimeisin-jakso (assoc kuvaus
                                              :tila (or (:tila tulos) :valmis)
                                              :tarkastuksia (or (:tarkastuksia tulos) 0)
                                              :kesto-ms kesto-ms)})))
          :virhe (fn [mittaus {:keys [tyoyksikko virhe kesto-ms kokonaiskesto-ms]}]
                   (assoc mittaus
                     :kesto-ms kokonaiskesto-ms
                     :viimeisin-virhe
                     (merge (kuvaa-tyo tyoyksikko)
                       {:viesti "Historiatäytön jakso epäonnistui."
                        :tila "epaonnistunut"
                        :tarkastuksia 0
                        :kesto-ms kesto-ms})))
          :paata (fn [mittaus {:keys [kesto-ms]}]
                   (assoc mittaus :kesto-ms kesto-ms))
          :varmista-mittaus! varmista-historiatayton-mittaus!}
         :muunna-virhe
         (fn [e tyoyksikko]
           (cond-> {:viesti "Historiatäytön jakso epäonnistui."
                    :tyoyksikko tyoyksikko}
             (aikakatkaisu? e) (assoc :syy "aikakatkaisu")))
         :muunna-lokin-rajaus
         (fn [{:keys [urakka-id evk-id hoitokauden-alkuvuosi]}]
           {:urakka_id urakka-id
            :evk_id evk-id
            :hoitokauden_alkuvuosi hoitokauden-alkuvuosi})
         :varmista-lokin-rajaus! varmista-historiatayton-lokin-rajaus!
         :hae-tyot
         (fn [ajo-db tyorajaus]
           (hae-laskettavat-jaksot
             ajo-db laskenta-aika tyorajaus))
         :kasittele-tyo
         (fn [ajo-db tyoyksikko]
           (let [tulos (kasittele-jakso!
                         ajo-db @integraatiokayttajan-id
                         (assoc tyoyksikko :aikakatkaisu-sekunteina
                           +historiatayton-jakson-aikakatkaisu-sekunteina+))]
             (when-not (and (map? tulos)
                         (nat-int? (:tarkastuksia tulos)))
               (throw (ex-info "Tieturvallisuuspeiton historiatäytön tulos ei vastaa sopimusta"
                        {:tulos tulos})))
             tulos))
         :kuvaa-tyo kuvaa-tyo
         :ilmoita-aloituksesta! ilmoita-aloituksesta!}]
    (set/rename-keys
      (jatkuva-ajo/aja! db aloitus adapteri)
      {:tyoyksikoita-yhteensa :laskettavia-yhteensa
       :tyoyksikoita-jaljella :laskettavia-jaljella})))

(defn aja-tieturvallisuuspeiton-historiataytto
  ([db rajaus]
   (aja-tieturvallisuuspeiton-historiataytto db rajaus (fn [])))
  ([db rajaus ilmoita-aloituksesta!]
   (let [aloitus (muodosta-historiatayton-aloitus rajaus)]
     (lukitus/aja-istuntolukolla
       db +lukon-tunniste+
       #(aja-tieturvallisuuspeiton-historiataytto-lukittuna % aloitus ilmoita-aloituksesta!)))))

(defn- hae-yoajon-alku! [db]
  (let [rivit (q/hae-yoajon-alku db)
        rivi (when (and (sequential? rivit) (= 1 (count rivit))) (first rivit))
        alku (:yoajon_alku rivi)]
    (when-not (and (map? rivi) (inst? alku))
      (throw (ex-info "Yöajon alkuajan on oltava yksi aikaleima"
               {:kentta :yoajon_alku :tyyppi (type alku)})))
    alku))

(defn- ajasta [db]
  (ajastettu-tehtava/ajasta-paivittain
    [2 30 0]
    (fn [_]
      (aja-tieturvallisuuspeitto db {:erankoko +oletus-erankoko+
                                     :yoajon-alku (hae-yoajon-alku! db)}))))

(defrecord TieturvallisuuspeitonLaskenta []
  component/Lifecycle
  (start [{db :db :as this}]
    (assoc this ::poista-ajastus (ajasta db)))
  (stop [{poista ::poista-ajastus :as this}]
    (poista)
    (dissoc this ::poista-ajastus)))
