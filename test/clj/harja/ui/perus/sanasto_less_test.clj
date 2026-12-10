(ns harja.ui.perus.sanasto-less-test
  "CLJC↔LESS-pariteettivahti: jokaisen sanaston arvo on LESS-luokka ja jokainen sanastoon
  kuuluva LESS-luokka vastaa sanaston arvoa.

  Tilapäiset poikkeukset, jotka eivät kuulu vahdin piiriin: ei tällä hetkellä."
  (:require [clojure.java.io :as io]
            [clojure.set :as set]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [harja.ui.perus.sanasto :as sanasto]))

(def ^:private less-juuri "dev-resources/less")

(def ^:private etuliitteet
  "Sanaston id → LESS-luokkien etuliite. Arvo on luokka `etuliite-arvo`."
  {:vali "ui-vali"
   :sivuleveys "ui-sivuleveys"
   :savy "ui-savy"
   :kenttaleveys "ui-kenttaleveys"
   :tekstityyli "ui-tekstityyli"
   :merkkimuoto "ui-merkkimuoto"
   :nappivariantti "nappi"
   :tekstintasaus "ui-tekstintasaus"
   :ruudukkojako "ui-ruudukkojako"
   :reuna "ui-reuna"
   :paatasaus "ui-paatasaus"
   :ristitasaus "ui-ristitasaus"
   :otsikkoleveys "ui-otsikkoleveys"})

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

(def ^:private ohje
  "Tarkista ohjeistuksesta")

(defn viesti-puuttuva-luokka
  "Virheilmoitus, kun sanaston arvolle ei löydy LESS-luokkaa."
  [sanasto-id arvo less]
  (str "Sanastosta " sanasto-id " puuttuu LESS-luokka arvolle " arvo ". "
    "Lisää tiedostoon " less " kopioitava sääntö: "
    "." (get etuliitteet sanasto-id) "-" (name arvo) " { }. "
    "Ohje: " ohje "."))

(defn viesti-orpo-luokka
  "Virheilmoitus, kun sanastoon kuuluva LESS-luokka ei vastaa yhtään arvoa."
  [sanasto-id luokka less]
  (str "LESS-luokka ." luokka " tiedostossa " less " ei vastaa sanaston " sanasto-id " arvoa. "
    "Poista sääntö tiedostosta " less " tai lisää vastaava arvo sanasto.cljc:n :arvot-listaan. "
    "Ohje: " ohje "."))

(defn viesti-uusi-sanasto
  "Virheilmoitus, kun sanastolla ei ole LESS-etuliitettä. Viittaa ohjeeseen, ei toista askeleita."
  [sanasto-id]
  (str "Sanastolla " sanasto-id " ei ole LESS-etuliitettä. "
    "Lisää sanasto ohjeen mukaan. "
    "Ohje: " ohje "."))

(defn- tiedosto-nimella [nimi]
  (->> (file-seq (io/file less-juuri))
    (filter #(and (.isFile %) (= nimi (.getName %))))))

(defn- luokat-tiedostoista [tiedostot]
  (->> tiedostot
    (mapcat #(re-seq #"(?m)^\.([\w-]+)" (slurp %)))
    (map second)
    set))

(deftest viestit-ohjeistavat-korjaukseen
  (testing "puuttuva LESS-luokka sisältää kopioitavan säännön ja tiedoston"
    (let [viesti (viesti-puuttuva-luokka :savy :kiitos "sanasto.less")]
      (is (str/includes? viesti ".ui-savy-kiitos {"))
      (is (str/includes? viesti "sanasto.less"))))
  (testing "orpo LESS-luokka kertoo poistamisen tai arvon lisäämisen vaihtoehdot"
    (let [viesti (viesti-orpo-luokka :savy ".ui-savy-vanha" "sanasto.less")]
      (is (str/includes? (str/lower-case viesti) "poista"))
      (is (str/includes? (str/lower-case viesti) "lisää"))))
  (testing "uusi sanasto viittaa ohjeeseen eikä toista askeleita"
    (let [viesti (viesti-uusi-sanasto :uusi)]
      (is (str/includes? viesti "Tarkista ohjeistuksesta"))
      (is (not (str/includes? viesti "etuliitteet")))
      (is (not (str/includes? viesti ":sanastot"))))))

(deftest sanastoilla-on-etuliite
  (testing "jokaisella sanastolla on LESS-etuliite, eikä etuliitteitä ole ilman sanastoa"
    (let [ilman-etuliitetta (set/difference (set (keys sanasto/sanastot)) (set (keys etuliitteet)))
          ilman-sanastoa (set/difference (set (keys etuliitteet)) (set (keys sanasto/sanastot)))]
      (doseq [id ilman-etuliitetta]
        (is false (viesti-uusi-sanasto id)))
      (is (empty? ilman-sanastoa) (str "Etuliite ilman sanastoa: " (sort ilman-sanastoa))))))

(deftest vaaka-tasaus-sanastot-kayttavat-custom-propertyja
  (let [sanasto-less (slurp (first (tiedosto-nimella "sanasto.less")))
        vaaka-less (slurp (first (tiedosto-nimella "vaaka.less")))]
    (doseq [[luokka arvo] [["ui-paatasaus-alku" "flex-start"]
                            ["ui-paatasaus-keskelle" "center"]
                            ["ui-paatasaus-loppu" "flex-end"]
                            ["ui-paatasaus-valiin" "space-between"]
                            ["ui-ristitasaus-alku" "flex-start"]
                            ["ui-ristitasaus-keskelle" "center"]
                            ["ui-ristitasaus-loppu" "flex-end"]
                            ["ui-ristitasaus-venyta" "stretch"]]]
      (let [property (if (str/starts-with? luokka "ui-paatasaus") "--ui-paatasaus" "--ui-ristitasaus")]
        (is (str/includes? sanasto-less (str property ": " arvo ";"))
          (str luokka " määrittää " property "-arvon"))))
    (is (str/includes? vaaka-less "justify-content: var(--ui-paatasaus);")
      "vaaka käyttää päätasauksen custom propertya")
    (is (str/includes? vaaka-less "align-items: var(--ui-ristitasaus);")
      "vaaka käyttää ristitasausen custom propertya")))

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
        (doseq [arvo arvot
                :let [luokka (str etuliite "-" (name arvo))]
                :when (not (luokat luokka))]
          (is false (viesti-puuttuva-luokka sanasto-id arvo less)))
        (doseq [luokka (sort (remove odotetut etuliitteen-luokat))]
          (is false (viesti-orpo-luokka sanasto-id luokka less)))))))
