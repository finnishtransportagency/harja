(ns harja.ui.perus.valit-test
  "Välisääntö: shared-komponentit eivät aseta ulkomarginaaleja, vaan lasten välin omistaa vanhempi
  `gap`illa. Sääntö on kirjattu komponenttijärjestelmän ohjeisiin."
  (:require [clojure.java.io :as io]
            [clojure.java.shell :as shell]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [harja.ui.perus.sanasto :as sanasto]))

(def ^:private less-hakemisto "dev-resources/less/komponentit")
(def ^:private perus-hakemisto "src/cljc/harja/ui/perus")
(def ^:private sisalto-wrapperit ["ui-osio-sisalto" "ui-kortti-sisalto" "ui-laatikko"])
(def ^:private vali-gap-valitsimet [".ui-pino" ".ui-vaaka" ".ui-osio"
                                    ".ui-osio-sisalto" ".ui-ruudukko" ".ui-laatikko"])

(defn- less-teksti []
  (->> (file-seq (io/file less-hakemisto))
    (filter #(.isFile %))
    (filter #(str/ends-with? (.getName %) ".less"))
    (sort-by #(.getPath %))
    (map slurp)
    (str/join "\n")))

(defn- ilman-kommentteja [teksti]
  (-> teksti
    (str/replace #"(?s)/\*.*?\*/" "")
    (str/replace #"(?m)//.*$" "")))

(defn- saannot
  "Yksinkertaiset `valitsin { ilmoitukset }` -lohkot. Sisäkkäisistä lohkoista tunnistetaan vain
  sisimmät, joten komponenttien juurivalitsimet kirjoitetaan litteinä."
  []
  (for [[_ valitsin runko] (re-seq #"([^{};]+)\{([^{}]*)\}" (ilman-kommentteja (less-teksti)))]
    {:valitsimet (map str/trim (str/split valitsin #","))
     :ilmoitukset (into {}
                    (keep (fn [rivi]
                            (let [[avain arvo] (map str/trim (str/split rivi #":" 2))]
                              (when (and (not (str/blank? avain)) arvo)
                                [avain arvo]))))
                    (str/split runko #";"))}))

(defn- saannot-valitsimelle [valitsin]
  (filter #(some #{valitsin} (:valitsimet %)) (saannot)))

(defn- komponenttilahde-teksti []
  (->> (file-seq (io/file perus-hakemisto))
    (filter #(.isFile %))
    (filter #(str/ends-with? (.getName %) ".cljc"))
    (sort-by #(.getPath %))
    (map slurp)
    (str/join "\n")))

(defn- juuriluokat
  "Luokat, jotka shared-komponentit asettavat komponenttien juurielementeille."
  []
  (->> (re-seq #"\((?:[\w.-]+/)?luokat\s+\"(ui-[\w-]+)\"" (komponenttilahde-teksti))
    (map second)
    distinct))

(defn- ulkomarginaali?
  [[avain arvo]]
  (and (str/starts-with? avain "margin")
    (not (every? #{"0" "auto"} (str/split arvo #"\s+")))))

(deftest juurielementeilla-ei-ole-ulkomarginaalia
  (let [luokat (juuriluokat)]
    (is (>= (count luokat) 10) "Juuriluokkien tunnistus toimii")
    (doseq [luokka luokat
            saanto (saannot-valitsimelle (str "." luokka))
            ilmoitus (filter ulkomarginaali? (:ilmoitukset saanto))]
      (is false (str "." luokka " asettaa ulkomarginaalin " ilmoitus
                  ". Väli kuuluu vanhemman gapille.")))))

(deftest sailion-sisalto-wrapperit-omistavat-lasten-valin
  (doseq [wrapper sisalto-wrapperit]
    (testing wrapper
      (let [ilmoitukset (apply merge (map :ilmoitukset (saannot-valitsimelle (str "." wrapper))))]
        (is (= "flex" (get ilmoitukset "display")))
        (is (= "column" (get ilmoitukset "flex-direction")))
        (is (contains? ilmoitukset "gap"))))))

(deftest sanasto-asettaa-jaetun-vali-tokenin
  (let [valit (get-in sanasto/sanastot [:vali :arvot])
        lahde (slurp (io/file less-hakemisto "sanasto.less"))
        vertailut (apply str (for [vali valit]
                               (str ".testi-vali-" (name vali) " { --ui-vali: @ui-vali-" (name vali) "; }\n")))
        {:keys [exit out err]} (shell/sh "node_modules/.bin/lessc"
                                 "--include-path=dev-resources/less/komponentit" "-"
                                 :in (str lahde "\n" vertailut))]
    (is (zero? exit) (str "LESS-käännös epäonnistui: " err))
    (when (zero? exit)
      (with-redefs [less-teksti (constantly out)]
        (doseq [vali valit
                sanasto ["vali" "sisennys"]
                :let [valitsin (str ".ui-" sanasto "-" (name vali))
                      kanava (str "--ui-" sanasto)
                      odotettu (get (:ilmoitukset (first (saannot-valitsimelle (str ".testi-vali-" (name vali))))) "--ui-vali")]]
          (is (and odotettu
                (some #(= odotettu (get (:ilmoitukset %) kanava))
                  (saannot-valitsimelle valitsin)))
            (str valitsin " ei aseta kanavaa " kanava " tokenin arvoon")))
        (is (= "0" (get (:ilmoitukset (first (saannot-valitsimelle ".ui-sisennys-ei")))
                     "--ui-sisennys")))))))

(deftest jaettu-vali-maarittaa-layout-komponenttien-gapin
  (doseq [valitsin vali-gap-valitsimet]
    (is (some #(= "var(--ui-vali)" (get (:ilmoitukset %) "gap"))
          (saannot-valitsimelle valitsin))
      (str valitsin " ei käytä --ui-vali-custom-propertya")))
  (is (nil? (re-find #"\.ui-(?:pino|vaaka|osio|ruudukko)-vali-" (less-teksti)))
    "Komponenttikohtaisia välivariaatioluokkia ei saa enää olla"))

(deftest savy-sanasto-maarittaa-pinnan-ja-tekstivarin
  (doseq [[savy pinta teksti] [[:ei "transparent" "inherit"]
                               [:neutraali "@gray240" "@gray25"]
                               [:info "@blue-lighter" "@blue-darker"]
                               [:varoitus "@lemon-light" "@lemon-dark"]
                               [:onnistui "@green-lighter" "@green-darker"]
                               [:virhe "@red-lighter" "@red-darker"]]
          :let [saanto (first (saannot-valitsimelle (str ".ui-savy-" (name savy))))]]
    (is (= pinta (get (:ilmoitukset saanto) "--ui-pinta")))
    (is (= teksti (get (:ilmoitukset saanto) "--ui-pinta-teksti")))))

(deftest leveys-sanasto-maarittaa-sallitut-leveydet
  (doseq [[leveys arvo] [[:pieni "8rem"]
                         [:keski "12.5rem"]
                         [:sisalto "fit-content"]
                         [:suuri "20rem"]
                         [:taysi "100%"]]
          :let [saanto (first (saannot-valitsimelle
                                (str ".ui-leveys-" (name leveys))))]]
    (is (= arvo (get (:ilmoitukset saanto) "--ui-leveys")))))

(deftest tekstityyli-ja-kortin-reuna-ovat-nimettyja-sanastoarvoja
  ;; Fonttikokoa voi muuttaa yhdessä paikassa, kun testi tarkistaa vain muuttujan nimen
  (is (= "@ui-teksti-alaotsikko"
         (get (:ilmoitukset (first (saannot-valitsimelle ".ui-tekstityyli-alaotsikko")))
           "--ui-teksti-koko")))
  (is (= "@green-dark"
         (get (:ilmoitukset (first (saannot-valitsimelle ".ui-reuna-onnistui")))
           "--ui-reuna-vari"))))

(deftest laatikon-reuna-on-nimetty-sanastoarvo
  (is (= "transparent"
         (get (:ilmoitukset (first (saannot-valitsimelle ".ui-laatikko.ui-reuna-ei")))
           "--ui-reuna-vari")))
  (is (= "transparent"
         (get (:ilmoitukset (first (saannot-valitsimelle ".ui-laatikko.ui-reuna-neutraali")))
           "--ui-reuna-vari")))
  (is (= "@red-dark"
         (get (:ilmoitukset (first (saannot-valitsimelle ".ui-reuna-virhe")))
           "--ui-reuna-vari"))))

(deftest merkki-muoto-maarittaa-badge-mitat
  (let [saanto (comp :ilmoitukset
                 #(first (saannot-valitsimelle %)))]
    (is (= "@valistys-6 @valistys-12"
           (get (saanto ".ui-merkki-muoto-tunniste") "--ui-merkki-sisareuna")))
    (is (= "@ui-reunasade-pieni"
           (get (saanto ".ui-merkki-muoto-tunniste") "--ui-merkki-reunasade")))
    (is (= "@ui-teksti-pieni"
           (get (saanto ".ui-merkki-muoto-tunniste") "--ui-merkki-tekstikoko")))
    (is (= "400"
           (get (saanto ".ui-merkki-muoto-tunniste") "--ui-merkki-paino")))
    (is (= "1"
           (get (saanto ".ui-merkki-muoto-tunniste") "--ui-merkki-rivikorkeus")))))

(deftest otsikoton-suodatin-kohdistaa-kontrollin-syoteriville
  (let [saanto (first (saannot-valitsimelle ".ui-suodatin-ilman-otsikkoa > *"))]
    (is (= "flex" (get (:ilmoitukset saanto) "display")))
    (is (= "center" (get (:ilmoitukset saanto) "align-items")))
    (is (= "@ui-kontrolli-korkeus" (get (:ilmoitukset saanto) "min-height")))))

(deftest laatikko-ja-kortti-erottavat-sisennyksen-ja-valin
  (let [laatikko (apply merge (map :ilmoitukset (saannot-valitsimelle ".ui-laatikko")))
        kortti-otsake (apply merge (map :ilmoitukset (saannot-valitsimelle ".ui-kortti-otsake")))
        kortti-sisalto (apply merge (map :ilmoitukset (saannot-valitsimelle ".ui-kortti-sisalto")))]
    (is (= "var(--ui-vali)" (get laatikko "gap")))
    (is (= "var(--ui-vali)" (get kortti-sisalto "gap")))
    (is (= "var(--ui-sisennys, 0)" (get laatikko "padding")))
    (is (= "var(--ui-sisennys, 0)" (get kortti-sisalto "padding")))
    (is (= "var(--ui-sisennys, 0) var(--ui-sisennys, 0) 0" (get kortti-otsake "padding")))))

(deftest tiivis-kortti-poistaa-otsakkeen-ja-sisallon-valisen-sisennyksen
  (is (= "0" (get (:ilmoitukset (first (saannot-valitsimelle ".ui-kortti-tiiviys-tiivis")))
               "--ui-kortti-sisalto-ylasisennys")))
  (is (= "var(--ui-sisennys, 0)"
         (get (:ilmoitukset (first (saannot-valitsimelle ".ui-kortti-tiiviys-normaali")))
           "--ui-kortti-sisalto-ylasisennys")))
  (is (some #(= "var(--ui-kortti-sisalto-ylasisennys, var(--ui-sisennys, 0))" (get (:ilmoitukset %) "padding-top"))
        (saannot-valitsimelle ".ui-kortti-otsake + .ui-kortti-sisalto"))))

(deftest kortti-ja-kentat-kayttavat-sanastoarvoja
  (is (some #(and (= "var(--ui-pinta)" (get (:ilmoitukset %) "background"))
               (= "var(--ui-pinta-teksti)" (get (:ilmoitukset %) "color")))
        (saannot-valitsimelle ".ui-kortti")))
  (doseq [valitsin [".ui-suodatin" ".ui-kenttaryhma"]]
    (is (some #(and (= "var(--ui-leveys)" (get (:ilmoitukset %) "width"))
                 (= "100%" (get (:ilmoitukset %) "max-width")))
          (saannot-valitsimelle valitsin)))))

(deftest kortin-otsikon-ja-kuvauksen-vali-kuuluu-vanhemmalle
  (let [otsake (apply merge (map :ilmoitukset (saannot-valitsimelle ".ui-kortti-otsake-sisalto")))
        kuvaus (apply merge (map :ilmoitukset (saannot-valitsimelle ".ui-kortti-kuvaus")))]
    (is (= "flex" (get otsake "display")))
    (is (= "column" (get otsake "flex-direction")))
    (is (= "@ui-vali-minimi" (get otsake "gap")))
    (is (empty? (filter ulkomarginaali? kuvaus)))))

(deftest kortti-ei-rajota-ulkoista-sisaltoa
  (is (some #(= "visible" (get (:ilmoitukset %) "overflow"))
        (saannot-valitsimelle ".ui-kortti"))))

(deftest suljetun-kortin-sisalto-ei-vie-tilaa
  (is (some #(= "none" (get (:ilmoitukset %) "display"))
        (saannot-valitsimelle ".ui-kortti-sisalto[hidden]"))
    "Pelkkä hidden-attribuutti ei piilota flex-säiliötä."))

(deftest tietolistan-solut-venyvat-yhteisen-rivin-korkuisiksi
  (is (some #(= "stretch" (get (:ilmoitukset %) "align-self"))
        (saannot-valitsimelle ".ui-tietolista-otsikko")))
  (is (some #(= "stretch" (get (:ilmoitukset %) "align-self"))
        (saannot-valitsimelle ".ui-tietolista-arvo"))))
