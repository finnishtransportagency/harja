(ns harja.ui.perus.sanasto-test
  (:require [clojure.test :refer [deftest is testing]]
            [harja.ui.perus.sanasto :as sanasto]))

(deftest luokat-validoi-ja-kayttaa-oletusta
  (testing "jaettu luokka käyttää oletusta"
    (is (= "ui-vali-keski" (sanasto/luokat :vali)))
    (is (= "ui-sivuleveys-suuri" (sanasto/luokat :sivuleveys)))
    (is (= "ui-savy-ei ui-kenttaleveys-taysi"
           (sanasto/luokat {:savy :savy :leveys :kenttaleveys} {}))))
  (testing "annetun arvon luokka palautetaan"
    (is (= "ui-vali-pieni" (sanasto/luokat :vali :pieni)))
    (is (= "ui-sailio-leveys-keski"
           (sanasto/luokat "ui-sailio-leveys" :sivuleveys :keski)))
    (is (= "ui-savy-info ui-kenttaleveys-pieni"
           (sanasto/luokat {:savy :savy :leveys :kenttaleveys}
             {:savy :info :leveys :pieni})))
    (is (= "ui-kenttaleveys-sisalto"
           (sanasto/luokat :kenttaleveys :sisalto))))
  (testing "tuntematon sanasto tai arvo hylätään"
    (is (thrown? #?(:clj AssertionError :cljs js/Error)
          (sanasto/luokat :vali :massiivinen)))
    (is (thrown? #?(:clj AssertionError :cljs js/Error)
          (sanasto/luokat :tuntematon :pieni)))
    (is (thrown? #?(:clj AssertionError :cljs js/Error)
          (sanasto/luokat {:savy :savy} {:savy :ei-tama})))))

(deftest nappivariantti-johtaa-nykyiset-nappiluokat
  (testing "kaikki kuusi varianttia kääntyvät nykyisiksi nappiluokiksi"
    (is (= {:ensisijainen "nappi-ensisijainen"
            :toissijainen "nappi-toissijainen"
            :reunaton "nappi-reunaton"
            :myonteinen "nappi-myonteinen"
            :kielteinen "nappi-kielteinen"
            :varoitus "nappi-varoitus"}
          (into {}
            (map (fn [variantti]
                   [variantti (sanasto/luokat "nappi" :nappivariantti variantti)]))
            (get-in sanasto/sanastot [:nappivariantti :arvot])))))
  (testing "tuntematon variantti hylätään"
    (is (thrown? #?(:clj AssertionError :cljs js/Error)
          (sanasto/luokat "nappi" :nappivariantti :pilla)))))

(deftest savy-ja-kenttaleveys-sanastot
  (is (= {:arvot #{:ei :neutraali :info :varoitus :onnistui :virhe}
          :oletus :ei}
        (:savy sanasto/sanastot)))
  (is (= {:arvot #{:pieni :keski :suuri :taysi}
          :oletus :suuri}
        (:sivuleveys sanasto/sanastot)))
  (is (= {:arvot #{:pieni :keski :suuri :taysi :sisalto}
          :oletus :taysi}
        (:kenttaleveys sanasto/sanastot)))
  (is (= {:arvot #{:alku :keskelle :loppu}
          :oletus :alku}
        (:tekstintasaus sanasto/sanastot)))
  (is (= {:arvot #{:perus :alaotsikko}
          :oletus :perus}
        (:tekstityyli sanasto/sanastot)))
  (is (= {:arvot #{:pilleri :tunniste}
          :oletus :pilleri}
        (:merkkimuoto sanasto/sanastot)))
  (is (= {:arvot #{:tasainen :2-1 :7-5 :5-7}
          :oletus :tasainen}
        (:ruudukkojako sanasto/sanastot))))

(deftest sanastovariaatio-ohjaimet-ovat-vakaita
  (is (= [{:asetus :leveys
           :sanasto :kenttaleveys
           :arvot [:keski :pieni :sisalto :suuri :taysi]
           :oletus :taysi}
          {:asetus :savy
           :sanasto :savy
           :arvot [:ei :info :neutraali :onnistui :varoitus :virhe]
           :oletus :ei}]
        (sanasto/variaatiot {:savy :savy :leveys :kenttaleveys})))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (sanasto/variaatiot {:leveys :tuntematon}))))
