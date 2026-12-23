(ns harja.palvelin.palvelut.hallinta.ajastukset-palvelu
  (:require [com.stuartsierra.component :as component]
            [clojure.java.jdbc :as jdbc]
            [clojure.spec.alpha :as s]
            [harja.palvelin.ajastetut-tehtavat.kustannusarvioiden-toteumat :as kustannusarvioidut-toteumat]
            [harja.palvelin.ajastetut-tehtavat.tieturvallisuuspeitto :as tieturvallisuuspeitto]
            [harja.domain.ajon-kattavuus :as kattavuus-domain]
            [harja.domain.oikeudet :as oikeudet]
            [harja.domain.tieturvallisuuspeitto :as peitto-domain]
            [harja.domain.tieturvallisuuspeiton-ajoloki :as peitto-ajoloki]
            [harja.palvelin.integraatiot.sampo.kasittely.maksuerat :as kasittely-maksuerat]
            [harja.palvelin.asetukset :refer [ominaisuus-kaytossa?]]
            [harja.palvelin.komponentit.http-palvelin :refer [julkaise-palvelu poista-palvelut]]
            [harja.palvelin.tyokalut.jatkuva-ajo :as jatkuva-ajo]
            [harja.pvm :as pvm]
            [clj-time.coerce :as c]
            [taoensso.timbre :as log]
            [harja.kyselyt.ajastetut-tehtavat-kyselyt :as ajastetut-tehtavat-kyselyt]
            [harja.kyselyt.lukot :as lukot-kyselyt]
            [harja.palvelin.tyokalut.lukot :as lukitus]
            [harja.kyselyt.konversio :as konversio]
            [harja.kyselyt.maksuerat :as maksuerat-kyselyt]
            [harja.kyselyt.kustannussuunnitelmat :as kustannussuunnitelma-kyselyt]
            [harja.kyselyt.tieturvallisuuspeitto-kyselyt :as tieturvallisuuspeitto-kyselyt]))

(defn- vaadi-testiymparisto []
  (when-not (ominaisuus-kaytossa? :toteumatyokalu)
    (throw (IllegalStateException.
             "Ajo on sallittu vain ympäristöissä, joissa toteumatyökalu on käytössä."))))

(defn- varmista-ajon-kysely! [tiedot]
  (when-not (s/valid? ::peitto-domain/ajon-kysely tiedot)
    (throw (IllegalArgumentException.
             (str "Tieturvallisuuspeiton ajon rajaus ei ole kelvollinen: "
               (s/explain-str ::peitto-domain/ajon-kysely tiedot)))))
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
      (s/coll-of ::peitto-domain/rajausrivi)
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

(defn- varmista-olemassa-olevat-rajaukset [rajaukset rajaus]
  (when-not (peitto-domain/rajaus-vastaa-laskettavia-jaksoja? rajaukset rajaus)
    (throw (IllegalArgumentException.
             "Tieturvallisuuspeiton ajon rajaus ei vastaa laskettavaa urakkaa tai hoitovuotta."))))

(defn- varmista-ajoloki! [spec rivi virheviesti]
  (when (some? rivi)
    (varmista-kyselytulos spec rivi virheviesti))
  rivi)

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
      ::peitto-ajoloki/historiatayton-lokirivi
      (-> rivi
        (update :rajaus konversio/jsonb->clojuremap)
        (update :virhe-tiedot konversio/jsonb->clojuremap)
        (update :virhe-tiedot #(some-> %
                                 (select-keys [:tyoyksikko :syy])
                                 (assoc :viesti "Historiatäytön jakso epäonnistui.")))
        (update :mittaus konversio/jsonb->clojuremap)
        (update :mittaus #(some-> %
                            (update :viimeisin-virhe normalisoi-viimeisin-virhe)))
        (update :mittaus rikasta-historiatayton-mittaus))
      "Tieturvallisuuspeiton historiatäytön loki ei vastaa odotettua muotoa")))

(def ^:private +ajohistorian-pituus+ 20)

(defn- hae-historiatayton-ajohistoria!
  "Palauttaa viimeisimmät historiatäytön ajot uusin ensin, jotta nähdään mitä on jo ajettu."
  [db]
  (let [rivit (ajastetut-tehtavat-kyselyt/hae-jatkuvan-ajon-historia
                db
                {:tyyppi tieturvallisuuspeitto/+historiatayton-ajotyyppi+
                 :lukon_tunniste tieturvallisuuspeitto/+lukon-tunniste+
                 :lukon_vanhenemisaika
                 tieturvallisuuspeitto/+lukon-vanhenemisaika-sekunteina+
                 :maara +ajohistorian-pituus+})]
    (varmista-kyselytulos
      (s/coll-of ::peitto-ajoloki/ajohistoriarivi)
      (mapv (fn [rivi]
              (-> rivi
                (update :rajaus konversio/jsonb->clojuremap)
                (update :mittaus konversio/jsonb->clojuremap)
                (update :mittaus #(some-> %
                                    (update :viimeisin-virhe normalisoi-viimeisin-virhe)))))
        rivit)
      "Tieturvallisuuspeiton historiatäytön ajohistoria ei vastaa odotettua muotoa")))

(def ^:private kattavuuden-lahteet
  "Ajotyypin kattavuuden laskenta: (fn [db rajaus]) -> kattavuusrivit.
   Uusi ajotyyppi saa kattavuuden lisäämällä tähän oman lähteensä."
  {peitto-domain/+historiatayton-ajotyyppi+ #'tieturvallisuuspeitto/hae-kattavuus})

(defn hae-ajon-kattavuus
  "Kattavuus ei muuta kantaa. Tarkistus on raskas, joten sitä ei pidä pollata."
  [db kayttaja {:keys [tyyppi] :as tiedot}]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/hallinta-toteumatyokalu kayttaja)
  (when-not (s/valid? ::peitto-domain/kattavuuskysely tiedot)
    (throw (IllegalArgumentException.
             (str "Kattavuuskysely ei ole kelvollinen: "
               (s/explain-str ::peitto-domain/kattavuuskysely tiedot)))))
  (let [hae-kattavuus (get kattavuuden-lahteet tyyppi)]
    (when-not hae-kattavuus
      (throw (IllegalArgumentException.
               (str "Ajotyypillä ei ole kattavuutta: " tyyppi))))
    (varmista-olemassa-olevat-rajaukset (hae-ajon-rajaukset db) tiedot)
    (try
      (let [rivit (varmista-kyselytulos
                    ::kattavuus-domain/rivit
                    (vec (hae-kattavuus db tiedot))
                    "Ajon kattavuus ei vastaa odotettua muotoa")]
        {:tyyppi tyyppi
         :rivit rivit
         :yhteenveto (kattavuus-domain/yhteenveto rivit)})
      (catch Exception e
        (if (tieturvallisuuspeitto/aikakatkaisu? e)
          (do
            (log/warn "Ajon kattavuuden tarkistus keskeytyi aikarajaan"
              {:tyyppi tyyppi :rajaus (dissoc tiedot :tyyppi)})
            {:tyyppi tyyppi
             :virhe :aikakatkaisu})
          (throw e))))))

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
  (when-not (s/valid? ::peitto-domain/ajotietojen-kysely tiedot)
    (throw (IllegalArgumentException.
             (str "Tieturvallisuuspeiton ajotietojen kysely ei ole kelvollinen: "
               (s/explain-str ::peitto-domain/ajotietojen-kysely tiedot)))))
  (let [viimeisin-yritys (varmista-ajoloki!
                           ::peitto-ajoloki/yritysrivi
                           (first
                             (ajastetut-tehtavat-kyselyt/hae-viimeisin-tieturvallisuuspeiton-yritys
                               db
                               {:lukon_tunniste tieturvallisuuspeitto/+lukon-tunniste+
                                :lukon_vanhenemisaika
                                tieturvallisuuspeitto/+lukon-vanhenemisaika-sekunteina+}))
                           "Tieturvallisuuspeiton viimeisin yritys ei vastaa odotettua muotoa")
        viimeisin-onnistunut (varmista-ajoloki!
                               ::peitto-ajoloki/onnistumisrivi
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
       :historiataytto-ajohistoria (hae-historiatayton-ajohistoria! db)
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

(defn vapauta-jumittunut-tieturvallisuuspeiton-ajo
  "Vapauttaa ajon lukon ja päättää keskeneräiset ajolokit virheeseen, kun palvelin on kaatunut kesken ajon.
   Istuntolukko pysyy voimassa niin kauan kuin ajoa suorittava yhteys elää, joten saatu istuntolukko
   todistaa, ettei ajoa suorita kukaan."
  [db kayttaja]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/hallinta-toteumatyokalu kayttaja)
  (let [tulos (lukitus/aja-istuntolukolla
                db tieturvallisuuspeitto/+lukon-tunniste+
                (fn [yhteys]
                  (jdbc/with-db-transaction [tx yhteys]
                    (lukot-kyselyt/pakkovapauta-lukko! tx tieturvallisuuspeitto/+lukon-tunniste+)
                    (ajastetut-tehtavat-kyselyt/paata-keskeytyneet-tieturvallisuuspeiton-ajot!
                      tx {:virhe "Ajo keskeytyi, eikä sitä suorittanut enää mikään palvelin."}))
                  {:tila :vapautettu}))]
    (if (= :lukossa (:tila tulos))
      {:tila :ajo-kaynnissa}
      tulos)))

(defn- aja-kustannusarviot-toteumiksi
  "Kustannusarvioitu_tyo tauluun tallennetaan budjetoidut kustannukset. Niistä osa generoituu kuukauden vaihteessa
  aina toteutuneeksi kustannukseksi. Tämä prosessi pyörii joka yö. Jos ei malteta odottaa, että yöllinen ajo
  tapahtuu, niin tätä kutsumalla sama prosessi voidaan käynnistää heti (esim gc ympäristöissä tai lokaalitestauksessa"
  [db kayttaja]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/hallinta-toteumatyokalu kayttaja)
  (vaadi-testiymparisto)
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
  (vaadi-testiymparisto)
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
      {:kysely-spec ::peitto-domain/ajotietojen-kysely})
    (julkaise-palvelu http-palvelin :hae-ajon-kattavuus
      (fn [kayttaja tiedot]
        (hae-ajon-kattavuus db kayttaja tiedot))
      {:kysely-spec ::peitto-domain/kattavuuskysely})
    (julkaise-palvelu http-palvelin :aja-tieturvallisuuspeitto
      (fn [kayttaja tiedot]
        (aja-tieturvallisuuspeitto db kayttaja tiedot))
      {:kysely-spec ::peitto-domain/ajon-kysely})
    (julkaise-palvelu
      http-palvelin
      :aja-tieturvallisuuspeiton-historiataytto
      (fn [kayttaja tiedot]
        (aja-tieturvallisuuspeiton-historiataytto db kayttaja tiedot))
      {:kysely-spec ::peitto-domain/historiatayton-rajaus})
    (julkaise-palvelu
      http-palvelin
      :pysayta-tieturvallisuuspeiton-historiataytto
      (fn [kayttaja _tiedot]
        (pysayta-tieturvallisuuspeiton-historiataytto db kayttaja)))
    (julkaise-palvelu
      http-palvelin
      :vapauta-jumittunut-tieturvallisuuspeiton-ajo
      (fn [kayttaja _tiedot]
        (vapauta-jumittunut-tieturvallisuuspeiton-ajo db kayttaja)))

    this)
  (stop [{:keys [http-palvelin] :as this}]
    (poista-palvelut http-palvelin
      :aja-kustannusarviot-toteumiksi
      :aja-kasittele-maksuerat
      :hae-tieturvallisuuspeiton-ajotiedot
      :hae-ajon-kattavuus
      :aja-tieturvallisuuspeitto
      :aja-tieturvallisuuspeiton-historiataytto
      :pysayta-tieturvallisuuspeiton-historiataytto
      :vapauta-jumittunut-tieturvallisuuspeiton-ajo)
    this))
