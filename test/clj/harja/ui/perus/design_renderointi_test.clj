(ns harja.ui.perus.design-renderointi-test
  "Design-tuki on sidottu renderöintiin koneellisesti: jokainen design-tuettu komponentti on
  renderöitävä cljs-puolella, ja design-tuki tulee rekisterin `:design-sopimus`-merkinnästä.
  Renderöinti luetaan cljs-lähdekoodista `:renderoi`-rekisteröinnistä, ei käsin ylläpidetystä listasta."
  (:require [clojure.java.io :as io]
            [clojure.set :as set]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [harja.ui.perus.design-sopimus :as ds]
            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.ui.perus.simulaattori :as simulaattori]))

(def ^:private cljs-lahdekoodit
  (->> (file-seq (io/file "src/cljs"))
    (filter #(str/ends-with? (str %) ".cljs"))
    (map slurp)))

(defn- renderoitavat-komponentit []
  (->> cljs-lahdekoodit
    (mapcat #(re-seq #"(?s)\(register!\s+:([\w?!-]+)\s+\{[^}]*:renderoi\b" %))
    (map (comp keyword second))
    set))

(defn- design-tuetut-katalogissa []
  (->> (get (ds/katalogi) "komponentit")
    (filter #(true? (get % "designTuki")))
    (map (comp keyword #(get % "id")))
    set))

(deftest design-tuetut-ovat-renderoitavia
  (let [tuetut (design-tuetut-katalogissa)
        renderoitavat (renderoitavat-komponentit)]
    (is (seq tuetut) "design-tuki on tyhjä")
    (is (empty? (set/difference tuetut renderoitavat))
      (str "design-tuettu komponentti ei ole renderöitävissä: "
        (sort (set/difference tuetut renderoitavat))))))

(deftest design-tuki-on-rekisterin-merkinta
  (is (= (set (map :id (filter :design-sopimus rekisteri/komponentit)))
         (design-tuetut-katalogissa))
    "katalogin designTuki poikkeaa rekisterin :design-sopimus-merkinnöistä"))

(deftest tekstikentta-toimii-pinon-lapsena-design-polussa
  (let [tulos (ds/tarkista "{\"formaattiversio\":\"1.0.0\",\"puu\":[{\"komponentti\":\"pino\",\"lapset\":[{\"komponentti\":\"tekstikentta\",\"asetukset\":{\"placeholder\":\"Kirjoita\",\"disabled?\":true}}]}]}")]
    (is (empty? (:virheet tulos)) (pr-str (:virheet tulos)))
    (is (= {:komponentti :tekstikentta
            :asetukset {:placeholder "Kirjoita" :disabled? true}}
           (get-in tulos [:puu 0 :lapset 0])))))

(deftest kenttaryhma-ja-tekstikentta-toimivat-lomakkeessa
  (let [tulos (ds/tarkista "{\"formaattiversio\":\"1.0.0\",\"puu\":[{\"komponentti\":\"lomake\",\"asetukset\":{\"data-cy\":\"lomake\"},\"lapset\":[{\"komponentti\":\"kenttaryhma\",\"asetukset\":{\"data-cy\":\"nimi\",\"otsikko\":\"Nimi\",\"pakollinen?\":true},\"lapset\":[{\"komponentti\":\"tekstikentta\",\"asetukset\":{\"placeholder\":\"Kirjoita nimi\"}}]}]}]}")]
    (is (empty? (:virheet tulos)) (pr-str (:virheet tulos)))
    (is (= "Kirjoita nimi"
           (get-in tulos [:puu 0 :lapset 0 :lapset 0 :asetukset :placeholder])))))

(deftest muokkausgrid-hylkaa-paallekkaiset-rivitunnisteet
  (let [puu [{:komponentti :muokkausgrid
              :asetukset {:sarakkeet [{:nimi :selite :otsikko "Selite" :tyyppi :string}]
                          :rivit [{:id 1 :selite "Arvo 1"} {:id 1 :selite "Arvo 2"}]}}]
        virheet (simulaattori/koneelliset-virheet puu)]
    (is (some #(= [0 "asetukset" "rivit" 1 "id"] (:polku %)) virheet)
      (pr-str virheet))
    (is (empty? (simulaattori/koneelliset-virheet (assoc-in puu [0 :asetukset :rivit 1 :id] 2))))
    (let [tulos (ds/tarkista "{\"formaattiversio\":\"1.0.0\",\"puu\":[{\"komponentti\":\"muokkausgrid\",\"asetukset\":{\"sarakkeet\":[{\"nimi\":\"selite\",\"otsikko\":\"Selite\",\"tyyppi\":\"string\"}],\"rivit\":[{\"id\":1,\"selite\":\"Arvo 1\"},{\"id\":1,\"selite\":\"Arvo 2\"}]}}]}")]
      (is (some #(and (= :simulaattori-saanto (:koodi %))
                   (= "/puu/0/asetukset/rivit/1/id" (:polku %)))
            (:virheet tulos))
        (pr-str (:virheet tulos))))))

(deftest muokkausgrid-hylkaa-ristiriitaiset-sarakkeet
  (let [puu [{:komponentti :muokkausgrid
              :asetukset {:sarakkeet [{:nimi :selite :otsikko "Teksti" :tyyppi :string}
                                      {:nimi :selite :otsikko "Numero" :tyyppi :numero}]
                          :rivit [{:id 1 :selite "teksti"}]}}]
        virheet (simulaattori/koneelliset-virheet puu)]
    (is (some #(= [0 "asetukset" "sarakkeet" 1 "nimi"] (:polku %)) virheet)
      (pr-str virheet))
    (is (empty? (simulaattori/koneelliset-virheet (assoc-in puu [0 :asetukset :sarakkeet 1 :nimi] :maara))))
    (let [tulos (ds/tarkista "{\"formaattiversio\":\"1.0.0\",\"puu\":[{\"komponentti\":\"muokkausgrid\",\"asetukset\":{\"sarakkeet\":[{\"nimi\":\"selite\",\"otsikko\":\"Teksti\",\"tyyppi\":\"string\"},{\"nimi\":\"selite\",\"otsikko\":\"Numero\",\"tyyppi\":\"numero\"}],\"rivit\":[{\"id\":1,\"selite\":\"teksti\"}]}}]}")]
      (is (some #(= "/puu/0/asetukset/sarakkeet/1/nimi" (:polku %)) (:virheet tulos))
        (pr-str (:virheet tulos))))))

(deftest muokkausgrid-hylkaa-tunnistesarakkeen-vaaran-tyypin
  (let [puu [{:komponentti :muokkausgrid
              :asetukset {:sarakkeet [{:nimi :id :otsikko "Teksti" :tyyppi :string}]
                          :rivit [{:id 1}]}}]
        virheet (simulaattori/koneelliset-virheet puu)]
    (is (some #(= [0 "asetukset" "sarakkeet" 0 "tyyppi"] (:polku %)) virheet)
      (pr-str virheet))
    (is (empty? (simulaattori/koneelliset-virheet (assoc-in puu [0 :asetukset :sarakkeet 0 :tyyppi] :numero))))
    (let [tulos (ds/tarkista "{\"formaattiversio\":\"1.0.0\",\"puu\":[{\"komponentti\":\"muokkausgrid\",\"asetukset\":{\"sarakkeet\":[{\"nimi\":\"id\",\"otsikko\":\"Teksti\",\"tyyppi\":\"string\"}],\"rivit\":[{\"id\":1}]}}]}")]
      (is (some #(= "/puu/0/asetukset/sarakkeet/0/tyyppi" (:polku %)) (:virheet tulos))
        (pr-str (:virheet tulos))))))

(deftest kenttaryhma-hylkaa-puuttuvan-lapsikentan
  (let [tulos (ds/tarkista "{\"formaattiversio\":\"1.0.0\",\"puu\":[{\"komponentti\":\"lomake\",\"asetukset\":{\"data-cy\":\"lomake\"},\"lapset\":[{\"komponentti\":\"kenttaryhma\",\"asetukset\":{\"data-cy\":\"nimi\",\"otsikko\":\"Nimi\"}}]}]}")]
    (is (some #(= :simulaattori-saanto (:koodi %)) (:virheet tulos))
      (pr-str (:virheet tulos)))))
