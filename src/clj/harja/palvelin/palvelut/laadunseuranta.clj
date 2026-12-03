(ns harja.palvelin.palvelut.laadunseuranta
  "Laadunseuranta: Tarkastukset, Laatupoikkeamat ja Sanktiot

  Palvelu sisältää perus CRUD-operaatiot Laadunseurannan kokonaisuuksille: Tarkastuksille,
  Laatupoikkeamille, ja (suora)Sanktioille. Palvelimella piirrettävien asioiden karttakuvan piirtäminen
  ja tietojen hakeminen infopaneeliin löytyy täältä myös; kirjoittamisen hetkellä tarkastukset piirretään
  palvelimella.

  Vaikka kaikkia kolme laadunseurannan käsitettä tukevat luontia suoraan käyttöliittymästä,
  voivat ne olla hyvin tiivisti yhteydessä toisiinsa, joka näkyy näissä palveluissa.

  Tarkastuksen pohjalta voidaan luoda laatupoikkeama. Tällöin tarkastus ja laatupoikkeama ovat yhteydessä.

  Laatupoikkeamat, joille on annettu päätös, voivat sisältää 0-n sanktiota.

  Sanktioita voi luoda käyttöliittymästä myös suoraan, ilman laatupoikkeaman luontia - koodissa
  näitä kutsutaan suorasanktioiksi. On tärkeää huomata, että tietomallissa myös suorasanktioihin
  kuuluu laatupoikkeama. Näitä koneellisesti generoituja laatupoikkeamia ei kuitenkaan ole yleensä
  mielekästä näyttää käyttäjälle."

  (:require [com.stuartsierra.component :as component]
            [cheshire.core :as cheshire]
            [harja.palvelin.palvelut.valikatselmus.valikatselmus-lukitus :as valikatselmus-lukitus]
            [taoensso.timbre :as log]
            [clojure.java.jdbc :as jdbc]

            [harja.palvelin.komponentit.http-palvelin :refer [julkaise-palvelut poista-palvelut]]
            [harja.kyselyt.laatupoikkeamat :as laatupoikkeamat-q]
            [harja.kyselyt.kommentit :as kommentit]
            [harja.kyselyt.liitteet :as liitteet]
            [harja.kyselyt.sanktiot :as sanktiot]
            [harja.kyselyt.toimenpideinstanssit :as tpi-q]
            [harja.palvelin.palvelut.laadunseuranta.bonus-konfiguraatio :as bonus-konfiguraatio]
            [harja.palvelin.palvelut.laadunseuranta.sanktio-konfiguraatio :as sanktio-konfiguraatio]
            [harja.palvelin.komponentit.pdf-vienti :as pdf-vienti]
            [harja.palvelin.komponentit.excel-vienti :as excel-vienti]
            [harja.palvelin.palvelut.laadunseuranta.viestinta :as viestinta]
            [harja.palvelin.palvelut.laadunseuranta.yhteiset :as yhteiset]
            [harja.kyselyt.budjettisuunnittelu :as budjettisuunnittelu-q]
            [harja.palvelin.palvelut.laadunseuranta.laadunseuranta-tulosteet :as laadunseuranta-tulosteet]
            [harja.palvelin.raportointi.pdf :as raportointi-pdf]
            [harja.palvelin.raportointi.excel :as raportointi-excel]

            [harja.kyselyt.konversio :as konv]
            [harja.tyokalut.muunnos :as muunnos]
            [harja.kyselyt.urakat :as urakat]
            [harja.domain.roolit :as roolit]
            [harja.domain.urakka :as domain-urakka]
            [harja.pvm :as pvm]
            [harja.domain.laadunseuranta.sanktio :as sanktiot-domain]
            [harja.domain.laadunseuranta.sanktion-laskenta :as sanktion-laskenta]
            [harja.domain.laadunseuranta.sanktion-summamaaritys :as sanktion-summamaaritys]
            [harja.domain.laadunseuranta.sanktiotyyppi :as sanktiotyyppi-domain]

            [harja.palvelin.integraatiot.api.tyokalut.virheet :as virheet]
            [harja.palvelin.palvelut.yllapitokohteet.yleiset :as yllapitokohteet-yleiset]
            [harja.domain.oikeudet :as oikeudet]
            [harja.id :refer [id-olemassa?]]
            [slingshot.slingshot :refer [throw+]]))


(defn hae-urakan-laatupoikkeamat [db user {:keys [listaus urakka-id alku loppu]}]
  (oikeudet/vaadi-lukuoikeus oikeudet/urakat-laadunseuranta-laatupoikkeamat user urakka-id)
  (jdbc/with-db-transaction [db db]
    (let [tietokannasta-nostetut
          ((case listaus
             :omat laatupoikkeamat-q/hae-omat-laatupoikkeamat
             :kaikki laatupoikkeamat-q/hae-kaikki-laatupoikkeamat
             :selvitys laatupoikkeamat-q/hae-selvitysta-odottavat-laatupoikkeamat
             :kasitellyt laatupoikkeamat-q/hae-kasitellyt-laatupoikkeamat
             :poikkeamaraportilliset laatupoikkeamat-q/hae-poikkeamaraportilliset-laatupoikkeamat)
           db
           {:urakka urakka-id
            :alku (konv/sql-timestamp alku)
            :loppu (konv/sql-timestamp loppu)
            :kayttaja (:id user)})
          uniikit (map (fn [[_ vektori]] (first vektori)) (group-by :id tietokannasta-nostetut))
          tulos (into [] yhteiset/laatupoikkeama-xf uniikit)]
      tulos)))

(defn vaadi-laatupoikkeama-kuuluu-urakkaan
  "Tarkistaa, että laatupoikkeama kuuluu annettuun urakkaan"
  [db urakka-id laatupoikkeama-id]
  (when (id-olemassa? laatupoikkeama-id)
    (let [laatupoikkeaman-urakka (:urakka (first (laatupoikkeamat-q/hae-laatupoikkeaman-urakka-id db {:laatupoikkeamaid laatupoikkeama-id})))]
      (when-not (= laatupoikkeaman-urakka urakka-id)
        (throw (SecurityException. (str "Laatupoikkeama " laatupoikkeama-id " ei kuulu valittuun urakkaan "
                                     urakka-id " vaan urakkaan " laatupoikkeaman-urakka)))))))

(defn- hae-bonuksen-liitteet
  "Hakee bonuksen liitteet"
  [db user urakka-id bonus-id]
  (log/info "hae-bonuksen-liitteet, bonus-id " bonus-id)
  (oikeudet/vaadi-lukuoikeus oikeudet/urakat-toteumat-erilliskustannukset user urakka-id)
  (into [] (laatupoikkeamat-q/hae-bonuksen-liitteet db bonus-id)))

(defn- hae-sanktion-liitteet
  "Hakee yhden sanktion (laatupoikkeaman kautta) liitteet"
  [db user urakka-id laatupoikkeama-id]
  (log/info "hae-sanktion-liitteet, laatupoikkeama-id " laatupoikkeama-id)
  (oikeudet/vaadi-lukuoikeus oikeudet/urakat-laadunseuranta-sanktiot user urakka-id)
  (vaadi-laatupoikkeama-kuuluu-urakkaan db urakka-id laatupoikkeama-id)
  (into [] (laatupoikkeamat-q/hae-laatupoikkeaman-liitteet db laatupoikkeama-id)))

(defn- hae-urakan-laatupoikkeama-liitteet
  [db user urakka-id alkupvm loppupvm]
  (oikeudet/vaadi-lukuoikeus oikeudet/urakat-laadunseuranta-sanktiot user urakka-id)
  (into [] (laatupoikkeamat-q/hae-urakan-laatupoikkeama-liitteet db urakka-id alkupvm loppupvm)))

(defn hae-laatupoikkeaman-tiedot
  "Hakee yhden laatupoikkeaman kaiken tiedon muokkausnäkymää varten: laatupoikkeaman perustiedot, kommentit ja liitteet, päätös ja sanktiot.
   Ottaa urakka-id:n ja laatupoikkeama-id:n. Urakka id:tä käytetään oikeustarkistukseen, laatupoikkeaman tulee olla annetun urakan
   toimenpiteeseen kytketty."
  [db user urakka-id laatupoikkeama-id]
  (log/info "hae-laatupoikkeaman-tiedot laatupoikkeama-id " laatupoikkeama-id)
  (oikeudet/vaadi-lukuoikeus oikeudet/urakat-laadunseuranta-laatupoikkeamat user urakka-id)
  (let [laatupoikkeama (first (into []
                                yhteiset/laatupoikkeama-xf
                                (laatupoikkeamat-q/hae-laatupoikkeaman-tiedot db urakka-id laatupoikkeama-id)))]
    (when laatupoikkeama
      (assoc laatupoikkeama
        :kommentit (into []
                     (comp (map konv/alaviiva->rakenne)
                       (map #(assoc % :tekija (name (:tekija %))))
                       (map (fn [{:keys [liite] :as kommentti}]
                              (if (:id liite)
                                kommentti
                                (dissoc kommentti :liite)))))
                     (laatupoikkeamat-q/hae-laatupoikkeaman-kommentit db laatupoikkeama-id))
        :sanktiot (into []
                    (comp (map #(konv/array->set % :tyyppi_laji keyword))
                      (map konv/alaviiva->rakenne)
                      (map #(konv/string->keyword % :laji :vakiofraasi))
                      (map #(assoc %
                              :sakko? (sanktiot-domain/muu-kuin-muistutus? %)
                              :summa (some-> % :summa double))))
                    (sanktiot/hae-laatupoikkeaman-sanktiot db laatupoikkeama-id))
        :liitteet (into [] (laatupoikkeamat-q/hae-laatupoikkeaman-liitteet db laatupoikkeama-id))))))

(defn- bonus-rivin-hoitovuosi
  [urakan-alkupvm {:keys [kasittelyaika maarattypvm]}]
  (when-let [paivamaara (or kasittelyaika maarattypvm)]
    (pvm/paivamaara->mhu-hoitovuosi-nro urakan-alkupvm paivamaara)))

(defn hae-urakan-sanktiot-ja-bonukset
  "Hakee urakan sanktiot ja/tai bonukset perintäpvm:n ja urakka-id:n perusteella
  Oletusarvoisesti sekä sanktioden, että bonusten rivit molemmat haetaan ja palautetaan.
  Tarvittaessa optioilla voi estää sanktioiden/bonusten palauttamisen ja hakea vain toista tyyppiä."
  [db user {:keys [urakka-id alku loppu vain-yllapitokohteettomat? hae-sanktiot? hae-bonukset?] :as tiedot}]
  (oikeudet/vaadi-lukuoikeus oikeudet/urakat-laadunseuranta-sanktiot user urakka-id)
  (log/debug "hae-urakan-sanktiot-ja-bonukset :: tiedot:" tiedot)
  ;; Haetaan oletuksena sankiot ja bonukset.
  ;; HOX: Suurin osa muunnoksista tehdään hae-urakan-sanktiot/hae-urakan-bonukset "row-fn" -funktioissa.
  (let [hae-sanktiot? (if (boolean? hae-sanktiot?) hae-sanktiot? true)
        hae-bonukset? (if (boolean? hae-bonukset?) hae-bonukset? true)
        urakan-sanktiot (if hae-sanktiot?
                          (sanktiot/hae-urakan-sanktiot db {:urakka urakka-id
                                                            :alku (konv/sql-timestamp alku)
                                                            :loppu (konv/sql-timestamp loppu)})
                          [])
        urakan-bonukset (if hae-bonukset?
                          (sanktiot/hae-urakan-bonukset db {:urakka urakka-id
                                                            :alku (konv/sql-timestamp alku)
                                                            :loppu (konv/sql-timestamp loppu)})
                          []) ;;Hox! Sisältää myös ylläpidon bonukset, jotka ovat oikeasti sanktioita
        urakan-tiedot (first (urakat/hae-urakka db {:id urakka-id}))
        teiden-hoito? (= :teiden-hoito (keyword (:tyyppi urakan-tiedot)))
        bonusten-lajien-nimet (when teiden-hoito?
                                (->> urakan-bonukset
                                  (remove #(= :yllapidon_bonus (:laji %)))
                                  (keep (fn [bonus]
                                          (let [hoitovuosi (bonus-rivin-hoitovuosi (:alkupvm urakan-tiedot) bonus)]
                                            (when (and hoitovuosi (:toimenpideinstanssi bonus))
                                              [(:toimenpideinstanssi bonus) hoitovuosi]))))
                                  distinct
                                  (map (fn [[toimenpideinstanssi-id hoitovuosi]]
                                         [[toimenpideinstanssi-id hoitovuosi]
                                          (bonus-konfiguraatio/hae-urakan-bonus-lajien-nimet
                                            db {:urakka-id urakka-id
                                                :hoitovuosi hoitovuosi
                                                :toimenpideinstanssi-id toimenpideinstanssi-id})]))
                                  (into {})))
        bonukset (into []
                   ;; Merkitse bonusrivit bonuksiksi, jotta ne erottaa helposti sanktioista.
                   (map (fn [bonus]
                          (let [hoitovuosi (bonus-rivin-hoitovuosi (:alkupvm urakan-tiedot) bonus)
                                profiilin-nimi (get-in bonusten-lajien-nimet
                                                [[(:toimenpideinstanssi bonus) hoitovuosi] (:laji bonus)])]
                            (cond-> (assoc bonus :bonus? true)
                              (and teiden-hoito? (not= :yllapidon_bonus (:laji bonus)))
                              (assoc :laji-nimi (or (not-empty profiilin-nimi)
                                                  "Bonuksen nimi puuttuu aktiivisesta bonusprofiilista")))))
                   urakan-bonukset))
        ;; Koostetaan lopuksi sanktio ja bonukset yhteen vektoriin ja ajetaan alaviiva->rakenne muunnos kaikille riveille
        sanktiot-ja-bonukset (into []
                               (map konv/alaviiva->rakenne
                                 (concat
                                   urakan-sanktiot
                                   bonukset)))]
    (if vain-yllapitokohteettomat?
      (filter #(nil? (get-in % [:yllapitokohde :id])) sanktiot-ja-bonukset)
      sanktiot-ja-bonukset)))

(defn- yhteiset-tulostetiedot [db user {:keys [urakka-id alku loppu suodattimet] :as tiedot}]
  (let [urakan-tiedot (first (urakat/hae-urakka db {:id urakka-id}))
        yllapitourakka? (domain-urakka/yllapitourakka? (keyword (:tyyppi urakan-tiedot)))
        sanktiot-ja-bonukset (hae-urakan-sanktiot-ja-bonukset db user tiedot)
        ;; Filtteröidään halutut matkaan
        kaikki-lajit (if (domain-urakka/yllapitourakka? (keyword (:tyyppi urakan-tiedot)))
                       #{:muistutukset :sanktiot :bonukset}
                       #{:muistutukset :sanktiot :bonukset :arvonvahennykset})
        rivit (if (= kaikki-lajit suodattimet)
                ;; rivin-tyyppi vertailuehto ei toimi kaikilla tyypeillä, joten tehdään sille oma tarkistus ensin
                sanktiot-ja-bonukset
                ;; Jos kaikki ei täsmää, niin sitten otetaan filtterillä oikeasti osa ulos
                (filter #(suodattimet (sanktiot-domain/rivin-tyyppi %)) sanktiot-ja-bonukset))]
    (laadunseuranta-tulosteet/sanktiot-ja-bonukset-raportti alku loppu (:nimi urakan-tiedot) yllapitourakka?
      suodattimet kaikki-lajit rivit)))

(defn- bonukset-ja-sanktiot-pdf
  [db user {:keys [urakka-id alku loppu suodattimet] :as tiedot}]
  (oikeudet/vaadi-lukuoikeus oikeudet/urakat-laadunseuranta-sanktiot user urakka-id)
  (log/debug "bonukset-ja-sanktiot-pdf :: tiedot:" tiedot)
  (raportointi-pdf/muodosta-pdf (yhteiset-tulostetiedot db user tiedot)))

(defn- bonukset-ja-sanktiot-excel
  [db workbook user {:keys [urakka-id alku loppu suodattimet] :as tiedot}]
  (oikeudet/vaadi-lukuoikeus oikeudet/urakat-laadunseuranta-sanktiot user urakka-id)
  (raportointi-excel/muodosta-excel (yhteiset-tulostetiedot db user tiedot) workbook))

(defn- vaadi-sanktiolaji-ja-sanktiotyyppi-yhteensopivat
  [db sanktiolaji sanktiotyypin-id urakan-alkupvm]
  (let [lajin-sanktiotyyppien-koodit (sanktiot-domain/sanktiolaji->sanktiotyyppi-koodi
                                       (keyword sanktiolaji) urakan-alkupvm)
        kaikki-sanktiotyypit (group-by :id (sanktiot/hae-sanktiotyypit db))
        mahdolliset-sanktiotyypit (into #{}
                                    (map :id (sanktiot/hae-sanktiotyyppi-koodilla
                                               db {:koodit lajin-sanktiotyyppien-koodit})))
        sanktiotyyppi (first (kaikki-sanktiotyypit sanktiotyypin-id))]
    (when-not (mahdolliset-sanktiotyypit sanktiotyypin-id)
      (throw (SecurityException. (str "Sanktiolaji: " sanktiolaji " ei mahdollinen sanktiotyypille id: "
                                   sanktiotyypin-id ", koodi: " (:koodi sanktiotyyppi)))))))

(defn- lajin-ainoa-sanktiotyyppi-id
  "Palauttaa lajin sanktiotyypin id:n, jos lajilla on vain yksi mahdollinen tyyppi
  (esim. ylläpidon sakko, bonus ja muistutus). Muuten nil."
  [db laji urakan-alkupvm]
  (let [koodit (sanktiot-domain/sanktiolaji->sanktiotyyppi-koodi (keyword laji) urakan-alkupvm)]
    (when (= 1 (count koodit))
      (:id (first (sanktiot/hae-sanktiotyyppi-koodilla db {:koodit koodit}))))))

(defn vaadi-talvisuolan-ylitys-ehto
  "Tarkistaa, että talvisuolan ylitys -sanktion ehdot täyttyvät:
  sanktion laji on talvisuolan ylitys
  ja sanktion käsittelyaika on urakan viimeisen hoitovuoden aikana."
  [urakan-tiedot kasittelyaika]
  (when-not (and
              (pvm/valissa? kasittelyaika
                (pvm/->pvm (str "01.10." (dec (-> urakan-tiedot :loppupvm pvm/vuosi))))
                (-> urakan-tiedot :loppupvm)))
    (throw (SecurityException. "Talvisuolan ylityksen ehdot eivät täyttyneet: Urakka ei ole teidenhoidon hoitourakka, tai sanktion perintäpäivä ei ole urakan viimeisen hoitovuoden aikana."))))

(defn- vaadi-sallittu-aktiivisessa-sanktio-konfiguraatiossa
  [db {:keys [urakka-id urakan-alkupvm paivamaara soveltuvuuskonteksti laji sanktiotyyppi-id
              sanktio-id poistettu]}]
  (when (and laji
          (not= :yllapidon_bonus laji)
          (not= :lupaussanktio laji)
          paivamaara)
    (sanktio-konfiguraatio/vaadi-sallittu-sanktiokonfiguraatiorivi
      db
      {:urakka-id urakka-id
       :hoitovuosi (pvm/paivamaara->mhu-hoitovuosi-nro urakan-alkupvm paivamaara)
       :soveltuvuuskonteksti soveltuvuuskonteksti
       :laji laji
       :sanktiotyyppi-id sanktiotyyppi-id
       :sanktio-id sanktio-id
       :poistettu poistettu})))

(defn- tarkista-sanktion-lukitus
  [db urakka-id urakan-tiedot sanktio paivamaara]
  (let [laji (if (keyword? (:laji sanktio))
               (:laji sanktio)
               (some-> (:laji sanktio) keyword))
        hoitovuosi (some-> paivamaara pvm/joda-timeksi pvm/hoitokauden-alkuvuosi)
        lukittava-ominaisuus (when laji
                               (if (= laji :arvonvahennyssanktio)
                                 :arvonvahennys
                                 :sanktio))]
    (when (and lukittava-ominaisuus
            hoitovuosi
            (or (= lukittava-ominaisuus :sanktio)
              (sanktiot-domain/arvonvahennykset-vaikuttaa-tavoitehintaan?
                (update urakan-tiedot :tyyppi keyword) (pvm/vuodesta-hoitokausi hoitovuosi))))
      (when-not (valikatselmus-lukitus/ominaisuuden-muokkaus-sallittu?
                  db urakka-id hoitovuosi lukittava-ominaisuus)
        (throw+ {:type virheet/+viallinen-kutsu+
                 :virheet [{:koodi virheet/+sisainen-kasittelyvirhe-koodi+
                            :viesti "Välikatselmuksessa hoitovuodelle tehdyt päätökset estävät tallentamisen."}]})))))

(defn- vaadi-manuaalinen-maara
  [maara]
  (when-not (number? maara)
    (throw (IllegalArgumentException. "Manuaalisen sanktion määrän pitää olla numero.")))
  (let [maara (-> (bigdec (str maara))
                (.stripTrailingZeros))]
    (when (or (neg? maara) (> (.scale maara) 2))
      (throw (IllegalArgumentException.
               "Manuaalisen sanktion määrän pitää olla vähintään 0 ja sisältää enintään kaksi desimaalia.")))
    maara))

(defn- absoluuttinen-maara
  [maara]
  (if (decimal? maara)
    (.abs (bigdec maara))
    (Math/abs maara)))

(defn tallenna-laatupoikkeaman-sanktio
  [db user {:keys [id perintapvm maarattypvm maaraystapa laji tyyppi summa laskutusrajan-ylitys indeksi suorasanktio
                   toimenpideinstanssi vakiofraasi kasittelytapa poistettu tehtavaryhma tehtava
                   omailmoitettu laskettava-syote] :as sanktio}
   laatupoikkeama-id urakka kasittelyaika {:keys [paivamaara soveltuvuuskonteksti ohita-lukitus?]}]
  (log/debug "TALLENNA sanktio: " sanktio ", urakka: " urakka ", tyyppi: " tyyppi ", laatupoikkeamaan " laatupoikkeama-id)
  (when (id-olemassa? id) (laatupoikkeamat-q/vaadi-sanktio-kuuluu-urakkaan db urakka id))

  (let [urakan-tiedot (first (urakat/hae-urakka db urakka))
        toimenpideinstanssi (if (= "vesivayla-hoito" (:tyyppi urakan-tiedot))
                              (some-> (tpi-q/hae-urakan-toimenpideinstanssi-toimenpidekoodilla
                                        db {:urakka urakka :koodi "VV111"})
                                first
                                :id)
                              toimenpideinstanssi)
        _ (when (and (= "vesivayla-hoito" (:tyyppi urakan-tiedot))
                  (nil? toimenpideinstanssi))
            (throw (IllegalStateException.
                     "Vesiväyläurakalta puuttuu Urakan yhteiset kustannukset -toimenpideinstanssi (VV111).")))
        olemassa-oleva-sanktio (when (id-olemassa? id)
                                 (first (sanktiot/hae-suorasanktion-tiedot db {:id id})))
        _ (when (= :talvisuolan_ylitys laji) (vaadi-talvisuolan-ylitys-ehto urakan-tiedot kasittelyaika))
        vanha-sanktio (when (id-olemassa? id)
                        (first (sanktiot/hae-suorasanktion-tiedot db {:id id})))
        _ (when-not ohita-lukitus?
            (tarkista-sanktion-lukitus
              db urakka urakan-tiedot vanha-sanktio (or (:perintapvm vanha-sanktio) (:maarattypvm vanha-sanktio))))
        pyynto-summa (if (decimal? summa)
                (double summa) ;; Math/abs ei kestä BigDecimaalia, joten varmistetaan, ettei sitä käytetä
                summa)
        ;; MHU-urakoissa joiden alkuvuosi 2021 tai myöhemmin, ei koskaan sidota indeksiin
        indeksi (when-not (and
                            (= (:tyyppi urakan-tiedot) "teiden-hoito")
                            (> (-> urakan-tiedot :alkupvm pvm/vuosi) 2020))
                  indeksi)
        paivamaara (or paivamaara perintapvm)
        _ (when-not ohita-lukitus?
            (tarkista-sanktion-lukitus
              db urakka urakan-tiedot sanktio paivamaara))
        sanktiotyyppi (or (:id tyyppi)
                        (lajin-ainoa-sanktiotyyppi-id db laji (:alkupvm urakan-tiedot)))
        _ (when-not sanktiotyyppi
            (throw (IllegalArgumentException. "Sanktion tyyppi on pakollinen.")))
        ;; Muut lajit validoidaan sanktio-konfiguraatioprofiilia vasten alla.
        _ (when (= :yllapidon_bonus laji)
            (vaadi-sanktiolaji-ja-sanktiotyyppi-yhteensopivat
              db laji sanktiotyyppi (:alkupvm urakan-tiedot)))
        profiilirivi (vaadi-sallittu-aktiivisessa-sanktio-konfiguraatiossa
                       db
                       {:urakka-id urakka
                        :urakan-alkupvm (:alkupvm urakan-tiedot)
                        :paivamaara paivamaara
                        :soveltuvuuskonteksti soveltuvuuskonteksti
                        :laji laji
                        :sanktiotyyppi-id sanktiotyyppi
                        :sanktio-id (when (id-olemassa? id) id)
                        :poistettu poistettu})
        sama-profiilirivi? (= (:sanktio_profiili_rivi olemassa-oleva-sanktio)
                              (get-in profiilirivi [:profiilirivi :id]))
        profiilin-summamaaritykset (:profiilirivi profiilirivi)
        laskettu-maaritys (sanktion-laskenta/laskettu-summamaaritys profiilin-summamaaritykset)
        portaittainen-laskenta? (sanktion-laskenta/portaittainen-kertakohtainen-summa? laskettu-maaritys)
        tavoitehinta-laskenta? (sanktion-laskenta/vuosittaisesta-tavoitehinnasta-laskettava? laskettu-maaritys)
        aikajakso-prosenttilaskenta? (sanktion-laskenta/prosentti-vuosittaisesta-tavoitehinnasta-alkavalta-aikajaksolta?
                                      laskettu-maaritys)

        tavoitehinta (when tavoitehinta-laskenta?
                       (some-> (budjettisuunnittelu-q/budjettitavoite-vuodelle
                                 db urakka (pvm/hoitokauden-alkuvuosi (pvm/joda-date-timeksi paivamaara)))
                         :tarjous-tavoitehinta))
        _ (when (and tavoitehinta-laskenta? (not (number? tavoitehinta)))
            (throw (IllegalStateException.
                     (str "Sanktion hoitovuodelta puuttuu tarjouksen mukainen tavoitehinta: "
                       (pvm/hoitokauden-alkuvuosi paivamaara)))))
        laskennan-syote (cond
                          aikajakso-prosenttilaskenta? laskettava-syote
                          tavoitehinta-laskenta? tavoitehinta
                          portaittainen-laskenta?
                          (sanktio-konfiguraatio/seuraava-sanktionumero
                            db
                            {:urakka-id urakka
                             :paivamaara paivamaara
                             :profiilirivi (:profiilirivi profiilirivi)
                             :sanktio-id (when (id-olemassa? id) id)})
                          :else laskettava-syote)
        maaritystapa (if laskettu-maaritys
                       :laskettu
                       (some-> profiilin-summamaaritykset :summamaaritykset first :maaritystapa))
        profiilin-manuaalinen-viitemaara
        (when (= :manuaalinen maaritystapa)
          (some (fn [{:keys [summa-euroina]}]
                  (when (number? summa-euroina)
                    summa-euroina))
            (:summamaaritykset profiilin-summamaaritykset)))
        kiintea-automaattinen-summa? (sanktion-summamaaritys/sanktiotyypilla-kiintea-automaattinen-summamaaritys?
                                       profiilin-summamaaritykset)
        automaattinen-summa-raakana (sanktion-summamaaritys/sanktiotyypin-kiintea-automaattinen-summa
                                      profiilin-summamaaritykset)
        tilannekuvan-maaritystapa (when sama-profiilirivi?
                                    (let [tallennettu (some-> olemassa-oleva-sanktio :maaritystapa keyword)]
                                      ;; Laskettu määritystapa ratkaistaan aina uudelleen aktiivisesta profiilista.
                                      ;; Tilannekuva koskee vain samaa profiiliriviä; riviä vaihdettaessa
                                      ;; määritystapa ja normaalimäärä ratkaistaan uuden rivin mukaan.
                                      (when-not (= :laskettu tallennettu) tallennettu)))
        tilannekuvan-automaattinen-maara? (= :automaattinen tilannekuvan-maaritystapa)
        manuaalinen-maara (when (= :manuaalinen maaritystapa)
                            (if (= :C laji)
                              (vaadi-manuaalinen-maara summa)
                              pyynto-summa))
        omailmoitettu (if (nil? omailmoitettu) false omailmoitettu)
        _ (when-not (boolean? omailmoitettu)
            (throw (IllegalArgumentException.
                     "Omailmoitusvalinnan pitää olla totuusarvo.")))
        _ (when (and laskettu-maaritys omailmoitettu)
            (throw (IllegalArgumentException.
                     "Omailmoituspuolitus ei ole sallittu lasketulle sanktiolle.")))
        _ (when (and omailmoitettu
                  (not (:voi-puolittaa-omailmoituksella (:profiilirivi profiilirivi))))
            (throw (IllegalArgumentException.
                     "Omailmoituspuolitus ei ole sallittu sanktion profiilirivillä.")))
        ;; Palvelin laskee summan itse; pyynnön summa, normaalimäärä ja laskennan syöte ohitetaan.
        ;; Muuttumattomalla raakasyötteellä vanha tapahtuma säilyttää tallennetun snapshotin ja määrät,
        ;; jos aktiivisen profiilin parametrit vastaavat snapshotia. Aktiivisen profiilin parametrimismatch
        ;; aiheuttaa uudelleenlaskennan. Snapshotin laskentatavan, version ja syöteavaimen pitää myös vastata
        ;; nykyistä määritystä, jottei toisen lajin laskenta säily.
        vanha-laskenta (when (and laskettu-maaritys
                               (= "laskettu" (:maaritystapa olemassa-oleva-sanktio))
                               (sanktion-laskenta/snapshot-vastaa-maaritysta?
                                 (:laskennan-syote olemassa-oleva-sanktio) laskettu-maaritys)
                               (or portaittainen-laskenta?
                                 (sanktion-laskenta/syote-vastaa-snapshotia?
                                   (:laskennan-syote olemassa-oleva-sanktio) laskennan-syote))
                               (or (not aikajakso-prosenttilaskenta?)
                                 (let [snapshot-tavoitehinta
                                       (get-in olemassa-oleva-sanktio
                                         [:laskennan-syote :vuosittainen-tavoitehinta])]
                                   (and (number? snapshot-tavoitehinta)
                                     (zero? (compare
                                              (bigdec (str snapshot-tavoitehinta))
                                              (bigdec (str tavoitehinta)))))))
                               (number? (:normaalimaara olemassa-oleva-sanktio))
                               (number? (:summa olemassa-oleva-sanktio)))
                         {:summa (:normaalimaara olemassa-oleva-sanktio)
                          :laskennan-syote (:laskennan-syote olemassa-oleva-sanktio)})
        laskenta (when laskettu-maaritys
                   (or vanha-laskenta
                     (sanktion-laskenta/laske-sanktion-summa
                       laskettu-maaritys
                       laskennan-syote
                       (cond-> {}
                         aikajakso-prosenttilaskenta?
                         (assoc :vuosittainen-tavoitehinta tavoitehinta)))))
        normaalimaara (if laskenta
                        (:summa laskenta)
                        (if (and tilannekuvan-automaattinen-maara?
                              (number? (:normaalimaara olemassa-oleva-sanktio))
                              (pos? (:normaalimaara olemassa-oleva-sanktio))
                              (Double/isFinite (double (:normaalimaara olemassa-oleva-sanktio))))
                          (:normaalimaara olemassa-oleva-sanktio)
                          (if (= :manuaalinen maaritystapa)
                            (or profiilin-manuaalinen-viitemaara manuaalinen-maara)
                            (if kiintea-automaattinen-summa?
                              (if (and (number? automaattinen-summa-raakana)
                                    (pos? automaattinen-summa-raakana)
                                    (Double/isFinite (double automaattinen-summa-raakana)))
                                (double automaattinen-summa-raakana)
                                (throw (IllegalArgumentException.
                                         (str "Sanktiolajin " (name laji)
                                           " profiilin automaattinen summamääritys puuttuu tai on epäkelpo."))))
                              pyynto-summa))))
        summa (cond
                (= :manuaalinen maaritystapa) manuaalinen-maara
                vanha-laskenta (:summa olemassa-oleva-sanktio)
                omailmoitettu (/ normaalimaara 2)
                :else normaalimaara)
        params {;; Perintäpäivä voi olla null. UI:lla voi tapahtua niin, että jos sanktio on muokattu ensin tyhjälle perintäpäivälle ja sitten poistettu
                ;; Tätä ei kokonaan voi ui:lta estää. Joten tehdään perintäpäivän tallennuksesta ui:n kestävä, poistetuille sanktioille
                :perintapvm (if
                              (and poistettu (nil? perintapvm)) ;; Jos sanktio on poistettu ja perintäpäivä on nil, niin generoi tämä hetki
                              (konv/sql-timestamp (pvm/nyt))
                              (konv/sql-timestamp perintapvm))
                ;; Käytetään käsittelyaikaa, jos määrättypvm on asettamatta. Esim arvonvähennyksillä sitä ei ole pakko asettaa.
                :maarattypvm (if maarattypvm (konv/sql-date maarattypvm) (konv/sql-timestamp kasittelyaika))
                :kasittelytapa (name kasittelytapa)
                :ryhma (when laji (name laji))
                ;; hoitourakassa sanktiotyyppi valitaan kälistä, ylläpidosta päätellään implisiittisesti
                :tyyppi sanktiotyyppi
                :vakiofraasi (when vakiofraasi (name vakiofraasi))
                :tpi_id toimenpideinstanssi
                :urakka urakka
                ;; bonukselle miinus etumerkiksi, muistutuksen summa on kuitenkin nil
                :normaalimaara normaalimaara
                :omailmoitettu omailmoitettu
                :sanktio_profiili_rivi (get-in profiilirivi [:profiilirivi :id])
                :maaritystapa (some-> (if laskenta :laskettu (or tilannekuvan-maaritystapa maaritystapa)) name)
                :laskennan_syote (some-> laskenta :laskennan-syote cheshire/generate-string)
                :summa (when summa
                         (if (= :yllapidon_bonus laji)
                           (- (absoluuttinen-maara summa))
                           (absoluuttinen-maara summa)))
                :laskutusrajan-ylitys laskutusrajan-ylitys
                :indeksi indeksi
                :laatupoikkeama laatupoikkeama-id
                :suorasanktio (or suorasanktio false)
                :id id
                :poistettu poistettu
                :muokkaaja (:id user)
                :luoja (:id user)
                ;; Arvonvähennyksen lisäkentät
                :maaraystapa (when maaraystapa (name maaraystapa))
                :tehtavaryhma (:id tehtavaryhma)
                :tehtava (:id tehtava)}]
    (if-not (id-olemassa? id)
      (let [uusi-sanktio (sanktiot/luo-sanktio<! db params)]
        (sanktiot/merkitse-maksuera-likaiseksi! db (:id uusi-sanktio))
        (:id uusi-sanktio))
      (do
        (sanktiot/paivita-sanktio! db params)
        (sanktiot/merkitse-maksuera-likaiseksi! db id)
        id))))

(defn- valita-tieto-pyydetysta-selvityksesta [{:keys [db sms fim email urakka-id
                                                      laatupoikkeama selvityksen-pyytaja]}]
  (viestinta/laheta-sposti-laatupoikkeamasta-selvitys-pyydetty
    {:db db :fim fim :email email :laatupoikkeama laatupoikkeama
     :selvityksen-pyytaja selvityksen-pyytaja :urakka-id urakka-id})
  (viestinta/laheta-tekstiviesti-laatupoikkeamasta-selvitys-pyydetty
    {:db db :fim fim :sms sms :laatupoikkeama laatupoikkeama
     :selvityksen-pyytaja selvityksen-pyytaja :urakka-id urakka-id}))

(defn- tallenna-laatupoikkeaman-kommentit [{:keys [db user urakka laatupoikkeama id]}]
  (when-let [uusi-kommentti (:uusi-kommentti laatupoikkeama)]
    (log/info "UUSI KOMMENTTI LAATUPOIKKEAMAAN: " uusi-kommentti)
    (let [liite (some->> uusi-kommentti
                  :liite
                  :id
                  (liitteet/hae-urakan-liite-id db urakka)
                  first
                  :id)
          kommentti (kommentit/luo-kommentti<! db
                      (name (:tekija laatupoikkeama))
                      (:kommentti uusi-kommentti)
                      liite
                      (:id user))]
      ;; Liitä kommentti laatupoikkeamaon
      (laatupoikkeamat-q/liita-kommentti<! db id (:id kommentti)))))

(defn- tallenna-laatupoikkeaman-liitteet [db laatupoikkeama id]
  (when-let [uusi-liite (:uudet-liitteet laatupoikkeama)]
    (let [liitteet (if (sequential? uusi-liite) uusi-liite [uusi-liite])]
      (doseq [liite liitteet]
        (log/info "UUSI LIITE LAATUPOIKKEAMAAN: " uusi-liite)
        (laatupoikkeamat-q/liita-liite<! db id (:id liite))))))

(defn- varmista-sanktion-tiedot [laatupoikkeama sanktio]
  (let [l-kasittelytapa (:kasittelytapa (:paatos laatupoikkeama))
        l-kasittelyaika (:kasittelyaika (:paatos laatupoikkeama))
        sanktio (if (and (nil? (:kasittelytapa sanktio)) l-kasittelytapa)
                  (assoc sanktio :kasittelytapa l-kasittelytapa)
                  sanktio)
        ;; Mikäli sanktion määräystapa on asettamatta, niin laitetaan siihen laatupoikkeaman käsittelytapa tai työmaakokous
        sanktio (if (and (nil? (:maaraystapa sanktio)) l-kasittelytapa)
                  (assoc sanktio :maaraystapa (name l-kasittelytapa))
                  sanktio)
        ;; Mikäli sanktion määrättypvm on asettamatta, niin laitetaan siihen laatupoikkeaman käsittelypäivämäärä
        sanktio (if (and (nil? (:maarattypvm sanktio)) l-kasittelyaika)
                  (assoc sanktio :maarattypvm l-kasittelyaika)
                  sanktio)]
    sanktio))

(defn- tallenna-laatupoikkeaman-paatos [{:keys [db urakka user laatupoikkeama id]}]
  ;; Urakanvalvoja voi kirjata päätöksen
  (when (and (:paatos (:paatos laatupoikkeama))
          (oikeudet/on-muu-oikeus? "päätös" oikeudet/urakat-laadunseuranta-sanktiot urakka user))
    (log/info "Kirjataan päätös havainnolle: " id ", päätös: " (:paatos laatupoikkeama))
    (let [{:keys [kasittelyaika paatos perustelu kasittelytapa muukasittelytapa]} (:paatos laatupoikkeama)]
      (laatupoikkeamat-q/kirjaa-laatupoikkeaman-paatos!
        db
        {:kasittelyaika (konv/sql-timestamp kasittelyaika)
         :paatos (name paatos)
         :perustelu perustelu
         :kasittelytapa (if kasittelytapa (name kasittelytapa) "ei-tiedossa")
         :muukasittelytapa muukasittelytapa
         :muokkaaja (:id user)
         :id id})
      (when (= :sanktio (:paatos (:paatos laatupoikkeama)))
        (doseq [sanktio (:sanktiot laatupoikkeama)]
          ;; Varmistetaan, että sanktion käsittelytapa on sama kuin laatupoikkeaman käsittelytapa, jos sanktion käsittelytapaa ei ole jostain syystä annettu
          (let [sanktio (varmista-sanktion-tiedot laatupoikkeama sanktio)]
            (tallenna-laatupoikkeaman-sanktio
              db user sanktio id urakka kasittelyaika
              {:paivamaara (:aika laatupoikkeama)
               :soveltuvuuskonteksti :laatupoikkeama})))))))

(defn tallenna-laatupoikkeama [{:keys [db user fim email sms laatupoikkeama]}]
  (let [urakka-id (:urakka laatupoikkeama)]
    (log/info "Tallenna laatupoikkeama urakkaan: " urakka-id)
    (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-laadunseuranta-laatupoikkeamat user urakka-id)
    (jdbc/with-db-transaction [db db]
      (let [osapuoli (roolit/osapuoli user)
            laatupoikkeama-kannassa-ennen-tallennusta
            (first (into []
                     yhteiset/laatupoikkeama-xf
                     (laatupoikkeamat-q/hae-laatupoikkeaman-tiedot db urakka-id (:id laatupoikkeama))))
            laatupoikkeama (assoc laatupoikkeama
                             ;; Jos osapuoli ei ole urakoitsija, voidaan asettaa selvitys-pyydetty päälle
                             :selvitys-pyydetty (and (not= :urakoitsija osapuoli)
                                                  (:selvitys-pyydetty laatupoikkeama)))]

        (let [id (laatupoikkeamat-q/luo-tai-paivita-laatupoikkeama db user laatupoikkeama)]
          (tallenna-laatupoikkeaman-kommentit {:db db :user user :urakka urakka-id
                                               :laatupoikkeama laatupoikkeama :id id})
          (tallenna-laatupoikkeaman-liitteet db laatupoikkeama id)
          (tallenna-laatupoikkeaman-paatos {:db db :urakka urakka-id :user user
                                            :laatupoikkeama laatupoikkeama :id id})

          (when (and (not (:selvitys-pyydetty laatupoikkeama-kannassa-ennen-tallennusta))
                  (:selvitys-pyydetty laatupoikkeama))
            (valita-tieto-pyydetysta-selvityksesta {:db db :fim fim :email email :urakka-id urakka-id
                                                    :sms sms :laatupoikkeama (assoc laatupoikkeama :id id)
                                                    :selvityksen-pyytaja (str (:etunimi user)
                                                                           " "
                                                                           (:sukunimi user))}))

          (hae-laatupoikkeaman-tiedot db user urakka-id id))))))

(defn hae-sanktiotyypit
  "Palauttaa kaikki sanktiotyypit, hyvin harvoin muuttuvaa dataa."
  [db user]
  (oikeudet/ei-oikeustarkistusta!)
  (into []
    (sanktiot/hae-sanktiotyypit db)))

(defn hae-urakan-sanktio-konfiguraatio
  [db user tiedot]
  (sanktio-konfiguraatio/hae-urakan-sanktio-konfiguraatio db user tiedot))

(defn hae-sanktio-profiilit-admin
  [db user]
  (sanktio-konfiguraatio/hae-sanktio-profiilit-admin db user))

(defn hae-sanktio-profiilin-detalji-admin
  [db user tiedot]
  (sanktio-konfiguraatio/hae-sanktio-profiilin-detalji-admin db user tiedot))

(defn hae-bonus-profiilit-admin
  [db user]
  (bonus-konfiguraatio/hae-bonus-profiilit-admin db user))

(defn hae-bonus-profiilin-detalji-admin
  [db user tiedot]
  (bonus-konfiguraatio/hae-bonus-profiilin-detalji-admin db user tiedot))

(defn tallenna-suorasanktio [db user sanktio laatupoikkeama urakka [hk-alkupvm hk-loppupvm ohita-lukitus?]]
  (log/debug "Tallenna suorasanktio " (:id sanktio) " laatupoikkeamaan " (:id laatupoikkeama) ", urakassa " urakka)
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-laadunseuranta-sanktiot user urakka)
  (when (id-olemassa? (:yllapitokohde laatupoikkeama))
    (yllapitokohteet-yleiset/vaadi-yllapitokohde-kuuluu-urakkaan-tai-on-suoritettavana-tiemerkintaurakassa db urakka (:yllapitokohde laatupoikkeama)))
  (let [laatupoikkeama (if (and (sanktiotyyppi-domain/perusteluton-sanktio? (:laji sanktio) (:tyyppi sanktio))
                               (contains? #{:sanktio "sanktio"} (get-in laatupoikkeama [:paatos :paatos]))
                               (nil? (get-in laatupoikkeama [:paatos :perustelu])))
                        (assoc-in laatupoikkeama [:paatos :perustelu] sanktiotyyppi-domain/laskettavan-sanktion-oletusperustelu)
                        laatupoikkeama)
        olemassa-oleva-sanktio (when (id-olemassa? (:id sanktio))
                                 (first (sanktiot/hae-suorasanktion-tiedot db {:id (:id sanktio)})))
        laatupoikkeaman-sanktion-muokkaus? (boolean (and olemassa-oleva-sanktio
                                                      (not (:suorasanktio olemassa-oleva-sanktio))))]
    (when laatupoikkeaman-sanktion-muokkaus?
      ;; Varmistetaan että muokattava sanktio kuuluu annettuun urakkaan. Varsinainen muokkausoikeus
      ;; tulee kirjoitusoikeudesta (W), joka on jo vaadittu ylhäällä.
      (laatupoikkeamat-q/vaadi-sanktio-kuuluu-urakkaan db urakka (:id sanktio)))
    (jdbc/with-db-transaction [c db]
      ;; poistetaan laatupoikkeama vain jos kyseessä on suorasanktio,
      ;; koska laatupoikkeamalla voi olla 0...n sanktiota
      (let [poista-laatupoikkeama? (boolean (and (:suorasanktio sanktio) (:poistettu sanktio)))
            sanktio (varmista-sanktion-tiedot laatupoikkeama sanktio)
        ;; Vanhoilla urakoilla käsittelytapa valitaan sanktiolomakkeella.
        ;; Päätöksen tallennus käyttää laatupoikkeaman päätöstä, joten pidä arvot samoina.
            laatupoikkeama (if (:kasittelytapa sanktio)
                             (assoc-in laatupoikkeama [:paatos :kasittelytapa] (:kasittelytapa sanktio))
                             laatupoikkeama)
            ;; Laatupoikkeaman kautta tehtyä sanktiota muokattaessa säilytetään laatupoikkeaman ne
            ;; kentät, joita sanktiolomake ei näytä eikä käsittele oikein (tekijä, selvityspyyntö sekä
            ;; poikkeamaraportti-lippu). Näin muokkaus ei tyhjennä niitä. Suorasanktioille ja uusille
            ;; sanktioille tekijäksi asetetaan "tilaaja" kuten aiemminkin.
            tallennettava-laatupoikkeama (if laatupoikkeaman-sanktion-muokkaus?
                                           (let [sailytettavat (first (laatupoikkeamat-q/hae-laatupoikkeaman-tallennuksen-perustiedot
                                                                        c {:id (:id laatupoikkeama)}))]
                                             (assoc laatupoikkeama
                                               :tekija (:tekija sailytettavat)
                                               :selvitys-pyydetty (:selvitys_pyydetty sailytettavat)
                                               :sisaltaa-poikkeamaraportin? (get sailytettavat (keyword "sisaltaa-poikkeamaraportin?"))
                                               :poistettu poista-laatupoikkeama?))
                                           (assoc laatupoikkeama
                                             :tekija "tilaaja"
                                             :poistettu poista-laatupoikkeama?))
            id (laatupoikkeamat-q/luo-tai-paivita-laatupoikkeama c user tallennettava-laatupoikkeama)
            {:keys [kasittelyaika paatos perustelu kasittelytapa muukasittelytapa]} (:paatos laatupoikkeama)
            _ (laatupoikkeamat-q/kirjaa-laatupoikkeaman-paatos! c
                (konv/sql-timestamp kasittelyaika)
                (if (keyword? paatos) (name paatos) paatos) perustelu
                (if (keyword? kasittelytapa) (name kasittelytapa) kasittelytapa) muukasittelytapa
                (:id user)
                id)
            sanktio-id (tallenna-laatupoikkeaman-sanktio
                         c user sanktio id urakka kasittelyaika
                         {:paivamaara hk-alkupvm
                          :soveltuvuuskonteksti :urakka
                          :ohita-lukitus? ohita-lukitus?})
            _ (tallenna-laatupoikkeaman-liitteet c laatupoikkeama id)]
        sanktio-id))))

(defn poista-sanktio
  "Merkitsee suorasanktion ja siihen liittyvän laatupoikkeaman poistetuksi. Palauttaa sanktion ID:n.

  Laatupoikkeaman kautta määrätty (ei-suora)sanktio poistetaan poista-laatupoikkeaman-sanktio
  -funktiolla, jolloin laatupoikkeamaa ei poisteta vaan sen päätös perutaan.
  Valinnaisella ohitusparametrilla voidaan ohittaa hoitovuoden lukitus esimerkiksi lupauspäätöstä peruttaessa."
  ([db user tiedot]
   (poista-sanktio db user tiedot false))
  ([db user {sanktio-id :id urakka-id :urakka-id} ohita-lukitus?]
   (assert (integer? sanktio-id) "Parametria 'sanktio-id' ei ole määritelty")
   (assert (integer? urakka-id) "Parametria 'urakka-id' ei ole määritelty")
   (log/debug "Merkitse suorasanktio " sanktio-id " ja siihen liittyvä laatupoikkeama poistetuksi urakassa " urakka-id)

   (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-laadunseuranta-sanktiot user urakka-id)

   (let [sanktio (first (sanktiot/hae-suorasanktion-tiedot db {:id sanktio-id}))]
     (when-not ohita-lukitus?
       (tarkista-sanktion-lukitus
         db urakka-id (first (urakat/hae-urakka db urakka-id)) sanktio
         (or (:perintapvm sanktio) (:maarattypvm sanktio))))
     (laatupoikkeamat-q/poista-sanktio-tietokannasta db user urakka-id sanktio))))

(defn hae-lukitustiedot [db user tiedot]
  (oikeudet/vaadi-lukuoikeus oikeudet/urakat-laadunseuranta-sanktiot user (:urakka-id tiedot))
  (let [urakan-tiedot (first (urakat/hae-urakka db {:id (:urakka-id tiedot)}))
        urakan-alkuvuosi (-> urakan-tiedot :alkupvm pvm/vuosi)
        urakan-loppuvuosi (-> urakan-tiedot :loppupvm pvm/vuosi)
        viimeinen-hoitovuosi (if (>= (pvm/kuukausi (:loppupvm urakan-tiedot)) 10)
                               urakan-loppuvuosi
                               (dec urakan-loppuvuosi))]
    (mapv (fn [vuosi]
            {:vuosi vuosi
             :arvonvahennys-lukittu? (not (valikatselmus-lukitus/ominaisuuden-muokkaus-sallittu? db (:urakka-id tiedot) vuosi :arvonvahennys))
             :sanktio-lukittu? (not (valikatselmus-lukitus/ominaisuuden-muokkaus-sallittu? db (:urakka-id tiedot) vuosi :sanktio))})
      (range urakan-alkuvuosi (inc viimeinen-hoitovuosi)))))

(defrecord Laadunseuranta []
  component/Lifecycle
  (start [{:keys [http-palvelin db fim sms api-sahkoposti pdf-vienti excel-vienti] :as this}]

    (julkaise-palvelut
      http-palvelin

      :hae-urakan-laatupoikkeamat
      (fn [user tiedot]
        (hae-urakan-laatupoikkeamat db user tiedot))

      :tallenna-laatupoikkeama
      (fn [user laatupoikkeama]
        (tallenna-laatupoikkeama
          {:db db :user user :fim fim
           :email api-sahkoposti
           :sms sms :laatupoikkeama laatupoikkeama}))

      :tallenna-suorasanktio
      (fn [user tiedot]
        (tallenna-suorasanktio db user (:sanktio tiedot) (:laatupoikkeama tiedot)
          (get-in tiedot [:laatupoikkeama :urakka])
          (:hoitokausi tiedot)))

      :poista-sanktio
      (fn [user tiedot]
        (poista-sanktio db user tiedot))

      :hae-laatupoikkeaman-tiedot
      (fn [user {:keys [urakka-id laatupoikkeama-id]}]
        (hae-laatupoikkeaman-tiedot db user urakka-id laatupoikkeama-id))

      :hae-urakan-sanktiot-ja-bonukset
      (fn [user tiedot]
        (hae-urakan-sanktiot-ja-bonukset db user tiedot))

      :hae-sanktiotyypit
      (fn [user]
        (hae-sanktiotyypit db user))

      :hae-urakan-sanktio-konfiguraatio
      (fn [user tiedot]
        (sanktio-konfiguraatio/hae-urakan-sanktio-konfiguraatio db user tiedot))

      :hae-urakan-bonus-konfiguraatio
      (fn [user tiedot]
        (bonus-konfiguraatio/hae-urakan-bonus-konfiguraatio db user tiedot))

      :hae-sanktio-profiilit-admin
      (fn [user _]
        (sanktio-konfiguraatio/hae-sanktio-profiilit-admin db user))

      :hae-sanktio-profiilin-detalji-admin
      (fn [user tiedot]
        (sanktio-konfiguraatio/hae-sanktio-profiilin-detalji-admin db user tiedot))

      :hae-bonus-profiilit-admin
      (fn [user _]
        (bonus-konfiguraatio/hae-bonus-profiilit-admin db user))

      :hae-bonus-profiilin-detalji-admin
      (fn [user tiedot]
        (bonus-konfiguraatio/hae-bonus-profiilin-detalji-admin db user tiedot))

      :hae-urakan-laatupoikkeama-liitteet
      (fn [user {:keys [urakka-id alkupvm loppupvm]}]
        (hae-urakan-laatupoikkeama-liitteet db user urakka-id alkupvm loppupvm))

      :hae-sanktion-liitteet
      (fn [user {:keys [urakka-id laatupoikkeama-id]}]
        (hae-sanktion-liitteet db user urakka-id laatupoikkeama-id))

      :hae-bonuksen-liitteet
      (fn [user {:keys [urakka-id bonus-id]}]
        (hae-bonuksen-liitteet db user urakka-id bonus-id))

      :hae-sanktioiden-lukitustiedot
      (fn [user tiedot]
        (hae-lukitustiedot db user tiedot)))

    (when pdf-vienti
      (pdf-vienti/rekisteroi-pdf-kasittelija! pdf-vienti :bonukset-ja-sanktiot (partial #'bonukset-ja-sanktiot-pdf db)))
    (when excel-vienti
      (excel-vienti/rekisteroi-excel-kasittelija! excel-vienti :bonukset-ja-sanktiot (partial #'bonukset-ja-sanktiot-excel db)))
    this)

  (stop [{:keys [http-palvelin] :as this}]
    (poista-palvelut http-palvelin
      :hae-urakan-laatupoikkeamat
      :tallenna-laatupoikkeama
      :hae-laatupoikkeaman-tiedot
      :hae-urakan-sanktiot-ja-bonukset
      :hae-sanktiotyypit
      :hae-urakan-sanktio-konfiguraatio
      :hae-urakan-bonus-konfiguraatio
      :hae-sanktio-profiilit-admin
      :hae-sanktio-profiilin-detalji-admin
      :hae-bonus-profiilit-admin
      :hae-bonus-profiilin-detalji-admin
      :tallenna-suorasanktio
      :poista-sanktio
      :hae-urakan-laatupoikkeama-liitteet
      :hae-sanktion-liitteet
      :hae-bonuksen-liitteet
      :hae-sanktioiden-lukitustiedot)
    this))
