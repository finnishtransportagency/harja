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

(deftest valitavoitteiden-tila-maaraytyy-maaraan-mennessa-valmistuneista
  (testing "Tilaluokka määräytyy tarkkojen osuuksien mukaan"
    (doseq [[toteutuneet eraantyneet tila] [[4 4 :valmis]
                                            [999 1000 :kesken]
                                            [3 4 :kesken]
                                            [749 1000 :hylatty]
                                            [2 4 :hylatty]
                                            [0 4 :hylatty]]]
      (is (= tila (urakkatilanne/valitavoitteiden-tila
                    {:toteutuneet toteutuneet :eraantyneet eraantyneet})))))
  (testing "Puuttuvista tiedoista tai erääntymättömistä tavoitteista ei päätellä tilaa"
    (doseq [yhteenveto [{:toteutuneet nil :eraantyneet 4}
                        {:toteutuneet 0 :eraantyneet nil}
                        {:toteutuneet 0 :eraantyneet 0}]]
      (is (nil? (urakkatilanne/valitavoitteiden-tila yhteenveto))))))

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

(deftest tyhjat-jaksot-summautuvat-yhteenvetoon
  (testing "Osittain tyhjien urakoiden jaksot näkyvät yhteenvedossa"
    (is (= {:tyhjia-jaksoja 2}
           (urakkatilanne/tyhjia-jaksoja-yhteenveto
             [{:tieturvallisuuspeitto_tyhjia_jaksoja 1}
              {:tieturvallisuuspeitto_tyhjia_jaksoja 1}]))))
  (testing "Puuttuvat tyhjät jaksot eivät muutu nollaksi"
    (is (= {:tyhjia-jaksoja 0}
           (urakkatilanne/tyhjia-jaksoja-yhteenveto
             [{:tieturvallisuuspeitto_tyhjia_jaksoja 0}
              {:tieturvallisuuspeitto_tyhjia_jaksoja nil}]))))
  (testing "Huomautus näytetään vain, kun osa jaksoista on tyhjiä"
    (is (true? (urakkatilanne/osittain-tyhjia?
                 [{:tieturvallisuuspeitto_tyhjia_jaksoja 1
                   :tieturvallisuuspeitto_jaksoja 2}])))
    (testing "Kaikki jaksot tyhjiä -> ei mixed-period-huomautusta"
      (is (false? (urakkatilanne/osittain-tyhjia?
                    [{:tieturvallisuuspeitto_tyhjia_jaksoja 2
                      :tieturvallisuuspeitto_jaksoja 2}
                     {:tieturvallisuuspeitto_tyhjia_jaksoja 1
                      :tieturvallisuuspeitto_jaksoja 1}]))))
    (is (false? (urakkatilanne/osittain-tyhjia?
                  [{:tieturvallisuuspeitto_tyhjia_jaksoja 0
                    :tieturvallisuuspeitto_jaksoja 2}])))))

(deftest peittokartan-jaksot-ovat-valitun-urakan-aikajarjestyksessa
  (is (= [#inst "2025-10-01T00:00:00.000-00:00"
          #inst "2025-10-15T00:00:00.000-00:00"]
         (mapv :jakso-alku
           (urakkatilanne/peittokartta-jaksot
             [{:urakka-id 44
               :jakso-alku #inst "2025-10-15T00:00:00.000-00:00"}
              {:urakka-id 45
               :jakso-alku #inst "2025-09-17T00:00:00.000-00:00"}
              {:urakka-id 44
               :jakso-alku #inst "2025-10-01T00:00:00.000-00:00"}]
             44)))))

(deftest peittokartan-vertailu-avautuu-oletuksena-vain-poikkeamassa
  (testing "Poikkeamat tilasta kertovat sekä ilmoituksen että vertailun avoimuuden"
    (is (= {:muutosilmoitus-nakyvilla? true
            :vertailu-auki? true}
           (urakkatilanne/peittokartan-vertailun-oletustila true))))
  (testing "Vastaava tulos ei avaa muutoksen käsittelyä"
    (is (= {:muutosilmoitus-nakyvilla? false
            :vertailu-auki? false}
           (urakkatilanne/peittokartan-vertailun-oletustila false))))
  #?(:clj
     (testing "Väärän muotoinen poikkeamatieto hylätään"
       (is (thrown? clojure.lang.ExceptionInfo
             (urakkatilanne/peittokartan-vertailun-oletustila "ei-boolean"))))))
