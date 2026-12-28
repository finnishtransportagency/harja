(ns harja.palvelin.palvelut.urakkatilanne.kojelauta
  (:require [clojure.set :as set]
            [clojure.spec.alpha :as s]
            [com.stuartsierra.component :as component]

            [harja.geo :as geo]
            [harja.domain.tieturvallisuuspeitto :as peitto-domain]
            [harja.domain.tieturvallisuuspeiton-kojelauta :as peiton-kojelauta]
            [harja.domain.urakkatilanne :as urakkatilanne]
            [harja.kyselyt.kojelauta :as q]
            [harja.kyselyt.konversio :as konv]
            [harja.kyselyt.paatos-kyselyt :as paatos-kyselyt]
            [harja.kyselyt.tieturvallisuuspeitto-kyselyt :as tieturvallisuuspeitto-q]
            [harja.domain.oikeudet :as oikeudet]
            [harja.palvelin.palvelut.valikatselmus.valikatselmukset :as v]
            [harja.palvelin.palvelut.budjettisuunnittelu :as budjettisuunnittelu]
            [harja.palvelin.komponentit.http-palvelin :refer [julkaise-palvelu poista-palvelut]]))

(defn- varmista-mittaririvit [rivit]
  (when-let [virheellinen-rivi
             (first (remove #(s/valid? ::urakkatilanne/mittaririvi %) rivit))]
    (throw (ex-info "Kojelaudan mittaririvi ei vastaa odotettua muotoa"
             {:selitys (s/explain-data ::urakkatilanne/mittaririvi virheellinen-rivi)})))
  (urakkatilanne/varmista-mittaririvien-liiketoimintasaannot rivit)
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
                :evk_idt evk-idt
                :peittolaskennan_kayttoonottopaiva peitto-domain/+peittolaskennan-kayttoonottopaiva+}

        urakat (cond
                 ;; tässä kohti hoito = MHU, vanhoja alueurakoita ei tueta
                 (= urakkatyyppi :hoito)
                 (let [haetut-urakat (q/hae-hoidon-urakat-kojelautaan db params)
                       _ (varmista-mittaririvit haetut-urakat)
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
  (let [rivit (tieturvallisuuspeitto-q/hae-tieturvallisuuspeiton-erittely
                db
                {:hoitokauden_alkuvuosi hoitokauden-alkuvuosi
                 :urakat_annettu (boolean (seq urakka-idt))
                 :urakka_idt urakka-idt
                 :evkt_annettu (boolean (seq evk-idt))
                 :evk_idt evk-idt})]
    (when-let [virheellinen-rivi (first (remove #(s/valid? ::peiton-kojelauta/erittelyrivi %) rivit))]
      (throw (ex-info "Tieturvallisuuspeiton erittelyrivi ei vastaa odotettua muotoa"
               {:selitys (s/explain-data ::peiton-kojelauta/erittelyrivi virheellinen-rivi)})))
    rivit))

(defn- varmista-peittokartta-jakso [jakso]
  (doseq [kentta [:vaadittu-pituus :tarkka-pituus :toleroitu-pituus]
          :let [arvo (get jakso kentta)]]
    (when-not (s/valid? ::peiton-kojelauta/ei-negatiivinen-pituus arvo)
      (throw (ex-info "Tieturvallisuuspeiton peittokartan pituus ei ole kelvollinen"
               {:kentta kentta
                :odotettu :ei-negatiivinen-luku
                :tyyppi (type arvo)}))))
  (when-not (s/valid? ::peiton-kojelauta/peittokartta-jakso-rivi jakso)
    (throw (ex-info "Tieturvallisuuspeiton peittokartan jakso ei vastaa odotettua muotoa"
             {:selitys (s/explain-data ::peiton-kojelauta/peittokartta-jakso-rivi jakso)})))
  jakso)

(defn- varmista-peittokartta-laskenta [laskenta]
  (when-not (s/valid? ::peiton-kojelauta/peittokartta-laskenta laskenta)
    (throw (ex-info "Tieturvallisuuspeiton peittokartan laskenta ei vastaa odotettua muotoa"
             {:selitys (s/explain-data ::peiton-kojelauta/peittokartta-laskenta laskenta)})))
  laskenta)

(defn- peittoprosentti [pituus vaadittu-pituus]
  (when (pos? vaadittu-pituus)
    (/ (* 100.0 pituus) vaadittu-pituus)))

(defn- tallennettu-kooste [jakso]
  (-> jakso
    (select-keys [:vaadittu-pituus :tarkka-pituus :toleroitu-pituus
                  :tarkka-pois-suljettu-pituus :toleroitu-pois-suljettu-pituus
                  :tarkastuksia :api-tarkastuksia :ui-tarkastuksia
                  :puutteellisia-tarkastuksia :laskennan-tila :verkko-luotu
                  :laskettu])
    (assoc
      :tarkka-prosentti (peittoprosentti
                          (:tarkka-pituus jakso)
                          (:vaadittu-pituus jakso))
      :toleroitu-prosentti (peittoprosentti
                             (:toleroitu-pituus jakso)
                             (:vaadittu-pituus jakso)))))

(defn- uudelleen-laskettu-kooste [laskenta]
  (let [vaadittu-pituus (:vaadittu_pituus laskenta)
        tarkka-pituus (:tarkka_pituus laskenta)
        toleroitu-pituus (:toleroitu_pituus laskenta)]
    {:vaadittu-pituus vaadittu-pituus
     :tarkka-pituus tarkka-pituus
     :toleroitu-pituus toleroitu-pituus
     :tarkka-prosentti (peittoprosentti tarkka-pituus vaadittu-pituus)
     :toleroitu-prosentti (peittoprosentti toleroitu-pituus vaadittu-pituus)
     :tarkka-pois-suljettu-pituus (:tarkka_pois_suljettu_pituus laskenta)
     :toleroitu-pois-suljettu-pituus (:toleroitu_pois_suljettu_pituus laskenta)
     :tarkastuksia (:tarkastuksia laskenta)
     :api-tarkastuksia (:api_tarkastuksia laskenta)
     :ui-tarkastuksia (:ui_tarkastuksia laskenta)
     :puutteellisia-tarkastuksia (:puutteellisia_tarkastuksia laskenta)
     :laskennan-tila (:laskennan_tila laskenta)
     :verkko-luotu (:verkko_luotu laskenta)}))

(def +peittokarttatasot+
  [{:tunniste :vaadittu-verkko
    :geometria :vaadittu_verkko_geometria
    :pituus :vaadittu_pituus
    :lahde "Tieturvallisuusverkko"}
   {:tunniste :tarkastusreitit
    :geometria :tarkastusreitit_geometria
    :pituus :tarkastusreitit_pituus
    :lahde "Tieturvallisuustarkastukset"}
   {:tunniste :tarkka-peitto
    :geometria :tarkka_peitto_geometria
    :pituus :tarkka_pituus
    :lahde "Tarkka peitto, 1 metri"}
   {:tunniste :toleroitu-peitto
    :geometria :toleroitu_peitto_geometria
    :pituus :toleroitu_pituus
    :lahde "Toleranssipeitto, 100 metriä"}
   {:tunniste :vain-toleranssipeitto
    :geometria :vain_toleranssipeitto_geometria
    :pituus :vain_toleranssipeitto_pituus
    :lahde "Peitetty toleranssilla, ei 1 metrin sisällä"}
   {:tunniste :kattamaton-verkko
    :geometria :kattamaton_verkko_geometria
    :pituus :kattamaton_verkko_pituus
    :lahde "Vaadittu verkko ilman toleranssipeittoa"}
   {:tunniste :pois-suljettu-verkko
    :geometria :pois_suljettu_verkko_geometria
    :pituus :pois_suljettu_verkko_pituus
    :lahde "20 000-sarjan pois suljettu verkko"}])

(defn- muodosta-peittokarttatasot [laskenta]
  (mapv
    (fn [{:keys [tunniste geometria pituus lahde]}]
      {:tunniste tunniste
       :geometria (geo/pg->clj (get laskenta geometria))
       :pituus (get laskenta pituus)
       :lahde lahde
       :srid (:geometrioiden_srid laskenta)})
    +peittokarttatasot+))

(defn- varmista-peittokartan-vastaus [vastaus]
  (when-not (s/valid? ::peiton-kojelauta/peittokartta-vastaus vastaus)
    (throw (ex-info "Tieturvallisuuspeiton peittokartan vastaus ei vastaa odotettua muotoa"
             {:selitys (s/explain-data ::peiton-kojelauta/peittokartta-vastaus vastaus)})))
  vastaus)

(def ^:private +vertailtavat-kentat+
  "Sisältö, jonka muuttuminen tarkoittaa, että tallennettu peitto on vanhentunut.
   Verkon tuontiaika (:verkko-luotu) ei kuulu tähän: verkon uudelleentuonti päivittää sen
   kaikille riveille, vaikka geometria ja pituudet pysyisivät samoina. Aito verkkomuutos
   näkyy jo pituuksissa. Aikaleima näytetään vain erittelyssä."
  [:vaadittu-pituus :tarkka-pituus :toleroitu-pituus
   :tarkka-pois-suljettu-pituus :toleroitu-pois-suljettu-pituus
   :tarkastuksia :api-tarkastuksia :ui-tarkastuksia
   :puutteellisia-tarkastuksia :laskennan-tila])

(defn- normalisoi-vertailuun
  "Tekee vertailukopiosta sietävän: pituudet kuuden desimaalin metritarkkuuteen.
   Nil säilyy nilinä eikä vastaa nollaa. Muut kentät palautetaan sellaisenaan.
   Käytetään vain :poikkeaa?-vertailussa."
  [kooste]
  (into {}
    (map (fn [[avain arvo]]
           [avain
            (cond
              (contains? #{:vaadittu-pituus :tarkka-pituus :toleroitu-pituus
                           :tarkka-pois-suljettu-pituus :toleroitu-pois-suljettu-pituus}
                avain)
              (when (some? arvo)
                (.setScale (bigdec arvo) 6 java.math.RoundingMode/HALF_UP))

              :else arvo)]))
    kooste))

(defn hae-tieturvallisuuspeiton-karttatiedot
  [db kayttaja tiedot]
  (oikeudet/vaadi-lukuoikeus oikeudet/urakkatilanne kayttaja)
  (when-not (s/valid? ::peiton-kojelauta/peittokartta-haku tiedot)
    (throw (ex-info "Tieturvallisuuspeiton karttatietohaku ei vastaa odotettua muotoa"
             {:selitys (s/explain-data ::peiton-kojelauta/peittokartta-haku tiedot)})))
  (let [{:keys [urakka-id jakso-alku]} tiedot
        tallennettu-jakso
        (first (tieturvallisuuspeitto-q/hae-peittokartan-jakso
                 db {:urakka_id urakka-id
                     :jakso_alku jakso-alku}))]
    (when-not tallennettu-jakso
      (throw (ex-info "Tieturvallisuuspeiton peittokartan jakso puuttuu"
               {:urakka-id urakka-id
                :jakso-alku jakso-alku})))
    (varmista-peittokartta-jakso tallennettu-jakso)
    (let [nykyinen-laskenta
          (varmista-peittokartta-laskenta
            (first (tieturvallisuuspeitto-q/laske-urakan-tieturvallisuuspeitto
                     db {:urakka_id urakka-id
                         :jakso_alku (:jakso-alku tallennettu-jakso)
                         :jakso_loppu (:jakso-loppu tallennettu-jakso)
                         :karttageometriat true})))
          tallennettu (tallennettu-kooste tallennettu-jakso)
          uudelleen-laskettu (uudelleen-laskettu-kooste nykyinen-laskenta)
          srid (:geometrioiden_srid nykyinen-laskenta)]
      (when-not (pos-int? srid)
        (throw (ex-info "Tieturvallisuuspeiton karttatietojen SRID puuttuu"
                 {:urakka-id urakka-id
                  :jakso-alku jakso-alku})))
      (varmista-peittokartan-vastaus
        {:urakka {:urakka-id (:urakka-id tallennettu-jakso)
                  :urakka-nimi (:urakka-nimi tallennettu-jakso)
                  :evk-id (:evk-id tallennettu-jakso)
                  :evk-nimi (:evk-nimi tallennettu-jakso)}
         :jakso {:jakso-alku (:jakso-alku tallennettu-jakso)
                 :jakso-loppu (:jakso-loppu tallennettu-jakso)}
         :laskentaversio (:laskentaversio tallennettu-jakso)
         :tallennettu tallennettu
         :uudelleen-laskettu uudelleen-laskettu
         :tasot (muodosta-peittokarttatasot nykyinen-laskenta)
         :srid srid
         :poikkeaa? (not=
                      (normalisoi-vertailuun
                        (select-keys tallennettu +vertailtavat-kentat+))
                      (normalisoi-vertailuun
                        (select-keys uudelleen-laskettu +vertailtavat-kentat+)))}))))


(defrecord KojelautaHallinta []
  component/Lifecycle
  (start [{http-palvelin :http-palvelin db :db-replica :as this}]
    (julkaise-palvelu http-palvelin :hae-urakat-kojelautaan
      (fn [kayttaja hakuehdot]
        (hae-urakat-kojelautaan db kayttaja hakuehdot)))
    (julkaise-palvelu http-palvelin :hae-tieturvallisuuspeiton-erittely
      (fn [kayttaja hakuehdot]
        (hae-tieturvallisuuspeiton-erittely db kayttaja hakuehdot)))
    (julkaise-palvelu http-palvelin :hae-tieturvallisuuspeiton-karttatiedot
      (fn [kayttaja hakuehdot]
        (hae-tieturvallisuuspeiton-karttatiedot db kayttaja hakuehdot)))
    this)

  (stop [{:keys [http-palvelin] :as this}]
    (poista-palvelut
      http-palvelin
      :hae-urakat-kojelautaan
      :hae-tieturvallisuuspeiton-erittely
      :hae-tieturvallisuuspeiton-karttatiedot)
    this))
