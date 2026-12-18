(ns harja.tyokalut.design-test
  (:require [cheshire.core :as json]
            [clojure.edn :as edn]
            [clojure.test :refer [deftest is testing]]
            [harja.tyokalut.design :as design]
            [harja.tyokalut.design.generoi :as generoi]
            [harja.tyokalut.design.katalogi :as katalogi]))

(def ^:private kelvollinen
  "{:formaattiversio \"1.0.0\" :julkaisuversio \"0.2.0\" :puu []}")

(def ^:private virheellinen
  "{:formaattiversio \"9\" :puu []}")

(defn- aja [argumentit stdin]
  (design/suorita argumentit stdin))

(deftest ilman-argumentteja-listaa-alikomennot-ja-palauttaa-kaytto-virheen
  (let [{:keys [koodi stdout stderr]} (aja [] (constantly nil))]
    (is (= 2 koodi))
    (is (= "" stdout))
    (doseq [alikomento ["validoi" "ero" "katalogi" "generoi" "komponentit"]]
      (is (re-find (re-pattern alikomento) stderr) (str "Käyttöohjeessa ei ole " alikomento)))))

(deftest tuntematon-alikomento-on-kayttovirhe
  (let [{:keys [koodi stdout stderr]} (aja ["tuntematon"] (constantly nil))]
    (is (= 2 koodi))
    (is (= "" stdout))
    (is (re-find #"validoi" stderr))))

(deftest vanhat-aliakset-eivat-ole-enaa-kaytossa
  (doseq [vanha ["komponenttirekisteri" "design-dokumentti" "design-sopimus" "tokenit"]]
    (is (= 2 (:koodi (aja [vanha] (constantly nil)))) (str "Vanha alias tunnistettiin: " vanha))))

(deftest validoi-vaatii-tasan-yhden-polun
  (is (= 2 (:koodi (aja ["validoi"] (constantly kelvollinen)))))
  (is (= 2 (:koodi (aja ["validoi" "a.json" "b.json"] (constantly kelvollinen))))))

(deftest validoi-esimerkkisivun-erillisella-lipulla
  (let [sivu (pr-str {:id :testi :nimi "Testi" :kuvaus "Esimerkki" :puu []})
        {:keys [koodi stdout]} (aja ["validoi" "--esimerkki" "-"] (constantly sivu))]
    (is (= 0 koodi))
    (is (= [] (:virheet (json/parse-string stdout true))))))

(deftest validoi-virheellisen-dokumentin-on-loydos
  (let [{:keys [koodi stdout stderr]} (aja ["validoi" "-"] (constantly virheellinen))
        raportti (json/parse-string stdout true)]
    (is (= 1 koodi))
    (is (seq (:virheet raportti)))
    (is (re-find #"\S" stderr))))

(deftest validoi-kelvollisen-dokumentin-on-nolla-ja-stdout-json
  (let [{:keys [koodi stdout stderr]} (aja ["validoi" "-"] (constantly kelvollinen))
        raportti (json/parse-string stdout true)]
    (is (= 0 koodi))
    (is (= [] (:virheet raportti)))
    (is (re-find #"OK" stderr))))

(deftest validoi-palauttaa-varoitukset-myos-jsonissa
  (let [teksti (pr-str {:formaattiversio "1.0.0"
                        :puu [{:komponentti :perusgrid
                               :asetukset {:sarakkeet [{:nimi :nimi :otsikko "Nimi"}]
                                           :rivit [{:id 1 :nimi "A"} {:id 1 :nimi "B"}]}}]})
        {:keys [koodi stdout stderr]} (aja ["validoi" "-"] (constantly teksti))
        raportti (json/parse-string stdout true)]
    (is (= 0 koodi))
    (is (= "toistuva-tunniste" (get-in raportti [:varoitukset 0 :koodi])))
    (is (re-find #"toistuva-tunniste" stderr))))

(deftest validoi-hylkaa-json-dokumentin
  (let [json-dokumentti "{\"formaattiversio\":\"1.0.0\",\"puu\":[]}"
        {:keys [koodi stdout]} (aja ["validoi" "-"] (constantly json-dokumentti))
        raportti (json/parse-string stdout true)]
    (is (= 1 koodi))
    (is (some #(= "vaara-formaatti" (:koodi %)) (:virheet raportti)))))

(deftest ero-kirjoittaa-stdoutiin-jsonia
  (let [{:keys [koodi stdout stderr]} (aja ["ero" "-"] (constantly virheellinen))]
    (is (= 1 koodi))
    (is (map? (json/parse-string stdout)))
    (is (= "" stderr))))

(deftest ero-vaarilla-argumenteilla-on-kayttovirhe
  (is (= 2 (:koodi (aja ["ero"] (constantly kelvollinen)))))
  (is (= 2 (:koodi (aja ["ero" "a" "b" "c"] (constantly kelvollinen))))))

(deftest generoi-tarkista-vanhentuneella-tuotoksella-on-loydos
  (with-redefs [generoi/tuotokset (fn [] {"dev-resources/less/muuttujat/tokenit-generoitu.less" "vanha"})]
    (let [{:keys [koodi stdout stderr]} (aja ["generoi" "--tarkista"] (constantly nil))]
      (is (= 1 koodi))
      (is (= "" stdout))
      (is (re-find #"lein design generoi" stderr)))))

(deftest generoi-tarkista-ajantasaisella-tuotoksella-on-nolla
  (let [{:keys [koodi stdout]} (aja ["generoi" "--tarkista"] (constantly nil))]
    (is (= 0 koodi))
    (is (= "" stdout))))

(deftest generoi-kirjoittaa-ja-viesti-menee-stderriin
  (let [kirjoitetut (atom nil)]
    (with-redefs [generoi/kirjoita! (fn [tuotokset] (reset! kirjoitetut tuotokset) ["x"])
                  generoi/tuotokset (fn [] {"x" "y"})]
      (let [{:keys [koodi stdout stderr]} (aja ["generoi"] (constantly nil))]
        (is (= 0 koodi))
        (is (= {"x" "y"} @kirjoitetut))
        (is (= "" stdout))
        (is (re-find #"Kirjoitettu" stderr))))))

(deftest generoi-tuntemattomalla-lipulla-on-kayttovirhe
  (is (= 2 (:koodi (aja ["generoi" "--outo"] (constantly nil))))))

(deftest katalogi-kirjoittaa-stdoutiin-katalogin-ednna
  (let [{:keys [koodi stdout stderr]} (aja ["katalogi"] (constantly nil))]
    (is (= 0 koodi))
    (is (= (slurp katalogi/katalogi-polku) stdout))
    (is (map? (edn/read-string stdout)))
    (is (= "" stderr))))

(deftest katalogi-liikaa-argumentteja-on-kayttovirhe
  (is (= 2 (:koodi (aja ["katalogi" "a" "b"] (constantly nil))))))

(deftest komponentit-palauttaa-edn-stdoutiin
  (let [{:keys [koodi stdout stderr]} (aja ["komponentit" ":id" "nappi"] (constantly nil))
        tulos (read-string stdout)]
    (is (= 0 koodi))
    (is (= "" stderr))
    (is (= [:nappi] (mapv :id (:komponentit tulos))))))

(deftest komponentit-pariton-suodatin-on-kayttovirhe
  (let [{:keys [koodi stdout stderr]} (aja ["komponentit" ":id"] (constantly nil))]
    (is (= 2 koodi))
    (is (= "" stdout))
    (is (re-find #"lein design komponentit" stderr))))

(deftest komponentit-tuntematon-suodatin-on-kayttovirhe
  (is (= 2 (:koodi (aja ["komponentit" ":foo" "bar"] (constantly nil))))))

(deftest komponentit-tuntematon-id-on-kayttovirhe
  (let [{:keys [koodi stdout stderr]} (aja ["komponentit" ":id" "ei-ole"] (constantly nil))]
    (is (= 2 koodi))
    (is (= "" stdout))
    (is (re-find #"ei-ole" stderr))))

(deftest tuotosten-lukuvirhe-on-loydos-eikä-kaadu
  (with-redefs [generoi/tuotokset (fn [] (throw (ex-info "rikki" {})))]
    (let [{:keys [koodi stdout]} (aja ["generoi" "--tarkista"] (constantly nil))]
      (is (= 1 koodi))
      (is (= "" stdout)))))

(deftest kaikki-koodit-ovat-sallittuja
  (testing "poistumiskoodit ovat aina 0, 1 tai 2"
    (doseq [argumentit [[] ["x"] ["validoi"] ["ero"] ["katalogi" "a" "b"] ["komponentit" ":id"]]]
      (is (contains? #{0 1 2} (:koodi (aja argumentit (constantly nil))))))))

(deftest vienti-komennot-vaativat-hakemiston-repositorion-ulkopuolelta
  (doseq [komento ["komponenttilista" "vie-komponentit"]]
    (is (= 2 (:koodi (aja [komento] (constantly nil)))))
    (let [{:keys [koodi stderr]} (aja [komento "./tmp-vienti"] (constantly nil))]
      (is (= 2 koodi))
      (is (re-find #"repositorion ulkopuolella" stderr)))))

(deftest vie-komponentit-nimeaa-kattavuusloydokset
  (let [out (doto (java.io.File/createTempFile "vienti" "") .delete)]
    (.mkdirs (java.io.File. out "raaka"))
    (spit (java.io.File. out "raaka/000-nappi.json")
      "{\"id\":\"nappi\",\"nimi\":\"Nappi\",\"tulos\":{\"html\":\"<div>x</div>\"},\"virhe\":null}")
    (let [{:keys [koodi stderr]} (aja ["vie-komponentit" (str out)] (constantly nil))]
      (is (= 1 koodi))
      (is (re-find #"puuttuu rekisterin komponentteja: .*linkki" stderr)))))
