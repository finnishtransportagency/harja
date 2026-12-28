(ns harja.domain.ajon-kattavuus-test
  (:require [clojure.spec.alpha :as s]
            [clojure.test :refer [deftest is]]
            [harja.domain.ajon-kattavuus :as kattavuus]))

(deftest jaljella-sisaltaa-puuttuvat-ja-vanhentuneet
  (is (= 5 (kattavuus/jaljella {:odotettu 10 :tallennettu 8 :vanhentunut 3})))
  (is (= 2 (kattavuus/jaljella {:odotettu 10 :tallennettu 8 :vanhentunut 0}))))

(deftest yhteenveto-summaa-rivit
  (is (= {:odotettu 6 :tallennettu 5 :vanhentunut 1 :jaljella 2}
         (kattavuus/yhteenveto [{:odotettu 4 :tallennettu 3 :vanhentunut 1}
                                {:odotettu 2 :tallennettu 2 :vanhentunut 0}])))
  (is (= {:odotettu 0 :tallennettu 0 :vanhentunut 0 :jaljella 0}
         (kattavuus/yhteenveto []))))

(deftest rivin-lukumaarien-keskinainen-jarjestys-validoidaan
  (let [rivi {:ryhma-id 1 :ryhma-nimi "A" :odotettu 3 :tallennettu 2 :vanhentunut 1}]
    (is (s/valid? ::kattavuus/rivi rivi))
    (is (not (s/valid? ::kattavuus/rivi (assoc rivi :tallennettu 4))))
    (is (not (s/valid? ::kattavuus/rivi (assoc rivi :vanhentunut 3))))
    (is (not (s/valid? ::kattavuus/rivi (assoc rivi :vanhentunut nil))))))
