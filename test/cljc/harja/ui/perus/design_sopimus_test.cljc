(ns harja.ui.perus.design-sopimus-test
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [harja.ui.perus.design-sopimus :as ds]
            [harja.ui.perus.tokenit :as tokenit]))

(def fixture-a
  "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.2.0\",\"puu\":[{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":\"keski\",\"data-cy\":\"design-pino\"},\"lapset\":[{\"komponentti\":\"laatikko\",\"asetukset\":{\"sisennys\":\"pieni\",\"savy\":\"neutraali\",\"data-cy\":\"design-laatikko-1\"},\"lapset\":[]},{\"komponentti\":\"laatikko\",\"asetukset\":{\"sisennys\":\"keski\",\"data-cy\":\"design-laatikko-2\"},\"lapset\":[]}]}]}")

(def fixture-b
  "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.2.0\",\"puu\":[{\"komponentti\":\"pino\",\"lapset\":[{\"komponentti\":\"laatikko\",\"lapset\":[]},{\"komponentti\":\"laatikko\",\"lapset\":[]}]}]}")

(defn- dokumentti [puu-json]
  (str "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.2.0\",\"puu\":" puu-json "}"))

(defn- koodit [teksti] (mapv (juxt :koodi :polku) (:virheet (ds/tarkista teksti))))

(deftest kelvolliset-fixturet
  (testing "A: kaikki asetukset"
    (let [{:keys [virheet puu]} (ds/tarkista fixture-a)]
      (is (empty? virheet))
      (is (= {:komponentti :pino
              :asetukset {:vali :keski :data-cy "design-pino"}
              :lapset [{:komponentti :laatikko
                        :asetukset {:sisennys :pieni :savy :neutraali :data-cy "design-laatikko-1"}
                        :lapset []}
                       {:komponentti :laatikko
                        :asetukset {:sisennys :keski :data-cy "design-laatikko-2"}
                        :lapset []}]}
             (first puu)))))
  (testing "B: valinnaiset asetukset puuttuvat, JSONia ei täydennetä"
    (let [{:keys [virheet puu]} (ds/tarkista fixture-b)]
      (is (empty? virheet))
      (is (nil? (:asetukset (first puu))))
      (is (= [:laatikko :laatikko] (mapv :komponentti (:lapset (first puu))))))))

(deftest vanha-julkaisuversio-ei-peita-sisaltovirheita
  (is (empty? (koodit "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.1.0\",\"puu\":[]}")))
  (is (= [[:vapaa-mitta "/puu/0/asetukset/vali"]]
         (koodit "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.1.0\",\"puu\":[{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":\"10rem\"}}]}"))))

(deftest sisaltotunniste-on-vain-informatiivinen
  (is (empty? (koodit "{\"formaattiversio\":\"1.0.0\",\"sisaltotunniste\":\"sha256:vanha\",\"puu\":[]}")))
  (is (= [[:vapaa-mitta "/puu/0/asetukset/vali"]]
         (koodit "{\"formaattiversio\":\"1.0.0\",\"sisaltotunniste\":\"sha256:nykyinen\",\"puu\":[{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":\"10rem\"}}]}")))
  (is (empty? (koodit "{\"formaattiversio\":\"1.0.0\",\"puu\":[]}"))))

(deftest json-edn-muunnos-sailyttaa-merkityksen
  (let [{:keys [puu json]} (ds/tarkista fixture-a)]
    (is (= puu (ds/json->edn (ds/edn->json puu))))
    (is (= [:pino] (mapv :komponentti puu)))
    (is (= json (mapv #(into {} %) (ds/edn->json puu)))
        "edn->json tuottaa saman datan kuin alkuperäinen")))

(deftest virheelliset-fixturet
  (testing "C: vapaa mitta"
    (is (= [[:vapaa-mitta "/puu/0/asetukset/vali"]]
           (koodit (dokumentti "[{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":\"10rem\"}}]")))))
  (testing "tuntematon komponentti, asetus ja arvo"
    (is (= [[:tuntematon-komponentti "/puu/0/komponentti"]]
           (koodit (dokumentti "[{\"komponentti\":\"ufo\"}]"))))
    (is (= [[:tuntematon-asetus "/puu/0/asetukset/luokka"]]
           (koodit (dokumentti "[{\"komponentti\":\"pino\",\"asetukset\":{\"luokka\":\"x\"}}]"))))
    (is (= [[:tuntematon-arvo "/puu/0/asetukset/savy"]]
           (koodit (dokumentti "[{\"komponentti\":\"laatikko\",\"asetukset\":{\"savy\":\"virhe\"}}]")))
        "savy rajataan arvoihin ei ja neutraali"))
  (testing "väärä vanhempi (synteettinen katalogi, jossa laatikko sallii vain sivun)"
    (let [k (assoc-in (ds/katalogi) ["komponentit" 0 "sallitutVanhemmat"] ["sivu"])
          teksti (dokumentti "[{\"komponentti\":\"pino\",\"lapset\":[{\"komponentti\":\"laatikko\"}]}]")]
      (is (= [[:vanhempi-ei-sallittu "/puu/0/lapset/0/komponentti"]]
             (mapv (juxt :koodi :polku) (:virheet (ds/tarkista k teksti)))))
      (is (empty? (:virheet (ds/tarkista teksti))))))
  (testing "tuntematon kenttä ja funktio/hiccup-tyyppiset arvot"
    (is (= [[:tuntematon-kentta "/puu/0/tyyli"]]
           (koodit (dokumentti "[{\"komponentti\":\"pino\",\"tyyli\":\"x\"}]"))))
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/vali"]]
           (koodit (dokumentti "[{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":[\"div\"]}}]")))))
  (testing "data-cy-kuvio"
    (is (= [[:virheellinen-data-cy "/puu/0/asetukset/data-cy"]]
           (koodit (dokumentti "[{\"komponentti\":\"pino\",\"asetukset\":{\"data-cy\":\"Iso Kirjain\"}}]")))))
  (testing "tuntematon formaatti hylätään ilman fallbackia"
    (is (= [[:tuntematon-formaattiversio "/formaattiversio"]]
           (koodit "{\"formaattiversio\":\"9.0.0\",\"julkaisuversio\":\"0.2.0\",\"puu\":[]}"))))
  (testing "syntaksi ja duplikaatit"
    (is (= [[:json-syntaksi ""]] (koodit "{\"puu\":")))
    (is (= [[:duplikaattiavain "/puu/0"]]
           (koodit (dokumentti "[{\"komponentti\":\"pino\",\"komponentti\":\"laatikko\"}]"))))
    (is (= [[:duplikaattiavain "/puu/0"]]
           (koodit (dokumentti "[{\"komponentti\":\"pino\",\"\\u006bomponentti\":\"pino\"}]")))
        "escape-muotoinen avain on sama avain"))
  (testing "puuttuva ja väärätyyppinen puu"
    (is (= [[:puuttuva-kentta "/puu"]]
           (koodit "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.2.0\"}")))
    (is (= [[:vaara-tyyppi "/puu"]]
           (koodit "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.2.0\",\"puu\":{}}"))))
  (testing "väärätyyppiset lapset ja ylimääräinen juurikenttä"
    (is (= [[:vaara-tyyppi "/puu/0/lapset"]]
           (koodit (dokumentti "[{\"komponentti\":\"pino\",\"lapset\":{}}]"))))
    (is (= [[:tuntematon-kentta "/x"]]
           (koodit "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.2.0\",\"puu\":[],\"x\":1}")))))

(deftest virheet-ovat-koneellisia-ja-jarjestettyja
  (let [{:keys [virheet]} (ds/tarkista (dokumentti "[{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":\"x\"}},{\"komponentti\":\"ufo\"}]"))]
    (is (every? #(and (keyword? (:koodi %)) (string? (:polku %)) (= :virhe (:vakavuus %))
                      (string? (:viesti %)) (string? (:korjaus %)))
                virheet))
    (is (= ["/puu/0/asetukset/vali" "/puu/1/komponentti"] (mapv :polku virheet))))
  (testing "numeeriset indeksit järjestyvät numeerisesti (/puu/2 ennen /puu/10)"
    (let [solmut (str/join "," (repeat 12 "{\"komponentti\":\"ufo\"}"))
          polut (mapv :polku (:virheet (ds/tarkista (dokumentti (str "[" solmut "]")))))]
      (is (= ["/puu/2/komponentti" "/puu/10/komponentti"] [(nth polut 2) (nth polut 10)]))))
  (testing "toisto on deterministinen"
    (is (= (ds/tarkista fixture-a) (ds/tarkista fixture-a)))))

(deftest syoterajat-raja-ja-raja-plus-yksi
  (let [solmu "{\"komponentti\":\"pino\"}"
        puu (fn [n] (dokumentti (str "[" (str/join "," (repeat n solmu)) "]")))
        sisakkain (fn [syvyys]
                    ;; dokumentti-olio + puu-taulukko = 2 tasoa; jokainen solmu lisää 2 (olio + lapset)
                    (let [n (quot (- syvyys 2) 2)
                          alku (apply str (repeat n "{\"komponentti\":\"pino\",\"lapset\":["))
                          loppu (apply str (repeat n "]}"))]
                      (dokumentti (str "[" alku "]" loppu "]"))))]
    (testing "solmumäärä"
      (is (empty? (:virheet (ds/tarkista (puu 500)))))
      (is (= [[:liian-monta-solmua "/puu"]] (koodit (puu 501)))))
    (testing "syvyys"
      (is (not= [[:liian-syva ""]] (koodit (str "{\"a\":" (apply str (repeat 31 "[")) (apply str (repeat 31 "]")) "}"))))
      (is (= [[:liian-syva ""]] (koodit (str "{\"a\":" (apply str (repeat 32 "[")) (apply str (repeat 32 "]")) "}")))))
    (testing "tavukoko"
      (let [tayte (fn [n] (str "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.2.0\",\"puu\":[],\"x\":\""
                                (apply str (repeat n "a")) "\"}"))
            perus (count (tayte 0))
            raja (:tavut ds/rajat)]
        (is (not= :liian-iso (ffirst (koodit (tayte (- raja perus))))))
        (is (= [[:liian-iso ""]] (koodit (tayte (inc (- raja perus))))))))
    (is some? sisakkain)))

(deftest katalogi-johdetaan-kanonisesta-datasta
  (let [k (ds/katalogi)]
    (is (= tokenit/formaattiversio (get k "formaattiversio")))
    (is (= "keski" (get-in k ["komponentit" 1 "asetukset" "vali" "oletus"])))
    (is (= "ei" (get-in k ["komponentit" 0 "asetukset" "savy" "oletus"])))
    (is (contains? (get-in k ["komponentit" 0 "asetukset" "data-cy"]) "oletus"))
    (is (= ["laatikko" "pino"] (mapv #(get % "id") (get k "komponentit"))))
    (is (= ["ei" "neutraali"] (get-in k ["komponentit" 0 "asetukset" "savy" "arvot"])))
    (is (= ["minimi" "pieni" "keski" "suuri"] (get-in k ["sanastot" "vali" "arvot"])))
    (is (= #{"sivu" "pino" "laatikko"}
           (set (get-in k ["komponentit" 1 "sallitutVanhemmat"]))))))

(deftest perassa-oleva-sisalto-hylataan
  (doseq [loppu [" {}" " garbage" " null" " 123"]]
    (is (seq (:virheet (ds/tarkista (str fixture-a loppu)))) loppu))
  (is (empty? (:virheet (ds/tarkista (str fixture-a "\n  "))))))

(deftest edn-json-kierto-sailyttaa-puun
  (let [puu (:puu (ds/tarkista fixture-a))]
    (is (= puu (ds/json->edn (ds/edn->json puu))))))
