(ns harja.palvelin.palvelut.urakkatilanne.kojelauta
  (:require [clojure.set :as set]
            [clojure.spec.alpha :as s]
            [com.stuartsierra.component :as component]

            [harja.geo :as geo]
            [harja.domain.tieturvallisuuspeitto :as peitto-domain]
            [harja.kyselyt.kojelauta :as q]
            [harja.kyselyt.konversio :as konv]
            [harja.kyselyt.paatos-kyselyt :as paatos-kyselyt]
            [harja.kyselyt.tieturvallisuuspeitto-kyselyt :as tieturvallisuuspeitto-q]
            [harja.domain.oikeudet :as oikeudet]
            [harja.palvelin.palvelut.valikatselmus.valikatselmukset :as v]
            [harja.palvelin.palvelut.budjettisuunnittelu :as budjettisuunnittelu]
            [harja.palvelin.komponentit.http-palvelin :refer [julkaise-palvelu poista-palvelut]]))

(s/def ::pituus (s/nilable number?))
(s/def ::prosentti (s/nilable number?))
(s/def ::ei-negatiivinen-pituus (s/and number? #(<= 0 %)))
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
(s/def ::edellinen-verkko-luotu (s/nilable inst?))
(s/def ::laskettu inst?)
(s/def ::peittokartta-tunniste
  #{:vaadittu-verkko :tarkastusreitit :tarkka-peitto
    :toleroitu-peitto :vain-toleranssipeitto :kattamaton-verkko
    :pois-suljettu-verkko})
(s/def ::peittokartta-geometria (s/nilable :harja.geo/geometria))
(s/def ::tunniste ::peittokartta-tunniste)
(s/def ::geometria ::peittokartta-geometria)
(s/def ::lahde string?)
(s/def ::srid #(= 3067 %))
(s/def ::peittokarttataso
  (s/keys :req-un [::tunniste ::geometria
                   ::pituus ::lahde ::srid]))
(s/def ::peittokarttatasot (s/every ::peittokarttataso :min-count 7 :max-count 7))
(s/def ::tasot ::peittokarttatasot)
(s/def ::peittokartta-haku
  (s/keys :req-un [::urakka-id ::jakso-alku]))
(s/def ::tarkka-pois-suljettu-pituus ::ei-negatiivinen-pituus)
(s/def ::toleroitu-pois-suljettu-pituus ::ei-negatiivinen-pituus)
(s/def ::peittokartta-jakso-rivi
  (s/keys :req-un [::urakka-id ::urakka-nimi ::evk-id ::evk-nimi
                   ::jakso-alku ::jakso-loppu ::vaadittu-pituus
                   ::tarkka-pituus ::toleroitu-pituus
                   ::tarkka-pois-suljettu-pituus
                   ::toleroitu-pois-suljettu-pituus
                   ::tarkastuksia ::api-tarkastuksia ::ui-tarkastuksia
                   ::puutteellisia-tarkastuksia ::laskennan-tila
                   ::laskentaversio ::verkko-luotu ::laskettu]))
(s/def ::vaadittu_pituus ::ei-negatiivinen-pituus)
(s/def ::tarkka_pituus ::ei-negatiivinen-pituus)
(s/def ::toleroitu_pituus ::ei-negatiivinen-pituus)
(s/def ::tarkka_pois_suljettu_pituus ::ei-negatiivinen-pituus)
(s/def ::toleroitu_pois_suljettu_pituus ::ei-negatiivinen-pituus)
(s/def ::tarkastusreitit_pituus ::ei-negatiivinen-pituus)
(s/def ::kattamaton_verkko_pituus ::ei-negatiivinen-pituus)
(s/def ::vain_toleranssipeitto_pituus ::ei-negatiivinen-pituus)
(s/def ::pois_suljettu_verkko_pituus ::ei-negatiivinen-pituus)
(s/def ::api_tarkastuksia nat-int?)
(s/def ::ui_tarkastuksia nat-int?)
(s/def ::puutteellisia_tarkastuksia nat-int?)
(s/def ::laskennan_tila ::laskennan-tila)
(s/def ::tarkastusten_aikasumma (s/and number? (complement neg?)))
(s/def ::verkko_luotu (s/nilable inst?))
(s/def ::geometrioiden_srid ::srid)
(s/def ::peittokartta-laskenta
  (s/keys :req-un [::vaadittu_pituus ::tarkka_pituus ::toleroitu_pituus
                   ::tarkka_pois_suljettu_pituus
                   ::toleroitu_pois_suljettu_pituus
                   ::tarkastuksia ::api_tarkastuksia ::ui_tarkastuksia
                   ::puutteellisia_tarkastuksia ::laskennan_tila
                   ::tarkastusreitit_pituus ::vain_toleranssipeitto_pituus
                   ::kattamaton_verkko_pituus
                   ::pois_suljettu_verkko_pituus ::geometrioiden_srid
                   ::tarkastusten_aikasumma ::verkko_luotu]))
(s/def ::erittelyrivi
  (s/keys :req-un [::urakka-id ::evk-id ::urakka-nimi ::evk-nimi
                   ::jakso-alku ::jakso-loppu ::vaadittu-pituus
                   ::tarkka-pituus ::toleroitu-pituus ::tarkka-prosentti
                   ::toleroitu-prosentti ::pois-suljettu-tarkka-pituus
                   ::pois-suljettu-toleroitu-pituus ::tarkastuksia
                   ::api-tarkastuksia ::ui-tarkastuksia
                   ::puutteellisia-tarkastuksia ::laskennan-tila
                   ::laskentaversio ::laskettu]
    :opt-un [::verkko-luotu ::edellinen-verkko-luotu]))
(s/def ::valitavoitteet_eraantyneet nat-int?)
(s/def ::valitavoitteet_toteutuneet nat-int?)
(s/def ::tieturvallisuuspeitto_vaatimus boolean?)
(s/def ::tieturvallisuuspeitto_vaadittu_pituus (s/nilable ::ei-negatiivinen-pituus))
(s/def ::tieturvallisuuspeitto_tarkka_pituus (s/nilable ::ei-negatiivinen-pituus))
(s/def ::tieturvallisuuspeitto_toleroitu_pituus (s/nilable ::ei-negatiivinen-pituus))
(s/def ::tieturvallisuuspeitto_tila
  (s/nilable #{"valmis" "puutteellinen" "ei-vaadittua-verkkoa" "ei-tarkastuksia"}))
(s/def ::tieturvallisuuspeitto_tyhjia_jaksoja (s/nilable nat-int?))
(s/def ::tieturvallisuuspeitto_jaksoja (s/nilable nat-int?))
(s/def ::mittaririvi
  (s/keys :req-un [::valitavoitteet_eraantyneet
                   ::valitavoitteet_toteutuneet
                   ::tieturvallisuuspeitto_vaatimus
                   ::tieturvallisuuspeitto_vaadittu_pituus
                   ::tieturvallisuuspeitto_tarkka_pituus
                   ::tieturvallisuuspeitto_toleroitu_pituus
                   ::tieturvallisuuspeitto_tila
                   ::tieturvallisuuspeitto_jaksoja]
    :opt-un [::tieturvallisuuspeitto_tyhjia_jaksoja]))
(s/def ::tarkka-prosentti ::prosentti)
(s/def ::toleroitu-prosentti ::prosentti)
(s/def ::peittokartta-kooste
  (s/keys :req-un [::vaadittu-pituus ::tarkka-pituus ::toleroitu-pituus
                   ::tarkka-prosentti ::toleroitu-prosentti
                   ::tarkka-pois-suljettu-pituus ::toleroitu-pois-suljettu-pituus
                   ::tarkastuksia ::api-tarkastuksia ::ui-tarkastuksia
                   ::puutteellisia-tarkastuksia ::laskennan-tila
                   ::verkko-luotu]
    :opt-un [::laskettu]))
(s/def ::urakka (s/keys :req-un [::urakka-id ::urakka-nimi ::evk-id ::evk-nimi]))
(s/def ::jakso (s/keys :req-un [::jakso-alku ::jakso-loppu]))
(s/def ::tallennettu ::peittokartta-kooste)
(s/def ::uudelleen-laskettu ::peittokartta-kooste)
(s/def ::poikkeaa? boolean?)
(s/def ::peittokartta-vastaus
  (s/keys :req-un [::urakka ::jakso ::laskentaversio
                   ::tallennettu ::uudelleen-laskettu ::tasot ::srid ::poikkeaa?]))

(defn- varmista-mittaririvit [rivit]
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
    (when-let [virheellinen-rivi (first (remove #(s/valid? ::erittelyrivi %) rivit))]
      (throw (ex-info "Tieturvallisuuspeiton erittelyrivi ei vastaa odotettua muotoa"
               {:selitys (s/explain-data ::erittelyrivi virheellinen-rivi)})))
    rivit))

(defn- varmista-peittokartta-jakso [jakso]
  (doseq [kentta [:vaadittu-pituus :tarkka-pituus :toleroitu-pituus]
          :let [arvo (get jakso kentta)]]
    (when-not (s/valid? ::ei-negatiivinen-pituus arvo)
      (throw (ex-info "Tieturvallisuuspeiton peittokartan pituus ei ole kelvollinen"
               {:kentta kentta
                :odotettu :ei-negatiivinen-luku
                :tyyppi (type arvo)}))))
  (when-not (s/valid? ::peittokartta-jakso-rivi jakso)
    (throw (ex-info "Tieturvallisuuspeiton peittokartan jakso ei vastaa odotettua muotoa"
             {:selitys (s/explain-data ::peittokartta-jakso-rivi jakso)})))
  jakso)

(defn- varmista-peittokartta-laskenta [laskenta]
  (when-not (s/valid? ::peittokartta-laskenta laskenta)
    (throw (ex-info "Tieturvallisuuspeiton peittokartan laskenta ei vastaa odotettua muotoa"
             {:selitys (s/explain-data ::peittokartta-laskenta laskenta)})))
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
  (when-not (s/valid? ::peittokartta-vastaus vastaus)
    (throw (ex-info "Tieturvallisuuspeiton peittokartan vastaus ei vastaa odotettua muotoa"
             {:selitys (s/explain-data ::peittokartta-vastaus vastaus)})))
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
  (when-not (s/valid? ::peittokartta-haku tiedot)
    (throw (ex-info "Tieturvallisuuspeiton karttatietohaku ei vastaa odotettua muotoa"
             {:selitys (s/explain-data ::peittokartta-haku tiedot)})))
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
