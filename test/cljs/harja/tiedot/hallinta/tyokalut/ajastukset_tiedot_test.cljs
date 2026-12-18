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
