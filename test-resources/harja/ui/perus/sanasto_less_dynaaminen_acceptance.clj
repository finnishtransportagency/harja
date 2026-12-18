(ns harja.ui.perus.sanasto-less-dynaaminen-acceptance
  "Täydellisen dynaamisen LESS-alkuperän jatkotiketin hyväksymisesimerkit.

  Ajo: lein update-in :test-paths conj '\"test-resources\"' -- test harja.ui.perus.sanasto-less-dynaaminen-acceptance
  Tarkistusten odotetaan epäonnistuvan, kunnes alkuperätunnistuksen puutteet on korjattu."
  (:require [clojure.test :refer [deftest is]]
            [harja.ui.perus.sanasto-less-test :refer [luokkien-alkuperat
                                                      luokkatormaysvirheet
                                                      ulkoisten-sanastoluokkien-css]]))

(deftest mixin-alkuperan-kutsuketjut-ja-media
  (let [sanastot {:koe {:arvot #{:yksi} :less "sanasto.less" :kanavat #{"--ui-koe"}}}
        lahde "dev-resources/less/komponentit/sanasto.less"
        tarkista (fn [less]
                   (luokkatormaysvirheet
                     (luokkien-alkuperat sanastot
                       (ulkoisten-sanastoluokkien-css sanastot lahde less))))]
    (doseq [[kuvaus less] [["extend yhdistää kutsut" ".g() { .ui-koe-yksi:extend(.base) {} } .base { --ui-koe: 1; } .g(); .g();"]
                           ["extend perii sanastoluokan kutsukontekstista" ".g() { &:extend(.base); } .base { --ui-koe: 1; } .ui-koe-yksi { .g(); .g(); }"]
                           ["iteraatio toistaa saman kutsupisteen" ".g() { .ui-koe-yksi:extend(.base) {} } .base { --ui-koe: 1; } each(1 2, { .g(); });"]]]
      (is (seq (tarkista less)) (str kuvaus ": erilliset kutsuketjut ovat epäselviä")))))

(deftest vain-cssaan-vaikuttava-extend-luo-tormayksen
  (let [sanastot {:koe {:arvot #{:yksi :toinen} :less "sanasto.less" :kanavat #{"--ui-koe"}}}
        lahde "dev-resources/less/komponentit/sanasto.less"
        tarkista (fn [less]
                   (luokkatormaysvirheet
                     (luokkien-alkuperat sanastot
                       (ulkoisten-sanastoluokkien-css sanastot lahde less))))
        alku ".ui-koe-toinen { --ui-koe: 0; } .g() { .ui-koe-yksi:extend(.valikohde all) {} } "]
    (is (seq (tarkista (str alku ".valikohde { --ui-koe: 1; } .g(); .g();")))
      "kaksi osuvaa extend-kutsua tuottaa törmäyksen")
    (is (seq (tarkista (str alku ".valikohde:extend(.pohja all) {} .pohja { --ui-koe: 1; } .g(); .g();")))
      "myös extend-ketjun kautta CSS:ään vaikuttavat kutsut tuottavat törmäyksen")))

(deftest each-ja-sisakkainen-media-sailyttavat-alkuperan
  (let [sanastot {:koe {:arvot #{:yksi} :less "sanasto.less" :kanavat #{"--ui-koe"}}}
        lahde "dev-resources/less/komponentit/sanasto.less"
        tarkista (fn [arvot]
                   (let [less (str "@media (min-width:1px) { each(" arvot ", { "
                                ".ui-koe-yksi { --ui-koe:1; @media (min-width:40rem) { --ui-koe:2; } } "
                                "}); }")]
                     (luokkatormaysvirheet
                       (luokkien-alkuperat sanastot
                         (ulkoisten-sanastoluokkien-css sanastot lahde less)))))]
    (is (empty? (tarkista "1"))
      "yhden each-iteraation oma sisäkkäinen media on sama alkuperä")))

(deftest legacy-ei-peita-erillisia-mixin-kutsuja
  (let [sanastot {:nappivariantti {:omistaja :legacy :etuliite "nappi" :less "napit.less"
                                   :arvot #{:ensisijainen}}}
        lahde "dev-resources/less/napit.less"
        tarkista (fn [less]
                   (luokkatormaysvirheet
                     (luokkien-alkuperat sanastot
                       (ulkoisten-sanastoluokkien-css sanastot lahde less))))]
    (is (seq (tarkista ".g() { .nappi-ensisijainen:extend(.base) {} } .base { color: red; } .a { .g(); } .b { .g(); }"))
      "extend voi yhdistää eri kontekstien kutsut samaan CSS-sääntöön")))

(deftest materiaalikirjaston-ryhmitys-ei-saa-peittaa-eri-kutsuketjuja
  (let [sanastot {:nappivariantti {:omistaja :legacy :etuliite "nappi" :less "napit.less"
                                   :arvot #{:ensisijainen}}}
        lahde "dev-resources/less/pages/materiaalikirjasto.less"
        alku (str ".g() {\n" (apply str (repeat 80 "\n"))
               "        button.nappi-ensisijainen:extend(.base) {}\n}\n.base { color: red; }\n")
        tarkista (fn [loppu]
                   (luokkatormaysvirheet
                     (luokkien-alkuperat sanastot
                       (ulkoisten-sanastoluokkien-css sanastot lahde (str alku loppu)))))]
    (is (seq (tarkista ".massa-lomake { .lomake { .g(); } } .murske-lomake { .lomake { .g(); } }"))
      "eri kutsuketjut eivät saa peittyä samoilla valitsimilla ja lähdekarttapisteellä 82:14")))

(deftest nimetty-sisakkainen-legacy-kaytto-ei-peita-muita
  (let [sanastot {:nappivariantti {:omistaja :legacy :etuliite "nappi" :less "napit.less"
                                   :arvot #{:toissijainen}}}
        lahde "dev-resources/less/pages/valikatselmus.less"
        tarkista (fn [less]
                   (luokkatormaysvirheet
                     (luokkien-alkuperat sanastot
                       (ulkoisten-sanastoluokkien-css sanastot lahde less))))]
    (is (seq (tarkista (str ".g() {\n" (apply str (repeat 405 "\n"))
                         "  .nappi-toissijainen:extend(.base all) {}\n}\n"
                         ".base { color: red; } .base:hover { color: blue; } "
                         ".paatos-komponentti-reunuksella { .g(); .g(); }")))
      "kahden extend-kutsun samat valitsimet ja lähdepiste eivät ole sallittu hover-toisto")))
