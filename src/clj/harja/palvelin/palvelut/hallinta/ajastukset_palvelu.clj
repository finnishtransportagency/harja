(ns harja.palvelin.palvelut.hallinta.ajastukset-palvelu
  (:require [com.stuartsierra.component :as component]
            [clojure.java.jdbc :as jdbc]
            [clojure.spec.alpha :as s]
            [harja.palvelin.ajastetut-tehtavat.kustannusarvioiden-toteumat :as kustannusarvioidut-toteumat]
            [harja.palvelin.ajastetut-tehtavat.tieturvallisuuspeitto :as tieturvallisuuspeitto]
            [harja.domain.oikeudet :as oikeudet]
            [harja.domain.tieturvallisuuspeitto :as peitto-domain]
            [harja.palvelin.integraatiot.sampo.kasittely.maksuerat :as kasittely-maksuerat]
            [harja.palvelin.komponentit.http-palvelin :refer [julkaise-palvelu poista-palvelut]]
            [harja.palvelin.tyokalut.jatkuva-ajo :as jatkuva-ajo]
            [harja.pvm :as pvm]
            [clj-time.coerce :as c]
            [taoensso.timbre :as log]
            [harja.kyselyt.ajastetut-tehtavat-kyselyt :as ajastetut-tehtavat-kyselyt]
            [harja.kyselyt.konversio :as konversio]
            [harja.kyselyt.maksuerat :as maksuerat-kyselyt]
            [harja.kyselyt.kustannussuunnitelmat :as kustannussuunnitelma-kyselyt]
            [harja.kyselyt.tieturvallisuuspeitto-kyselyt :as tieturvallisuuspeitto-kyselyt]))

(s/def ::urakka-id pos-int?)
(s/def ::evk-id pos-int?)
(s/def ::hoitokauden-alkuvuosi
  (s/and int? #(>= % peitto-domain/+peittolaskennan-alkuvuosi+)))
(s/def ::erankoko (s/and pos-int? #(<= % 1000)))
(s/def ::ajon-kysely
  (s/keys :opt-un [::urakka-id ::evk-id ::hoitokauden-alkuvuosi ::erankoko]))
(s/def ::laskettavat? boolean?)
(s/def ::ajotietojen-kysely
  (s/nilable (s/keys :opt-un [::laskettavat?])))
(s/def ::urakka-nimi string?)
(s/def ::evk-nimi string?)
(s/def ::rajausrivi
  (s/keys :req-un [::urakka-id ::urakka-nimi ::evk-id ::evk-nimi
                   ::hoitokauden-alkuvuosi]))
(s/def ::kaynnistetty inst?)
(s/def ::valmistunut (s/nilable inst?))
(s/def ::kasitelty-maara (s/nilable nat-int?))
(s/def ::onnistunut (s/nilable boolean?))
(s/def ::virheviesti (s/nilable string?))
(s/def ::tila
  #{"aloitettu" "kaynnissa" "budjetti-taynna" "pysaytetty" "valmis" "virhe"})
(s/def ::rajaus map?)
(s/def ::virhe-tiedot (s/nilable map?))
(s/def ::kasitellyt-jaksot nat-int?)
(s/def ::jaljella-olevat-jaksot (s/nilable nat-int?))
(s/def ::tarkastuksia nat-int?)
(s/def ::kesto-ms nat-int?)
(s/def ::jakso-alku string?)
(s/def ::jakso-loppu string?)
(s/def ::viimeisin-jakso
  (s/nilable
    (s/and
      (s/keys :req-un [::urakka-id ::jakso-alku ::jakso-loppu ::kesto-ms])
      #(string? (:tila %)))))
(s/def ::viimeisin-virhe (s/nilable map?))
(s/def ::mittaus
  (s/nilable
    (s/keys :req-un [::kasitellyt-jaksot ::jaljella-olevat-jaksot
                     ::tarkastuksia ::kesto-ms ::viimeisin-jakso
                     ::viimeisin-virhe])))
(s/def ::id pos-int?)
(s/def ::maksimikesto-sekunteina pos-int?)

(defn- ajolokin-rajaus-validoitu? [rivi]
  (and (contains? rivi :urakka-id)
    (contains? rivi :evk-id)
    (contains? rivi :hoitokauden-alkuvuosi)
    (or (nil? (:urakka-id rivi)) (pos-int? (:urakka-id rivi)))
    (or (nil? (:evk-id rivi)) (pos-int? (:evk-id rivi)))
    (or (nil? (:hoitokauden-alkuvuosi rivi))
      (and (int? (:hoitokauden-alkuvuosi rivi))
        (>= (:hoitokauden-alkuvuosi rivi)
            peitto-domain/+peittolaskennan-alkuvuosi+)))))

(s/def ::yritysrivi
  (s/and
    (s/keys :req-un [::onnistunut ::kaynnistetty ::valmistunut
                     ::kasitelty-maara ::virheviesti])
    ajolokin-rajaus-validoitu?))
(s/def ::onnistumisrivi
  (s/and
    (s/keys :req-un [::kaynnistetty ::valmistunut ::kasitelty-maara])
    ajolokin-rajaus-validoitu?))

(defn- varmista-ajon-kysely! [tiedot]
  (when-not (s/valid? ::ajon-kysely tiedot)
    (throw (IllegalArgumentException.
             (str "Tieturvallisuuspeiton ajon rajaus ei ole kelvollinen: "
               (s/explain-str ::ajon-kysely tiedot)))))
  tiedot)

(defn- varmista-kyselytulos [spec tulos virheviesti]
  (when-not (s/valid? spec tulos)
    (throw (ex-info virheviesti {:selitys (s/explain-data spec tulos)})))
  tulos)

(defn- hae-ajon-rajaukset [db]
  (let [rivit (tieturvallisuuspeitto-kyselyt/hae-ajon-rajaukset
                db {:peittolaskennan_alkuvuosi peitto-domain/+peittolaskennan-alkuvuosi+
                    :peittolaskennan_kayttoonottopaiva peitto-domain/+peittolaskennan-kayttoonottopaiva+})]
    (varmista-kyselytulos
      (s/coll-of ::rajausrivi)
      rivit
      "Tieturvallisuuspeiton ajon rajaukset eivät vastaa odotettua muotoa")
    rivit))

(defn- muodosta-urakkavalinnat [rivit]
  (->> rivit
    (group-by :urakka-id)
    (map (fn [[urakka-id urakan-rivit]]
           {:id urakka-id
            :nimi (:urakka-nimi (first urakan-rivit))
            :evk-id (:evk-id (first urakan-rivit))
            :evk-nimi (:evk-nimi (first urakan-rivit))
            :hoitovuodet (->> urakan-rivit
                           (map :hoitokauden-alkuvuosi)
                           distinct
                           sort
                           vec)}))
    (sort-by :nimi)
    vec))

(defn- varmista-olemassa-olevat-rajaukset
  [rajaukset {:keys [urakka-id evk-id hoitokauden-alkuvuosi]}]
  (when (and (or urakka-id evk-id hoitokauden-alkuvuosi)
          (not-any?
            (fn [rivi]
              (and (or (nil? urakka-id) (= urakka-id (:urakka-id rivi)))
                (or (nil? evk-id) (= evk-id (:evk-id rivi)))
                (or (nil? hoitokauden-alkuvuosi)
                  (= hoitokauden-alkuvuosi (:hoitokauden-alkuvuosi rivi)))))
            rajaukset))
    (throw (IllegalArgumentException.
             "Tieturvallisuuspeiton ajon rajaus ei vastaa laskettavaa urakkaa tai hoitovuotta."))))

(defn- varmista-ajoloki! [spec rivi virheviesti]
  (when (some? rivi)
    (varmista-kyselytulos spec rivi virheviesti))
  rivi)

(s/def ::historiatayton-lokirivi
  (s/keys :req-un [::id ::tila ::kaynnistetty ::valmistunut
                   ::kasitelty-maara ::maksimikesto-sekunteina
                   ::onnistunut ::rajaus
                   ::virhe-tiedot ::mittaus]))

(defn- rikasta-historiatayton-mittaus [mittaus]
  (if (and mittaus
        (pos? (:kasitellyt-jaksot mittaus))
        (pos? (:kesto-ms mittaus)))
    (let [nopeus (/ (* 1000.0 (:tarkastuksia mittaus))
                    (:kesto-ms mittaus))
          arvio-jaljella-ms
          (when (some? (:jaljella-olevat-jaksot mittaus))
            (long (* (/ (:kesto-ms mittaus) (:kasitellyt-jaksot mittaus))
                     (:jaljella-olevat-jaksot mittaus))))]
      (assoc mittaus
        :tarkastuksia-sekunnissa (/ (Math/round (* nopeus 10.0)) 10.0)
        :arvio-jaljella-ms arvio-jaljella-ms))
    mittaus))

(defn- normalisoi-viimeisin-virhe
  "Muotoilee historiatäytön viimeisimmän virheen vakaaseen rakenteeseen.
   Tyoyksikko voi olla sisäkkäinen tai puuttua, eikä viestiä palauteta sellaisenaan."
  [virhe]
  (when (some? virhe)
    (let [tyoyksikko (when (map? (:tyoyksikko virhe)) (:tyoyksikko virhe))
          lahde (merge tyoyksikko (dissoc virhe :tyoyksikko))]
      {:urakka-id (:urakka-id lahde)
       :jakso-alku (:jakso-alku lahde)
       :jakso-loppu (:jakso-loppu lahde)
       :tila (or (:tila lahde) "epaonnistunut")
       :tarkastuksia (:tarkastuksia lahde)
       :kesto-ms (:kesto-ms lahde)
       :viesti "Historiatäytön jakso epäonnistui."})))

(defn- hae-viimeisin-historiataytto! [db]
  (when-let [rivi
             (first
               (ajastetut-tehtavat-kyselyt/hae-viimeisin-jatkuva-ajo
                 db
                 {:tyyppi tieturvallisuuspeitto/+historiatayton-ajotyyppi+
                  :lukon_tunniste tieturvallisuuspeitto/+lukon-tunniste+
                  :lukon_vanhenemisaika
                  tieturvallisuuspeitto/+lukon-vanhenemisaika-sekunteina+}))]
    (varmista-kyselytulos
      ::historiatayton-lokirivi
      (-> rivi
        (update :rajaus konversio/jsonb->clojuremap)
        (update :virhe-tiedot konversio/jsonb->clojuremap)
        (update :virhe-tiedot #(some-> %
                                 (select-keys [:tyoyksikko])
                                 (assoc :viesti "Historiatäytön jakso epäonnistui.")))
        (update :mittaus konversio/jsonb->clojuremap)
        (update :mittaus #(some-> %
                            (update :viimeisin-virhe normalisoi-viimeisin-virhe)))
        (update :mittaus rikasta-historiatayton-mittaus))
      "Tieturvallisuuspeiton historiatäytön loki ei vastaa odotettua muotoa")))

(defn- laske-laskettavat-jaksot [db]
  (count
    (tieturvallisuuspeitto-kyselyt/hae-laskettavat-tieturvallisuuspeiton-jaksot
      db
      {:laskenta_aika (java.util.Date.)
       :yoajon_alku nil
       :laskentaversio tieturvallisuuspeitto/+laskentaversio+
       :urakka_annettu false
       :urakka_id nil
       :evk_annettu false
       :evk_id nil
       :hoitovuosi_annettu false
       :hoitokauden_alkuvuosi nil
       :peittolaskennan_alkuvuosi peitto-domain/+peittolaskennan-alkuvuosi+
       :peittolaskennan_kayttoonottopaiva peitto-domain/+peittolaskennan-kayttoonottopaiva+})))

(defn hae-tieturvallisuuspeiton-ajotiedot
  "Laskettavien jaksojen määrä sisältyy vastaukseen vain, kun `:laskettavat?` on tosi,
   koska sen laskenta tarkistaa kaikkien tallennettujen jaksojen tarkastusten sormenjäljet."
  [db kayttaja tiedot]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/hallinta-toteumatyokalu kayttaja)
  (when-not (s/valid? ::ajotietojen-kysely tiedot)
    (throw (IllegalArgumentException.
             (str "Tieturvallisuuspeiton ajotietojen kysely ei ole kelvollinen: "
               (s/explain-str ::ajotietojen-kysely tiedot)))))
  (let [viimeisin-yritys (varmista-ajoloki!
                           ::yritysrivi
                           (first
                             (ajastetut-tehtavat-kyselyt/hae-viimeisin-tieturvallisuuspeiton-yritys
                               db
                               {:lukon_tunniste tieturvallisuuspeitto/+lukon-tunniste+
                                :lukon_vanhenemisaika
                                tieturvallisuuspeitto/+lukon-vanhenemisaika-sekunteina+}))
                           "Tieturvallisuuspeiton viimeisin yritys ei vastaa odotettua muotoa")
        viimeisin-onnistunut (varmista-ajoloki!
                               ::onnistumisrivi
                               (first
                                 (ajastetut-tehtavat-kyselyt/hae-viimeisin-onnistunut-tieturvallisuuspeiton-paivitys
                                   db))
                               "Tieturvallisuuspeiton viimeisin onnistunut ajo ei vastaa odotettua muotoa")
        ajon-rajaukset (hae-ajon-rajaukset db)]
    (cond->
      {:urakat (muodosta-urakkavalinnat ajon-rajaukset)
       :elinvoimakeskukset
       (->> ajon-rajaukset
         (map #(select-keys % [:evk-id :evk-nimi]))
         distinct
         (sort-by :evk-nimi)
         vec)
       :oletus-erankoko tieturvallisuuspeitto/+oletus-erankoko+
       :oletus-historiatayton-maksimikesto-sekunteina (* 30 60)
       :viimeisin-yritys viimeisin-yritys
       :viimeisin-onnistunut viimeisin-onnistunut
       :viimeisin-historiataytto (hae-viimeisin-historiataytto! db)
       :historiatayton-minimikesto-sekunteina
       jatkuva-ajo/+minimi-aikabudjetti-sekunteina+
       :historiatayton-maksimikesto-sekunteina
       jatkuva-ajo/+maksimi-aikabudjetti-sekunteina+}
      (:laskettavat? tiedot)
      (assoc :laskettavia-yhteensa (laske-laskettavat-jaksot db)))))

(defn aja-tieturvallisuuspeitto [db kayttaja tiedot]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/hallinta-toteumatyokalu kayttaja)
  (varmista-ajon-kysely! tiedot)
  (varmista-olemassa-olevat-rajaukset (hae-ajon-rajaukset db) tiedot)
  (try
    (tieturvallisuuspeitto/aja-tieturvallisuuspeitto db tiedot)
    (catch Exception e
      (log/error e "Tieturvallisuuspeiton käsinajo epäonnistui"
        {:urakka-id (:urakka-id tiedot)
         :evk-id (:evk-id tiedot)
         :hoitokauden-alkuvuosi (:hoitokauden-alkuvuosi tiedot)})
      {:tila :virhe
       :viesti "Tieturvallisuuspeiton päivitys epäonnistui. Tarkista palvelinloki."})))

(def ^:private +historiatayton-kaynnistyksen-aikaraja-ms+ (* 60 1000))

(defn aja-tieturvallisuuspeiton-historiataytto [db kayttaja tiedot]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/hallinta-toteumatyokalu kayttaja)
  (tieturvallisuuspeitto/muodosta-historiatayton-aloitus tiedot)
  (varmista-olemassa-olevat-rajaukset (hae-ajon-rajaukset db) tiedot)
  (let [kaynnistys (promise)
        virhe {:tila :virhe
               :viesti "Historiatäytön käynnistys epäonnistui. Tarkista palvelinloki."}]
    (future
      (try
        (let [tulos (tieturvallisuuspeitto/aja-tieturvallisuuspeiton-historiataytto
                      db tiedot #(deliver kaynnistys {:tila :aloitettu}))]
          (deliver kaynnistys (if (= :lukossa (:tila tulos)) tulos virhe)))
        (catch Throwable e
          (log/error e "Tieturvallisuuspeiton historiatäyttö epäonnistui"
            {:rajaus tiedot})
          (deliver kaynnistys virhe))))
    (deref kaynnistys +historiatayton-kaynnistyksen-aikaraja-ms+ virhe)))

(defn pysayta-tieturvallisuuspeiton-historiataytto [db kayttaja]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/hallinta-toteumatyokalu kayttaja)
  (let [ajo (hae-viimeisin-historiataytto! db)]
    (if (contains? #{"aloitettu" "kaynnissa"} (:tila ajo))
      (if (pos?
            (ajastetut-tehtavat-kyselyt/pyyda-jatkuvan-ajon-pysaytysta!
              db {:id (:id ajo)}))
        {:tila :pysaytys-pyydetty}
        {:tila :ei-kaynnissa})
      {:tila :ei-kaynnissa})))

(defn- aja-kustannusarviot-toteumiksi
  "Kustannusarvioitu_tyo tauluun tallennetaan budjetoidut kustannukset. Niistä osa generoituu kuukauden vaihteessa
  aina toteutuneeksi kustannukseksi. Tämä prosessi pyörii joka yö. Jos ei malteta odottaa, että yöllinen ajo
  tapahtuu, niin tätä kutsumalla sama prosessi voidaan käynnistää heti (esim gc ympäristöissä tai lokaalitestauksessa"
  [db kayttaja]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/hallinta-toteumatyokalu kayttaja)
  (log/debug "aja-kustannusarviot-toteumiksi käynnistetty!")
  (let [;; ajopäivän täytyy olla aina kuukauden ensimmäinen, joten otetaan ensi kuun ensimmäinen päivä defaultiksi
        kuukauden-viimeinen (pvm/kuukauden-viimeinen-paiva (pvm/nyt))
        kuukauden-ensimmainen (pvm/ajan-muokkaus kuukauden-viimeinen true 1 :paiva)
        sql-kuukauden-ensimmainen (c/to-sql-time kuukauden-ensimmainen)
        _ (kustannusarvioidut-toteumat/siirra-kustannukset db sql-kuukauden-ensimmainen)]
    "OK"))

(defn aja-kasittele-maksuerat
  "Maksuerätaulun tietojen päivittäminen hoidon urakoille.
   Tätä kutsutaan normaalisti sampointegraation yhteydessä, jota ei tapahdu lokaalisti.
   Nyt sen voi tarvittaessa voidaan kutsua myös manuaalisesti hallinta-paneelista."
  [db kayttaja]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/hallinta-toteumatyokalu kayttaja)
  (log/debug "aja-kasittele-maksuerat käynnistetty!")
  (try
    (jdbc/with-db-transaction [db db]
      (let [_ (kasittely-maksuerat/perusta-maksuerat-hoidon-urakoille db)
            maksuerat-ilman-kustannussuunnitelmaa (maksuerat-kyselyt/maksuearat-ilman-kustannussuunnitelmaa db)
            luotu-lkm (count maksuerat-ilman-kustannussuunnitelmaa)]
        (doseq [rivi maksuerat-ilman-kustannussuunnitelmaa]
          (kustannussuunnitelma-kyselyt/luo-kustannussuunnitelma<! db (:numero rivi)))
        (log/info "Maksuerien käsittely valmis" {:luotu-kustannussuunnitelmia luotu-lkm})
        {:status :ok
         :luotu-kustannussuunnitelmia luotu-lkm}))
    (catch Exception e
      (log/error e "Maksuerien käsittelyssä tapahtui virhe")
      (throw (Exception. "Maksuerien käsittely epäonnistui. Tarkista lokit." e)))))

(defrecord AjastuksetHallinta []
  component/Lifecycle
  (start [{:keys [http-palvelin db] :as this}]
    (julkaise-palvelu http-palvelin :aja-kustannusarviot-toteumiksi
      (fn [kayttaja _tiedot]
        (aja-kustannusarviot-toteumiksi db kayttaja)))
    (julkaise-palvelu http-palvelin :aja-kasittele-maksuerat
      (fn [kayttaja _tiedot]
        (aja-kasittele-maksuerat db kayttaja)))
    (julkaise-palvelu http-palvelin :hae-tieturvallisuuspeiton-ajotiedot
      (fn [kayttaja tiedot]
        (hae-tieturvallisuuspeiton-ajotiedot db kayttaja tiedot))
      {:kysely-spec ::ajotietojen-kysely})
    (julkaise-palvelu http-palvelin :aja-tieturvallisuuspeitto
      (fn [kayttaja tiedot]
        (aja-tieturvallisuuspeitto db kayttaja tiedot))
      {:kysely-spec ::ajon-kysely})
    (julkaise-palvelu
      http-palvelin
      :aja-tieturvallisuuspeiton-historiataytto
      (fn [kayttaja tiedot]
        (aja-tieturvallisuuspeiton-historiataytto db kayttaja tiedot))
      {:kysely-spec ::tieturvallisuuspeitto/historiatayton-rajaus})
    (julkaise-palvelu
      http-palvelin
      :pysayta-tieturvallisuuspeiton-historiataytto
      (fn [kayttaja _tiedot]
        (pysayta-tieturvallisuuspeiton-historiataytto db kayttaja)))

    this)
  (stop [{:keys [http-palvelin] :as this}]
    (poista-palvelut http-palvelin
      :aja-kustannusarviot-toteumiksi
      :aja-kasittele-maksuerat
      :hae-tieturvallisuuspeiton-ajotiedot
      :aja-tieturvallisuuspeitto
      :aja-tieturvallisuuspeiton-historiataytto
      :pysayta-tieturvallisuuspeiton-historiataytto)
    this))
