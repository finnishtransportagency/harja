(ns harja.ui.perus.simulaattori-sivu-test
  "Ticket 34: sivusimulaattorin rakenne on shared-komponenttien varassa.

  Raakakontrollit ovat rajattu poikkeus: vain EDN-lähteen textarea ja koko leveän tilan
  aria-pressed-nappi. Sivu-LESS ei omista simulaattorin asettelua, pintaa tai responsive-sääntöjä."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.edn :as edn]
            [clojure.test :refer [deftest is testing]]
            [harja.ui.perus :as ui]
            [harja.ui.perus.simulaattori :as sopimus]))

(def ^:private simulaattori-tiedosto
  "src/cljs/harja/views/hallinta/tyokalut/ui_komponenttien_tarkastelu/simulaattori.cljs")

(def ^:private sivu-less-tiedosto
  "dev-resources/less/pages/ui_komponenttien_tarkastelu.less")

(def ^:private lomakkeet-tiedosto
  "src/cljs/harja/views/hallinta/tyokalut/ui_komponenttien_tarkastelu/lomakkeet.cljs")

(def ^:private kehys-tiedosto
  "src/cljs/harja/views/hallinta/tyokalut/ui_komponenttien_tarkastelu/kehys.cljs")

(def ^:private komponenttien-less-tiedostot
  ["dev-resources/less/komponentit/koodi.less" "dev-resources/less/komponentit/puu.less"])

(def ^:private shared-polut
  ["ui/pino" "ui/vaaka" "ui/kortti" "ui/tilaviesti" "ui/koodi" "ui/puu" "ui/tekstirooli"])

(def ^:private data-cy-ankkurit
  ["ui-simulaattori" "ui-simulaattori-tyopoyta" "ui-simulaattori-lahde" "ui-simulaattori-syote"
   "ui-simulaattori-palauta" "ui-simulaattori-validointi" "ui-simulaattori-validointi-tila"
   "ui-simulaattori-virheet" "ui-simulaattori-esikatselu" "ui-simulaattori-esikatselu-virhe"
   "ui-simulaattori-sivutila" "ui-simulaattori-koko-levea" "ui-simulaattori-tila"])

(defn- simulaattori-lahde [] (slurp simulaattori-tiedosto))

(defn- esiintymat [teksti re]
  (re-seq re teksti))

(deftest raakakontrollit-ovat-rajattu-poikkeus
  (let [lahde (simulaattori-lahde)]
    (testing "EDN-lähteen textarea on ainoa raaka textarea"
      (is (= 1 (count (esiintymat lahde #"\[:textarea\b")))))
    (testing "koko leveän tilan aria-pressed-nappi on ainoa raaka button"
      (is (= 1 (count (esiintymat lahde #"\[:button\b")))))
    (testing "muita raakoja kontrolleja ei ole"
      (is (empty? (esiintymat lahde #"\[:(input|select|a)\b"))))))

(deftest simulaattorilla-ei-ole-sivukohtaisia-luokkia
  (let [lahde (simulaattori-lahde)]
    (is (empty? (esiintymat lahde #"\.ui-simulaattori-[\w-]+"))
        "simulaattori ei saa käyttää ui-simulaattori-* luokkia")
    (is (empty? (esiintymat lahde #"ui-tarkastelu-ylaotsikko"))
        "eyebrow-otsikko korvataan shared tekstiroolilla")))

(deftest simulaattori-kayttaa-shared-komponentteja
  (let [lahde (simulaattori-lahde)]
    (doseq [polku shared-polut]
      (is (str/includes? lahde (str "[" polku)) (str "puuttuu shared-polku " polku)))))

(deftest data-cy-ankkurit-ssailyvat
  (let [lahde (simulaattori-lahde)]
    (doseq [ankkuri data-cy-ankkurit]
      (is (str/includes? lahde (str "\"" ankkuri "\"")) (str "puuttuu data-cy " ankkuri)))))

(deftest sivu-less-ei-omista-simulaattorin-tyyleja
  (let [less (slurp sivu-less-tiedosto)]
    (is (empty? (esiintymat less #"ui-simulaattori"))
        "sivu-LESS ei saa sisältää simulaattorin selektoreita")
    (is (empty? (esiintymat less #"\.ui-tarkastelu-simulaattori"))
        "sivu-LESS ei saa ohjata simulaattoria .ui-tarkastelu-simulaattori -luokalla")))

(deftest kehys-ei-kytke-simulaattorin-luokkaa
  (is (empty? (esiintymat (slurp kehys-tiedosto) #"ui-tarkastelu-simulaattori"))
      "kehys ei saa lisätä simulaattorikohtaista luokkaa, jota sivu-LESS voisi ohjata"))

(deftest koodi-ja-puu-tokenit-ovat-itsenaisia
  (doseq [tiedosto komponenttien-less-tiedostot
          :let [less (slurp tiedosto)]]
    (is (empty? (esiintymat less #"var\(--[\w-]+\)"))
        (str tiedosto " käyttää tokenia ilman fallbackia, jolloin standalone-parent vaadittaisiin"))
    (is (str/includes? less "var(--ui-vali,") (str tiedosto " ei määritä väliä itsenäisesti"))))

(deftest virheilmoitukset-ovat-shared-palautteita
  (let [lahde (simulaattori-lahde)]
    (is (empty? (esiintymat lahde #"\[:p\s*\{[^}]*role"))
        "raakaa role-p-fallbackia ei saa olla")
    (is (empty? (esiintymat lahde #"role \"alert\""))
        "alert-rooli tulee shared tilaviestistä")
    (is (str/includes? lahde "[ui/laatikko") "validoinnin wrapper on shared laatikko")
    (is (str/includes? lahde "(sopimus/kelvollinen? puu)")
        "puu renderöidään vain kelvolliselle puulle")))

(defn- rakenne
  "Palauttaa puun hiccup-rakenteen muodossa [teksti [lapset...]]."
  [[_ _ lista]]
  (mapv (fn [[_ _ [_ _ teksti] alilista]]
          [teksti (when alilista (rakenne alilista))])
        lista))

(deftest koodi-renderoi-tekstin-pre-code-rakenteeseen
  (is (= [:pre {:class "ui-koodi" :data-cy "x"} [:code "(a)"]]
         (ui/koodi {:teksti "(a)" :data-cy "x"})))
  (is (thrown? AssertionError (ui/koodi {:teksti nil}))))

(deftest puu-renderoi-sisakkaisen-rakenteen
  (is (= [["a" [["b" [["c" nil]]]]] ["d" nil]]
         (rakenne (ui/puu {:solmut [{:teksti "a" :lapset [{:teksti "b" :lapset [{:teksti "c"}]}]}
                                    {:teksti "d"}]})))))

(deftest puu-hyvaksyy-vain-solmumuodon
  (testing "kelvolliset solmut"
    (is (vector? (ui/puu {:solmut []})))
    (is (some? (ui/puu {:solmut [{:teksti "a"}]}))))
  (testing "väärä muoto keskeyttää renderöinnin"
    (doseq [solmut [nil "abc" {:teksti "a"} [1] [{}] [{:lapset []}]
                    [{:teksti ""}] [{:teksti 1}] [{:teksti "a" :lapset "abc"}]
                    [{:teksti "a" :lapset [{:lapset []}]}]]]
      (is (thrown? AssertionError (ui/puu {:solmut solmut}))
          (str "hyväksyi virheellisen solmun: " (pr-str solmut))))))

(defn- sivun-lahde []
  (let [lahde (simulaattori-lahde)
        alku (str/index-of lahde "(defn sivu ")]
    (subs lahde alku)))

(deftest layout-a-esikatselu-ensin-validointi-ja-lahde-taysleveina
  (let [sivu (sivun-lahde)
        esikatselu (str/index-of sivu "[puu tila-atomi]")
        validointi (str/index-of sivu "[validointi]")
        lahde-paneeli (str/index-of sivu "[lahde]")]
    (testing "ei kaksipalstaista ruudukkoa esikatselun ja validoinnin ympärillä"
      (is (not (str/includes? sivu "[ui/ruudukko")))
      (is (not (str/includes? sivu ":palstoja")) "palstojen asettelu ei kuulu layout A:han"))
    (testing "järjestys: esikatselu, validointi, lähde"
      (is (some? esikatselu))
      (is (some? validointi))
      (is (some? lahde-paneeli))
      (is (< esikatselu validointi lahde-paneeli)))))

(deftest koodi-ja-puu-renderoivat-simulaattorissa
  (let [lahde (slurp lomakkeet-tiedosto)]
    (is (re-find #"\(register! :koodi \{:esikatselu koodi\s+:renderoi koodi-simulaattorissa\}\)" lahde)
        "koodi rekisteröi renderoi-funktion")
    (is (re-find #"\(register! :puu \{:esikatselu puu\s+:renderoi puu-simulaattorissa\}\)" lahde)
        "puu rekisteröi renderoi-funktion")))

(deftest koodi-css-sopimus-sailyy
  (let [less (slurp "dev-resources/less/komponentit/koodi.less")]
    (is (str/includes? less "max-height: 13rem") "lohko on rajattu korkeudeltaan")
    (is (str/includes? less "overflow: auto") "rajattu lohko rullautuu sisäisesti")
    (is (str/includes? less "white-space: pre-wrap") "rivitys säilyy")
    (is (str/includes? less "overflow-wrap: anywhere") "pitkät rivit murtuvat")
    (is (not (str/includes? less "white-space: pre;")) "pre ei saa korvata pre-wrap")))

(defn- virheet-edn [teksti]
  (sopimus/virheet (edn/read-string teksti)))

(deftest koodi-ja-puu-edn-validoituvat
  (testing "kelvolliset lähteet"
    (is (empty? (virheet-edn "[{:komponentti :koodi :asetukset {:teksti \"(a)\"}}]")))
    (is (empty? (virheet-edn "[{:komponentti :puu :asetukset {:solmut [{:teksti \"a\" :lapset [{:teksti \"b\"}]}]}}]"))))
  (testing "puun solmun rakenne tarkistetaan rekursiivisesti"
    (doseq [solmut ["[{:teksti \"a\" :lapset [{:teksti \"\"}]}]"
                    "[{:teksti \"a\" :lapset [{:teksti \"b\" :lapset [{:lapset []}]}]}]"
                    "[{:teksti \"a\" :lapset \"abc\"}]"
                    "[\"abc\"]"
                    "[{:teksti 1}]"]]
      (let [virheet (virheet-edn (str "[{:komponentti :puu :asetukset {:solmut " solmut "}}]"))]
        (is (seq virheet) (str "hyväksyi virheellisen puun: " solmut))
        (is (every? #(str/includes? % "puu") virheet)))))
  (testing "koodi vaatii tekstin"
    (is (seq (virheet-edn "[{:komponentti :koodi :asetukset {}}]")))))
