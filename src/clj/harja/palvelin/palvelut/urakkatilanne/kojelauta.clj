(ns harja.palvelin.palvelut.urakkatilanne.kojelauta
  (:require [clojure.set :as set]
            [clojure.spec.alpha :as s]
            [com.stuartsierra.component :as component]

            [harja.kyselyt.kojelauta :as q]
            [harja.kyselyt.konversio :as konv]
            [harja.kyselyt.paatos-kyselyt :as paatos-kyselyt]
            [harja.kyselyt.tieturvallisuuspeitto :as tieturvallisuuspeitto-q]
            [harja.domain.oikeudet :as oikeudet]
            [harja.palvelin.palvelut.valikatselmus.valikatselmukset :as v]
            [harja.palvelin.palvelut.budjettisuunnittelu :as budjettisuunnittelu]
            [harja.palvelin.komponentit.http-palvelin :refer [julkaise-palvelu poista-palvelut]]))

(s/def ::pituus (s/nilable number?))
(s/def ::prosentti (s/nilable number?))
(s/def ::urakka-id pos-int?)
(s/def ::evk-id pos-int?)
(s/def ::urakka-nimi string?)
(s/def ::evk-nimi string?)
(s/def ::jakso-alku inst?)
(s/def ::jakso-loppu inst?)
(s/def ::vaadittu-pituus ::pituus)
(s/def ::tarkka-pituus ::pituus)
(s/def ::toleroitu-pituus ::pituus)
(s/def ::tarkka-prosentti ::prosentti)
(s/def ::toleroitu-prosentti ::prosentti)
(s/def ::pois-suljettu-tarkka-pituus ::pituus)
(s/def ::pois-suljettu-toleroitu-pituus ::pituus)
(s/def ::tarkastuksia nat-int?)
(s/def ::api-tarkastuksia nat-int?)
(s/def ::ui-tarkastuksia nat-int?)
(s/def ::puutteellisia-tarkastuksia nat-int?)
(s/def ::laskennan-tila
  #{"valmis" "puutteellinen" "ei-vaadittua-verkkoa" "ei-tarkastuksia"})
(s/def ::laskentaversio pos-int?)
(s/def ::verkko-luotu (s/nilable inst?))
(s/def ::laskettu inst?)
(s/def ::erittelyrivi
  (s/keys :req-un [::urakka-id ::evk-id ::urakka-nimi ::evk-nimi
                   ::jakso-alku ::jakso-loppu ::vaadittu-pituus
                   ::tarkka-pituus ::toleroitu-pituus ::tarkka-prosentti
                   ::toleroitu-prosentti ::pois-suljettu-tarkka-pituus
                   ::pois-suljettu-toleroitu-pituus ::tarkastuksia
                   ::api-tarkastuksia ::ui-tarkastuksia
                   ::puutteellisia-tarkastuksia ::laskennan-tila
                   ::laskentaversio ::laskettu]
          :opt-un [::verkko-luotu]))
(s/def ::valitavoitteet_eraantyneet nat-int?)
(s/def ::valitavoitteet_toteutuneet nat-int?)
(s/def ::tieturvallisuuspeitto_vaatimus boolean?)
(s/def ::ei-negatiivinen-pituus (s/and number? #(<= 0 %)))
(s/def ::tieturvallisuuspeitto_vaadittu_pituus (s/nilable ::ei-negatiivinen-pituus))
(s/def ::tieturvallisuuspeitto_tarkka_pituus (s/nilable ::ei-negatiivinen-pituus))
(s/def ::tieturvallisuuspeitto_toleroitu_pituus (s/nilable ::ei-negatiivinen-pituus))
(s/def ::tieturvallisuuspeitto_tila
  (s/nilable #{"valmis" "puutteellinen" "ei-vaadittua-verkkoa" "ei-tarkastuksia"}))
(s/def ::tieturvallisuuspeitto_jaksoja (s/nilable nat-int?))
(s/def ::mittaririvi
  (s/keys :req-un [::valitavoitteet_eraantyneet
                   ::valitavoitteet_toteutuneet
                   ::tieturvallisuuspeitto_vaatimus
                   ::tieturvallisuuspeitto_vaadittu_pituus
                   ::tieturvallisuuspeitto_tarkka_pituus
                   ::tieturvallisuuspeitto_toleroitu_pituus
                   ::tieturvallisuuspeitto_tila
                   ::tieturvallisuuspeitto_jaksoja]))

(defn- varmista-mittaririvit! [rivit]
  (when-let [virheellinen-rivi
             (first (remove #(s/valid? ::mittaririvi %) rivit))]
    (throw (ex-info "Kojelaudan mittaririvi ei vastaa odotettua muotoa"
                    {:selitys (s/explain-data ::mittaririvi virheellinen-rivi)})))
  (doseq [{:keys [valitavoitteet_eraantyneet
                  valitavoitteet_toteutuneet
                  tieturvallisuuspeitto_vaadittu_pituus
                  tieturvallisuuspeitto_tarkka_pituus
                  tieturvallisuuspeitto_toleroitu_pituus
                  tieturvallisuuspeitto_tila
                  tieturvallisuuspeitto_jaksoja] :as rivi}
          rivit]
    (when (> valitavoitteet_toteutuneet valitavoitteet_eraantyneet)
      (throw (ex-info "Kojelaudan välitavoitemäärät ovat epäloogiset"
                      {:eraantyneet valitavoitteet_eraantyneet
                       :toteutuneet valitavoitteet_toteutuneet
                       :urakka (:id rivi)})))
    (when (not= (some? tieturvallisuuspeitto_vaadittu_pituus)
                (some? tieturvallisuuspeitto_tarkka_pituus)
                (some? tieturvallisuuspeitto_toleroitu_pituus)
                (some? tieturvallisuuspeitto_tila)
                (some? tieturvallisuuspeitto_jaksoja))
      (throw (ex-info "Kojelaudan tieturvallisuuspeiton pituusjoukko on puutteellinen"
                      {:rivi rivi})))
    (when (and tieturvallisuuspeitto_jaksoja
               (zero? tieturvallisuuspeitto_jaksoja))
      (throw (ex-info "Kojelaudan tieturvallisuuspeiton jaksolukumäärä on virheellinen"
                      {:jaksoja tieturvallisuuspeitto_jaksoja
                       :urakka (:id rivi)})))
    (when (and tieturvallisuuspeitto_vaadittu_pituus
               (or (> tieturvallisuuspeitto_tarkka_pituus
                      tieturvallisuuspeitto_vaadittu_pituus)
                   (> tieturvallisuuspeitto_toleroitu_pituus
                      tieturvallisuuspeitto_vaadittu_pituus)
                   (> tieturvallisuuspeitto_tarkka_pituus
                      tieturvallisuuspeitto_toleroitu_pituus)))
      (throw (ex-info "Kojelaudan tieturvallisuuspeiton invariantti rikkoutui"
                      {:rivi rivi}))))
  rivit)

(defn- liita-indeksikertoimet
  "Liitetään urakka- ja hoitovuosikohtaiseen riviin ko. vuoden indeksikerroin, jos saatavilla.
  Tätä tietoa voidaan hyödyntää kojelautanäkymässä päättelemään, onko kustannussuunnitelmien vahvistaminen pahasti myöhässä,
  vai esimerkiksi indeksitietojen puuttumisen vuoksi ei vielä edes mahdollista."
  [indeksikertoimet {:keys [hoitokauden_alkuvuosi id] :as rivi}]
  (let [urakan-indeksikertoimet (get indeksikertoimet id)
        urakan-vuoden-indeksikerroin (:indeksikerroin
                                       (first
                                         (filter
                                           #(= hoitokauden_alkuvuosi (:vuosi %))
                                           urakan-indeksikertoimet)))]
    (assoc rivi :indeksikerroin urakan-vuoden-indeksikerroin)))


(defn hae-kaikki-mahdolliset-ja-tehdyt-paatokset-urakkatilanteeseen
  "Palauttaa urakkatilanteeseen liittyvät mahdolliset ja kaikki tehdyt päätökset."
  [db kayttaja {:keys [urakkaid kuluva-hoitovuosi] :as tiedot}]
  ;; Urakkatilanteen päätösten hakeminen edellyttää yleistä urakkatilanteen oikeutta.
  (oikeudet/vaadi-lukuoikeus oikeudet/urakkatilanne kayttaja)
  (let [mahdolliset-paatokset (v/hae-urakan-mahdolliset-paatokset db kayttaja tiedot)
        tietokanta-paatokset (paatos-kyselyt/hae-paatokset db mahdolliset-paatokset urakkaid kuluva-hoitovuosi)]
    {:mahdolliset-paatokset mahdolliset-paatokset
     :tietokanta-paatokset tietokanta-paatokset}))

(defn hae-urakat-kojelautaan
  [db kayttaja {:keys [urakkatyyppi hoitokauden-alkuvuosi urakka-idt evk-idt]}]
  (oikeudet/vaadi-lukuoikeus oikeudet/urakkatilanne kayttaja)
  (let [params {:hoitokauden_alkuvuosi hoitokauden-alkuvuosi
                :urakat_annettu (boolean (seq urakka-idt))
                :urakka_idt urakka-idt
                :evkt_annettu (boolean (seq evk-idt))
                :evk_idt evk-idt}

        urakat (cond
                 ;; tässä kohti hoito = MHU, vanhoja alueurakoita ei tueta
                 (= urakkatyyppi :hoito)
                 (let [haetut-urakat (q/hae-hoidon-urakat-kojelautaan db params)
                       _ (varmista-mittaririvit! haetut-urakat)
                       indeksikertoimet (budjettisuunnittelu/hae-urakoiden-indeksikertoimet
                                          db kayttaja (map :id haetut-urakat))]
                   (mapv (fn [rivi]
                           (-> (liita-indeksikertoimet indeksikertoimet rivi)
                             (update :ks_tila konv/jsonb->clojuremap)))
                     haetut-urakat))

                 (= urakkatyyppi :paallystys)
                 (mapv (fn [rivi]
                         (-> rivi
                           (update :virheelliset_kohteet
                             (fn [kohteet]
                               (mapv
                                 #(konv/pgobject->map %
                                    :id :long
                                    :kohdenumero :string
                                    :tunnus :string
                                    :kohdenimi :string
                                    :lahetysvirhe :string)
                                 (konv/pgarray->vector kohteet))))))
                   (q/hae-paallystysurakat-kojelautaan db (set/rename-keys params {:hoitokauden_alkuvuosi :vuosi}))))

        ;; Lisätään vielä välikatselmuksen päätöksien määrä
        urakat (if (= urakkatyyppi :hoito)
                 (mapv
                   (fn [urakka]
                     (let [paatokset
                           (hae-kaikki-mahdolliset-ja-tehdyt-paatokset-urakkatilanteeseen
                             db kayttaja
                             {:urakkaid (:id urakka)
                              :kuluva-hoitovuosi hoitokauden-alkuvuosi})]

                       (assoc urakka
                         :tehdyt-paatokset-count
                         (count (:tietokanta-paatokset paatokset))

                         :mahdolliset-paatokset-count
                         (count (:mahdolliset-paatokset paatokset)))))
                   urakat)
                 ;; Ylläpitourakoille ei haeta välikatselmuksen päätöksiä
                 urakat)]
    urakat))

(defn hae-tieturvallisuuspeiton-erittely
  [db kayttaja {:keys [hoitokauden-alkuvuosi urakka-idt evk-idt]}]
  (oikeudet/vaadi-lukuoikeus oikeudet/urakkatilanne kayttaja)
  (when-not (integer? hoitokauden-alkuvuosi)
    (throw (ex-info "Hoitokauden alkuvuosi puuttuu tai on virheellinen"
                    {:hoitokauden-alkuvuosi hoitokauden-alkuvuosi})))
  (let [rivit (tieturvallisuuspeitto-q/hae-erittely
                db
                {:hoitokauden_alkuvuosi hoitokauden-alkuvuosi
                 :urakat_annettu (boolean (seq urakka-idt))
                 :urakka_idt urakka-idt
                 :evkt_annettu (boolean (seq evk-idt))
                 :evk_idt evk-idt})]
    (when-let [virheellinen-rivi (first (remove #(s/valid? ::erittelyrivi %) rivit))]
      (throw (ex-info "Tieturvallisuuspeiton erittelyrivi ei vastaa odotettua muotoa"
                      {:selitys (s/explain-data ::erittelyrivi virheellinen-rivi)})))
    rivit))


(defrecord KojelautaHallinta []
  component/Lifecycle
  (start [{http-palvelin :http-palvelin db :db-replica :as this}]
    (julkaise-palvelu http-palvelin :hae-urakat-kojelautaan
      (fn [kayttaja hakuehdot]
        (hae-urakat-kojelautaan db kayttaja hakuehdot)))
    (julkaise-palvelu http-palvelin :hae-tieturvallisuuspeiton-erittely
      (fn [kayttaja hakuehdot]
        (hae-tieturvallisuuspeiton-erittely db kayttaja hakuehdot)))
    this)

  (stop [{:keys [http-palvelin] :as this}]
    (poista-palvelut
      http-palvelin
      :hae-urakat-kojelautaan
      :hae-tieturvallisuuspeiton-erittely)
    this))
