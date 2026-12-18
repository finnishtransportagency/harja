(ns harja.views.hallinta.ui-komponenttien-tarkastelu-nakyma-test
  (:require [cljs.test :as t :refer-macros [deftest is]]
            [harja.testutils.shared-testutils :as u]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu-nakyma :as nakyma]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.simulaattori :as simulaattori])
  (:require-macros [harja.testutils.macros :refer [komponenttitesti]]))

(t/use-fixtures :each u/komponentti-fixture)

(deftest omaan-sisaltoon-siirtyminen-sailyttaa-syotteen
  (simulaattori/valitse-esimerkki! :lomake-perus)
  (komponenttitesti
    [nakyma/ui-komponenttien-tarkastelu]
    (u/click "[data-cy='ui-komponenttien-tarkastelu-simulaattori-valinta']")
    --
    (let [syote (u/sel1 "#ui-simulaattori-syote")
          muokattu "{:oma-syote true}"]
      (u/change syote muokattu)
      --
      (u/click "[data-cy='ui-komponenttien-tarkastelu-oma-syote-valinta']")
      --
      (is (= muokattu (.-value (u/sel1 "#ui-simulaattori-syote")))))))
