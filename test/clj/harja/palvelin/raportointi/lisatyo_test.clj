(ns harja.palvelin.raportointi.lisatyo-test
  (:require [clojure.test :refer :all]
            [harja.palvelin.raportointi.raportit.lisatyo :as lisatyo]
            [harja.palvelin.raportointi.testiapurit :as apurit]
            [harja.pvm :as pvm]
            [harja.testi :refer :all]))

(use-fixtures :each urakkatieto-fixture)

(defn- hae-taulukko [vastaus]
  (some (fn [elementti]
          (when (and (vector? elementti)
                     (= :taulukko (first elementti)))
            elementti))
    vastaus))

(defn- poista-testin-kulu! [kulu-id]
  (u (str "DELETE FROM kulu_kohdistus WHERE kulu = " kulu-id))
  (u (str "DELETE FROM kulu WHERE id = " kulu-id)))

(deftest lisatyo-raportti-happy-case
  (let [urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
        tpi-id (ffirst (q (str "SELECT id FROM toimenpideinstanssi WHERE urakka = " urakka-id " LIMIT 1")))
        summa 7500M
        testikohdistus (lisaa-kulu-urakalle
                         summa "2020-11-15" urakka-id tpi-id nil "lisatyo"
                         {:lisatyon-lisatieto "Lisätyön testikohdistus"})]
    (try
      (let [vastaus (lisatyo/suorita ds +kayttaja-jvh+
                      {:urakka-id urakka-id
                       :alkupvm (pvm/hoitokauden-alkupvm 2020)
                       :loppupvm (pvm/hoitokauden-loppupvm 2021)})
            taulukko (hae-taulukko vastaus)
            rivit (apurit/taulukon-rivit taulukko)]
        (is (some? taulukko) "Lisätyöraportin taulukko löytyy")
        (is (= 2 (count rivit)) "Taulukossa on yksi datarivi ja yhteensä-rivi")
        (is (= "Lisätyön testikohdistus" (nth (first rivit) 2)))
        (is (= summa (nth (first rivit) 3)))
        (is (= summa (nth (last rivit) 3))))
      (finally
        (poista-testin-kulu! testikohdistus)))))

(deftest lisatyo-raportti-kohdistusdata
  (let [urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
        tpi-id (ffirst (q (str "SELECT id FROM toimenpideinstanssi WHERE urakka = " urakka-id " LIMIT 1")))
        testikohdistus (lisaa-kulu-urakalle
                         7500 "2020-11-15" urakka-id tpi-id nil "lisatyo"
                         {:lisatyon-lisatieto "Lisätyön testikohdistus"
                          :kohdistus-poistettu? true})]
    (try
      (let [vastaus (lisatyo/suorita ds +kayttaja-jvh+
                      {:urakka-id urakka-id
                       :alkupvm (pvm/hoitokauden-alkupvm 2020)
                       :loppupvm (pvm/hoitokauden-loppupvm 2021)})
            taulukko (hae-taulukko vastaus)
            rivit (apurit/taulukon-rivit taulukko)]
        (is (some? taulukko) "Lisätyöraportin taulukko löytyy")
        (is (empty? rivit) "Poistettu kohdistus ei muodosta raportille riviä"))
      (finally
        (poista-testin-kulu! testikohdistus)))))

(defn- hae-lisatyorivit [urakka-id]
  (-> (lisatyo/suorita ds +kayttaja-jvh+
        {:urakka-id urakka-id
         :alkupvm (pvm/hoitokauden-alkupvm 2020)
         :loppupvm (pvm/hoitokauden-loppupvm 2021)})
    hae-taulukko
    apurit/taulukon-rivit))

;; Varmistaa, että bugi on todellakin korjattu
(deftest poistettu-lisatyo-katoaa-raportilta
  (let [urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
        hankintakustannuksen-summa 2500
        lisatyon-summa 7500M
        tpi-id (ffirst (q (str "SELECT id FROM toimenpideinstanssi WHERE urakka = " urakka-id " LIMIT 1")))
        hankintakustannus-kulu (lisaa-kulu-urakalle
                                 hankintakustannuksen-summa "2020-11-15" urakka-id tpi-id nil "kokonaishintainen"
                                 {:lisatieto "Hankintakustannus"})
        _ (u (format "INSERT INTO kulu_kohdistus (rivi, kulu, summa, toimenpideinstanssi, maksueratyyppi, luoja,
                                                 tyyppi, lisatyon_lisatieto, poistettu)
                      VALUES (1, %s, %s, %s, 'lisatyo', %s, 'lisatyo', 'Poistettava lisätyö', FALSE)"
                 hankintakustannus-kulu lisatyon-summa tpi-id (:id +kayttaja-jvh+)))]
    (try
      (let [rivit-ennen (hae-lisatyorivit urakka-id)]
        (is (= 2 (count rivit-ennen)) "Lisätyö näkyy raportilla ennen poistoa")
        (is (= "Poistettava lisätyö" (nth (first rivit-ennen) 2)))
        (is (= lisatyon-summa (nth (first rivit-ennen) 3))))

      (u (format "UPDATE kulu_kohdistus SET poistettu = TRUE
                  WHERE kulu = %s AND maksueratyyppi = 'lisatyo'"
           hankintakustannus-kulu))

      (let [rivit-poiston-jalkeen (hae-lisatyorivit urakka-id)
            hankintakustannus-kohdistukset (ffirst
                                             (q (format "SELECT COUNT(*) FROM kulu_kohdistus
                                                         WHERE kulu = %s AND maksueratyyppi = 'kokonaishintainen'
                                                           AND poistettu IS NOT TRUE"
                                                  hankintakustannus-kulu)))]
        (is (empty? rivit-poiston-jalkeen) "Poistettu lisätyö ei enää näy raportilla")
        (is (= 1 hankintakustannus-kohdistukset) "Hankintakustannus on yhä kulussa"))
      (finally
        (poista-testin-kulu! hankintakustannus-kulu)))))
