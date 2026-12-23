(ns harja.ui.perus.sanasto-less-test
  "CLJC↔LESS-pariteettivahti käännetyn CSS:n pohjalta.

  Vahdittavat ovat uudet `ui-*`-sanastot. Legacy-sanasto (`:omistaja :legacy`, esim. `nappi-*`)
  on rajattu orpo-luokka- ja kanavatarkistusten ulkopuolelle, koska sen luokkia käytetään vielä
  portaamattomien nappien paikallisissa tyyleissä. Legacy-arvojen puuttuminen tarkistetaan silti.

  Nimisääntö: etuliite `<etuliite>-` on varattu sanaston arvoille. Käännetyssä CSS:ssä jokainen
  tällä etuliitteellä alkava luokka on jonkin sanaston arvo, muuten se on virhe. Luokan alkuperää
  (mixin, tiedosto) ei selvitetä."
  (:require [clojure.java.shell :as shell]
            [clojure.set :as set]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [harja.ui.perus.sanasto :as sanasto]))

(def ^:private sovellus-less "dev-resources/less/application.less")
(def ^:private laadunseuranta-less "dev-resources/less/laadunseuranta/laadunseuranta.less")
(def ^:private ruudukko-less "dev-resources/less/komponentit/ruudukko.less")

(def ^:private ohje
  "src/cljc/harja/ui/perus/README.md")

(defn kaanna-less
  "Kääntää LESS-lähteen CSS:ksi lessc:llä. Syöte annetaan stdin:iin."
  [syote]
  (let [{:keys [exit out err]} (shell/sh "node_modules/.bin/lessc" "--include-path=dev-resources/less/komponentit" "-" :in syote)]
    (when-not (zero? exit)
      (throw (ex-info "LESS-käännös epäonnistui" {:virhe err})))
    out))

(defn- kaanna-tiedosto [polku]
  (let [{:keys [exit out err]} (shell/sh "node_modules/.bin/lessc" polku)]
    (when-not (zero? exit)
      (throw (ex-info "LESS-käännös epäonnistui" {:tiedosto polku :virhe err})))
    out))

(def ^:private kaannetyt-css
  "Kumpikin todellinen CSS-sisääntulo käännetään kerran testiajossa."
  (delay (into {} (map (juxt identity kaanna-tiedosto)) [sovellus-less laadunseuranta-less])))

(defn- ilman-kommentteja [css]
  (str/replace css #"(?s)/\*.*?\*/" ""))

(defn css-luokat
  "Käännetyn CSS:n valitsimissa esiintyvät luokkanimet."
  [css]
  (into #{}
    (comp (map second)
      (remove #(str/starts-with? (str/triml %) "@"))
      (map #(str/replace % #"\[[^\]]*\]" ""))
      (mapcat #(map second (re-seq #"\.(-?[_a-zA-Z][\w-]*)" %))))
    (re-seq #"([^{}]+)\{" (ilman-kommentteja css))))

(defn- etuliite [sanastot sanasto-id]
  (or (get-in sanastot [sanasto-id :etuliite]) (str "ui-" (name sanasto-id))))

(defn- luokka [sanastot sanasto-id arvo]
  (str (etuliite sanastot sanasto-id) "-" (name arvo)))

(defn- less-sanastot
  "Sanastot, joiden arvot toteutetaan LESS-luokilla (ei renderöijä-sanastoja)."
  [sanastot]
  (filter (fn [[_ {:keys [toteutus]}]] (= :less (or toteutus :less))) sanastot))

(defn viesti-puuttuva-luokka
  "Virheilmoitus, kun sanaston arvolle ei löydy LESS-luokkaa."
  [luokka sanasto-id arvo less]
  (str "Sanastosta " sanasto-id " puuttuu LESS-luokka arvolle " arvo ". "
    "Lisää tiedostoon " less " kopioitava sääntö: ." luokka " { }. "
    "Ohje: " ohje "."))

(defn viesti-orpo-luokka
  "Virheilmoitus, kun sanaston etuliitteellä alkava luokka ei vastaa yhtään arvoa."
  [luokka sanasto-id less]
  (str "LESS-luokka ." luokka " käyttää sanaston " sanasto-id " etuliitettä, mutta ei vastaa sen arvoa. "
    "Poista sääntö, nimeä luokka uudelleen tai lisää vastaava arvo sanastoon (sanaston LESS: " less "). "
    "Ohje: " ohje "."))

(defn puuttuvat-luokat
  "Viestit sanaston arvoista, joille ei löydy luokkaa joukosta `luokat`."
  [sanastot luokat]
  (vec (for [[sanasto-id {:keys [arvot less]}] (less-sanastot sanastot)
             arvo (sort arvot)
             :let [nimi (luokka sanastot sanasto-id arvo)]
             :when (not (luokat nimi))]
         (viesti-puuttuva-luokka nimi sanasto-id arvo less))))

(defn orvot-luokat
  "Viestit luokista, jotka alkavat ei-legacy-sanaston etuliitteellä mutta eivät ole yhdenkään sanaston arvo."
  [sanastot luokat]
  (let [arvoluokat (into #{} (for [[sanasto-id {:keys [arvot]}] (less-sanastot sanastot)
                                   arvo arvot]
                               (luokka sanastot sanasto-id arvo)))]
    (vec (for [[sanasto-id {:keys [omistaja less]}] (less-sanastot sanastot)
               :when (not= :legacy omistaja)
               nimi (sort luokat)
               :when (and (str/starts-with? nimi (str (etuliite sanastot sanasto-id) "-"))
                       (not (arvoluokat nimi)))]
           (viesti-orpo-luokka nimi sanasto-id less)))))

(defn nimitormaykset
  "Viestit luokkanimistä, jotka usea sanasto tuottaa (esim. `:a` + `:b-c` ja `:a-b` + `:c`)."
  [sanastot]
  (let [nimet (for [[sanasto-id {:keys [arvot]}] (less-sanastot sanastot)
                    arvo arvot]
                [(luokka sanastot sanasto-id arvo) sanasto-id])]
    (vec (for [[nimi parit] (sort-by key (group-by first nimet))
               :let [idt (sort (map second parit))]
               :when (> (count idt) 1)]
           (str "Luokan ." nimi " tuottavat useat sanastot: " (str/join ", " idt)
             ". Korjaa sanaston arvo tai etuliite.")))))

(defn luokkien-kanavat
  "Luokka -> sen CSS-lohkoissa (myös mediaehdoissa) asetetut `--ui-*`-kanavat."
  [css]
  (reduce (fn [tulos [_ valitsimet sisalto]]
            (let [kanavat (into #{} (map second) (re-seq #"(--ui-[\w-]+)\s*:" sisalto))]
              (reduce (fn [tulos valitsin]
                        (if-let [[_ luokka] (re-matches #"\s*\.([\w-]+)\s*" valitsin)]
                          (update tulos luokka (fnil set/union #{}) kanavat)
                          tulos))
                tulos (str/split valitsimet #","))))
    {} (re-seq #"([^{}]+)\{([^{}]*)\}" (ilman-kommentteja css))))

(defn- kanavasanastot
  "Sanastot, joiden luokkien sisältö on rajattu `:kanavat`-metadatan mukaan."
  [sanastot]
  (remove (fn [[_ {:keys [omistaja toteutus]}]] (or (= :legacy omistaja) (= :renderoija toteutus))) sanastot))

(defn kanavavirheet [sanastot css]
  (let [luokat (luokkien-kanavat css)]
    (vec (for [[id {:keys [arvot kanavat]}] (kanavasanastot sanastot)
               arvo arvot
               :let [nimi (luokka sanastot id arvo)
                     toteutuneet (get luokat nimi)]
               :when (not= kanavat toteutuneet)]
           (str "Sanaston " id " luokan ." nimi " kanavat ovat " toteutuneet
             ", mutta metadatassa " kanavat ". Korjaa sanaston :kanavat tai CSS-luokka.")))))

(defn sanastoluokkien-sisaltovirheet [sanastot css]
  (let [kanavat (into {} (for [[id {:keys [arvot kanavat]}] (kanavasanastot sanastot)
                               arvo arvot]
                           [(luokka sanastot id arvo) kanavat]))]
    (vec (for [[_ valitsimet sisalto] (re-seq #"([^{}]+)\{([^{}]*)\}" (ilman-kommentteja css))
               valitsin (str/split valitsimet #",")
               :let [[_ nimi] (re-matches #"\s*\.([\w-]+)\s*" valitsin)
                     sallitut (get kanavat nimi)]
               :when sallitut
               [_ ominaisuus] (re-seq #"(?:^|;)\s*([\w-]+)\s*:" sisalto)
               :when (not (contains? sallitut ominaisuus))]
           (str "Sanastoluokka ." nimi " sisältää muun kuin kanavaominaisuuden " ominaisuus
             ". Siirrä komponenttityyli komponentin omaan luokkaan.")))))

;; Yksikkötestit: pienet LESS-lähteet ja sanastodata

(deftest luokat-poimitaan-kaannetysta-cssasta
  (let [css (kaanna-less (str ".luo(@nimi) { .ui-vali-@{nimi} { --ui-vali: 1px; } } "
                           ".luo(keski); .luo(orpo); "
                           ".ui-vali-suora { color: red; } "
                           "@media (min-width: 40rem) { .alue > .ui-vali-media:hover { color: red; } } "
                           "[data-x=\".ui-vali-attribuutti\"] { color: red; } "
                           ".kuva { background: url(kuva.png); width: 1.5em; }"))
        luokat (css-luokat css)]
    (is (every? luokat ["ui-vali-keski" "ui-vali-orpo" "ui-vali-suora" "ui-vali-media" "alue" "kuva"])
      "mixinin tuottamat, suorat ja mediaan sisäkkäiset luokat löytyvät")
    (is (not-any? luokat ["ui-vali-attribuutti" "png" "5em"])
      "attribuutin arvo, tiedostopääte ja desimaali eivät ole luokkia")))

(deftest puuttuvat-ja-orvot-luokat-raportoidaan
  (let [sanastot {:vali {:arvot #{:keski :puuttuva} :less "sanasto.less"}
                  :vanha {:arvot #{:yksi} :omistaja :legacy :etuliite "vanha" :less "vanha.less"}
                  :ikoni {:arvot #{:lisaa} :toteutus :renderoija}}
        luokat #{"ui-vali-keski" "ui-vali-orpo" "vanha-muu" "ui-ikoni-muu"}]
    (is (= #{(viesti-puuttuva-luokka "ui-vali-puuttuva" :vali :puuttuva "sanasto.less")
             (viesti-puuttuva-luokka "vanha-yksi" :vanha :yksi "vanha.less")}
           (set (puuttuvat-luokat sanastot luokat)))
      "puuttuva arvo raportoidaan, renderöijä-sanastolta ei vaadita luokkaa")
    (is (= [(viesti-orpo-luokka "ui-vali-orpo" :vali "sanasto.less")]
           (orvot-luokat sanastot luokat))
      "orpo luokka raportoidaan; legacy ja renderöijä jäävät tarkistuksen ulkopuolelle")
    (is (empty? (orvot-luokat {:a {:arvot #{:b-c}} :a-b {:arvot #{:c}}} #{"ui-a-b-c"}))
      "toisen sanaston arvo ei ole orpo")))

(deftest viestit-ohjeistavat-korjaukseen
  (let [puuttuva (viesti-puuttuva-luokka "ui-savy-kiitos" :savy :kiitos "sanasto.less")
        orpo (str/lower-case (viesti-orpo-luokka "ui-savy-vanha" :savy "sanasto.less"))]
    (is (str/includes? puuttuva ".ui-savy-kiitos {") "puuttuva luokka sisältää kopioitavan säännön")
    (is (str/includes? puuttuva "sanasto.less"))
    (is (and (str/includes? orpo "poista") (str/includes? orpo "lisää"))
      "orpo luokka kertoo korjausvaihtoehdot")))

(deftest sanastot-eivat-tuota-samaa-luokkanimea
  (is (empty? (nimitormaykset {:a {:arvot #{:b}} :c {:arvot #{:b}}})))
  (let [virheet (nimitormaykset {:a {:arvot #{:b-c}} :a-b {:arvot #{:c}}
                                 :ikoni {:arvot #{:b-c} :toteutus :renderoija :etuliite "ui-a"}})]
    (is (= 1 (count virheet)) "renderöijä ei tuota luokkaa")
    (is (every? #(str/includes? (first virheet) %) ["ui-a-b-c" ":a" ":a-b"]))))

(deftest kaannetyn-cssn-kanavien-pariteetti
  (let [css (kaanna-less ".kanavat() { --ui-ensimmainen: 1; --ui-toinen: 2; } .ui-koe-yksi { .kanavat(); }")
        oikea {:koe {:arvot #{:yksi} :kanavat #{"--ui-ensimmainen" "--ui-toinen"}}}]
    (is (empty? (kanavavirheet oikea css)) "mixinin tuottamat molemmat kanavat hyväksytään")
    (is (seq (kanavavirheet (assoc-in oikea [:koe :kanavat] #{"--ui-ensimmainen"}) css))
      "ilmoittamaton kanava hylätään")
    (is (seq (kanavavirheet (assoc-in oikea [:koe :kanavat] #{"--ui-ensimmainen" "--ui-puuttuva"}) css))
      "puuttuva ja väärä kanava hylätään")
    (is (seq (kanavavirheet (assoc-in oikea [:koe :arvot] #{:puuttuva}) css))
      "puuttuva luokka hylätään")
    (is (empty? (kanavavirheet {:ikoni {:toteutus :renderoija :kanavat #{} :arvot #{:lisaa}}
                                :nappivariantti {:omistaja :legacy :kanavat #{} :arvot #{:ensisijainen}}} css))
      "renderöijältä ja legacyltä ei vaadita kanavaluokkia")
    (is (= {"ui-koe-a" #{"--ui-eka" "--ui-toka"} "ui-koe-b" #{"--ui-eka"}}
           (luokkien-kanavat (kaanna-less ".ui-koe-a, .ui-koe-b { --ui-eka: 1; } @media (min-width: 40rem) { .ui-koe-a { --ui-toka: 2; } }")))
      "kanavat kerätään ryhmittäin ja mediaehdoissa")))

(deftest sanastoluokka-ei-sisalla-komponenttityyleja
  (let [sanastot {:koe {:arvot #{:yksi :kaksi} :kanavat #{"--ui-koe"}}
                  :ikoni {:arvot #{:lisaa} :toteutus :renderoija :kanavat #{}}
                  :vanha {:arvot #{:yksi} :omistaja :legacy :kanavat #{}}}
        oikea (kaanna-less ".ui-koe-yksi, .ui-koe-kaksi { --ui-koe: red; } @media (min-width: 40rem) { .ui-koe-yksi { --ui-koe: blue; } } .ui-ikoni-lisaa, .ui-vanha-yksi { color: blue; }")
        ristiriita (kaanna-less ".ui-koe-yksi, .ui-koe-kaksi { --ui-koe: red; color: blue; }")]
    (is (empty? (sanastoluokkien-sisaltovirheet sanastot oikea)))
    (doseq [nimi ["ui-koe-yksi" "ui-koe-kaksi"]]
      (is (some #(and (str/includes? % nimi) (str/includes? % "color"))
            (sanastoluokkien-sisaltovirheet sanastot ristiriita))))))

;; Todelliset sanastot ja CSS-sisääntulot

(deftest sanaston-toteutus-oletus-on-less
  (is (= :less (sanasto/toteutus :savy)))
  (is (= :less (sanasto/toteutus :vali))))

(deftest sanastojen-arvot-vastaavat-kaannettya-cssaa
  (let [css @kaannetyt-css]
    (testing "jokaisella LESS-sanaston arvolla on luokka sovelluksen CSS:ssä"
      (doseq [virhe (puuttuvat-luokat sanasto/sanastot (css-luokat (css sovellus-less)))]
        (is false virhe)))
    (doseq [sisaanmeno [sovellus-less laadunseuranta-less]]
      (testing (str "sanaston etuliitteellä ei ole orpoja luokkia: " sisaanmeno)
        (doseq [virhe (orvot-luokat sanasto/sanastot (css-luokat (css sisaanmeno)))]
          (is false virhe))))
    (testing "sanastot eivät tuota samaa luokkanimeä"
      (doseq [virhe (nimitormaykset sanasto/sanastot)]
        (is false virhe)))))

(deftest sanastojen-kanavat-vastaavat-kaannettya-cssaa
  (let [css (@kaannetyt-css sovellus-less)]
    (doseq [virhe (concat (kanavavirheet sanasto/sanastot css)
                    (sanastoluokkien-sisaltovirheet sanasto/sanastot css))]
      (is false virhe))))

;; Ruudukon CSS-käyttäytyminen

(deftest ruudukon-kapean-palstamaaran-saannot-kaantyvat
  (let [css (kaanna-less (slurp ruudukko-less))]
    (is (str/includes? css "@media (max-width: 48rem)"))
    (doseq [palstoja (range 1 7)]
      (is (str/includes? css
            (str ".ui-ruudukko.ui-ruudukko-palstoja-kapea-" palstoja
              " {\n    grid-template-columns: repeat(" palstoja ", minmax(0, 1fr));"))))))

(deftest ruudukko-sallii-pitkan-sanan-rivittamisen
  (let [css (@kaannetyt-css sovellus-less)
        palstat (map second (re-seq #"--ui-ruudukko-palstat:\s*([^;]+);" css))]
    (is (re-find #"(?s)\.ui-ruudukko > \* \{[^}]*min-width: 0;[^}]*overflow-wrap: anywhere;" css)
      "ruudukon palstan pitkä sana rivittyy eikä aiheuta vaakaylivuotoa")
    (is (seq palstat))
    (doseq [palsta (filter #(str/includes? % "fr") palstat)]
      (is (re-matches #"(minmax\(0, \d+fr\)\s*)+" palsta)
        (str "jokainen palsta saa kutistua nollaan: " palsta)))))
