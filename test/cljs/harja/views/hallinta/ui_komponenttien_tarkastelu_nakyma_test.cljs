(ns harja.views.hallinta.ui-komponenttien-tarkastelu-nakyma-test
  (:require [cljs.test :as t :refer-macros [deftest is]]
            [harja.testutils.shared-testutils :as u]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu-nakyma :as nakyma]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.simulaattori :as simulaattori])
  (:require-macros [harja.testutils.macros :refer [komponenttitesti]]))

(t/use-fixtures :each u/komponentti-fixture)

(deftest omaan-sisaltoon-siirtyminen-sailyttaa-kayttajan-tilan
  (simulaattori/valitse-esimerkki! :lomake-perus)
  (let [oma-syote "{:formaattiversio \"1.0.0\"
 :puu [{:komponentti :pino
        :lapset [{:komponentti :livi-pudotusvalikko
                  :asetukset {:otsikko \"Valinta\"
                              :valinnat [{:arvo :a :nimi \"A\"}
                                         {:arvo :b :nimi \"B\"}
                                         {:arvo :c :nimi \"C\"}]
                              :valinta {:arvo :a :nimi \"A\"}
                              :optiot {:data-cy \"oma-valinta\"}}}]}]}"
        valinta #(u/text "[data-cy='oma-valinta'] .valittu")]
    (komponenttitesti
      [nakyma/ui-komponenttien-tarkastelu]
      (u/click "[data-cy='ui-komponenttien-tarkastelu-simulaattori-valinta']")
      --
      (u/change "#ui-simulaattori-syote" oma-syote)
      --
      (u/click "[data-cy='oma-valinta'] button")
      (u/click "[data-cy='oma-valinta'] .harja-alasvetolistaitemi:nth-child(3) > span > a")
      --
      (is (= "C" (valinta)))
      (u/click "[data-cy='ui-komponenttien-tarkastelu-oma-syote-valinta']")
      --
      (is (= "C" (valinta))))))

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
  (let [syote "{:formaattiversio \"1.0.0\" :puu [{:komponentti :pino :lapset [{:komponentti :lomake :asetukset {:otsikko \"A\"} :lapset [{:komponentti :kenttaryhma :asetukset {:otsikko \"Kenttä A\" :ohje \"Ohje A\"} :lapset [{:komponentti :tekstikentta}]}]} {:komponentti :lomake :asetukset {:otsikko \"B\"} :lapset [{:komponentti :kenttaryhma :asetukset {:otsikko \"Kenttä B\" :ohje \"Ohje B\"} :lapset [{:komponentti :tekstikentta}]}]}]}]}"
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
  (let [syote-a "{:formaattiversio \"1.0.0\" :puu [{:komponentti :pino :lapset [{:komponentti :livi-pudotusvalikko :asetukset {:otsikko \"Valinta\" :valinnat [{:arvo :a :nimi \"A\"} {:arvo :b :nimi \"B\"} {:arvo :c :nimi \"C\"}] :valinta {:arvo :a :nimi \"A\"} :optiot {:data-cy \"simulaattori-valinta\"}}}]}]}"
        syote-a-uudelleenmuotoiltu "{:formaattiversio \"1.0.0\"
 :puu [{:komponentti :pino
        :lapset [{:komponentti :livi-pudotusvalikko
                  :asetukset {:otsikko \"Valinta\"
                              :valinnat [{:arvo :a :nimi \"A\"} {:arvo :b :nimi \"B\"} {:arvo :c :nimi \"C\"}]
                              :valinta {:arvo :a :nimi \"A\"}
                              :optiot {:data-cy \"simulaattori-valinta\"}}}]}]}"
        syote-b "{:formaattiversio \"1.0.0\" :puu [{:komponentti :pino :lapset [{:komponentti :livi-pudotusvalikko :asetukset {:otsikko \"Valinta\" :valinnat [{:arvo :a :nimi \"A\"} {:arvo :b :nimi \"B\"} {:arvo :c :nimi \"C\"}] :valinta {:arvo :b :nimi \"B\"} :optiot {:data-cy \"simulaattori-valinta\"}}}]}]}"
        valinta #(u/text "[data-cy='simulaattori-valinta'] .valittu")]
    (simulaattori/valitse-esimerkki! :oma-syote)
    (komponenttitesti
      [nakyma/ui-komponenttien-tarkastelu]
      (u/click "[data-cy='ui-komponenttien-tarkastelu-simulaattori-valinta']")
      --
      (u/change "#ui-simulaattori-syote" syote-a)
      --
      (is (= "A" (valinta)))
      (u/click "[data-cy='simulaattori-valinta'] button")
      (u/click "[data-cy='simulaattori-valinta'] .harja-alasvetolistaitemi:nth-child(3) > span > a")
      --
      (is (= "C" (valinta)))
      (u/change "#ui-simulaattori-syote" syote-a-uudelleenmuotoiltu)
      --
      (is (= "C" (valinta)))
      (u/change "#ui-simulaattori-syote" syote-b)
      --
      (is (= "B" (valinta))))))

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
