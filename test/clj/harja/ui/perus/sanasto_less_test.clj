(ns harja.ui.perus.sanasto-less-test
  "CLJC↔LESS-pariteettivahti: jokaisen sanaston arvo on LESS-luokka ja jokainen sanastoon
  kuuluva LESS-luokka vastaa sanaston arvoa.

  Tilapäiset poikkeukset, jotka eivät kuulu vahdin piiriin:
  - `ui-sailio-sisareuna-*`, `ui-kortti-reuna-*`, `ui-laatikko-reuna-*` ja `ui-tietolista-otsikkoleveys-*`
    eivät kuulu mihinkään sanastoon. Ticket 37 ja 38 poistavat ne.
  - `ui-sailio-leveys-*` on sanaston `:sivuleveys` nykyinen etuliite. Ticket 37 siirtää sen sanastoon."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [harja.ui.perus.sanasto :as sanasto]))

(def ^:private less-juuri "dev-resources/less")

(def ^:private etuliitteet
  "Sanaston id → LESS-luokkien etuliite. Arvo on luokka `etuliite-arvo`."
  {:vali "ui-vali"
   :sivuleveys "ui-sailio-leveys"
   :savy "ui-savy"
   :kenttaleveys "ui-kenttaleveys"
   :tekstityyli "ui-tekstityyli"
   :merkkimuoto "ui-merkkimuoto"
   :nappivariantti "nappi"
   :tekstintasaus "ui-tekstintasaus"
   :ruudukkojako "ui-ruudukkojako"})

(def ^:private etuliitteen-poikkeukset
  "Luokat, jotka alkavat etuliitteellä mutta eivät ole sanaston arvoja.
  `nappi-disabloitu` on tila eikä nappivariantti. Muut ovat napin muokkaajia (koko, asettelu, ikoni)."
  #{"nappi-disabloitu"
    "nappi-alasveto"
    "nappi-hakualasveto"
    "nappi-ikoni"
    "nappi-korkeus-36"
    "nappi-murupolkualasveto"
    "nappi-naulattu"})

(defn- tiedosto-nimella [nimi]
  (->> (file-seq (io/file less-juuri))
    (filter #(and (.isFile %) (= nimi (.getName %))))))

(defn- luokat-tiedostoista [tiedostot]
  (->> tiedostot
    (mapcat #(re-seq #"(?m)^\.([\w-]+)" (slurp %)))
    (map second)
    set))

(deftest sanastoilla-on-etuliite
  (testing "jokaisella sanastolla on LESS-etuliite, eikä etuliitteitä ole ilman sanastoa"
    (is (= (set (keys sanasto/sanastot)) (set (keys etuliitteet))))))

(deftest sanastojen-arvot-vastaavat-less-luokkia
  (doseq [[sanasto-id etuliite] etuliitteet
          :let [{:keys [arvot less]} (sanasto/sanastot sanasto-id)
                tiedostot (tiedosto-nimella less)]]
    (testing (str sanasto-id " → " less)
      (is (seq tiedostot) (str "Tiedoston " less " pitää löytyä"))
      (let [luokat (luokat-tiedostoista tiedostot)
            odotetut (into #{} (map #(str etuliite "-" (name %))) arvot)
            etuliitteen-luokat (into #{}
                                 (filter #(and (str/starts-with? % (str etuliite "-"))
                                            (not (etuliitteen-poikkeukset %))))
                                 luokat)]
        (is (empty? (remove luokat odotetut))
          (str "Puuttuvat LESS-luokat: " (sort (remove luokat odotetut))))
        (is (empty? (remove odotetut etuliitteen-luokat))
          (str "Orpo LESS-luokka sanastolle " sanasto-id ": " (sort (remove odotetut etuliitteen-luokat))))))))
