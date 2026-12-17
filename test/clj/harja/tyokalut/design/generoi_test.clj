(ns harja.tyokalut.design.generoi-test
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.java.shell :as sh]
            [clojure.test :refer [deftest is testing]]

            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.tokenit :as tokenit]
            [harja.ui.perus.design-sopimus :as ds]
            [harja.tyokalut.design.generoi :as design-sopimus])
  (:import (com.fasterxml.jackson.core JsonFactory JsonParser$Feature)))

(defn- tmp-polku []
  (str (.toString (java.nio.file.Files/createTempDirectory "design-sopimus" (make-array java.nio.file.attribute.FileAttribute 0)))
    "/ulos/tuotos.less"))

(deftest tarkista-ja-kirjoita
  (let [polku (tmp-polku)
        tuotokset {polku "a\n"}]
    (testing "puuttuva tuotos hylätään eikä tarkista kirjoita mitään"
      (is (= 1 (:koodi (design-sopimus/suorita "tarkista" tuotokset))))
      (is (not (.exists (io/file polku)))))
    (testing "kirjoita luo tiedoston ja toinen ajo ei koske siihen"
      (is (= 0 (:koodi (design-sopimus/suorita "kirjoita" tuotokset))))
      ;; Vanha aikaleima muuttuu varmasti, jos toinen ajo kirjoittaa tiedoston uudelleen
      (is (.setLastModified (io/file polku) 1000))
      (let [muokattu (.lastModified (io/file polku))]
        (is (= [] (design-sopimus/kirjoita! tuotokset)))
        (is (= muokattu (.lastModified (io/file polku))))))
    (testing "vanhentunut tuotos hylätään ja kirjoita korjaa sen"
      (spit polku "vanha\n")
      (is (= 1 (:koodi (design-sopimus/suorita "tarkista" tuotokset))))
      (design-sopimus/suorita "kirjoita" tuotokset)
      (is (= 0 (:koodi (design-sopimus/suorita "tarkista" tuotokset)))))
    (testing "CRLF-sisältö on vanhentunut, koska generaattori käyttää LF-rivinvaihtoja"
      (spit polku "a\r\n")
      (is (= 1 (:koodi (design-sopimus/suorita "tarkista" tuotokset)))))
    (testing "tuntematon tai puuttuva alikomento"
      (is (= 2 (:koodi (design-sopimus/suorita "tuntematon" tuotokset))))
      (is (= 2 (:koodi (design-sopimus/suorita nil tuotokset)))))))

(deftest tarkistus-havaitsee-lessin-ja-katalogin-driftin-erikseen
  (let [less (tmp-polku)
        katalogi (str less ".json")
        tuotokset {less "less\n" katalogi "json\n"}]
    (is (= 1 (:koodi (design-sopimus/suorita "tarkista" tuotokset))))
    (design-sopimus/suorita "kirjoita" tuotokset)
    (is (= 0 (:koodi (design-sopimus/suorita "tarkista" tuotokset))))
    (spit less "vanha")
    (is (= [less] (design-sopimus/vanhentuneet tuotokset)))
    (design-sopimus/suorita "kirjoita" tuotokset)
    (spit katalogi "vanha")
    (is (= [katalogi] (design-sopimus/vanhentuneet tuotokset)))
    (is (= 1 (:koodi (design-sopimus/suorita "tarkista" tuotokset))))))

(deftest repon-tuotokset-ovat-ajantasalla
  (is (= [] (design-sopimus/vanhentuneet (design-sopimus/tuotokset)))
    "Aja: lein design generoi"))

(def ^:private jackson-tehdas
  (doto (JsonFactory.) (.enable JsonParser$Feature/STRICT_DUPLICATE_DETECTION)))

(defn- jackson-hylkaa-duplikaatin? [teksti]
  (try
    (with-open [parser (.createParser jackson-tehdas ^String teksti)]
      (while (.nextToken parser)))
    false
    (catch Exception _ true)))

(defn- skanneri-loytaa-duplikaatin? [teksti]
  (let [dokumentti (str "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.2.0\",\"puu\":[],\"x\":" teksti "}")]
    (boolean (some #(= :duplikaattiavain (:koodi %)) (:virheet (ds/tarkista dokumentti))))))

(deftest skanneri-vastaa-jacksonin-duplikaatintunnistusta
  (doseq [teksti ["{\"a\":1,\"a\":2}"
                  "{\"a\":{\"b\":1,\"b\":2}}"
                  "{\"a\":[{\"b\":1},{\"c\":1,\"c\":1}]}"
                  "{\"a\":1,\"\\u0061\":2}"
                  "{\"a\":{\"x\":1},\"b\":{\"x\":2}}"
                  "[{\"a\":1},{\"a\":2}]"
                  "{\"a\":\"a\",\"b\":\"a\"}"
                  "{\"a\":\"{\\\"a\\\":1,\\\"a\\\":2}\"}"
                  "{\"a\":[1,2,3],\"b\":[1,2,3]}"]]
    (is (= (jackson-hylkaa-duplikaatin? teksti) (skanneri-loytaa-duplikaatin? teksti)) teksti)))

(deftest generoitu-tiedosto-on-lf-ja-ilman-bomia
  (let [sisalto (get (design-sopimus/tuotokset) design-sopimus/less-polku)]
    (is (not (str/includes? sisalto "\r")))
    (is (str/ends-with? sisalto "\n"))
    (is (not (str/starts-with? sisalto "\uFEFF")))))

(deftest generoituja-muuttujia-ei-maaritella-muualla
  ;; Myös uudet tokenit tulevat mukaan ilman muutoksia testiin
  (let [nimet (set (map :less (vals tokenit/primitiivit)))
        generoitu (io/file design-sopimus/less-polku)
        maaritelmat (for [f (file-seq (io/file "dev-resources/less"))
                          :when (and (.isFile f) (str/ends-with? (.getName f) ".less")
                                  (not= generoitu f))
                          [n rivi] (map-indexed vector (str/split-lines (slurp f)))
                          :let [[_ nimi] (re-find #"^\s*@([^\s:]+)\s*:" rivi)]
                          :when (contains? nimet nimi)]
                      [(.getPath f) (inc n) nimi])]
    (is (= [] (vec maaritelmat)))))

(defn- lessc [& args]
  (let [bin (if (.exists (io/file "node_modules/.bin/lessc")) "node_modules/.bin/lessc" "lessc")
        {:keys [exit out err]} (apply sh/sh bin args)]
    (when-not (zero? exit) (throw (ex-info "lessc epäonnistui" {:err err})))
    out))

(deftest pariteetti-sanasto-less-ja-tokenit
  ;; Kaikki tarkistukset käyttävät samaa käännettyä CSS:ää
  (let [css (lessc "dev-resources/less/application.less")
        arvo (fn [luokka muuttuja]
               (second (re-find (re-pattern (str "(?s)\\." luokka " \\{[^}]*?" muuttuja ": ([^;]+);")) css)))
        ratkaistu (fn [id] (tokenit/arvo-merkkijono (:token (tokenit/ratkaise id))))]

    (testing "Generoidun tiedoston otsikko ei päädy CSS:ään"
      (is (not (str/includes? css "GENEROITU TIEDOSTO"))))

    (doseq [[sanasto-id muuttuja] [[:vali "--ui-vali"] [:sisennys "--ui-sisennys"]]
            [arvo-id token-id] (get-in sanasto/sanastot [sanasto-id :sidonnat])]
      (is (= (ratkaistu token-id) (arvo (str "ui-" (name sanasto-id) "-" (name arvo-id)) muuttuja))
        (str sanasto-id " " arvo-id)))
    
    (let [{:keys [tausta teksti]} (get-in sanasto/sanastot [:savy :sidonnat :neutraali])]
      (is (= (ratkaistu tausta) (arvo "ui-savy-neutraali" "--ui-pinta")))
      (is (= (ratkaistu teksti) (arvo "ui-savy-neutraali" "--ui-pinta-teksti"))))))
