(ns harja.palvelin.palvelut.tehtavamaarat_test
  (:require [clojure.test :refer :all]
            [harja.palvelin.komponentit.tietokanta :as tietokanta]
            [harja.palvelin.palvelut.tehtavamaarat :refer :all]
            [harja.testi :refer :all]
            [taoensso.timbre :as log]
            [com.stuartsierra.component :as component]
            [harja.pvm :as pvm]
            [harja.kyselyt.tehtavamaarat :as tehtavamaarat]
            [harja.kyselyt.yksikkohintaiset-tyot :as yksikkohintaiset-kyselyt]
            [harja.kyselyt.sopimukset :as sopimukset-kyselyt]
            [harja.kyselyt.konversio :as konversio]
            [harja.domain.urakka :as urakka]
            [harja.domain.tehtavamaarat :as tm-domain]
            [harja.domain.toimenpidekoodi :as toimenpidekoodi]
            [harja.domain.muokkaustiedot :as muokkaustiedot]
            [harja.kyselyt.paatos-kyselyt :as paatos-kyselyt]
            [clojure.set :as set]))


(defn jarjestelma-fixture [testit]
  (alter-var-root #'jarjestelma
    (fn [_]
      (component/start
        (component/system-map
          :db (tietokanta/luo-tietokanta testitietokanta)
          :http-palvelin (testi-http-palvelin)
          :tehtavamaarat (component/using
                           (->Tehtavamaarat false)
                           [:http-palvelin :db])))))

  (testit)
  (alter-var-root #'jarjestelma component/stop))


(use-fixtures :each (compose-fixtures
                      jarjestelma-fixture
                      urakkatieto-fixture))

; testidatan id:itä

;; Olemassaolevat tehtävät
(def id-palteiden-poisto (hae-toimenpidekoodin-id "Päällystettyjen teiden palteiden poisto" "23116"))
(def id-opastustaulut (hae-toimenpidekoodin-id
                        "Opastustaulun/-viitan uusiminen tukirakenteineen (sis. liikennemerkkien poistamisia)"
                        "23116"))
(def id-K2 (hae-toimenpidekoodin-id "K2" "23104"))
(def id-ib-rampit (hae-toimenpidekoodin-id "Ib rampit" "23104"))
(def rumpujen-korjaus (hae-toimenpidekoodin-id "Soratien rumpujen korjaus ja uusiminen  Ø> 600  <=800 mm" "20191"))

;; Uudet lisättävät tehtävät
(def id-ise-rampit (hae-toimenpidekoodin-id "Ise rampit" "23104"))
(def id-suolaus (hae-toimenpidekoodin-id "Liukkaudentorjunta suolaamalla (materiaali)" "23104"))
(def id-portaiden-talvihuolto (hae-toimenpidekoodin-id "Portaiden talvihoito" "23104"))
(def id-yksityisten-rumpujen (hae-toimenpidekoodin-id "Yksityisten rumpujen korjaus ja uusiminen  Ø ≤ 400 mm, päällystetyt tiet" "20191"))
(def id-ic-rampit (hae-toimenpidekoodin-id "Ic rampit" "23104"))
(def id-kalium (hae-toimenpidekoodin-id "Kalium- tai natriumformiaatin käyttö liukkaudentorjuntaan (materiaali)" "23104"))

;; Tehtäviä, joilla sopimuksen tehtävämäärä
(def id-III (hae-toimenpidekoodin-id "III" "23104"))
(def id-katupolyn-sidonta (hae-toimenpidekoodin-id "Katupölynsidonta" "23116"))
(def id-soratoiden-polynsidonta (hae-toimenpidekoodin-id "Kesäsuola (CaCl2, materiaali)" "23124"))
(def id-id-ohituskaistat (hae-toimenpidekoodin-id "Is ohituskaistat" "23104"))


(def paivitettavat-olemassaolevat-tehtavat
  [{:tehtava-id id-opastustaulut :maara 111 :hoitokauden-alkuvuosi 2020}
   {:tehtava-id id-palteiden-poisto :maara 666.7 :hoitokauden-alkuvuosi 2020}
   {:tehtava-id id-K2 :maara 666.6 :hoitokauden-alkuvuosi 2020}
   {:tehtava-id id-ib-rampit :maara 444 :hoitokauden-alkuvuosi 2020}])

(def uudet-tehtavat
  [{:tehtava-id id-kalium :maara 555 :hoitokauden-alkuvuosi 2020}
   {:tehtava-id id-ise-rampit :maara 666 :hoitokauden-alkuvuosi 2020}
   {:tehtava-id id-suolaus :maara 7.77 :hoitokauden-alkuvuosi 2020}
   {:tehtava-id id-portaiden-talvihuolto :maara 88.8 :hoitokauden-alkuvuosi 2020}
   {:tehtava-id id-ic-rampit :maara 999 :hoitokauden-alkuvuosi 2020}
   {:tehtava-id id-yksityisten-rumpujen :maara 666 :hoitokauden-alkuvuosi 2020}])

(def uuden-hoitokauden-tehtavat
  [{:tehtava-id id-portaiden-talvihuolto :maara 6.66 :hoitokauden-alkuvuosi 2022}
   {:tehtava-id id-opastustaulut :maara 999 :hoitokauden-alkuvuosi 2022}])

(def virheellinen-tehtava
  [{:tehtava-id id-ib-rampit :maara 6.66}
   {:tehtava-id 666 :maara 999}])


(deftest tehtavaryhmat-ja-toimenpiteet-testi
  (let [tr-tp-lkm (ffirst
                    (q (format "SELECT count(distinct tr3.id)
                                  FROM tehtavaryhma tr3
                                       LEFT JOIN tehtava tpk4 ON tr3.id = tpk4.tehtavaryhma
                                            AND tpk4.\"mhu-tehtava?\" is true
                                            AND tpk4.poistettu is not true AND tpk4.piilota is not true
                                       JOIN toimenpide tpk3 ON tpk4.emo = tpk3.id
                                       JOIN toimenpideinstanssi tpi on tpi.toimenpide = tpk3.id and tpi.urakka = %s
                                       WHERE (tr3.voimassaolo_alkuvuosi IS NULL OR tr3.voimassaolo_alkuvuosi <= 2019) AND
                                             (tr3.voimassaolo_loppuvuosi IS NULL OR tr3.voimassaolo_loppuvuosi >= 2019)"
                         @oulun-maanteiden-hoitourakan-2019-2024-id)))
        tehtavaryhmat-toimenpiteet (kutsu-palvelua (:http-palvelin jarjestelma)
                                     :tehtavaryhmat-ja-toimenpiteet
                                     +kayttaja-jvh+
                                     {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id})]
    (is (= (count tehtavaryhmat-toimenpiteet) (- tr-tp-lkm 1)) "Palauttaa tehtäväryhmä ja toimenpidelistan huomioiden tehtäväryhmän voimassaoloajan")))

(deftest tehtavaryhmat-ja-toimenpiteet-vaaralla-datalla-testi
  (is (thrown? IllegalArgumentException (kutsu-palvelua (:http-palvelin jarjestelma)
                                          :tehtavaryhmat-ja-toimenpiteet
                                          +kayttaja-jvh+
                                          {})) "Virhe jos ei parametria")
  (is (thrown? IllegalArgumentException (kutsu-palvelua (:http-palvelin jarjestelma)
                                          :tehtavaryhmat-ja-toimenpiteet
                                          +kayttaja-jvh+
                                          {:urakka-id 36565345})) "Virhe jos urakkaa ei löydy"))


; käyttää ennakkoon tallennettua testidataa
(deftest tallenna-tehtavamaarat-testi
  (let [tehtavamaarat-ja-hierarkia (kutsu-palvelua (:http-palvelin jarjestelma)
                                     :hae-mhu-suunniteltavat-tehtavat +kayttaja-jvh+ {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                                                                                      :hoitokauden-alkuvuosi 2020})
        tehtavamaarat (kutsu-palvelua (:http-palvelin jarjestelma)
                        :tehtavamaarat +kayttaja-jvh+ {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                                                       :hoitokauden-alkuvuosi 2020})
        tehtavamaarat-kannassa (ffirst (q (str "SELECT count(*)
                                                             FROM urakka_tehtavamaara
                                                            WHERE \"hoitokauden-alkuvuosi\" = 2020 AND urakka = " @oulun-maanteiden-hoitourakan-2019-2024-id)))

        tehtavamaarat-ennen-paivitysta (kutsu-palvelua (:http-palvelin jarjestelma)
                                         :tehtavamaarat +kayttaja-jvh+ {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                                                                        :hoitokauden-alkuvuosi 2020})
        tehtavamaarat-paivita (kutsu-palvelua (:http-palvelin jarjestelma)
                                :tallenna-tehtavamaarat +kayttaja-jvh+ {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                                                                        :nykyinen-hoitokausi 2020
                                                                        :tehtavamaarat paivitettavat-olemassaolevat-tehtavat})
        tehtavamaarat-paivityksen-jalkeen (kutsu-palvelua (:http-palvelin jarjestelma)
                                            :tehtavamaarat +kayttaja-jvh+ {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                                                                           :hoitokauden-alkuvuosi 2020})
        tehtavahierarkia-paivityksen-jalkeen (kutsu-palvelua (:http-palvelin jarjestelma)
                                               :hae-mhu-suunniteltavat-tehtavat +kayttaja-jvh+ {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                                                                                                :hoitokauden-alkuvuosi 2020})
        tehtavamaarat-lisaa (kutsu-palvelua (:http-palvelin jarjestelma)
                              :tallenna-tehtavamaarat +kayttaja-jvh+ {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                                                                      :nykyinen-hoitokausi 2020
                                                                      :tehtavamaarat uudet-tehtavat})
        tehtavamaarat-lisayksen-jalkeen (kutsu-palvelua (:http-palvelin jarjestelma)
                                          :tehtavamaarat +kayttaja-jvh+ {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                                                                         :hoitokauden-alkuvuosi 2020})
        hoitokausi-2022-lisaa (kutsu-palvelua (:http-palvelin jarjestelma)
                                :tallenna-tehtavamaarat +kayttaja-jvh+ {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                                                                        :nykyinen-hoitokausi 2022
                                                                        :tehtavamaarat uuden-hoitokauden-tehtavat})
        hoitokausi-2022 (kutsu-palvelua (:http-palvelin jarjestelma)
                          :tehtavamaarat +kayttaja-jvh+ {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                                                         :hoitokauden-alkuvuosi 2022})
        hoitokausi-2020 (kutsu-palvelua (:http-palvelin jarjestelma)
                          :tehtavamaarat +kayttaja-jvh+ {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                                                         :hoitokauden-alkuvuosi 2020})
        hae-tehtava (fn [tehtava urakka maarat]
                      (first (filter
                               #(and
                                  (= tehtava (:id %))
                                  (= urakka (:urakka %)))
                               (apply concat (mapv :tehtavat maarat)))))]
    ;; tehtävähierarkia
    #_(is (= (count tehtavamaarat-ja-hierarkia) 115) "Hierarkiassa on 115 osaa.")
    (let [tehtava (hae-tehtava id-palteiden-poisto @oulun-maanteiden-hoitourakan-2019-2024-id tehtavamaarat-ja-hierarkia)]
      (is (= (get-in tehtava [:suunnitellut-maarat 2020]) 33.4M) "Hoitokauden tehtävämäärä palautuu oikein hierarkiassa."))

    ;; tehtävämäärä
    (is (= (count tehtavamaarat) tehtavamaarat-kannassa) "Palutuneiden rivien lukumäärä vastaa kantaan tallennettuja.")
    (is (= (:maara (first (filter #(and (= id-K2 (:tehtava-id %))
                                     (= 2020 (:hoitokauden-alkuvuosi %))
                                     (= @oulun-maanteiden-hoitourakan-2019-2024-id (:urakka %))) tehtavamaarat))) 55.5M) "Hoitokauden tehtävämäärä palautuu oikein.")

    ;; hoitokauden tietojen päivitys
    (is (= (count tehtavamaarat-ennen-paivitysta) (count tehtavamaarat-paivityksen-jalkeen)) "Rivejä ei lisätty, kun tietoja päivitettiin.")
    (let [poista-sisaiset-idt #(let [vanhempi-key-poistettu (update %
                                                              :tehtavat
                                                              (fn [t]
                                                                (mapv
                                                                  (fn [r]
                                                                    (dissoc r :vanhempi))
                                                                  t)))]
                                 (dissoc
                                   vanhempi-key-poistettu
                                   :id))]
      (is (= (mapv poista-sisaiset-idt tehtavamaarat-paivita) (mapv poista-sisaiset-idt tehtavahierarkia-paivityksen-jalkeen)) "Tallennusfunktio palauttaa vastauksena kannan tilan samanlaisena kuin erillinen hierarkianhakufunktio."))
    (let [tehtava (hae-tehtava id-palteiden-poisto @oulun-maanteiden-hoitourakan-2019-2024-id tehtavamaarat-paivita)]
      (is (= (get-in tehtava [:suunnitellut-maarat 2020]) 666.7M) "Päivitys päivitti määrän."))

    ;; hoitokauden tietojen lisäys
    (is (= (count tehtavamaarat-lisayksen-jalkeen) 19) "Uudet rivit lisättiin, vanhat säilyivät.")

    ;; määrätieto lisättiin
    (let [tehtava (hae-tehtava id-portaiden-talvihuolto @oulun-maanteiden-hoitourakan-2019-2024-id tehtavamaarat-lisaa)]
      (is (= (get-in tehtava [:suunnitellut-maarat 2020]) 88.8M) "Lisäys lisäsi määrän."))

    ;; aluetieto muuttui
    (let [tehtava (hae-tehtava id-ise-rampit @oulun-maanteiden-hoitourakan-2019-2024-id tehtavamaarat-lisaa)]
      (is (= (get-in tehtava [:suunnitellut-maarat 2020]) 666M) "Lisäys lisäsi muuttuneen aluemaaran."))

    ;; uuden hoitokauden lisäys
    #_(is (= (count hoitokausi-2022-lisaa) 115) "Uuden hoitokauden hierarkiassa palautuu oikea määrä tehtäviä.")
    (is (= (count hoitokausi-2022) 2) "Uudet rivit lisättiin oikealle hoitokaudelle.")
    (let [tehtava (hae-tehtava id-portaiden-talvihuolto @oulun-maanteiden-hoitourakan-2019-2024-id hoitokausi-2022-lisaa)]
      (is (and
            (contains? (:suunnitellut-maarat tehtava) 2022)
            (=
              (get-in tehtava [:suunnitellut-maarat 2022]) 6.66M)) "Uuden hoitokauden tiedot palautettiin hierarkiassa."))
    (is (= (:maara (first (filter #(= id-opastustaulut (:tehtava-id %)) hoitokausi-2022))) 999M) "Uuden hoitokauden tehtävässä on oikea määrä.")
    (is (= (:maara (first (filter #(= id-opastustaulut (:tehtava-id %)) hoitokausi-2020))) 111M) "Uuden hoitokauden lisäys ei päivittänyt vanhaa hoitokautta.")))



(deftest tallenna-tehtavamaarat-virhekasittely-testi
  (is (thrown? RuntimeException (kutsu-palvelua (:http-palvelin jarjestelma) :tallenna-tehtavamaarat
                                  +kayttaja-jvh+ {:urakka-id @oulun-alueurakan-2014-2019-id
                                                  :hoitokauden-alkuvuosi 2022
                                                  :tehtavamaarat uudet-tehtavat})) "Hoidon urakassa ei tallenneta tehtävä- ja määräluetteloa.")

  (is (thrown? RuntimeException (kutsu-palvelua (:http-palvelin jarjestelma) :tallenna-tehtavamaarat
                                  +kayttaja-jvh+ {:urakka-id @oulun-alueurakan-2014-2019-id
                                                  :hoitokauden-alkuvuosi 2022
                                                  :tehtavamaarat virheellinen-tehtava})) "Vain validit tehtävät voi tallentaa."))

(def odotetut-tehtavamaarien-nimet-ja-tehtavien-lukumaarat
  [{:nimi "1.0 TALVIHOITO"
    :sopimus-tallennettu nil
    :tehtavien-lkm 32}
   {:nimi "2.1 LIIKENNEYMPÄRISTÖN HOITO / Liikennemerkkien, liikenteen ohjauslaitteiden ja reunapaalujen hoito sekä uusiminen"
    :sopimus-tallennettu nil
    :tehtavien-lkm 9}
   {:nimi "2.2 LIIKENNEYMPÄRISTÖN HOITO / Tie-, levähdys- ja liitännäisalueiden puhtaanapito ja kalusteiden hoito"
    :sopimus-tallennettu nil
    :tehtavien-lkm 6}
   {:nimi "2.3 LIIKENNEYMPÄRISTÖN HOITO / Viheralueiden hoito"
    :sopimus-tallennettu nil
    :tehtavien-lkm 1}
   {:nimi "2.4 LIIKENNEYMPÄRISTÖN HOITO / Kuivatusjärjestelmän kaivojen, putkistojen ja pumppaamoiden hoito"
    :sopimus-tallennettu nil
    :tehtavien-lkm 1}
   {:nimi "2.7 LIIKENNEYMPÄRISTÖN HOITO / Päällystettyjen teiden sorapientareen kunnossapito"
    :sopimus-tallennettu nil
    :tehtavien-lkm 4}
   {:nimi "2.8 LIIKENNEYMPÄRISTÖN HOITO / Siltojen ja laitureiden hoito"
    :sopimus-tallennettu nil
    :tehtavien-lkm 2}
   {:nimi "3 SORATEIDEN HOITO"
    :sopimus-tallennettu nil
    :tehtavien-lkm 9}
   {:nimi "4 PÄÄLLYSTEIDEN PAIKKAUS"
    :sopimus-tallennettu nil
    :tehtavien-lkm 12}
   {:nimi "6.1 YLLÄPITO / Rumpujen uusiminen"
    :sopimus-tallennettu nil
    :tehtavien-lkm 8}
   {:nimi "6.2 YLLÄPITO / Avo-ojien kunnossapito"
    :sopimus-tallennettu nil
    :tehtavien-lkm 8}
   {:nimi "7 KORVAUSINVESTOINTI"
    :sopimus-tallennettu nil
    :tehtavien-lkm 1}
   {:nimi "8 MUUTA"
    :sopimus-tallennettu nil
    :tehtavien-lkm 9}])

(deftest tehtavahierarkian-haku-maarineen-testi
  (kutsu-palvelua (:http-palvelin jarjestelma)
    :tallenna-tehtavamaarat +kayttaja-jvh+ {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                                            :nykyinen-hoitokausi 2022
                                            :tehtavamaarat uuden-hoitokauden-tehtavat})
  (let [tehtavat-ja-maarat (kutsu-palvelua
                             (:http-palvelin jarjestelma)
                             :hae-mhu-suunniteltavat-tehtavat
                             +kayttaja-jvh+
                             {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                              :hoitokauden-alkuvuosi 2020})
        nimet-ja-sopimus-tallennettu (->> tehtavat-ja-maarat
                                       (mapv #(select-keys % [:nimi :sopimus-tallennettu :tehtavat]))
                                       (mapv #(assoc % :tehtavien-lkm (count (:tehtavat %))))
                                       (mapv #(dissoc % :tehtavat)))]
    (is (= nimet-ja-sopimus-tallennettu odotetut-tehtavamaarien-nimet-ja-tehtavien-lukumaarat) "Oikea olennainen sisältö tehtävämäärissä")
    (is (= (count tehtavat-ja-maarat) 13) "13 tehtävämääräryhmää")
    (is (true? (every? #(= 2020 (:hoitokauden-alkuvuosi %)) (filter #(not (nil? (:hoitokauden-alkuvuosi %))) tehtavat-ja-maarat))) "Palauttaa tehtavahiearkian määrineen vuodelle"))
  (let [tehtavat-ja-maarat-urakan-ulkopuolelta (kutsu-palvelua
                                                 (:http-palvelin jarjestelma)
                                                 :hae-mhu-suunniteltavat-tehtavat
                                                 +kayttaja-jvh+
                                                 {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                                                  :hoitokauden-alkuvuosi 2028})]

    (is (empty? (filter #(and
                           (not= 0 (:maara %))
                           (some? (:maara %))) tehtavat-ja-maarat-urakan-ulkopuolelta)) "Urakan ulkopuolella ei löydy määriä"))
  (let [tehtavat-ja-maarat-kaikki (kutsu-palvelua
                                    (:http-palvelin jarjestelma)
                                    :hae-mhu-suunniteltavat-tehtavat
                                    +kayttaja-jvh+
                                    {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                                     :hoitokauden-alkuvuosi :kaikki})]

    (is (true? (let [alue-tehtavat (filter
                                     #(some? (:sopimuksen-aluetieto-maara %))
                                     (apply concat (mapv :tehtavat tehtavat-ja-maarat-kaikki)))]

                 (and (some #(contains? (:sopimuksen-aluetieto-maara %) 2020) alue-tehtavat)
                   (some #(contains? (:sopimuksen-aluetieto-maara %) 2022) alue-tehtavat)))) "Palauttaa kaikki aluetieto tehtävät.")
    (is (true? (let [maara-tehtavat (filter
                                      #(some? (:sopimuksen-tehtavamaarat %))
                                      (apply concat (mapv :tehtavat tehtavat-ja-maarat-kaikki)))]

                 (and (some #(contains? (:sopimuksen-tehtavamaarat %) 2020) maara-tehtavat)
                   (some #(contains? (:sopimuksen-tehtavamaarat %) 2022) maara-tehtavat)))) "Palauttaa kaikki aluetieto tehtävät."))
  ;; Annetulla urakalla ei voi olla sopimustietoja, koska urakan id on aivan väärä
  (is (thrown? IllegalArgumentException (kutsu-palvelua
                                          (:http-palvelin jarjestelma)
                                          :hae-mhu-suunniteltavat-tehtavat
                                          +kayttaja-jvh+
                                          {:urakka-id 904569045
                                           :hoitokauden-alkuvuosi 2020})) "Urakkaa ei löydy.")
  ;; Muutakin pielessä, kuin urakan id
  (is (thrown? IllegalArgumentException (kutsu-palvelua
                                          (:http-palvelin jarjestelma)
                                          :hae-mhu-suunniteltavat-tehtavat
                                          +kayttaja-jvh+
                                          {})) "Virhe jos ei parametria"))

(deftest tallenna-sopimuksen-tehtavamaara-testi
  (let [vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :tallenna-sopimuksen-tehtavamaara
                  +kayttaja-jvh+
                  {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                   :tehtava-id id-yksityisten-rumpujen
                   :samat-maarat-vuosittain? true
                   :hoitovuosi 2021
                   :maara 1234M})
        vastaus-2021 (nth vastaus 2) ;; Tallennus palauttaa kaikkien vuosien tehtävät, joten otetaan niistä vuodelle 2021 osuva
        odotettu {::urakka/id 35
                  ::toimenpidekoodi/id id-yksityisten-rumpujen
                  ::tm-domain/maara 1234M
                  ::tm-domain/hoitovuosi 2021
                  ::muokkaustiedot/muokkaaja-id (:id +kayttaja-jvh+)}]
    (is (=
          (dissoc vastaus-2021 ::muokkaustiedot/muokattu ::tm-domain/sopimus-tehtavamaara-id)
          odotettu))))

(deftest muokkaa-sopimuksen-tehtavamaaraa-testi
  (let [muokattava (kutsu-palvelua (:http-palvelin jarjestelma)
                     :tallenna-sopimuksen-tehtavamaara
                     +kayttaja-jvh+
                     {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                      :tehtava-id id-suolaus
                      :hoitovuosi 2022
                      :maara 1234M})
        muokattu (kutsu-palvelua (:http-palvelin jarjestelma)
                   :tallenna-sopimuksen-tehtavamaara
                   +kayttaja-jvh+
                   {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                    :tehtava-id id-suolaus
                    :samat-maarat-vuosittain? false
                    :hoitovuosi 2022
                    :maara 9001M})
        muokattu-2022 (first muokattu) ;; Tallennus palauttaa kaikkien vuosien tehtävät, joten otetaan niistä vuodelle 2022 osuva
        odotettu {::urakka/id 35
                  ::toimenpidekoodi/id id-suolaus
                  ::tm-domain/maara 9001M
                  ::tm-domain/hoitovuosi 2022
                  ::muokkaustiedot/muokkaaja-id (:id +kayttaja-jvh+)}]
    (is (=
          (dissoc muokattu-2022 ::muokkaustiedot/muokattu ::tm-domain/sopimus-tehtavamaara-id)
          odotettu))
    (is (=
          (::tm-domain/sopimus-tehtavamaara-id muokattava)
          (::tm-domain/sopimus-tehtavamaara-id muokattu)))))

(deftest sopimuksen-tehtavamaara-vaara-tehtava-testi
  (let [vastaus (try (kutsu-palvelua (:http-palvelin jarjestelma)
                       :tallenna-sopimuksen-tehtavamaara
                       +kayttaja-jvh+
                       {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                        :tehtava-id 666
                        :maara 1234M})
                  (catch Exception e e))]
    (is (= IllegalArgumentException (type vastaus)))
    (is (= "Tehtävälle 666 ei voi antaa sopimuksessa määrätietoja." (ex-message vastaus)))))

(deftest sopimuksen-tehtavamaara-vaara-urakka-testi
  (let [kemin-alueurakka-id @kemin-alueurakan-2019-2023-id
        vastaus (try (kutsu-palvelua (:http-palvelin jarjestelma)
                       :tallenna-sopimuksen-tehtavamaara
                       +kayttaja-jvh+
                       {:urakka-id kemin-alueurakka-id
                        :tehtava-id id-suolaus
                        :maara 1234M})
                  (catch Exception e e))]
    (is (= IllegalArgumentException (type vastaus)))
    (is (=
          (str "Urakka " kemin-alueurakka-id " on tyyppiä: :paallystys. "
            "Urakkatyypissä ei ole sopimuksella tehtävä- ja määräluettelon tietoja.")
          (ex-message vastaus)))))

(deftest sopimuksen-tehtavamaarat-haku-test
  (let [vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-mhu-suunniteltavat-tehtavat
                  +kayttaja-jvh+
                  {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                   :hoitokauden-alkuvuosi :kaikki})
        odotettuja-tehtavia #{id-opastustaulut id-palteiden-poisto id-ib-rampit id-K2 id-III id-katupolyn-sidonta id-soratoiden-polynsidonta id-id-ohituskaistat}
        loydetyt-tehtavat (set
                            (map :id
                              (filter
                                #(or (not (nil? (:sopimuksen-tehtavamaarat %)))
                                   (not (nil? (:sopimuksen-aluetieto-maara %))))
                                (mapcat :tehtavat vastaus))))
        hae-tehtavan-maara-fn (fn [tehtava vuosi]
                                (let [oikea-tehtava
                                      (first
                                        (filter
                                          (fn [r]
                                            (= tehtava (:id r)))
                                          (mapcat :tehtavat vastaus)))]
                                  (if (:aluetieto? oikea-tehtava)
                                    (get (:sopimuksen-aluetieto-maara oikea-tehtava) vuosi)
                                    (get (:sopimuksen-tehtavamaarat oikea-tehtava) vuosi))))]
    (is (set/subset? odotettuja-tehtavia loydetyt-tehtavat) "Kaikkien odotettujen tehtävien pitäisi olla mukana kirjatuissa sopimuksen tehtävämäärissä.")
    (is (= 25000M (hae-tehtavan-maara-fn id-opastustaulut 2019)))
    (is (= 500M (hae-tehtavan-maara-fn id-III 2019)))
    (is (= 10000M (hae-tehtavan-maara-fn id-katupolyn-sidonta 2020)))
    (is (= 1000M (hae-tehtavan-maara-fn id-K2 2019)))))

(deftest poista-sopimuksen-tehtavamaara-testi
  (let [urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
        tehtava-id (ffirst (q "SELECT id FROM tehtava WHERE nimi = 'Opastustaulun/-viitan uusiminen tukirakenteineen (sis. liikennemerkkien poistamisia)';"))
        maara-ennen (ffirst (q "SELECT count(*) FROM sopimus_tehtavamaara WHERE urakka = " urakka-id))
        _ (kutsu-palvelua (:http-palvelin jarjestelma)
            :tallenna-sopimuksen-tehtavamaara
            +kayttaja-jvh+
            {:urakka-id urakka-id
             :tehtava-id tehtava-id
             :samat-maarat-vuosittain? false
             :hoitovuosi 2021
             :maara nil})
        maara-jalkeen (ffirst (q "SELECT count(*) FROM sopimus_tehtavamaara WHERE urakka = " urakka-id))]
    (is (= maara-ennen (inc maara-jalkeen)) "Poistaminen poistaa vain yhden rivin")))

(deftest tehtavamaaran-poistaminen-ilman-urakkaidta-ei-mahdollinen
  (let [tehtava-id (ffirst (q "SELECT id FROM tehtava WHERE nimi = 'Opastustaulun/-viitan uusiminen tukirakenteineen (sis. liikennemerkkien poistamisia)';"))]
    (is (thrown? IllegalArgumentException
          (kutsu-palvelua (:http-palvelin jarjestelma)
            :tallenna-sopimuksen-tehtavamaara
            +kayttaja-jvh+
            {:urakka-id nil
             :tehtava-id tehtava-id
             :samat-maarat-vuosittain? false
             :hoitovuosi 2021
             :maara nil})))))


(deftest hae-tehtavaryhman-tehtavat-urakalle-testi
  (testing "Tehtäväryhmän tehtävien haku onnistuu"
    (let [tehtavaryhmat (kutsu-palvelua (:http-palvelin jarjestelma)
                          :tehtavaryhmat-ja-toimenpiteet
                          +kayttaja-jvh+
                          {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id})
          ;; Otetaan ensimmäinen tehtäväryhmä testausta varten
          tehtavaryhma-id (:tehtavaryhma-id (first tehtavaryhmat))
          tehtavat (kutsu-palvelua (:http-palvelin jarjestelma)
                     :hae-tehtavaryhman-tehtavat-urakalle
                     +kayttaja-jvh+
                     {:urakka-id @oulun-maanteiden-hoitourakan-2019-2024-id
                      :tehtavaryhma-id tehtavaryhma-id})
          db-tehtavien-lkm (ffirst (q (str "SELECT count(*) FROM tehtava t
                                                        WHERE t.tehtavaryhma = " tehtavaryhma-id "
                                                        AND t.\"maaramitattava?\" is true
                                                        AND t.\"mhu-tehtava?\" is true
                                                        AND t.poistettu is not true 
                                                        AND t.piilota is not true;")))]

      (is (vector? tehtavat) "Palauttaa vektorin tehtäviä")
      (is (= (count tehtavat) db-tehtavien-lkm) "Palauttaa oikean määrän tehtäviä")
      (is (every? #(contains? % :id) tehtavat) "Jokaisella tehtävällä on id")
      (is (every? #(contains? % :nimi) tehtavat) "Jokaisella tehtävällä on nimi")
      (is (every? #(true? (:maaramitattava? %)) tehtavat) "Jokaisella palautetulla tehtävällä maaramitattava? on true")))

  (testing "Virheellinen urakka-id heittää poikkeuksen"
    (is (thrown? IllegalArgumentException
          (kutsu-palvelua (:http-palvelin jarjestelma)
            :hae-tehtavaryhman-tehtavat-urakalle
            +kayttaja-jvh+
            {:tehtavaryhma-id 1})) "Urakka-id:n puuttuminen aiheuttaa poikkeuksen")))

(deftest hae-tehtavamaarien-lukitukset-testi
  (let [db (:db jarjestelma)
        urakka-id (hae-urakan-id-nimella "POP MHU Suomussalmi 2024-2029")
        hoitovuosi 2024
        kayttaja-id (:id +kayttaja-jvh+)]
    (paatos-kyselyt/tee-tavoitehinnan-muutospaatos
      db {:urakkaid urakka-id
          :hoitokauden_alkuvuosi hoitovuosi
          :tavoitehinta 1
          :kattohinta 1
          :muokkaa_kattohinta false
          :luoja kayttaja-id}
      kayttaja-id)
    (is (= [hoitovuosi]
          (:lukitut-hoitovuodet
            (kutsu-palvelua (:http-palvelin jarjestelma)
              :hae-mhu-tehtavamaarien-lukitukset
              +kayttaja-jvh+
              {:urakka-id urakka-id})))
      "Palvelu palauttaa päätöksellä lukitun vuoden, mutta ei lukitse muita hoitovuosia")))

(deftest vhu-tehtavaryhmat-eivat-toistu-ja-tehtavan-hinta-rajoittuu-sopimukseen-ja-hoitokauteen
  (let [db (:db jarjestelma)
        urakka-id (hae-urakan-id-nimella "Rentoselän urakka")
        hoitokausi [(pvm/vesivaylien-hoitokauden-alkupvm 2024)
                    (pvm/vesivaylien-hoitokauden-loppupvm 2025)]
        toinen-hoitokausi [(pvm/vesivaylien-hoitokauden-alkupvm 2023)
                           (pvm/vesivaylien-hoitokauden-loppupvm 2024)]
        sopimus-id (:id (first (sopimukset-kyselyt/hae-urakan-paasopimus db urakka-id)))
        toinen-sopimus-id @oulun-alueurakan-2005-2010-paasopimuksen-id
        tehtavaryhmat (tehtavaryhmat-ja-toimenpiteet db +kayttaja-jvh+ {:urakka-id urakka-id})
        tehtavaryhma-id (:tehtavaryhma-id (first tehtavaryhmat))
        tehtava (first (hae-tehtavaryhman-tehtavat-urakalle
                         db +kayttaja-jvh+
                         {:urakka-id urakka-id
                          :tehtavaryhma-id tehtavaryhma-id
                          :valittu-hoitokausi hoitokausi}))
        alku (konversio/sql-date (first hoitokausi))
        loppu (konversio/sql-date (second hoitokausi))
        toinen-alku (konversio/sql-date (first toinen-hoitokausi))
        toinen-loppu (konversio/sql-date (second toinen-hoitokausi))
        hinta-parametrit {:maara 10M
                          :yksikko "kpl"
                          :arvioitu_kustannus 100M
                          :kayttaja (:id +kayttaja-jvh+)
                          :kuukausi nil
                          :vuosi nil
                          :urakka urakka-id
                          :sopimus sopimus-id
                          :tehtava (:id tehtava)}]
    (yksikkohintaiset-kyselyt/lisaa-urakan-yksikkohintainen-tyo<!
      db (assoc hinta-parametrit :yksikkohinta 12.3456M :alkupvm alku :loppupvm loppu :indeksi_kaytossa false :indeksikorjattu_yksikkohinta 12.3456M))
    (yksikkohintaiset-kyselyt/lisaa-urakan-yksikkohintainen-tyo<!
      db (assoc hinta-parametrit :yksikkohinta 98.7654M :alkupvm toinen-alku :loppupvm toinen-loppu :indeksi_kaytossa false :indeksikorjattu_yksikkohinta 98.7654M))
    (yksikkohintaiset-kyselyt/lisaa-urakan-yksikkohintainen-tyo<!
      db (assoc hinta-parametrit
           :sopimus toinen-sopimus-id
           :yksikkohinta 87.6543M
           :alkupvm alku
           :loppupvm loppu
           :indeksi_kaytossa false
           :indeksikorjattu_yksikkohinta 87.6543M))
    (let [ryhmat-uudelleen (tehtavaryhmat-ja-toimenpiteet db +kayttaja-jvh+ {:urakka-id urakka-id})
          ryhma-idt (map :tehtavaryhma-id ryhmat-uudelleen)
          tehtavat (hae-tehtavaryhman-tehtavat-urakalle
                     db +kayttaja-jvh+
                     {:urakka-id urakka-id
                      :tehtavaryhma-id tehtavaryhma-id
                      :valittu-hoitokausi hoitokausi})
          valittu-tehtava (first (filter #(= (:id %) (:id tehtava)) tehtavat))]
      (is (= (count ryhma-idt) (count (distinct ryhma-idt))) "VHU-tehtäväryhmä näkyy alasvedossa vain kerran")
      (is (= 1 (count (filter #(= (:id %) (:id tehtava)) tehtavat))) "Tehtävä ei kahdennu eri hoitokausien hintariveistä")
      (is (= 12.3456M (:yksikkohinta valittu-tehtava)) "Tehtävän hinta haetaan valitulta hoitokaudelta")
      (is (every? (fn [rivi]
                    (= 1 (ffirst (q (str "SELECT count(*) FROM tehtava "
                                      "WHERE id = " (:id rivi)
                                      " AND \"vhu-tehtava?\" IS TRUE "
                                      "AND poistettu IS NOT TRUE "
                                      "AND piilota IS NOT TRUE")))))
            tehtavat)
        "Vain aktiiviset VHU-tehtävät palautetaan"))))
