(ns harja.ui.perus.sanasto-kaytto-test
  "Lähdekoodivahti: sanastojen `ui-<sanasto>-*` -luokkia ei aseteta käsin.
  Luokat tuotetaan `sanasto/luokka` ja `sanasto/luokat` -funktioilla."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [harja.ui.perus.sanasto :as sanasto]))

(def ^:private skannattavat-hakemistot
  ["src/cljs/harja/views"
   "src/cljc/harja/ui/perus"])

(def ^:private sallitut-tiedostot
  "Sanaston määrittely itse tuottaa luokat, joten sitä ei skannata."
  #{"sanasto.cljc"})

(def ^:private sanastoluokkien-etuliitteet
  (->> (keys sanasto/sanastot)
    (remove #{:nappivariantti})
    (map #(str "ui-" (name %)))
    set))

(defn- kasin-asetettu-sanastoluokka?
  "Palauttaa true, jos merkkijonoliteraali koostuu pelkistä ui-luokista ja
  sisältää vähintään yhden sanastoluokan. Tekstiviestit, joissa luokka mainitaan
  sanojen seassa, eivät ole luokkaliteraaleja eivätkä täsmää."
  [literaali]
  (let [luokat (str/split (str/trim literaali) #"\s+")]
    (and (every? #(str/starts-with? % "ui-") luokat)
      (some (fn [luokka]
              (some #(str/starts-with? luokka (str % "-")) sanastoluokkien-etuliitteet))
        luokat))))

(defn- literaalit [sisalto]
  (map second (re-seq #"\"([^\"\\]*(?:\\.[^\"\\]*)*)\"" sisalto)))

(defn- loydetyt-kasin-asetetut [sisalto]
  (->> (literaalit sisalto)
    (filter kasin-asetettu-sanastoluokka?)))

(defn- skannattavat-tiedostot []
  (->> skannattavat-hakemistot
    (mapcat #(file-seq (io/file %)))
    (filter #(and (.isFile %)
               (re-find #"\.(clj|cljc|cljs|edn)$" (.getName %))
               (not (sallitut-tiedostot (.getName %)))))))

(deftest tunnistaa-kasin-asetetun-sanastoluokan
  (testing "käsin asetettu ui-<sanasto>-* -luokka tunnistetaan"
    (is (seq (loydetyt-kasin-asetetut "[:div {:class \"ui-vali-pieni\"}]")))
    (is (seq (loydetyt-kasin-asetetut "{:class \"ui-laatikko ui-savy-info\"}"))))
  (testing "tavallinen teksti, jossa luokkaan viitataan, ei ole virhe"
    (is (empty? (loydetyt-kasin-asetetut "\"Sisäkortti palautuu ui-savy-ei-oletukseen.\"")))
    (is (empty? (loydetyt-kasin-asetetut "\"Luokka ui-vali-pieni on vanhentunut\"")))))

(deftest sanastoluokkia-ei-aseteta-kasin
  (doseq [tiedosto (skannattavat-tiedostot)
          :let [loydetyt (loydetyt-kasin-asetetut (slurp tiedosto))]]
    (testing (str (.getPath tiedosto) " ei sisällä käsin asetettuja sanastoluokkia")
      (is (empty? loydetyt)
        (str "Käytä sanasto/luokka tai sanasto/luokat. Löytyi: " (pr-str loydetyt))))))
