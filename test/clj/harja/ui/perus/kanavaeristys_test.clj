(ns harja.ui.perus.kanavaeristys-test
  (:require [clojure.java.shell :as shell]
            [clojure.set :as set]
            [clojure.test :refer [deftest is]]
            [harja.ui.perus :as ui]
            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.ui.perus.sanasto :as sanasto]))

(defn- resetit [css]
  (reduce (fn [tulos [_ juuri sisalto]]
            (update tulos juuri (fnil set/union #{})
              (into #{} (map second) (re-seq #"(--ui-[\w-]+)\s*:\s*initial\s*;" sisalto))))
    {}
    (re-seq #":where\(\.([\w-]+)\)\s*\{([^{}]*)\}" css)))

(deftest saman-juuren-css-saantojen-resetit-yhdistetaan
  (is (= {"ui-kortti" #{"--ui-vali" "--ui-pinta"}}
         (resetit (str ":where(.ui-kortti) { --ui-vali: initial; }"
                    ":where(.ui-kortti) { --ui-pinta: initial; }"
                    ":where(.ui-laatikko), :where(.ui-kortti) { --ui-leveys: var(--ui-vali, 0); }")))))

(deftest tietolistan-rivien-valikanava-sailyy-jalkelaisille
  (let [{:keys [exit out err]} (shell/sh "node_modules/.bin/lessc" "dev-resources/less/application.less")
        [_ _ [_ otsikko] [_ arvo] [_ sisennetty-otsikko] [_ sisennetty-arvo]]
        (ui/tietolista {:rivit [{:otsikko "Otsikko" :arvo "Arvo"}
                                {:otsikko "Sisennetty" :arvo "Arvo" :sisennys :pieni}]})]
    (is (zero? exit) err)
    (is (not (contains? (get (resetit out) "ui-tietolista" #{}) "--ui-vali"))
      "tietolista ei katkaise vanhemman välikanavaa rivien jälkeläisiltä")
    (is (= "ui-tietolista-otsikko" (:class otsikko)))
    (is (= "ui-tietolista-arvo" (:class arvo)))
    (is (= "ui-tietolista-otsikko ui-tietolista-rivi-sisennys ui-vali-pieni" (:class sisennetty-otsikko)))
    (is (= "ui-tietolista-arvo ui-tietolista-rivi-sisennys ui-vali-pieni" (:class sisennetty-arvo)))))

(deftest komponenttijuurien-kanavat-eristetaan-kaannetyssa-cssssa
  (let [{:keys [exit out err]} (shell/sh "node_modules/.bin/lessc" "dev-resources/less/application.less")
        reset (resetit out)]
    (is (zero? exit) err)
    (doseq [{:keys [id sanastot]} rekisteri/komponentit
            :let [sidotut (reduce set/union #{} (map #(get-in sanasto/sanastot [% :kanavat]) (vals sanastot)))
                  lisakanavat ({:ruudukko #{"--ui-ruudukko-palstat-tasainen"}} id)
                  kanavat (set/union sidotut lisakanavat)]
            :when (seq sidotut)]
      (is (= kanavat (get reset (str "ui-" (name id))))
        (str id " resetoi väärät kanavat; odotetut " kanavat)))
    (is (contains? (get reset "ui-ruudukko" #{}) "--ui-ruudukko-palstat-tasainen")
      "ruudukon oma palstakanava ei vuoda sisempään ruudukkoon")
    (is (not-any? reset ["ui-kortti-sisalto" "ui-osio-sisalto" "ui-tietolista-otsikko"])
      "sisäiset wrapperit ja rivit perivät komponentiltaan")
    (is (not-any? reset ["ui-koodi" "ui-puu"])
      "sanastottomat koodi ja puu säilyttävät kanavien periytymisen")))
