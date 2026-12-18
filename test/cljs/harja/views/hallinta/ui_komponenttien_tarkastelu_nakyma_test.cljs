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

(deftest old-docin-data-cy-ttomat-lomakkeet-saavat-yksilolliset-tunnisteet
  (let [syote "{:formaattiversio \"1.0.0\" :puu [{:komponentti :pino :lapset [{:komponentti :lomake :asetukset {:id \"vanha-lomake-a\" :otsikko \"A\"} :lapset [{:komponentti :kenttaryhma :asetukset {:id \"vanha-kentta-a\" :otsikko \"Kenttä A\" :ohje \"Ohje A\"} :lapset [{:komponentti :tekstikentta}]}]} {:komponentti :lomake :asetukset {:id \"vanha-lomake-b\" :otsikko \"B\"} :lapset [{:komponentti :kenttaryhma :asetukset {:id \"vanha-kentta-b\" :otsikko \"Kenttä B\" :ohje \"Ohje B\"} :lapset [{:komponentti :tekstikentta}]}]}]}]}"
        formi-idt (fn [] (map #(.getAttribute % "id") (u/sel "form.ui-lomake")))
        formi-aria-labelledby (fn [] (map #(.getAttribute % "aria-labelledby") (u/sel "form.ui-lomake")))
        kenttaryhma-idt (fn [] (map #(.getAttribute % "data-cy") (u/sel ".ui-kenttaryhma")))]
    (komponenttitesti
      [nakyma/ui-komponenttien-tarkastelu]
      (u/click "[data-cy='ui-komponenttien-tarkastelu-simulaattori-valinta']")
      --
      (u/change "#ui-simulaattori-syote" syote)
      --
      (is (= 2 (count (u/sel "form.ui-lomake"))))
      (is (= 2 (count (set (formi-idt)))))
      (is (= 2 (count (set (formi-aria-labelledby)))))
      (is (= 2 (count (set (kenttaryhma-idt))))))))

(deftest muuttunut-edn-resetoi-komponentin-alkuarvon
  (let [syote-a "{:formaattiversio \"1.0.0\" :puu [{:komponentti :radio-group :asetukset {:vaihtoehdot [:a :b] :oletusarvo :b}}]}"
        syote-b "{:formaattiversio \"1.0.0\" :puu [{:komponentti :radio-group :asetukset {:vaihtoehdot [:a :b] :oletusarvo :a}}]}"
        radiot #(u/sel "[data-cy='ui-simulaattori-radio-group'] input[type='radio']")
        valittu? (fn [indeksi] (.-checked (nth (radiot) indeksi)))]
    (simulaattori/valitse-esimerkki! :oma-syote)
    (komponenttitesti
      [nakyma/ui-komponenttien-tarkastelu]
      (u/click "[data-cy='ui-komponenttien-tarkastelu-simulaattori-valinta']")
      --
      (u/change "#ui-simulaattori-syote" syote-a)
      --
      (is (valittu? 1))
      (u/click "[data-cy='ui-simulaattori-radio-group'] input[type='radio']:nth-of-type(1)")
      --
      (is (valittu? 0))
      (u/change "#ui-simulaattori-syote" syote-b)
      --
      (is (valittu? 0)))))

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
