(ns harja.palvelin.palvelut.urakkatilanne.kojelauta-test
  (:require [clojure.string :as str]
            [clojure.test :refer :all]
            [com.stuartsierra.component :as component]

            [harja.pvm :as pvm]
            [harja.domain.tieturvallisuuspeitto :as peitto-domain]
            [harja [testi :refer :all]]
            [harja.kyselyt.kojelauta :as kojelauta-kyselyt]
            [harja.kyselyt.tieturvallisuuspeitto-kyselyt :as tieturvallisuuspeitto-kyselyt]
            [harja.kyselyt.urakat :as urakka-kyselyt]
            [harja.kyselyt.paatos-kyselyt :as paatos-kyselyt]
            [harja.palvelin.komponentit.tietokanta :as tietokanta]
            [harja.palvelin.palvelut.urakkatilanne.kojelauta :as kojelauta]
            [harja.palvelin.palvelut.budjettisuunnittelu :as budjettisuunnittelu]
            [harja.palvelin.palvelut.valikatselmus.paatos-apurit :as paatos-apurit]))


(defn jarjestelma-fixture [testit]
  (alter-var-root #'jarjestelma
    (fn [_]
      (component/start
        (component/system-map
          :db (tietokanta/luo-tietokanta testitietokanta)
          :db-replica (tietokanta/luo-tietokanta testitietokanta)
          :http-palvelin (testi-http-palvelin)
          :urakkatilanne (component/using
                           (kojelauta/->KojelautaHallinta)
                           [:http-palvelin :db-replica])))))
  (testit)
  (alter-var-root #'jarjestelma component/stop))

(use-fixtures :each (compose-fixtures
                      jarjestelma-fixture
                      urakkatieto-fixture))

;; Helpperit
(defn tallenna-lupauspaatos [urakka-id tyyppi luvatut-pisteet toteutuneet-pisteet]
  (let [urakan-tiedot (first (urakka-kyselyt/hae-urakka (:db jarjestelma) {:id urakka-id}))
        urakan-parametrit (first (urakka-kyselyt/hae-urakan-parametrit (:db jarjestelma) {:urakkaid urakka-id}))
        indeksi (:indeksi urakan-tiedot)
        kayttajaid (:id +kayttaja-jvh+)
        hoitokauden-alkuvuosi 2024
        tavoitehinta 5M
        tarjous-tavoitehinta 5M
        lupausbonus (if (> toteutuneet-pisteet luvatut-pisteet) 100M nil)
        lupaussanktio (if (> toteutuneet-pisteet luvatut-pisteet) nil 100M)
        paatos-pvm (pvm/->pvm "12.05.2024")
        indeksikorotus (paatos-apurit/laske-indeksikorotus-lupaukselle (:db jarjestelma) urakka-id
                         paatos-pvm indeksi (if lupausbonus lupausbonus lupaussanktio) false)
        lupaussanktio nil
        bonusprosentti (:lupauspaatoksen_bonusprosentti urakan-parametrit)
        sanktioprosentti (:lupauspaatoksen_sanktioprosentti urakan-parametrit)
        erilliskustannus-id 1
        sanktio-id 1
        lupauspaatos (paatos-apurit/lupauspaatos urakka-id hoitokauden-alkuvuosi tyyppi tavoitehinta tarjous-tavoitehinta luvatut-pisteet toteutuneet-pisteet
                       lupausbonus lupaussanktio bonusprosentti sanktioprosentti indeksi indeksikorotus erilliskustannus-id sanktio-id kayttajaid)

        _ (paatos-kyselyt/tee-lupauspaatos (:db jarjestelma) lupauspaatos)]))

(deftest kaikki-mhut-kojelautaan-hk-alkuvuosi-2024
  (let [vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                          :hoitokauden-alkuvuosi 2024
                                                          :urakka-idt nil
                                                          :evk-idt #{}})]
    (is (every? #(integer? (:id %)) vastaus))
    (is (every? #(string? (:nimi %)) vastaus))
    (is (every? #(integer? (:hoitokauden_alkuvuosi %)) vastaus))
    (is (every? #(integer? (:evk_id %)) vastaus))
    (is (every? #(map? (:ks_tila %)) vastaus))
    (is (= 10 (count vastaus)) "Urakoiden lukumäärä")))

(deftest kaikki-mhut-kojelautaan-hk-alkuvuosi-2024-vajaa-kayttooikeus-throwaa
  ;; Urakanvalvojan pitää nähdä
  (let [vastaus-urakanvalvojalle (kutsu-palvelua (:http-palvelin jarjestelma)
                                   :hae-urakat-kojelautaan
                                   +kayttaja-tero+
                                   {:urakkatyyppi :hoito
                                    :hoitokauden-alkuvuosi 2024
                                    :urakka-idt nil
                                    :evk-idt #{}})
        vastaus-ely-paakayttajalle (kutsu-palvelua (:http-palvelin jarjestelma)
                                     :hae-urakat-kojelautaan
                                     (ely-paakayttaja)
                                     {:urakkatyyppi :hoito
                                      :hoitokauden-alkuvuosi 2024
                                      :urakka-idt nil
                                      :evk-idt #{}})]
    (is (= 10 (count vastaus-urakanvalvojalle)) "Urakanvalvoja näkee")
    (is (= 10 (count vastaus-ely-paakayttajalle)) "ELY:n Pääkäyttäjä näkee"))

  ;; Urakoitsijalle ei tässä vaiheessa näytetä (myöh. suunnitelma avata oman urakan osalta)
  (is (thrown? Exception (kutsu-palvelua (:http-palvelin jarjestelma)
                           :hae-urakat-kojelautaan
                           +kayttaja-urakan-vastuuhenkilo+
                           {:urakkatyyppi :hoito
                            :hoitokauden-alkuvuosi 2015
                            :urakka-idt nil
                            :evk-idt #{}})) "Ei oikeutta, poikkeus heitetään")

  ;; Urakoitsijan Laadunvalvojakaan ei ainakaan vielä saa nähdä asioita
  (is (thrown? Exception (kutsu-palvelua (:http-palvelin jarjestelma)
                           :hae-urakat-kojelautaan
                           kemin-alueurakan-2019-2023-laadunvalvoja
                           {:urakkatyyppi :hoito
                            :hoitokauden-alkuvuosi 2020
                            :urakka-idt #{@kemin-alueurakan-2019-2023-id}
                            :evk-idt #{}})) "Ei oikeutta, poikkeus heitetään")

  ;; myöskään urakoitsijan pääkäyttäjälle ei palauteta tietoa
  (is (thrown? Exception (kutsu-palvelua (:http-palvelin jarjestelma)
                           :hae-urakat-kojelautaan
                           kemin-alueurakan-2019-2023-paakayttaja
                           {:urakkatyyppi :hoito
                            :hoitokauden-alkuvuosi 2020
                            :urakka-idt #{@kemin-alueurakan-2019-2023-id}
                            :evk-idt #{}})) "Ei oikeutta, poikkeus heitetään"))

(deftest kaikki-mhut-kojelautaan-hk-alkuvuosi-2005-ei-palauta-yhtaan
  (let [vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                          :hoitokauden-alkuvuosi 2005
                                                          :urakka-idt nil
                                                          :evk-idt #{}})]

    (is (= 0 (count vastaus)) "Urakoiden lukumäärä")))

(deftest kaikki-pop-elyn-mhut-kojelautaan-hk-alkuvuosi-2024
  (let [psu-evk-id @pohjois-suomen-evk-id
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                          :hoitokauden-alkuvuosi 2024
                                                          :urakka-idt nil
                                                          :evk-idt #{psu-evk-id}})]
    (is (str/includes? vastaus "Iin MHU") "Iin MHU")
    (is (str/includes? vastaus "Raahen MHU") "Iin MHU")
    (is (str/includes? vastaus "MHU Suomussalmi") "Iin MHU")

    (is (= 4 (count vastaus)) "Urakoiden lukumäärä")))

(deftest kojelautaan-usealla-evkn-suodatuksella
  (let [psu-evk-id @pohjois-suomen-evk-id
        lapin-evk-id (ffirst (q "SELECT id FROM organisaatio WHERE nimi = 'Lappi' AND tyyppi = 'elinvoimakeskus'"))
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                          :hoitokauden-alkuvuosi 2024
                                                          :urakka-idt nil
                                                          :evk-idt #{psu-evk-id lapin-evk-id}})
        psu-vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                      :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                              :hoitokauden-alkuvuosi 2024
                                                              :urakka-idt nil
                                                              :evk-idt #{psu-evk-id}})
        lappi-vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                        :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                                :hoitokauden-alkuvuosi 2024
                                                                :urakka-idt nil
                                                                :evk-idt #{lapin-evk-id}})]

    (testing "Lapin EVK löytyy"
      (is (some? lapin-evk-id) "Lapin elinvoimakeskus löytyy kannasta"))

    (testing "Kaikki palautetut urakat kuuluvat valittuihin EVK:iin"
      (is (every? #(contains? #{psu-evk-id lapin-evk-id} (:evk_id %)) vastaus)
        "Jokaisen urakan evk_id on joko PSU tai Lappi"))

    (testing "Useamman EVK:n haku palauttaa enemmän kuin yksittäinen"
      (is (>= (count vastaus) (count psu-vastaus))
        "Kahden EVK:n haku palauttaa vähintään yhtä monta kuin PSU yksinään"))

    (testing "Kahden EVK:n erillisten hakujen summa vastaa yhdistettyä hakua"
      (is (= (count vastaus)
             (+ (count psu-vastaus) (count lappi-vastaus)))
        "Yhdistetyn haun lukumäärä = PSU + Lappi"))))

(deftest kojelautaan-tyhja-evk-suodatus-palauttaa-kaikki
  (let [vastaus-tyhjalla (kutsu-palvelua (:http-palvelin jarjestelma)
                           :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                                   :hoitokauden-alkuvuosi 2024
                                                                   :urakka-idt nil
                                                                   :evk-idt #{}})
        vastaus-nililla (kutsu-palvelua (:http-palvelin jarjestelma)
                          :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                                  :hoitokauden-alkuvuosi 2024
                                                                  :urakka-idt nil
                                                                  :evk-idt nil})]
    (testing "Tyhjä EVK-set palauttaa kaikki urakat"
      (is (= (count vastaus-tyhjalla) (count vastaus-nililla))
        "Tyhjä set ja nil tuottavat saman tuloksen")
      (is (pos? (count vastaus-tyhjalla))
        "Tyhjä EVK-suodatus palauttaa urakoita"))))

(deftest vain-iin-mhu-kojelautaan-hk-alkuvuosi-2024
  (let [iin-mhu-urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                          :hoitokauden-alkuvuosi 2024
                                                          :urakka-idt [iin-mhu-urakka-id]
                                                          :evk-idt #{}})]
    (is (= (:indeksikerroin (first vastaus)) 1.298) "Indeksikerroin palautuu oikein")
    (is (false? (:tieturvallisuuspeitto_vaatimus (first vastaus))))
    (is (str/includes? vastaus "Iin MHU") "Iin MHU")
    (is (= 1 (count vastaus)) "Urakoiden lukumäärä")))

(deftest valtakunnallisten-valitavoitteiden-maarat-nousevat-kojelautaan
  (let [urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        valtakunnallinen-id (ffirst (q "SELECT id FROM valitavoite
                                        WHERE urakka IS NULL
                                          AND takaraja IS NOT NULL
                                        ORDER BY id
                                        LIMIT 1"))]
    (try
      (i (format
           "INSERT INTO valitavoite
              (urakka, nimi, takaraja, valmis_pvm, valtakunnallinen_valitavoite, poistettu)
            VALUES
              (%s, 'Kojelauta ajoissa', DATE '2025-03-01', DATE '2025-03-01', %s, false),
              (%s, 'Kojelauta myohassa', DATE '2025-04-01', DATE '2025-04-02', %s, false),
              (%s, 'Kojelauta kesken', DATE '2025-05-01', NULL, %s, false),
              (%s, 'Kojelauta tuleva', DATE '2099-01-01', NULL, %s, false),
              (%s, 'Kojelauta poistettu', DATE '2025-06-01', NULL, %s, true),
              (%s, 'Kojelauta ilman takarajaa', NULL, NULL, %s, false),
              (%s, 'Kojelauta paikallinen', DATE '2025-07-01', NULL, NULL, false)"
           urakka-id valtakunnallinen-id
           urakka-id valtakunnallinen-id
           urakka-id valtakunnallinen-id
           urakka-id valtakunnallinen-id
           urakka-id valtakunnallinen-id
           urakka-id valtakunnallinen-id
           urakka-id))
      (let [vastaus (kutsu-palvelua
                      (:http-palvelin jarjestelma)
                      :hae-urakat-kojelautaan
                      +kayttaja-jvh+
                      {:urakkatyyppi :hoito
                       :hoitokauden-alkuvuosi 2024
                       :urakka-idt #{urakka-id}
                       :evk-idt #{}})
            rivi (first vastaus)]
        (is (= 3 (:valitavoitteet_eraantyneet rivi)))
        (is (= 1 (:valitavoitteet_toteutuneet rivi))))
      (finally
        (u (str "DELETE FROM valitavoite
                 WHERE urakka = " urakka-id
             " AND nimi LIKE 'Kojelauta %'"))))))

(deftest tieturvallisuuspeiton-kooste-kayttaa-jaksojen-summia-ja-uutta-versiota
  (let [urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        kayttaja-id (:id +kayttaja-jvh+)]
    (try
      (i (format
           "INSERT INTO tieturvallisuuden_tarkastuspeitto
              (urakka, jakso_alku, jakso_loppu,
               vaadittu_pituus, tarkka_pituus, toleroitu_pituus,
               tarkka_pois_suljettu_pituus, toleroitu_pois_suljettu_pituus,
               tarkastuksia, api_tarkastuksia, ui_tarkastuksia,
               puutteellisia_tarkastuksia, laskennan_tila,
               laskentaversio, verkko_luotu, luoja, muokkaaja)
            VALUES
              (%s, TIMESTAMP '2024-10-01', TIMESTAMP '2024-10-15',
               1000, 800, 900, 0, 0, 1, 1, 0, 0, 'valmis',
               1, TIMESTAMP '2024-09-30', %s, %s),
              (%s, TIMESTAMP '2024-10-01', TIMESTAMP '2024-10-15',
               2000, 1000, 1500, 0, 0, 2, 1, 1, 0, 'valmis',
               2, TIMESTAMP '2024-09-30', %s, %s),
              (%s, TIMESTAMP '2024-10-15', TIMESTAMP '2024-10-29',
               1000, 800, 900, 100, 200, 1, 1, 0, 1, 'puutteellinen',
               2, TIMESTAMP '2024-09-30', %s, %s)"
           urakka-id kayttaja-id kayttaja-id
           urakka-id kayttaja-id kayttaja-id
           urakka-id kayttaja-id kayttaja-id))
      (let [rivi (first
                   (kutsu-palvelua
                     (:http-palvelin jarjestelma)
                     :hae-urakat-kojelautaan
                     +kayttaja-jvh+
                     {:urakkatyyppi :hoito
                      :hoitokauden-alkuvuosi 2024
                      :urakka-idt #{urakka-id}
                      :evk-idt #{}}))]
        (is (= 3000M (:tieturvallisuuspeitto_vaadittu_pituus rivi)))
        (is (true? (:tieturvallisuuspeitto_vaatimus rivi)))
        (is (= 1800M (:tieturvallisuuspeitto_tarkka_pituus rivi)))
        (is (= 2400M (:tieturvallisuuspeitto_toleroitu_pituus rivi)))
        (is (= "puutteellinen" (:tieturvallisuuspeitto_tila rivi)))
        (is (= 2 (:tieturvallisuuspeitto_jaksoja rivi))))
      (finally
        (u (str "DELETE FROM tieturvallisuuden_tarkastuspeitto
                 WHERE urakka = " urakka-id
             " AND jakso_alku IN (TIMESTAMP '2024-10-01', TIMESTAMP '2024-10-15')"))))))

(deftest kojelauta-nayttaa-peiton-kun-vain-osa-jaksoista-on-tyhjia
  (let [urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)]
    (try
      (i (format
           "INSERT INTO tieturvallisuuden_tarkastuspeitto
              (urakka, jakso_alku, jakso_loppu,
               vaadittu_pituus, tarkka_pituus, toleroitu_pituus,
               tarkka_pois_suljettu_pituus, toleroitu_pois_suljettu_pituus,
               tarkastuksia, api_tarkastuksia, ui_tarkastuksia,
               puutteellisia_tarkastuksia, laskennan_tila,
               laskentaversio, verkko_luotu, luoja, muokkaaja)
            VALUES
              (%s, TIMESTAMP '2024-10-01', TIMESTAMP '2024-10-15',
               1000, 500, 700, 0, 0, 1, 1, 0, 0, 'valmis',
               1, TIMESTAMP '2024-09-30', %s, %s),
              (%s, TIMESTAMP '2024-10-15', TIMESTAMP '2024-10-29',
               1000, 0, 0, 0, 0, 0, 0, 0, 0, 'ei-tarkastuksia',
               1, TIMESTAMP '2024-09-30', %s, %s)"
           urakka-id (:id +kayttaja-jvh+) (:id +kayttaja-jvh+)
           urakka-id (:id +kayttaja-jvh+) (:id +kayttaja-jvh+)))
      (let [rivi (first
                   (kutsu-palvelua
                     (:http-palvelin jarjestelma)
                     :hae-urakat-kojelautaan
                     +kayttaja-jvh+
                     {:urakkatyyppi :hoito
                      :hoitokauden-alkuvuosi 2024
                      :urakka-idt #{urakka-id}
                      :evk-idt #{}}))]
        (is (= "valmis" (:tieturvallisuuspeitto_tila rivi)))
        (is (= 1 (:tieturvallisuuspeitto_tyhjia_jaksoja rivi)))
        (is (= 2000M (:tieturvallisuuspeitto_vaadittu_pituus rivi))))
      (finally
        (u (str "DELETE FROM tieturvallisuuden_tarkastuspeitto
                 WHERE urakka = " urakka-id
             " AND jakso_alku IN (TIMESTAMP '2024-10-01', TIMESTAMP '2024-10-15')"))))))

(deftest kojelaudan-mittaririvien-liiketoimintasaannot
  (let [rivi {:id 123
              :valitavoitteet_eraantyneet 2
              :valitavoitteet_toteutuneet 2
              :tieturvallisuuspeitto_vaatimus true
              :tieturvallisuuspeitto_vaadittu_pituus 100M
              :tieturvallisuuspeitto_tarkka_pituus 50M
              :tieturvallisuuspeitto_toleroitu_pituus 75M
              :tieturvallisuuspeitto_tila "valmis"
              :tieturvallisuuspeitto_jaksoja 1}
        kutsu (fn [] (kojelauta/hae-urakat-kojelautaan
                       nil +kayttaja-jvh+ {:urakkatyyppi :hoito :hoitokauden-alkuvuosi 2024}))]
    (doseq [[virheellinen viesti data]
            [[(assoc rivi :valitavoitteet_toteutuneet 3)
              "Kojelaudan välitavoitemäärät ovat epäloogiset"
              {:eraantyneet 2 :toteutuneet 3 :urakka 123}]
             [(assoc rivi :tieturvallisuuspeitto_tila nil)
              "Kojelaudan tieturvallisuuspeiton pituusjoukko on puutteellinen"
              {:rivi (assoc rivi :tieturvallisuuspeitto_tila nil)}]
             [(assoc rivi :tieturvallisuuspeitto_jaksoja 0)
              "Kojelaudan tieturvallisuuspeiton jaksolukumäärä on virheellinen"
              {:jaksoja 0 :urakka 123}]
             [(assoc rivi :tieturvallisuuspeitto_tarkka_pituus 76M)
              "Kojelaudan tieturvallisuuspeiton invariantti rikkoutui"
              {:rivi (assoc rivi :tieturvallisuuspeitto_tarkka_pituus 76M)}]
             [(assoc rivi :tieturvallisuuspeitto_toleroitu_pituus 101M)
              "Kojelaudan tieturvallisuuspeiton invariantti rikkoutui"
              {:rivi (assoc rivi :tieturvallisuuspeitto_toleroitu_pituus 101M)}]]]
      (with-redefs [kojelauta-kyselyt/hae-hoidon-urakat-kojelautaan (fn [& _] [virheellinen])]
        (let [virhe (try (kutsu) nil (catch clojure.lang.ExceptionInfo e e))]
          (is (= viesti (some-> virhe ex-message)))
          (is (= data (ex-data virhe))))))
    (testing "Muotovirhe tarkistetaan kaikkien rivien osalta ennen liiketoimintasääntöjä"
      (with-redefs [kojelauta-kyselyt/hae-hoidon-urakat-kojelautaan
                    (fn [& _] [(assoc rivi :valitavoitteet_toteutuneet 3)
                               (dissoc rivi :tieturvallisuuspeitto_tila)])]
        (is (thrown-with-msg? clojure.lang.ExceptionInfo #"mittaririvi ei vastaa" (kutsu)))))
    (testing "Yhtäsuuret määrät ja puuttuva peitto hyväksytään"
      (let [puuttuva-peitto (assoc rivi :tieturvallisuuspeitto_vaadittu_pituus nil
                              :tieturvallisuuspeitto_tarkka_pituus nil
                              :tieturvallisuuspeitto_toleroitu_pituus nil
                              :tieturvallisuuspeitto_tila nil
                              :tieturvallisuuspeitto_jaksoja nil)]
        (with-redefs [kojelauta-kyselyt/hae-hoidon-urakat-kojelautaan (fn [& _] [rivi puuttuva-peitto])
                      budjettisuunnittelu/hae-urakoiden-indeksikertoimet (fn [& _] {})
                      kojelauta/hae-kaikki-mahdolliset-ja-tehdyt-paatokset-urakkatilanteeseen (fn [& _] {})]
          (is (= 2 (count (kutsu)))))))))

(deftest kojelauta-hylkaa-virheellisen-mittaririvin
  (with-redefs [kojelauta-kyselyt/hae-hoidon-urakat-kojelautaan
                (fn [_ parametrit]
                  (is (= peitto-domain/+peittolaskennan-kayttoonottopaiva+
                         (:peittolaskennan_kayttoonottopaiva parametrit)))
                  [{:valitavoitteet_eraantyneet 2
                    :valitavoitteet_toteutuneet 1
                    :tieturvallisuuspeitto_vaatimus true
                    :tieturvallisuuspeitto_vaadittu_pituus 100M
                    :tieturvallisuuspeitto_tarkka_pituus 50M
                    :tieturvallisuuspeitto_toleroitu_pituus 75M
                    :tieturvallisuuspeitto_jaksoja 1}])]
    (is (thrown-with-msg?
          clojure.lang.ExceptionInfo
          #"mittaririvi"
          (kojelauta/hae-urakat-kojelautaan
            nil
            +kayttaja-jvh+
            {:urakkatyyppi :hoito
             :hoitokauden-alkuvuosi 2024
             :urakka-idt nil
             :evk-idt #{}})))))

(defn- tallenna-laskentaversio!
  "Tallentaa saman laskentaversion tuloksen. Ensimmäinen kutsu lisää rivin, seuraavat päivittävät
   sen paikallaan, jolloin tieturvallisuuden_tarkastuspeitto_historia-trigger kopioi edellisen tuloksen."
  [urakka-id laskentaversio verkko-luotu-sql vaadittu muokattu-sql]
  (i (format
       "INSERT INTO tieturvallisuuden_tarkastuspeitto
          (urakka, jakso_alku, jakso_loppu,
           vaadittu_pituus, tarkka_pituus, toleroitu_pituus,
           tarkka_pois_suljettu_pituus, toleroitu_pois_suljettu_pituus,
           tarkastuksia, api_tarkastuksia, ui_tarkastuksia,
           puutteellisia_tarkastuksia, laskennan_tila,
           laskentaversio, verkko_luotu, luotu, muokattu, luoja, muokkaaja)
        VALUES
          (%s, TIMESTAMP '2024-10-01', TIMESTAMP '2024-10-15',
           %s, 0, 0, 0, 0, 1, 1, 0, 0, 'valmis',
           %s, %s, TIMESTAMP '2024-10-02 10:00:00', %s, %s, %s)
        ON CONFLICT (urakka, jakso_alku, laskentaversio) DO UPDATE
          SET vaadittu_pituus = EXCLUDED.vaadittu_pituus,
              verkko_luotu = EXCLUDED.verkko_luotu,
              muokattu = EXCLUDED.muokattu"
       urakka-id vaadittu laskentaversio verkko-luotu-sql muokattu-sql (:id +kayttaja-jvh+) (:id +kayttaja-jvh+))))

(defn- tyhjenna-peitto-testidata! [urakka-id]
  (u (str "DELETE FROM tieturvallisuuden_tarkastuspeitto_historia WHERE urakka = " urakka-id))
  (u (str "DELETE FROM tieturvallisuuden_tarkastuspeitto
           WHERE urakka = " urakka-id " AND jakso_alku = TIMESTAMP '2024-10-01'")))

(deftest tieturvallisuuspeiton-kooste-ja-erittely-valitsevat-saman-laskennan-uusimman-tuloksen
  (let [urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        parametrit {:hoitokauden-alkuvuosi 2024
                    :urakka-idt #{urakka-id}
                    :evk-idt #{}}]
    (try
      ;; Sama laskentaversio: ensin 2000 m vaadittu, sitten 1000 m. Uusin tulos on voimassa.
      (tallenna-laskentaversio! urakka-id 1 "TIMESTAMP '2024-09-30'" 2000 "TIMESTAMP '2024-10-02 10:00:00'")
      (tallenna-laskentaversio! urakka-id 1 "TIMESTAMP '2024-09-30'" 1000 "TIMESTAMP '2024-10-03 10:00:00'")
      (let [rivi (first
                   (kutsu-palvelua
                     (:http-palvelin jarjestelma)
                     :hae-urakat-kojelautaan
                     +kayttaja-jvh+
                     {:urakkatyyppi :hoito
                      :hoitokauden-alkuvuosi 2024
                      :urakka-idt #{urakka-id}
                      :evk-idt #{}}))
            erittely (kutsu-palvelua
                       (:http-palvelin jarjestelma)
                       :hae-tieturvallisuuspeiton-erittely
                       +kayttaja-jvh+
                       parametrit)]
        (is (= 1000M (:tieturvallisuuspeitto_vaadittu_pituus rivi)))
        (is (= 1 (count erittely)))
        (is (= 1 (:tarkastuksia (first erittely))))
        (is (= 1 (:laskentaversio (first erittely))))
        (is (= 1000M (:vaadittu-pituus (first erittely))))
        (is (= (java.sql.Timestamp/valueOf "2024-10-03 10:00:00")
               (:laskettu (first erittely)))))
      (finally
        (tyhjenna-peitto-testidata! urakka-id)))))

(deftest tieturvallisuuspeiton-erittely-nayttaa-edellisen-version-verkko-ajan-vertailuna
  (let [urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        parametrit {:hoitokauden-alkuvuosi 2024
                    :urakka-idt #{urakka-id}
                    :evk-idt #{}}]
    (try
      (tallenna-laskentaversio! urakka-id 1 "TIMESTAMP '2024-09-30 08:00:00'" 2000 "TIMESTAMP '2024-10-02 10:00:00'")
      (tallenna-laskentaversio! urakka-id 1 "TIMESTAMP '2024-10-04 08:00:00'" 1000 "TIMESTAMP '2024-10-04 10:00:00'")
      (let [erittely (kutsu-palvelua
                       (:http-palvelin jarjestelma)
                       :hae-tieturvallisuuspeiton-erittely
                       +kayttaja-jvh+
                       parametrit)
            rivi (first erittely)]
        (is (= 1 (count erittely)))
        (is (= 1000M (:vaadittu-pituus rivi)))
        (is (= (java.sql.Timestamp/valueOf "2024-10-04 08:00:00")
               (:verkko-luotu rivi)))
        (is (= (java.sql.Timestamp/valueOf "2024-09-30 08:00:00")
               (:edellinen-verkko-luotu rivi))))
      (finally
        (tyhjenna-peitto-testidata! urakka-id)))))

(deftest tieturvallisuuspeiton-erittely-vertailun-rajatapaukset
  (let [urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        parametrit {:hoitokauden-alkuvuosi 2024
                    :urakka-idt #{urakka-id}
                    :evk-idt #{}}
        erittely #(first (kutsu-palvelua
                           (:http-palvelin jarjestelma)
                           :hae-tieturvallisuuspeiton-erittely
                           +kayttaja-jvh+
                           parametrit))]
    (try
      ;; Ensimmäisellä tuloksella ei ole edellistä verkkoa.
      (tallenna-laskentaversio! urakka-id 1 "TIMESTAMP '2024-09-30 08:00:00'" 2000 "TIMESTAMP '2024-10-02 10:00:00'")
      (is (nil? (:edellinen-verkko-luotu (erittely))))
      ;; Jokainen uusi tulos vertaa aina edeltävään (toiseksi uusimpaan) tulokseen.
      (tallenna-laskentaversio! urakka-id 1 "TIMESTAMP '2024-10-02 08:00:00'" 1500 "TIMESTAMP '2024-10-02 11:00:00'")
      (tallenna-laskentaversio! urakka-id 1 "TIMESTAMP '2024-10-04 08:00:00'" 1000 "TIMESTAMP '2024-10-04 10:00:00'")
      (is (= 1000M (:vaadittu-pituus (erittely))))
      (is (= (java.sql.Timestamp/valueOf "2024-10-04 08:00:00") (:verkko-luotu (erittely))))
      (is (= (java.sql.Timestamp/valueOf "2024-10-02 08:00:00") (:edellinen-verkko-luotu (erittely))))
      ;; NULL-verkkoarvo uusimmalla tuloksella: ei virhettä, vertailu edelliseen tulokseen säilyy.
      (tallenna-laskentaversio! urakka-id 1 "NULL" 900 "TIMESTAMP '2024-10-05 10:00:00'")
      (is (nil? (:verkko-luotu (erittely))))
      (is (= (java.sql.Timestamp/valueOf "2024-10-04 08:00:00") (:edellinen-verkko-luotu (erittely))))
      (finally
        (tyhjenna-peitto-testidata! urakka-id)))))

(deftest tieturvallisuuspeiton-erittely-vertaa-uutta-laskentaversiota-edelliseen-verkkoon
  (let [urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        parametrit {:hoitokauden-alkuvuosi 2024
                    :urakka-idt #{urakka-id}
                    :evk-idt #{}}
        erittely #(first (kutsu-palvelua
                           (:http-palvelin jarjestelma)
                           :hae-tieturvallisuuspeiton-erittely
                           +kayttaja-jvh+
                           parametrit))]
    (try
      ;; Laskentaversio 1 ylikirjoitetaan: edellinen tulos, jonka verkkoaika 2024-09-30, jää historiaan.
      (tallenna-laskentaversio! urakka-id 1 "TIMESTAMP '2024-09-30 08:00:00'" 2000 "TIMESTAMP '2024-10-02 10:00:00'")
      (tallenna-laskentaversio! urakka-id 1 "TIMESTAMP '2024-10-01 08:00:00'" 1800 "TIMESTAMP '2024-10-02 12:00:00'")
      ;; Uusi laskentaversio vertaa aktiiviseen versioon 1, joka on ylikirjoituksen jälkeen verkko 10-01.
      (tallenna-laskentaversio! urakka-id 2 "TIMESTAMP '2024-10-03 08:00:00'" 1500 "TIMESTAMP '2024-10-03 10:00:00'")
      (is (= 2 (:laskentaversio (erittely))))
      (is (= (java.sql.Timestamp/valueOf "2024-10-03 08:00:00") (:verkko-luotu (erittely))))
      (is (= (java.sql.Timestamp/valueOf "2024-10-01 08:00:00") (:edellinen-verkko-luotu (erittely))))
      (finally
        (tyhjenna-peitto-testidata! urakka-id)))))

(deftest tieturvallisuuspeiton-erittely-korkeamman-version-historia-voittaa-aktiivisen-vanhemman
  (let [urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        parametrit {:hoitokauden-alkuvuosi 2024
                    :urakka-idt #{urakka-id}
                    :evk-idt #{}}
        erittely #(first (kutsu-palvelua
                           (:http-palvelin jarjestelma)
                           :hae-tieturvallisuuspeiton-erittely
                           +kayttaja-jvh+
                           parametrit))]
    (try
      ;; Aktiivinen korkeampi versio ylikirjoitetaan: sen edellinen tulos on historiassa,
      ;; vaikka aktiivinen pienempi versio on edelleen olemassa.
      (tallenna-laskentaversio! urakka-id 1 "TIMESTAMP '2024-09-30 08:00:00'" 2000 "TIMESTAMP '2024-10-01 10:00:00'")
      (tallenna-laskentaversio! urakka-id 2 "TIMESTAMP '2024-10-02 08:00:00'" 1500 "TIMESTAMP '2024-10-02 10:00:00'")
      (tallenna-laskentaversio! urakka-id 2 "TIMESTAMP '2024-10-03 08:00:00'" 1400 "TIMESTAMP '2024-10-03 10:00:00'")
      (let [rivi (erittely)]
        (is (= 2 (:laskentaversio rivi)))
        (is (= (java.sql.Timestamp/valueOf "2024-10-03 08:00:00")
               (:verkko-luotu rivi)))
        (is (= (java.sql.Timestamp/valueOf "2024-10-02 08:00:00")
               (:edellinen-verkko-luotu rivi))
          "Edellisen verkkoajan tulee tulla korkeamman version historiasta, ei aktiivisesta versiosta 1"))
      (finally
        (tyhjenna-peitto-testidata! urakka-id)))))

(deftest tieturvallisuuspeiton-erittely-vaihtuva-versio-vertaa-aktiiviseen-edelliseen
  (let [urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        parametrit {:hoitokauden-alkuvuosi 2024
                    :urakka-idt #{urakka-id}
                    :evk-idt #{}}
        erittely #(first (kutsu-palvelua
                           (:http-palvelin jarjestelma)
                           :hae-tieturvallisuuspeiton-erittely
                           +kayttaja-jvh+
                           parametrit))]
    (try
      ;; Suora 1 -> 2 ilman ylikirjoitusta: historiaa ei ole, edellinen on aktiivinen versio 1.
      (tallenna-laskentaversio! urakka-id 1 "TIMESTAMP '2024-09-30 08:00:00'" 2000 "TIMESTAMP '2024-10-02 10:00:00'")
      (tallenna-laskentaversio! urakka-id 2 "TIMESTAMP '2024-10-03 08:00:00'" 1500 "TIMESTAMP '2024-10-03 10:00:00'")
      (is (= 2 (:laskentaversio (erittely))))
      (is (= (java.sql.Timestamp/valueOf "2024-10-03 08:00:00") (:verkko-luotu (erittely))))
      (is (= (java.sql.Timestamp/valueOf "2024-09-30 08:00:00") (:edellinen-verkko-luotu (erittely))))
      (tyhjenna-peitto-testidata! urakka-id)
      ;; Versio 1 ylikirjoitetaan kahdesti: historiassa on vanhoja tiloja, mutta aktiivinen versio 1
      ;; (verkko 10-02) on versiosta 2 katsottuna edellinen tulos, ei historian uusin rivi (10-01).
      (tallenna-laskentaversio! urakka-id 1 "TIMESTAMP '2024-09-30 08:00:00'" 2000 "TIMESTAMP '2024-10-02 10:00:00'")
      (tallenna-laskentaversio! urakka-id 1 "TIMESTAMP '2024-10-01 08:00:00'" 1800 "TIMESTAMP '2024-10-02 12:00:00'")
      (tallenna-laskentaversio! urakka-id 1 "TIMESTAMP '2024-10-02 08:00:00'" 1600 "TIMESTAMP '2024-10-02 14:00:00'")
      (tallenna-laskentaversio! urakka-id 2 "TIMESTAMP '2024-10-03 08:00:00'" 1500 "TIMESTAMP '2024-10-03 10:00:00'")
      (is (= 2 (:laskentaversio (erittely))))
      (is (= (java.sql.Timestamp/valueOf "2024-10-02 08:00:00") (:edellinen-verkko-luotu (erittely))))
      (finally
        (tyhjenna-peitto-testidata! urakka-id)))))

(deftest tieturvallisuuspeiton-erittely-haetaan-sallitulla-oikeudella
  (let [urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        kayttaja-id (:id +kayttaja-jvh+)
        vaadittu-pituus 1000
        tarkka-pituus 800
        toleroitu-pituus 900
        tarkka-prosentti 80M
        toleroitu-prosentti 90M
        parametrit {:hoitokauden-alkuvuosi 2024
                    :urakka-idt #{urakka-id}
                    :evk-idt #{}}
        _ (i (format
               "INSERT INTO tieturvallisuuden_tarkastuspeitto
                  (urakka, jakso_alku, jakso_loppu,
                   vaadittu_pituus, tarkka_pituus, toleroitu_pituus,
                   tarkka_pois_suljettu_pituus, toleroitu_pois_suljettu_pituus,
                   tarkastuksia, api_tarkastuksia, ui_tarkastuksia,
                   puutteellisia_tarkastuksia, laskennan_tila,
                   laskentaversio, verkko_luotu, luoja, muokkaaja)
                VALUES
                  (%s, TIMESTAMP '2024-10-01', TIMESTAMP '2024-10-15',
                   %s, %s, %s, 100, 200, 2, 1, 1, 1, 'puutteellinen',
                   1, TIMESTAMP '2024-09-30', %s, %s)"
               urakka-id vaadittu-pituus tarkka-pituus toleroitu-pituus kayttaja-id kayttaja-id))
        vastaus (kutsu-palvelua
                  (:http-palvelin jarjestelma)
                  :hae-tieturvallisuuspeiton-erittely
                  +kayttaja-jvh+
                  parametrit)
        rivi (first vastaus)]
    (is (= 1 (count vastaus)))
    (is (= urakka-id (:urakka-id rivi)))
    (is (= tarkka-prosentti (:tarkka-prosentti rivi)))
    (is (= toleroitu-prosentti (:toleroitu-prosentti rivi)))
    (is (= 1 (:api-tarkastuksia rivi)))
    (is (= 1 (:ui-tarkastuksia rivi)))
    (is (= "puutteellinen" (:laskennan-tila rivi)))
    (is (thrown-with-msg?
          clojure.lang.ExceptionInfo
          #"Hoitokauden alkuvuosi"
          (kutsu-palvelua
            (:http-palvelin jarjestelma)
            :hae-tieturvallisuuspeiton-erittely
            +kayttaja-jvh+
            (assoc parametrit :hoitokauden-alkuvuosi nil))))
    (is (thrown? Exception
          (kutsu-palvelua
            (:http-palvelin jarjestelma)
            :hae-tieturvallisuuspeiton-erittely
            +kayttaja-urakan-vastuuhenkilo+
            parametrit)))
    (u (str "DELETE FROM tieturvallisuuden_tarkastuspeitto
              WHERE urakka = " urakka-id
         " AND jakso_alku = TIMESTAMP '2024-10-01'"))))

(deftest tieturvallisuuspeiton-peittokartta-vertaa-tallennettua-nykyiseen
  (let [urakka-id (hae-kajaanin-maanteiden-hoitourakan-2025-2030-id)
        kayttaja-id (:id +kayttaja-jvh+)
        jakso-alku #inst "2025-10-01T00:00:00.000-00:00"
        jakso-loppu #inst "2025-10-15T00:00:00.000-00:00"
        kanoninen (first
                    (tieturvallisuuspeitto-kyselyt/laske-urakan-tieturvallisuuspeitto
                      (:db jarjestelma)
                      {:urakka_id urakka-id
                       :jakso_alku jakso-alku
                       :jakso_loppu jakso-loppu
                       :karttageometriat false}))]
    (try
      (i (format
           "INSERT INTO tieturvallisuuden_tarkastuspeitto
              (urakka, jakso_alku, jakso_loppu,
               vaadittu_pituus, tarkka_pituus, toleroitu_pituus,
               tarkka_pois_suljettu_pituus, toleroitu_pois_suljettu_pituus,
               tarkastuksia, api_tarkastuksia, ui_tarkastuksia,
               puutteellisia_tarkastuksia, laskennan_tila,
               laskentaversio, verkko_luotu, luoja, muokkaaja)
            VALUES
              (%s, TIMESTAMP '2025-10-01', TIMESTAMP '2025-10-15',
               1, 1, 1, 0, 0, 1, 1, 0, 0, 'valmis',
               99, TIMESTAMP '2025-09-30', %s, %s)"
           urakka-id kayttaja-id kayttaja-id))
      (let [vastaus (kutsu-palvelua
                      (:http-palvelin jarjestelma)
                      :hae-tieturvallisuuspeiton-karttatiedot
                      +kayttaja-jvh+
                      {:urakka-id urakka-id
                       :jakso-alku jakso-alku})]
        (is (= 99 (:laskentaversio vastaus)))
        (is (= 1M (get-in vastaus [:tallennettu :vaadittu-pituus])))
        (is (= (:vaadittu_pituus kanoninen)
               (get-in vastaus [:uudelleen-laskettu :vaadittu-pituus])))
        (is (= (:tarkka_pituus kanoninen)
               (get-in vastaus [:uudelleen-laskettu :tarkka-pituus])))
        (is (= (:toleroitu_pois_suljettu_pituus kanoninen)
               (some #(when (= :pois-suljettu-verkko (:tunniste %))
                        (:pituus %))
                 (:tasot vastaus)))
          "20 000-sarjan taso näyttää tarkastusreittien osuman, ei koko verkkoa")
        (let [pituus #(some (fn [taso] (when (= % (:tunniste taso)) (:pituus taso)))
                        (:tasot vastaus))
              odotettu (- (:toleroitu_pituus kanoninen) (:tarkka_pituus kanoninen))]
          (is (< (Math/abs (- (double odotettu) (double (pituus :vain-toleranssipeitto))))
                 0.5)
            "Vain toleranssipeitto = toleranssi - tarkka"))
        (is (true? (:poikkeaa? vastaus)))
        (is (= #{:vaadittu-verkko :tarkastusreitit :tarkka-peitto
                 :toleroitu-peitto :vain-toleranssipeitto :kattamaton-verkko
                 :pois-suljettu-verkko}
               (into #{} (map :tunniste) (:tasot vastaus))))
        (is (< (count (pr-str vastaus)) 5000000)
          "Yhden pysyvän fixturen vastaus pysyy 5 Mt:n rajassa"))
      (finally
        (u (str "DELETE FROM tieturvallisuuden_tarkastuspeitto
                 WHERE urakka = " urakka-id
             " AND jakso_alku = TIMESTAMP '2025-10-01'
               AND laskentaversio = 99"))))))

(deftest tieturvallisuuspeiton-peittokartta-hyvaksyy-long-urakka-idn
  ;; HTTP-kutsussa urakka-id tulee Longina, jolloin JDBC lähettää sen bigint-tyyppisenä.
  ;; Kyselyn pitää toimia bigint-arvolla ilman integer-muunnosta.
  (let [urakka-id (hae-kajaanin-maanteiden-hoitourakan-2025-2030-id)
        kayttaja-id (:id +kayttaja-jvh+)]
    (try
      (i (format
           "INSERT INTO tieturvallisuuden_tarkastuspeitto
              (urakka, jakso_alku, jakso_loppu,
               vaadittu_pituus, tarkka_pituus, toleroitu_pituus,
               tarkka_pois_suljettu_pituus, toleroitu_pois_suljettu_pituus,
               tarkastuksia, api_tarkastuksia, ui_tarkastuksia,
               puutteellisia_tarkastuksia, laskennan_tila,
               laskentaversio, verkko_luotu, luoja, muokkaaja)
            VALUES
              (%s, TIMESTAMP '2025-10-01', TIMESTAMP '2025-10-15',
               1, 1, 1, 0, 0, 1, 1, 0, 0, 'valmis',
               99, TIMESTAMP '2025-09-30', %s, %s)"
           urakka-id kayttaja-id kayttaja-id))
      (let [vastaus (kutsu-palvelua
                      (:http-palvelin jarjestelma)
                      :hae-tieturvallisuuspeiton-karttatiedot
                      +kayttaja-jvh+
                      {:urakka-id (long urakka-id)
                       :jakso-alku #inst "2025-10-01T00:00:00.000-00:00"})]
        (is (= 99 (:laskentaversio vastaus)))
        (is (some? (get-in vastaus [:uudelleen-laskettu :vaadittu-pituus]))))
      (finally
        (u (str "DELETE FROM tieturvallisuuden_tarkastuspeitto
                 WHERE urakka = " urakka-id
             " AND jakso_alku = TIMESTAMP '2025-10-01'
               AND laskentaversio = 99"))))))

(deftest tieturvallisuuspeiton-peittokartta-validoi-haun
  (is (thrown-with-msg?
        clojure.lang.ExceptionInfo
        #"karttatietohaku"
        (kutsu-palvelua
          (:http-palvelin jarjestelma)
          :hae-tieturvallisuuspeiton-karttatiedot
          +kayttaja-jvh+
          {:urakka-id "ei-numero"
           :jakso-alku "2025-10-01"}))))

(deftest tieturvallisuuspeiton-peittokartta-vaatii-urakkatilanneoikeuden
  (is (thrown?
        clojure.lang.ExceptionInfo
        (kutsu-palvelua
          (:http-palvelin jarjestelma)
          :hae-tieturvallisuuspeiton-karttatiedot
          +kayttaja-urakan-vastuuhenkilo+
          {:urakka-id 1
           :jakso-alku #inst "2025-10-01T00:00:00.000-00:00"}))))

(deftest tieturvallisuuspeiton-peittokartta-hylkaa-puuttuvan-jakson
  (is (thrown-with-msg?
        clojure.lang.ExceptionInfo
        #"jakso puuttuu"
        (kutsu-palvelua
          (:http-palvelin jarjestelma)
          :hae-tieturvallisuuspeiton-karttatiedot
          +kayttaja-jvh+
          {:urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
           :jakso-alku #inst "2099-10-01T00:00:00.000-00:00"}))))

(deftest tieturvallisuuspeiton-peittokartta-hylkaa-virheellisen-kyselytuloksen
  (with-redefs [tieturvallisuuspeitto-kyselyt/hae-peittokartan-jakso
                (fn [_ _] [{:vaadittu-pituus 0
                            :tarkka-pituus 0
                            :toleroitu-pituus 0}])]
    (is (thrown-with-msg?
          clojure.lang.ExceptionInfo
          #"peittokartan jakso ei vastaa"
          (kojelauta/hae-tieturvallisuuspeiton-karttatiedot
            (:db jarjestelma)
            +kayttaja-jvh+
            {:urakka-id 1
             :jakso-alku #inst "2025-10-01T00:00:00.000-00:00"})))))

(deftest tieturvallisuuspeiton-peittokartta-palauttaa-tyhjat-geometriat-tilana
  (let [laskenta-parametrit (atom nil)]
    (with-redefs [tieturvallisuuspeitto-kyselyt/hae-peittokartan-jakso
                  (fn [_ _]
                    [{:urakka-id 1
                      :urakka-nimi "Tyhjä urakka"
                      :evk-id 2
                      :evk-nimi "Testikeskus"
                      :jakso-alku #inst "2025-10-01T00:00:00.000-00:00"
                      :jakso-loppu #inst "2025-10-15T00:00:00.000-00:00"
                      :vaadittu-pituus 0M
                      :tarkka-pituus 0M
                      :toleroitu-pituus 0M
                      :tarkka-pois-suljettu-pituus 0M
                      :toleroitu-pois-suljettu-pituus 0M
                      :tarkastuksia 0
                      :api-tarkastuksia 0
                      :ui-tarkastuksia 0
                      :puutteellisia-tarkastuksia 0
                      :laskennan-tila "ei-vaadittua-verkkoa"
                      :laskentaversio 1
                      :verkko-luotu nil
                      :laskettu #inst "2025-10-16T00:00:00.000-00:00"}])
                  tieturvallisuuspeitto-kyselyt/laske-urakan-tieturvallisuuspeitto
                  (fn [_ parametrit]
                    (reset! laskenta-parametrit parametrit)
                    [{:vaadittu_pituus 0M
                      :tarkka_pituus 0M
                      :toleroitu_pituus 0M
                      :tarkka_pois_suljettu_pituus 0M
                      :toleroitu_pois_suljettu_pituus 0M
                      :tarkastuksia 0
                      :api_tarkastuksia 0
                      :ui_tarkastuksia 0
                      :puutteellisia_tarkastuksia 0
                      :laskennan_tila "ei-vaadittua-verkkoa"
                      :verkko_luotu nil
                      :tarkastusreitit_pituus 0M
                      :vain_toleranssipeitto_pituus 0M
                      :kattamaton_verkko_pituus 0M
                      :pois_suljettu_verkko_pituus 0M
                      :geometrioiden_srid 3067
                      :tarkastusten_aikasumma 0M}])]
      (let [vastaus (kojelauta/hae-tieturvallisuuspeiton-karttatiedot
                      (:db jarjestelma)
                      +kayttaja-jvh+
                      {:urakka-id 1
                       :jakso-alku #inst "2025-10-01T00:00:00.000-00:00"})]
        (is (= "ei-vaadittua-verkkoa" (get-in vastaus [:uudelleen-laskettu :laskennan-tila])))
        (is (every? nil? (map :geometria (:tasot vastaus))))
        (is (= {:urakka_id 1
                :jakso_alku #inst "2025-10-01T00:00:00.000-00:00"
                :jakso_loppu #inst "2025-10-15T00:00:00.000-00:00"
                :karttageometriat true}
               @laskenta-parametrit))
        (is (false? (:poikkeaa? vastaus)))))))

(def ^:private peittokartta-tallennettu-perus
  {:urakka-id 1
   :urakka-nimi "Testiurakka"
   :evk-id 2
   :evk-nimi "Testikeskus"
   :jakso-alku #inst "2025-10-01T00:00:00.000-00:00"
   :jakso-loppu #inst "2025-10-15T00:00:00.000-00:00"
   :laskentaversio 1
   :vaadittu-pituus 1000M
   :tarkka-pituus 900M
   :toleroitu-pituus 950M
   :tarkka-pois-suljettu-pituus 0M
   :toleroitu-pois-suljettu-pituus 0M
   :tarkastuksia 2
   :api-tarkastuksia 1
   :ui-tarkastuksia 1
   :puutteellisia-tarkastuksia 0
   :laskennan-tila "valmis"
   :verkko-luotu (java.sql.Timestamp. (inst-ms #inst "2025-10-02T10:00:00.000-00:00"))
   :laskettu #inst "2025-10-16T00:00:00.000-00:00"})

(def ^:private peittokartta-laskenta-perus
  {:vaadittu_pituus 1000.0
   :tarkka_pituus 900.0
   :toleroitu_pituus 950.0
   :tarkka_pois_suljettu_pituus 0.0
   :toleroitu_pois_suljettu_pituus 0.0
   :tarkastuksia 2
   :api_tarkastuksia 1
   :ui_tarkastuksia 1
   :puutteellisia_tarkastuksia 0
   :laskennan_tila "valmis"
   :verkko_luotu (java.sql.Timestamp. (inst-ms #inst "2025-10-02T10:00:00.000-00:00"))
   :tarkastusreitit_pituus 0M
   :vain_toleranssipeitto_pituus 0M
   :kattamaton_verkko_pituus 0M
   :pois_suljettu_verkko_pituus 0M
   :geometrioiden_srid 3067
   :tarkastusten_aikasumma 0M})

(defn- verkko-aika
  "Palauttaa verkon tuontiajan, jonka sekunnin murto-osa on annettu nanosekunteina."
  [murto-osa-nanos]
  (doto (java.sql.Timestamp. (inst-ms #inst "2025-10-02T10:00:00.000-00:00"))
    (.setNanos murto-osa-nanos)))

(defn- peittokartan-vastaus-kyselyille
  "Kutsuu julkista :hae-tieturvallisuuspeiton-karttatiedot-endpointia deterministisillä
   tallennetulla ja uudelleen lasketulla rivillä. Parametrit ovat muutoksia perusrivistä."
  [tallennettu-muutokset laskenta-muutokset]
  (with-redefs [tieturvallisuuspeitto-kyselyt/hae-peittokartan-jakso
                (fn [_ _]
                  [(merge peittokartta-tallennettu-perus tallennettu-muutokset)])
                tieturvallisuuspeitto-kyselyt/laske-urakan-tieturvallisuuspeitto
                (fn [_ _]
                  [(merge peittokartta-laskenta-perus laskenta-muutokset)])]
    (kutsu-palvelua
      (:http-palvelin jarjestelma)
      :hae-tieturvallisuuspeiton-karttatiedot
      +kayttaja-jvh+
      {:urakka-id 1
       :jakso-alku #inst "2025-10-01T00:00:00.000-00:00"})))

(deftest tieturvallisuuspeiton-peittokartta-hylkaa-virheelliset-pituudet
  (doseq [kentta [:vaadittu-pituus :tarkka-pituus :toleroitu-pituus]
          arvo [nil -1M "virheellinen"]]
    (let [laskenta-kutsuttu? (atom false)]
      (with-redefs [tieturvallisuuspeitto-kyselyt/hae-peittokartan-jakso
                    (fn [_ _] [(assoc peittokartta-tallennettu-perus kentta arvo)])
                    tieturvallisuuspeitto-kyselyt/laske-urakan-tieturvallisuuspeitto
                    (fn [_ _] (reset! laskenta-kutsuttu? true) [peittokartta-laskenta-perus])]
        (let [virhe (try
                      (kojelauta/hae-tieturvallisuuspeiton-karttatiedot
                        (:db jarjestelma) +kayttaja-jvh+
                        {:urakka-id 1
                         :jakso-alku #inst "2025-10-01T00:00:00.000-00:00"})
                      nil
                      (catch clojure.lang.ExceptionInfo e e))]
          (is (some? virhe) (str "Virheellinen kenttä: " kentta ", arvo: " arvo))
          (is (= kentta (:kentta (ex-data virhe))))
          (is (= :ei-negatiivinen-luku (:odotettu (ex-data virhe))))
          (is (contains? (ex-data virhe) :tyyppi))
          (is (= (type arvo) (:tyyppi (ex-data virhe))))
          (is (false? @laskenta-kutsuttu?)))))))

(def ^:private pituuskentat
  "Tallennetun kentän ja uudelleen lasketun kentän vastinparit."
  [[:vaadittu-pituus :vaadittu_pituus]
   [:tarkka-pituus :tarkka_pituus]
   [:toleroitu-pituus :toleroitu_pituus]
   [:tarkka-pois-suljettu-pituus :tarkka_pois_suljettu_pituus]
   [:toleroitu-pois-suljettu-pituus :toleroitu_pois_suljettu_pituus]])

(deftest tieturvallisuuspeiton-peittokartta-ei-varoita-kajaanin-numeerisista-eroista
  (let [vastaus (peittokartan-vastaus-kyselyille
                  {:vaadittu-pituus 250126.294169661M
                   :verkko-luotu (verkko-aika 74000000)}
                  {:vaadittu_pituus 250126.29416966086
                   :verkko_luotu (verkko-aika 74702000)})]
    (is (false? (:poikkeaa? vastaus))
      "Samat luvut eivät saa laukaista varoitusta")
    (is (= 250126.294169661M (get-in vastaus [:tallennettu :vaadittu-pituus]))
      "Tallennettu pituus säilyy alkuperäisenä")
    (is (= 250126.29416966086 (get-in vastaus [:uudelleen-laskettu :vaadittu-pituus]))
      "Uudelleen lasketun pituuden vastaus säilyy alkuperäisenä")
    (is (= (verkko-aika 74000000) (get-in vastaus [:tallennettu :verkko-luotu])))
    (is (= (verkko-aika 74702000) (get-in vastaus [:uudelleen-laskettu :verkko-luotu])))))

(deftest tieturvallisuuspeiton-peittokartta-ei-varoita-pituuksien-tyyppieroista
  (doseq [[tallennettu-kentta laskenta-kentta] pituuskentat]
    (is (false? (:poikkeaa?
                 (peittokartan-vastaus-kyselyille
                   {tallennettu-kentta 12.345678M}
                   {laskenta-kentta 12.3456784})))
      (str "Kenttä " tallennettu-kentta " ei saa laukaista varoitusta pelkästä tyyppi- tai liukulukueroista"))))

(deftest tieturvallisuuspeiton-peittokartta-ei-varoita-nollasta-ja-tasasuuresta-aikaleimasta
  (is (false? (:poikkeaa?
               (peittokartan-vastaus-kyselyille
                 {:tarkka-pituus 0M}
                 {:tarkka_pituus 0.0}))))
  (is (false? (:poikkeaa?
               (peittokartan-vastaus-kyselyille
                 {:verkko-luotu nil}
                 {:verkko_luotu nil})))))

(deftest tieturvallisuuspeiton-peittokartta-varoittaa-aidosta-pituusmuutoksesta
  (doseq [[tallennettu-kentta laskenta-kentta] pituuskentat]
    (is (true? (:poikkeaa?
                (peittokartan-vastaus-kyselyille
                  {tallennettu-kentta 12.345678M}
                  {laskenta-kentta 12.346678})))
      (str "Millimetrin muutos kentässä " tallennettu-kentta " pitää varoittaa"))
    (is (true? (:poikkeaa?
                (peittokartan-vastaus-kyselyille
                  {tallennettu-kentta 12.345678M}
                  {laskenta-kentta 12.345679})))
      (str "Yhden mikrometrin muutos kentässä " tallennettu-kentta " pitää varoittaa"))))

(deftest tieturvallisuuspeiton-peittokartta-varoittaa-muuttuneista-tarkastusmaaristä-ja-tilasta
  (is (true? (:poikkeaa? (peittokartan-vastaus-kyselyille {:tarkastuksia 2} {:tarkastuksia 3}))))
  (is (true? (:poikkeaa? (peittokartan-vastaus-kyselyille {:api-tarkastuksia 1} {:api_tarkastuksia 2}))))
  (is (true? (:poikkeaa? (peittokartan-vastaus-kyselyille {:ui-tarkastuksia 1} {:ui_tarkastuksia 0}))))
  (is (true? (:poikkeaa? (peittokartan-vastaus-kyselyille {:puutteellisia-tarkastuksia 0}
                           {:puutteellisia_tarkastuksia 1}))))
  (is (true? (:poikkeaa? (peittokartan-vastaus-kyselyille {:laskennan-tila "valmis"}
                           {:laskennan_tila "puutteellinen"})))))

(deftest tieturvallisuuspeiton-peittokartta-ei-varoita-pelkasta-verkon-tuontiajasta
  (testing "Verkon uudelleentuonti muuttaa vain aikaleimaa, jolloin luvut ovat samat"
    (is (false? (:poikkeaa? (peittokartan-vastaus-kyselyille
                              {:verkko-luotu (verkko-aika 74000000)}
                              {:verkko_luotu (verkko-aika 75000000)}))))
    (is (false? (:poikkeaa? (peittokartan-vastaus-kyselyille
                              {:verkko-luotu nil}
                              {:verkko_luotu (verkko-aika 74000000)}))))
    (is (false? (:poikkeaa? (peittokartan-vastaus-kyselyille
                              {:verkko-luotu (verkko-aika 74000000)}
                              {:verkko_luotu nil}))))))

(deftest tieturvallisuuspeiton-peittokartta-varoittaa-verkkomuutoksesta-pituuden-kautta
  (is (true? (:poikkeaa? (peittokartan-vastaus-kyselyille
                           {:verkko-luotu (verkko-aika 74000000) :vaadittu-pituus 1000M}
                           {:verkko_luotu (verkko-aika 75000000) :vaadittu_pituus 1200M})))))

(deftest tieturvallisuuspeiton-peittokartta-pyoristaa-puolivalin-half-up-kuudennessa-desimaalissa
  (testing "Puoliväli pyöristyy ylöspäin molemmin puolin 6. desimaalin rajaa"
    (is (false? (:poikkeaa? (peittokartan-vastaus-kyselyille
                              {:vaadittu-pituus 12.1234565M}
                              {:vaadittu_pituus 12.123457M})))
      "12.1234565 → 12.123457 (HALF_UP), joten sama vertailuarvo ei varoita")
    (is (false? (:poikkeaa? (peittokartan-vastaus-kyselyille
                              {:tarkka-pituus 12.1234575M}
                              {:tarkka_pituus 12.123458M})))
      "12.1234575 → 12.123458 (HALF_UP), joten sama vertailuarvo ei varoita")
    (is (false? (:poikkeaa? (peittokartan-vastaus-kyselyille
                              {:toleroitu-pituus 12.12345649M}
                              {:toleroitu_pituus 12.123456M})))
      "Alle puolivälin oleva arvo pyöristyy alas, joten sama vertailuarvo ei varoita")
    (is (false? (:poikkeaa? (peittokartan-vastaus-kyselyille
                              {:tarkka-pois-suljettu-pituus 12.12345650001M}
                              {:tarkka_pois_suljettu_pituus 12.123457M})))
      "Yli puolivälin oleva arvo pyöristyy ylös, joten sama vertailuarvo ei varoita")))

(deftest tieturvallisuuspeiton-peittokartta-varoittaa-pyoristysrajan-yli
  (testing "Pyöristysrajan yli menevä pieni pituusero näkyy"
    (is (true? (:poikkeaa? (peittokartan-vastaus-kyselyille
                             {:vaadittu-pituus 12.12345649M}
                             {:vaadittu_pituus 12.12345650M})))
      "12.12345649 → 12.123456 ja 12.1234565 → 12.123457, joten muutos varoittaa")
    (is (true? (:poikkeaa? (peittokartan-vastaus-kyselyille
                             {:tarkka-pituus 12.1234564999M}
                             {:tarkka_pituus 12.1234565M})))
      "Puoliviivan alapuolelta yli puolivälin siirtyminen varoittaa")
    (is (true? (:poikkeaa? (peittokartan-vastaus-kyselyille
                             {:toleroitu-pituus 12.123457M}
                             {:toleroitu_pituus 12.123456M})))
      "Yhden kuudennen desimaalin aito muutos (12.123457 → 12.123456) varoittaa")))

(deftest oulun-mhu-kojelautaan-aloittamatta
  (let [urakka-id (hae-urakan-id-nimella "Oulun MHU 2019-2024")
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                          :hoitokauden-alkuvuosi 2022
                                                          :urakka-idt [urakka-id]
                                                          :evk-idt #{}})
        rivi (first (filter #(= 2022 (:hoitokauden_alkuvuosi %))
                      vastaus))]
    (is (str/includes? vastaus "Oulun MHU") "Oulun MHU")
    (is (= (:indeksikerroin rivi) 1.352) "Indeksikerroin palautuu oikein")
    (is (= "aloittamatta" (get-in rivi [:ks_tila :suunnitelman_tila])) "tila")
    (is (= 1 (count vastaus)) "Urakoiden lukumäärä")))

(deftest raahen-mhu-kojelautaan-kaikki-osiot-vahvistettu
  (let [urakka-id (hae-urakan-id-nimella "Raahen MHU 2023-2028")
        kayttaja (:id +kayttaja-jvh+)
        _ (i (format "INSERT INTO suunnittelu_kustannussuunnitelman_tila (urakka, osio, hoitovuosi, vahvistettu, luoja)
        VALUES (%s, 'hankintakustannukset', 2, true, %s);" urakka-id kayttaja))
        _ (i (format "INSERT INTO suunnittelu_kustannussuunnitelman_tila (urakka, osio, hoitovuosi, vahvistettu, luoja)
        VALUES (%s, 'erillishankinnat', 2, true, %s);" urakka-id kayttaja))
        _ (i (format "INSERT INTO suunnittelu_kustannussuunnitelman_tila (urakka, osio, hoitovuosi, vahvistettu, luoja)
        VALUES (%s, 'johto-ja-hallintokorvaus', 2, true, %s);" urakka-id kayttaja))
        _ (i (format "INSERT INTO suunnittelu_kustannussuunnitelman_tila (urakka, osio, hoitovuosi, vahvistettu, luoja)
        VALUES (%s, 'hoidonjohtopalkkio', 2, true, %s);" urakka-id kayttaja))
        _ (i (format "INSERT INTO suunnittelu_kustannussuunnitelman_tila (urakka, osio, hoitovuosi, vahvistettu, luoja)
        VALUES (%s, 'tavoite-ja-kattohinta', 2, true, %s);" urakka-id kayttaja))
        _ (i (format "INSERT INTO suunnittelu_kustannussuunnitelman_tila (urakka, osio, hoitovuosi, vahvistettu, luoja)
        VALUES (%s, 'tavoitehintaiset-rahavaraukset', 2, true, %s);" urakka-id kayttaja))
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                          :hoitokauden-alkuvuosi 2024
                                                          :urakka-idt [urakka-id]
                                                          :evk-idt #{}})
        rivi (first (filter #(= 2024 (:hoitokauden_alkuvuosi %))
                      vastaus))]
    (is (str/includes? vastaus "Raahen MHU") "Raahen MHU")
    (is (= (:indeksikerroin rivi) 1.118) "Indeksikerroin palautuu oikein")
    (is (= 6 (get-in rivi [:ks_tila :vahvistettuja])) "6 vahvistettua")
    (is (= 0 (get-in rivi [:ks_tila :aloittamattomia])) "0 aloittamatta")
    (is (= 0 (get-in rivi [:ks_tila :vahvistamattomia])) "0 vahvistamatta")
    (is (= "vahvistettu" (get-in rivi [:ks_tila :suunnitelman_tila])) "tila")
    (is (= 1 (count vastaus)) "Urakoiden lukumäärä")))


(deftest iin-mhu-kojelautaan-yksi-osio-vahvistettu
  (let [iin-mhu-urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        kayttaja (:id +kayttaja-jvh+)
        _ (i (format "INSERT INTO suunnittelu_kustannussuunnitelman_tila (urakka, osio, hoitovuosi, vahvistettu, luoja)
        VALUES (%s, 'hankintakustannukset', 1, false, %s);" iin-mhu-urakka-id kayttaja))
        _ (i (format "INSERT INTO suunnittelu_kustannussuunnitelman_tila (urakka, osio, hoitovuosi, vahvistettu, luoja)
        VALUES (%s, 'hankintakustannukset', 2, false, %s);" iin-mhu-urakka-id kayttaja))
        _ (i (format "INSERT INTO suunnittelu_kustannussuunnitelman_tila (urakka, osio, hoitovuosi, vahvistettu, luoja)
        VALUES (%s, 'hankintakustannukset', 3, false, %s);" iin-mhu-urakka-id kayttaja))
        _ (i (format "INSERT INTO suunnittelu_kustannussuunnitelman_tila (urakka, osio, hoitovuosi, vahvistettu, luoja)
        VALUES (%s, 'hankintakustannukset', 4, true, %s);" iin-mhu-urakka-id kayttaja))
        _ (i (format "INSERT INTO suunnittelu_kustannussuunnitelman_tila (urakka, osio, hoitovuosi, vahvistettu, luoja)
        VALUES (%s, 'hankintakustannukset', 5, false, %s);" iin-mhu-urakka-id kayttaja))
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                          :hoitokauden-alkuvuosi 2024
                                                          :urakka-idt [iin-mhu-urakka-id]
                                                          :evk-idt #{}})
        vahvistettu-2024-rivi (first (filter #(= 2024 (:hoitokauden_alkuvuosi %))
                                       vastaus))]
    (is (str/includes? vastaus "Iin MHU") "Iin MHU")
    (is (= 1 (get-in vahvistettu-2024-rivi [:ks_tila :vahvistettuja])) "yksi vahvistettu")
    (is (= 4 (get-in vahvistettu-2024-rivi [:ks_tila :aloittamattomia])) "4 aloittamatta")
    (is (= 1 (get-in vahvistettu-2024-rivi [:ks_tila :vahvistamattomia])) "1 kesken") ;; tavoitehinta on kesken, jos jotain on kirjattu
    (is (= "aloitettu" (get-in vahvistettu-2024-rivi [:ks_tila :suunnitelman_tila])) "tila")
    (is (= 1 (count vastaus)) "Urakoiden lukumäärä")))

(deftest iin-mhu-kojelautaan-yksikin-osio-aloitettu-niin-myos-tavoite-ja-kattohinta-aloitettu
  (let [iin-mhu-urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        kayttaja (:id +kayttaja-jvh+)
        _ (i (format "INSERT INTO suunnittelu_kustannussuunnitelman_tila (urakka, osio, hoitovuosi, vahvistettu, luoja)
        VALUES (%s, 'hankintakustannukset', 5, false, %s);" iin-mhu-urakka-id kayttaja))
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                          :hoitokauden-alkuvuosi 2025
                                                          :urakka-idt [iin-mhu-urakka-id]
                                                          :evk-idt #{}})
        vahvistettu-2024-rivi (first (filter #(= 2025 (:hoitokauden_alkuvuosi %))
                                       vastaus))]
    (is (str/includes? vastaus "Iin MHU") "Iin MHU")
    (is (= 0 (get-in vahvistettu-2024-rivi [:ks_tila :vahvistettuja])) "0 vahvistettu")
    (is (= 4 (get-in vahvistettu-2024-rivi [:ks_tila :aloittamattomia])) "4 aloittamatta")
    (is (= 2 (get-in vahvistettu-2024-rivi [:ks_tila :vahvistamattomia])) "kaksi vahvistamatta")
    (is (= "aloitettu" (get-in vahvistettu-2024-rivi [:ks_tila :suunnitelman_tila])) "tila")
    (is (= 1 (count vastaus)) "Urakoiden lukumäärä")))


(deftest lupausbonus-nousee-oikein-kojelautaan-iin-urakassa
  (let [urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        psu-evk-id (hae-pohjois-suomen-evk-id)
        vastaus-ennen-paatoksia (first
                                  (kutsu-palvelua (:http-palvelin jarjestelma)
                                    :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                                            :hoitokauden-alkuvuosi 2024
                                                                            :urakka-idt [urakka-id]
                                                                            :evk-idt #{}}))
        tehdyt-paatokset-ennen (:tehdyt-paatokset-count vastaus-ennen-paatoksia)
        _ (tallenna-lupauspaatos urakka-id "bonus" 76 92)
        vastaus (first
                  (kutsu-palvelua (:http-palvelin jarjestelma)
                    :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                            :hoitokauden-alkuvuosi 2024
                                                            :urakka-idt [urakka-id]
                                                            :evk-idt #{}}))
        tehdyt-paatokset-jalkeen (:tehdyt-paatokset-count vastaus)]

    (is (= urakka-id (get-in vastaus-ennen-paatoksia [:id])) "Urakka")
    (is (= psu-evk-id (get-in vastaus-ennen-paatoksia [:evk_id])) "PSU EVK")
    (is (nil? (get-in vastaus-ennen-paatoksia [:tavoitehintapaatos])) "Tavoitehinta")
    (is (nil? (get-in vastaus-ennen-paatoksia [:kattohintapaatos])) "Kattohinta")
    (is (nil? (get-in vastaus-ennen-paatoksia [:lupauspaatokset])) "Lupauspäätökset")

    (is (= urakka-id (get-in vastaus [:id])) "Urakka")
    (is (= psu-evk-id (get-in vastaus [:evk_id])) "PSU EVK")
    (is (= 1 tehdyt-paatokset-jalkeen))
    (is (= 0 tehdyt-paatokset-ennen))))

(deftest lupauspisteet-nousee-oikein-kojelautaan-iin-urakassa
  (let [urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        psu-evk-id (hae-pohjois-suomen-evk-id)
        lapin-evk-id (hae-elinvoimakeskus-id-nimella "Lappi")

        ;; Tallenna lupauspäätös kantaan
        _ (tallenna-lupauspaatos urakka-id "bonus" 76 92)

        vastaus (first
                  (kutsu-palvelua (:http-palvelin jarjestelma)
                    :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                            :hoitokauden-alkuvuosi 2024
                                                            :urakka-idt [urakka-id]
                                                            :evk-idt #{}}))

        urakka-jossa-ei-tavoitepisteita (hae-urakan-id-nimella "Ivalon MHU testiurakka (uusi)")
        urakka-jossa-ei-tavoitepisteita-tiedot (first (urakka-kyselyt/hae-urakka (:db jarjestelma)
                                                        {:id urakka-jossa-ei-tavoitepisteita}))
        hoitokauden-alkuvuosi (pvm/vuosi (:alkupvm urakka-jossa-ei-tavoitepisteita-tiedot))
        vastaus-jossa-tei-avoitepisteita
        (first
          (kutsu-palvelua (:http-palvelin jarjestelma)
            :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                    :hoitokauden-alkuvuosi hoitokauden-alkuvuosi
                                                    :urakka-idt [urakka-jossa-ei-tavoitepisteita]
                                                    :evk-idt #{}}))]
    (is (= urakka-id (get-in vastaus [:id])) "Urakka")
    (is (= psu-evk-id (get-in vastaus [:evk_id])) "PSU EVK")
    (is (= 76 (get-in vastaus [:luvatut_pisteet])) "luvatut_pisteet")

    (is (= urakka-jossa-ei-tavoitepisteita (get-in vastaus-jossa-tei-avoitepisteita [:id])) "Urakka")
    (is (= lapin-evk-id (get-in vastaus-jossa-tei-avoitepisteita [:evk_id])) "Lapin EVK")
    (is (nil? (get-in vastaus-jossa-tei-avoitepisteita [:luvatut_pisteet])) "luvatut_pisteet")))

(deftest taytetty-nousee-oikein-kojelautaan-iin-urakassa
  (let [urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        psu-evk-id (hae-pohjois-suomen-evk-id)
        hae-kojelauta-fn (fn []
                           (first
                             (kutsu-palvelua (:http-palvelin jarjestelma)
                               :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                                       :hoitokauden-alkuvuosi 2024
                                                                       :urakka-idt [urakka-id]
                                                                       :evk-idt #{}})))
        tehdyt-paatokset-ennen (:tehdyt-paatokset-count (hae-kojelauta-fn))
        ;; Tallenna lupauspäätös kantaan
        _ (tallenna-lupauspaatos urakka-id "taytetty" 76 76)
        ;; Hae uusi vastaus
        vastaus (hae-kojelauta-fn)]
    (is (= urakka-id (get-in vastaus [:id])) "Urakka")
    (is (= psu-evk-id (get-in vastaus [:evk_id])) "PSU EVK")
    (is (= 76 (get-in vastaus [:luvatut_pisteet])) "luvatut_pisteet")
    (is (= 76 (get-in vastaus [:toteutuneet_pisteet])) "luvatut_pisteet")
    (is (= 0 tehdyt-paatokset-ennen) "Päätöksiä ei ole ennenkun tehtiin lupauspäätös")
    (is (= 1 (:tehdyt-paatokset-count vastaus)) "Lupauksen pitäisi nostaa tehtyjen päätösten määrää")))


(deftest haku-ei-loyda-kun-evk-ja-urakka-ristiriidassa
  (let [urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        psu-evk-id (hae-pohjois-suomen-evk-id)
        ;; Tallenna lupauspäätös kantaan
        _ (tallenna-lupauspaatos urakka-id "taytetty" 76 76)

        vastaus (first
                  (kutsu-palvelua (:http-palvelin jarjestelma)
                    :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                            :hoitokauden-alkuvuosi 2024
                                                            :urakka-idt [urakka-id]
                                                            :evk-idt #{123}}))]
    (is (nil? (get-in vastaus [:id])) "Ei löydy urakkaa, koska 123 elinvoimakeskusta ei ole.")
    (is (nil? (get-in vastaus [:evk_id])) "Ei löydy elinvoimakeskusta.")
    (is (nil? (get-in vastaus [:luvatut_pisteet])) "Ei löydy pisteitä")
    (is (nil? (get-in vastaus [:toteutuneet_pisteet])) "Ei löydy pisteitä")
    (is (nil? (get-in vastaus [:lupauspaatos])) "Ei löydy lupauspäätöstä")))

(deftest poikkeamat-nousee-oikein-kojelautaan-iin-urakassa
  (let [urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        psu-evk-id (hae-pohjois-suomen-evk-id)
        kayttaja-id (:id +kayttaja-jvh+)

        ;; Tallenna lupauspäätös kantaan
        _ (tallenna-lupauspaatos urakka-id "bonus" 76 92)

        ;; lisää laatupoikkeama hoitokauden alkuun
        _ (i (format "INSERT INTO laatupoikkeama (kohde, tekija, luoja, luotu, aika, kasittelyaika, selvitys_pyydetty, selvitys_annettu, urakka, kuvaus, tr_numero, tr_alkuosa, tr_loppuosa, tr_loppuetaisyys, tr_alkuetaisyys,
          ulkoinen_id, lahde, yllapitokohde, \"sisaltaa-poikkeamaraportin?\")
          VALUES ('Minimi', 'tilaaja', %s, '2024-11-14 16:00:49.791984', '2024-10-01 16:00:31.000000', null, false, false, %s, 'Poikkeama',
           1, 2, 4, 5, 3, null, 'harja-ui', null, null);\n;" kayttaja-id urakka-id))
        ;; lisää laatupoikkeama hoitokauden loppuun
        _ (i (format "INSERT INTO laatupoikkeama (kohde, tekija, luoja, luotu, aika, kasittelyaika, selvitys_pyydetty, selvitys_annettu, urakka, kuvaus, tr_numero, tr_alkuosa, tr_loppuosa, tr_loppuetaisyys, tr_alkuetaisyys,
          ulkoinen_id, lahde, yllapitokohde, \"sisaltaa-poikkeamaraportin?\")
          VALUES ('Minimi2', 'tilaaja', %s, '2024-11-14 16:00:49.791984', '2025-09-30 16:00:31.000000', null, false, false, %s, 'Poikkeama',
           1, 2, 4, 5, 3, null, 'harja-ui', null, null);\n;" kayttaja-id urakka-id))

        ;; lisää turvallisuuspoikkeama hoitokauden alkuun
        _ (i (format "INSERT INTO turvallisuuspoikkeama (urakka, tapahtunut, kasitelty, kuvaus, sairauspoissaolopaivat, sairaalavuorokaudet, luotu, luoja,
        tr_numero, tr_alkuosa, tr_loppuosa, tr_loppuetaisyys, tr_alkuetaisyys, ulkoinen_id, vahinkoluokittelu, vakavuusaste, tyyppi, tyontekijanammatti_muu, tyontekijanammatti, lahde, laatija, tapahtuman_otsikko, paikan_kuvaus, vaarallisten_aineiden_kuljetus, vaarallisten_aineiden_vuoto, tila, turi_id, juurisyy1, juurisyy1_selite, juurisyy2, juurisyy2_selite, juurisyy3, juurisyy3_selite)
        VALUES (%s, '2024-10-01 14:00:00.000000', null, 'abc', null, null, '2024-11-14 16:06:42.425530', %s,
         1, 2, 4, 5, 3, null, '{henkilovahinko}', 'lieva', '{tyotapaturma}', null, 'asentaja','harja-ui', 3, 'Minimi', null, false, false, 'avoin', null, 'puutteelliset_henkilonsuojaimet', null, null, null, null, null);\n" urakka-id kayttaja-id))
        ;; lisää turvallisuuspoikkeama hoitokauden loppuun
        _ (i (format "INSERT INTO turvallisuuspoikkeama (urakka, tapahtunut, kasitelty, kuvaus, sairauspoissaolopaivat, sairaalavuorokaudet, luotu, luoja,
        tr_numero, tr_alkuosa, tr_loppuosa, tr_loppuetaisyys, tr_alkuetaisyys, ulkoinen_id, vahinkoluokittelu, vakavuusaste, tyyppi, tyontekijanammatti_muu, tyontekijanammatti, lahde, laatija, tapahtuman_otsikko, paikan_kuvaus, vaarallisten_aineiden_kuljetus, vaarallisten_aineiden_vuoto, tila, turi_id, juurisyy1, juurisyy1_selite, juurisyy2, juurisyy2_selite, juurisyy3, juurisyy3_selite)
        VALUES (%s, '2025-09-30 14:00:00.000000', null, 'abc', null, null, '2024-1-14 16:06:42.425530', %s,
         1, 2, 4, 5, 3, null, '{henkilovahinko}', 'lieva', '{tyotapaturma}', null, 'asentaja','harja-ui', 3, 'Minimi', null, false, false, 'avoin', null, 'puutteelliset_henkilonsuojaimet', null, null, null, null, null);\n" urakka-id kayttaja-id))
        vastaus (first
                  (kutsu-palvelua (:http-palvelin jarjestelma)
                    :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :hoito
                                                            :hoitokauden-alkuvuosi 2024
                                                            :urakka-idt [urakka-id]
                                                            :evk-idt #{}}))]
    (is (= urakka-id (get-in vastaus [:id])) "Urakka")
    (is (= psu-evk-id (get-in vastaus [:evk_id])) "PSU EVK")
    (is (= 76 (get-in vastaus [:luvatut_pisteet])) "luvatut_pisteet")
    (is (= 2 (get-in vastaus [:avoimet_laatupoikkeamat])) "avoimet_laatupoikkeamat")
    (is (= 2 (get-in vastaus [:avoimet_turvallisuuspoikkeamat])) "avoimet_turvallisuuspoikkeamat")))

(deftest paallystys-tietojen-yhteenveto
  (let [urakka-id (hae-urakan-id-nimella "Utajärven päällystysurakka")
        kohteen-nimi "Tärkeä kohde mt20 2022"
        kohde-id (hae-yllapitokohteen-id-nimella kohteen-nimi)
        vastaus-aloittamatta (first
                               (kutsu-palvelua (:http-palvelin jarjestelma)
                                 :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :paallystys
                                                                         :hoitokauden-alkuvuosi 2022
                                                                         :urakka-idt [urakka-id]
                                                                         :elyt-id #{}}))

        _ (i (format "INSERT INTO public.paallystysilmoitus (paallystyskohde, ilmoitustiedot, luotu, muokattu, luoja, muokkaaja, poistettu, takuupvm, paatos_tekninen_osa, kasittelyaika_tekninen_osa, tila, perustelu_tekninen_osa, asiatarkastus_pvm, asiatarkastus_tarkastaja, asiatarkastus_hyvaksytty, asiatarkastus_lisatiedot, versio, lisatiedot, virhe, virhe_aikaleima)
        VALUES (%s, null, '2024-12-03 12:16:49.479553', '2024-12-03 12:17:24.558653', 3, 3, false, '2027-12-31', 'hyvaksytty', '2024-12-03 00:00:00.000000', 'lukittu', 'aasdasd', null, null, null, null, 2, null, null, null);\n" kohde-id))
        vastaus-aloitettu (first
                            (kutsu-palvelua (:http-palvelin jarjestelma)
                              :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :paallystys
                                                                      :hoitokauden-alkuvuosi 2022
                                                                      :urakka-idt [urakka-id]
                                                                      :evk-idt #{}}))

        _ (u (format "UPDATE paallystysilmoitus SET tila = 'valmis' WHERE paallystyskohde = %s;" kohde-id))
        vastaus-valmis-ei-lahetetty (first
                                      (kutsu-palvelua (:http-palvelin jarjestelma)
                                        :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :paallystys
                                                                                :hoitokauden-alkuvuosi 2022
                                                                                :urakka-idt [urakka-id]
                                                                                :evk-idt #{}}))

        _ (u (format "UPDATE yllapitokohde SET lahetetty = NOW(), lahetysvirhe = 'paha virhe', lahetys_onnistunut = FALSE WHERE id = %s;" kohde-id))
        vastaus-lahetys-epaonnistuu (first
                                      (kutsu-palvelua (:http-palvelin jarjestelma)
                                        :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :paallystys
                                                                                :hoitokauden-alkuvuosi 2022
                                                                                :urakka-idt [urakka-id]
                                                                                :evk-idt #{}}))
        kohteen-odotettu-virhe {:kohdenimi "Tärkeä kohde mt20 2022"
                                :kohdenumero "L42"
                                :lahetysvirhe "paha virhe"
                                :tunnus "B"}
        ;; merkataan vielä lähetys onnistuneeksi ja assertataan niiden määrä
        _ (u (format "UPDATE yllapitokohde SET lahetetty = NOW(), lahetysvirhe = null, lahetys_onnistunut = TRUE WHERE id = %s;" kohde-id))
        vastaus-lahetys-onnistuu (first
                                   (kutsu-palvelua (:http-palvelin jarjestelma)
                                     :hae-urakat-kojelautaan +kayttaja-jvh+ {:urakkatyyppi :paallystys
                                                                             :hoitokauden-alkuvuosi 2022
                                                                             :urakka-idt [urakka-id]
                                                                             :evk-idt #{}}))]
    (is (= urakka-id (get-in vastaus-aloitettu [:id])) "Urakka")
    (is (= 1 (get-in vastaus-aloittamatta [:aloittamatta])) "Kohteita aloittamatta")
    (is (= 1 (get-in vastaus-aloitettu [:yllapitokohteiden_lkm])) "ylläpitokohteiden lkm")
    (is (= 1 (get-in vastaus-lahetys-epaonnistuu [:epaonnistuneet_lahetetyt])) "epäonnistuneet lähetykset")
    (is (= 1 (get-in vastaus-lahetys-onnistuu [:lahetetty_onnistuneesti])) "lahetetty_onnistuneesti")
    (is (= 1 (get-in vastaus-valmis-ei-lahetetty [:valmiit_ei_lahetetty])) "valmis ei lähetetty")
    (is (= 1 (get-in vastaus-aloitettu [:valmis_hyvaksytty])) "valmis hyväksytty")
    (is (= kohteen-odotettu-virhe
          ;; kohteen id voi muuttua kun testidata elää, dissocataan id sen vuoksi niin testi on robustimpi
           (dissoc (first (get-in vastaus-lahetys-epaonnistuu [:virheelliset_kohteet])) :id)) "Kohteen virhetiedot")))

