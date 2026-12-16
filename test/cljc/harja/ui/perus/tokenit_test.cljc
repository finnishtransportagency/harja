(ns harja.ui.perus.tokenit-test
  (:require [clojure.test :refer [deftest is testing]]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.tokenit :as tokenit]))

(deftest nykyiset-tokenit-ovat-kelvolliset
  (is (= [] (tokenit/validoi))))

(deftest primitiivit-tuottavat-less-arvot
  (is (= {"valistys-4" "0.25rem" "valistys-8" "0.5rem" "valistys-12" "0.75rem" "valistys-16" "1rem"
          "valistys-24" "1.5rem" "valistys-32" "2rem" "valistys-48" "3rem"
          "gray25" "#191919" "gray240" "#F0F0F0"}
         (into {} (map (fn [[_ {:keys [less] :as t}]] [less (tokenit/arvo-merkkijono t)]))
               tokenit/primitiivit))))

(deftest ratkaisu-ja-viittaukset
  (testing "semanttinen viittaus ratkeaa primitiiviin"
    (is (= "1rem" (tokenit/arvo-merkkijono (:token (tokenit/ratkaise :vali-keski)))))
    (is (= "#F0F0F0" (tokenit/arvo-merkkijono (:token (tokenit/ratkaise :savy-neutraali-tausta))))))
  (testing "tuntematon viittaus hylätään"
    (is (= {:virhe :tuntematon-token :id :ei-ole} (tokenit/ratkaise :ei-ole))))
  (testing "sykli hylätään"
    (is (= :sykli (:virhe (tokenit/ratkaise {} {:a {:viittaus :b} :b {:viittaus :a}} :a))))))

(deftest validointi-hylkaa-virheet
  (let [ok {:mitta-1 {:tyyppi :mitta :arvo "1" :yksikko :rem :less "a"}}
        virheet (fn [p s] (set (map :virhe (tokenit/validoi p s))))]
    (is (= #{} (virheet ok {})))
    (is (= #{:arvo-ei-merkkijono} (virheet {:x {:tyyppi :mitta :arvo 1 :yksikko :rem :less "a"}} {})))
    (is (= #{:yksikko} (virheet {:x {:tyyppi :mitta :arvo "1" :yksikko :px :less "a"}} {})))
    (is (= #{:varin-muoto} (virheet {:x {:tyyppi :vari :arvo "#fff" :less "a"}} {})))
    (is (= #{:less-duplikaatti} (virheet (assoc ok :y (:mitta-1 ok)) {})))
    (is (= #{:tuntematon-token} (virheet ok {:s {:tyyppi :mitta :viittaus :ei-ole}})))
    (is (= #{:tyyppi-ei-vastaa} (virheet ok {:s {:tyyppi :vari :viittaus :mitta-1}})))
    (is (= #{:sykli} (virheet ok {:a {:tyyppi :mitta :viittaus :b} :b {:tyyppi :mitta :viittaus :a}})))))

(deftest generointi-on-deterministinen
  (is (= (tokenit/less-tiedosto) (tokenit/less-tiedosto)))
  (is (= ["@gray240: #F0F0F0;" "@gray25: #191919;" "@valistys-12: 0.75rem;" "@valistys-16: 1rem;"
          "@valistys-24: 1.5rem;" "@valistys-32: 2rem;" "@valistys-4: 0.25rem;" "@valistys-48: 3rem;"
          "@valistys-8: 0.5rem;"]
         (tokenit/less-rivit))
      "rivit tunnuksen mukaisessa järjestyksessä")
  (is (every? #(.startsWith ^String % "//") (take 3 (clojure.string/split-lines (tokenit/less-tiedosto)))))
  (is (= 12 (count (clojure.string/split-lines (tokenit/less-tiedosto)))))
  (is (= "@valistys-16: 1rem;" (some #{"@valistys-16: 1rem;"} (tokenit/less-rivit)))))

(deftest sanaston-sidonnat-vastaavat-semanttisia-tokeneita
  (let [sidonnat (merge (get-in sanasto/sanastot [:vali :sidonnat])
                        (get-in sanasto/sanastot [:sisennys :sidonnat])
                        (into {}
                              (mapcat seq (vals (get-in sanasto/sanastot [:savy :sidonnat])))))
        odotetut-primitiivit {:vali-minimi :mitta-4
                              :vali-pieni :mitta-8
                              :vali-keski :mitta-16
                              :vali-suuri :mitta-24
                              :vali-keskipieni :mitta-12
                              :vali-erittain-suuri :mitta-32
                              :vali-valtava :mitta-48
                              :savy-neutraali-tausta :harmaa-240
                              :savy-neutraali-teksti :harmaa-25}]
    (is (= (set (keys odotetut-primitiivit)) (set (vals sidonnat))))
    (doseq [[sanaston-arvo semanttinen] sidonnat]
      (testing (str sanaston-arvo " -> " semanttinen)
        (is (= (get odotetut-primitiivit semanttinen)
               (:id (tokenit/ratkaise semanttinen))))))
    (testing "vali-sidonnat kattavat koko asteikon"
      (is (= (set (get-in sanasto/sanastot [:vali :arvot]))
             (set (keys (get-in sanasto/sanastot [:vali :sidonnat]))))))))
