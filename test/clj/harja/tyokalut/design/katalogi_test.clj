(ns harja.tyokalut.design.katalogi-test
  (:require [clojure.edn :as edn]
            [clojure.java.shell :as sh]
            [clojure.string :as str]
            [clojure.test :refer [deftest is]]
            [harja.tyokalut.design.generoi :as generoi]
            [harja.tyokalut.design.katalogi :as katalogi]))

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

(deftest generoitu-katalogi-sisaltaa-perusgridin-anatomian
  (let [katalogi (edn/read-string (get (generoi/tuotokset) katalogi/katalogi-polku))
        grid (some #(when (= :perusgrid (:id %)) %) (:komponentit katalogi))]
    (is (= #{:otsikkorivi :datarivi :solu} (set (keys (get-in grid [:anatomia :osat])))))
    (is (not-any? :anatomia (remove #(= :perusgrid (:id %)) (:komponentit katalogi))))))

(deftest generoitu-katalogi-kertoo-perusgridin-euroarvojen-muotoilun-ehdon
  (let [katalogi (edn/read-string (get (generoi/tuotokset) katalogi/katalogi-polku))
        perusgrid (some #(when (= :perusgrid (:id %)) %) (:komponentit katalogi))
        kuvaus (get-in perusgrid [:asetukset :sarakkeet :alkio :avaimet :tyyppi :kuvaus])]
    (is (and (string? kuvaus) (str/includes? kuvaus ":euro") (str/includes? kuvaus ":leveys")))))

(deftest laskettu-tunniste-kuvaa-katalogin-sisaltoa
  (let [sisalto (get (katalogi/edn-tuotokset) katalogi/katalogi-polku)
        katalogi (edn/read-string sisalto)
        tunniste (katalogi/sisaltotunniste katalogi)]
    (is (not (contains? katalogi :sisaltotunniste)))
    (is (not (contains? katalogi :julkaisuversio)))
    (is (= tunniste (katalogi/sisaltotunniste (edn/read-string sisalto))))
    (is (= tunniste (str "sha256:" (katalogi/sha256 sisalto))))
    (is (not= tunniste (katalogi/sisaltotunniste (assoc katalogi :esimerkki "muutos"))))))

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
