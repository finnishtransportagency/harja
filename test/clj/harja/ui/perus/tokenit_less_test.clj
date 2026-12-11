(ns harja.ui.perus.tokenit-less-test
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]))

(defn- literaalit [teksti]
  (let [teksti (-> teksti
                 (str/replace #"(?s)/\*.*?\*/" "")
                 (str/replace #"(?m)//.*$" ""))
        ilmoitukset (re-seq #"(?m)(?:^|(?<=[;{]))\s*(?:--ui-merkki-reunasade|border(?:-(?:top|right|bottom|left|block-start|block-end|inline-start|inline-end|block|inline))?(?:-width)?|border(?:-(?:top-left|top-right|bottom-left|bottom-right|start-start|start-end|end-start|end-end))?-radius|(?:box|text)-shadow|min-height|max-height)\s*:\s*([^;{}]+);" teksti)
        katkaisut (re-seq #"@media[^{};]*?\((?:min|max)-width\s*:\s*([^)]*)\)" teksti)
        mitta #"(?i)(?:\d*\.)?\d+(?:px|rem|em|vh|vw|vmin|vmax|%|cm|mm|in|pt|pc)\b|(?:\d*\.)?\d+%"]
    (->> (concat ilmoitukset katkaisut)
      (map second)
      (filter #(re-find mitta %)))))

(deftest mittaliteraalien-tunnistus
  (testing "nimetyt muuttujat ja yksikötön nolla sallitaan"
    (is (empty? (literaalit "border: 0;\nmax-height: @ui-koodi-korkeus;\n@media (max-width: @ui-katkaisu-kapea) {}"))))
  (testing "eri mittayksiköt tunnistetaan myös shorthand-arvoista"
    (is (= 6 (count (literaalit ".luokka { border: 1px solid red; border-radius: 50%;\nbox-shadow: 0 0.25rem 1rem black;\nborder-inline-width: 1px;\ntext-shadow: 0 1px black; }\n@media screen and (max-width: 48rem) {}"))))))

(deftest komponenttien-sisaiset-mitat-kayttavat-tokeneita
  (doseq [tiedosto (->> (file-seq (io/file "dev-resources/less/komponentit"))
                     (filter #(.isFile %))
                     (filter #(str/ends-with? (.getName %) ".less"))
                     (remove #(= "muuttujat.less" (.getName %)))
                     (sort-by #(.getPath %)))
          arvo (literaalit (slurp tiedosto))]
    (is false (str (.getPath tiedosto) ": korvaa mittaliteraali tokenilla: " arvo))))
