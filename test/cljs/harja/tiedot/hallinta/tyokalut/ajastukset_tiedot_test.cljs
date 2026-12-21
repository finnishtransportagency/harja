(ns harja.tiedot.hallinta.tyokalut.ajastukset-tiedot-test
  (:require [cljs.test :refer-macros [deftest is]]
            [harja.testutils.tuck-apurit :as tuck-apurit]
            [harja.tiedot.hallinta.tyokalut.ajastukset-tiedot :as tiedot]))

(deftest ajotietojen-pollaus-paivittaa-historiatayton-tilan
  (let [tila {:tieturvallisuuspeitto {:haku-kaynnissa? true}
              :tieturvallisuuspeiton-historiataytto
              {:aloitustiedot-ladattu? true
               :kaynnissa? true
               :viimeisin-ajo {:tila "kaynnissa" :kasitelty-maara 1}}}
        paivitetty {:tila "kaynnissa"
                    :kasitelty-maara 2
                    :onnistunut nil
                    :mittaus {:jaljella-olevat-jaksot 3
                              :tarkastuksia 120}}
        tulos (tuck-apurit/e!
                (tiedot/->HaeTieturvallisuuspeitonAjotiedotOnnistui
                 {:viimeisin-historiataytto paivitetty
                  :viimeisin-yritys nil
                  :viimeisin-onnistunut nil
                  :urakat []})
                tila)]
    (is (= paivitetty
           (get-in tulos [:tieturvallisuuspeiton-historiataytto :viimeisin-ajo]))
      "Pollauksen tulos näkyy tilassa ilman sivun uudelleenavausta")
    (is (= false (get-in tulos [:tieturvallisuuspeitto :haku-kaynnissa?])))))

(deftest ajon-paattyminen-nollaa-vanhentuneen-laskettavien-maaran
  (let [tila {:tieturvallisuuspeitto {:kaynnissa? true :laskettavia-yhteensa 12}}
        tulos (tuck-apurit/e!
                (tiedot/->HaeTieturvallisuuspeitonAjotiedotOnnistui
                 {:viimeisin-yritys {:onnistunut true}
                  :viimeisin-onnistunut {:onnistunut true}
                  :urakat []})
                tila)]
    (is (nil? (get-in tulos [:tieturvallisuuspeitto :laskettavia-yhteensa])))))

(deftest pollaus-sailyttaa-pyydetyn-laskettavien-maaran
  (let [tila {:tieturvallisuuspeitto {:kaynnissa? false :laskettavia-yhteensa 12}}
        tulos (tuck-apurit/e!
                (tiedot/->HaeTieturvallisuuspeitonAjotiedotOnnistui
                 {:viimeisin-yritys nil :viimeisin-onnistunut nil :urakat []})
                tila)]
    (is (= 12 (get-in tulos [:tieturvallisuuspeitto :laskettavia-yhteensa])))))

(deftest laskettavien-maaran-laskenta-tallentaa-vastauksen
  (let [tulos (tuck-apurit/e!
                (tiedot/->LaskeLaskettavatJaksotOnnistui {:laskettavia-yhteensa 7})
                {:tieturvallisuuspeitto {:laskenta-kaynnissa? true}})]
    (is (= 7 (get-in tulos [:tieturvallisuuspeitto :laskettavia-yhteensa])))
    (is (false? (get-in tulos [:tieturvallisuuspeitto :laskenta-kaynnissa?])))))

(deftest vapautus-nollaa-kaynnissa-tilan-vain-vapautuessa
  (let [tila {:vapautus-kaynnissa? true
              :tieturvallisuuspeitto {:kaynnissa? true}
              :tieturvallisuuspeiton-historiataytto {:kaynnissa? true}}
        vapautettu (tuck-apurit/e!
                     (tiedot/->VapautaJumittunutTieturvallisuuspeitonAjoOnnistui {:tila :vapautettu})
                     tila)
        elossa (tuck-apurit/e!
                 (tiedot/->VapautaJumittunutTieturvallisuuspeitonAjoOnnistui {:tila :ajo-kaynnissa})
                 tila)]
    (is (false? (get-in vapautettu [:tieturvallisuuspeiton-historiataytto :kaynnissa?])))
    (is (false? (get-in vapautettu [:tieturvallisuuspeitto :kaynnissa?])))
    (is (true? (get-in elossa [:tieturvallisuuspeiton-historiataytto :kaynnissa?])))
    (is (false? (:vapautus-kaynnissa? elossa)))))

(deftest pollaus-paivittaa-ajohistorian
  (let [historia [{:id 2 :tila "valmis"} {:id 1 :tila "pysaytetty"}]
        tulos (tuck-apurit/e!
                (tiedot/->HaeTieturvallisuuspeitonAjotiedotOnnistui
                 {:viimeisin-historiataytto nil
                  :historiataytto-ajohistoria historia
                  :viimeisin-yritys nil
                  :viimeisin-onnistunut nil
                  :urakat []})
                {})]
    (is (= historia
           (get-in tulos [:tieturvallisuuspeiton-historiataytto :ajohistoria])))))

(deftest taukokerroin-valitetaan-historiatayton-aloitukseen
  (let [tulos (tuck-apurit/e!
                (tiedot/->ValitseHistoriataytonTaukokerroin 2.5)
                {:tieturvallisuuspeiton-historiataytto {:kohde :kaikki}})]
    (is (= 2.5 (get-in tulos [:tieturvallisuuspeiton-historiataytto :taukokerroin])))))

(deftest kattavuuden-haku-merkitsee-haun-kaynnissa-olevaksi
  (let [tulos (tuck-apurit/e!
                (tiedot/->HaeKattavuus)
                {:tieturvallisuuspeiton-historiataytto
                 {:kohde :urakka :valittu-urakka-id 7 :valittu-hoitovuosi 2025}})]
    (is (true? (get-in tulos [:tieturvallisuuspeiton-historiataytto :kattavuus :kaynnissa?])))))

(deftest kattavuuden-vastaus-tallentuu-tilaan
  (let [vastaus {:rivit [{:ryhma-id 1 :ryhma-nimi "A" :odotettu 2 :tallennettu 1 :vanhentunut 0}]
                 :yhteenveto {:odotettu 2 :tallennettu 1 :vanhentunut 0 :jaljella 1}}
        tulos (tuck-apurit/e!
                (tiedot/->HaeKattavuusOnnistui vastaus)
                {:tieturvallisuuspeiton-historiataytto {:kattavuus {:kaynnissa? true}}})
        kattavuus (get-in tulos [:tieturvallisuuspeiton-historiataytto :kattavuus])]
    (is (false? (:kaynnissa? kattavuus)))
    (is (= (:rivit vastaus) (:rivit kattavuus)))
    (is (= (:yhteenveto vastaus) (:yhteenveto kattavuus)))))

(deftest kattavuuden-haun-virhe-vapauttaa-napit
  (let [tulos (tuck-apurit/e!
                (tiedot/->HaeKattavuusEpaonnistui {})
                {:tieturvallisuuspeiton-historiataytto {:kattavuus {:kaynnissa? true}}})
        kattavuus (get-in tulos [:tieturvallisuuspeiton-historiataytto :kattavuus])]
    (is (false? (:kaynnissa? kattavuus)))
    (is (true? (:virhe? kattavuus)))))
