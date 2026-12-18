(ns harja.tyokalut.design.vie-test
  (:require [clojure.java.io :as io]
            [clojure.test :refer [deftest is testing]]
            [harja.tyokalut.design.vie :as vie]))

(defn- tmp-hakemisto []
  (doto (java.io.File/createTempFile "vie" "") .delete))

(deftest argumentit-parsitaan
  (testing "pelkkä hakemisto käyttää oletus-URL:ia"
    (is (= {:hakemisto "/tmp/x" :url "http://localhost:3001"} (vie/parsi-argumentit ["/tmp/x"]))))
  (testing "--url ohittaa oletuksen"
    (is (= {:hakemisto "/tmp/x" :url "http://localhost:4000"}
           (vie/parsi-argumentit ["/tmp/x" "--url" "http://localhost:4000"]))))
  (testing "virheelliset argumentit"
    (is (:virhe (vie/parsi-argumentit [])))
    (is (:virhe (vie/parsi-argumentit ["/tmp/x" "--url"])))
    (is (:virhe (vie/parsi-argumentit ["/tmp/x" "--tuntematon" "a"])))))

(deftest tuloshakemisto-ei-saa-olla-repositoriossa
  (is (re-find #"repositorion ulkopuolella" (:virhe (vie/tarkista-tuloshakemisto "." "./tmp-vienti")))))

(deftest tuloshakemisto-ei-ylikirjoita-vierasta-sisaltoa
  (let [out (tmp-hakemisto)]
    (.mkdirs out)
    (spit (io/file out "oma-tiedosto.txt") "tärkeä")
    (is (re-find #"ei ole viennin tuottama" (:virhe (vie/tarkista-tuloshakemisto "." (str out)))))
    (is (.exists (io/file out "oma-tiedosto.txt")))))

(deftest tuloshakemisto-hyvaksytaan-kun-uusi-tyhja-tai-viennin-tuottama
  (let [out (tmp-hakemisto)]
    (is (nil? (:virhe (vie/tarkista-tuloshakemisto "." (str out)))))
    (.mkdirs (io/file out "raaka"))
    (spit (io/file out "manifesti.json") "{}")
    (is (nil? (:virhe (vie/tarkista-tuloshakemisto "." (str out)))))))

(deftest siivous-poistaa-vanhat-tuotokset-mutta-ei-muuta
  (let [out (tmp-hakemisto)]
    (.mkdirs (io/file out "raaka"))
    (spit (io/file out "raaka" "000-vanha.json") "{}")
    (spit (io/file out "komponentit.html") "vanha")
    (vie/siivoa! (str out))
    (is (not (.exists (io/file out "raaka"))))
    (is (not (.exists (io/file out "komponentit.html"))))))

(deftest tuonti-vihje-sisaltaa-polut
  (is (re-find #"openpencil import /tmp/x/komponentit.html --components" (vie/tuontikomento "/tmp/x"))))

(deftest cypress-komento-saa-url-specin-ja-tuloshakemiston
  (let [{:keys [komento ymparisto]} (vie/cypress-komento "http://localhost:3001" "/tmp/x")]
    (is (some #{"--spec"} komento))
    (is (some #(re-find #"baseUrl=http://localhost:3001" %) komento))
    (is (= "/tmp/x" (get ymparisto "CYPRESS_KOMPONENTTIVIENTI_OUT")))))
