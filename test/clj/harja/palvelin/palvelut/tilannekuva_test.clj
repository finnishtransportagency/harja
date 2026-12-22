(ns harja.palvelin.palvelut.tilannekuva-test
  (:require [clojure.test :refer :all]
            [taoensso.timbre :as log]
            [harja.palvelin.komponentit.tietokanta :as tietokanta]
            [harja.palvelin.palvelut.tilannekuva :refer :all]
            [harja.palvelin.palvelut.interpolointi :as interpolointi]
            [harja.testi :refer :all]
            [harja.paneeliapurit :as paneeli]
            [harja.domain.oikeudet :as oikeudet]
            [com.stuartsierra.component :as component]
            [harja.palvelin.komponentit.fim-test :refer [+testi-fim+]]
            [clj-time.core :as t]
            [clj-time.coerce :as c]
            [harja.domain.tilannekuva :as tk]
            [harja.palvelin.palvelut.karttakuvat :as karttakuvat]
            [harja.domain.yllapitokohde :as yllapitokohteet-domain]
            [harja.palvelin.integraatiot.integraatioloki :as integraatioloki]
            [harja.palvelin.komponentit.fim :as fim]
            [harja.transit :as transit]
            [clojure.core.async :refer [<!!]]
            [harja.pvm :as pvm])
  (:use org.httpkit.fake))

(defn jarjestelma-fixture [testit]
  (alter-var-root #'jarjestelma
    (fn [_]
      (component/start
        (component/system-map
          :db (tietokanta/luo-tietokanta testitietokanta)
          :http-palvelin (testi-http-palvelin)
          :karttakuvat (component/using
                         (karttakuvat/luo-karttakuvat)
                         [:http-palvelin :db])
          :integraatioloki (component/using
                             (integraatioloki/->Integraatioloki nil)
                             [:db])
          :fim (component/using
                 (fim/->FIM {:url +testi-fim+})
                 [:db :integraatioloki])
          :tilannekuva (component/using
                         (->Tilannekuva)
                         [:http-palvelin :db :karttakuvat :fim])))))

  (testit)
  (alter-var-root #'jarjestelma component/stop))


(use-fixtures :each
  (compose-fixtures jarjestelma-fixture urakkatieto-fixture)
  (fn [f] (tyhjenna-tilannekuvan-cachet!) (f)))

(def alku (c/to-date (t/local-date 2000 1 1)))
(def loppu (c/to-date (t/local-date 2030 1 1)))
(def urakoitsija nil)
(def urakkatyyppi :hoito)

(def hakuargumentit-laaja-historia
  {:urakoitsija urakoitsija
   :urakkatyyppi urakkatyyppi
   :nykytilanne? false
   :alue {:xmin -550093.049087613, :ymin 6372322.595126259,
          :xmax 1527526.529326106, :ymax 7870243.751025201} ; Koko Suomi
   :alku alku
   :loppu loppu
   :yllapito {tk/paallystys true
              tk/paikkaus true
              tk/tietyomaat true
              tk/paaasfalttilevitin true
              tk/tiemerkintakone true
              tk/kuumennuslaite true
              tk/sekoitus-ja-stabilointijyrsin true
              tk/tma-laite true
              tk/jyra true}
   :ilmoitukset {:tyypit {tk/tpp true
                          tk/urk true
                          tk/tur true}
                 :tilat #{:kuittaamaton :vastaanotto :aloitus :lopetus :muutos :vastaus}}
   :turvallisuus {tk/turvallisuuspoikkeamat true}
   :tietyoilmoitukset {tk/tietyoilmoitukset true}
   :laatupoikkeamat {tk/laatupoikkeama-tilaaja true
                     tk/laatupoikkeama-urakoitsija true
                     tk/laatupoikkeama-konsultti true}
   :tarkastukset {tk/tarkastus-tiesto true
                  tk/tarkastus-talvihoito true
                  tk/tarkastus-soratie true
                  tk/tarkastus-laatu true
                  tk/tilaajan-laadunvalvonta true
                  tk/tarkastus-tieturvallisuus true}
   :talvi {tk/auraus-ja-sohjonpoisto true
           tk/suolaus true
           tk/pistehiekoitus true
           tk/linjahiekoitus true
           tk/lumivallien-madaltaminen true
           tk/sulamisveden-haittojen-torjunta true
           tk/aurausviitoitus-ja-kinostimet true
           tk/lumensiirto true
           tk/paannejaan-poisto true
           tk/muu true
           tk/pinnan-tasaus true}
   :kesa {tk/koneellinen-niitto true
          tk/koneellinen-vesakonraivaus true
          tk/liikennemerkkien-puhdistus true
          tk/liikennemerkkien-opasteiden-ja-liikenteenohjauslaitteiden-hoito-seka-reunapaalujen-kunnossapito true
          tk/palteen-poisto true
          tk/ojitus true
          tk/sorapientareen-taytto true
          tk/sorateiden-muokkaushoylays true
          tk/sorateiden-polynsidonta true
          tk/sorateiden-tasaus true
          tk/sorastus true
          tk/harjaus true
          tk/paallysteiden-paikkaus true
          tk/paallysteiden-juotostyot true
          tk/siltojen-puhdistus true
          tk/l-ja-p-alueiden-puhdistus true
          tk/muu true}})

(def parametrit-laaja-nykytilanne (assoc hakuargumentit-laaja-historia :nykytilanne? true))

(defn aseta-filtterit-falseksi [parametrit ryhma]
  (assoc parametrit ryhma (reduce
                            (fn [eka toka]
                              (assoc eka toka false))
                            (ryhma parametrit)
                            (keys (ryhma parametrit)))))

(defn hae-urakat-tilannekuvaan [kayttaja parametrit]
  (kutsu-palvelua (:http-palvelin jarjestelma)
    :hae-urakat-tilannekuvaan kayttaja
    {:nykytilanne? (:nykytilanne? parametrit)
     :alku (:alku parametrit)
     :loppu (:loppu parametrit)
     :urakoitsija (:urakoitsija parametrit)
     :urakkatyyppi (:urakkatyyppi parametrit)}))

(defn hae-tk
  ([hakuargumentit] (hae-tk +kayttaja-jvh+ hakuargumentit nil))
  ([kayttaja hakuargumentit] (hae-tk kayttaja hakuargumentit nil))
  ([kayttaja hakuargumentit urakka-idt]
   (let [haun-urakka-idt (or urakka-idt
                           (mapcat
                             (fn [aluekokonaisuus]
                               (map :id (:urakat aluekokonaisuus)))
                             (hae-urakat-tilannekuvaan kayttaja hakuargumentit)))]
     (kutsu-palvelua (:http-palvelin jarjestelma)
       :hae-tilannekuvaan kayttaja
       (tk/valitut-suodattimet (assoc hakuargumentit
                                 :urakat (set haun-urakka-idt)))))))

(defn hae-klikkaus
  ([koordinaatti taso suodattimet] (hae-klikkaus +kayttaja-jvh+ koordinaatti taso suodattimet))
  ([kayttaja [x y] taso suodattimet]
   (let [extent 350]
     (kutsu-palvelua (:http-palvelin jarjestelma) :karttakuva-klikkaus kayttaja
       {:koordinaatti [x y]
        :extent [(- x extent) (- y extent) (+ x extent) (+ y extent)]
        :parametrit {"ind" "1"
                     "_" (name taso)
                     "tk" (-> suodattimet
                            transit/clj->transit
                            (java.net.URLEncoder/encode))}}))))

(deftest hae-tietyoilmoitukset
  (let [vastaus (hae-tk hakuargumentit-laaja-historia)]
    ;; Testaa, että toteuma selitteissä on enemmän kuin 1 toimenpidekoodi
    (is (= (count (:tietyoilmoitukset vastaus)) 4))))

(deftest hae-asioita-tilannekuvaan
  (let [vastaus (hae-tk hakuargumentit-laaja-historia)]
    (is (= (count (:toteumat vastaus)) 2))
    ;; Testaa, että toteuma selitteissä on enemmän kuin 1 toimenpidekoodi
    (is (> (count (distinct (map :toimenpidekoodi (:selitteet (:toteumat vastaus))))) 1))
    (is (= (count (:turvallisuuspoikkeamat vastaus)) 7))
    (is (not (contains? vastaus :tarkastus)))
    (is (= (count (:laatupoikkeamat vastaus)) 67))
    (is (= (count (:paallystys vastaus)) 1))
    (is (= (count (:paikkaus vastaus)) 85))
    (is (= (count (:ilmoitukset vastaus)) 53))
    (is (= (count (:tietyomaat vastaus)) 1))
    (is (= (count (:tietyoilmoitukset vastaus)) 4))))

(deftest ala-hae-laatupoikkeamia
  (let [parametrit (aseta-filtterit-falseksi hakuargumentit-laaja-historia :laatupoikkeamat)
        vastaus (hae-tk parametrit)]
    (is (= (count (:laatupoikkeamat vastaus)) 0))))

(deftest ala-hae-toteumia
  (let [parametrit (-> hakuargumentit-laaja-historia
                     (aseta-filtterit-falseksi :kesa)
                     (aseta-filtterit-falseksi :talvi))
        vastaus (hae-tk parametrit)]
    (is (= (count (:toteumat vastaus)) 0))))

;; Urakkatyyppi ei vaikuta enää hakutuloksiin
(deftest urakkatyyppi-ei-vaikuta-hakutuloksiin
  (let [parametrit-paallystys (assoc hakuargumentit-laaja-historia :urakkatyyppi :paallystys)
        vastaus (hae-tk hakuargumentit-laaja-historia)
        vastaus-paallystys (hae-tk parametrit-paallystys)]
    (is (= (set (:selitteet (:toteumat vastaus)))
          (set (:selitteet (:toteumat vastaus-paallystys)))))))

(deftest ala-hae-tarkastuksia
  (let [parametrit (aseta-filtterit-falseksi hakuargumentit-laaja-historia :tarkastukset)
        vastaus (hae-tk parametrit)]
    (is (= (count (:tarkastukset vastaus)) 0))))

(deftest ala-hae-turvallisuuspoikkeamia
  (let [parametrit (aseta-filtterit-falseksi hakuargumentit-laaja-historia :turvallisuus)
        vastaus (hae-tk parametrit)]
    (is (= (count (:turvallisuus vastaus)) 0))))

(deftest ala-hae-tietyoilmoituksia
  (let [parametrit (aseta-filtterit-falseksi hakuargumentit-laaja-historia :tietyoilmoitukset)
        vastaus (hae-tk parametrit)]
    (is (= (count (:tietyoilmoitukset vastaus)) 0))))

(deftest ala-hae-ilmoituksia
  (let [parametrit (assoc hakuargumentit-laaja-historia :ilmoitukset {:tyypit {:toimenpidepyynto false
                                                                               :kysely false
                                                                               :tiedoitus false}
                                                                      :tilat #{:avoimet :suljetut}})
        vastaus (hae-tk parametrit)]
    (is (= (count (:ilmoitukset vastaus)) 0))))

(deftest ala-hae-tyokoneita-historianakymaan
  (let [vastaus (hae-tk hakuargumentit-laaja-historia)]
    (is (= (count (:tyokoneet vastaus)) 0))))

(deftest loyda-vahemman-asioita-tiukalla-aikavalilla
  (let [vastaus-pitka-aikavali (hae-tk hakuargumentit-laaja-historia)
        parametrit (-> hakuargumentit-laaja-historia
                     (assoc :alku (c/to-date (t/local-date 2005 1 1)))
                     (assoc :loppu (c/to-date (t/local-date 2010 1 1))))
        vastaus-lyhyt-aikavali (hae-tk parametrit)]
    (is (< (count (:selitteet (:toteumat vastaus-lyhyt-aikavali)))
          (count (:selitteet (:toteumat vastaus-pitka-aikavali)))))))

(deftest hae-tyokoneet-nykytilaan
  (let [parametrit (assoc hakuargumentit-laaja-historia :nykytilanne? true)
        vastaus (hae-tk parametrit)]
    ;; Työkonetehtäviä löytyi
    (is (not (empty? (:tehtavat (:tyokoneet vastaus)))))))

(deftest ala-hae-toteumia-liian-lahelle-zoomatussa-historianakymassa
  (let [parametrit (assoc hakuargumentit-laaja-historia :alue {:xmin 0,
                                                               :ymin 0,
                                                               :xmax 1,
                                                               :ymax 1})
        vastaus (hae-tk parametrit)]
    (is (= (count (:selitteet (:toteumat vastaus))) 0))))

(deftest ala-hae-tyokoneita-liian-lahelle-zoomatussa-nykytilannenakymassa
  (let [parametrit (-> hakuargumentit-laaja-historia
                     (assoc :alue {:xmin 0,
                                   :ymin 0,
                                   :xmax 1,
                                   :ymax 1})
                     (assoc :nykytilanne? true))
        vastaus (hae-tk parametrit)]
    (is (empty? (:tehtavat (:tyokoneet vastaus))))))

(defn- insert-tyokone [urakka organisaatio]
  (let [x 523892
        y 7229981
        sql (str "INSERT INTO tyokonehavainto "
              "(tyokoneid, jarjestelma, organisaatio, viestitunniste,lahetysaika,tyokonetyyppi,"
              "sijainti,urakkaid,tehtavat) "
              "VALUES (666, 'yksikkötesti', " organisaatio ",666,NOW(),'yksikkötesti',"
              "ST_MakePoint(" x ", " y ")::GEOMETRY, "
              (if urakka urakka "NULL") ", '{harjaus}')")]
    (u sql)))


(deftest vain-tilaaja-ja-urakoitsija-itse-nakee-urakattomat-tyokoneet
  (let [parametrit (assoc hakuargumentit-laaja-historia :nykytilanne? true)
        urakoitsija (hae-oulun-alueurakan-2005-2012-urakoitsija)
        hae #(let [vastaus (hae-tk % parametrit)
                   tehtavat (:tehtavat (:tyokoneet vastaus))]
               (tehtavat #{"harjaus"}))]
    ;; Insert menee ok
    (is (= 1 (insert-tyokone nil urakoitsija)) "Urakattoman työkonehavainnon voi insertoida")

    ;; jvh näkee työkoneen
    (is (hae +kayttaja-jvh+) "jvh näkee työkoneen")

    ;; ely käyttäjä näkee
    (is (hae +kayttaja-tero+) "ELYläinen näkee työkoneen")

    ;; saman urakoitsijaorganisaation käyttäjä näkee työkoneen
    (is (hae +kayttaja-yit_uuvh+) "Saman urakoitsijan käyttäjä näkee työkoneen")


    ;; eri urakoitsijaorganisaation käyttä ei näe työkonetta
    (is (not (hae +kayttaja-ulle+)) "Eri urakoitsijan käyttäjä ei näe työkonetta")))


(deftest toteuman-klikkauksen-aika-interpolointi
  (let [asia-sisaan {:tierekisteriosoite
                     {:numero 4,
                      :alkuosa 364,
                      :alkuetaisyys 3308,
                      :loppuosa 403,
                      :loppuetaisyys 2780},
                     :alkanut #inst "2015-02-01T17:00:00.000000000-00:00",
                     :tehtava
                     {:id 10, :toimenpide "Liukkaudentorjunta suolaamalla (materiaali)", :yksikko "tiekm", :maara 123M},
                     :paattynyt #inst "2015-02-01T18:05:00.000000000-00:00",
                     :suorittaja {:nimi "Tehotekijät Oy"},
                     :tyyppi-kartalla :toteuma,
                     :id 10,
                     :toimenpide "Liukkaudentorjunta suolaamalla (materiaali)"}
        parametrit-sisaan {:y 7214206.908812937,
                           :talvi #{27 24 50 51 25 34 23 35 26 52 49},
                           :toleranssi 1198.8469917446225,
                           "ind" "1",
                           "_" "tilannekuva-toteumat",
                           :ilmoitukset {},
                           :urakat #{4},
                           :x 427840.00001579785,
                           :alku #inst "2015-01-25T00:00:00.000-00:00",
                           :nykytilanne? false,
                           :loppu #inst "2017-01-25T23:59:59.000-00:00"}
        asia-ulos (interpolointi/interpoloi-toteuman-aika-pisteelle asia-sisaan parametrit-sisaan (:db jarjestelma))
        interpoloitu-aika (:aika-pisteessa asia-ulos)
        pisteen-tr-osoite (:tierekisteriosoite asia-ulos)]

    (is (some? interpoloitu-aika))
    (is (= interpoloitu-aika #inst "2015-02-01T15:17:23.112-00:00"))
    (is (= {:numero 4, :alkuosa 403, :alkuetaisyys 172} pisteen-tr-osoite))))

(deftest infopaneelin-skeemojen-luonti
  (testing "Frontilla piirrettäville jutuille saadaan tehtyä skeemat."
    (let [vastaus (hae-tk hakuargumentit-laaja-historia)]
      (is (paneeli/skeeman-luonti-onnistuu-kaikille? :tietyomaa (:tietyomaat vastaus)))
      (is (paneeli/skeeman-luonti-onnistuu-kaikille? (map
                                                       #(assoc % :tyyppi-kartalla (:ilmoitustyyppi %))
                                                       (:ilmoitukset vastaus))))
      (is (paneeli/skeeman-luonti-onnistuu-kaikille? :laatupoikkeama (:laatupoikkeamat vastaus)))
      (is (paneeli/skeeman-luonti-onnistuu-kaikille? :turvallisuuspoikkeama (:turvallisuuspoikkeamat vastaus)))
      (is (paneeli/skeeman-luonti-onnistuu-kaikille? :tietyoilmoitus (:tietyoilmoitukset vastaus)))))

  (testing "Infopaneeli saadaan luotua myös palvelimella piirretyille asioille."
    (let [toteuma (kutsu-karttakuvapalvelua
                    (:http-palvelin jarjestelma)
                    :tilannekuva-toteumat +kayttaja-jvh+
                    {:alku alku :loppu loppu :talvi #{28 25 51 52 26 35 24 36 27 53 50} :urakat #{4}}
                    [447806 7191966] nil)]
      (is (paneeli/skeeman-luonti-onnistuu-kaikille? :toteuma toteuma))
      (is (not (paneeli/skeeman-luonti-onnistuu-kaikille? :laatupoikkeama toteuma))))

    (let [tarkastus (kutsu-karttakuvapalvelua
                      (:http-palvelin jarjestelma)
                      :tilannekuva-tarkastukset +kayttaja-jvh+
                      {:ilmoitukset {}, :urakat #{4},
                       :tarkastukset (map :id [tk/tarkastus-talvihoito tk/tarkastus-soratie tk/tilaajan-laadunvalvonta tk/tarkastus-tiesto tk/tarkastus-laatu tk/tarkastus-tieturvallisuus]),
                       :alku #inst "2015-12-31T22:00:00.000-00:00", :nykytilanne? false, :loppu #inst "2016-12-31T21:59:59.000-00:00"}
                      [436352 7216512] nil)]
      (is (paneeli/skeeman-luonti-onnistuu-kaikille? :tarkastus tarkastus))
      (is (not (paneeli/skeeman-luonti-onnistuu-kaikille? :toteuma tarkastus))))

    (let [tyokone (kutsu-karttakuvapalvelua
                    (:http-palvelin jarjestelma)
                    :tilannekuva-tyokoneet +kayttaja-jvh+
                    {:talvi #{27 24 50 51 25 34 23 35 26 52 49} :aikavalinta 504, :ilmoitukset {}, :urakat #{4}, :x 429312, :nykytilanne? true}
                    [429312 7208832] nil)]
      (is (paneeli/skeeman-luonti-onnistuu-kaikille? :tyokone tyokone))
      (is (not (paneeli/skeeman-luonti-onnistuu-kaikille? :laatupoikkeama tyokone))))))

(deftest klikatun-paallystyksen-infopaneeli
  (let [urakat (set (map :id (q-map "SELECT id FROM urakka")))
        ei-loydy-koordinaatti [392327.9999989789 7212239.931808539]
        ei-loydy-vastaus (hae-klikkaus ei-loydy-koordinaatti :tilannekuva-paallystys
                           (assoc hakuargumentit-laaja-historia
                             :urakat urakat))
        loytyy-koordinaatti [445582.99999998405 7224316.998934508]
        loytyy-vastaus (hae-klikkaus loytyy-koordinaatti :tilannekuva-paallystys
                         (assoc hakuargumentit-laaja-historia
                           :urakat urakat))]

    (is (= [] ei-loydy-vastaus) "Ahvenanmaan keskeltä ei löydy päällystyskohteita")

    (is (= 2 (count loytyy-vastaus)) "Yksi kohde löytyy pisteelle")

    (let [oulun-ohitusramppi (first (filter #(= "Oulun ohitusramppi" (get-in % [:yllapitokohde :nimi])) loytyy-vastaus))]
      (is (= "Oulun ohitusramppi" (get-in oulun-ohitusramppi [:yllapitokohde :nimi])))
      (is (= "308a" (get-in oulun-ohitusramppi [:yllapitokohde :kohdenumero])))
      (is (= "Oulun kohdeosa" (:nimi oulun-ohitusramppi))))

    (is (paneeli/skeeman-luonti-onnistuu-kaikille? loytyy-vastaus))))

(defn- poista-urakan-alue-ja-id
  "Poistaa Tilannekuvan aluekokonaisuudesta geometrian, jotta nopeampi assertoida."
  [aluekokonaisuudet]
  (map
    (fn [aluekokonaisuus]
      (assoc aluekokonaisuus
        :urakat (map (fn [u]
                       (dissoc u :alue :id))
                  (:urakat aluekokonaisuus))))
    aluekokonaisuudet))

(deftest hae-urakat-tilannekuvaan-jvh
  (let [vastaus (poista-urakan-alue-ja-id (hae-urakat-tilannekuvaan +kayttaja-jvh+ hakuargumentit-laaja-historia))
        elynumerot (set (distinct (keep #(get-in % [:elinvoimakeskus :evknumero]) vastaus)))
        urakkatyypit (set (distinct (keep #(get-in % [:tyyppi]) vastaus)))
        urakat (set (mapcat #(map :nimi (:urakat %)) vastaus))]

    (is (= (count elynumerot) 8) "JVH:n pitäisi nähdä kaikki ELY:t")

    (is (contains? urakkatyypit :hoito)  "JVH:n pitäisi nähdä kaikki urakkatyypit, hoito")
    (is (contains? urakkatyypit :paallystys)  "JVH:n pitäisi nähdä kaikki urakkatyypit, paallystys")
    (is (contains? urakkatyypit :tiemerkinta)  "JVH:n pitäisi nähdä kaikki urakkatyypit, tiemerkintä")
    (is (contains? urakkatyypit :valaistus)  "JVH:n pitäisi nähdä kaikki urakkatyypit, valaistus")
    ;; Kommentoidaan pois. Vesiväylä urakat eivät ole koskaan kuuluneet yhteenkään ELYyn, eli tämä on ollut aina virheellinen.
    ;;(is (contains? urakkatyypit :vesivayla-kanavien-hoito)  "JVH:n pitäisi nähdä kaikki urakkatyypit, vesivayla-kanavien-hoito")
    ;; Ei testata urakkatyyppejä, joita testiaineistosta löytyy, mutta jotka eivät ole aktiivisessa käytössä.

    ;; Määrä muuttuu jos testiurakoita lisätään tai vähennetään
    (is (= (count urakat) 61) "JVH:n pitäisi nähdä kaikki urakat")))

(deftest hae-urakat-tilannekuvaan-urakanvalvoja
  (let [vastaus (hae-urakat-tilannekuvaan +kayttaja-tero+ hakuargumentit-laaja-historia)
        elynumerot (set (distinct (keep #(get-in % [:elinvoimakeskus :evknumero]) vastaus)))]
    (is (= (count elynumerot) 8)) "Urakanvalvojan pitäisi nähdä kaikki ELY:t"))

(deftest hae-urakat-tilannekuvaan-ei-nay-mitaan
  (let [vastaus (hae-urakat-tilannekuvaan +kayttaja-seppo+ hakuargumentit-laaja-historia)
        elynumerot (set (distinct (keep #(get-in % [:elinvoimakeskus :evknumero]) vastaus)))]

    (is (= (count elynumerot) 0))))

(deftest hae-urakat-tilannekuvaan-urakan-vastuuhenkilo-lisaoikeus
  ;; Käyttäjänä Oulun 2014 urakan vastuuhenkilö, jolla pitäisi olla Roolit-excelissä
  ;; erikoisoikeus oman-urakan-ely --> näkyvyys ELY:n kaikkiin urakoihin
  (let [vastaus (hae-urakat-tilannekuvaan (oulun-2014-urakan-urakoitsijan-urakkavastaava) hakuargumentit-laaja-historia)
        evknumerot (set (distinct (keep #(get-in % [:elinvoimakeskus :evknumero]) vastaus)))
        eka-evk (first evknumerot)]

    (is (= eka-evk 380048))
    (is (every? #(= % eka-evk) evknumerot)
      "Pääsy vain omaan urakkaan ja sen Elinvoimakeskuksen urakoihin --> kaikki EVK-numerot tulee olla samoja")))

(deftest hae-urakat-tilannekuvaan-urakan-vastuuhenkilo-ilman-lisaoikeutta
  ;; Ilman lisäoikeutta näkyvyys vain omaan urakkaan
  (with-redefs [oikeudet/tilannekuva-historia (oikeudet/->KayttoOikeus "tilannekuva historia" {"vastuuhenkilo" #{"R"}})]
    (let [vastaus (hae-urakat-tilannekuvaan (oulun-2014-urakan-urakoitsijan-urakkavastaava) hakuargumentit-laaja-historia)]
      (is (every?
            (fn [hy]
              (every?
                (fn [u] (some? (:alue u)))
                (:urakat hy)))
            vastaus))
      (is (= (mapv (fn [hy] (update hy :urakat (fn [urt] (into #{} (map #(assoc % :alue nil) urt))))) vastaus)
            [{:tyyppi :hoito
              :elinvoimakeskus {:id 12
                                :nimi "Pohjois-Suomi"
                                :evknumero 380048}
              :urakat #{{:id 4
                         :nimi "Oulun alueurakka 2014-2019"
                         :urakkanro "1238"
                         :alue nil}}}])))))

(deftest hae-asiat-tilannekuvaan-urakan-vastuuhenkilo-lisaoikeudella-ja-ilman
  (let [urakat-ilman-lisaoikeutta
        ;; Ilman lisäoikeutta asiat tulee vain omasta urakasta
        (with-redefs [oikeudet/tilannekuva-historia {:roolien-oikeudet {"vastuuhenkilo" #{"R"}}}]
          (map :id (mapcat :urakat (hae-urakat-tilannekuvaan (oulun-2014-urakan-urakoitsijan-urakkavastaava) hakuargumentit-laaja-historia))))
        _ (tyhjenna-tilannekuvan-cachet!)
        urakat-lisaoikeudella ;; Oman urakan ELY -lisäoikeus pitäisi olla määritelty Roolit-excelissä
        (map :id (mapcat :urakat (hae-urakat-tilannekuvaan (oulun-2014-urakan-urakoitsijan-urakkavastaava) hakuargumentit-laaja-historia)))]

    ;; Lisäoikeuden kanssa pitäisi asioita löytyä aina enemmän, koska haku useammasta urakasta

    (is (> (count urakat-lisaoikeudella) (count urakat-ilman-lisaoikeutta))
      "Lisäoikeudella pitää löytyä enemmän urakkavaihtoehtoja")

    (let [vastaus-ilman-lisaoikeutta
          ;; Ilman lisäoikeutta asiat tulee vain omasta urakasta
          (with-redefs [oikeudet/tilannekuva-historia {:roolien-oikeudet {"vastuuhenkilo" #{"R"}}}]
            (hae-tk (oulun-2014-urakan-urakoitsijan-urakkavastaava) hakuargumentit-laaja-historia urakat-lisaoikeudella))
          _ (tyhjenna-tilannekuvan-cachet!)
          vastaus-lisaoikeudella ;; Oman urakan ELY -lisäoikeus pitäisi olla määritelty Roolit-excelissä
          (hae-tk (oulun-2014-urakan-urakoitsijan-urakkavastaava) hakuargumentit-laaja-historia urakat-lisaoikeudella)]

      (is (> (reduce + 0 (map (comp count val) vastaus-lisaoikeudella))
            (reduce + 0 (map (comp count val) vastaus-ilman-lisaoikeutta)))))))

(deftest hae-asiat-tilannekuvaan-urakan-vastuuhenkilo-liikaa-urakoita
  ;; Pyydetään hakemaan asiat tilannekuvaan kaikista urakoista, mutta saamme saman vastauksen kuin
  ;; haettaessa vain niistä urakoista, joihin käyttäjällä on hakuoikeus.
  ;; Tällä osoitetaan, että palvelu rajaa haettavat urakat vain niihin, joilla käyttäjällä on oikeus.
  (let [hyokkaus-vastaus (hae-tk (oulun-2014-urakan-urakoitsijan-urakkavastaava)
                           hakuargumentit-laaja-historia
                           (map :id (q-map "SELECT id FROM urakka")))
        normaali-vastaus (hae-tk (oulun-2014-urakan-urakoitsijan-urakkavastaava) hakuargumentit-laaja-historia
                           (map :id (mapcat :urakat (hae-urakat-tilannekuvaan (oulun-2014-urakan-urakoitsijan-urakkavastaava) hakuargumentit-laaja-historia))))]

    (is (= (reduce + 0 (map (comp count val) hyokkaus-vastaus))
          (reduce + 0 (map (comp count val) normaali-vastaus))))))

(deftest hae-tilaajan-laadunvalvonta
  (let [vastaus-tilaajalle
        (hae-tk (oulun-2014-urakan-tilaajan-urakanvalvoja) parametrit-laaja-nykytilanne)
        vastaus-urakoitsijalle
        (hae-tk (oulun-2014-urakan-urakoitsijan-urakkavastaava) parametrit-laaja-nykytilanne)]
    (is (contains? (get-in vastaus-tilaajalle [:tyokoneet :tehtavat])
          #{"tilaajan laadunvalvonta"}))
    (is (not (contains? (get-in vastaus-urakoitsijalle [:tyokoneet :tehtavat])
               #{"tilaajan laadunvalvonta"})))))


;; tuotannossa (ja singletonia vasten) tuotti bugin ERROR: Relate Operation called with a LWGEOMCOLLECTION type.  This is unsupported.
;                                     Hint: Change argument 2: 'GEOMETRYCOLLECTION(POINT(449110.781 6788879.145))'
#_(def haku-params-lwgeomcollection
    {:kuva [256.0 256.0], :extent [440848.0 6787072.0 454944.0 6882976.0], :resoluutio 16.0, :parametrit {:aikavalinta 504, "ind" "n1587995345871", :ilmoitukset {}, :yllapito #{17}, :urakat #{275 65 377 281 363 314 313 258 125 158 378 14 326 147 362}, :nykytilanne? true}})

;; Ei ole tarkoituskaan ajaa CI:ssä, vaan voi todeta ettei enää tule poikkeusta db-singletonia vasten
#_(deftest hae-paallystysten-reitit-kartalle-test
    (let [vastaus (<!! (hae-paallystysten-sijainnit-kartalle (:db harja.palvelin.main/harja-jarjestelma)
                         +kayttaja-jvh+
                         haku-params-lwgeomcollection))]))


(deftest laatupoikkeama-ei-saa-nakya-eri-urakoitsijalle
  (let [laatupoikkeaman-kuvaus "Sanktion sisältävä laatupoikkeama Iin MHU"
        laatupoikkeama-id (ffirst (q (str (format "Select id FROM laatupoikkeama where kuvaus = '%s';" laatupoikkeaman-kuvaus))))
        parametrit (merge parametrit-laaja-nykytilanne
                     {:alku (pvm/->pvm "6.9.2022")
                      :loppu (pvm/->pvm "10.9.2022")})
        lpt-iin-urakoitsijan-vastuuhenkilo (:laatupoikkeamat (hae-tk (iin-2021-urakan-urakoitsijan-urakkavastaava) parametrit))
        lpt-iin-urakoitsijan-paakayttaja (:laatupoikkeamat (hae-tk (iin-2021-urakan-urakoitsijan-paakayttaja) parametrit))
        lpt-raahen-urakoitsija (:laatupoikkeamat (hae-tk (raahen-2023-urakan-urakoitsijan-urakkavastaava) parametrit))
        lpt-raahen-rakennuttajakonsultti (:laatupoikkeamat (hae-tk (raahen-2023-urakan-rakennuttajakonsultti) parametrit))
        lpt-raahen-urakanvalvoja (:laatupoikkeamat (hae-tk (raahen-2023-urakan-tilaajan-urakanvalvoja) parametrit))
        lpt-jvh (:laatupoikkeamat (hae-tk +kayttaja-jvh+ parametrit))]
    (is (= (:id (first lpt-iin-urakoitsijan-vastuuhenkilo)) laatupoikkeama-id) "Oikea laatupoikkeama palautuu")
    (is (= (:kuvaus (first lpt-iin-urakoitsijan-vastuuhenkilo)) laatupoikkeaman-kuvaus) "Oikea laatupoikkeama palautuu")
    (is (= (count lpt-iin-urakoitsijan-vastuuhenkilo) 1) "Iin urakoitsijan vastuuhenkilö näkee oman urakkansa laatupoikkeaman")
    (is (= (count lpt-iin-urakoitsijan-paakayttaja) 2) "Iin urakoitsijan pääkäyttäjä näkee oman urakkansa laatupoikkeaman lisäksi Oulun urakan poikkeaman (sama urakoitsija)")
    (is (= (count lpt-raahen-rakennuttajakonsultti) 0) "Raahen rakennuttajakonsultti ei näe Iin eikä Oulun urakan laatupoikkeamia.")
    (is (= (count lpt-raahen-urakoitsija) 0) "Raahen urakoitsija ei näe Iin eikä Oulun urakan laatupoikkeamia (eri urakoitsija)")
    (is (= (count lpt-raahen-urakanvalvoja) 2) "Tilaaja näkee kaikki urakat, siksi sekä Iin että Oulun urakan laatupoikkeamatkin")
    (is (= (count lpt-jvh) 2) "Järjestelmävastaava näkee kaikki urakat, siksi sekä Iin että Oulun urakan laatupoikkeamatkin")))

(deftest urakkaroolin-lukuoikeus-toimii-vaikka-org-olisi-eri
  (let [urakka-id-jossa-lukuoikeudellinen_rooli (hae-urakan-id-nimella "Oulun MHU 2019-2024")
        urakka-id-jossa-ei-roolia (hae-urakan-id-nimella "Kittilän MHU 2019-2024")
        kayttaja {:organisaation-urakat #{}, :sahkoposti "eri.kayttaja@example.org", :kayttajanimi "LX1234567", :puhelin "0501234567",
                  :sukunimi "Sukunimi", :roolit #{}, :organisaatioroolit {}, :id 123, :etunimi "Etunimi",
                  ;; keksitty organisaatio, joka ei varmuudella ole ko. urakan urakoitsija
                  :organisaatio {:id 25354, :nimi "Ei tämän urakan urakoitsija", :tyyppi "urakoitsija"},
                  :urakkaroolit {urakka-id-jossa-lukuoikeudellinen_rooli #{"Laadunvalvoja"}}}
        hakuargumentit {:urakat #{urakka-id-jossa-lukuoikeudellinen_rooli 123 432 423}, :nykytilanne? true, :alue {:xmin 383991.5, :ymin 6691575, :xmax 507255.5, :ymax 6731511},
                        :talvi #{59 58 60 27 31 40 41 61 29 28 26 30 42}, :ilmoitukset {},
                        :alku #inst "2023-10-17T07:12:30.000-00:00", :loppu #inst "2023-10-20T07:12:30.000-00:00"}
        db (luo-testitietokanta)
        sallitut-urakat (rajaa-urakat-hakuoikeudella db kayttaja hakuargumentit)]
    (is (sallitut-urakat urakka-id-jossa-lukuoikeudellinen_rooli) "Roolin perusteella oikeus ko. urakkaan myönnetty")
    ;; tarkistetaan että muita hakuehdoissa olleita urakoita ei päästä katselemaan
    ;; (oikeasti niitä ei pääse edes asettamaan hakuehtoihin mutta hyvä varmistaa asia)
    (is (not (sallitut-urakat 123)) "Roolin puuttuessa oikeutta ei muodostu")
    (is (not (sallitut-urakat 432)) "Roolin puuttuessa oikeutta ei muodostu")
    (is (not (sallitut-urakat 423)) "Roolin puuttuessa oikeutta ei muodostu")
    (is (not (sallitut-urakat urakka-id-jossa-ei-roolia)) "Roolin puuttuessa oikeutta ei muodostu")))

(deftest konsultin-urakat-palautuvat-oikein-tilannekuvaan
    (let [konsultti-tilaajan-laadunvalvoja {:organisaation-urakat #{}, :sahkoposti "konsultti@konsulttiyritys.com", :kayttajanimi "LX1234569", :puhelin "0501234569",
                  :sukunimi "Sukunimi", :roolit #{}, :organisaatioroolit {}, :id 129, :etunimi "Etunimi",
                  :organisaatio {:id (hae-organisaatio-id-nimella "Esimerkkillinen Konsultti Oy"), :nimi "Esimerkkillinen Konsultti Oy", :tyyppi "konsultti"},
                  :urakkaroolit {(hae-urakan-id-nimella "Oulun MHU 2019-2024") #{"Tilaajan_laadunvalvoja"}}}
        konsultti-ely-laadunvalvoja (assoc konsultti-tilaajan-laadunvalvoja :urakkaroolit {(hae-urakan-id-nimella "Oulun MHU 2019-2024") #{"ELY_Laadunvalvoja"}})
        konsultti-tilaajan-rakennuttajakonsultti (assoc konsultti-tilaajan-laadunvalvoja :urakkaroolit {(hae-urakan-id-nimella "Oulun MHU 2019-2024") #{"Tilaajan_Rakennuttajakonsultti"}})
        konsultti-ely-rakennuttajakonsultti (assoc konsultti-tilaajan-laadunvalvoja :urakkaroolit {(hae-urakan-id-nimella "Oulun MHU 2019-2024") #{"Rakennuttajakonsultti"}})

        nakyma-tilannekuva oikeudet/tilannekuva-nykytilanne
        nakyma-historianakyma oikeudet/tilannekuva-historia

        oma-urakka #{(hae-urakan-id-nimella "Oulun MHU 2019-2024")}
        saman-elinvoimakeskuksen-urakka #{(hae-urakan-id-nimella "Iin MHU 2021-2026")}
        toisen-elinvoimakeskuksen-urakka #{(hae-urakan-id-nimella "Rovaniemen MHU testiurakka (1. hoitovuosi)")}
        toisen-urakkatyypin-urakka #{(hae-urakan-id-nimella "Utajärven Tiemerkintäurakka POP ELY 2025–2027 (optiot 2028 ja 2029), P")}

        vastaus-tilannekuva (hae-urakoitsijan-tai-konsultin-urakat (:db jarjestelma) konsultti-tilaajan-laadunvalvoja nakyma-tilannekuva)
        vastaus-historianakyma (hae-urakoitsijan-tai-konsultin-urakat (:db jarjestelma) konsultti-tilaajan-laadunvalvoja nakyma-historianakyma)
        _ (is (= oma-urakka vastaus-tilannekuva) "Konsultti näkee tilaajan laadunvalvojana vain oman urakkansa (tilannekuva).")
        _ (is (= oma-urakka vastaus-historianakyma) "Konsultti näkee tilaajan laadunvalvojana vain oman urakkansa (historianäkymä).")

        vastaus-tilannekuva (hae-urakoitsijan-tai-konsultin-urakat (:db jarjestelma) konsultti-ely-laadunvalvoja nakyma-tilannekuva)
        vastaus-historianakyma (hae-urakoitsijan-tai-konsultin-urakat (:db jarjestelma) konsultti-ely-laadunvalvoja nakyma-historianakyma)
        _ (is (= oma-urakka vastaus-tilannekuva) "Konsultti näkee ELY-laadunvalvojana vain oman urakkansa (tilannekuva).")
        _ (is (= oma-urakka vastaus-historianakyma) "Konsultti näkee tilaajan ELY-laadunvalvojana vain oman urakkansa (historianäkymä).")

        vastaus-tilannekuva (hae-urakoitsijan-tai-konsultin-urakat (:db jarjestelma) konsultti-tilaajan-rakennuttajakonsultti nakyma-tilannekuva)
        vastaus-historianakyma (hae-urakoitsijan-tai-konsultin-urakat (:db jarjestelma) konsultti-tilaajan-rakennuttajakonsultti nakyma-historianakyma)
        _ (is (some oma-urakka vastaus-tilannekuva) "Konsultti näkee tilaajan rakennuttajakonsulttina oman urakkansa (tilannekuva).")
        _ (is (some oma-urakka vastaus-historianakyma) "Konsultti näkee tilaajan rakennuttajakonsulttina oman urakkansa (historianäkymä).")
        _ (is (some saman-elinvoimakeskuksen-urakka vastaus-tilannekuva) "Konsultti näkee tilaajan rakennuttajakonsulttina oman elinvoimakeskuksensa urakat (tilannekuva).")
        _ (is (some saman-elinvoimakeskuksen-urakka vastaus-historianakyma) "Konsultti näkee tilaajan rakennuttajakonsulttina elinvoimakeskuksensa urakat (historianäkymä).")
        _ (is (not (some toisen-elinvoimakeskuksen-urakka vastaus-tilannekuva)) "Konsultti ei näe tilaajan rakennuttajakonsulttina muun maan urakoita (tilannekuva).")
        _ (is (not (some toisen-elinvoimakeskuksen-urakka vastaus-historianakyma)) "Konsultti ei näe tilaajan rakennuttajakonsulttina muun maan urakoita (historianäkymä).")
        _ (is (some toisen-urakkatyypin-urakka vastaus-tilannekuva) "Konsultti näkee tilaajan rakennuttajakonsulttina muiden urakkatyyppien urakat samassa elinvoimakeskuksessa (tilannekuva).")
        _ (is (some toisen-urakkatyypin-urakka vastaus-historianakyma) "Konsultti näkee tilaajan rakennuttajakonsulttina muiden urakkatyyppien urakat samassa elinvoimakeskuksessa (historianäkymä).")

        vastaus-tilannekuva (hae-urakoitsijan-tai-konsultin-urakat (:db jarjestelma) konsultti-ely-rakennuttajakonsultti nakyma-tilannekuva)
        vastaus-historianakyma (hae-urakoitsijan-tai-konsultin-urakat (:db jarjestelma) konsultti-ely-rakennuttajakonsultti nakyma-historianakyma)
        _ (is (some oma-urakka vastaus-tilannekuva) "Konsultti näkee ELY-rakennuttajakonsulttina oman urakkansa (tilannekuva).")
        _ (is (some oma-urakka vastaus-historianakyma) "Konsultti näkee tilaajan ELY-rakennuttajakonsulttina oman urakkansa (historianäkymä).")
        _ (is (some saman-elinvoimakeskuksen-urakka vastaus-tilannekuva) "Konsultti näkee ELY-rakennuttajakonsulttina oman elinvoimakeskuksensa urakat (tilannekuva).")
        _ (is (some saman-elinvoimakeskuksen-urakka vastaus-historianakyma) "Konsultti näkee tilaajan ELY-rakennuttajakonsulttina elinvoimakeskuksensa urakat (historianäkymä).")
        _ (is (not (some toisen-elinvoimakeskuksen-urakka vastaus-tilannekuva)) "Konsultti ei näe ELY-rakennuttajakonsulttina muun maan urakoita (tilannekuva).")
        _ (is (not (some toisen-elinvoimakeskuksen-urakka vastaus-historianakyma)) "Konsultti ei näe ELY-rakennuttajakonsulttina muun maan urakoita (historianäkymä).")
        _ (is (some toisen-urakkatyypin-urakka vastaus-tilannekuva) "Konsultti näkee ELY-rakennuttajakonsulttina muiden urakkatyyppien urakat (tilannekuva).")
        _ (is (some toisen-urakkatyypin-urakka vastaus-historianakyma) "Konsultti näkee tilaajan ELY-rakennuttajakonsulttina muiden urakkatyyppien urakat (historianäkymä).")]))

(deftest parsi-hoitokausivali-test
  (let [parsi #'harja.palvelin.palvelut.tilannekuva/parsi-hoitokausivali
        pvm (fn [y m d] (c/to-date (t/local-date y m d)))
        hetki (fn [y m d h min] (c/to-date (t/date-time y m d h min)))]
    (testing "Saman hoitokauden sisällä alku ja loppu antavat saman alkuvuoden"
      (is (= {:hk-alku 2023 :hk-loppu 2023}
             (parsi (pvm 2024 1 15) (pvm 2024 6 1)))))
    (testing "Alun 1 päivän marginaali siirtää hoitokauden alkuun, kun alku on hoitokauden ensimmäinen päivä"
      (is (= {:hk-alku 2023 :hk-loppu 2025}
             (parsi (pvm 2024 10 1) (pvm 2025 10 1)))))
    (testing "Hoitokauden vaihtuessa loppupäivä kuuluu uuteen hoitokauteen"
      (is (= {:hk-alku 2024 :hk-loppu 2024}
             (parsi (pvm 2024 10 20) (pvm 2024 10 21)))))
    (testing "Hoitokauden viimeinen päivä kuuluu vanhaan hoitokauteen"
      (is (= {:hk-alku 2023 :hk-loppu 2023}
             (parsi (pvm 2024 9 30) (pvm 2024 9 30)))))
    (testing "Tilannekuvan nykytilanteen aikaväli (UTC-ajanhetket)"
      (is (= {:hk-alku 2026 :hk-loppu 2026}
             (parsi (hetki 2026 12 1 9 41) (hetki 2026 12 22 9 41)))))
    (testing "Loppu 30.9. klo 22:00 UTC on Suomen kesäajassa jo 1.10. eli uutta hoitokautta"
      (is (= {:hk-alku 2026 :hk-loppu 2026}
             (parsi (hetki 2026 10 5 0 0) (hetki 2026 9 30 22 0)))))
    (testing "Loppu 30.9. klo 20:59 UTC on Suomessa vielä 30.9. eli vanhaa hoitokautta"
      (is (= {:hk-alku 2025 :hk-loppu 2025}
             (parsi (hetki 2026 9 20 0 0) (hetki 2026 9 30 20 59)))))
    (testing "Alku 1.10. klo 01:00 Suomen aikaa (30.9. 22:00 UTC) kuuluu marginaalin kanssa vielä vanhaan hoitokauteen"
      (is (= {:hk-alku 2025 :hk-loppu 2026}
             (parsi (hetki 2026 9 30 22 0) (hetki 2026 10 10 0 0)))))))
