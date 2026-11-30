(ns harja.ui.perus.sanasto-test
  (:require [clojure.test :refer [deftest is testing]]
            [harja.ui.perus.sanasto :as sanasto]))

(deftest luokat-validoi-ja-kayttaa-oletusta
  (testing "jaettu luokka käyttää oletusta"
    (is (= "ui-vali-keski" (sanasto/luokat :vali)))
    (is (= "ui-sivuleveys-suuri" (sanasto/luokat :sivuleveys))))
  (testing "annetun arvon luokka palautetaan"
    (is (= "ui-vali-pieni" (sanasto/luokat :vali :pieni)))
    (is (= "ui-sailio-leveys-keski"
           (sanasto/luokat "ui-sailio-leveys" :sivuleveys :keski))))
  (testing "tuntematon sanasto tai arvo hylätään"
    (is (thrown? #?(:clj AssertionError :cljs js/Error)
          (sanasto/luokat :vali :massiivinen)))
    (is (thrown? #?(:clj AssertionError :cljs js/Error)
          (sanasto/luokat :tuntematon :pieni)))))
