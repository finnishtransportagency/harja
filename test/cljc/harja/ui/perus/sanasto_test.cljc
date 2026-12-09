(ns harja.ui.perus.sanasto-test
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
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
         (select-keys (:savy sanasto/sanastot) [:arvot :oletus])))
  (is (= {:arvot #{:pieni :keski :suuri :taysi}
          :oletus :suuri}
         (select-keys (:sivuleveys sanasto/sanastot) [:arvot :oletus])))
  (is (= {:arvot #{:pieni :keski :suuri :taysi :sisalto}
          :oletus :taysi}
         (select-keys (:kenttaleveys sanasto/sanastot) [:arvot :oletus])))
  (is (= {:arvot #{:alku :keskelle :loppu}
          :oletus :alku}
         (select-keys (:tekstintasaus sanasto/sanastot) [:arvot :oletus])))
  (is (= {:arvot #{:perus :alaotsikko}
          :oletus :perus}
         (select-keys (:tekstityyli sanasto/sanastot) [:arvot :oletus])))
  (is (= {:arvot #{:pilleri :tunniste}
          :oletus :pilleri}
         (select-keys (:merkkimuoto sanasto/sanastot) [:arvot :oletus])))
  (is (= {:arvot #{:tasainen :2-1 :7-5 :5-7}
          :oletus :tasainen}
         (select-keys (:ruudukkojako sanasto/sanastot) [:arvot :oletus]))))

(deftest reuna-sanasto-on-jaettu-savysta-erillinen
  (is (= {:arvot #{:ei :neutraali :info :varoitus :onnistui :virhe}
          :oletus :ei
          :less "sanasto.less"}
         (select-keys (:reuna sanasto/sanastot) [:arvot :oletus :less])))
  (is (= "ui-reuna-info" (sanasto/luokat :reuna :info)))
  (is (= "ui-reuna-ei" (sanasto/luokat :reuna)))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (sanasto/luokat :reuna :pilla))))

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

(deftest sanastoilla-on-metadata
  (doseq [[nimi {:keys [arvot oletus kuvaus omistaja less]}] sanasto/sanastot]
    (testing (str nimi)
      (is (string? kuvaus) "kuvaus on merkkijono")
      (is (not (str/blank? kuvaus)) "kuvaus ei ole tyhjä")
      (is (keyword? omistaja) "omistaja on avainsana")
      (is (and (string? less) (not (str/blank? less))) "less on tiedostonimi")
      (is (contains? arvot oletus) "oletus kuuluu arvoihin"))))

(deftest vaaka-tasaukset-ovat-sanastoja
  (is (= {:arvot #{:alku :keskelle :loppu :valiin}
          :oletus :alku
          :less "sanasto.less"}
         (select-keys (:paatasaus sanasto/sanastot) [:arvot :oletus :less])))
  (is (= {:arvot #{:alku :keskelle :loppu :venyta}
          :oletus :keskelle
          :less "sanasto.less"}
         (select-keys (:ristitasaus sanasto/sanastot) [:arvot :oletus :less])))
  (is (= "ui-paatasaus-valiin" (sanasto/luokat :paatasaus :valiin)))
  (is (= "ui-ristitasaus-venyta" (sanasto/luokat :ristitasaus :venyta)))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (sanasto/luokat :paatasaus :venyta))))

(deftest otsikkoleveys-on-sanasto
  (testing "tietolistan otsikkoleveys käyttää sanastoa, oletus keski"
    (is (= {:arvot #{:pieni :keski :suuri} :oletus :keski}
           (select-keys (get sanasto/sanastot :otsikkoleveys) [:arvot :oletus])))
    (is (= "ui-otsikkoleveys-suuri" (sanasto/luokat "ui-otsikkoleveys" :otsikkoleveys :suuri)))))
