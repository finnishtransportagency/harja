(ns harja.tyokalut.design.katalogi-test
  (:require [cheshire.core :as json]
            [clojure.java.shell :as sh]
            [clojure.test :refer [deftest is]]
            [harja.tyokalut.design.generoi :as generoi]
            [harja.tyokalut.design.katalogi :as katalogi]
            [harja.ui.perus.design-sopimus :as ds]))

(defn- tmp-polku []
  (str (.toString (java.nio.file.Files/createTempDirectory "design-katalogi" (make-array java.nio.file.attribute.FileAttribute 0)))
    "/ulos/katalogi.json"))

(deftest export-on-deterministinen-ja-kirjoittaa-valittuun-tiedostoon
  (let [tuotokset (generoi/tuotokset)
        ensimmainen (katalogi/suorita tuotokset nil)
        toinen (katalogi/suorita tuotokset nil)
        polku (tmp-polku)]
    (is (= 0 (:koodi ensimmainen)))
    (is (= (:viesti ensimmainen) (:viesti toinen) (get tuotokset katalogi/katalogi-polku)))
    (is (= 0 (:koodi (katalogi/suorita tuotokset polku))))
    (is (= (:viesti ensimmainen) (slurp polku)))))

(deftest export-komennon-stdout-on-katalogin-json
  (let [{:keys [exit out err]} (sh/sh "lein" "design" "katalogi"
                                  :env (dissoc (into {} (System/getenv)) "CLASSPATH"))]
    (is (= 0 exit))
    (is (= "" err))
    (is (= (slurp katalogi/katalogi-polku) out))
    (is (map? (json/parse-string out)))))

(deftest exportin-tunniste-kuvaa-katalogia-ilman-itseaan
  (let [sisalto (get (katalogi/json-tuotokset) katalogi/katalogi-polku)
        katalogi (json/parse-string sisalto)]
    (is (= (get katalogi "sisaltotunniste")
           (str "sha256:" (katalogi/sha256 (katalogi/json-teksti (dissoc katalogi "sisaltotunniste"))))))
    (is (not (contains? katalogi "julkaisuversio")))
    (let [muutettu (assoc (ds/katalogi) "esimerkki" "muutos")
          toinen (with-redefs [ds/katalogi (constantly muutettu)]
                   (json/parse-string (get (katalogi/json-tuotokset) katalogi/katalogi-polku)))]
      (is (not= (get katalogi "sisaltotunniste") (get toinen "sisaltotunniste"))))))

(deftest json-serialisointi-on-kanoninen
  (let [a (array-map "ö" [1 -2 nil true] "a" {"z" "ääni\n" "b" 123})
        b (array-map "a" (array-map "b" 123 "z" "ääni\n") "ö" [1 -2 nil true])]
    (is (= (katalogi/json-teksti a) (katalogi/json-teksti b)))
    (is (= a (json/parse-string (katalogi/json-teksti a))))
    (is (thrown? Exception (katalogi/json-teksti 1.5)))))

(deftest json-tuotokset-sisaltavat-vain-katalogin
  (let [tuotokset (katalogi/json-tuotokset)]
    (is (= #{katalogi/katalogi-polku} (set (keys tuotokset))))
    (is (= tuotokset (katalogi/json-tuotokset)))))
