(ns harja.tyokalut.design.katalogi-test
  (:require [clojure.edn :as edn]
            [clojure.java.shell :as sh]
            [clojure.test :refer [deftest is]]
            [harja.tyokalut.design.generoi :as generoi]
            [harja.tyokalut.design.katalogi :as katalogi]
            [harja.ui.perus.design-sopimus :as ds]))

(defn- tmp-polku []
  (str (.toString (java.nio.file.Files/createTempDirectory "design-katalogi" (make-array java.nio.file.attribute.FileAttribute 0)))
    "/ulos/katalogi.edn"))

(deftest export-on-deterministinen-ja-kirjoittaa-valittuun-tiedostoon
  (let [tuotokset (generoi/tuotokset)
        ensimmainen (katalogi/suorita tuotokset nil)
        toinen (katalogi/suorita tuotokset nil)
        polku (tmp-polku)]
    (is (= 0 (:koodi ensimmainen)))
    (is (= (:viesti ensimmainen) (:viesti toinen) (get tuotokset katalogi/katalogi-polku)))
    (is (= 0 (:koodi (katalogi/suorita tuotokset polku))))
    (is (= (:viesti ensimmainen) (slurp polku)))))

(deftest export-komennon-stdout-on-katalogin-edn
  (let [{:keys [exit out err]} (sh/sh "lein" "design" "katalogi"
                                  :env (dissoc (into {} (System/getenv)) "CLASSPATH"))]
    (is (= 0 exit))
    (is (= "" err))
    (is (= (slurp katalogi/katalogi-polku) out))
    (is (map? (edn/read-string out)))))

(deftest exportin-tunniste-kuvaa-katalogia-ilman-itseaan
  (let [sisalto (get (katalogi/edn-tuotokset) katalogi/katalogi-polku)
        katalogi (edn/read-string sisalto)]
    (is (= (get katalogi :sisaltotunniste)
           (str "sha256:" (katalogi/sha256 (katalogi/edn-teksti (dissoc katalogi :sisaltotunniste))))))
    (is (not (contains? katalogi :julkaisuversio)))
    (let [muutettu (assoc (into {} (ds/katalogi)) :esimerkki "muutos")
          toinen (with-redefs [ds/katalogi (constantly muutettu)]
                   (edn/read-string (get (katalogi/edn-tuotokset) katalogi/katalogi-polku)))]
      (is (not= (get katalogi :sisaltotunniste) (get toinen :sisaltotunniste))))))

(deftest edn-serialisointi-on-kanoninen
  (let [a (array-map "ö" [1 -2 nil true] "a" {"z" "ääni\n" "b" 123})
        b (array-map "a" (array-map "b" 123 "z" "ääni\n") "ö" [1 -2 nil true])]
    (is (= (katalogi/edn-teksti a) (katalogi/edn-teksti b)))
    (is (= a (edn/read-string (katalogi/edn-teksti a))))
    (is (thrown? Exception (katalogi/edn-teksti (fn []))))))

(deftest edn-tuotokset-sisaltavat-vain-katalogin
  (let [tuotokset (katalogi/edn-tuotokset)]
    (is (= #{katalogi/katalogi-polku} (set (keys tuotokset))))
    (is (= tuotokset (katalogi/edn-tuotokset)))))
