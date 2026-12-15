(ns harja.tyokalut.design-sopimus-test
  (:require [clojure.edn :as edn]
            [clojure.java.io :as io]
            [harja.ui.perus.sanasto]
            [harja.ui.perus.tokenit]
            [clojure.java.shell :as sh]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [harja.tyokalut.design-sopimus :as design-sopimus]
            [harja.ui.perus.design-sopimus :as ds])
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
      (let [muokattu (.lastModified (io/file polku))]
        (Thread/sleep 20)
        (is (= [] (design-sopimus/kirjoita! tuotokset)))
        (is (= muokattu (.lastModified (io/file polku))))))
    (testing "vanhentunut tuotos hylätään ja kirjoita korjaa sen"
      (spit polku "vanha\n")
      (is (= 1 (:koodi (design-sopimus/suorita "tarkista" tuotokset))))
      (design-sopimus/suorita "kirjoita" tuotokset)
      (is (= 0 (:koodi (design-sopimus/suorita "tarkista" tuotokset)))))
    (testing "rivinvaihto ei vaikuta: CRLF-sisältö on vanhentunut"
      (spit polku "a\r\n")
      (is (= 1 (:koodi (design-sopimus/suorita "tarkista" tuotokset)))))
    (testing "tuntematon tai puuttuva alikomento"
      (is (= 1 (:koodi (design-sopimus/suorita "tuntematon" tuotokset))))
      (is (= 1 (:koodi (design-sopimus/suorita nil tuotokset)))))))

(deftest repon-tuotokset-ovat-ajantasalla
  (is (= [] (design-sopimus/vanhentuneet (design-sopimus/tuotokset)))
      "Aja: lein design-sopimus kirjoita"))

(deftest julkaisutallenteet-sailyvat-ja-aktiivinen-julkaisu-on-lukittu
  (let [julkaistut (edn/read-string (slurp design-sopimus/julkaistut-polku))
        tuotokset (design-sopimus/json-tuotokset)]
    (is (= {"0.1.0" {:katalogi "5217947371318f7fa42659ea35c7d485c5dc6a36716eab42832c80d1f985ae5c"
                        :skeema "83c1936dd33bedd1ddca8a24ed7775dbe817c2d8fef95253ca7accda64b8e3f2"}}
           (select-keys julkaistut ["0.1.0"])))
    (is (= "0.2.0" harja.ui.perus.tokenit/julkaisuversio))
    (is (= {:katalogi (design-sopimus/sha256 (get tuotokset design-sopimus/katalogi-polku))}
           (get julkaistut "0.2.0")))
    (is (empty? (design-sopimus/lukitusvirheet julkaistut tuotokset)))))

(deftest json-tuotokset-sisaltavat-vain-katalogin
  (let [tuotokset (design-sopimus/json-tuotokset)]
    (is (= #{design-sopimus/katalogi-polku} (set (keys tuotokset))))
    (is (= tuotokset (design-sopimus/json-tuotokset)))))

(deftest julkaistun-version-hash-muutos-hylataan
  (let [tuotokset (design-sopimus/json-tuotokset)
        julkaistut {harja.ui.perus.tokenit/julkaisuversio {:katalogi "tahallisesti-vaara"}}]
    (is (seq (design-sopimus/lukitusvirheet julkaistut tuotokset)))))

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
  (let [sisalto (get (design-sopimus/tuotokset) "dev-resources/less/muuttujat/tokenit-generoitu.less")]
    (is (not (str/includes? sisalto "\r")))
    (is (str/ends-with? sisalto "\n"))
    (is (not (str/starts-with? sisalto "\uFEFF")))))

(deftest kuutta-nimea-ei-maaritella-muualla
  (let [nimet ["valistys-4" "valistys-8" "valistys-16" "valistys-24" "gray240" "gray25"]
        generoitu "tokenit-generoitu.less"
        maaritelmat (for [f (file-seq (io/file "dev-resources/less"))
                          :when (and (.isFile f) (str/ends-with? (.getName f) ".less")
                                     (not= generoitu (.getName f)))
                          [n rivi] (map-indexed vector (str/split-lines (slurp f)))
                          nimi nimet
                          :when (re-find (re-pattern (str "^\\s*@" nimi "\\s*:")) rivi)]
                      [(.getPath f) (inc n) nimi])]
    (is (= [] (vec maaritelmat)))))

(defn- lessc [& args]
  (let [bin (if (.exists (io/file "node_modules/.bin/lessc")) "node_modules/.bin/lessc" "lessc")
        {:keys [exit out err]} (apply sh/sh bin args)]
    (when-not (zero? exit) (throw (ex-info "lessc epäonnistui" {:err err})))
    out))

(deftest generoitu-otsikko-ei-paady-cssaan
  (let [css (lessc "dev-resources/less/application.less")]
    (is (not (str/includes? css "GENEROITU TIEDOSTO")))))

(deftest pariteetti-sanasto-less-ja-tokenit
  (let [css (lessc "dev-resources/less/application.less")
        arvo (fn [luokka muuttuja]
               (second (re-find (re-pattern (str "(?s)\\." luokka " \\{[^}]*?" muuttuja ": ([^;]+);")) css)))
        ratkaistu (fn [id] (harja.ui.perus.tokenit/arvo-merkkijono
                             (:token (harja.ui.perus.tokenit/ratkaise id))))
        sanasto (requiring-resolve 'harja.ui.perus.sanasto/sanastot)]
    (doseq [[sanasto-id muuttuja] [[:vali "--ui-vali"] [:sisennys "--ui-sisennys"]]
            [arvo-id token-id] (get-in @sanasto [sanasto-id :sidonnat])]
      (is (= (ratkaistu token-id) (arvo (str "ui-" (name sanasto-id) "-" (name arvo-id)) muuttuja))
          (str sanasto-id " " arvo-id)))
    (let [{:keys [tausta teksti]} (get-in @sanasto [:savy :sidonnat :neutraali])]
      (is (= (ratkaistu tausta) (arvo "ui-savy-neutraali" "--ui-pinta")))
      (is (= (ratkaistu teksti) (arvo "ui-savy-neutraali" "--ui-pinta-teksti"))))))
