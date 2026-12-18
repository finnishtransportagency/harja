(ns harja.kyselyt.tieturvallisuuspeitto-test
  (:require [clojure.java.jdbc :as jdbc]
            [clojure.test :refer [deftest is use-fixtures]]
            [com.stuartsierra.component :as component]
            [harja.domain.tieturvallisuuspeitto :as peitto-domain]
            [harja.kyselyt.tieturvallisuuspeitto-kyselyt :as peitto]
            [harja.palvelin.komponentit.tietokanta :as tietokanta]
            [harja.testi :refer [jarjestelma testitietokanta]]))

(defn jarjestelma-fixture [testit]
  (alter-var-root #'jarjestelma
    (fn [_]
      (component/start
        (component/system-map :db (tietokanta/luo-tietokanta testitietokanta)))))
  (try
    (testit)
    (finally
      (alter-var-root #'jarjestelma component/stop))))

(use-fixtures :once jarjestelma-fixture)

(deftest yoajon-alku-rajaa-vanhan-historian-kasinajolle
  (let [db (:db jarjestelma)
        ajankohta #(java.sql.Timestamp/valueOf %)
        parametrit {:laskenta_aika (ajankohta "2023-11-15 00:00:00")
                    :laskentaversio 1
                    :urakka_annettu false :urakka_id nil
                    :evk_annettu false :evk_id nil
                    :hoitovuosi_annettu false :hoitokauden_alkuvuosi nil
                    :peittolaskennan_alkuvuosi peitto-domain/+peittolaskennan-alkuvuosi+
                    :peittolaskennan_kayttoonottopaiva peitto-domain/+peittolaskennan-kayttoonottopaiva+}]
    (jdbc/with-db-transaction [yhteys db]
      (doseq [sql ["CREATE TEMP TABLE urakka (id integer, tyyppi text, urakkanro text, alkupvm date, loppupvm date, elinvoimakeskus_id integer) ON COMMIT DROP"
                   "CREATE TEMP TABLE tieturvallisuuden_tarkastuspeitto (urakka integer, jakso_alku timestamp, jakso_loppu timestamp, laskentaversio integer, tarkastuksia integer, tarkastusten_aikasumma numeric) ON COMMIT DROP"
                   "CREATE TEMP TABLE tarkastus (id integer, urakka integer, tyyppi tarkastustyyppi, lahde text, aika timestamp, muokattu timestamp, luotu timestamp, poistettu boolean, sijainti geometry, alkuperainen_sijainti geometry) ON COMMIT DROP"
                   "INSERT INTO urakka VALUES (1, 'teiden-hoito', 'testi', '2023-10-01', '2024-09-30', 1)"]]
        (jdbc/execute! yhteys [sql]))
      (let [hae-jaksot (fn [raja]
                         (mapv :jakso-alku
                           (peitto/hae-laskettavat-tieturvallisuuspeiton-jaksot yhteys (assoc parametrit :yoajon_alku raja))))
            kaikki [(ajankohta "2023-10-01 00:00:00")
                    (ajankohta "2023-10-15 00:00:00")
                    (ajankohta "2023-10-29 00:00:00")]]
        (is (= kaikki (hae-jaksot nil)))
        (is (= kaikki (hae-jaksot (ajankohta "2023-10-16 00:00:00"))))
        (is (= (subvec kaikki 1) (hae-jaksot (ajankohta "2023-10-16 00:00:01"))))
        (is (empty? (hae-jaksot (ajankohta "2023-11-14 00:00:00"))))
        (jdbc/execute! yhteys ["INSERT INTO tieturvallisuuden_tarkastuspeitto VALUES (1, '2023-10-01', '2023-10-15', 1, 0, NULL)"])
        (jdbc/execute! yhteys ["INSERT INTO tarkastus VALUES (1, 1, 'tieturvallisuus', 'harja-ui', '2023-10-02', NULL, '2023-10-03', FALSE, NULL, NULL)"])
        (is (= kaikki (hae-jaksot nil)))
        (is (= kaikki (hae-jaksot (ajankohta "2023-10-16 00:00:01"))))
        (jdbc/execute! yhteys ["UPDATE tieturvallisuuden_tarkastuspeitto SET
                                tarkastuksia = (SELECT lukumaara FROM tieturvallisuuspeiton_tarkastussormenjalki(urakka, jakso_alku, jakso_loppu)),
                                tarkastusten_aikasumma = (SELECT aikasumma FROM tieturvallisuuspeiton_tarkastussormenjalki(urakka, jakso_alku, jakso_loppu))"])
        (is (= (subvec kaikki 1) (hae-jaksot (ajankohta "2023-10-16 00:00:01"))))))))
