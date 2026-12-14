(ns harja.tyokalut.design-sopimus-test
  (:require [clojure.java.io :as io]
            [harja.ui.perus.sanasto]
            [harja.ui.perus.tokenit]
            [clojure.java.shell :as sh]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [harja.tyokalut.design-sopimus :as design-sopimus]))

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

(deftest julkaistun-version-hash-muutos-hylataan
  (let [tuotokset (design-sopimus/json-tuotokset)
        julkaistut {"0.1.0" {:katalogi "tahallisesti-vaarä"
                               :skeema (design-sopimus/sha256 (get tuotokset design-sopimus/skeema-polku))}}]
    (is (seq (design-sopimus/lukitusvirheet julkaistut tuotokset)))))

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
