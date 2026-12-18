(ns harja.views.hallinta.ui-komponenttien-tarkastelu-nakyma-test
  (:require [cljs.test :as t :refer-macros [deftest is]]
            [harja.testutils.shared-testutils :as u]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu-nakyma :as nakyma]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.simulaattori :as simulaattori])
  (:require-macros [harja.testutils.macros :refer [komponenttitesti]]))

(t/use-fixtures :each u/komponentti-fixture)

(deftest omaan-sisaltoon-siirtyminen-sailyttaa-syotteen
  (simulaattori/valitse-esimerkki! :lomake-perus)
  (let [muokattu "{:oma-syote true}"]
    (komponenttitesti
      [nakyma/ui-komponenttien-tarkastelu]
      (u/click "[data-cy='ui-komponenttien-tarkastelu-simulaattori-valinta']")
      --
      (u/change "#ui-simulaattori-syote" muokattu)
      --
      (u/click "[data-cy='ui-komponenttien-tarkastelu-oma-syote-valinta']")
      --
      (is (= muokattu (.-value (u/sel1 "#ui-simulaattori-syote")))))))

(deftest data-cy-ttomat-kenttaryhmat-saavat-yksilolliset-idt
  (let [syote "{:formaattiversio \"1.0.0\" :puu [{:komponentti :pino :lapset [{:komponentti :kenttaryhma :asetukset {:otsikko \"A\" :ohje \"Ohje A\"} :lapset [{:komponentti :tekstikentta}]} {:komponentti :kenttaryhma :asetukset {:otsikko \"B\" :ohje \"Ohje B\"} :lapset [{:komponentti :tekstikentta}]}]}]}"
        idt (fn [] (map #(.getAttribute % "data-cy") (u/sel ".ui-kenttaryhma")))
        input-idt (fn [] (map #(.getAttribute % "id") (u/sel ".ui-kenttaryhma input")))
        label-forit (fn [] (map #(.getAttribute % "for") (u/sel ".ui-kenttaryhma label")))
        aria-describedby (fn [] (map #(.getAttribute % "aria-describedby") (u/sel ".ui-kenttaryhma input")))]
    (komponenttitesti
      [nakyma/ui-komponenttien-tarkastelu]
      (u/click "[data-cy='ui-komponenttien-tarkastelu-simulaattori-valinta']")
      --
      (u/change "#ui-simulaattori-syote" syote)
      --
      (is (= 2 (count (u/sel ".ui-kenttaryhma"))))
      (is (= 2 (count (set (idt)))))
      (is (= 2 (count (set (input-idt)))))
      (is (= 2 (count (set (label-forit)))))
      (is (= 2 (count (set (aria-describedby))))))))

(deftest simulaattori-valittaa-tuotannon-luokat
  (let [syote "{:formaattiversio \"1.0.0\" :puu [{:komponentti :pino :asetukset {:luokka \"simulaattori-pino\"} :lapset [{:komponentti :vaaka :asetukset {:luokka \"simulaattori-vaaka\"} :lapset [{:komponentti :tietolista :asetukset {:rivit [{:otsikko \"Nimi\" :arvo \"Arvo\"}] :luokka \"simulaattori-tietolista\"}} {:komponentti :nappi :asetukset {:teksti \"Tallenna\" :luokka \"simulaattori-nappi\"}}]}]}]}"]
    (simulaattori/valitse-esimerkki! :oma-syote)
    (komponenttitesti
      [nakyma/ui-komponenttien-tarkastelu]
      (u/click "[data-cy='ui-komponenttien-tarkastelu-simulaattori-valinta']")
      --
      (u/change "#ui-simulaattori-syote" syote)
      --
      (is (some? (u/sel1 "[data-cy='ui-simulaattori-validointi-tila']")))
      (is (some? (u/sel1 ".simulaattori-pino")))
      (is (some? (u/sel1 ".simulaattori-vaaka")))
      (is (some? (u/sel1 ".simulaattori-tietolista")))
      (is (some? (u/sel1 ".simulaattori-nappi"))))))

(deftest simulaattorin-tila-eristyy-uuteen-esimerkkiin
  (simulaattori/valitse-esimerkki! :lomake-perus)
  (komponenttitesti
    [nakyma/ui-komponenttien-tarkastelu]
    (u/click "[data-cy='ui-komponenttien-tarkastelu-simulaattori-valinta']")
    --
    (simulaattori/valitse-esimerkki! :napit-ja-kentat)
    --
    (u/click "[data-cy='ui-simulaattori-valintaruutu'] input")
    --
    (is (.-checked (u/sel1 "[data-cy='ui-simulaattori-valintaruutu'] input")))
    (simulaattori/valitse-esimerkki! :lomake-perus)
    --
    (simulaattori/valitse-esimerkki! :napit-ja-kentat)
    --
    (is (not (.-checked (u/sel1 "[data-cy='ui-simulaattori-valintaruutu'] input"))))))
