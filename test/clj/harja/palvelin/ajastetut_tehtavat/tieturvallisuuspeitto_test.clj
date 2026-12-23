(ns harja.palvelin.ajastetut-tehtavat.tieturvallisuuspeitto-test
  (:require [clojure.java.jdbc :as jdbc]
            [clojure.test :refer [deftest is use-fixtures]]
            [com.stuartsierra.component :as component]
            [harja.domain.tieturvallisuuspeitto :as peitto-domain]
            [harja.palvelin.ajastetut-tehtavat.tieturvallisuuspeitto :as tieturvallisuuspeitto]
            [harja.palvelin.komponentit.tietokanta :as tietokanta]
            [harja.kyselyt.lukot :as lukot-kyselyt]
            [harja.kyselyt.tieturvallisuuspeitto-kyselyt :as q]
            [harja.testi :refer [hae-kayttajan-id-kayttajanimella
                                 hae-raahen-maanteiden-hoitourakan-2023-2028-id
                                 hae-urakan-id-nimella
                                 jarjestelma
                                 pudota-ja-luo-testitietokanta-templatesta
                                 q
                                 q-map
                                 testitietokanta
                                 u]]))

(deftest peittolaskennan-vakiot-kayttavat-yhteista-maaritelmaa
  (is (= peitto-domain/+peittolaskennan-lukon-tunniste+
         tieturvallisuuspeitto/+lukon-tunniste+)))

(defn jarjestelma-fixture [testit]
  (pudota-ja-luo-testitietokanta-templatesta)
  (alter-var-root
    #'jarjestelma
    (fn [_]
      (component/start
        (component/system-map
          :db (tietokanta/luo-tietokanta testitietokanta)))))
  (testit)
  (alter-var-root #'jarjestelma component/stop))

(use-fixtures :once jarjestelma-fixture)

(defn- tyhjenna-peitto! [urakka-id]
  (u (str "DELETE FROM tieturvallisuuden_tarkastuspeitto_historia WHERE urakka = " urakka-id))
  (u (str "DELETE FROM tieturvallisuuden_tarkastuspeitto WHERE urakka = " urakka-id)))

(defn- voimassa-tarkastusmaarat [urakka-id jakso-alku]
  (mapv :tarkastuksia
    (q-map (str "SELECT tarkastuksia FROM tieturvallisuuden_tarkastuspeitto
                  WHERE urakka = " urakka-id " AND jakso_alku = DATE '" jakso-alku "'
                  ORDER BY laskentaversio"))))

(defn- historia-kaikki [urakka-id]
  (mapv :tarkastuksia
    (q-map (str "SELECT tarkastuksia FROM tieturvallisuuden_tarkastuspeitto_historia
                  WHERE urakka = " urakka-id " ORDER BY historia_id"))))

(defn- historia-tarkastusmaarat [urakka-id jakso-alku]
  (mapv :tarkastuksia
    (q-map (str "SELECT tarkastuksia FROM tieturvallisuuden_tarkastuspeitto_historia
                  WHERE urakka = " urakka-id " AND jakso_alku = DATE '" jakso-alku "'
                  ORDER BY historia_id"))))

(deftest suljetun-jakson-peitto-paivitetaan-tarkastusmuutoksesta
  (let [db (:db jarjestelma)
        urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        integraatiokayttaja (hae-kayttajan-id-kayttajanimella "Integraatio")
        alkuperainen-alue (ffirst (q (str "SELECT ST_AsText(alue) FROM urakka WHERE id = " urakka-id)))
        verkon-pituus 1000M
        laskenta-aika #inst "2023-10-16T00:00:00.000-00:00"]
    (try
      (u (str "UPDATE urakka
               SET alue = ST_MakeEnvelope(-200, -200, 1200, 200)
               WHERE id = " urakka-id))
      (u "INSERT INTO tieturvallisuusverkko
           (aosa, tie, let, losa, aet, geometria, pituus, luotu)
           VALUES (1, 4, 1000, 1, 0,
                   ST_GeomFromText('LINESTRING(0 0, 1000 0)'), 1000, NOW())")
      (u (str "INSERT INTO tarkastus
                (urakka, aika, tyyppi, lahde, sijainti, alkuperainen_sijainti,
                 poistettu, laadunalitus, nayta_urakoitsijalle, luoja, luotu)
               VALUES
                (" urakka-id ", TIMESTAMP '2023-10-14 12:00:00', 'tieturvallisuus',
                 'harja-api', ST_GeomFromText('LINESTRING(0 0, 1000 0)'),
                 ST_GeomFromText('LINESTRING(0 50, 1000 50)'), FALSE, FALSE, FALSE, "
           integraatiokayttaja ", NOW()),
                (" urakka-id ", TIMESTAMP '2023-10-16 00:00:00', 'tieturvallisuus',
                 'harja-ui', ST_GeomFromText('LINESTRING(0 0, 1000 0)'),
                 NULL, FALSE, FALSE, FALSE, " integraatiokayttaja ", NOW()),
                (" urakka-id ", TIMESTAMP '2023-10-14 18:00:00', 'tieturvallisuus',
                 'harja-api', ST_GeomFromText('LINESTRING(0 50, 1000 50)'),
                 NULL, FALSE, FALSE, FALSE, " integraatiokayttaja ", NOW())"))

      (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika)
      (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika)

      (let [tulos (first (q-map
                           (str "SELECT vaadittu_pituus, tarkka_pituus, toleroitu_pituus,
                                        puutteellisia_tarkastuksia, laskennan_tila
                                   FROM tieturvallisuuden_tarkastuspeitto
                                  WHERE urakka = " urakka-id
                             " AND jakso_alku = DATE '2023-10-01'")))]
        (is (= verkon-pituus (:vaadittu_pituus tulos)))
        (is (= 0M (:tarkka_pituus tulos)))
        (is (= verkon-pituus (:toleroitu_pituus tulos)))
        (is (= 1 (:puutteellisia_tarkastuksia tulos)))
        (is (= "puutteellinen" (:laskennan_tila tulos)))
        (is (= 1 (ffirst
                   (q (str "SELECT COUNT(*) FROM tieturvallisuuden_tarkastuspeitto
                            WHERE urakka = " urakka-id
                        " AND jakso_alku = DATE '2023-10-01'"))))))
      (u (str "INSERT INTO tarkastus
                 (urakka, aika, tyyppi, lahde, sijainti,
                  poistettu, laadunalitus, nayta_urakoitsijalle, luoja, luotu)
               VALUES
                 (" urakka-id ", TIMESTAMP '2023-10-10 12:00:00', 'tieturvallisuus',
                  'harja-ui', ST_GeomFromText('LINESTRING(0 0, 1000 0)'),
                  FALSE, FALSE, FALSE, " integraatiokayttaja ", NOW())"))
      (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika)
      (is (= verkon-pituus
             (ffirst
               (q (str "SELECT tarkka_pituus
                         FROM tieturvallisuuden_tarkastuspeitto
                        WHERE urakka = " urakka-id
                    " AND jakso_alku = DATE '2023-10-01' ORDER BY laskentaversio DESC LIMIT 1"))))
        "Myöhemmin saapunut tarkastus päivittää suljetun jakson")
      (u "UPDATE tieturvallisuusverkko
             SET geometria = ST_GeomFromText('LINESTRING(0 0, 1500 0)'),
                 pituus = 1500,
                 luotu = TIMESTAMP '2099-01-01'
           WHERE tie = 4
             AND aosa = 1
             AND ST_Equals(geometria, ST_GeomFromText('LINESTRING(0 0, 1000 0)'))")
      (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika)
      (is (= verkon-pituus
             (ffirst
               (q (str "SELECT vaadittu_pituus
                          FROM tieturvallisuuden_tarkastuspeitto
                         WHERE urakka = " urakka-id
                    " AND jakso_alku = DATE '2023-10-01' ORDER BY laskentaversio DESC LIMIT 1"))))
        "Tieturvallisuusverkon päivitys ei muuta tallennettua snapshotia")
      (u (str "UPDATE tarkastus
                  SET poistettu = TRUE,
                      muokattu = NOW()
                WHERE urakka = " urakka-id
           " AND aika = TIMESTAMP '2023-10-10 12:00:00'"))
      (is (= 1 (tieturvallisuuspeitto/laske-laskettavat-jaksot
                 db #inst "2023-11-15T00:00:00.000-00:00"
                 {:urakka-id urakka-id
                  :hoitokauden-alkuvuosi 2023
                  :yoajon-alku #inst "2023-11-15T00:00:00.000-00:00"})))
      (is (true? (ffirst (q (str "SELECT verkko_luotu = TIMESTAMP '2099-01-01'
                                  FROM tieturvallisuuden_tarkastuspeitto
                                 WHERE urakka = " urakka-id
                              " AND jakso_alku = DATE '2023-10-01' ORDER BY laskentaversio DESC LIMIT 1"))))
        "Tarkastusmuutoksesta laskettu vanha jakso tallentaa uuden verkon ajankohdan")
      (is (= 0M
             (ffirst
               (q (str "SELECT tarkka_pituus
                          FROM tieturvallisuuden_tarkastuspeitto
                         WHERE urakka = " urakka-id
                    " AND jakso_alku = DATE '2023-10-01' ORDER BY laskentaversio DESC LIMIT 1"))))
        "Poistettu tarkastus päivittää suljetun jakson")
      (is (zero?
            (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika))
        "Sama poisto ei jää uudelleenlaskettavaksi")
      (finally
        (tyhjenna-peitto! urakka-id)
        (u (str "DELETE FROM tarkastus WHERE urakka = " urakka-id
             " AND aika BETWEEN TIMESTAMP '2023-10-10' AND TIMESTAMP '2023-10-16'"))
        (u "DELETE FROM tieturvallisuusverkko
              WHERE tie = 4 AND aosa = 1
                AND (ST_Equals(geometria, ST_GeomFromText('LINESTRING(0 0, 1000 0)'))
                     OR ST_Equals(geometria, ST_GeomFromText('LINESTRING(0 0, 1500 0)')))")
        (u (str "UPDATE urakka SET alue = ST_GeomFromText('" alkuperainen-alue "') WHERE id = " urakka-id))))))

(defn luo-peittoajon-testitarkastukset! [urakka-id luoja]
  (u (str "INSERT INTO tarkastus
           (urakka, aika, tyyppi, lahde, sijainti, poistettu,
            laadunalitus, nayta_urakoitsijalle, luoja, luotu)
           VALUES (" urakka-id ", '2023-10-04', 'tieturvallisuus', 'harja-ui',
                   ST_GeomFromText('LINESTRING(0 0, 10 0)'), FALSE, FALSE, FALSE, " luoja ", '2023-10-03'),
                  (" urakka-id ", '2023-10-05', 'tieturvallisuus', 'harja-ui',
                   ST_GeomFromText('LINESTRING(0 0, 20 0)'), FALSE, FALSE, FALSE, " luoja ", '2023-10-02')"))
  (mapv :id (q-map (str "SELECT id FROM tarkastus WHERE urakka = " urakka-id
                     " AND aika IN ('2023-10-04', '2023-10-05') ORDER BY aika"))))

(deftest vanhat-lasketut-jaksot-paivittyvat-tarkastuksen-siirron-ja-poiston-jalkeen
  (let [db (:db jarjestelma)
        urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        luoja (hae-kayttajan-id-kayttajanimella "Integraatio")
        laskenta-aika #inst "2023-10-31T12:00:00.000-00:00"
        rajaus {:urakka-id urakka-id :hoitokauden-alkuvuosi 2023}
        yoajon-rajaus (assoc rajaus :yoajon-alku #inst "2023-10-31T00:00:00.000-00:00")
        idt (luo-peittoajon-testitarkastukset! urakka-id luoja)
        tarkastusmaarat #(mapv :tarkastuksia
                           (q-map (str "SELECT DISTINCT ON (jakso_alku) tarkastuksia FROM tieturvallisuuden_tarkastuspeitto
                                        WHERE urakka = " urakka-id " AND jakso_alku IN ('2023-10-01', '2023-10-15')
                                        ORDER BY jakso_alku, laskentaversio DESC")))]
    (try
      (is (= 2 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika rajaus)))
      (is (= [2 0] (tarkastusmaarat)))
      (u (str "UPDATE tarkastus SET aika = '2023-10-16', muokattu = NOW() WHERE id = " (second idt)))
      (is (= 2 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus)))
      (is (= [1 1] (tarkastusmaarat)))
      (is (zero? (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus)))
      (u (str "UPDATE tarkastus SET tyyppi = 'tiesto', muokattu = NOW() WHERE id = " (second idt)))
      (is (= 1 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus)))
      (is (= [1 0] (tarkastusmaarat)))
      (u (str "UPDATE tarkastus SET poistettu = TRUE, muokattu = NOW() WHERE id = " (first idt)))
      (is (= 1 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus)))
      (is (= [0 0] (tarkastusmaarat)))
      (is (zero? (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus)))
      (u (str "UPDATE tarkastus SET poistettu = FALSE, muokattu = NOW() WHERE id = " (first idt)))
      (is (= 1 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus)))
      (is (= [1 0] (tarkastusmaarat)))
      (u (str "UPDATE tarkastus SET tyyppi = 'tieturvallisuus', aika = '2023-10-15 23:59:59.999999', muokattu = NOW() WHERE id = " (second idt)))
      (is (= 1 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus)))
      (is (= [2 0] (tarkastusmaarat)))
      (u (str "UPDATE tarkastus SET aika = '2023-10-16 00:00:00', muokattu = NOW() WHERE id = " (second idt)))
      (is (= 2 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus)))
      (is (= [1 1] (tarkastusmaarat)))
      (is (zero? (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus)))
      (finally
        (tyhjenna-peitto! urakka-id)
        (doseq [id idt]
          (u (str "DELETE FROM tarkastus WHERE id = " id)))))))

(deftest ennen-laskentaa-alkanut-ja-sen-jalkeen-sitoutunut-muutos-loytyy
  (let [db (:db jarjestelma)
        urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        luoja (hae-kayttajan-id-kayttajanimella "Integraatio")
        laskenta-aika #inst "2023-10-17T12:00:00.000-00:00"
        rajaus {:urakka-id urakka-id :hoitokauden-alkuvuosi 2023}
        yoajon-rajaus (assoc rajaus :yoajon-alku #inst "2023-10-17T00:00:00.000-00:00")
        idt (luo-peittoajon-testitarkastukset! urakka-id luoja)]
    (try
      (is (= 1 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika rajaus)))
      (jdbc/with-db-transaction [yhteys db]
        (jdbc/query yhteys ["SELECT CURRENT_TIMESTAMP"])
        (u (str "UPDATE tarkastus SET muokattu = NOW() WHERE id = " (second idt)))
        (is (= 1 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus)))
        (jdbc/execute! yhteys ["UPDATE tarkastus SET sijainti = ST_GeomFromText('LINESTRING(0 0, 30 0)'), muokattu = CURRENT_TIMESTAMP WHERE id = ?" (first idt)]))
      ;; Muutoksen muokattu-aika on vanhempi kuin toisen tarkastuksen, joten pelkkä uusin muokkausaika ei sitä löytäisi.
      (is (true? (ffirst (q (str "SELECT (SELECT muokattu FROM tarkastus WHERE id = " (first idt) ")
                                       < (SELECT muokattu FROM tarkastus WHERE id = " (second idt) ")")))))
      (is (= 1 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus)))
      (is (zero? (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus)))
      (finally
        (tyhjenna-peitto! urakka-id)
        (doseq [id idt]
          (u (str "DELETE FROM tarkastus WHERE id = " id)))))))

(deftest keskeytys-ja-laskennan-jalkeinen-muutos-eivat-kadota-paivitysta
  (let [db (:db jarjestelma)
        urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        luoja (hae-kayttajan-id-kayttajanimella "Integraatio")
        idt (luo-peittoajon-testitarkastukset! urakka-id luoja)
        laskenta-aika #inst "2023-10-17T12:00:00.000-00:00"
        rajaus {:urakka-id urakka-id :hoitokauden-alkuvuosi 2023}
        yoajon-rajaus (assoc rajaus :yoajon-alku #inst "2023-10-17T00:00:00.000-00:00")
        tarkastusmaara #(ffirst (q (str "SELECT tarkastuksia FROM tieturvallisuuden_tarkastuspeitto
                                       WHERE urakka = " urakka-id " AND jakso_alku = '2023-10-01'
                                       ORDER BY laskentaversio DESC LIMIT 1")))
        laske-jakso q/laske-urakan-tieturvallisuuspeitto]
    (try
      (is (= 1 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika rajaus)))
      (u (str "UPDATE tarkastus SET poistettu = TRUE, muokattu = NOW() WHERE id = " (first idt)))
      (with-redefs [q/tallenna-urakan-jakso! (fn [& _] (throw (ex-info "Keskeytetty" {})))]
        (is (thrown-with-msg? clojure.lang.ExceptionInfo #"laskenta epäonnistui"
              (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus))))
      (is (= 2 (tarkastusmaara)))
      (is (= 1 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus)))
      (is (= 1 (tarkastusmaara)))
      (u (str "UPDATE tarkastus SET poistettu = TRUE, muokattu = NOW() WHERE id = " (second idt)))
      (with-redefs [q/laske-urakan-tieturvallisuuspeitto
                    (fn [yhteys parametrit]
                      (let [tulos (laske-jakso yhteys parametrit)]
                        (u (str "UPDATE tarkastus SET poistettu = FALSE, muokattu = NOW() WHERE id = " (first idt)))
                        tulos))]
        (is (= 1 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus))))
      (is (= 0 (tarkastusmaara)))
      (is (= 1 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus)))
      (is (= 1 (tarkastusmaara)))
      (is (zero? (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus)))
      (finally
        (tyhjenna-peitto! urakka-id)
        (doseq [id idt]
          (u (str "DELETE FROM tarkastus WHERE id = " id)))))))

(deftest muuttunut-tarkastusjakso-paivittaa-tuloksen-ja-sailyttaa-edellisen-historiaan
  (let [db (:db jarjestelma)
        urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        luoja (hae-kayttajan-id-kayttajanimella "Integraatio")
        idt (luo-peittoajon-testitarkastukset! urakka-id luoja)
        laskenta-aika #inst "2023-10-17T12:00:00.000-00:00"
        rajaus {:urakka-id urakka-id :hoitokauden-alkuvuosi 2023}
        historia #(historia-tarkastusmaarat urakka-id "2023-10-01")]
    (try
      (is (= 1 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika rajaus)))
      (u (str "UPDATE tarkastus SET poistettu = TRUE, muokattu = NOW() WHERE id = " (first idt)))
      (is (= 1 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika rajaus)))
      (is (= [2] (historia)) "Muuttunut tulos säilyttää edellisen tuloksen historiassa")
      (is (= [1] (voimassa-tarkastusmaarat urakka-id "2023-10-01")))
      (let [[jakso] (q/hae-peittokartan-jakso db {:urakka_id urakka-id :jakso_alku "2023-10-01"})]
        (is (= 1 (:tarkastuksia jakso))))
      (let [rivit (q/hae-tieturvallisuuspeiton-erittely db {:hoitokauden_alkuvuosi 2023
                                                            :urakat_annettu true
                                                            :urakka_idt [urakka-id]
                                                            :evkt_annettu false
                                                            :evk_idt nil})]
        (is (= [1] (map :tarkastuksia (filter #(= urakka-id (:urakka-id %)) rivit)))))
      (is (zero? (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika rajaus)))
      (is (= [2] (historia)) "Muuttumaton uusinta ajo ei tuota historiariviä")
      (finally
        (tyhjenna-peitto! urakka-id)
        (doseq [id idt]
          (u (str "DELETE FROM tarkastus WHERE id = " id)))))))

(deftest laskenta-aika-on-validoitava
  (is (thrown-with-msg?
        clojure.lang.ExceptionInfo
        #"Laskenta-aika ei ole päivämäärä"
        (tieturvallisuuspeitto/laske-laskettavat-jaksot
          (:db jarjestelma)
          "2023-10-16"))))

(deftest laskenta-kunnioittaa-erankokoa-ja-raportoi-edistymisen
  (let [db (:db jarjestelma)
        jaksot [{:urakka-id 1
                 :jakso-alku #inst "2023-10-01T00:00:00.000-00:00"
                 :jakso-loppu #inst "2023-10-15T00:00:00.000-00:00"}
                {:urakka-id 1
                 :jakso-alku #inst "2023-10-15T00:00:00.000-00:00"
                 :jakso-loppu #inst "2023-10-29T00:00:00.000-00:00"}
                {:urakka-id 1
                 :jakso-alku #inst "2023-10-29T00:00:00.000-00:00"
                 :jakso-loppu #inst "2023-11-12T00:00:00.000-00:00"}]
        tallennetut (atom [])
        edistyminen (atom nil)
        tulos {:vaadittu_pituus 0
               :tarkka_pituus 0
               :toleroitu_pituus 0
               :tarkka_pois_suljettu_pituus 0
               :toleroitu_pois_suljettu_pituus 0
               :tarkastuksia 0
               :api_tarkastuksia 0
               :ui_tarkastuksia 0
               :puutteellisia_tarkastuksia 0
               :tarkastusten_aikasumma 0M
               :laskennan_tila "ei-vaadittua-verkkoa"}]
    (with-redefs [q/hae-laskettavat-tieturvallisuuspeiton-jaksot (fn [_db _parametrit] jaksot)
                  q/laske-urakan-tieturvallisuuspeitto (fn [_db _parametrit] [tulos])
                  q/tallenna-urakan-jakso!
                  (fn [_db parametrit]
                    (swap! tallennetut conj (:jakso_alku parametrit)))]
      (is (= 2
             (tieturvallisuuspeitto/laske-laskettavat-jaksot
               db
               #inst "2023-12-01T00:00:00.000-00:00"
               {:erankoko 2}
               #(reset! edistyminen %))))
      (is (= 2 (count @tallennetut)))
      (is (= {:kasitelty-maara 2
              :laskettavia-yhteensa 3
              :laskettavia-jaljella 1}
             @edistyminen)))))

(deftest laskentatulos-validoi-aikasumman-ennen-tallennusta
  (let [db (:db jarjestelma)
        jakso {:urakka-id 1 :jakso-alku #inst "2023-10-01T00:00:00.000-00:00"
               :jakso-loppu #inst "2023-10-15T00:00:00.000-00:00"}
        aikasumma 1696500000000000M
        tulos {:vaadittu_pituus 0 :tarkka_pituus 0 :toleroitu_pituus 0
               :tarkka_pois_suljettu_pituus 0 :toleroitu_pois_suljettu_pituus 0
               :tarkastuksia 0 :api_tarkastuksia 0 :ui_tarkastuksia 0
               :puutteellisia_tarkastuksia 0 :laskennan_tila "ei-tarkastuksia"}
        palautettava (atom nil)
        tallennetut (atom [])
        suorita #(tieturvallisuuspeitto/laske-laskettavat-jaksot db #inst "2023-10-17T00:00:00.000-00:00")]
    (with-redefs [q/hae-laskettavat-tieturvallisuuspeiton-jaksot (fn [& _] [jakso])
                  q/laske-urakan-tieturvallisuuspeitto (fn [& _] [@palautettava])
                  q/tallenna-urakan-jakso! (fn [_ tiedot] (swap! tallennetut conj tiedot))]
      (doseq [virheellinen [nil -1M "1"]]
        (reset! palautettava (assoc tulos :tarkastusten_aikasumma virheellinen))
        (try
          (suorita)
          (is false "Virheellistä aikasummaa ei saa tallentaa")
          (catch clojure.lang.ExceptionInfo e
            (is (= :tarkastusten_aikasumma (:kentta (ex-data (.getCause e)))))))
        (is (empty? @tallennetut)))
      (reset! palautettava (assoc tulos :tarkastusten_aikasumma aikasumma))
      (is (= 1 (suorita)))
      (is (= aikasumma (:tarkastusten_aikasumma (first @tallennetut))))
      (is (= (:urakka-id jakso) (:urakka_id (first @tallennetut)))))))

(deftest virhe-osoittaa-epaonnistuneen-urakka-jakson
  (let [db (:db jarjestelma)
        jakso {:urakka-id 1
               :jakso-alku #inst "2023-10-01T00:00:00.000-00:00"
               :jakso-loppu #inst "2023-10-15T00:00:00.000-00:00"}]
    (with-redefs [q/hae-laskettavat-tieturvallisuuspeiton-jaksot (fn [_db _parametrit] [jakso])
                  q/laske-urakan-tieturvallisuuspeitto
                  (fn [_db _parametrit]
                    (throw (Exception. "PostGIS-laskenta epäonnistui")))]
      (try
        (tieturvallisuuspeitto/laske-laskettavat-jaksot
          db
          #inst "2023-12-01T00:00:00.000-00:00")
        (is false "Laskennan piti epäonnistua")
        (catch clojure.lang.ExceptionInfo e
          (is (= 1 (:urakka-id (ex-data e))))
          (is (= (:jakso-alku jakso) (:jakso-alku (ex-data e))))
          (is (= (:jakso-loppu jakso) (:jakso-loppu (ex-data e)))))))))

(deftest onnistunut-ajo-lokitetaan
  (let [db (:db jarjestelma)]
    (u "DELETE FROM ajastetut_tehtavat
         WHERE tyyppi = 'tieturvallisuuspeiton_paivitys'")
    (try
      (with-redefs [tieturvallisuuspeitto/laske-laskettavat-jaksot
                    (fn [& _] 3)]
        (let [vastaus (tieturvallisuuspeitto/aja-tieturvallisuuspeitto db {})
              loki (first (q-map
                            "SELECT onnistunut, kasitelty_maara, kaynnistetty, valmistunut
                               FROM ajastetut_tehtavat
                              WHERE tyyppi = 'tieturvallisuuspeiton_paivitys'"))]
          (is (= {:tila :ok :kasitelty-maara 3} vastaus))
          (is (true? (:onnistunut loki)))
          (is (= 3 (:kasitelty_maara loki)))
          (is (instance? java.util.Date (:kaynnistetty loki)))
          (is (instance? java.util.Date (:valmistunut loki)))))
      (finally
        (u "DELETE FROM ajastetut_tehtavat
             WHERE tyyppi = 'tieturvallisuuspeiton_paivitys'")))))

(deftest epaonnistunut-ajo-lokitetaan-ja-poikkeus-valitetaan
  (let [db (:db jarjestelma)]
    (u "DELETE FROM ajastetut_tehtavat
         WHERE tyyppi = 'tieturvallisuuspeiton_paivitys'")
    (try
      (with-redefs [tieturvallisuuspeitto/laske-laskettavat-jaksot
                    (fn [& _]
                      (throw
                        (ex-info "testivirhe"
                          {:urakka-id 44
                           :jakso-alku #inst "2025-10-01T00:00:00.000-00:00"})))]
        (is (thrown-with-msg?
              clojure.lang.ExceptionInfo
              #"testivirhe"
              (tieturvallisuuspeitto/aja-tieturvallisuuspeitto db {}))))
      (let [loki (first (q-map
                          "SELECT onnistunut, virhe, kasitelty_maara, valmistunut
                             FROM ajastetut_tehtavat
                            WHERE tyyppi = 'tieturvallisuuspeiton_paivitys'"))]
        (is (false? (:onnistunut loki)))
        (is (re-find #"testivirhe" (:virhe loki)))
        (is (re-find #"urakka-id 44" (:virhe loki)))
        (is (zero? (:kasitelty_maara loki)))
        (is (instance? java.util.Date (:valmistunut loki))))
      (is (lukot-kyselyt/aseta-lukko?
            db
            tieturvallisuuspeitto/+lukon-tunniste+
            60)
        "Poikkeuksen jälkeen ajo voidaan käynnistää uudelleen")
      (finally
        (lukot-kyselyt/avaa-lukko? db tieturvallisuuspeitto/+lukon-tunniste+)
        (u "DELETE FROM ajastetut_tehtavat
             WHERE tyyppi = 'tieturvallisuuspeiton_paivitys'")))))

(deftest lukossa-olevaa-ajoa-ei-kaynnisteta-rinnakkain
  (let [db (:db jarjestelma)
        laskenta-kutsuttiin? (atom false)]
    (is (lukot-kyselyt/aseta-lukko?
          db
          tieturvallisuuspeitto/+lukon-tunniste+
          60))
    (try
      (with-redefs [tieturvallisuuspeitto/laske-laskettavat-jaksot
                    (fn [& _] (reset! laskenta-kutsuttiin? true))]
        (is (= {:tila :lukossa}
               (tieturvallisuuspeitto/aja-tieturvallisuuspeitto db {}))))
      (is (false? @laskenta-kutsuttiin?))
      (finally
        (lukot-kyselyt/avaa-lukko? db tieturvallisuuspeitto/+lukon-tunniste+)))))

(deftest pysyva-kajaani-fixtuuri-tuottaa-laskettavan-jakson
  (let [urakka-id (hae-urakan-id-nimella "POP MHU Kajaani 2025-2030")
        tulos (first
                (q/laske-urakan-tieturvallisuuspeitto
                  (:db jarjestelma)
                  {:urakka_id urakka-id
                   :jakso_alku #inst "2025-10-01T00:00:00.000-00:00"
                   :jakso_loppu #inst "2025-10-15T00:00:00.000-00:00"
                   :karttageometriat false}))]
    (is (pos? (:vaadittu_pituus tulos)))
    (is (pos? (:tarkka_pituus tulos)))
    (is (pos? (:toleroitu_pituus tulos)))
    (is (> (:toleroitu_pituus tulos) (:tarkka_pituus tulos))
      "100 metrin toleranssi peittää API-reitin 50 m poikkeaman")
    (is (pos? (- (:vaadittu_pituus tulos) (:toleroitu_pituus tulos)))
      "Kattamatonta vaadittua verkkoa jää peittokarttaan")
    (is (>= (:vaadittu_pituus tulos) (:toleroitu_pituus tulos)))
    (is (>= (:toleroitu_pituus tulos) (:tarkka_pituus tulos)))
    (is (= 2 (:tarkastuksia tulos)))
    (is (= 1 (:api_tarkastuksia tulos)))
    (is (= 1 (:ui_tarkastuksia tulos)))
    (is (zero? (:puutteellisia_tarkastuksia tulos)))
    (is (pos? (:tarkka_pois_suljettu_pituus tulos)))
    (is (= "valmis" (:laskennan_tila tulos)))))

(deftest laskettu-kuvaa-viimeisinta-laskentaa-vanhoilla-ja-uusilla-versioilla
  (let [db (:db jarjestelma)
        urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        luoja (hae-kayttajan-id-kayttajanimella "Integraatio")
        laskenta-aika #inst "2023-10-17T12:00:00.000-00:00"
        rajaus {:urakka-id urakka-id :hoitokauden-alkuvuosi 2023}
        idt (luo-peittoajon-testitarkastukset! urakka-id luoja)
        vanha-laskenta (java.sql.Timestamp/valueOf "2023-10-20 12:00:00")
        peittokartan-laskettu #(:laskettu (first (q/hae-peittokartan-jakso db {:urakka_id urakka-id
                                                                               :jakso_alku "2023-10-01"})))
        erittelyn-laskettu (fn []
                             (->> (q/hae-tieturvallisuuspeiton-erittely db {:hoitokauden_alkuvuosi 2023
                                                                            :urakat_annettu true
                                                                            :urakka_idt [urakka-id]
                                                                            :evkt_annettu false
                                                                            :evk_idt nil})
                               (filter (fn [rivi] (= urakka-id (:urakka-id rivi))))
                               first
                               :laskettu))]
    (try
      (is (= 1 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika rajaus)))
      ;; Rivi on päivitetty paikallaan: luotu on ensimmäinen luontihetki, muokattu viimeisin laskenta.
      (u (str "UPDATE tieturvallisuuden_tarkastuspeitto
               SET luotu = TIMESTAMP '2023-10-01 08:00:00', muokattu = TIMESTAMP '2023-10-20 12:00:00'
               WHERE urakka = " urakka-id " AND jakso_alku = '2023-10-01'"))
      (is (= vanha-laskenta (peittokartan-laskettu)))
      (is (= vanha-laskenta (erittelyn-laskettu)))
      ;; Muuttunut tulos: laskettu on uuden laskennan ajankohta, ei vanhan rivin luotu.
      (u (str "UPDATE tarkastus SET poistettu = TRUE, muokattu = NOW() WHERE id = " (first idt)))
      (is (= 1 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika rajaus)))
      (let [uusi (ffirst (q (str "SELECT muokattu FROM tieturvallisuuden_tarkastuspeitto
                                 WHERE urakka = " urakka-id " AND jakso_alku = '2023-10-01'
                                 AND laskentaversio = " tieturvallisuuspeitto/+laskentaversio+)))]
        (is (= uusi (peittokartan-laskettu)))
        (is (.after (peittokartan-laskettu) vanha-laskenta)))
      (finally
        (tyhjenna-peitto! urakka-id)
        (doseq [id idt]
          (u (str "DELETE FROM tarkastus WHERE id = " id)))))))

(deftest siirto-sailyttaa-edelliset-tulokset-historiassa-ja-poiston-jalkeen
  (let [db (:db jarjestelma)
        urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        luoja (hae-kayttajan-id-kayttajanimella "Integraatio")
        laskenta-aika #inst "2023-10-31T12:00:00.000-00:00"
        rajaus {:urakka-id urakka-id :hoitokauden-alkuvuosi 2023}
        yoajon-rajaus (assoc rajaus :yoajon-alku #inst "2023-10-31T00:00:00.000-00:00")
        idt (luo-peittoajon-testitarkastukset! urakka-id luoja)
        historia (fn [jakso-alku] (historia-tarkastusmaarat urakka-id jakso-alku))
        voimassa (fn [jakso-alku] (voimassa-tarkastusmaarat urakka-id jakso-alku))]
    (try
      (is (= 2 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika rajaus)))
      (u (str "UPDATE tarkastus SET aika = '2023-10-16', muokattu = NOW() WHERE id = " (second idt)))
      (is (= 2 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus)))
      ;; Siirto: molemmat jaksot päivittyvät, edelliset tulokset säilyvät historiassa.
      (is (= [1] (voimassa "2023-10-01")))
      (is (= [1] (voimassa "2023-10-15")))
      (is (= [2] (historia "2023-10-01")))
      (is (= [0] (historia "2023-10-15")))
      (u (str "UPDATE tarkastus SET poistettu = TRUE, muokattu = NOW() WHERE id = " (first idt)))
      (is (= 1 (tieturvallisuuspeitto/laske-laskettavat-jaksot db laskenta-aika yoajon-rajaus)))
      ;; Poiston jälkeen aiemmat tulokset ovat edelleen tallessa.
      (is (= [0] (voimassa "2023-10-01")))
      (is (= [2 1] (historia "2023-10-01")))
      (is (= [1] (voimassa "2023-10-15")))
      (is (= [0] (historia "2023-10-15")))
      (finally
        (tyhjenna-peitto! urakka-id)
        (doseq [id idt]
          (u (str "DELETE FROM tarkastus WHERE id = " id)))))))

(deftest epaonnistunut-tallennus-ei-jata-tulosta-kantaan
  (let [db (:db jarjestelma)
        urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        luoja (hae-kayttajan-id-kayttajanimella "Integraatio")
        jakso-alku #inst "2023-10-01T00:00:00.000-00:00"
        jakso-loppu #inst "2023-10-15T00:00:00.000-00:00"
        laskettu-tulos (first (q/laske-urakan-tieturvallisuuspeitto db {:urakka_id urakka-id
                                                                        :jakso_alku jakso-alku
                                                                        :jakso_loppu jakso-loppu
                                                                        :karttageometriat false}))
        tulos (merge laskettu-tulos
                {:laskentaversio 1
                 :jakso_alku jakso-alku
                 :jakso_loppu jakso-loppu
                 :urakka_id urakka-id
                 :luoja luoja})
        laskentaversiot #(mapv :laskentaversio
                           (q-map (str "SELECT laskentaversio FROM tieturvallisuuden_tarkastuspeitto
                                        WHERE urakka = " urakka-id)))]
    (try
      (q/tallenna-urakan-jakso! db tulos)
      (is (= [1] (laskentaversiot)))
      ;; Virheellinen aikasumma rikkoo tarkistuksen: rivi ei saa jäädä kantaan eikä historiaan tule riviä.
      (is (thrown? Exception
            (q/tallenna-urakan-jakso! db (assoc tulos :tarkastusten_aikasumma -1M))))
      (is (= [1] (laskentaversiot)))
      (is (empty? (historia-tarkastusmaarat urakka-id "2023-10-01")))
      (finally
        (tyhjenna-peitto! urakka-id)))))

(deftest on-conflict-kirjoitus-muuttumattomalla-ja-muuttuvalla-datalla
  (let [db (:db jarjestelma)
        urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        luoja (hae-kayttajan-id-kayttajanimella "Integraatio")
        jakso-alku #inst "2023-10-01T00:00:00.000-00:00"
        jakso-loppu #inst "2023-10-15T00:00:00.000-00:00"
        laskettu-tulos (first (q/laske-urakan-tieturvallisuuspeitto db {:urakka_id urakka-id
                                                                        :jakso_alku jakso-alku
                                                                        :jakso_loppu jakso-loppu
                                                                        :karttageometriat false}))
        tulos (merge laskettu-tulos
                {:laskentaversio 1
                 :jakso_alku jakso-alku
                 :jakso_loppu jakso-loppu
                 :urakka_id urakka-id
                 :luoja luoja})
        muokattu #(:muokattu (first (q-map (str "SELECT muokattu FROM tieturvallisuuden_tarkastuspeitto
                                                 WHERE urakka = " urakka-id " AND laskentaversio = 1"))))]
    (try
      (tyhjenna-peitto! urakka-id)
      (q/tallenna-urakan-jakso! db tulos)
      (let [alku (muokattu)]
        (Thread/sleep 20)
        ;; Muuttumaton data: muokattu (laskennan aika) päivittyy, mutta historiariviä ei synny.
        (q/tallenna-urakan-jakso! db tulos)
        (is (not= alku (muokattu)) "Muuttumaton ajo päivittää laskennan ajan")
        (is (empty? (historia-kaikki urakka-id)))
        (Thread/sleep 20)
        ;; Muuttunut data: edellinen rivi siirtyy historiaan ja muokattu päivittyy.
        (q/tallenna-urakan-jakso! db (assoc tulos :tarkastuksia (inc (:tarkastuksia tulos))))
        (is (not= alku (muokattu)) "Muuttunut ajo päivittää muokattu-ajan")
        (is (= [(:tarkastuksia tulos)] (historia-kaikki urakka-id))
          "Edellinen tulos siirtyy historiaan täsmälleen kerran"))
      (finally
        (tyhjenna-peitto! urakka-id)))))

(deftest historiakirjoitus-peruuntuu-virheen-sattuessa-samassa-transaktiossa
  (let [db (:db jarjestelma)
        urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        luoja (hae-kayttajan-id-kayttajanimella "Integraatio")
        jakso-alku #inst "2023-10-01T00:00:00.000-00:00"
        jakso-loppu #inst "2023-10-15T00:00:00.000-00:00"
        laskettu-tulos (first (q/laske-urakan-tieturvallisuuspeitto db {:urakka_id urakka-id
                                                                        :jakso_alku jakso-alku
                                                                        :jakso_loppu jakso-loppu
                                                                        :karttageometriat false}))
        tulos (merge laskettu-tulos
                {:laskentaversio 1
                 :jakso_alku jakso-alku
                 :jakso_loppu jakso-loppu
                 :urakka_id urakka-id
                 :luoja luoja})
        alkuperainen (:tarkastuksia tulos)
        historia-sisalla (atom nil)]
    (try
      (tyhjenna-peitto! urakka-id)
      ;; Ensimmäinen tallennus on committoitu, joten rollbackin kohde on olemassa.
      (q/tallenna-urakan-jakso! db tulos)
      (is (thrown? Exception
            (jdbc/with-db-transaction [yhteys db]
              ;; Muutos laukaisee triggerin: edellinen tulos kirjoittuu historiaan transaktion sisällä.
              (q/tallenna-urakan-jakso! yhteys (assoc tulos :tarkastuksia (inc alkuperainen)))
              (reset! historia-sisalla
                (mapv :tarkastuksia
                  (jdbc/query yhteys [(str "SELECT tarkastuksia FROM tieturvallisuuden_tarkastuspeitto_historia
                                                      WHERE urakka = " urakka-id " ORDER BY historia_id")])))
              (throw (Exception. "Simuloitu virhe myöhemmässä vaiheessa")))))
      (is (= [alkuperainen] @historia-sisalla) "Trigger kirjoitti historian transaktion sisällä")
      (is (= [alkuperainen] (mapv :tarkastuksia
                              (q-map (str "SELECT tarkastuksia FROM tieturvallisuuden_tarkastuspeitto
                                               WHERE urakka = " urakka-id))))
        "Voimassa oleva rivi palautuu ennalleen")
      (is (empty? (historia-kaikki urakka-id))
        "Historiarivi peruutettiin samassa rollbackissa")
      (finally
        (tyhjenna-peitto! urakka-id)))))

(defn- varaa-tarkastus-id []
  (ffirst (q "SELECT nextval('tarkastus_id_seq')")))

(defn- urakan-peittotila [urakka-id]
  {:peitto (q-map (str "SELECT * FROM tieturvallisuuden_tarkastuspeitto
                         WHERE urakka = " urakka-id " ORDER BY id"))
   :historia (q-map (str "SELECT * FROM tieturvallisuuden_tarkastuspeitto_historia
                           WHERE urakka = " urakka-id " ORDER BY historia_id"))})

(defn- palauta-urakan-peittotila! [db urakka-id {:keys [peitto historia]}]
  (jdbc/with-db-transaction [yhteys db]
    (jdbc/execute! yhteys [(str "DELETE FROM tieturvallisuuden_tarkastuspeitto_historia
                                  WHERE urakka = " urakka-id)])
    (jdbc/execute! yhteys [(str "DELETE FROM tieturvallisuuden_tarkastuspeitto
                                  WHERE urakka = " urakka-id)])
    (when (seq peitto)
      (jdbc/insert-multi! yhteys :tieturvallisuuden_tarkastuspeitto peitto))
    (when (seq historia)
      (jdbc/insert-multi! yhteys :tieturvallisuuden_tarkastuspeitto_historia historia))))

(defn- siivoa-testirivit! [db urakka-id tarkastus-idt snapshot]
  (palauta-urakan-peittotila! db urakka-id snapshot)
  (doseq [id tarkastus-idt]
    (u (str "DELETE FROM tarkastus WHERE id = " id))))

(deftest poistettu-tarkastus-ei-kuulu-tarkastusten-aikasummaan
  (let [db (:db jarjestelma)
        urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        luoja (hae-kayttajan-id-kayttajanimella "Integraatio")
        jakso-alku (java.sql.Timestamp/valueOf "2023-10-01 00:00:00")
        jakso-loppu (java.sql.Timestamp/valueOf "2023-10-15 00:00:00")
        elossa-aika "2023-10-04 06:42:17.000111"
        poistettu-aika "2023-10-05 06:42:17.000112"
        snapshot (urakan-peittotila urakka-id)
        elossa-id (varaa-tarkastus-id)
        poistettu-id (varaa-tarkastus-id)
        tarkastus-idt [elossa-id poistettu-id]
        laske (fn []
                (first (q/laske-urakan-tieturvallisuuspeitto db {:urakka_id urakka-id
                                                                 :jakso_alku jakso-alku
                                                                 :jakso_loppu jakso-loppu
                                                                 :karttageometriat false})))
        aikaleima-kysely (fn [id]
                           (ffirst (q (str "SELECT (EXTRACT(EPOCH FROM muokattu) * 1000000)::BIGINT
                                            FROM tarkastus WHERE id = " id))))]
    (try
      (u (str "INSERT INTO tarkastus
                 (id, urakka, aika, tyyppi, lahde, sijainti, poistettu,
                  laadunalitus, nayta_urakoitsijalle, luoja, luotu, muokattu)
               VALUES (" elossa-id ", " urakka-id ", TIMESTAMP '" elossa-aika "', 'tieturvallisuus', 'harja-ui',
                       ST_GeomFromText('LINESTRING(0 0, 10 0)'), FALSE, FALSE, FALSE, " luoja ",
                       '2023-10-03', '2023-10-06 10:00:00')"))
      (u (str "INSERT INTO tarkastus
                 (id, urakka, aika, tyyppi, lahde, sijainti, poistettu,
                  laadunalitus, nayta_urakoitsijalle, luoja, luotu, muokattu)
               VALUES (" poistettu-id ", " urakka-id ", TIMESTAMP '" poistettu-aika "', 'tieturvallisuus', 'harja-ui',
                       ST_GeomFromText('LINESTRING(0 0, 20 0)'), TRUE, FALSE, FALSE, " luoja ",
                       '2023-10-03', '2023-10-20 10:00:00')"))
      (let [tulos (laske)]
        ;; Aikasummaan lasketaan vain aktiivinen tarkastus; poistettu tarkastus ei muuta sormenjälkeä.
        (is (= 1 (:tarkastuksia tulos)))
        (is (= (bigdec (aikaleima-kysely elossa-id)) (:tarkastusten_aikasumma tulos))))
      (finally
        (siivoa-testirivit! db urakka-id tarkastus-idt snapshot)))))

(deftest tarkastusten-sormenjalki-pysyy-funktion-tuloksena
  (let [db (:db jarjestelma)
        urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        luoja (hae-kayttajan-id-kayttajanimella "Integraatio")
        jakso-alku (java.sql.Timestamp/valueOf "2023-10-01 00:00:00")
        jakso-loppu (java.sql.Timestamp/valueOf "2023-10-15 00:00:00")
        tyhja-jakso-alku (java.sql.Timestamp/valueOf "2024-10-01 00:00:00")
        tyhja-jakso-loppu (java.sql.Timestamp/valueOf "2024-10-15 00:00:00")
        elossa-aika "2023-10-04 06:42:17.000121"
        poistettu-aika "2023-10-05 06:42:17.000122"
        snapshot (urakan-peittotila urakka-id)
        elossa-id (varaa-tarkastus-id)
        poistettu-id (varaa-tarkastus-id)
        tarkastus-idt [elossa-id poistettu-id]
        aikaleima-kysely (fn [id]
                           (ffirst (q (str "SELECT (EXTRACT(EPOCH FROM muokattu) * 1000000)::BIGINT
                                            FROM tarkastus WHERE id = " id))))
        sormenjalki-funktiolla (fn [alku loppu]
                                 (first (jdbc/query db
                                          ["SELECT lukumaara, aikasumma
                                            FROM tieturvallisuuspeiton_tarkastussormenjalki(?, ?, ?)"
                                           urakka-id alku loppu])))
        laske-sormenjalki (fn [alku loppu]
                            (let [tulos (first (q/laske-urakan-tieturvallisuuspeitto db {:urakka_id urakka-id
                                                                                         :jakso_alku alku
                                                                                         :jakso_loppu loppu
                                                                                         :karttageometriat false}))]
                              {:lukumaara (:tarkastuksia tulos)
                               :aikasumma (:tarkastusten_aikasumma tulos)}))]
    (try
      (u (str "INSERT INTO tarkastus
                 (id, urakka, aika, tyyppi, lahde, sijainti, poistettu,
                  laadunalitus, nayta_urakoitsijalle, luoja, luotu, muokattu)
               VALUES (" elossa-id ", " urakka-id ", TIMESTAMP '" elossa-aika "', 'tieturvallisuus', 'harja-ui',
                       ST_GeomFromText('LINESTRING(0 0, 10 0)'), FALSE, FALSE, FALSE, " luoja ",
                       '2023-10-03', '2023-10-06 10:00:00')"))
      (u (str "INSERT INTO tarkastus
                 (id, urakka, aika, tyyppi, lahde, sijainti, poistettu,
                  laadunalitus, nayta_urakoitsijalle, luoja, luotu, muokattu)
               VALUES (" poistettu-id ", " urakka-id ", TIMESTAMP '" poistettu-aika "', 'tieturvallisuus', 'harja-ui',
                       ST_GeomFromText('LINESTRING(0 0, 20 0)'), TRUE, FALSE, FALSE, " luoja ",
                       '2023-10-03', '2023-10-20 10:00:00')"))
      ;; Sormenjälki on sama kuin funktion tulos sekä täytetyllä että tyhjällä jaksolla.
      (is (= (sormenjalki-funktiolla jakso-alku jakso-loppu) (laske-sormenjalki jakso-alku jakso-loppu)))
      (is (= {:lukumaara 1 :aikasumma (bigdec (aikaleima-kysely elossa-id))}
             (laske-sormenjalki jakso-alku jakso-loppu)))
      (is (= (sormenjalki-funktiolla tyhja-jakso-alku tyhja-jakso-loppu)
             (laske-sormenjalki tyhja-jakso-alku tyhja-jakso-loppu)))
      (is (= {:lukumaara 0 :aikasumma 0M} (laske-sormenjalki tyhja-jakso-alku tyhja-jakso-loppu)))
      (finally
        (siivoa-testirivit! db urakka-id tarkastus-idt snapshot)))))

(deftest hae-laskettavat-jaksot-sormenjalki-vastaa-laske-urakan-jaksoa
  (let [db (:db jarjestelma)
        urakka-id (hae-raahen-maanteiden-hoitourakan-2023-2028-id)
        luoja (hae-kayttajan-id-kayttajanimella "Integraatio")
        ;; Paikallinen aika (ei #inst): JDBC muuntaisi #inst-arvon JVM:n aikavyöhykkeellä,
        ;; jolloin tallennettu jakso_alku ei vastaisi SQL:n make_timestamp-jaksoa.
        jakso-alku (java.sql.Timestamp/valueOf "2023-10-01 00:00:00")
        jakso-loppu (java.sql.Timestamp/valueOf "2023-10-15 00:00:00")
        laskentaversio 1
        laskenta-aika (java.sql.Timestamp/valueOf "2023-11-15 00:00:00")
        api-aika "2023-10-04 06:42:17.000131"
        ui-aika "2023-10-05 06:42:17.000132"
        lisa-aika "2023-10-07 06:42:17.000133"
        snapshot (urakan-peittotila urakka-id)
        api-id (varaa-tarkastus-id)
        ui-id (varaa-tarkastus-id)
        lisa-id (varaa-tarkastus-id)
        tarkastus-idt (atom [api-id ui-id])
        laskettavat (fn []
                      (set (map :jakso-alku
                             (q/hae-laskettavat-tieturvallisuuspeiton-jaksot
                               db {:laskenta_aika laskenta-aika
                                   :yoajon_alku nil
                                   :laskentaversio laskentaversio
                                   :urakka_annettu true
                                   :urakka_id urakka-id
                                   :evk_annettu false
                                   :evk_id nil
                                   :hoitovuosi_annettu false
                                   :hoitokauden_alkuvuosi nil
                                   :peittolaskennan_alkuvuosi peitto-domain/+peittolaskennan-alkuvuosi+
                                   :peittolaskennan_kayttoonottopaiva peitto-domain/+peittolaskennan-kayttoonottopaiva+}))))
        tallenna-sormenjalki! (fn []
                                (let [tulos (first (q/laske-urakan-tieturvallisuuspeitto
                                                     db {:urakka_id urakka-id
                                                         :jakso_alku jakso-alku
                                                         :jakso_loppu jakso-loppu
                                                         :karttageometriat false}))]
                                  ;; Tallennus osuu ON CONFLICT -haaraan, jos rivi on jo olemassa.
                                  ;; Snapshot palauttaa sen siivouksessa.
                                  (q/tallenna-urakan-jakso!
                                    db (merge tulos
                                         {:laskentaversio laskentaversio
                                          :jakso_alku jakso-alku
                                          :jakso_loppu jakso-loppu
                                          :urakka_id urakka-id
                                          :luoja luoja}))))]
    (try
      (u (str "INSERT INTO tarkastus
                 (id, urakka, aika, tyyppi, lahde, sijainti, alkuperainen_sijainti,
                  poistettu, laadunalitus, nayta_urakoitsijalle, luoja, luotu)
               VALUES (" api-id ", " urakka-id ", TIMESTAMP '" api-aika "', 'tieturvallisuus', 'harja-api',
                       ST_GeomFromText('LINESTRING(0 0, 10 0)'),
                       ST_GeomFromText('LINESTRING(0 50, 10 50)'),
                       FALSE, FALSE, FALSE, " luoja ", '2023-10-03')"))
      (u (str "INSERT INTO tarkastus
                 (id, urakka, aika, tyyppi, lahde, sijainti, alkuperainen_sijainti,
                  poistettu, laadunalitus, nayta_urakoitsijalle, luoja, luotu)
               VALUES (" ui-id ", " urakka-id ", TIMESTAMP '" ui-aika "', 'tieturvallisuus', 'harja-ui',
                       ST_GeomFromText('LINESTRING(0 0, 20 0)'), NULL,
                       TRUE, FALSE, FALSE, " luoja ", '2023-10-03')"))
      (tallenna-sormenjalki!)
      ;; Tallennettu sormenjälki vastaa nykyistä tarkastusjoukkoa, joten jaksoa ei lasketa uudelleen.
      (is (not (contains? (laskettavat) jakso-alku)))
      ;; Uusi aktiivinen harja-ui-tarkastus muuttaa tarkastusjoukkoa, joten jakso palautuu laskettavaksi.
      (swap! tarkastus-idt conj lisa-id)
      (u (str "INSERT INTO tarkastus
                 (id, urakka, aika, tyyppi, lahde, sijainti, poistettu,
                  laadunalitus, nayta_urakoitsijalle, luoja, luotu)
               VALUES (" lisa-id ", " urakka-id ", TIMESTAMP '" lisa-aika "', 'tieturvallisuus', 'harja-ui',
                       ST_GeomFromText('LINESTRING(0 0, 30 0)'), FALSE, FALSE, FALSE, " luoja ", '2023-10-06')"))
      (is (contains? (laskettavat) jakso-alku))
      (tallenna-sormenjalki!)
      (is (not (contains? (laskettavat) jakso-alku)))
      ;; Muokkaus ilman lukumäärän muutosta havaitaan, vaikka uusi muokattu-aika olisi
      ;; vanhempi kuin jakson uusin aikaleima (pitkän transaktion NOW() voi olla vanha).
      (u (str "UPDATE tarkastus SET muokattu = '2023-10-09' WHERE id = " api-id))
      (is (contains? (laskettavat) jakso-alku))
      (tallenna-sormenjalki!)
      (is (not (contains? (laskettavat) jakso-alku)))
      (u (str "UPDATE tarkastus SET muokattu = '2023-10-08' WHERE id = " api-id))
      (is (contains? (laskettavat) jakso-alku))
      (finally
        (siivoa-testirivit! db urakka-id @tarkastus-idt snapshot)))))

(deftest puskurointi-sailyttaa-peiton-yhdistetylla-reitilla-ja-pelkilla-pisteilla
  (let [db (:db jarjestelma)
        urakka-id (hae-urakan-id-nimella "POP MHU Kajaani 2025-2030")
        luoja (hae-kayttajan-id-kayttajanimella "Integraatio")
        jakso-alku (java.sql.Timestamp/valueOf "2026-04-01 00:00:00")
        jakso-loppu (java.sql.Timestamp/valueOf "2026-04-15 00:00:00")
        snapshot (urakan-peittotila urakka-id)
        idt [(varaa-tarkastus-id) (varaa-tarkastus-id) (varaa-tarkastus-id)]
        verkko-sql (str "(SELECT ST_Union(ST_Intersection(tv.geometria, u.alue)) FROM tieturvallisuusverkko tv
                           JOIN urakka u ON u.id = " urakka-id "
                          WHERE tv.tie BETWEEN 1 AND 19999 AND ST_Intersects(tv.geometria, u.alue))")
        piste-sql (str "(SELECT ST_LineInterpolatePoint(ST_LineMerge(ST_GeometryN(" verkko-sql ", 1)), 0.5))")
        pisteen-peitto (fn []
                         (first (q-map
                                  (str "SELECT ST_Length(ST_Intersection(verkko.geometria,
                                            ST_Buffer(piste.geometria, 1, 'quad_segs=16'))) AS tarkka_pituus,
                                               ST_Length(ST_Intersection(verkko.geometria,
                                            ST_Buffer(piste.geometria, 100, 'quad_segs=16'))) AS toleroitu_pituus
                                          FROM (SELECT " verkko-sql " AS geometria) verkko,
                                               (SELECT sijainti AS geometria FROM tarkastus WHERE id = " (first idt) ") piste"))))
        lisaa-tarkastus! (fn [id sijainti-sql]
                           (u (str "INSERT INTO tarkastus
                                      (id, urakka, aika, tyyppi, lahde, sijainti, poistettu,
                                       laadunalitus, nayta_urakoitsijalle, luoja, luotu)
                                    VALUES (" id ", " urakka-id ", TIMESTAMP '2026-04-05 10:00:00',
                                            'tieturvallisuus', 'harja-ui', " sijainti-sql ", FALSE, FALSE, FALSE,
                                            " luoja ", '2026-04-05')")))
        laske (fn []
                (first (q/laske-urakan-tieturvallisuuspeitto db {:urakka_id urakka-id
                                                                 :jakso_alku jakso-alku
                                                                 :jakso_loppu jakso-loppu
                                                                 :karttageometriat false})))]
    (try
      ;; Pelkät pisteet: ei viivoja, joten ST_LineMerge saa tyhjän syötteen
      (lisaa-tarkastus! (first idt) piste-sql)
      (let [tulos (laske)
            odotettu (pisteen-peitto)]
        (is (= 1 (:tarkastuksia tulos)))
        (doseq [kentta [:tarkka_pituus :toleroitu_pituus]]
          (is (pos? (kentta odotettu)))
          (is (< (Math/abs (- (double (kentta odotettu)) (double (kentta tulos)))) 0.01)
            (str "Pisteen peitto vastaa verkon ja puskurin leikkausta: " kentta))))
      ;; Koko verkko kahtena päällekkäisenä reittinä: yhdistäminen ei saa pudottaa osuuksia
      (lisaa-tarkastus! (second idt) verkko-sql)
      (lisaa-tarkastus! (nth idt 2) verkko-sql)
      (let [tulos (laske)]
        (is (= 3 (:tarkastuksia tulos)))
        (is (< (Math/abs (- (double (:vaadittu_pituus tulos)) (double (:tarkka_pituus tulos)))) 0.01))
        (is (< (Math/abs (- (double (:vaadittu_pituus tulos)) (double (:toleroitu_pituus tulos)))) 0.01)))
      (finally
        (siivoa-testirivit! db urakka-id idt snapshot)))))

(deftest jakson-aikakatkaisu-keskeyttaa-kyselyn-ja-tunnistuu
  (let [db (:db jarjestelma)
        tallennettu? (atom false)]
    (with-redefs [tieturvallisuuspeitto/+jakson-aikakatkaisu-sekunteina+ 1
                  q/laske-urakan-tieturvallisuuspeitto (fn [tx _] (jdbc/query tx ["SELECT pg_sleep(10)"]))
                  q/tallenna-urakan-jakso! (fn [& _] (reset! tallennettu? true))]
      (let [alku (System/currentTimeMillis)
            poikkeus (try
                       (#'tieturvallisuuspeitto/kasittele-jakso!
                        db 1 {:urakka-id 1
                              :jakso-alku #inst "2023-10-01T00:00:00.000-00:00"
                              :jakso-loppu #inst "2023-10-15T00:00:00.000-00:00"})
                       nil
                       (catch Exception e e))]
        (is (some? poikkeus))
        (is (tieturvallisuuspeitto/aikakatkaisu? poikkeus))
        (is (re-find #"ylitti aikarajan" (ex-message poikkeus)))
        (is (< (- (System/currentTimeMillis) alku) 8000) "Kysely keskeytyi aikarajalla")
        (is (false? @tallennettu?))))))

(deftest jakson-oma-aikakatkaisu-ohittaa-oletuksen
  (let [db (:db jarjestelma)
        tallennettu? (atom false)]
    (with-redefs [tieturvallisuuspeitto/+jakson-aikakatkaisu-sekunteina+ 1
                  q/laske-urakan-tieturvallisuuspeitto (fn [tx _]
                                                         (jdbc/query tx ["SELECT pg_sleep(2)"])
                                                         [{:tarkastuksia 0 :laskennan_tila :valmis}])
                  tieturvallisuuspeitto/varmista-laskentatulos! identity
                  q/tallenna-urakan-jakso! (fn [& _] (reset! tallennettu? true))]
      (let [jakso {:urakka-id 1
                   :jakso-alku #inst "2023-10-01T00:00:00.000-00:00"
                   :jakso-loppu #inst "2023-10-15T00:00:00.000-00:00"}]
        (is (thrown? Exception
              (#'tieturvallisuuspeitto/kasittele-jakso! db 1 jakso)) "Oletusraja 1 s keskeyttää")
        (is (false? @tallennettu?))
        (is (= {:tarkastuksia 0 :tila :valmis}
               (#'tieturvallisuuspeitto/kasittele-jakso!
                db 1 (assoc jakso :aikakatkaisu-sekunteina 10))))
        (is (true? @tallennettu?))))))

(deftest muu-virhe-ei-tunnistu-aikakatkaisuksi
  (is (false? (tieturvallisuuspeitto/aikakatkaisu? (ex-info "virhe" {}))))
  (is (true? (tieturvallisuuspeitto/aikakatkaisu?
               (ex-info "kuori" {} (java.sql.SQLException. "peruttu" "57014"))))))
