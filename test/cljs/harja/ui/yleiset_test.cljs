(ns harja.ui.yleiset-test
  (:require [cljs.test :as t :refer-macros [deftest is]]
            [harja.testutils.shared-testutils :as u]
            [harja.ui.yleiset :as yleiset])
  (:require-macros [harja.testutils.macros :refer [komponenttitesti]]))

(t/use-fixtures :each u/komponentti-fixture)

(deftest pudotusvalikon-otsikko-ja-arvo-ovat-saavutettavia
  (komponenttitesti
    [:div
     [yleiset/pudotusvalikko "Aktiivisuus"
      {:elementin-id "aktiivisuus-1"
       :valinta :aktiiviset
       :format-fn #(get {:aktiiviset "Aktiiviset"} %)
       :valitse-fn identity}
      [:aktiiviset :kaikki]]
     [yleiset/pudotusvalikko "Tila"
      {:elementin-id "tila-1"
       :valinta :avoin
       :format-fn #(get {:avoin "Avoin"} %)
       :valitse-fn identity}
      [:avoin :suljettu]]]
    (let [aktiivisuus (u/sel1 "#aktiivisuus-1")
          tila (u/sel1 "#tila-1")]
      (is (= "aktiivisuus-1-label aktiivisuus-1-value"
             (.getAttribute aktiivisuus "aria-labelledby")))
      (is (= "tila-1-label tila-1-value"
             (.getAttribute tila "aria-labelledby")))
      (is (= "Aktiiviset" (u/text "#aktiivisuus-1-value")))
      (is (= "Avoin" (u/text "#tila-1-value")))
      (is (= 2 (count (u/sel "button[aria-labelledby]")))))))
