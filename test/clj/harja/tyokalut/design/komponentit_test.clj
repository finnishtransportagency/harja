(ns harja.tyokalut.design.komponentit-test
  (:require [cheshire.core]
            [clojure.edn]
            [clojure.test :refer [deftest is testing]]
            [clojure.walk :as walk]
            [harja.tyokalut.design.komponentit :as komponenttirekisteri]))

(defn- funktio-loytyy? [arvo]
  (let [loydetty (atom false)]
    (walk/postwalk (fn [x] (when (fn? x) (reset! loydetty true)) x) arvo)
    @loydetty))

(deftest muotoile-palauttaa-kaikki-ilman-funktioita
  (testing "Ilman suodattimia tulos sisältää kaikki komponentit ilman funktioita"
    (let [{:keys [tulos virhe]} (komponenttirekisteri/muotoile {})]
      (is (nil? virhe))
      (is (= (count (komponenttirekisteri/hae-kaikki)) (count tulos)))
      (is (every? #(contains? % :ankkuri) tulos))
      (is (every? #(contains? % :asetukset) tulos))
      (is (not (funktio-loytyy? tulos))))))

(deftest muotoile-sisaltaa-esimerkkisivut
  (let [{:keys [esimerkit]} (komponenttirekisteri/muotoile {})]
    (is (seq esimerkit))
    (is (every? #(contains? % :puu) esimerkit))
    (is (some #(= :pilotti-raportti (:id %)) esimerkit))))

(deftest muotoile-suodattaa-id-ja-ryhma
  (testing "Id-suodatin palauttaa vain yhden komponentin"
    (let [{:keys [tulos] :as vastaus} (komponenttirekisteri/muotoile {:id :nappi})]
      (is (= [:nappi] (map :id tulos)))
      (is (not (contains? vastaus :esimerkit)))))
  (testing "Ryhmä-suodatin palauttaa vain ryhmän komponentit"
    (let [{:keys [tulos] :as vastaus} (komponenttirekisteri/muotoile {:ryhma :lomakkeet})]
      (is (seq tulos))
      (is (every? #(= :lomakkeet (:ryhma %)) tulos))
      (is (not (contains? vastaus :esimerkit))))))

(deftest muotoile-tuntematon-id-antaa-virheen
  (testing "Tuntematon id palauttaa virheen eikä tulosta"
    (let [{:keys [tulos virhe]} (komponenttirekisteri/muotoile {:id :ei-ole})]
      (is (nil? tulos))
      (is (re-find #"ei-ole" virhe)))))

(deftest parsi-argumentit-muuttaa-avain-arvo-parit
  (testing "Komentoriviargumentit muuttuvat suodattimiksi"
    (is (= {:id :nappi} (komponenttirekisteri/parsi-argumentit [":id" "nappi"])))
    (is (= {:ryhma :lomakkeet} (komponenttirekisteri/parsi-argumentit [":ryhma" "lomakkeet"])))))

(deftest tulos-sisaltaa-komponentin-kutsuun-tarvittavat-tiedot
  (let [{:keys [tulos]} (komponenttirekisteri/muotoile {:id :nappi})
        nappi (first tulos)]
    (is (= "harja.ui.napit/nappi" (:funktio nappi)))
    (is (= "Nappi" (:nimi nappi)))
    (is (string? (:kuvaus nappi)))))

(deftest tulos-sisaltaa-variantit-ja-bootstrap-luokat
  (is (seq (:variantit (first (:tulos (komponenttirekisteri/muotoile {:id :viesti}))))))
  (is (seq (:bootstrap-luokat (first (:tulos (komponenttirekisteri/muotoile {:id :modal})))))))

(deftest tuntematon-ryhma-antaa-virheen
  (is (re-find #"ei-ole" (:virhe (komponenttirekisteri/muotoile {:ryhma :ei-ole})))))

(deftest virheelliset-argumentit-tunnistetaan
  (testing "tuntematon suodatin"
    (is (re-find #":foo" (komponenttirekisteri/tarkista-argumentit [":foo" "bar"]))))
  (testing "pariton argumenttimäärä"
    (is (some? (komponenttirekisteri/tarkista-argumentit [":id"]))))
  (testing "kelvolliset argumentit ja ei argumentteja"
    (is (nil? (komponenttirekisteri/tarkista-argumentit [":id" "nappi"])))
    (is (nil? (komponenttirekisteri/tarkista-argumentit [])))))

(def ^:private manifesti
  {:commit "abc1234567"
   :komponentit [{:id "nappi" :nimi "Nappi" :virhe nil :leveys 100.5 :korkeus 40
                  :varoitukset ["w"] :arviot [{:tyyppi "radio"}]}]})

(deftest visuaali-liitetaan-id-lla-ja-puuttuva-on-nil
  (let [{:keys [tulos puuttuu]} (komponenttirekisteri/liita-visuaali
                                  (:tulos (komponenttirekisteri/muotoile {:ryhma :lomakkeet})) manifesti)
        nappi (first (:tulos (komponenttirekisteri/liita-visuaali
                               (:tulos (komponenttirekisteri/muotoile {:id :nappi})) manifesti)))]
    (is (= {:kerros "nappi" :leveys 100.5 :korkeus 40 :varoitukset ["w"] :arviot [{:tyyppi "radio"}]}
           (:visuaali nappi)))
    (is (every? #(contains? % :visuaali) tulos))
    (is (every? nil? (map :visuaali tulos)))
    (is (seq puuttuu))))

(deftest vanhentunut-vienti-tunnistetaan-commitista
  (is (nil? (komponenttirekisteri/vanhentunut-varoitus manifesti "abc1234567")))
  (is (re-find #"vienti on vanhentunut" (komponenttirekisteri/vanhentunut-varoitus manifesti "def9999999")))
  (is (re-find #"vienti on vanhentunut" (komponenttirekisteri/vanhentunut-varoitus {} "def9999999"))))

(deftest visuaali-lippu-irrotetaan-argumenteista
  (is (= {:argumentit [":id" "nappi"] :visuaali "/tmp/x"}
         (komponenttirekisteri/erota-visuaali [":id" "nappi" "--visuaali" "/tmp/x"])))
  (is (= {:argumentit [":id" "nappi"]} (komponenttirekisteri/erota-visuaali [":id" "nappi"])))
  (is (:virhe (komponenttirekisteri/erota-visuaali ["--visuaali"]))))

(deftest suorita-visuaalilla-ilman-manifestia-on-kayttovirhe
  (let [{:keys [koodi stderr]} (komponenttirekisteri/suorita [":id" "nappi" "--visuaali" "/tmp/ei-ole-olemassa-vienti"])]
    (is (= 2 koodi))
    (is (re-find #"manifesti.json" stderr))))

(deftest suorita-visuaalilla-liittaa-tiedot-ja-varoittaa-puuttuvasta
  (let [out (doto (java.io.File/createTempFile "vis" "") .delete)]
    (.mkdirs out)
    (spit (java.io.File. out "manifesti.json") (cheshire.core/generate-string manifesti))
    (let [{:keys [koodi stdout stderr]} (komponenttirekisteri/suorita [":id" "nappi" "--visuaali" (str out)])
          tulos (clojure.edn/read-string stdout)]
      (is (= 0 koodi))
      (is (= "nappi" (get-in tulos [:komponentit 0 :visuaali :kerros])))
      (is (re-find #"vienti on vanhentunut" stderr)))))

(deftest ilman-visuaali-lippua-tulos-ei-sisalla-visuaalia
  (let [{:keys [stdout]} (komponenttirekisteri/suorita [":id" "nappi"])]
    (is (not (re-find #":visuaali" stdout)))))
