(ns harja.ui.perus.esikatselu-test
  "Jokaisesta komponentista pitää olla yksi esikatselu
  Testi tarkistaa sen laskemalla komponentin register!-kutsut"
  (:require [clojure.set :as set]
            [clojure.test :refer [deftest is testing]]

            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.ui.perus.esikatselut :as esikatselut]
            [harja.ui.perus.esimerkkisivut :as esimerkkisivut]))

(defn- esimerkkisivujen-komponentit []
  (->> esimerkkisivut/esimerkkisivut
    (mapcat :puu)
    (tree-seq #(or (sequential? %) (map? %))
      #(if (map? %)
         (:lapset %)
         (seq %)))
    (keep :komponentti)
    set))

(deftest jokaisella-komponentilla-on-tasan-yksi-esikatselu
  (let [rekisteroinnit (group-by :id esikatselut/rekisteroinnit)]
    (is (= (set (map :id rekisteri/komponentit)) (set (keys rekisteroinnit))))
    (doseq [[id kutsut] rekisteroinnit]
      (testing (str id)
        (is (= 1 (count kutsut)) "Esikatselu pitää rekisteröidä täsmälleen kerran.")
        (is (some? (:esikatselu (first kutsut))) "Esikatselufunktio puuttuu.")))))

(deftest jokaisella-renderoijalla-on-esimerkkisivu
  (let [renderoitavat esikatselut/renderoitavat
        esimerkeissa (esimerkkisivujen-komponentit)]
    (is (empty? (set/difference renderoitavat esimerkeissa))
      (str "Renderöijillä ei ole esimerkkisivua: "
        (sort (set/difference renderoitavat esimerkeissa))))
    (is (empty? (set/difference esimerkeissa renderoitavat))
      (str "Esimerkkisivun komponenteilla ei ole :renderoi-rekisteröintiä: "
        (sort (set/difference esimerkeissa renderoitavat))))))
