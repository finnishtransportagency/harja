(ns harja.domain.urakkatilanne-test
  (:require [clojure.test :refer [deftest is testing]]
            [harja.domain.urakkatilanne :as urakkatilanne]))

(deftest valitavoite-yhteenveto-summautuu-lukumaarista
  (testing "Urakkaprosentteja ei keskiarvoisteta"
    (is (= {:toteutuneet 3 :eraantyneet 12}
          (urakkatilanne/valitavoite-yhteenveto
            [{:valitavoitteet_toteutuneet 2
              :valitavoitteet_eraantyneet 2}
             {:valitavoitteet_toteutuneet 1
              :valitavoitteet_eraantyneet 10}]))))
  (testing "Puuttuvat määrät eivät muutu nollaksi"
    (is (= {:toteutuneet 1 :eraantyneet 2}
          (urakkatilanne/valitavoite-yhteenveto
            [{:valitavoitteet_toteutuneet 1
              :valitavoitteet_eraantyneet 2}
             {:valitavoitteet_toteutuneet nil
              :valitavoitteet_eraantyneet nil}])))))

(deftest peitto-yhteenveto-summautuu-pituuksista
  (testing "Pituudet painottavat prosenttia"
    (is (= {:lasketut 2
            :vaatimukset 2
            :peitetty-pituus 180M
            :vaadittu-pituus 300M
            :prosentti 60.0}
          (urakkatilanne/peitto-yhteenveto
            [{:tieturvallisuuspeitto_vaatimus true
              :tieturvallisuuspeitto_vaadittu_pituus 100M
              :tieturvallisuuspeitto_tarkka_pituus 90M}
             {:tieturvallisuuspeitto_vaatimus true
              :tieturvallisuuspeitto_vaadittu_pituus 200M
              :tieturvallisuuspeitto_tarkka_pituus 90M}]
            :tieturvallisuuspeitto_tarkka_pituus))))
  (testing "Laskentojen kattavuus erotetaan prosentista"
    (is (= {:lasketut 1
            :vaatimukset 2
            :peitetty-pituus 90M
            :vaadittu-pituus 100M
            :prosentti 90.0}
          (urakkatilanne/peitto-yhteenveto
            [{:tieturvallisuuspeitto_vaatimus true
              :tieturvallisuuspeitto_vaadittu_pituus 100M
              :tieturvallisuuspeitto_tarkka_pituus 90M}
             {:tieturvallisuuspeitto_vaatimus true
              :tieturvallisuuspeitto_vaadittu_pituus nil
              :tieturvallisuuspeitto_tarkka_pituus nil}
             {:tieturvallisuuspeitto_vaatimus false
              :tieturvallisuuspeitto_vaadittu_pituus nil
              :tieturvallisuuspeitto_tarkka_pituus nil}]
            :tieturvallisuuspeitto_tarkka_pituus))))
  (testing "Nollan mittainen verkko ei muodosta prosenttia"
    (is (= {:lasketut 1
            :vaatimukset 1
            :peitetty-pituus 0M
            :vaadittu-pituus 0M
            :prosentti nil}
          (urakkatilanne/peitto-yhteenveto
            [{:tieturvallisuuspeitto_vaatimus true
              :tieturvallisuuspeitto_vaadittu_pituus 0M
              :tieturvallisuuspeitto_toleroitu_pituus 0M}]
            :tieturvallisuuspeitto_toleroitu_pituus))))
  (testing "Puuttuva kooste säilyy puuttuvana"
    (is (= {:lasketut 0
            :vaatimukset 1
            :peitetty-pituus nil
            :vaadittu-pituus nil
            :prosentti nil}
          (urakkatilanne/peitto-yhteenveto
            [{:tieturvallisuuspeitto_vaatimus true
              :tieturvallisuuspeitto_vaadittu_pituus nil
              :tieturvallisuuspeitto_tarkka_pituus nil}]
            :tieturvallisuuspeitto_tarkka_pituus)))))

(deftest diagnostiikan-jaksot-ovat-valitun-urakan-aikajarjestyksessa
  (is (= [#inst "2025-10-01T00:00:00.000-00:00"
          #inst "2025-10-15T00:00:00.000-00:00"]
        (mapv :jakso-alku
          (urakkatilanne/diagnostiikka-jaksot
              [{:urakka-id 44
                :jakso-alku #inst "2025-10-15T00:00:00.000-00:00"}
               {:urakka-id 45
                :jakso-alku #inst "2025-09-17T00:00:00.000-00:00"}
               {:urakka-id 44
                :jakso-alku #inst "2025-10-01T00:00:00.000-00:00"}]
              44)))))
