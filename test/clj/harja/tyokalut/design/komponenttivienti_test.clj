(ns harja.tyokalut.design.komponenttivienti-test
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [harja.tyokalut.design.komponenttivienti :as vienti]
            [harja.ui.perus.rekisteri :as rekisteri]))

(def ^:private fontti
  {:nimi "f" :units-per-em 1024.0 :ascent 960.0 :descent -64.0
   :glyfit {0xe001 {:d "M0 0L0 100L100 100z" :advance 1024.0}}})

(deftest glyfi-muunnetaan-vektoriksi-ja-y-akseli-kaannetaan
  (let [svg (vienti/glyfi-svg fontti 0xe001 16 "white")]
    (is (str/includes? svg "translate(0 960) scale(1 -1)\" d=\"M0 0L0 100L100 100z"))
    (is (str/includes? svg "width=\"16\" height=\"16\""))
    (is (str/includes? svg "fill=\"white\""))))

(deftest tuntematon-glyfi-tai-fontti-pysaytyksen-nimetylla-virheella
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"Tuntematon ikoniglyfi U\+E999 fontissa f"
        (vienti/glyfi-svg fontti 0xe999 16 "white")))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"Tuntematon ikonifontti x"
        (vienti/korvaa-ikonit "<ikoni-paikka data-fontti=\"x\" data-koodit=\"e001\" data-koko=\"16\" data-vari=\"red\"></ikoni-paikka>"
          {"f" fontti}))))

(deftest ikoni-paikka-korvataan-jokaiselle-glyfille
  (let [html (vienti/korvaa-ikonit "<div><ikoni-paikka data-fontti=\"f\" data-koodit=\"e001 e001\" data-koko=\"16\" data-vari=\"red\"></ikoni-paikka></div>"
               {"f" fontti})]
    (is (= 2 (count (re-seq #"<svg " html))))
    (is (not (str/includes? html "ikoni-paikka")))))

(deftest projektin-ikonifontista-loytyy-status-completed-glyfi-oikein-kaannettyna
  (let [fontit (vienti/lataa-ikonifontit ".")]
    (is (re-find #"translate\(0 960\) scale\(1 -1\)\" d=\"M362\.667 85\.333"
          (vienti/glyfi-svg (get fontit "harja-icons") 0xe964 16 "white")))))

(deftest ikonifontin-polku-ei-saa-poistua-repositoriosta
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"repositorion sisällä"
        (vienti/lataa-ikonifontit "." {"f" "../ulos.svg"}))))

(deftest normalisointi-poistaa-aikaleimat-ja-generoidut-tunnisteet
  (is (= (vienti/normalisoi "<div>2026-12-17T16:29:01.123Z 3f2b8a52-1c3e-4d5f-8a9b-0c1d2e3f4a5b</div>")
         (vienti/normalisoi "<div>2026-12-18T01:02:03Z a1b2c3d4-0000-1111-2222-333344445555</div>"))))

(deftest kokoaminen-kirjaa-virheen-eika-pysayta-muita
  (let [{:keys [html manifesti]}
        (vienti/kokoa [{:id "a" :nimi "A" :tulos {:html "<div>a</div>" :leveys 1 :korkeus 2 :varoitukset []} :virhe nil}
                       {:id "b" :nimi "B" :tulos nil :virhe "meni pieleen"}
                       {:id "c" :nimi "C" :tulos {:html "<ikoni-paikka data-fontti=\"x\" data-koodit=\"e001\" data-koko=\"1\" data-vari=\"red\"></ikoni-paikka>"} :virhe nil}]
          {"f" fontti})]
    (is (str/includes? html "id=\"a\""))
    (is (not (str/includes? html "id=\"b\"")))
    (is (= [nil "meni pieleen" "Tuntematon ikonifontti x; lisää se muuttujaan ikonifontit"]
           (map :virhe (:komponentit manifesti))))
    (is (every? #(not (contains? % :html)) (:komponentit manifesti)))))

(deftest tuloshakemisto-ei-saa-olla-repositoriossa
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"repositorion ulkopuolella"
        (vienti/tarkista-ulkopuolinen "." "./tmp-vienti")))
  (is (some? (vienti/tarkista-ulkopuolinen "." (System/getProperty "java.io.tmpdir")))))

(deftest sarjoitin-ei-viittaa-komponentteihin
  (let [lahde (slurp (io/file "tools/komponenttivienti/sarjoitin.js"))]
    (is (nil? (re-find #"data-cy=\"|checkbox-kentta|radio-group|tooltip|ui-merkki|[\"']merkki[\"']|lomake-|harja-icons|status-completed|\.ui-" lahde)))))

(deftest kerroksen-nimi-on-komponentin-id-ja-otsikko-erillinen-solmu
  (let [{:keys [html manifesti]}
        (vienti/kokoa [{:id "nappi" :nimi "Nappi" :tulos {:html "<div id=\"button.nappi\">x</div>"} :virhe nil}
                       {:id "linkki" :nimi "Linkki" :tulos {:html "<div id=\"a\">y</div>"} :virhe nil}]
          {})]
    (is (= 1 (count (re-seq #"id=\"nappi\"" html))))
    (is (= 1 (count (re-seq #"id=\"linkki\"" html))))
    (is (str/includes? html ">Nappi</div>"))
    (is (not (str/includes? html "id=\"otsikko\"")))
    (is (= "0.3.0" (:formaattiversio manifesti)))
    (is (= ["nappi" "linkki"] (map :id (:komponentit manifesti))))))

(deftest sisakerroksen-nimi-ei-saa-tormata-komponentin-id-hen
  (let [{:keys [html manifesti]}
        (vienti/kokoa [{:id "rivi" :nimi "Rivi" :tulos {:html "<div id=\"rivi\">x</div>"} :virhe nil}] {})]
    (is (re-find #"törmää" (:virhe (first (:komponentit manifesti)))))
    (is (not (str/includes? html "id=\"rivi\"")))))

(deftest komponenttilista-johdetaan-rekisterista
  (let [lista (vienti/komponenttilista)]
    (is (= (map (comp name :id) rekisteri/komponentit) (map :id lista)))
    (let [nappi (first (filter #(= "nappi" (:id %)) lista))]
      (is (= "Nappi" (:nimi nappi)))
      (is (= (rekisteri/ankkuri (rekisteri/hae :nappi)) (:ankkuri nappi)))
      (is (= (str (:ankkuri nappi) "-valinta") (:valinta nappi))))))

(deftest kattavuus-nimeaa-puuttuvat-ja-tuntemattomat-komponentit
  (is (= {:puuttuu [] :tuntemattomat []} (vienti/kattavuus ["a" "b"] ["b" "a"])))
  (is (= {:puuttuu ["b"] :tuntemattomat ["x"]} (vienti/kattavuus ["a" "b"] ["a" "x"]))))

(deftest vienti-pysahtyy-kun-rekisterin-komponentti-puuttuu-raakadatasta
  (let [out (doto (java.io.File/createTempFile "vienti" "") .delete .mkdirs)]
    (.mkdirs (io/file out "raaka"))
    (spit (io/file out "raaka" "000-nappi.json")
      "{\"id\":\"nappi\",\"nimi\":\"Nappi\",\"tulos\":{\"html\":\"<div>x</div>\"},\"virhe\":null}")
    (spit (io/file out "raaka" "001-ei-rekisterissa.json")
      "{\"id\":\"ei-rekisterissa\",\"nimi\":\"X\",\"tulos\":null,\"virhe\":\"v\"}")
    (let [{:keys [puuttuu tuntemattomat]} (vienti/vie! "." (str out))]
      (is (some #{"linkki"} puuttuu))
      (is (not (some #{"nappi"} puuttuu)))
      (is (= ["ei-rekisterissa"] tuntemattomat)))))

(deftest komponenttilista-kirjoitetaan-tiedostoon
  (let [out (doto (java.io.File/createTempFile "vienti" "") .delete)]
    (vienti/kirjoita-lista! "." (str out))
    (is (= (count rekisteri/komponentit)
           (count (cheshire.core/parse-string (slurp (io/file out "komponenttilista.json"))))))))
