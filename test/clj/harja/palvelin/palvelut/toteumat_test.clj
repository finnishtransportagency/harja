(ns harja.palvelin.palvelut.toteumat-test
  (:require [clojure.test :refer :all]
            [com.stuartsierra.component :as component]
            [harja
             [pvm :as pvm]
             [testi :refer :all]]
            [harja.kyselyt.paatos-kyselyt :as paatos-kyselyt]
            [harja.kyselyt.bonus-konfiguraatio :as bonus-konfiguraatio-q]
            [harja.kyselyt.konversio :as konv]
            [harja.kyselyt.toteumat :as toteumat-q]
            [harja.palvelin.komponentit.tietokanta :as tietokanta]
            [harja.palvelin.palvelut.toteumat :refer :all]
            [harja.tyokalut.functor :refer [fmap]]
            [harja.palvelin.palvelut.toteumat :as toteumat]
            [harja.palvelin.palvelut.tehtavamaarat :as tehtavamaarat]
            [harja.palvelin.palvelut.materiaalit :refer :all]
            [harja.palvelin.palvelut.karttakuvat :as karttakuvat]
            [harja.palvelin.palvelut.toteumat-tarkistukset :as toteuma-tarkistukset]
            [harja.palvelin.palvelut.valikatselmus.valikatselmus-lukitus :as valikatselmus-lukitus]
            [harja.palvelin.integraatiot.integraatioloki :as integraatioloki]
            [slingshot.slingshot :refer [try+]]))

(defn jarjestelma-fixture [testit]
  (alter-var-root #'jarjestelma
    (fn [_]
      (let [tietokanta (tietokanta/luo-tietokanta testitietokanta)]
        (component/start
          (component/system-map
            :db tietokanta
            :db-replica tietokanta
            :http-palvelin (testi-http-palvelin)
            :karttakuvat (component/using
                           (karttakuvat/luo-karttakuvat)
                           [:http-palvelin :db])
            :integraatioloki (component/using
                               (integraatioloki/->Integraatioloki nil)
                               [:db])
            :toteumat (component/using
                        (toteumat/->Toteumat)
                        [:http-palvelin :db :db-replica :karttakuvat])
            :hae-toteuman-materiaalitiedot (component/using
                                             (->Materiaalit)
                                             [:http-palvelin :db])
            :tehtavamaarat (component/using
                             (tehtavamaarat/->Tehtavamaarat false)
                             [:http-palvelin :db]))))))

  (testit)
  (alter-var-root #'jarjestelma component/stop))


(use-fixtures :each (compose-fixtures
                      jarjestelma-fixture
                      urakkatieto-fixture))

(deftest maarien-toteuman-poisto-tarkistaa-urakan
  (let [urakka-id @oulun-alueurakan-2005-2010-id
        toinen-urakka-id @oulun-alueurakan-2014-2019-id
        toteuma-id (ffirst (q (str "SELECT id FROM toteuma WHERE urakka = " urakka-id
                                   " AND poistettu IS NOT TRUE LIMIT 1")))
        poistettu? #(ffirst (q (str "SELECT poistettu FROM toteuma WHERE id = " toteuma-id)))]
    (is (some? toteuma-id))
    (is (thrown? SecurityException
          (toteumat/poista-maarien-toteuma! (:db jarjestelma) +kayttaja-jvh+
            {:urakka-id toinen-urakka-id :toteuma-id toteuma-id})))
    (is (not (poistettu?)))
    (toteumat/poista-maarien-toteuma! (:db jarjestelma) +kayttaja-jvh+
      {:urakka-id urakka-id :toteuma-id toteuma-id})
    (is (true? (poistettu?)))))

(deftest maarien-toteuman-poisto-tarkistaa-lukituksen
  (let [db (:db jarjestelma)
        urakka-id @iin-maanteiden-hoitourakan-2021-2026-id
        kayttaja-id (:id +kayttaja-jvh+)
        paiva (pvm/->pvm "15.02.2022")
        toteuma-id (toteumat-q/luo-uusi-toteuma db
                     {:urakka urakka-id :alkanut paiva :paattynyt paiva
                      :tyyppi "kokonaishintainen" :kayttaja kayttaja-id :lahde "harja-ui"
                      :sopimus (hae-iin-maanteiden-hoitourakan-2021-2026-sopimus-id)
                      :suorittaja nil :ytunnus nil :lisatieto nil :ulkoinen_id nil :reitti nil
                      :numero nil :alkuosa nil :alkuetaisyys nil :loppuosa nil :loppuetaisyys nil
                      :tyokonetyyppi nil :tyokonetunniste nil :tyokoneen-lisatieto nil})
        poistettu? #(ffirst (q (str "SELECT poistettu FROM toteuma WHERE id = " toteuma-id)))]
    (u (str "INSERT INTO paatos_tavoitehinnan_muutos "
         "(urakkaid, hoitokauden_alkuvuosi, tavoitehinta, luoja) VALUES ("
         urakka-id ", 2021, 1000, " kayttaja-id ")"))
    (is (thrown-with-msg? IllegalArgumentException #"lukitsee hoitovuoden 2021"
          (toteumat/poista-maarien-toteuma! db +kayttaja-jvh+
            {:urakka-id urakka-id :toteuma-id toteuma-id})))
    (is (not (poistettu?)))
    (u (str "UPDATE paatos_tavoitehinnan_muutos SET poistettu = TRUE WHERE urakkaid = " urakka-id
         " AND hoitokauden_alkuvuosi = 2021"))
    (toteumat/poista-maarien-toteuma! db +kayttaja-jvh+
      {:urakka-id urakka-id :toteuma-id toteuma-id})
    (is (true? (poistettu?)))))

(deftest maarien-toteuman-muokkaus-tarkistaa-urakan
  (let [urakka-id @oulun-alueurakan-2005-2010-id
        toinen-urakka-id @oulun-alueurakan-2014-2019-id
        toteuma-id (ffirst (q (str "SELECT id FROM toteuma WHERE urakka = " urakka-id
                               " AND poistettu IS NOT TRUE LIMIT 1")))
        tehtava-id (hae-toimenpidekoodin-id "Pysäkkikatoksen uusiminen" "20191")]
    (is (some? toteuma-id))
    (is (thrown? SecurityException
          (toteumat/tallenna-toteuma! (:db jarjestelma) +kayttaja-jvh+
            {:urakka-id toinen-urakka-id :loppupvm (pvm/->pvm "15.02.2016")
             :tyyppi :maaramitattava
             :toteumat [{:toteuma-id toteuma-id :tehtava {:id tehtava-id} :maara 1}]})))
    (is (= urakka-id (ffirst (q (str "SELECT urakka FROM toteuma WHERE id = " toteuma-id)))))))

(deftest materiaalitoteuman-lopetuspaivan-lukitus
  (let [db (:db jarjestelma)
        urakka-id @iin-maanteiden-hoitourakan-2021-2026-id
        sopimus-id (hae-iin-maanteiden-hoitourakan-2021-2026-sopimus-id)
        toteuma {:id -1 :urakka urakka-id :sopimus sopimus-id
                 :alkanut (pvm/->pvm "30.09.2022") :paattynyt (pvm/->pvm "01.10.2022")
                 :tyyppi "materiaali" :lisatieto "Lopetuspäivän lukitustesti"}
        tallennetut #(ffirst (q "SELECT count(*) FROM toteuma WHERE lisatieto = 'Lopetuspäivän lukitustesti' AND poistettu IS NOT TRUE"))]
    (u (str "INSERT INTO paatos_tavoitehinnan_muutos "
         "(urakkaid, hoitokauden_alkuvuosi, tavoitehinta, luoja) VALUES ("
         urakka-id ", 2022, 1000, " (:id +kayttaja-jvh+) ")"))
    (is (thrown-with-msg? IllegalArgumentException #"lukitsee hoitovuoden 2022"
          (toteumat/tallenna-toteuma-ja-toteumamateriaalit db +kayttaja-jvh+
            toteuma [] nil sopimus-id)))
    (is (zero? (tallennetut)))
    (u (str "UPDATE paatos_tavoitehinnan_muutos SET poistettu = TRUE WHERE urakkaid = " urakka-id
         " AND hoitokauden_alkuvuosi = 2022"))
    (toteumat/tallenna-toteuma-ja-toteumamateriaalit db +kayttaja-jvh+ toteuma [] nil sopimus-id)
    (is (= 1 (tallennetut)))))

;; käyttää testidata.sql:stä tietoa
(deftest erilliskustannukset-haettu-oikein
  (let [alkupvm (pvm/luo-pvm 2005 9 1)
        loppupvm (pvm/luo-pvm 2006 10 30)
        res (kutsu-palvelua (:http-palvelin jarjestelma)
              :urakan-erilliskustannukset +kayttaja-jvh+
              {:urakka-id @oulun-alueurakan-2005-2010-id
               :alkupvm alkupvm
               :loppupvm loppupvm})
        oulun-alueurakan-toiden-lkm (ffirst (q
                                              (str "SELECT count(*)
                                                       FROM erilliskustannus
                                                      WHERE sopimus IN (SELECT id FROM sopimus WHERE urakka = " @oulun-alueurakan-2005-2010-id
                                                ") AND laskutuskuukausi >= '2005-10-01' AND laskutuskuukausi <= '2006-09-30'")))]
    (is (= (count res) oulun-alueurakan-toiden-lkm) "Erilliskustannusten määrä")))

(deftest tallenna-erilliskustannus-testi
  (let [hoitokauden-alkupvm (pvm/luo-pvm 2005 9 1) ;;1.10.2005
        hoitokauden-loppupvm (pvm/luo-pvm 2006 10 30) ;;30.9.2006
        toteuman-pvm (pvm/luo-pvm 2005 11 12)
        toteuman-lisatieto "Testikeissin lisätieto"
        ek {:urakka-id @oulun-alueurakan-2005-2010-id
            :alkupvm hoitokauden-alkupvm
            :loppupvm hoitokauden-loppupvm
            :pvm toteuman-pvm
            :laskutuskuukausi toteuman-pvm
            :rahasumma 20000.0
            :indeksin_nimi "MAKU 2005" :toimenpideinstanssi 1 :sopimus 1
            :tyyppi "asiakastyytyvaisyysbonus" :lisatieto toteuman-lisatieto}
        maara-ennen-lisaysta (ffirst (q
                                       (str "SELECT count(*)
                                                       FROM erilliskustannus
                                                      WHERE sopimus IN (SELECT id FROM sopimus WHERE urakka = " @oulun-alueurakan-2005-2010-id
                                         ") AND pvm >= '2005-10-01' AND pvm <= '2006-09-30'")))
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :tallenna-erilliskustannus +kayttaja-jvh+ ek)
        lisatty (first (filter #(and
                                  (= (:pvm %) toteuman-pvm)
                                  (= (:lisatieto %) toteuman-lisatieto)) vastaus))]
    (is (= (:pvm lisatty) toteuman-pvm) "Tallennetun erilliskustannuksen pvm")
    (is (= (:laskutuskuukausi lisatty) toteuman-pvm) "Tallennetun erilliskustannuksen pvm")
    (is (= (:lisatieto lisatty) toteuman-lisatieto) "Tallennetun erilliskustannuksen lisätieto")
    (is (= (:indeksin_nimi lisatty) "MAKU 2005") "Tallennetun erilliskustannuksen indeksin nimi")
    (is (= (:rahasumma lisatty) 20000.0) "Tallennetun erilliskustannuksen pvm")
    (is (= (:urakka lisatty) @oulun-alueurakan-2005-2010-id) "Oikea urakka")
    (is (= (:toimenpideinstanssi lisatty) 1) "Tallennetun erilliskustannuksen tp")
    (is (= (count vastaus) (+ 1 maara-ennen-lisaysta)) "Tallennuksen jälkeen erilliskustannusten määrä")

    ;; Testaa päivittämistä

    (let [ek-id (:id lisatty)
          vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                    :tallenna-erilliskustannus +kayttaja-jvh+
                    (assoc ek
                      :id ek-id
                      :indeksin_nimi "MAKU 2010"))
          paivitetty (first (filter #(= (:id %)
                                        ek-id)
                              vastaus))]
      (is (= (:indeksin_nimi paivitetty) "MAKU 2010") "Tallennetun erilliskustannuksen indeksin nimi"))

    ;; Testaa virheellinen päivitys vaihtamalla urakka

    (let [ek-id (:id lisatty)
          _ (is (thrown? SecurityException (kutsu-palvelua (:http-palvelin jarjestelma)
                                             :tallenna-erilliskustannus +kayttaja-jvh+
                                             (assoc ek
                                               :id ek-id
                                               :indeksin_nimi "MAKSU 2015"
                                               :urakka-id @oulun-alueurakan-2014-2019-id))))
          urakka (ffirst (q (str "SELECT urakka FROM erilliskustannus WHERE id = " ek-id ";")))
          indeksin-nimi (ffirst (q (str "SELECT indeksin_nimi FROM erilliskustannus WHERE id = " ek-id ";")))]
      (is (= urakka @oulun-alueurakan-2005-2010-id) "Virheellistä urakkaa ei päivitetty")
      (is (= indeksin-nimi "MAKU 2010") "Virheellistä indeksiä ei päivitetty"))

    ;; Testaa poistetuksi merkitsemistä
    (let [ek-id (:id lisatty)
          poistettu-id (kutsu-palvelua (:http-palvelin jarjestelma)
                         :poista-erilliskustannus +kayttaja-jvh+
                         {:id ek-id
                          :urakka-id @oulun-alueurakan-2005-2010-id})
          poistettu? (ffirst (q (str "SELECT poistettu FROM erilliskustannus WHERE id = " ek-id ";")))]
      (is (= poistettu-id ek-id) "Poistetun erilliskustannuksen id")
      (is (= poistettu? true)))

    ;; Siivoa
    (u
      (str "DELETE FROM erilliskustannus
                    WHERE pvm = '2005-12-12' AND lisatieto = '" toteuman-lisatieto "'"))))

(defn- luo-testi-bonus [urakka-id sopimus-id toimenpideinstanssi-id lisatieto tyyppi rahasumma]
  {:urakka-id urakka-id
   :sopimus sopimus-id
   :toimenpideinstanssi toimenpideinstanssi-id
   :pvm (pvm/->pvm "15.10.2021")
   :laskutuskuukausi (pvm/->pvm "15.10.2021")
   :rahasumma rahasumma
   :indeksin_nimi "MAKU 2020"
   :tyyppi tyyppi
   :lisatieto lisatieto
   :palauta-tallennettu? true})

(deftest tallenna-erilliskustannus-hylkaa-bonusprofiilin-vastaisen-mhu-bonuksen-domain-virheena
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        sopimus-id (hae-iin-maanteiden-hoitourakan-2021-2026-sopimus-id)
        toimenpideinstanssi-id (hae-toimenpideinstanssi-id-nimella "Iin MHU 2021-2026 MHU ja HJU Hoidon johto")
        lisatieto "Bonusprofiilin vastainen write-path testi"
        bonus (luo-testi-bonus urakka-id sopimus-id toimenpideinstanssi-id lisatieto "muu-bonus" 1234.0)
        maara-ennen (ffirst (q (format "SELECT count(*) FROM erilliskustannus WHERE lisatieto = '%s' AND urakka = %s"
                                 lisatieto urakka-id)))]
    (try+
      (tallenna-erilliskustannus (:db jarjestelma) +kayttaja-jvh+ bonus)
      (is false "Tallennuksen pitäisi hylätä bonusprofiilin vastainen bonus domain-virheellä")
      (catch [:type :bonus-kirjausvirhe] {:keys [virheet bonus-kirjausvirhe]}
        (is (= :bonus-kirjausvirhe/laji-ei-sallittu (:koodi (first virheet))))
        (is (= :bonus-kirjausvirhe/laji-ei-sallittu (:koodi bonus-kirjausvirhe)))))
    (let [maara-jalkeen (ffirst (q (format "SELECT count(*) FROM erilliskustannus WHERE lisatieto = '%s' AND urakka = %s"
                                     lisatieto urakka-id)))]
      (is (= maara-ennen maara-jalkeen) "Hylätty bonus ei saa kirjoittua tietokantaan"))))

(deftest tallenna-erilliskustannus-sallii-urakkarajatun-liikennevahinkobonuksen
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        sopimus-id (hae-iin-maanteiden-hoitourakan-2021-2026-sopimus-id)
        toimenpideinstanssi-id (hae-toimenpideinstanssi-id-nimella "Iin MHU 2021-2026 MHU ja HJU Hoidon johto")
        profiili-id (ffirst (q "SELECT id FROM bonus_profiili WHERE nimi = 'teiden-hoito-bonus-2021-2024'"))
        bonus-laji-id (ffirst (q "SELECT id FROM bonus_laji WHERE koodi = 'liikennevahinkojen_aiheuttajien_selvitysbonus'"))
        integraatio-id (ffirst (q "SELECT id FROM kayttaja WHERE kayttajanimi = 'Integraatio'"))
        olemassa-oleva-profiilirivi-id (ffirst (q "SELECT bpr.id
                                                           FROM bonus_profiili_rivi bpr
                                                                  JOIN bonus_profiili bp ON bp.id = bpr.bonus_profiili_id
                                                                  JOIN bonus_laji bl ON bl.id = bpr.bonus_laji_id
                                                          WHERE bp.nimi = 'teiden-hoito-bonus-2021-2024'
                                                            AND bl.koodi = 'liikennevahinkojen_aiheuttajien_selvitysbonus'"))
        [profiilirivi-id profiilirivi-lisatty?]
        (if olemassa-oleva-profiilirivi-id
          [olemassa-oleva-profiilirivi-id false]
          [(ffirst (q (format "INSERT INTO bonus_profiili_rivi
                               (bonus_profiili_id, bonus_laji_id, toimenpiderajauksen_tyyppi,
                                toimenpide_t2_koodi, jarjestys, aktiivinen,
                                luoja, luotu, muokkaaja, muokattu)
                               VALUES (%s, %s, 't2-koodi', '23150', 3, TRUE,
                                       %s, CURRENT_TIMESTAMP, %s, CURRENT_TIMESTAMP)
                               RETURNING id"
                              profiili-id bonus-laji-id integraatio-id integraatio-id)))
           true])
        linkki-oli-olemassa? (pos? (ffirst (q (format "SELECT count(*) FROM bonus_profiili_rivi_urakka
                                                       WHERE bonus_profiili_rivi_id = %s AND urakka_id = %s"
                                                    profiilirivi-id urakka-id))))
        lisatieto "Urakkarajatun liikennevahinkobonuksen tallennustesti"]
    (u (format "INSERT INTO bonus_profiili_rivi_urakka
                 (bonus_profiili_rivi_id, urakka_id, luoja, luotu, muokkaaja, muokattu)
                VALUES (%s, %s, %s, CURRENT_TIMESTAMP, %s, CURRENT_TIMESTAMP)
                ON CONFLICT (bonus_profiili_rivi_id, urakka_id) DO NOTHING"
               profiilirivi-id urakka-id integraatio-id integraatio-id))
    (try
      (let [tallennettu (tallenna-erilliskustannus
                          (:db jarjestelma)
                          +kayttaja-jvh+
                          (luo-testi-bonus urakka-id sopimus-id toimenpideinstanssi-id lisatieto
                            "liikennevahinkojen_aiheuttajien_selvitysbonus" 1234.0))]
        (is (= "liikennevahinkojen_aiheuttajien_selvitysbonus" (:tyyppi tallennettu))
          "Urakkarajattu liikennevahinkobonus pitää voida tallentaa sallitulle urakalle"))
      (finally
        (u (format "DELETE FROM erilliskustannus WHERE lisatieto = '%s' AND urakka = %s"
             lisatieto urakka-id))
        (when-not linkki-oli-olemassa?
          (u (format "DELETE FROM bonus_profiili_rivi_urakka
                       WHERE bonus_profiili_rivi_id = %s AND urakka_id = %s"
                     profiilirivi-id urakka-id)))
        (when profiilirivi-lisatty?
          (u (format "DELETE FROM bonus_profiili_rivi WHERE id = %s" profiilirivi-id)))))))

(deftest tallenna-erilliskustannus-hylkaa-urakkarajauksen-ulkopuolisen-liikennevahinkobonuksen
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        sopimus-id (hae-iin-maanteiden-hoitourakan-2021-2026-sopimus-id)
        toimenpideinstanssi-id (hae-toimenpideinstanssi-id-nimella "Iin MHU 2021-2026 MHU ja HJU Hoidon johto")
        lisatieto "Liikennevahinkobonuksen urakkarajaustesti"
        bonus (luo-testi-bonus urakka-id sopimus-id toimenpideinstanssi-id lisatieto
                "liikennevahinkojen_aiheuttajien_selvitysbonus" 1234.0)
        maara-ennen (ffirst (q (format "SELECT count(*) FROM erilliskustannus WHERE lisatieto = '%s' AND urakka = %s"
                                 lisatieto urakka-id)))]
    (try+
      (tallenna-erilliskustannus (:db jarjestelma) +kayttaja-jvh+ bonus)
      (is false "Urakkarajauksen ulkopuolinen liikennevahinkobonus pitää hylätä")
      (catch [:type :bonus-kirjausvirhe] {:keys [virheet bonus-kirjausvirhe]}
        (is (= :bonus-kirjausvirhe/laji-ei-sallittu (:koodi (first virheet))))
        (is (= :bonus-kirjausvirhe/laji-ei-sallittu (:koodi bonus-kirjausvirhe)))))
    (let [maara-jalkeen (ffirst (q (format "SELECT count(*) FROM erilliskustannus WHERE lisatieto = '%s' AND urakka = %s"
                                     lisatieto urakka-id)))]
      (is (= maara-ennen maara-jalkeen) "Hylätty bonus ei saa kirjoittua tietokantaan"))))

(deftest tallenna-erilliskustannus-sallii-bonusprofiilin-mukaisen-mhu-bonuksen
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        sopimus-id (hae-iin-maanteiden-hoitourakan-2021-2026-sopimus-id)
        toimenpideinstanssi-id (hae-toimenpideinstanssi-id-nimella "Iin MHU 2021-2026 MHU ja HJU Hoidon johto")
        lisatieto "Bonusprofiilin mukainen write-path testi"
        bonus (luo-testi-bonus urakka-id sopimus-id toimenpideinstanssi-id lisatieto "asiakastyytyvaisyysbonus" 4321.0)
        tallennettu (tallenna-erilliskustannus (:db jarjestelma) +kayttaja-jvh+ bonus)]
    (is (= urakka-id (:urakka tallennettu)) "Sallittu bonus tallentuu edelleen oikealle urakalle")
    (is (= toimenpideinstanssi-id (:toimenpideinstanssi tallennettu)) "Sallittu bonus tallentuu oikeaan toimenpideinstanssiin")
    (is (= lisatieto (:lisatieto tallennettu)) "Sallittu bonus palautuu write-pathilta ennallaan")
    (u (format "DELETE FROM erilliskustannus WHERE id = %s" (:id tallennettu)))))

(deftest vhu-bonuksen-kirjausrajoitus-hyvaksyy-muokkauksen-mutta-estaa-ylimaaraisen
  (let [urakka-id (hae-urakan-id-nimella "Rentoselän urakka")
        sopimus-id (ffirst
                     (q (str "SELECT id FROM sopimus WHERE urakka = " urakka-id
                          " AND paasopimus IS NULL")))
        tpi-id (ffirst
                 (q (str "SELECT id FROM toimenpideinstanssi
                           WHERE urakka = " urakka-id "
                             AND nimi = 'Kauppamerenkulun kustannukset TP'
                           LIMIT 1")))
        lisatieto-etuliite "VHU bonuskirjausrajan testi"
        bonus-pohja (-> (luo-testi-bonus
                          urakka-id sopimus-id tpi-id
                          lisatieto-etuliite
                          "biohajoavan_oljyn_kayttobonus"
                          5000.0)
                      (assoc :pvm (pvm/->pvm "15.10.2024")
                        :laskutuskuukausi (pvm/->pvm "15.10.2024")))]
    (try
      (let [ensimmainen (tallenna-erilliskustannus
                          (:db jarjestelma)
                          +kayttaja-jvh+
                          (assoc bonus-pohja :lisatieto (str lisatieto-etuliite " 1")))
            toinen (tallenna-erilliskustannus
                     (:db jarjestelma)
                     +kayttaja-jvh+
                     (assoc bonus-pohja :lisatieto (str lisatieto-etuliite " 2")))]
        (is (some? (:id ensimmainen)))
        (is (some? (:id toinen)))
        (is (= 2 (ffirst
                   (q (format "SELECT COUNT(*) FROM erilliskustannus
                               WHERE urakka = %s
                                 AND tyyppi = 'biohajoavan_oljyn_kayttobonus'
                                 AND poistettu IS NOT TRUE
                                 AND lisatieto LIKE '%s%%'"
                        urakka-id lisatieto-etuliite)))))
        (let [profiilirivi (first
                             (bonus-konfiguraatio-q/hae-bonus-profiilin-rivit
                               (:db jarjestelma)
                               {:bonus_profiili_id (ffirst
                                                     (q "SELECT id FROM bonus_profiili WHERE nimi = 'vhu26'"))
                                :urakka_id urakka-id
                                :toimenpideinstanssi_id tpi-id}))]
          (is (= 2
                (get-in profiilirivi [:profiilirivi :kirjausten-maksimimaara-hoitovuodessa]))))
        (is (= 2
              (:maara
                (first
                  (bonus-konfiguraatio-q/laske-bonus-kirjaukset-hoitovuodessa
                    (:db jarjestelma)
                    {:urakka_id urakka-id
                     :hoitokauden-alkupvm (pvm/hoitokauden-alkupvm 2024)
                     :hoitokauden-loppupvm (pvm/hoitokauden-loppupvm 2025)
                     :bonustyyppi "biohajoavan_oljyn_kayttobonus"
                     :bonus_id nil})))))
        (is (= 2
              (pvm/paivamaara->mhu-hoitovuosi-nro
                (pvm/->pvm "01.10.2023")
                (:pvm bonus-pohja))))
        (tallenna-erilliskustannus
          (:db jarjestelma)
          +kayttaja-jvh+
          (assoc bonus-pohja
            :id (:id ensimmainen)
            :palauta-tallennettu? true
            :lisatieto (str lisatieto-etuliite " 1 muokattu")))
        (is (= (str lisatieto-etuliite " 1 muokattu")
              (ffirst
                (q (format "SELECT lisatieto FROM erilliskustannus WHERE id = %s"
                     (:id ensimmainen))))))
        (try+
          (tallenna-erilliskustannus
            (:db jarjestelma)
            +kayttaja-jvh+
            (assoc bonus-pohja :lisatieto (str lisatieto-etuliite " 3")))
          (is false "Kolmannen saman hoitovuoden bioöljybonuksen kirjaamisen pitäisi epäonnistua")
          (catch [:type :bonus-kirjausvirhe] {:keys [bonus-kirjausvirhe]}
            (is (= :bonus-kirjausvirhe/kirjausraja-taynna
                  (:koodi bonus-kirjausvirhe)))
            (is (= 2 (:maksimi bonus-kirjausvirhe)))
            (is (= 2 (:kaytetty bonus-kirjausvirhe)))))
        (tallenna-erilliskustannus
          (:db jarjestelma)
          +kayttaja-jvh+
          (assoc bonus-pohja
            :tyyppi "korjausaikabonus"
            :rahasumma 1000.0
            :lisatieto (str lisatieto-etuliite " korjausaika 1")))
        (try+
          (tallenna-erilliskustannus
            (:db jarjestelma)
            +kayttaja-jvh+
            (assoc bonus-pohja
              :tyyppi "korjausaikabonus"
              :rahasumma 1000.0
              :lisatieto (str lisatieto-etuliite " korjausaika 2")))
          (is false "Toisen saman hoitovuoden korjausaikabonuksen kirjaamisen pitäisi epäonnistua")
          (catch [:type :bonus-kirjausvirhe] {:keys [bonus-kirjausvirhe]}
            (is (= :bonus-kirjausvirhe/kirjausraja-taynna
                  (:koodi bonus-kirjausvirhe)))
            (is (= 1 (:maksimi bonus-kirjausvirhe)))
            (is (= 1 (:kaytetty bonus-kirjausvirhe))))))
      (finally
        (u (format "DELETE FROM erilliskustannus WHERE urakka = %s AND lisatieto LIKE '%s%%'"
             urakka-id lisatieto-etuliite))))))

(deftest mhu-bonuksen-kirjaus-muokkaus-ja-poisto-estyy-lukitussa-hoitovuodessa
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        sopimus-id (hae-iin-maanteiden-hoitourakan-2021-2026-sopimus-id)
        toimenpideinstanssi-id (hae-toimenpideinstanssi-id-nimella "Iin MHU 2021-2026 MHU ja HJU Hoidon johto")
        lisatieto "Lukitun hoitovuoden bonustesti"
        bonus (luo-testi-bonus urakka-id sopimus-id toimenpideinstanssi-id lisatieto "asiakastyytyvaisyysbonus" 4321.0)
        db (:db jarjestelma)
        kayttaja +kayttaja-jvh+
        tarkistetut (atom [])
        tallennettu (with-redefs [valikatselmus-lukitus/ominaisuuden-muokkaus-sallittu? (fn [& _] true)]
                      (toteumat/tallenna-erilliskustannus db kayttaja bonus))]
    (try
      (with-redefs [valikatselmus-lukitus/ominaisuuden-muokkaus-sallittu?
                    (fn [_ tarkistettava-urakka hoitovuosi ominaisuus]
                      (swap! tarkistetut conj [tarkistettava-urakka hoitovuosi ominaisuus])
                      false)]
        (is (thrown-with-msg? IllegalArgumentException #"lukitsee hoitovuoden"
              (toteumat/tallenna-erilliskustannus db kayttaja bonus)))
        (is (thrown-with-msg? IllegalArgumentException #"lukitsee hoitovuoden"
              (toteumat/tallenna-erilliskustannus
                db kayttaja
                (assoc bonus :id (:id tallennettu) :pvm (pvm/->pvm "15.10.2022")))))
        (is (thrown-with-msg? IllegalArgumentException #"lukitsee hoitovuoden"
              (toteumat/poista-erilliskustannus
                db kayttaja {:id (:id tallennettu) :urakka-id urakka-id}))))
      (is (= [[urakka-id 2021 :bonus]
              [urakka-id 2021 :bonus]
              [urakka-id 2021 :bonus]]
            @tarkistetut))
      (is (false? (ffirst (q (format "SELECT poistettu FROM erilliskustannus WHERE id = %s" (:id tallennettu)))))
        "Lukitun bonuksen poisto ei saa muuttaa tietokantaa")
      (finally
        (u (format "DELETE FROM erilliskustannus WHERE id = %s" (:id tallennettu)))))))

(deftest mhu-bonuksen-tallennus-estyy-poytakirjaraporttipaatoksen-jalkeen
  (let [db (:db jarjestelma)
        urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        sopimus-id (hae-iin-maanteiden-hoitourakan-2021-2026-sopimus-id)
        toimenpideinstanssi-id (hae-toimenpideinstanssi-id-nimella "Iin MHU 2021-2026 MHU ja HJU Hoidon johto")
        hoitovuosi 2024
        paatos (paatos-kyselyt/tee-poytakirjan-raporttipaatos
                 db {:urakkaid urakka-id
                     :hoitokauden_alkuvuosi hoitovuosi
                     :tarkistettu (pvm/nyt)
                     :luoja (:id +kayttaja-jvh+)})
        bonus-pvm (pvm/->pvm "15.10.2024")
        bonus (assoc (luo-testi-bonus urakka-id sopimus-id toimenpideinstanssi-id
                       "Raporttipäätöksen lukitsema bonus" "asiakastyytyvaisyysbonus" 4321.0)
                :pvm bonus-pvm
                :laskutuskuukausi bonus-pvm)]
    (try
      (is (false? (valikatselmus-lukitus/ominaisuuden-muokkaus-sallittu?
                    db urakka-id hoitovuosi :bonus)))
      (is (thrown-with-msg? IllegalArgumentException #"lukitsee hoitovuoden"
            (toteumat/tallenna-erilliskustannus db +kayttaja-jvh+ bonus)))
      (finally
        (paatos-kyselyt/poista-poytakirjan-raporttipaatos
          db urakka-id (:id +kayttaja-jvh+) (:id paatos))
        (u "DELETE FROM erilliskustannus WHERE lisatieto = 'Raporttipäätöksen lukitsema bonus'")))))

(deftest bonus-write-path-validoitava-rajautuu-vain-mhu-bonuslajeihin
  (is (= true (#'toteumat/bonus-write-path-validoitava? "asiakastyytyvaisyysbonus"))
    "MHU-bonuslajin pitää mennä write-path-validoinnin läpi")
  (is (= false (#'toteumat/bonus-write-path-validoitava? "yllapidon_bonus"))
    "Ylläpidon bonus ei saa ajautua MHU-bonusten write-path-validointiin")
  (is (= false (#'toteumat/bonus-write-path-validoitava? "akillinen-hoitotyo"))
    "Muiden erilliskustannustyyppien ei pidä ajautua bonusvalidointiin")
  (is (= false (#'toteumat/bonuksen-lukitus-kaytossa? "lupausbonus"))
    "Sisäisen lupausbonuksen käsittelyä ei pidä estää sanktiolukituksella"))


(deftest tallenna-muut-tyot-toteuma-testi
  (let [tyon-pvm (konv/sql-timestamp (pvm/luo-pvm 2005 11 24)) ;;24.12.2005
        hoitokausi-aloituspvm (pvm/luo-pvm 2005 9 1) ; 1.10.2005
        hoitokausi-lopetuspvm (pvm/luo-pvm 2006 8 30) ;30.9.2006
        toteuman-lisatieto "Testikeissin lisätieto2"
        tyo {:urakka-id @oulun-alueurakan-2005-2010-id :sopimus-id @oulun-alueurakan-2005-2010-paasopimuksen-id
             :alkanut tyon-pvm :paattynyt tyon-pvm
             :hoitokausi-aloituspvm hoitokausi-aloituspvm :hoitokausi-lopetuspvm hoitokausi-lopetuspvm
             :suorittajan-nimi "Alihankkijapaja Ky" :suorittajan-ytunnus "123456-Y"
             :tyyppi :muutostyo
             :lisatieto toteuman-lisatieto
             :tehtava {:paivanhinta 456, :maara 2, :toimenpidekoodi 1368}}
        maara-ennen-lisaysta (ffirst (q
                                       (str "SELECT count(*)
                                               FROM toteuma
                                              WHERE urakka = " @oulun-alueurakan-2005-2010-id "
                                                     AND sopimus = " @oulun-alueurakan-2005-2010-paasopimuksen-id "
                                                    AND tyyppi IN ('muutostyo', 'lisatyo', 'akillinen-hoitotyo', 'vahinkojen-korjaukset')
                                                    AND alkanut >= to_date('1-10-2005', 'DD-MM-YYYY')
                                                    AND paattynyt <= to_date('30-09-2006', 'DD-MM-YYYY');;")))
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :tallenna-muiden-toiden-toteuma +kayttaja-jvh+ tyo)
        lisatty (first (filter #(and
                                  (= (:lisatieto %) toteuman-lisatieto)) vastaus))]
    (is (= (count vastaus) (+ 1 maara-ennen-lisaysta)) "Tallennuksen jälkeen muiden töiden määrä")
    (is (= (:alkanut lisatty) tyon-pvm) "Tallennetun muun työn alkanut pvm")
    (is (= (:paattynyt lisatty) tyon-pvm) "Tallennetun muun työn paattynyt pvm")
    (is (= (:tyyppi lisatty) :muutostyo) "Tallennetun muun työn tyyppi")
    (is (= (:lisatieto lisatty) toteuman-lisatieto) "Tallennetun erilliskustannuksen lisätieto")
    (is (= (get-in lisatty [:tehtava :paivanhinta]) 456.0) "Tallennetun muun työn päivänhinta")
    (is (= (get-in lisatty [:tehtava :maara]) 2.0) "Tallennetun muun työn määrä")
    (is (= (get-in lisatty [:tehtava :toimenpidekoodi]) 1368) "Tallennetun muun työn toimenpidekoodi")

    ;; Testaa päivitys

    (let [toteuma-id (get-in lisatty [:toteuma :id])
          vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                    :tallenna-muiden-toiden-toteuma +kayttaja-jvh+
                    (assoc tyo
                      :toteuma {:id toteuma-id}
                      :lisatieto "Testikeissi"))
          paivitetty (first (filter #(= (get-in % [:toteuma :id])
                                        toteuma-id)
                              vastaus))]

      (is (= (:lisatieto paivitetty) "Testikeissi") "Päivitetyn erilliskustannuksen lisätieto"))

    ;; Testaa virheellinen päivitys vaihtamalla urakka

    (try
      (let [toteuma-id (get-in lisatty [:toteuma :id])
            _ (kutsu-palvelua (:http-palvelin jarjestelma)
                :tallenna-muiden-toiden-toteuma +kayttaja-jvh+
                (assoc tyo
                  :toteuma {:id toteuma-id}
                  :urakka-id @oulun-alueurakan-2014-2019-id))])
      (is false "Päivitys sallittiin virheellisesti")
      (catch Exception e
        (is true "Päivitystä ei sallittu")))

    ;; Siivotaan lisätyt rivit pois
    (u
      (str "DELETE FROM toteuma_tehtava
                    WHERE toteuma = " (get-in lisatty [:toteuma :id])))
    (u
      (str "DELETE FROM toteuma
                    WHERE id = " (get-in lisatty [:toteuma :id])))))


(defn- luo-testi-yksikkohintainen-tyo [urakka-id sopimus-id tyon-pvm hoitokausi-aloituspvm hoitokausi-lopetuspvm lisatieto]
  {:urakka-id urakka-id
   :sopimus-id sopimus-id
   :alkanut tyon-pvm :paattynyt tyon-pvm
   :hoitokausi-aloituspvm hoitokausi-aloituspvm
   :hoitokausi-lopetuspvm hoitokausi-lopetuspvm
   :suorittajan-nimi "Alihankkijapaja Ky" :suorittajan-ytunnus "123456-Y"
   :tyyppi :yksikkohintainen
   :toteuma-id nil
   :lisatieto lisatieto
   :tehtavat [{:toimenpidekoodi 1368 :maara 333}]})

(deftest tallenna-yksikkohintainen-toteuma-testi
  (let [tyon-pvm (konv/sql-timestamp (pvm/luo-pvm 2005 11 24)) ;;24.12.2005
        hoitokausi-aloituspvm (pvm/luo-pvm 2005 9 1) ; 1.10.2005
        hoitokausi-lopetuspvm (pvm/luo-pvm 2006 8 30) ;30.9.2006
        urakka-id @oulun-alueurakan-2005-2010-id
        toteuman-lisatieto "Testikeissin lisätieto4"
        tyo (luo-testi-yksikkohintainen-tyo urakka-id @oulun-alueurakan-2005-2010-paasopimuksen-id
              tyon-pvm hoitokausi-aloituspvm hoitokausi-lopetuspvm toteuman-lisatieto)
        hae-summat #(->> (kutsu-palvelua (:http-palvelin jarjestelma)
                           :urakan-toteumien-tehtavien-summat
                           +kayttaja-jvh+
                           {:urakka-id urakka-id
                            :sopimus-id @oulun-alueurakan-2005-2010-paasopimuksen-id
                            :alkupvm hoitokausi-aloituspvm
                            :loppupvm hoitokausi-lopetuspvm
                            :tyyppi :yksikkohintainen})
                      (group-by :tpk_id)
                      (fmap first))

        summat-ennen-lisaysta (hae-summat)]

    (is (not (contains? summat-ennen-lisaysta 1368)))

    (let [lisatty (kutsu-palvelua (:http-palvelin jarjestelma)
                    :tallenna-urakan-toteuma-ja-yksikkohintaiset-tehtavat
                    +kayttaja-jvh+ tyo)
          summat-lisayksen-jalkeen (hae-summat)]

      (is (= (get-in lisatty [:toteuma :alkanut]) tyon-pvm) "Tallennetun työn alkanut pvm")
      (is (= (get-in lisatty [:toteuma :paattynyt]) tyon-pvm) "Tallennetun työn paattynyt pvm")
      (is (= (get-in lisatty [:toteuma :lisatieto]) toteuman-lisatieto) "Tallennetun työn lisätieto")
      (is (= (get-in lisatty [:toteuma :suorittajan-nimi]) "Alihankkijapaja Ky") "Tallennetun työn suorittajan nimi")
      (is (= (get-in lisatty [:toteuma :suorittajan-ytunnus]) "123456-Y") "Tallennetun työn suorittajan y-tunnus")
      (is (= (get-in lisatty [:toteuma :urakka-id]) urakka-id) "Tallennetun työn urakan id")
      (is (= (get-in lisatty [:toteuma :sopimus-id]) @oulun-alueurakan-2005-2010-paasopimuksen-id) "Tallennetun työn pääsopimuksen id")
      (is (= (get-in lisatty [:toteuma :tehtavat 0 :toimenpidekoodi]) 1368) "Tallennetun työn tehtävän toimenpidekoodi")
      (is (= (get-in lisatty [:toteuma :tehtavat 0 :maara]) 333) "Tallennetun työn tehtävän määrä")
      (is (= (get-in lisatty [:toteuma :tyyppi]) :yksikkohintainen) "Tallennetun työn toteuman tyyppi")

      (is (== 333 (get-in summat-lisayksen-jalkeen [1368 :maara])))

      ;; Testaa päivitys

      (let [toteuma-id (get-in lisatty [:toteuma :toteuma-id])
            toteuma (kutsu-palvelua (:http-palvelin jarjestelma)
                      :urakan-toteuma
                      +kayttaja-jvh+
                      {:urakka-id urakka-id
                       :toteuma-id toteuma-id})
            muokattu-tyo (assoc tyo
                           :toteuma-id toteuma-id
                           :tehtavat [{:toimenpidekoodi 1369 :maara 666
                                       :tehtava-id (get-in toteuma
                                                     [:tehtavat 0 :tehtava-id])}])
            muokattu (kutsu-palvelua (:http-palvelin jarjestelma)
                       :tallenna-urakan-toteuma-ja-yksikkohintaiset-tehtavat
                       +kayttaja-jvh+ muokattu-tyo)
            summat-muokkauksen-jalkeen (hae-summat)]

        (is (= (get-in muokattu [:toteuma :tehtavat 0 :toimenpidekoodi]) 1369))
        (is (= (get-in muokattu [:toteuma :tehtavat 0 :maara]) 666))
        (is (= 1 (count (get-in muokattu [:toteuma :tehtavat]))))

        (is (not (contains? summat-muokkauksen-jalkeen 1368)))
        (is (== 666 (get-in summat-muokkauksen-jalkeen [1369 :maara])))

        ;; Testaa virheellinen päivitys

        (try
          (kutsu-palvelua (:http-palvelin jarjestelma)
            :tallenna-urakan-toteuma-ja-yksikkohintaiset-tehtavat
            +kayttaja-jvh+ (assoc muokattu-tyo :urakka-id @muhoksen-paallystysurakan-id))
          (is false "Virheellisesti sallittiin päivittää väärällä urakka-id:llä")
          (catch Exception e
            (is true "Ei sallittu päivittää väärällä urakka-id:llä")))

        ;; Siivoa roskat

        (u
          (str "DELETE FROM toteuma_tehtava
                    WHERE toteuma = " toteuma-id ";"))
        (u
          (str "DELETE FROM toteuma
                    WHERE id = " toteuma-id))))))

(deftest tallenna-yksikkohintainen-toteuma-ja-poista-tehtava-testi
  (let [tyon-pvm (konv/sql-timestamp (pvm/luo-pvm 2005 11 24)) ;;24.12.2005
        hoitokausi-aloituspvm (pvm/luo-pvm 2005 9 1) ; 1.10.2005
        hoitokausi-lopetuspvm (pvm/luo-pvm 2006 8 30) ;30.9.2006
        urakka-id @oulun-alueurakan-2005-2010-id
        toteuman-lisatieto "Testikeissin lisätieto4"
        tyo (luo-testi-yksikkohintainen-tyo urakka-id @oulun-alueurakan-2005-2010-paasopimuksen-id
              tyon-pvm hoitokausi-aloituspvm hoitokausi-lopetuspvm toteuman-lisatieto)
        hae-summat #(->> (kutsu-palvelua (:http-palvelin jarjestelma)
                           :urakan-toteumien-tehtavien-summat
                           +kayttaja-jvh+
                           {:urakka-id urakka-id
                            :sopimus-id @oulun-alueurakan-2005-2010-paasopimuksen-id
                            :alkupvm hoitokausi-aloituspvm
                            :loppupvm hoitokausi-lopetuspvm
                            :tyyppi :yksikkohintainen})
                      (group-by :tpk_id)
                      (fmap first))

        summat-ennen-lisaysta (hae-summat)]

    (is (not (contains? summat-ennen-lisaysta 1368)))

    (let [lisatty (kutsu-palvelua (:http-palvelin jarjestelma)
                    :tallenna-urakan-toteuma-ja-yksikkohintaiset-tehtavat
                    +kayttaja-jvh+ tyo)
          summat-lisayksen-jalkeen (hae-summat)]

      (is (= (get-in lisatty [:toteuma :alkanut]) tyon-pvm) "Tallennetun työn alkanut pvm")
      (is (= (get-in lisatty [:toteuma :paattynyt]) tyon-pvm) "Tallennetun työn paattynyt pvm")
      (is (= (get-in lisatty [:toteuma :lisatieto]) toteuman-lisatieto) "Tallennetun työn lisätieto")
      (is (= (get-in lisatty [:toteuma :suorittajan-nimi]) "Alihankkijapaja Ky") "Tallennetun työn suorittajan nimi")
      (is (= (get-in lisatty [:toteuma :suorittajan-ytunnus]) "123456-Y") "Tallennetun työn suorittajan y-tunnus")
      (is (= (get-in lisatty [:toteuma :urakka-id]) urakka-id) "Tallennetun työn urakan id")
      (is (= (get-in lisatty [:toteuma :sopimus-id]) @oulun-alueurakan-2005-2010-paasopimuksen-id) "Tallennetun työn pääsopimuksen id")
      (is (= (get-in lisatty [:toteuma :tehtavat 0 :toimenpidekoodi]) 1368) "Tallennetun työn tehtävän toimenpidekoodi")
      (is (= (get-in lisatty [:toteuma :tehtavat 0 :maara]) 333) "Tallennetun työn tehtävän määrä")
      (is (= (get-in lisatty [:toteuma :tyyppi]) :yksikkohintainen) "Tallennetun työn toteuman tyyppi")

      (is (== 333 (get-in summat-lisayksen-jalkeen [1368 :maara])))

      ;; Testaa päivitys ja tehtävän poisto

      (let [toteuma-id (get-in lisatty [:toteuma :toteuma-id])
            toteuma (kutsu-palvelua (:http-palvelin jarjestelma) :urakan-toteuma +kayttaja-jvh+
                      {:urakka-id urakka-id :toteuma-id toteuma-id})
            muokattu-tyo (assoc tyo
                           :toteuma-id toteuma-id
                           :tehtavat [{:toimenpidekoodi 1368 :maara 333 :poistettu true
                                       :tehtava-id (get-in toteuma
                                                     [:tehtavat 0 :tehtava-id])}
                                      {:toimenpidekoodi 1369 :maara 333}])
            muokattu (kutsu-palvelua (:http-palvelin jarjestelma)
                       :tallenna-urakan-toteuma-ja-yksikkohintaiset-tehtavat
                       +kayttaja-jvh+ muokattu-tyo)
            summat-muokkauksen-jalkeen (hae-summat)]

        (is (= (get-in muokattu [:toteuma :tehtavat 1 :toimenpidekoodi]) 1369))
        (is (= (get-in muokattu [:toteuma :tehtavat 1 :maara]) 333))
        (is (not (contains? summat-muokkauksen-jalkeen 1368)))
        (is (== 333 (get-in summat-muokkauksen-jalkeen [1369 :maara])))
        ;; Siivoa roskat
        (u (str "DELETE FROM toteuma_tehtava WHERE toteuma = " toteuma-id ";"))
        (u (str "DELETE FROM toteuma WHERE id = " toteuma-id))))))

(deftest tallenna-kokonaishintainen-toteuma-testi
  (let [tyon-pvm (konv/sql-timestamp (pvm/luo-pvm 2020 11 24)) ;;24.12.2020
        hoitokausi-aloituspvm (pvm/luo-pvm 2020 9 1) ; 1.10.2020
        hoitokausi-lopetuspvm (pvm/luo-pvm 2021 8 30) ;30.9.2021
        urakka-id (hae-oulun-alueurakan-2014-2019-id)
        tyo {:urakka-id urakka-id
             :sopimus-id (hae-oulun-alueurakan-2014-2019-paasopimuksen-id)
             :alkanut tyon-pvm :paattynyt tyon-pvm
             :reitti {:type :multiline
                      :lines [{:type :line, :points [[426948.180407029 7212765.48225361] [430650.8691 7212578.8262]]}]}
             :hoitokausi-aloituspvm hoitokausi-aloituspvm
             :hoitokausi-lopetuspvm hoitokausi-lopetuspvm
             :suorittajan-nimi "Alihankkijapaja Ky" :suorittajan-ytunnus "123456-Y"
             :tyyppi :kokonaishintainen
             :toteuma-id nil
             :tehtavat [{:toimenpidekoodi 1368 :maara 333}]}
        lisatty (some #(when (= (:toimenpidekoodi %) 1368) %)
                  (kutsu-palvelua (:http-palvelin jarjestelma)
                    :tallenna-urakan-toteuma-ja-kokonaishintaiset-tehtavat
                    +kayttaja-jvh+ {:toteuma tyo
                                    :hakuparametrit {:urakka-id urakka-id
                                                     :sopimus-id (hae-oulun-alueurakan-2014-2019-paasopimuksen-id)
                                                     :alkupvm hoitokausi-aloituspvm :loppupvm hoitokausi-lopetuspvm
                                                     :toimenpide nil :tehtava nil}}))]
    (is (= (get-in lisatty [:pvm]) tyon-pvm) "Tallennetun työn alkanut pvm")
    (is (= (get-in lisatty [:jarjestelmanlisaama]) false))
    (is (= (get-in lisatty [:nimi]) "Pistehiekoitus"))
    (is (= (get-in lisatty [:yksikko]) "jkm") "Yksikkö")
    (is (= (get-in lisatty [:toimenpidekoodi]) 1368) "Tallennetun työn tehtävän toimenpidekoodi")
    (is (= (get-in lisatty [:maara]) 333M) "Tallennetun työn tehtävän määrä")))

(deftest hae-urakan-toteuma-kun-toteuma-ei-kuulu-urakkaan
  (let [toteuma-id (ffirst (q "SELECT id FROM toteuma WHERE urakka != " @oulun-alueurakan-2014-2019-id
                             " AND tyyppi = 'yksikkohintainen' LIMIT 1;"))]
    (is (thrown? SecurityException (kutsu-palvelua (:http-palvelin jarjestelma)
                                     :urakan-toteuma
                                     +kayttaja-jvh+
                                     {:urakka-id @oulun-alueurakan-2014-2019-id
                                      :toteuma-id toteuma-id})))))

(deftest materiaalitoteuman-tallennus-estaa-lukitun-hoitovuoden
  (let [[urakka-id sopimus-id] (first (q (str "SELECT urakka, id FROM sopimus WHERE urakka=" @oulun-alueurakan-2005-2010-id)))
        alkanut (pvm/luo-pvm 2005 11 24)
        tarkistettu (atom nil)]
    (with-redefs [valikatselmus-lukitus/ominaisuuden-muokkaus-sallittu?
                   (fn [_ urakka-id hoitovuosi ominaisuus]
                     (reset! tarkistettu [urakka-id hoitovuosi ominaisuus])
                     false)
                   toteumat-q/luo-uusi-toteuma
                   (fn [& _]
                     (throw (ex-info "Tallennus jatkui lukituksen ohi" {})))]
      (is (thrown-with-msg? IllegalArgumentException #"lukitsee hoitovuoden"
            (kutsu-palvelua (:http-palvelin jarjestelma) :tallenna-toteuma-ja-toteumamateriaalit +kayttaja-jvh+
               {:toteuma {:id -5
                          :urakka urakka-id
                          :sopimus sopimus-id
                          :alkanut alkanut
                          :paattynyt alkanut
                          :tyyppi "materiaali"}
                :toteumamateriaalit []}))))
    (is (= [urakka-id 2005 :toteuma] @tarkistettu))))

(deftest maarien-toteumien-tallennus-estaa-lukitun-hoitovuoden
  (let [urakka-id @oulun-alueurakan-2005-2010-id
        loppupvm (pvm/luo-pvm 2005 11 24)
        tarkistettu (atom nil)]
    (with-redefs [valikatselmus-lukitus/ominaisuuden-muokkaus-sallittu?
                  (fn [_ urakka vuosi ominaisuus]
                    (reset! tarkistettu [urakka vuosi ominaisuus])
                    false)]
      (is (thrown-with-msg? IllegalArgumentException #"lukitsee hoitovuoden"
            (kutsu-palvelua (:http-palvelin jarjestelma)
              :tallenna-toteuma
              +kayttaja-jvh+
              {:urakka-id urakka-id
               :loppupvm loppupvm
               :tyyppi :maaramitattava
               :toteumat []}))))
    (is (= [urakka-id 2005 :toteuma] @tarkistettu))))

(deftest toteumien-lukitusten-haku-palauttaa-lukitut-hoitovuodet
  (let [urakka-id @oulun-alueurakan-2005-2010-id
        tarkistetut-hoitovuodet (atom [])]
    (with-redefs [valikatselmus-lukitus/ominaisuuden-muokkaus-sallittu?
                   (fn [_ urakka-id hoitovuosi ominaisuus]
                     (swap! tarkistetut-hoitovuodet conj [urakka-id hoitovuosi ominaisuus])
                     (not= hoitovuosi 2006))]
      (is (= #{2006}
            (:lukitut-hoitovuodet
               (kutsu-palvelua (:http-palvelin jarjestelma)
                 :hae-toteumien-lukitukset
                 +kayttaja-jvh+
                 {:urakka-id urakka-id})))))
    (is (some #(= [urakka-id 2006 :toteuma] %) @tarkistetut-hoitovuodet))
    (is (every? #(= [urakka-id (second %) :toteuma] %)
          @tarkistetut-hoitovuodet))))

(deftest maarien-toteuman-muokkaus-estaa-lukitun-alkuperaisen-hoitovuoden
  (let [urakka-id @oulun-alueurakan-2005-2010-id
        toteuma-id (ffirst (q (str "SELECT id FROM toteuma WHERE urakka = " urakka-id
                               " AND poistettu IS NOT TRUE LIMIT 1")))
        alkuperainen-pvm (pvm/luo-pvm 2005 11 24)
        uusi-pvm (pvm/luo-pvm 2006 11 24)
        tarkistetut-hoitovuodet (atom [])]
    (with-redefs [toteumat-q/hae-toteuman-alkanut-pvm-idlla (fn [& _] alkuperainen-pvm)
                   valikatselmus-lukitus/ominaisuuden-muokkaus-sallittu?
                   (fn [_ _ hoitovuosi _]
                     (swap! tarkistetut-hoitovuodet conj hoitovuosi)
                     (not= hoitovuosi 2005))]
      (is (thrown-with-msg? IllegalArgumentException #"lukitsee hoitovuoden"
            (kutsu-palvelua (:http-palvelin jarjestelma)
               :tallenna-toteuma
               +kayttaja-jvh+
               {:urakka-id urakka-id
                :loppupvm uusi-pvm
                :tyyppi :maaramitattava
                :toteumat [{:toteuma-id toteuma-id
                            :tehtava {:id 1}
                            :maara 1}]}))))
    (is (= [2006 2005] @tarkistetut-hoitovuodet))))

(deftest materiaalitoteuman-siirto-lukitusta-hoitovuodesta-estetaan
  (let [urakka-id (hae-kajaanin-maanteiden-hoitourakan-2025-2030-id)
        vanha-pvm (pvm/luo-pvm 2025 11 24)
        uusi-pvm (pvm/luo-pvm 2027 11 15)
        vanha-hoitovuosi (pvm/hoitokauden-alkuvuosi (pvm/joda-timeksi vanha-pvm))
        uusi-hoitovuosi (pvm/hoitokauden-alkuvuosi (pvm/joda-timeksi uusi-pvm))
        tarkistetut-hoitovuodet (atom [])]
    (with-redefs [toteuma-tarkistukset/vaadi-toteuma-kuuluu-urakkaan (fn [& _])
                  toteuma-tarkistukset/vaadi-toteuma-ei-jarjestelman-luoma (fn [& _])
                  toteumat-q/hae-toteuman-alkanut-pvm-idlla (fn [& _] vanha-pvm)
                  valikatselmus-lukitus/ominaisuuden-muokkaus-sallittu?
                  (fn [_ _ hoitovuosi _]
                    (swap! tarkistetut-hoitovuodet conj hoitovuosi)
                    (= hoitovuosi vanha-hoitovuosi))
                  toteumat-q/paivita-toteuma<! (fn [& _]
                                                 (throw (ex-info "Toteuman päivitys jatkui" {})))]
      (is (thrown-with-msg? IllegalArgumentException #"lukitsee hoitovuoden"
            (kutsu-palvelua (:http-palvelin jarjestelma) :tallenna-toteuma-ja-toteumamateriaalit +kayttaja-jvh+
              {:toteuma {:id 987654321
                         :urakka urakka-id
                         :alkanut uusi-pvm
                         :paattynyt uusi-pvm
                         :tyyppi "materiaali"}
               :toteumamateriaalit []}))))
    (is (= 2025 vanha-hoitovuosi))
    (is (= 2027 uusi-hoitovuosi))
    ;; Onhan molemmat hoitovuodet tarkistettu
    (is (= [vanha-hoitovuosi uusi-hoitovuosi] @tarkistetut-hoitovuodet))))

(deftest tallenna-toteuma-ja-toteumamateriaalit-test
  (let [[urakka sopimus] (first (q (str "SELECT urakka, id FROM sopimus WHERE urakka=" @oulun-alueurakan-2005-2010-id)))
        toteuma (atom {:id -5, :urakka urakka :sopimus sopimus :alkanut (pvm/luo-pvm 2005 11 24) :paattynyt (pvm/luo-pvm 2005 11 24)
                       :tyyppi "yksikkohintainen" :suorittajan-nimi "UNIT TEST" :suorittajan-ytunnus 1234 :lisatieto "Unit test teki tämän"})
        tmt (atom [{:id -1 :materiaalikoodi 1 :maara 192837} {:materiaalikoodi 1 :maara 192837}])
        sopimuksen-kaytetty-materiaali-ennen (q (str "SELECT alkupvm, materiaalikoodi, maara FROM sopimuksen_kaytetty_materiaali WHERE sopimus = " sopimus))]
    ;; tarkistetaan että kaikki cachesta palautetut tulokset löytyvät expected-setistä
    (is (= true (every? #(some?
                           ((set [[#inst "2005-09-30T21:00:00.000-00:00" 1 7M]
                                  [#inst "2005-09-30T21:00:00.000-00:00" 4 9M]
                                  [#inst "2005-09-30T21:00:00.000-00:00" 2 4M]
                                  [#inst "2005-09-30T21:00:00.000-00:00" 3 3M]
                                  [#inst "2004-10-19T21:00:00.000-00:00" 5 25M]]) %))
                  sopimuksen-kaytetty-materiaali-ennen)))
    (is (= 0 (ffirst (q "SELECT count(*) FROM toteuma_materiaali WHERE maara=192837 AND poistettu IS NOT TRUE"))))
    (is (= 0 (ffirst (q "SELECT count(*) FROM toteuma WHERE suorittajan_nimi='UNIT TEST' AND poistettu IS NOT TRUE"))))
    (is (nil? (kutsu-palvelua (:http-palvelin jarjestelma) :tallenna-toteuma-ja-toteumamateriaalit +kayttaja-jvh+
                {:toteuma @toteuma
                 :toteumamateriaalit @tmt
                 ;pvm/luo-pvm 2006 8 30)]
                 :sopimus sopimus})))
    (let [tmidt (flatten (q "SELECT id FROM toteuma_materiaali WHERE maara=192837"))
          tid (ffirst (q "SELECT id from toteuma WHERE suorittajan_nimi='UNIT TEST'"))
          uusi-lisatieto "NYT PITÄIS OLLA MUUTTUNUT."
          tierekisteriosoite {:numero 20
                              :alkuosa 1
                              :alkuetaisyys 1000
                              :loppuosa 2
                              :loppuetaisyys 2000}
          sopimuksen-kaytetty-materiaali-jalkeen (q (str "SELECT alkupvm, materiaalikoodi, maara FROM sopimuksen_kaytetty_materiaali WHERE sopimus = " sopimus))]
      ;; tarkistetaan että kaikki cachesta palautetut tulokset löytyvät expected-setistä
      (is (= true (every? #(some?
                             ((set [[#inst "2005-09-30T21:00:00.000-00:00" 1 7M]
                                    [#inst "2005-09-30T21:00:00.000-00:00" 4 9M]
                                    [#inst "2005-09-30T21:00:00.000-00:00" 2 4M]
                                    [#inst "2005-09-30T21:00:00.000-00:00" 3 3M]
                                    [#inst "2004-10-19T21:00:00.000-00:00" 5 25M]
                                    [#inst "2005-12-23T22:00:00.000-00:00" 1 385674M]]) %))
                    sopimuksen-kaytetty-materiaali-jalkeen)))

      (is (= 2 (ffirst (q "SELECT count(*) FROM toteuma_materiaali WHERE maara=192837 AND poistettu IS NOT TRUE"))))
      (is (= 1 (ffirst (q "SELECT count(*) FROM toteuma WHERE suorittajan_nimi='UNIT TEST' AND poistettu IS NOT TRUE"))))

      (reset! tmt
        [(-> (assoc (first @tmt) :id (first tmidt))
           (assoc :poistettu true))
         (-> (assoc (second @tmt) :id (second tmidt))
           (assoc :maara 8712))])

      (reset! toteuma (-> (assoc @toteuma :id tid)
                        (assoc :lisatieto uusi-lisatieto)
                        (assoc :tierekisteriosoite tierekisteriosoite)))

      (is (not (nil? (kutsu-palvelua (:http-palvelin jarjestelma) :tallenna-toteuma-ja-toteumamateriaalit +kayttaja-jvh+
                       {:toteuma @toteuma
                        :toteumamateriaalit @tmt
                        :hoitokausi [(pvm/luo-pvm 2005 9 1) (pvm/luo-pvm 2006 8 30)]
                        :sopimus sopimus}))))

      (is (= 1 (ffirst (q "SELECT count(*) FROM toteuma WHERE suorittajan_nimi='UNIT TEST' AND poistettu IS NOT TRUE"))))
      (is (= 1 (ffirst (q "SELECT count(*) FROM toteuma_materiaali WHERE maara=192837 AND poistettu IS TRUE"))))
      (is (= 1 (ffirst (q "SELECT count(*) FROM toteuma_materiaali WHERE maara=8712 AND poistettu IS NOT TRUE"))))

      (is (= uusi-lisatieto (ffirst (q "SELECT lisatieto FROM toteuma WHERE id=" tid))))
      (is (= 8712 (int (ffirst (q "SELECT maara FROM toteuma_materiaali WHERE id=" (second tmidt))))))

      (let [toteuman-materiaalit (kutsu-palvelua (:http-palvelin jarjestelma) :hae-toteuman-materiaalitiedot +kayttaja-jvh+
                                   {:urakka-id urakka
                                    :toteuma-id tid})
            haettu-osoite (:tierekisteriosoite toteuman-materiaalit)]
        (is (not (nil? (:tierekisteriosoite toteuman-materiaalit))))
        (is (not (nil? (:sijainti toteuman-materiaalit))))
        (is (= 20 (:numero haettu-osoite)))
        (is (= 1 (:alkuosa haettu-osoite)))
        (is (= 1000 (:alkuetaisyys haettu-osoite)))
        (is (= 2 (:loppuosa haettu-osoite)))
        (is (= 2000 (:loppuetaisyys haettu-osoite))))

      (u "DELETE FROM toteuma_materiaali WHERE id in (" (clojure.string/join "," tmidt) ")")
      (u "DELETE FROM toteuma WHERE id=" tid))))

(deftest materiaalin-pvm-muuttuu-reitilliset-cachet-pysyy-jiirissa
  (let [urakka-id (hae-oulun-alueurakan-2014-2019-id)
        sopimus-id (hae-oulun-alueurakan-2014-2019-paasopimuksen-id)

        hoitoluokittaiset-ennen-odotettu (set [[#inst "2015-02-17T22:00:00.000-00:00" 1 99 4 1800M]
                                               [#inst "2015-02-18T22:00:00.000-00:00" 7 99 4 200M]
                                               [#inst "2015-02-18T22:00:00.000-00:00" 16 99 4 2000M]])
        hoitoluokittaiset-jalkeen-odotettu (set [[#inst "2015-02-17T22:00:00.000-00:00" 1 99 4 1800M]
                                                 [#inst "2015-02-18T22:00:00.000-00:00" 7 99 4 200M]
                                                 [#inst "2015-02-13T22:00:00.000-00:00" 16 99 4 2100M]])
        hoitoluokittaiset-ennen (set (q (str "SELECT pvm, materiaalikoodi, talvihoitoluokka, urakka, maara FROM urakan_materiaalin_kaytto_hoitoluokittain WHERE urakka = " urakka-id
                                          (pvm-vali-sql-tekstina "pvm" "'2015-02-01' AND '2015-02-28'") ";")))
        toteuman-id (ffirst (q (str "SELECT id FROM toteuma WHERE lisatieto = 'LYV-toteuma Natriumformiaatti';")))
        tm-id (ffirst (q (str "SELECT id FROM toteuma_materiaali WHERE toteuma = " toteuman-id ";")))
        toteuma {:id toteuman-id, :urakka urakka-id :sopimus sopimus-id
                 :alkanut (pvm/->pvm "14.02.2015") :paattynyt (pvm/->pvm "14.02.2015")
                 :tyyppi "materiaali" :suorittajan-nimi "Ahkera hommailija" :suorittajan-ytunnus 1234 :lisatieto "Pvm muutos ja cachet toimii"}
        tmt [{:id tm-id :materiaalikoodi 16 :maara 2100 :toteuma toteuman-id}]]
    ;; tarkistetaan että kaikki cachesta palautetut tulokset löytyvät expected-setistä
    (is (= hoitoluokittaiset-ennen-odotettu hoitoluokittaiset-ennen) "hoitoluokittaisten cache ennen muutosta")

    ;; kyseessä päivitys, löytyvät kannasta jo ennen palvelukutsua
    (is (= 1 (ffirst (q (str "SELECT count(*) FROM toteuma_materiaali WHERE toteuma = " toteuman-id " AND poistettu IS NOT TRUE;")))))
    (is (= 1 (ffirst (q (str "SELECT count(*) FROM toteuma WHERE id=" toteuman-id " AND poistettu IS NOT TRUE;")))))

    (kutsu-palvelua (:http-palvelin jarjestelma) :tallenna-toteuma-ja-toteumamateriaalit +kayttaja-jvh+
      {:toteuma toteuma
       :toteumamateriaalit tmt
       :hoitokausi [#inst "2014-09-30T21:00:00.000-00:00" #inst "2015-09-30T20:59:59.000-00:00"]
       :sopimus sopimus-id})
    ;; Reitillistä cachea ei enää kutsuta samasa prosessissa. Se päivitetään öisin, koska se vaikuttaa vain raportteihin, eikä sitä tarvitse
    ;; dynaamisesti päivittää ui:ta varten.
    ;; Joten päivitetään se käsin.
    (q (str "SELECT paivita_urakan_materiaalin_kaytto_hoitoluokittain(" urakka-id "::INTEGER,'2014-10-01'::DATE,'2015-09-30'::DATE);"))


    ;; lisäyksen jälkeenkin jutut löytyvät kannasta yhden kerran...
    (is (= 1 (ffirst (q (str "SELECT count(*) FROM toteuma_materiaali WHERE toteuma = " toteuman-id ";")))))
    (is (= 1 (ffirst (q (str "SELECT count(*) FROM toteuma WHERE id=" toteuman-id " AND poistettu IS NOT TRUE;")))))

    (let [hoitoluokittaiset-jalkeen (set (q (str "SELECT pvm, materiaalikoodi, talvihoitoluokka, urakka, maara FROM urakan_materiaalin_kaytto_hoitoluokittain WHERE urakka = " urakka-id
                                              (pvm-vali-sql-tekstina "pvm" "'2015-02-01' AND '2015-02-28'") ";")))]

      ;; lisäyksen jälkeen cachet päivittyvät oikein, vanhalla pvm:llä ollut määrä poistuu, ja uusi määrä uudelle päivällä
      (is (= hoitoluokittaiset-jalkeen-odotettu hoitoluokittaiset-jalkeen) "hoitoluokittaisten cache jalkeen muutoksen"))))

(deftest materiaalin-pvm-muuttuu-reitittomat-cachet-pysyy-jiirissa
  (let [urakka-id (hae-oulun-alueurakan-2014-2019-id)
        sopimus-id (hae-oulun-alueurakan-2014-2019-paasopimuksen-id)
        sopimuksen-kaytetty-mat-ennen-odotettu (set [[sopimus-id #inst "2015-02-17T22:00:00.000-00:00" 1 1800M]
                                                     [sopimus-id #inst "2015-02-18T22:00:00.000-00:00" 7 200M]
                                                     [sopimus-id #inst "2015-02-18T22:00:00.000-00:00" 16 2000M]])
        sopimuksen-kaytetty-mat-jalkeen-odotettu (set [[sopimus-id #inst "2015-02-17T22:00:00.000-00:00" 1 1800M]
                                                       [sopimus-id #inst "2015-02-18T22:00:00.000-00:00" 7 200M]
                                                       [sopimus-id #inst "2015-02-13T22:00:00.000-00:00" 16 2100M]])
        sopimuksen-mat-kaytto-ennen (set (q (str "SELECT sopimus, alkupvm, materiaalikoodi, maara FROM sopimuksen_kaytetty_materiaali WHERE sopimus = " sopimus-id
                                              (pvm-vali-sql-tekstina "alkupvm" "'2015-02-01' AND '2015-02-28'") ";")))
        toteuman-id (ffirst (q (str "SELECT id FROM toteuma WHERE lisatieto = 'LYV-toteuma Natriumformiaatti';")))
        tm-id (ffirst (q (str "SELECT id FROM toteuma_materiaali WHERE toteuma = " toteuman-id ";")))


        toteuma {:id toteuman-id, :urakka urakka-id :sopimus sopimus-id
                 :alkanut (pvm/->pvm "14.02.2015") :paattynyt (pvm/->pvm "14.02.2015")
                 :tyyppi "materiaali" :suorittajan-nimi "Ahkera hommailija" :suorittajan-ytunnus 1234 :lisatieto "Pvm muutos ja cachet toimii"}
        tmt [{:id tm-id :materiaalikoodi 16 :maara 2100 :toteuma toteuman-id}]]
    ;; tarkistetaan että kaikki cachesta palautetut tulokset löytyvät expected-setistä
    (is (= sopimuksen-kaytetty-mat-ennen-odotettu sopimuksen-mat-kaytto-ennen) "sopimuksen materiaalin käyttö cache ennen muutosta")

    ;; kyseessä päivitys, löytyvät kannasta jo ennen palvelukutsua
    (is (= 1 (ffirst (q (str "SELECT count(*) FROM toteuma_materiaali WHERE toteuma = " toteuman-id " AND poistettu IS NOT TRUE;")))))
    (is (= 1 (ffirst (q (str "SELECT count(*) FROM toteuma WHERE id=" toteuman-id " AND poistettu IS NOT TRUE;")))))

    (kutsu-palvelua (:http-palvelin jarjestelma) :tallenna-toteuma-ja-toteumamateriaalit +kayttaja-jvh+
      {:toteuma toteuma
       :toteumamateriaalit tmt
       :hoitokausi [#inst "2014-09-30T21:00:00.000-00:00" #inst "2015-09-30T20:59:59.000-00:00"]
       :sopimus sopimus-id})
    ;; lisäyksen jälkeenkin jutut löytyvät kannasta yhden kerran...
    (is (= 1 (ffirst (q (str "SELECT count(*) FROM toteuma_materiaali WHERE toteuma = " toteuman-id ";")))))
    (is (= 1 (ffirst (q (str "SELECT count(*) FROM toteuma WHERE id=" toteuman-id " AND poistettu IS NOT TRUE;")))))

    (let [sopimuksen-mat-kaytto-jalkeen (set (q (str "SELECT sopimus, alkupvm, materiaalikoodi, maara FROM sopimuksen_kaytetty_materiaali WHERE sopimus = " sopimus-id
                                                  (pvm-vali-sql-tekstina "alkupvm" "'2015-02-01' AND '2015-02-28'") ";")))]

      ;; lisäyksen jälkeen cachet päivittyvät oikein, vanhalla pvm:llä ollut määrä poistuu, ja uusi määrä uudelle päivällä
      (is (= sopimuksen-kaytetty-mat-jalkeen-odotettu sopimuksen-mat-kaytto-jalkeen) "sopimuksen materiaalin käyttö cache jalkeen muutoksen"))))


(deftest uusi-materiaali-cachet-pysyy-jiirissa
  (let [urakka-id (hae-oulun-alueurakan-2014-2019-id)
        sopimus-id (hae-oulun-alueurakan-2014-2019-paasopimuksen-id)
        sopimuksen-kaytetty-mat-ennen-odotettu (set [])
        sopimuksen-kaytetty-mat-jalkeen-odotettu (set [[sopimus-id #inst "2011-02-13T22:00:00.000-00:00" 16 200M]])
        hoitoluokittaiset-ennen-odotettu (set [])
        hoitoluokittaiset-jalkeen-odotettu (set [[#inst "2011-02-13T22:00:00.000-00:00" 16 99 4 200M]])
        sopimuksen-mat-kaytto-ennen (set (q (str "SELECT sopimus, alkupvm, materiaalikoodi, maara FROM sopimuksen_kaytetty_materiaali WHERE sopimus = " sopimus-id
                                              (pvm-vali-sql-tekstina "alkupvm" "'2011-02-01' AND '2011-02-28'") ";")))
        hoitoluokittaiset-ennen (set (q (str "SELECT pvm, materiaalikoodi, talvihoitoluokka, urakka, maara FROM urakan_materiaalin_kaytto_hoitoluokittain WHERE urakka = " urakka-id
                                          (pvm-vali-sql-tekstina "pvm" "'2011-02-01' AND '2011-02-28'") ";")))
        toteuman-id nil ;; koska uusi
        tm-id nil ;; koska uusi
        toteuma {:id toteuman-id, :urakka urakka-id :sopimus sopimus-id
                 :alkanut (pvm/->pvm "14.02.2011") :paattynyt (pvm/->pvm "14.02.2011")
                 :tyyppi "materiaali" :suorittajan-nimi "Ahkera hommailija" :suorittajan-ytunnus 1234 :lisatieto "Täysin uusi jiirijutska"}
        tmt [{:id tm-id :materiaalikoodi 16 :maara 200 :toteuma toteuman-id}]]
    ;; tarkistetaan että kaikki cachesta palautetut tulokset löytyvät expected-setistä
    (is (= sopimuksen-kaytetty-mat-ennen-odotettu sopimuksen-mat-kaytto-ennen) "sopimuksen materiaalin käyttö cache ennen muutosta")
    (is (= hoitoluokittaiset-ennen-odotettu hoitoluokittaiset-ennen) "hoitoluokittaisten cache ennen muutosta")

    (kutsu-palvelua (:http-palvelin jarjestelma) :tallenna-toteuma-ja-toteumamateriaalit +kayttaja-jvh+
      {:toteuma toteuma
       :toteumamateriaalit tmt
       :hoitokausi [#inst "2010-09-30T21:00:00.000-00:00" #inst "2011-09-30T20:59:59.000-00:00"]
       :sopimus sopimus-id})

    ;; Pakotetaan reitteihin liittyvän cachen päivitys käin
    (q (str "SELECT paivita_urakan_materiaalin_kaytto_hoitoluokittain(" urakka-id "::INTEGER,'2010-10-01'::DATE,'2011-09-30'::DATE);"))

    (let [toteuman-id-jalkeen (ffirst (q (str "SELECT id FROM toteuma WHERE lisatieto='Täysin uusi jiirijutska';")))]
      (is (= 1 (ffirst (q (str "SELECT count(*) FROM toteuma_materiaali WHERE toteuma = " toteuman-id-jalkeen ";")))))
      (is (= 1 (ffirst (q (str "SELECT count(*) FROM toteuma WHERE id=" toteuman-id-jalkeen " AND poistettu IS NOT TRUE;"))))))

    (let [sopimuksen-mat-kaytto-jalkeen (set (q (str "SELECT sopimus, alkupvm, materiaalikoodi, maara FROM sopimuksen_kaytetty_materiaali WHERE sopimus = " sopimus-id
                                                  (pvm-vali-sql-tekstina "alkupvm" "'2011-02-01' AND '2011-02-28'") ";")))
          hoitoluokittaiset-jalkeen (set (q (str "SELECT pvm, materiaalikoodi, talvihoitoluokka, urakka, maara FROM urakan_materiaalin_kaytto_hoitoluokittain WHERE urakka = " urakka-id
                                              (pvm-vali-sql-tekstina "pvm" "'2011-02-01' AND '2011-02-28'") ";")))]

      ;; lisäyksen jälkeen cachet päivittyvät oikein, vanhalla pvm:llä ollut määrä poistuu, ja uusi määrä uudelle päivällä
      (is (= sopimuksen-kaytetty-mat-jalkeen-odotettu sopimuksen-mat-kaytto-jalkeen) "sopimuksen materiaalin käyttö cache jalkeen muutoksen")
      (is (= hoitoluokittaiset-jalkeen-odotettu hoitoluokittaiset-jalkeen) "hoitoluokittaisten cache jalkeen muutoksen"))))

(deftest kokonaishintaisen-toteuman-siirtymatiedot
  (let [toteuma-id (ffirst (q "SELECT id FROM toteuma WHERE urakka = 2 AND lisatieto = 'Tämä on käsin tekaistu juttu'"))
        tehtava-id (ffirst (q "SELECT id FROM tehtava WHERE nimi = 'Auraus ja sohjonpoisto';"))
        hae #(kutsu-palvelua (:http-palvelin jarjestelma)
               :siirry-toteuma
               %
               toteuma-id)
        ok-tulos {:alkanut #inst "2008-09-08T21:10:00.000000000-00:00"
                  :urakka-id 2
                  :tyyppi "kokonaishintainen"
                  :hallintayksikko-id 22
                  :aikavali {:alku #inst "2007-09-30T21:00:00.000-00:00"
                             :loppu #inst "2008-09-29T21:00:00.000-00:00"}
                  :tehtavat
                  [{:toimenpidekoodi tehtava-id, :toimenpideinstanssi "23104"}]}
        ei-ok-tulos nil]

    (is (some? toteuma-id))

    ;; JVH voi hakea siirtymätiedot
    (tarkista-map-arvot ok-tulos (hae +kayttaja-jvh+))

    ;; Eri urakoitsijalla palautuu poikkeus oikeustarkistuksessa
    (is (thrown? Exception (hae +kayttaja-yit_uuvh+)))

    ;; Toteuman urakan urakoitsijan käyttäjä näkee siirtymätiedot
    (tarkista-map-arvot ok-tulos (hae +kayttaja-ulle+))))

(deftest toteuman-paivitys-sama-partitiolle
  (let [urakka-id (hae-urakan-id-nimella "Pudasjärven alueurakka 2007-2012")
        sopimus-id (hae-pudasjarven-alueurakan-paasopimuksen-id)
        toteuma-id (ffirst (q (str "SELECT id FROM toteuma WHERE urakka = " urakka-id " AND lisatieto = 'Tämä on käsin tekaistu juttu'")))
        toteuma-tehtava-id (ffirst (q (str "SELECT id FROM toteuma_tehtava WHERE toteuma = " toteuma-id ";")))
        uusi-tyon-pvm-samassa-partitiossa (konv/sql-timestamp (pvm/luo-pvm 2009 11 24)) ;;24.12.2009
        hoitokausi-aloituspvm (pvm/luo-pvm 2008 9 1) ; 1.10.2016
        hoitokausi-lopetuspvm (pvm/luo-pvm 2010 8 30) ;30.9.2017
        tyo {:urakka-id urakka-id
             :sopimus-id sopimus-id
             :alkanut uusi-tyon-pvm-samassa-partitiossa :paattynyt uusi-tyon-pvm-samassa-partitiossa
             :reitti {:type :multiline
                      :lines [{:type :line, :points [[426948.180407029 7212765.48225361] [430650.8691 7212578.8262]]}]}
             :hoitokausi-aloituspvm hoitokausi-aloituspvm
             :hoitokausi-lopetuspvm hoitokausi-lopetuspvm
             :suorittajan-nimi "Alihankkijapaja Ky" :suorittajan-ytunnus "123456-Y"
             :tyyppi :kokonaishintainen
             :lisatieto "Tämä on käsin tekaistu juttu"
             :toteuma-id toteuma-id
             :tehtavat [{:toimenpidekoodi 1368 :maara 333 :tehtava-id toteuma-tehtava-id}]}
        lisatty (first (kutsu-palvelua (:http-palvelin jarjestelma)
                         :tallenna-urakan-toteuma-ja-kokonaishintaiset-tehtavat
                         +kayttaja-jvh+ {:toteuma tyo
                                         :hakuparametrit {:urakka-id urakka-id
                                                          :sopimus-id sopimus-id
                                                          :alkupvm hoitokausi-aloituspvm :loppupvm hoitokausi-lopetuspvm
                                                          :toimenpide nil :tehtava nil}}))
        toteuma-id-jalkeen (ffirst (q (str "SELECT id FROM toteuma WHERE urakka = " urakka-id " AND lisatieto = 'Tämä on käsin tekaistu juttu'")))]

    (is (= toteuma-id toteuma-id-jalkeen) "Toteuman id ei saa muuttua")
    (is (= (get-in lisatty [:pvm]) uusi-tyon-pvm-samassa-partitiossa) "Tallennetun työn alkanut pvm")
    (is (= (get-in lisatty [:jarjestelmanlisaama]) false))
    (is (= (get-in lisatty [:nimi]) "Pistehiekoitus"))
    (is (= (get-in lisatty [:yksikko]) "jkm") "Yksikkö")
    (is (= (get-in lisatty [:toimenpidekoodi]) 1368) "Tallennetun työn tehtävän toimenpidekoodi")
    (is (= (get-in lisatty [:maara]) 333M) "Tallennetun työn tehtävän määrä")))


(deftest toteuman-paivitys-siirtaa-eri-partitiolle
  (let [urakka-id (hae-urakan-id-nimella "Pudasjärven alueurakka 2007-2012")
        sopimus-id (hae-pudasjarven-alueurakan-paasopimuksen-id)
        toteuma-id (ffirst (q (str "SELECT id FROM toteuma WHERE urakka = " urakka-id " AND lisatieto = 'Tämä on käsin tekaistu juttu'")))
        toteuma-tehtava-id (ffirst (q (str "SELECT id FROM toteuma_tehtava WHERE toteuma = " toteuma-id ";")))
        uusi-tyon-pvm-eri-partitiossa (konv/sql-timestamp (pvm/luo-pvm 2020 11 24)) ;;24.12.2020
        hoitokausi-aloituspvm (pvm/luo-pvm 2020 9 1)
        hoitokausi-lopetuspvm (pvm/luo-pvm 2021 8 30) ;30.9.2017
        tyo {:urakka-id urakka-id
             :sopimus-id sopimus-id
             :alkanut uusi-tyon-pvm-eri-partitiossa :paattynyt uusi-tyon-pvm-eri-partitiossa
             :reitti {:type :multiline
                      :lines [{:type :line, :points [[426948.180407029 7212765.48225361] [430650.8691 7212578.8262]]}]}
             :hoitokausi-aloituspvm hoitokausi-aloituspvm
             :hoitokausi-lopetuspvm hoitokausi-lopetuspvm
             :suorittajan-nimi "Alihankkijapaja Ky" :suorittajan-ytunnus "123456-Y"
             :tyyppi :kokonaishintainen
             :lisatieto "Tämä on käsin tekaistu juttu"
             :toteuma-id toteuma-id
             :tehtavat [{:toimenpidekoodi 1368 :maara 444 :tehtava-id toteuma-tehtava-id}]}
        kaikki (kutsu-palvelua (:http-palvelin jarjestelma)
                 :tallenna-urakan-toteuma-ja-kokonaishintaiset-tehtavat
                 +kayttaja-jvh+ {:toteuma tyo
                                 :hakuparametrit {:urakka-id urakka-id
                                                  :sopimus-id sopimus-id
                                                  :alkupvm hoitokausi-aloituspvm :loppupvm hoitokausi-lopetuspvm
                                                  :toimenpide nil :tehtava nil}})
        lisatty (some #(when (= (:toimenpidekoodi %) 1368) %) kaikki)
        toteuma-id-jalkeen (ffirst (q (str "SELECT id FROM toteuma WHERE urakka = " urakka-id " AND lisatieto = 'Tämä on käsin tekaistu juttu'")))]
    (is (= toteuma-id toteuma-id-jalkeen) "Toteuman id ei saa muuttua")
    (is (= (get-in lisatty [:pvm]) uusi-tyon-pvm-eri-partitiossa) "Tallennetun työn alkanut pvm")
    (is (= (get-in lisatty [:pvm]) uusi-tyon-pvm-eri-partitiossa) "Tallennetun työn alkanut pvm")
    (is (= (get-in lisatty [:jarjestelmanlisaama]) false))
    (is (= (get-in lisatty [:nimi]) "Pistehiekoitus"))
    (is (= (get-in lisatty [:yksikko]) "jkm") "Yksikkö")
    (is (= (get-in lisatty [:toimenpidekoodi]) 1368) "Tallennetun työn tehtävän toimenpidekoodi")
    (is (= (get-in lisatty [:maara]) 444M) "Tallennetun työn tehtävän määrä")))

(defn luo-testitoteuma [urakka-id sopimus-id alkanut toteuma-id]
  {:sopimus sopimus-id
   :alkanut (konv/sql-date alkanut) :paattynyt (konv/sql-date alkanut)
   :reitti {:type :multiline
            :lines [{:type :line, :points [[426948.180407029 7212765.48225361] [430650.8691 7212578.8262]]}]}
   :id toteuma-id
   :alkuosa 1
   :numero 4
   :alkuetaisyys 1
   :kayttaja 1
   :ytunnus "123456-Y"
   :urakka urakka-id
   :suorittaja "Alihankkijapaja Ky"
   :loppuetaisyys 2
   :loppuosa 2
   :tyyppi "kokonaishintainen"
   :lisatieto "Tämä on käsin tekaistu juttu"})

(deftest toteuman-paivitys-ei-muuta-lukumaaraa
  (let [toteuma-count (ffirst (q (str "SELECT count(id) FROM toteuma")))
        urakka-id (hae-urakan-id-nimella "Pudasjärven alueurakka 2007-2012")
        sopimus-id (hae-pudasjarven-alueurakan-paasopimuksen-id)
        toteuma-id (ffirst (q (str "SELECT id FROM toteuma WHERE urakka = " urakka-id " AND lisatieto = 'Tämä on käsin tekaistu juttu'")))]

    ;; Satunnaisia päivämääriä vuosina 2000-2030... (myös eri partitiolle)
    (doseq [alkanut (map #(pvm/->pvm (str (rand-int 28) "."
                                       (rand-int 170) "."
                                       %))
                      (range 2000 2030))]
      (do
        (toteumat-q/paivita-toteuma<! (:db jarjestelma)
          (luo-testitoteuma urakka-id sopimus-id alkanut toteuma-id))
        (is (= toteuma-id (ffirst (q (str "SELECT id FROM toteuma WHERE urakka = " urakka-id " AND lisatieto = 'Tämä on käsin tekaistu juttu'")))) "Toteuma id ei saa muuttua.")
        (is (= alkanut (ffirst (q (str "SELECT alkanut FROM toteuma WHERE urakka = " urakka-id " AND lisatieto = 'Tämä on käsin tekaistu juttu'")))) "Toteuma alkanut OK")
        (is (= toteuma-count (ffirst (q (str "SELECT count(id) FROM toteuma")))) "Toteuma count ei saa muuttua.")))))

(deftest hae-urakan-kokonaishintaisten-toteumien-tehtavien-paivakohtaiset-summat
  (let [urakka-id (hae-oulun-alueurakan-2014-2019-id)
        sopimus-id (hae-oulun-alueurakan-2014-2019-paasopimuksen-id)
        talvihoito-tpi-id (hae-oulun-alueurakan-talvihoito-tpi-id)
        odotettu [{:pvm #inst "2017-01-31T22:00:00.000-00:00", :toimenpidekoodi 1369, :maara 666M, :jarjestelmanlisaama true, :nimi "Liukkaudentorjunta suolaamalla (materiaali)", :yksikko "jkm"}
                  {:pvm #inst "2015-01-31T22:00:00.000-00:00", :toimenpidekoodi 1369, :maara 123M, :jarjestelmanlisaama true, :nimi "Liukkaudentorjunta suolaamalla (materiaali)", :yksikko "jkm"}]

        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakan-kokonaishintaisten-toteumien-tehtavien-paivakohtaiset-summat
                  +kayttaja-jvh+ {:urakka-id urakka-id
                                  :sopimus-id sopimus-id
                                  :alkupvm (pvm/->pvm "1.10.2014")
                                  :loppupvm (pvm/->pvm "1.1.2018")
                                  :toimenpide talvihoito-tpi-id
                                  :tehtava nil})]
    (is (= odotettu vastaus) "hae-urakan-kokonaishintaisten-toteumien-tehtavien-paivakohtaiset-summat oikein")))

(defn- luo-partition-testitoteuma [urakka-id pvm]
  (i (format "INSERT INTO toteuma (urakka, sopimus, luotu, alkanut, paattynyt, lisatieto, suorittajan_ytunnus, suorittajan_nimi, poistettu, muokkaaja, muokattu, luoja, ulkoinen_id, reitti, tyyppi, tr_numero, tr_alkuosa, tr_alkuetaisyys, tr_loppuosa, tr_loppuetaisyys, lahde, envelope, tyokonetyyppi, tyokonetunniste, tyokoneen_lisatieto, json_hash)
  VALUES (%s, 42, NOW(), '%s', '%s', 'part-test', '4153724-6', 'Seppo Suorittaja', false, null, null, 2, null, null, 'kokonaishintainen', null, null, null, null, null, 'harja-ui', null, null, null, null, null);"
       urakka-id pvm pvm)))

(deftest toteumien-insertit-partitioille
  (let [urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")]
    (luo-partition-testitoteuma urakka-id "2025-1-1")
    (luo-partition-testitoteuma urakka-id "2025-3-1")
    (luo-partition-testitoteuma urakka-id "2025-6-30")
    (luo-partition-testitoteuma urakka-id "2025-7-1")
    (luo-partition-testitoteuma urakka-id "2025-8-1")
    (luo-partition-testitoteuma urakka-id "2025-12-31")
    (luo-partition-testitoteuma urakka-id "2026-1-1")
    (luo-partition-testitoteuma urakka-id "2026-3-1")
    (luo-partition-testitoteuma urakka-id "2026-4-1")
    (luo-partition-testitoteuma urakka-id "2026-6-30")
    (luo-partition-testitoteuma urakka-id "2026-7-1")
    (luo-partition-testitoteuma urakka-id "2026-8-1")
    (luo-partition-testitoteuma urakka-id "2026-9-1")
    (luo-partition-testitoteuma urakka-id "2026-12-31")
    (let [maara-partitio-2025-h1 (ffirst (q (format "SELECT count(*) FROM toteuma_250101_250701 WHERE lisatieto = 'part-test' AND urakka = %s;" urakka-id)))
          maara-partitio-2025-h2 (ffirst (q (format "SELECT count(*) FROM toteuma_250701_260101 WHERE lisatieto = 'part-test' AND urakka = %s;" urakka-id)))
          maara-partitio-2026-h1 (ffirst (q (format "SELECT count(*) FROM toteuma_260101_260701 WHERE lisatieto = 'part-test' AND urakka = %s;" urakka-id)))
          maara-partitio-2026-h2 (ffirst (q (format "SELECT count(*) FROM toteuma_260701_270101 WHERE lisatieto = 'part-test' AND urakka = %s;" urakka-id)))]
      (is (= maara-partitio-2025-h1 3))
      (is (= maara-partitio-2025-h2 3))
      (is (= maara-partitio-2026-h1 4))
      (is (= maara-partitio-2026-h2 4))

      ;; siirretään kaikki vuodelle 2028 H1, niin 2025 ja 2026 pitää nollautua ja kaikki siirtyä uuteen partitioon
      (u (format "UPDATE toteuma set alkanut = '2028-2-2' WHERE lisatieto = 'part-test' AND urakka = %s;" urakka-id))
      (let [maara-partitio-2025-h1-siirretty (ffirst (q (format "SELECT count(*) FROM toteuma_250101_250701 WHERE lisatieto = 'part-test' AND urakka = %s;" urakka-id)))
            maara-partitio-2025-h2-siirretty (ffirst (q (format "SELECT count(*) FROM toteuma_250701_260101 WHERE lisatieto = 'part-test' AND urakka = %s;" urakka-id)))
            maara-partitio-2026-h1-siirretty (ffirst (q (format "SELECT count(*) FROM toteuma_260101_260701 WHERE lisatieto = 'part-test' AND urakka = %s;" urakka-id)))
            maara-partitio-2026-h2-siirretty (ffirst (q (format "SELECT count(*) FROM toteuma_260701_270101 WHERE lisatieto = 'part-test' AND urakka = %s;" urakka-id)))]
        (is (= maara-partitio-2025-h1-siirretty 0))
        (is (= maara-partitio-2025-h2-siirretty 0))
        (is (= maara-partitio-2026-h1-siirretty 0))
        (is (= maara-partitio-2026-h2-siirretty 0))
        (is (= 14 (ffirst (q (format "SELECT count(*) FROM toteuma_280101_280701 WHERE lisatieto = 'part-test' AND urakka = %s;" urakka-id)))))))))
