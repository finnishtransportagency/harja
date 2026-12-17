(ns harja.ui.perus.sanasto-less-test
  "CLJC↔LESS-pariteettivahti: jokaisen sanaston arvo on LESS-luokka ja jokainen sanastoon
  kuuluva LESS-luokka vastaa sanaston arvoa.

  Legacy-nappien nimetyt käyttövalitsimet ja oman legacy-toteutuksen sisäiset säännöt
  ovat alla kuvattuja rajattuja N6-poikkeuksia. Täydellisen dynaamisen LESS-alkuperän
  avoimet hyväksymisesimerkit ja ajokomento ovat test-resources/harja/ui/perus/
  sanasto_less_dynaaminen_acceptance.clj -tiedostossa."
  (:require [clojure.java.io :as io]
            [clojure.java.shell :as shell]
            [clojure.set :as set]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [harja.ui.perus.sanasto :as sanasto]))

(def ^:private less-juuri "dev-resources/less")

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
    "." (sanasto/etuliite sanasto-id) "-" (name arvo) " { }. "
    "Ohje: " ohje "."))

(defn viesti-orpo-luokka
  "Virheilmoitus, kun sanastoon kuuluva LESS-luokka ei vastaa yhtään arvoa."
  [sanasto-id luokka less]
  (str "LESS-luokka ." luokka " tiedostossa " less " ei vastaa sanaston " sanasto-id " arvoa. "
    "Poista sääntö tiedostosta " less " tai lisää vastaava arvo sanasto.cljc:n :arvot-listaan. "
    "Ohje: " ohje "."))

(defn- tiedosto-nimella [nimi]
  (->> (file-seq (io/file less-juuri))
    (filter #(and (.isFile %) (= nimi (.getName %))))))

(declare kaanna-less css-valitsimien-luokat)

(defn- luokat-tiedostoista [tiedostot]
  (into #{}
    (mapcat (fn [tiedosto]
              (let [lahde (slurp tiedosto)
                    lahdeluokat (map second (re-seq #"(?m)^\.([\w-]+)" lahde))]
                (if (= (.getPath tiedosto) (str less-juuri "/komponentit/sanasto.less"))
                  (concat lahdeluokat (map first (css-valitsimien-luokat (kaanna-less lahde))))
                  lahdeluokat))))
    tiedostot))

(deftest sanastotiedoston-luokat-loytyvat-myos-generoituina
  (let [tiedosto (io/file less-juuri "komponentit/sanasto.less")
        alkuperainen-slurp slurp
        syote (str ".luo(@nimi) { .ui-vali-@{nimi} { --ui-vali: 1px; } } "
                ".luo(keski); .luo(orpo);\n"
                ".ui-vali-lahdeorpo {}")]
    (with-redefs [slurp (fn [kohde & args]
                          (if (= kohde tiedosto) syote (apply alkuperainen-slurp kohde args)))]
      (let [luokat (luokat-tiedostoista [tiedosto])]
        (is (contains? luokat "ui-vali-keski") "mixinillä toteutettu arvo löytyy")
        (is (contains? luokat "ui-vali-orpo") "mixinillä toteutettu orpo löytyy")
        (is (contains? luokat "ui-vali-lahdeorpo") "tyhjäkin lähdeluokka löytyy")
        (is (not (contains? luokat "ui-vali-puuttuva")) "puuttuva arvo ei ilmesty luokkiin")))))

(defn- kaanna-less [syote]
  (let [{:keys [exit out err]} (shell/sh "node_modules/.bin/lessc" "--include-path=dev-resources/less/komponentit" "-" :in syote)]
    (when-not (zero? exit)
      (throw (ex-info "LESS-käännös epäonnistui" {:virhe err})))
    out))

(defn luokkien-kanavat [css]
  (let [css (str/replace css #"(?s)/\*.*?\*/" "")]
    (reduce (fn [tulos [_ valitsimet sisalto]]
              (let [kanavat (into #{} (map second) (re-seq #"(--ui-[\w-]+)\s*:" sisalto))]
                (reduce (fn [tulos valitsin]
                          (if-let [[_ luokka] (re-matches #"\s*\.([\w-]+)\s*" valitsin)]
                            (update tulos luokka (fnil set/union #{}) kanavat)
                            tulos))
                  tulos (str/split valitsimet #","))))
      {} (re-seq #"([^{}]+)\{([^{}]*)\}" css))))

(defn kanavavirheet [sanastot css]
  (let [luokat (luokkien-kanavat css)]
    (into []
      (for [[id {:keys [arvot kanavat etuliite omistaja toteutus]}] sanastot
            :when (not (or (= :legacy omistaja) (= :renderoija toteutus)))
            arvo arvot
            :let [luokka (str (or etuliite (str "ui-" (name id))) "-" (name arvo))
                  toteutuneet (get luokat luokka)]
            :when (not= kanavat toteutuneet)]
        (str "Sanaston " id " luokan ." luokka " kanavat ovat " toteutuneet
          ", mutta metadatassa " kanavat ". Korjaa sanaston :kanavat tai CSS-luokka.")))))

(def ^:private css-valitsimet-js
  (str
    "function escapeAt(s, i) {\n"
    "  let j = i + 1, hex = ''; while (j < s.length && hex.length < 6 && /[0-9a-f]/i.test(s[j])) hex += s[j++];\n"
    "  if (hex) { if (j < s.length && /\\s/.test(s[j])) j++; const n = parseInt(hex, 16); return [n > 0 && n <= 0x10ffff ? String.fromCodePoint(n) : '\\ufffd', j]; }\n"
    "  return [s[j] || '', j + 1];\n"
    "}\n"
    "function maskCss(s) {\n"
    "  const clean = s.split(''), masked = s.split(''); let quote = '';\n"
    "  for (let i = 0; i < s.length; i++) { const c = s[i];\n"
    "    if (quote) { if (c === '\\\\') { i++; continue; } if (c === quote) quote = ''; else if (c === '{' || c === '}') masked[i] = ' '; continue; }\n"
    "    if (c === '\"' || c === \"'\") { quote = c; continue; }\n"
    "    if (c === '\\\\') { i++; continue; }\n"
    "    if (c === '/' && s[i + 1] === '*') {\n"
    "      let end = s.indexOf('*/', i + 2); if (end < 0) throw new Error('Sulkematon CSS-kommentti'); end += 2;\n"
    "      while (i < end) { if (s[i] !== '\\n' && s[i] !== '\\r') clean[i] = masked[i] = ' '; i++; } i--;\n"
    "    }\n"
    "  } return [clean.join(''), masked.join('')];\n"
    "}\n"
    "function selectors(s) {\n"
    "  const result = []; let start = 0, bracket = 0, paren = 0, quote = '';\n"
    "  for (let i = 0; i < s.length; i++) { const c = s[i];\n"
    "    if (c === '\\\\') { i = escapeAt(s, i)[1] - 1; continue; }\n"
    "    if (quote) { if (c === quote) quote = ''; continue; }\n"
    "    if (c === '\"' || c === \"'\") { quote = c; continue; }\n"
    "    if (c === '[') bracket++; else if (c === ']') bracket--;\n"
    "    else if (!bracket && c === '(') paren++; else if (!bracket && c === ')') paren--;\n"
    "    else if (!bracket && !paren && c === ',') { result.push([s.slice(start, i), start]); start = i + 1; }\n"
    "  } result.push([s.slice(start), start]); return result;\n"
    "}\n"
    "function classes(s) {\n"
    "  const result = []; let bracket = 0, quote = '';\n"
    "  for (let i = 0; i < s.length; i++) { const c = s[i];\n"
    "    if (c === '\\\\') { i = escapeAt(s, i)[1] - 1; continue; }\n"
    "    if (quote) { if (c === quote) quote = ''; continue; }\n"
    "    if (c === '\"' || c === \"'\") { quote = c; continue; }\n"
    "    if (c === '[') { bracket++; continue; } if (c === ']') { bracket--; continue; }\n"
    "    if (bracket || c !== '.') continue;\n"
    "    let j = i + 1, name = ''; while (j < s.length) {\n"
    "      if (s[j] === '\\\\') { const e = escapeAt(s, j); name += e[0]; j = e[1]; }\n"
    "      else if (/[a-z0-9_-]/i.test(s[j]) || s.charCodeAt(j) >= 128) name += s[j++]; else break;\n"
    "    } if (name) result.push([name, i]); i = j - 1;\n"
    "  } return result;\n"
    "}\n"))

(defn- css-valitsimien-luokat [css]
  (let [js (str css-valitsimet-js
             "const [css, masked] = maskCss(require('fs').readFileSync(0, 'utf8'));\n"
             "for (const token of masked.matchAll(/([^{}]*)\\{|\\}/g)) {\n"
             "  if (token[0] === '}' || token[1].trim().startsWith('@')) continue;\n"
             "  for (const [raw] of selectors(css.slice(token.index, token.index + token[1].length))) for (const [name] of classes(raw))\n"
             "    console.log(name + '\\t' + raw.trim().replace(/\\s+/g, ' '));\n"
             "}")
        {:keys [exit out err]} (shell/sh "node" "-e" js :in css)]
    (when-not (zero? exit)
      (throw (ex-info "CSS-valitsimien lukeminen epäonnistui" {:virhe err})))
    (map #(str/split % #"\t" 2) (str/split-lines out))))

(defn luokkien-alkuperat
  "Luokkanimi -> alkuperien joukko. Komponenttien CSS annetaan erikseen lähdetiedostoittain,
  jotta sanastoluokan nimi ei peitä toisen tiedoston samannimistä luokkaa."
  [sanastot komponenttien-css & [{:keys [sallitut-kaytot]}]]
  (let [sanastoalkuperat
        (reduce (fn [tulos [id {:keys [arvot etuliite less toteutus]}]]
                  (if (= :renderoija toteutus)
                    tulos
                    (reduce (fn [tulos arvo]
                              (update tulos (str (or etuliite (str "ui-" (name id))) "-" (name arvo))
                                (fnil conj #{}) {:tyyppi :sanasto :sanasto id :arvo arvo :less less}))
                      tulos arvot)))
          {} sanastot)]
    (reduce-kv (fn [tulos less css]
                 (let [;; Pelkkä valitsimen muoto ei erota käyttöä uudesta alkuperästä.
                       luokat (into #{} (comp (remove (fn [[luokka valitsin]]
                                                        (contains? sallitut-kaytot [less valitsin luokka])))
                                          (map first))
                                (css-valitsimien-luokat css))]
                   (reduce #(update %1 %2 (fnil conj #{}) {:tyyppi :komponentti :less less})
                     tulos luokat)))
      sanastoalkuperat komponenttien-css)))

(defn luokkatormaysvirheet
  "Raportoi luokat, joilla on sanastoalkuperän lisäksi toinen erillinen alkuperä."
  [alkuperat]
  (into []
    (for [[luokka osapuolet] (sort-by key alkuperat)
          :when (and (> (count osapuolet) 1) (some #(= :sanasto (:tyyppi %)) osapuolet))]
      (str "Luokan ." luokka " alkuperät törmäävät: " (pr-str (sort-by pr-str osapuolet))
        ". Korjaa sanaston arvo, etuliite tai komponentin luokkanimi."))))

(defn sanastoluokkien-sisaltovirheet [sanastot css]
  (let [kanavat (into {}
                  (for [[id {:keys [arvot kanavat etuliite toteutus omistaja]}] sanastot
                        :when (not (or (= :renderoija toteutus) (= :legacy omistaja)))
                        arvo arvot]
                    [(str (or etuliite (str "ui-" (name id))) "-" (name arvo)) kanavat]))
        css (str/replace css #"(?s)/\*.*?\*/" "")]
    (into []
      (for [[_ valitsimet sisalto] (re-seq #"([^{}]+)\{([^{}]*)\}" css)
            valitsin (str/split valitsimet #",")
            :let [[_ luokka] (re-matches #"\s*\.([\w-]+)\s*" valitsin)
                  sallitut (get kanavat luokka)]
            :when sallitut
            [_ ominaisuus] (re-seq #"(?:^|;)\s*([\w-]+)\s*:" sisalto)
            :when (not (contains? sallitut ominaisuus))]
        (str "Sanastoluokka ." luokka " sisältää muun kuin kanavaominaisuuden " ominaisuus
          ". Siirrä komponenttityyli komponentin omaan luokkaan.")))))

(deftest sanastoluokka-ei-sisalla-komponenttityyleja
  (let [sanastot {:koe {:arvot #{:yksi :kaksi} :kanavat #{"--ui-koe"}}
                  :ikoni {:arvot #{:lisaa} :toteutus :renderoija :kanavat #{}}
                  :vanha {:arvot #{:yksi} :omistaja :legacy :kanavat #{}}}
        oikea (kaanna-less ".ui-koe-yksi, .ui-koe-kaksi { --ui-koe: red; } @media (min-width: 40rem) { .ui-koe-yksi { --ui-koe: blue; } } .ui-ikoni-lisaa, .ui-vanha-yksi { color: blue; }")
        ristiriita (kaanna-less ".ui-koe-yksi, .ui-koe-kaksi { --ui-koe: red; color: blue; }")]
    (is (empty? (sanastoluokkien-sisaltovirheet sanastot oikea)))
    (doseq [luokka ["ui-koe-yksi" "ui-koe-kaksi"]]
      (is (some #(and (str/includes? % luokka) (str/includes? % "color"))
            (sanastoluokkien-sisaltovirheet sanastot ristiriita))))))

(deftest luokkanimien-alkuperat-ja-tormaykset
  (let [sanastot {:a {:arvot #{:b-c} :less "sanasto.less"}
                  :a-b {:arvot #{:c} :less "sanasto.less"}
                  :ikoni {:toteutus :renderoija :etuliite "ui-a" :arvot #{:b-c}}}
        css (kaanna-less ".luokat() { .ui-a-b-c { color: red; } } .luokat(); @media (min-width: 40rem) { .ui-a-b-c { color: blue; } }")
        alkuperat (luokkien-alkuperat sanastot {"komponentit/koe.less" css})
        osapuolet (get alkuperat "ui-a-b-c")
        virhe (first (luokkatormaysvirheet alkuperat))]
    (is (= #{{:tyyppi :sanasto :sanasto :a :arvo :b-c :less "sanasto.less"}
             {:tyyppi :sanasto :sanasto :a-b :arvo :c :less "sanasto.less"}
             {:tyyppi :komponentti :less "komponentit/koe.less"}}
           osapuolet)
      "sanastot ja mixinin tuottama komponenttiluokka säilyttävät eri alkuperänsä; renderer ei tuota luokkaa")
    (is (= 1 (count (luokkatormaysvirheet alkuperat))) "sama nimi aiheuttaa yhden törmäyksen")
    (is (every? #(str/includes? (or virhe "") %) ["ui-a-b-c" ":a" ":a-b" "koe.less" "Korjaa"])
      "virhe kertoo luokan, osapuolet ja korjauksen")))

(deftest luokkatormays-erottaa-alkuperat-eika-media-toistoja
  (let [sanastot {:koe {:arvot #{:yksi} :less "sanasto.less"}}
        css (kaanna-less ".ui-koe-yksi { color: red; } @media (min-width: 40rem) { .ui-koe-yksi { color: blue; } }")
        alkuperat (luokkien-alkuperat sanastot {"komponentit/koe.less" css})]
    (is (seq (luokkatormaysvirheet alkuperat))
      "sanastonimen perusteella ei saa peittää komponentin väärää samannimistä luokkaa")
    (is (empty? (luokkatormaysvirheet
                  (luokkien-alkuperat {} {"komponentit/koe.less" css})))
      "saman komponenttiluokan media-toisto ei ole törmäys")
    (is (seq (luokkatormaysvirheet
               (luokkien-alkuperat {:a {:arvot #{:b-c}} :a-b {:arvot #{:c}}} {})))
      "kahden sanaston sama luokkanimi on törmäys ilman komponenttiakin")
    (is (seq (luokkatormaysvirheet
               (luokkien-alkuperat sanastot {"koe.less" ".ui-koe-yksi.ui-muu:hover { color: red; }"})))
      "sanastoluokan niminen komponenttiankkuri tunnistetaan myös yhdistelmävalitsimesta")
    (is (contains? (luokkien-alkuperat {:nappivariantti {:omistaja :legacy :etuliite "nappi"
                                                         :arvot #{:ensisijainen} :less "napit.less"}} {})
          "nappi-ensisijainen")
      "legacy tuottaa edelleen sanastoluokan")
    (is (empty? (luokkien-alkuperat {:ikoni {:toteutus :renderoija :arvot #{:lisaa}}} {}))
      "renderer ei lisää alkuperää ilman LESS-luokkaa")))

(deftest sanastoluokka-komponentin-valitsimen-ehtona-ei-ole-uusi-alkupera
  (let [sanastot {:koe {:arvot #{:yksi} :less "sanasto.less"}}
        css (kaanna-less ".ui-laatikko.ui-koe-yksi { color: red; } .alue .ui-koe-yksi { color: green; } .ui-laatikko { .ui-sisalto { color: blue; } }")
        alkuperat (luokkien-alkuperat sanastot {"laatikko.less" css}
                    {:sallitut-kaytot #{["laatikko.less" ".ui-laatikko.ui-koe-yksi" "ui-koe-yksi"]
                                        ["laatikko.less" ".alue .ui-koe-yksi" "ui-koe-yksi"]}})]
    (is (empty? (luokkatormaysvirheet alkuperat))
      "nimetyt sanastokäytöt eivät määritä komponenttiluokkaa uudelleen")
    (is (contains? (get alkuperat "ui-sisalto") {:tyyppi :komponentti :less "laatikko.less"})
      "sisäkkäisen valitsimen komponenttiluokka tunnistetaan")))

(def ^:private sallitut-sanastoankkurit
  "Tarkat [lähde valitsin] -poikkeukset oikeutetulle sanastoluokan käytölle."
  (into #{["dev-resources/less/styles.less" ".nappi-ensisijainen.alle-marginia"]
          ["dev-resources/less/styles.less" ".nappi-ensisijainen.nappi-hae-itl"]
          ["dev-resources/less/grid.less" ".nappi-toissijainen.nappi-tayta"]}
    ;; nappi-varianttien Bootstrap-mixin tuottaa niiden normaalit tila- ja fokusvalitsimet.
    (concat
      (for [variantti ["ensisijainen" "toissijainen" "reunaton" "myonteinen" "kielteinen" "varoitus"]
            tila [":focus" ":active:focus" ".active:focus" ".focus" ":active.focus" ".active.focus"
                  ":hover" ":active" ".active" ".disabled" "[disabled]"]]
        ["dev-resources/less/bootstrap/buttons.less" (str ".nappi-" variantti tila)])
      (for [variantti ["ensisijainen" "toissijainen" "reunaton" "myonteinen" "kielteinen" "varoitus"]]
        ["dev-resources/less/bootstrap/buttons.less" (str "fieldset[disabled] .nappi-" variantti)])
      (for [variantti ["ensisijainen" "toissijainen" "myonteinen" "kielteinen"]]
        ["dev-resources/less/grid.less" (str ".livi-grid .panel-heading .nappi-" variantti " span")])
      ;; Nykyiset nimetyt käyttövalitsimet: vanhojen nappien paikallinen asettelu ja laatikon reunat.
      (for [[polku valitsimet]
            {"komponentit/laatikko.less" [".ui-laatikko.ui-reuna-ei" ".ui-laatikko.ui-reuna-neutraali"]
             "hallinta.less" [".hairioilmoitukset button.nappi-ensisijainen"]
             "lomake.less" [".lomake .muokkaus-modal-napit .nappi-ensisijainen"
                            ".lomake .muokkaus-modal-napit .nappi-toissijainen"
                            ".lomake .tieosoite-kentta .nappi-ensisijainen"
                            ".lomake .tieosoite-kentta .nappi-tyhjenna.nappi-kielteinen"
                            ".lomake-footer .nappi-kielteinen"]
             "pages/kustannusten_seuranta.less" ["div.yhteenveto .valikatselmus .nappi-ensisijainen"]
             "pages/materiaalikirjasto.less" [".massa-lomake .lomake button.nappi-ensisijainen"
                                              ".materiaalikirjasto-modal .ei-tuotavia-info .nappi-ensisijainen"
                                              ".murske-lomake .lomake button.nappi-ensisijainen"]
             "pages/raportit.less" [".raportin-toiminnot .nappi-ensisijainen"]
             "pages/reikapaikkaukset.less" [".reikapaikkaukset .overlay-oikealla .muokkaus-modal-napit .nappi-ensisijainen"
                                            ".reikapaikkaukset .overlay-oikealla .muokkaus-modal-napit .nappi-toissijainen"]
             "pages/tiemerkinta_kustannusten_kirjaus.less" [".tiemerkinta-kustannusten-kirjaus .muokkaus-modal-napit .nappi-ensisijainen"
                                                            ".tiemerkinta-kustannusten-kirjaus .muokkaus-modal-napit .nappi-toissijainen"]
             "pages/valikatselmus.less" [".paatos-komponentti-reunuksella .livi-grid .muokkaustoiminnot .nappi-toissijainen"
                                         ".paatos-komponentti-reunuksella .livi-grid .muokkaustoiminnot .nappi-toissijainen span"
                                         ".paatos-komponentti-reunuksella .nappi-ensisijainen"
                                         ".paatos-komponentti-reunuksella .nappi-toissijainen"
                                         ".paatos-komponentti-reunuksella .nappi-toissijainen:hover"
                                         "div.valikatselmus-yhteenveto .valikatselmus .nappi-ensisijainen"]
             "pages/valitavoitteet.less" [".valitavoitteet .nappi-toissijainen"]
             "styles.less" [".paivystajat .paivystys-aikajana .nappi-toissijainen"]
             "yleiset.less" [".liitekomponentti label.file-upload.nappi-reunaton:hover"]}
            valitsin valitsimet]
        [(str less-juuri "/" polku) valitsin]))))

(def ^:private sallitut-lahdepistetoistot
  ;; Välitavoitekatselmuksen kaksi nimettyä legacy-käyttöä tuottavat samasta
  ;; lähdevalitsimesta oman hover- tai span-jälkeläissäännön, eivät mixin-kutsuja.
  {["dev-resources/less/pages/valikatselmus.less" "nappi-toissijainen" ["407" "2"]]
   #{".paatos-komponentti-reunuksella .nappi-toissijainen"
     ".paatos-komponentti-reunuksella .nappi-toissijainen:hover"}
   ["dev-resources/less/pages/valikatselmus.less" "nappi-toissijainen" ["417" "32"]]
   #{".paatos-komponentti-reunuksella .livi-grid .muokkaustoiminnot .nappi-toissijainen"
     ".paatos-komponentti-reunuksella .livi-grid .muokkaustoiminnot .nappi-toissijainen span"}})

(defn ulkoisten-sanastoluokkien-css
  "Kääntää yhden CSS-sisääntulon muistissa. Ulkoisen valitsimen sanastoluokan käyttö
  vaatii nimetyn poikkeuksen: muodosta ei voi päätellä, onko kyse myös komponentista.
  Oman ei-legacy-tiedoston paljaalla luokalla on yksi lähdesääntö, jonka sisäkkäinen
  media voi tuottaa toistoja. Erillinen samanniminen sääntö vaatii muun ratkaisun.
  Vanha nappitoteutus on omista sisäisistä säännöistä rajattu pois. Lähdekartta ei
  todista semantiikkaa; regex ei ole täydellinen CSS-jäsennin. Sisääntulorajaus
  huomioi vain siihen kääntyvät sanastomääritelmät."
  [sanastot lahde less & [{:keys [rajaa-sisaanmenoon? sallitut-kaytot]}]]
  (let [sanastoalkuperat (luokkien-alkuperat sanastot {})
        omat-lahteet (into {} (map (fn [[luokka alkuperat]]
                                     [luokka (into #{} (mapcat (fn [{:keys [sanasto less]}]
                                                                 (when less
                                                                   (let [polut (mapv #(.getPath %) (tiedosto-nimella less))
                                                                         ;; Legacy-napin LESS on juuressa; samanniminen tiedosto on muu komponentti.
                                                                         tunnettu (when (= [sanasto less] [:nappivariantti "napit.less"])
                                                                                    (str less-juuri "/napit.less"))]
                                                                     (when (and (> (count polut) 1) (nil? tunnettu))
                                                                       (throw (ex-info "Sanaston LESS-lähde on epäselvä" {:sanasto sanasto :polut polut})))
                                                                     (if tunnettu (filter #{tunnettu} polut) polut)))))
                                               alkuperat)])) sanastoalkuperat)
        js (str "const less = require('less'), fs = require('fs'), path = require('path'), "
             "SourceMapConsumer = require('source-map').SourceMapConsumer;\n"
             "const luokat = new Set(process.argv[2].split('\\n')), omat = new Set(process.argv[3].split('\\n'));\n"
             "less.render(fs.readFileSync(0, 'utf8'), {filename: path.resolve(process.argv[1]), sourceMap: {outputSourceFiles: true}})"
             ".then(async r => { const data = JSON.parse(r.map), map = new SourceMapConsumer(data), alkuperat = new Map();\n"
             "for (const [i, source] of data.sources.entries()) {\n"
             "  const file = path.relative(process.cwd(), source); if (!omat.has(file)) continue;\n"
             "  const text = data.sourcesContent[i]; if (typeof text !== 'string') throw new Error('LESS-lähde puuttuu: ' + file);\n"
             "  const tree = await less.parse(text, {filename: path.resolve(source), processImports: false});\n"
             "  const coord = index => { const lines = text.slice(0, index).split('\\n'); return [lines.length, lines[lines.length - 1].length]; };\n"
             "  function walk(node, owners) {\n"
             "    if (node.type === 'Ruleset' && node.selectors) {\n"
             "      const implicit = node.selectors.every(s => s.elements.length === 1 && s.elements[0].value === '&');\n"
             "      if (!implicit) { owners = new Map(); for (const s of node.selectors) {\n"
             "        if (s.elements.length === 1 && typeof s.elements[0].value === 'string' && /^\\.[a-zA-Z_][\\w-]*$/.test(s.elements[0].value))\n"
             "          owners.set(s.elements[0].value.slice(1), coord(s._index));\n"
             "      } }\n"
             "    }\n"
             "    if (node.type === 'Media') for (const [name, origin] of owners)\n"
             "      alkuperat.set(JSON.stringify([file, name, ...coord(node._index)]), origin);\n"
             "    if (node.rules) for (const child of node.rules) walk(child, owners);\n"
             "  }\n  walk(tree, new Map());\n}\n"
             css-valitsimet-js
             "const [css, masked] = maskCss(r.css), stack = [];\n"
             "for (const token of masked.matchAll(/([^{}]*)\\{|\\}/g)) {\n"
             "  if (token[0] === '}') { stack.pop(); continue; }\n"
             "  const head = token[1].trim();\n"
             "  if (head.startsWith('@')) { stack.push(head.replace(/\\s+/g, ' ')); continue; }\n"
             "  for (const [raw, start] of selectors(css.slice(token.index, token.index + token[1].length))) {\n"
             "    const selector = raw.trim().replace(/\\s+/g, ' ');\n"
             "    for (const [name, index] of classes(raw)) {\n"
             "      if (!luokat.has(name)) continue;\n"
             "      const offset = token.index + start + index;\n"
             "      const lines = css.slice(0, offset).split('\\n');\n"
             "      const pos = map.originalPositionFor({line: lines.length, column: lines[lines.length - 1].length});\n"
             "      if (!pos.source) throw new Error('Luokan ' + name + ' lähde puuttuu');\n"
             "      const file = path.relative(process.cwd(), pos.source);\n"
             "      const origin = alkuperat.get(JSON.stringify([file, name, pos.line, pos.column])) || [pos.line, pos.column];\n"
             "      console.log([file, name, selector, JSON.stringify(stack), ...origin, pos.line, pos.column, token.index, start].join('\\t'));\n"
             "    }\n  }\n  stack.push('');\n} }).catch(e => { console.error(e); process.exitCode = 1; });")
        {:keys [exit out err]} (shell/sh "node" "-e" js lahde (str/join "\n" (keys sanastoalkuperat))
                                 (str/join "\n" (into #{} cat (vals omat-lahteet))) :in less)]
    (when-not (zero? exit)
      (throw (ex-info "LESS-lähdekartta epäonnistui" {:tiedosto lahde :virhe err})))
    (let [rivit (map #(str/split % #"\t" 10) (str/split-lines out))
          mukana (into #{} (keep (fn [[polku luokka valitsin]]
                                   (when (and (contains? (get omat-lahteet luokka) polku)
                                           (= valitsin (str "." luokka)))
                                     luokka))) rivit)
          legacy-luokat (into #{} (for [[luokka alkuperat] sanastoalkuperat
                                        :when (some #(= :legacy (get-in sanastot [(:sanasto %) :omistaja])) alkuperat)]
                                    luokka))
          omat (filter (fn [[polku luokka valitsin]]
                         (and (contains? (get omat-lahteet luokka) polku)
                           (not (legacy-luokat luokka))
                           (= valitsin (str "." luokka)))) rivit)
          toistot (into #{} (keep (fn [[[polku luokka] esiintymat]]
                                    (when (> (count (set (map #(subvec (vec %) 4 6) esiintymat))) 1)
                                      [polku luokka])))
                    (group-by #(subvec (vec %) 0 2) omat))
          ;; Saman raakakarttapisteen erilliset CSS-esiintymät voivat syntyä eri
          ;; mixin-kutsuketjuista. Niitä ei voi todistaa samaksi alkuperäksi.
          epaselvat (into #{} (keep (fn [[[polku luokka] esiintymat]]
                                      (when (some (fn [[piste rivit]]
                                                    (let [saannot (set (map #(nth % 8) rivit))
                                                          valitsimet (set (map #(nth % 2) rivit))
                                                          sallittu (get sallitut-lahdepistetoistot [polku luokka piste])]
                                                      (and (> (count saannot) 1)
                                                        (not (and (= sallittu valitsimet)
                                                               (= (count saannot) (count sallittu)))))))
                                              (group-by #(subvec (vec %) 6 8) esiintymat))
                                        [polku luokka])))
                      (group-by #(subvec (vec %) 0 2) rivit))
          kayton-toistot (into #{} (keep (fn [[[polku luokka valitsin :as avain] esiintymat]]
                                           (let [sijainnit (set (map #(subvec (vec %) 4 6) esiintymat))
                                                 ;; Bootstrapin .btn tuottaa saman fokusvalitsimen kahdesta tunnetusta säännöstä.
                                                 bootstrap (when (= polku (str less-juuri "/bootstrap/buttons.less"))
                                                             (cond
                                                               (= valitsin (str "." luokka ":focus")) #{["26" "4"] ["33" "2"]}
                                                               (= valitsin (str "." luokka ".focus")) #{["27" "4"] ["34" "2"]}))]
                                             (when (and (> (count sijainnit) 1) (not= bootstrap sijainnit))
                                               avain))))
                           (group-by #(subvec (vec %) 0 3) rivit))]
      (reduce (fn [tulos [polku luokka valitsin _ rivi sarake]]
                (if (or (and rajaa-sisaanmenoon? (not (contains? mukana luokka)))
                      (and (not (contains? epaselvat [polku luokka]))
                        (or (and (not (contains? kayton-toistot [polku luokka valitsin]))
                              (or (contains? sallitut-sanastoankkurit [polku valitsin])
                                (contains? sallitut-kaytot [polku valitsin luokka])))
                          (and (contains? (get omat-lahteet luokka) polku)
                            (or (legacy-luokat luokka)
                              (and (= valitsin (str "." luokka))
                                (not (contains? toistot [polku luokka]))))))))
                  tulos
                  (update tulos polku (fnil str "") (str "/* " valitsin " " rivi ":" sarake " */ ." luokka " {}\n"))))
        {} rivit))))

(deftest tormaykset-rajataan-samaan-css-sisaanmenoon
  (let [sanastot {:vali {:arvot #{:keski} :less "sanasto.less"}}
        lahde "dev-resources/less/pages/fixture.less"
        erillinen (ulkoisten-sanastoluokkien-css sanastot lahde ".ui-vali-keski { color: red; }"
                    {:rajaa-sisaanmenoon? true})
        yhteinen (ulkoisten-sanastoluokkien-css sanastot lahde
                   "@import '../komponentit/sanasto'; .ui-vali-keski { color: red; }"
                   {:rajaa-sisaanmenoon? true})
        ankkuri-erillinen (ulkoisten-sanastoluokkien-css sanastot lahde ".ui-vali-keski:hover { color: red; }"
                            {:rajaa-sisaanmenoon? true})
        ankkuri-yhteinen (ulkoisten-sanastoluokkien-css sanastot lahde
                           "@import '../komponentit/sanasto'; .ui-vali-keski:hover { color: red; }"
                           {:rajaa-sisaanmenoon? true})]
    (is (empty? (luokkatormaysvirheet (luokkien-alkuperat sanastot erillinen)))
      "erillisen sivun samanniminen luokka ei törmää, kun sanastoluokka ei ole sivun CSS:ssä")
    (is (seq (luokkatormaysvirheet (luokkien-alkuperat sanastot yhteinen)))
      "samassa CSS:ssä oleva sanasto ja samanniminen komponentti törmäävät")
    (is (empty? (luokkatormaysvirheet (luokkien-alkuperat sanastot ankkuri-erillinen))))
    (is (seq (luokkatormaysvirheet (luokkien-alkuperat sanastot ankkuri-yhteinen))))))

(deftest komponenttihakemiston-ulkopuolinen-luokka-loytyy
  (let [sanastot {:koe {:arvot #{:yksi} :less "sanasto.less"}}
        css (ulkoisten-sanastoluokkien-css sanastot "dev-resources/less/pages/fixture.less"
              ".luokat() { .ui-koe-yksi { color: red; } } .luokat();")
        alkuperat (luokkien-alkuperat sanastot css)
        virhe (first (luokkatormaysvirheet alkuperat))]
    (is (some #(str/includes? % "pages/fixture.less") (keys css))
      "mixinin tuottaman luokan lähde löytyy komponentit-hakemiston ulkopuolelta")
    (is (and virhe (str/includes? virhe "ui-koe-yksi") (str/includes? virhe "pages/fixture.less"))
      "ulkopuolinen komponenttiluokka ei peity sanastoluokan alle")))

(deftest legacy-luokka-loytyy-sanastotiedoston-ulkopuolelta
  (let [sanastot {:nappivariantti {:omistaja :legacy :etuliite "nappi" :less "napit.less"
                                   :arvot #{:ensisijainen}}}
        muu-css (ulkoisten-sanastoluokkien-css sanastot "dev-resources/less/pages/fixture.less"
                  ".luokat() { .nappi-ensisijainen, .nappi-muu { color: red; } } .luokat(); @media (min-width: 40rem) { .nappi-ensisijainen { color: blue; } }")
        oma-css (ulkoisten-sanastoluokkien-css sanastot "dev-resources/less/napit.less"
                  ".nappi-ensisijainen { color: red; } @media (min-width: 40rem) { .nappi-ensisijainen { color: blue; } }")
        muu-virhe (first (luokkatormaysvirheet (luokkien-alkuperat sanastot muu-css)))]
    (is (and muu-virhe (str/includes? muu-virhe "nappi-ensisijainen")
          (str/includes? muu-virhe "pages/fixture.less"))
      "ulkoisen mixinin tuottama legacy-luokka on törmäys")
    (is (= 1 (count (luokkatormaysvirheet (luokkien-alkuperat sanastot muu-css))))
      "saman ulkoisen luokan media-toisto on sama alkuperä")
    (is (not-any? #(str/includes? % "nappi-muu") (vals muu-css))
      "sanastoon kuulumaton luokka jätetään pois")
    (is (empty? (luokkatormaysvirheet (luokkien-alkuperat sanastot oma-css)))
      "sanaston oman tiedoston toteutus ja sen media-toisto eivät ole komponenttitörmäyksiä")))

(deftest toinen-samanniminen-less-ei-peity-sanastotiedostona
  (let [sanastot {:nappivariantti {:etuliite "nappi" :less "napit.less" :arvot #{:ensisijainen}}}
        css (ulkoisten-sanastoluokkien-css sanastot "dev-resources/less/laadunseuranta/yleiset_komponentit/napit.less"
              ".nappi-ensisijainen { color: red; }")
        virhe (first (luokkatormaysvirheet (luokkien-alkuperat sanastot css)))]
    (is (and virhe (str/includes? virhe "laadunseuranta/yleiset_komponentit/napit.less"))
      "eri polussa oleva samanniminen tiedosto ei ole sanaston oma lähde")
    (is (thrown-with-msg? clojure.lang.ExceptionInfo #"epäselvä"
          (ulkoisten-sanastoluokkien-css {:uusi {:etuliite "uusi" :less "napit.less" :arvot #{:a}}}
            "dev-resources/less/pages/fixture.less" ".uusi-a { color: red; }"))
      "tuntemattoman sanaston moniselitteistä lähdettä ei arvata")))

(deftest ulkoisten-ankkurien-ja-kayttovalitsimien-sopimus
  (let [sanastot {:vali {:arvot #{:keski} :less "sanasto.less"}}
        lahde "dev-resources/less/pages/fixture.less"
        tarkista (fn [less]
                   (luokkatormaysvirheet
                     (luokkien-alkuperat sanastot
                       (ulkoisten-sanastoluokkien-css sanastot lahde less))))]
    (doseq [valitsin [".ui-vali-keski:hover" ".ui-vali-keski.lisa"]]
      (is (some #(and (str/includes? % "ui-vali-keski") (str/includes? % "pages/fixture.less"))
            (tarkista (str valitsin " { color: red; }")))
        (str "ulkoinen sanastoankkuri vaatii eksplisiittisen poikkeuksen: " valitsin)))
    (let [kaytot #{[lahde ".alue .ui-vali-keski" "ui-vali-keski"]
                   [lahde ".alue.ui-vali-keski" "ui-vali-keski"]}
          css (ulkoisten-sanastoluokkien-css sanastot lahde
                ".alue .ui-vali-keski { color: red; } .alue.ui-vali-keski { color: blue; }"
                {:sallitut-kaytot kaytot})]
      (is (empty? (luokkatormaysvirheet (luokkien-alkuperat sanastot css)))
        "samat valitsimet ovat mahdollisia käyttötapauksia, kun tarkoitus ilmoitetaan erikseen"))))

(deftest review-kontekstuaaliset-samannimiset-komponentit
  (let [sanastot {:vali {:arvot #{:keski} :less "sanasto.less"}}
        lahde "dev-resources/less/pages/fixture.less"]
    (doseq [valitsin [".alue .ui-vali-keski" "button.ui-vali-keski"]]
      (let [syote (str "@import '../komponentit/sanasto'; " valitsin " { color: red; }")
            css (ulkoisten-sanastoluokkien-css sanastot lahde syote {:rajaa-sisaanmenoon? true})
            virheet (luokkatormaysvirheet (luokkien-alkuperat sanastot css))]
        (is (some #(and (str/includes? % "ui-vali-keski") (str/includes? % "pages/fixture.less")) virheet)
          (str "samassa CSS:ssä uusi komponenttialkuperä on tunnistettava: " valitsin))))))

(deftest review-css-valitsimen-syntaksi
  (let [sanastot {:vali {:arvot #{:keski} :less "sanasto.less"}}
        lahde "dev-resources/less/pages/fixture.less"
        tarkista (fn [saanto]
                   (luokkatormaysvirheet
                     (luokkien-alkuperat sanastot
                       (ulkoisten-sanastoluokkien-css sanastot lahde
                         (str "@import '../komponentit/sanasto'; " saanto) {:rajaa-sisaanmenoon? true}))))]
    (is (seq (tarkista ".alue .ui-vali\\2d keski { color: red; }"))
      "CSS-escape ei saa piilottaa samaa luokkanimeä")
    (is (empty? (tarkista "[data-x=\".ui-vali-keski\"] { color: red; }"))
      "attribuutin merkkijono ei ole luokkavalitsin")
    (is (seq (tarkista ".alue :is(.muu, .ui-vali-keski) { color: red; }"))
      "funktion sisäinen pilkku ei piilota luokkaa")
    (is (seq (tarkista ".alue[data-x=\"{\"] .ui-vali-keski { color: red; }"))
      "attribuutin aaltosulje ei katkaise valitsinta")
    (is (seq (luokkatormaysvirheet
               (luokkien-alkuperat sanastot {lahde ".alue .ui-vali\\2d keski { color: red; }"})))
      "myös suora alkuperärajapinta tunnistaa escaped-luokan")
    (is (empty? (luokkatormaysvirheet
                  (luokkien-alkuperat sanastot {lahde "[data-x=\".ui-vali-keski\"] { color: red; }"})))
      "myös suora alkuperärajapinta erottaa attribuutin arvon")))

(deftest review-media-ei-yksin-todista-samaa-alkuperaa
  (let [sanastot {:vali {:arvot #{:keski} :less "sanasto.less" :kanavat #{"--ui-vali"}}}
        lahde "dev-resources/less/komponentit/sanasto.less"
        tarkista (fn [less]
                   (luokkatormaysvirheet
                     (luokkien-alkuperat sanastot
                       (ulkoisten-sanastoluokkien-css sanastot lahde less))))]
    (is (seq (tarkista ".ui-vali-keski { --ui-vali: 16px; } @media (min-width: 40rem) { .ui-vali-keski { --ui-vali: 8px; } }"))
      "erillinen samanniminen lähdesääntö voi olla komponentti myös toisessa mediassa")
    (is (empty? (tarkista ".ui-vali-keski { --ui-vali: 16px; @media (min-width: 40rem) { --ui-vali: 8px; } }"))
      "saman lähdesäännön tuottama media-toisto ei ole uusi alkuperä")
    (is (seq (tarkista ".generaattori(@v) { .ui-vali-keski { --ui-vali: @v; } } .sanaston-toteutus() { .generaattori(16px); } .komponentin-toteutus() { .generaattori(8px); } .sanaston-toteutus(); @media (min-width: 40rem) { .komponentin-toteutus(); }"))
      "erilliset sanaston ja komponentin mixin-kutsuketjut eivät saa peittyä saman lähdekarttapisteen alle")))

(deftest legacy-kayttojen-poikkeukset-ovat-tarkkoja
  (let [sanastot {:nappivariantti {:omistaja :legacy :etuliite "nappi" :less "napit.less"
                                   :arvot #{:ensisijainen}}}
        tarkista (fn [lahde valitsin]
                   (luokkatormaysvirheet
                     (luokkien-alkuperat sanastot
                       (ulkoisten-sanastoluokkien-css sanastot lahde (str valitsin " { color: red; }")))))]
    (is (empty? (tarkista "dev-resources/less/styles.less" ".nappi-ensisijainen.alle-marginia")))
    (is (seq (tarkista "dev-resources/less/styles.less" ".nappi-ensisijainen.uusi")))
    (is (seq (tarkista "dev-resources/less/pages/fixture.less" ".nappi-ensisijainen.alle-marginia")))
    (is (empty? (tarkista "dev-resources/less/bootstrap/buttons.less" ".nappi-ensisijainen:hover")))
    (is (seq (tarkista "dev-resources/less/bootstrap/buttons.less" ".nappi-ensisijainen:visited")))
    (let [lahde "dev-resources/less/styles.less"
          css (ulkoisten-sanastoluokkien-css sanastot lahde
                ".nappi-ensisijainen.alle-marginia { color: red; } .nappi-ensisijainen.alle-marginia { color: blue; }")]
      (is (seq (luokkatormaysvirheet (luokkien-alkuperat sanastot css)))
        "nimetty käyttö ei saa peittää toista samannimistä sääntöä samassa tiedostossa"))))

(deftest oman-sanastolahteen-erillinen-saanto-ja-media
  (let [sanastot {:koe {:arvot #{:yksi} :less "sanasto.less" :kanavat #{"--ui-koe"}}}
        lahde "dev-resources/less/komponentit/sanasto.less"
        tarkista (fn [less]
                   (luokkatormaysvirheet
                     (luokkien-alkuperat sanastot
                       (ulkoisten-sanastoluokkien-css sanastot lahde less))))]
    (is (seq (tarkista ".ui-koe-yksi { --ui-koe: 1; } .ui-koe-yksi { --ui-koe: 2; }"))
      "erillinen samanniminen sääntö samassa kontekstissa ei peity samaa kanavaa kirjoittaessaan")
    (is (seq (tarkista ".ui-koe-yksi { --ui-koe: 1; } .ui-koe-yksi:hover { --ui-koe: 2; }"))
      "oman tiedoston tarkennettu ankkuri vaatii myös poikkeuksen")
    (is (empty? (tarkista ".ui-koe-yksi { --ui-koe: 1; @media (min-width: 40rem) { --ui-koe: 2; } }"))
      "saman lähdesäännön media-toisto on sallittu")
    (is (seq (tarkista ".ui-koe-yksi { --ui-koe: 1; } @media (min-width: 40rem) { .ui-koe-yksi { --ui-koe: 2; } .ui-koe-yksi { --ui-koe: 3; } }"))
      "myös saman mediaehdon sisäinen erillinen sääntö havaitaan")
    (is (seq (tarkista "@media (min-width: 40rem) { .ui-koe-yksi { --ui-koe: 2; } } @media (min-width: 40rem) { .ui-koe-yksi { --ui-koe: 3; } }"))
      "sama mediaehto eri lohkoissa ei peitä erillistä sääntöä")
    (is (empty? (tarkista ".ui-koe-yksi { @media (min-width: 40rem) { --ui-koe: 2; } @media (min-width: 60rem) { --ui-koe: 3; } }"))
      "sama lähdesääntö voi toistua eri mediaehdoissa")))

(deftest mixin-alkuperan-kutsuketjut-ja-media
  (let [sanastot {:koe {:arvot #{:yksi} :less "sanasto.less" :kanavat #{"--ui-koe"}}}
        lahde "dev-resources/less/komponentit/sanasto.less"
        tarkista (fn [less]
                   (luokkatormaysvirheet
                     (luokkien-alkuperat sanastot
                       (ulkoisten-sanastoluokkien-css sanastot lahde less))))]
    (doseq [[kuvaus less] [["suora parametrillinen kutsu" ".g(@v) { .ui-koe-yksi { --ui-koe: @v; } } .g(1); @media (min-width: 40rem) { .g(2); }"]
                           ["sama media" ".g() { .ui-koe-yksi { --ui-koe: 1; } } .g(); .g();"]
                           ["suluton kutsu" ".g() { .ui-koe-yksi { --ui-koe: 1; } } .g; @media (min-width: 40rem) { .g; }"]
                           ["nimiavaruuden kutsu" "#n() { .g(@v) { .ui-koe-yksi { --ui-koe: @v; } } } #n.g(1); @media (min-width: 40rem) { #n > .g(2); }"]
                           ["epäsuorat kutsut" ".g() { .ui-koe-yksi { --ui-koe: 1; } } .a() { .g(); } .b() { .g(); } .a(); @media (min-width: 40rem) { .b(); }"]
                           ["interpoloitu valitsin" "@n: ~\"ui-koe-yksi\"; .g() { .@{n} { --ui-koe: 1; } } .g(); @media (min-width: 40rem) { .g(); }"]
                           ["detached ruleset" "@g: { .ui-koe-yksi { --ui-koe: 1; } }; @g(); @media (min-width: 40rem) { @g(); }"]]]
      (is (seq (tarkista less)) (str kuvaus ": erilliset kutsuketjut ovat epäselviä")))
    (is (empty? (tarkista ".g() { .ui-koe-yksi { --ui-koe: 1; } } .g();"))
      "yksi mixin-kutsu on yksi alkuperä")
    (is (empty? (tarkista ".g() { &:extend(.base); } .base { --ui-koe: 1; } .ui-koe-yksi { .g(); }"))
      "yksi vanhemman sanastoluokkaa laajentava kutsu on sallittu")
    (is (empty? (tarkista ".g() { .ui-koe-yksi:extend(.base) {} } .base { --ui-koe: 1; } each(1, { .g(); });"))
      "yksi iteraatiossa toteutunut kutsu on sallittu")
    (is (empty? (tarkista ".g() { .ui-koe-yksi { --ui-koe: 1; @media (min-width: 40rem) { --ui-koe: 2; } } } .g();"))
      "yhden kutsun sisäkkäinen media-toisto on sama lähdesääntö")))

(deftest generoitujen-sanastoluokkien-alkuperat-erottuvat
  (let [sanastot {:vali {:arvot #{:keski} :less "sanasto.less" :kanavat #{"--ui-vali"}}}
        lahde "dev-resources/less/komponentit/sanasto.less"
        alku ".luo(@nimi) { .ui-vali-@{nimi} { --ui-vali: 1px; } } .luo(keski); "
        tarkista (fn [loppu]
                   (luokkatormaysvirheet
                     (luokkien-alkuperat sanastot
                       (ulkoisten-sanastoluokkien-css sanastot lahde (str alku loppu)))))]
    (is (empty? (tarkista "")) "yksi generoitu luokka on oma alkuperänsä")
    (is (seq (tarkista ".ui-vali-keski { --ui-vali: 2px; }"))
      "erillinen eksplisiittinen sääntö aiheuttaa törmäyksen")
    (is (seq (tarkista ".luo(keski);")) "toinen mixin-kutsu aiheuttaa törmäyksen")
    (is (seq (tarkista "@media (min-width: 40rem) { .luo(keski); }"))
      "eri mediaan päätyvä erillinen kutsu aiheuttaa törmäyksen")))

(deftest vain-cssaan-vaikuttava-extend-luo-tormayksen
  (let [sanastot {:koe {:arvot #{:yksi :toinen} :less "sanasto.less" :kanavat #{"--ui-koe"}}}
        lahde "dev-resources/less/komponentit/sanasto.less"
        tarkista (fn [less]
                   (luokkatormaysvirheet
                     (luokkien-alkuperat sanastot
                       (ulkoisten-sanastoluokkien-css sanastot lahde less))))
        alku ".ui-koe-toinen { --ui-koe: 0; } .g() { .ui-koe-yksi:extend(.valikohde all) {} } "]
    (is (empty? (tarkista (str alku ".g(); .g();")))
      "osumaton extend ei tuota luokkaa CSS:ään")
    (is (empty? (tarkista (str alku ".valikohde { --ui-koe: 1; } @media (min-width: 40rem) { .g(); .g(); }")))
      "median sisäinen extend ei vaikuta sen ulkopuoliseen sääntöön")
    (is (empty? (tarkista (str alku ".valikohde:extend(.puuttuu all) {} .g(); .g();")))
      "extend-ketjun väliosuma ei vaikuta CSS:ään, jos ketjun kohde puuttuu")))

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
    (is (seq (tarkista "1 2"))
      "eri each-iteraatiot ovat erillisiä alkuperiä myös sisäkkäisessä mediassa")))

(deftest legacy-ei-peita-erillisia-mixin-kutsuja
  (let [sanastot {:nappivariantti {:omistaja :legacy :etuliite "nappi" :less "napit.less"
                                   :arvot #{:ensisijainen}}}
        lahde "dev-resources/less/napit.less"
        tarkista (fn [less]
                   (luokkatormaysvirheet
                     (luokkien-alkuperat sanastot
                       (ulkoisten-sanastoluokkien-css sanastot lahde less))))]
    (is (seq (tarkista ".g() { .nappi-ensisijainen { color: red; } } .g(); @media (min-width: 40rem) { .g(); }"))
      "legacy ei saa peittää eri mixin-kutsuketjuja")
    (is (seq (tarkista ".g() { .nappi-ensisijainen { color: red; } } .a { .g(); } @media (min-width: 40rem) { .b { .g(); } }"))
      "myös eri kontekstivalitsimet voivat tulla erillisistä kutsuista")
    (is (seq (tarkista ".g() { &.nappi-ensisijainen { color: red; } } .a { .g(); } @media (min-width: 40rem) { .b { .g(); } }"))
      "myös &-yhdistelmästä tuotettu luokka säilyttää epäselvän alkuperän")
    (is (empty? (tarkista ".g() { .nappi-ensisijainen { color: red; } } .a, .b { .g(); }"))
      "yhden kutsun ryhmitellyt valitsimet eivät ole erillisiä kutsuketjuja")
    (is (empty? (tarkista ".nappi-ensisijainen { color: red; @media (min-width: 40rem) { color: blue; } }"))
      "legacy-luokan oma media-toisto sallitaan")))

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
    (is (empty? (tarkista ".massa-lomake, .murske-lomake { .lomake { .g(); } }"))
      "yhden kutsun ryhmitelty käyttö on sallittu")))

(deftest nimetty-sisakkainen-legacy-kaytto-ei-peita-muita
  (let [sanastot {:nappivariantti {:omistaja :legacy :etuliite "nappi" :less "napit.less"
                                   :arvot #{:toissijainen}}}
        lahde "dev-resources/less/pages/valikatselmus.less"
        tarkista (fn [less]
                   (luokkatormaysvirheet
                     (luokkien-alkuperat sanastot
                       (ulkoisten-sanastoluokkien-css sanastot lahde less))))
        hover "  .nappi-toissijainen { color: red; &:hover { color: blue; } }\n"
        span "  .livi-grid .muokkaustoiminnot .nappi-toissijainen { color: red; span { color: blue; } }\n"
        sisalto (fn [tyhjia saanto] (str ".paatos-komponentti-reunuksella {\n" (apply str (repeat tyhjia "\n")) saanto "}"))]
    (is (empty? (tarkista (sisalto 405 hover)))
      "tunnettu 407:2-säännön oma hover-toisto on sallittu")
    (is (empty? (tarkista (sisalto 415 span)))
      "tunnettu 417:32-säännön oma span-toisto on sallittu")
    (is (seq (tarkista (sisalto 0 hover)))
      "sama valitsin toisessa lähdekohdassa ei kuulu poikkeukseen")
    (is (seq (tarkista (sisalto 405 (str/replace hover "} }" "} &:active { color: green; } }"))))
      "uusi valitsin samassa lähdekohdassa ei kuulu poikkeukseen")))

(deftest koontitiedoston-oma-komponenttiluokka-loytyy
  (let [sanastot {:koe {:arvot #{:yksi} :less "sanasto.less"}}
        css (ulkoisten-sanastoluokkien-css sanastot "dev-resources/less/komponentit/koonti.less"
              ".ui-koe-yksi { color: red; }")
        virheet (luokkatormaysvirheet (luokkien-alkuperat sanastot css))]
    (is (some #(and (str/includes? % "ui-koe-yksi") (str/includes? % "koonti.less")) virheet)
      "koontitiedoston omat luokat eivät katoa importtien mukana")))

(deftest nykyisten-sanastojen-ja-komponenttien-luokat-eivat-tormaa
  (doseq [sisaanmeno [(str less-juuri "/application.less")
                      (str less-juuri "/laadunseuranta/laadunseuranta.less")]]
    (testing sisaanmeno
      (is (.isFile (io/file sisaanmeno)) "CSS-sisääntulo on olemassa")
      (let [css (ulkoisten-sanastoluokkien-css sanasto/sanastot sisaanmeno
                  (slurp sisaanmeno) {:rajaa-sisaanmenoon? true})]
        (doseq [virhe (luokkatormaysvirheet (luokkien-alkuperat sanasto/sanastot css))]
          (is false virhe))))))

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
      "renderöijältä ja legacyltä ei vaadita kanavaluokkia")))

(deftest kaannettyjen-luokkien-kanavat-ryhmittain-ja-mediaehdoissa
  (let [css (kaanna-less ".ui-koe-a, .ui-koe-b { --ui-eka: 1; } @media (min-width: 40rem) { .ui-koe-a { --ui-toka: 2; } }")]
    (is (= {"ui-koe-a" #{"--ui-eka" "--ui-toka"}
            "ui-koe-b" #{"--ui-eka"}}
           (luokkien-kanavat css)))))

(deftest sanastojen-kanavat-vastaavat-kaannettya-cssaa
  (let [{:keys [exit out err]} (shell/sh "node_modules/.bin/lessc" "dev-resources/less/application.less")]
    (is (zero? exit) (str "CSS-käännös epäonnistui: " err))
    (when (zero? exit)
      (doseq [virhe (concat (kanavavirheet sanasto/sanastot out)
                      (sanastoluokkien-sisaltovirheet sanasto/sanastot out))]
        (is false virhe)))))

(deftest viestit-ohjeistavat-korjaukseen
  (testing "puuttuva LESS-luokka sisältää kopioitavan säännön ja tiedoston"
    (let [viesti (viesti-puuttuva-luokka :savy :kiitos "sanasto.less")]
      (is (str/includes? viesti ".ui-savy-kiitos {"))
      (is (str/includes? viesti "sanasto.less"))))
  (testing "orpo LESS-luokka kertoo poistamisen tai arvon lisäämisen vaihtoehdot"
    (let [viesti (viesti-orpo-luokka :savy ".ui-savy-vanha" "sanasto.less")]
      (is (str/includes? (str/lower-case viesti) "poista"))
      (is (str/includes? (str/lower-case viesti) "lisää")))))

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

(deftest tietolistan-otsikkoleveys-kayttaa-custom-propertya
  (let [sanasto-less (slurp (first (tiedosto-nimella "sanasto.less")))
        tietolista-less (slurp (first (tiedosto-nimella "tietolista.less")))]
    (doseq [[arvo palstat] [["pieni" "minmax(8rem, 1fr) minmax(0, 3fr)"]
                            ["keski" "minmax(10rem, 1fr) minmax(0, 2fr)"]
                            ["suuri" "minmax(14rem, 2fr) minmax(0, 3fr)"]]]
      (is (str/includes? sanasto-less (str "--ui-tietolista-otsikkoleveys: " palstat ";"))
        (str "ui-tietolista-otsikkoleveys-" arvo " määrittää otsikkoleveyden")))
    (is (str/includes? tietolista-less "grid-template-columns: var(--ui-tietolista-otsikkoleveys);")
      "tietolista käyttää otsikkoleveyden custom propertya")))

(deftest tekstivari-kayttaa-tekstivarin-custom-propertya
  (let [sanasto-less (slurp (first (tiedosto-nimella "sanasto.less")))]
    (doseq [[arvo vari] [["perus" "inherit"]
                         ["toissijainen" "@gray75"]
                         ["varoitus" "@lemon-dark"]
                         ["onnistui" "@green-darker"]
                         ["virhe" "@red-dark"]]]
      (is (str/includes? sanasto-less (str "--ui-teksti-vari: " vari ";"))
        (str "ui-tekstivari-" arvo " määrittää tekstivärin")))))

(deftest sanaston-toteutus-oletus-on-less
  (is (= :less (sanasto/toteutus :savy)))
  (is (= :less (sanasto/toteutus :vali))))

(deftest sanastojen-arvot-vastaavat-less-luokkia
  (doseq [sanasto-id (keys sanasto/sanastot)
          :let [{:keys [arvot less]} (sanasto/sanastot sanasto-id)
                etuliite (sanasto/etuliite sanasto-id)
                tiedostot (tiedosto-nimella less)]
          :when (= :less (sanasto/toteutus sanasto-id))]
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

(deftest pariteettivahti-raportoi-generoidut-poikkeamat
  (let [tiedosto (io/file less-juuri "komponentit/sanasto.less")
        alkuperainen-slurp slurp
        ilmoitukset (atom [])
        syote (str ".luo(@nimi) { .ui-vali-@{nimi} { --ui-vali: 1px; } } "
                ".luo(keski); .luo(orpo);\n.ui-vali-lahdeorpo {}")]
    (with-redefs [slurp (fn [kohde & args]
                          (if (= kohde tiedosto) syote (apply alkuperainen-slurp kohde args)))
                  sanasto/sanastot {:vali {:arvot #{:keski :puuttuva} :less "sanasto.less"}}
                  clojure.test/report (fn [{:keys [type message]}]
                                        (when (= :fail type) (swap! ilmoitukset conj message)))]
      (sanastojen-arvot-vastaavat-less-luokkia))
    (is (= #{(viesti-puuttuva-luokka :vali :puuttuva "sanasto.less")
             (viesti-orpo-luokka :vali "ui-vali-orpo" "sanasto.less")
             (viesti-orpo-luokka :vali "ui-vali-lahdeorpo" "sanasto.less")}
           (set @ilmoitukset)))))
