(ns harja.ui.perus.design-sopimus-test
  (:require #?(:clj [cheshire.core :as json])
            [clojure.set :as set]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]

            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.tokenit :as tokenit]
            [harja.ui.perus.design-sopimus :as ds]
            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.ui.perus.simulaattori :as simulaattori]
            [harja.ui.perus.esimerkkisivut :as esimerkkisivut]))

(def fixture-a
  "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.2.0\",\"puu\":[{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":\"keski\",\"data-cy\":\"design-pino\"},\"lapset\":[{\"komponentti\":\"laatikko\",\"asetukset\":{\"sisennys\":\"pieni\",\"savy\":\"neutraali\",\"data-cy\":\"design-laatikko-1\"},\"lapset\":[]},{\"komponentti\":\"laatikko\",\"asetukset\":{\"sisennys\":\"keski\",\"data-cy\":\"design-laatikko-2\"},\"lapset\":[]}]}]}")

(def fixture-b
  "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.2.0\",\"puu\":[{\"komponentti\":\"pino\",\"lapset\":[{\"komponentti\":\"laatikko\",\"lapset\":[]},{\"komponentti\":\"laatikko\",\"lapset\":[]}]}]}")

(defn- dokumentti [puu-json]
  (str "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.2.0\",\"puu\":" puu-json "}"))

(defn- indeksi [katalogi id]
  (first (keep-indexed #(when (= id (get %2 "id")) %1) (get katalogi "komponentit"))))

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
    (let [k (let [k0 (ds/katalogi)] (assoc-in k0 ["komponentit" (indeksi k0 "laatikko") "sallitutVanhemmat"] ["sivu"]))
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
  (let [k (ds/katalogi)
        kohde (fn [id] (get-in k ["komponentit" (indeksi k id)]))]
    (is (= tokenit/formaattiversio (get k "formaattiversio")))
    (is (= "keski" (get-in (kohde "pino") ["asetukset" "vali" "oletus"])))
    (is (= "ei" (get-in (kohde "laatikko") ["asetukset" "savy" "oletus"])))
    (is (contains? (get-in (kohde "laatikko") ["asetukset" "data-cy"]) "oletus"))
    (is (= ["ei" "neutraali"] (get-in (kohde "laatikko") ["asetukset" "savy" "arvot"])))
    (is (= ["minimi" "pieni" "keski" "suuri"] (get-in k ["sanastot" "vali" "arvot"])))
    (is (= #{"sivu" "pino" "laatikko" "vaaka" "ruudukko" "sailio" "osio"}
          (set (get (kohde "laatikko") "sallitutVanhemmat"))))))

(deftest perassa-oleva-sisalto-hylataan
  (doseq [loppu [" {}" " garbage" " null" " 123"]]
    (is (seq (:virheet (ds/tarkista (str fixture-a loppu)))) loppu))
  (is (empty? (:virheet (ds/tarkista (str fixture-a "\n  "))))))

(deftest edn-json-kierto-sailyttaa-puun
  (let [puu (:puu (ds/tarkista fixture-a))]
    (is (= puu (ds/json->edn (ds/edn->json puu))))))

(deftest katalogi-kayttaa-sidottua-sanastoa
  (let [pino (first (filter #(= :pino (:id %)) rekisteri/komponentit))]
    (with-redefs [rekisteri/komponentit [(assoc-in pino [:sanastot :vali] :sisennys)]]
      (let [katalogi (ds/katalogi)]
        (is (= #{"sisennys"} (set (keys (get katalogi "sanastot")))))
        (is (= "sisennys" (get-in katalogi ["komponentit" 0 "asetukset" "vali" "sanasto"])))))))

(deftest muunnos-kayttaa-komponentin-asetuksen-tyyppia
  (let [katalogi {"komponentit" [{"id" "a" "asetukset" {"arvo" {"tyyppi" "sanasto"}}}
                                 {"id" "b" "asetukset" {"arvo" {"tyyppi" "merkkijono"}}}]}
        puu [{"komponentti" "a" "asetukset" {"arvo" "valinta"}}
             {"komponentti" "b" "asetukset" {"arvo" "teksti"}}]]
    (is (= [{:komponentti :a :asetukset {:arvo :valinta}}
            {:komponentti :b :asetukset {:arvo "teksti"}}]
          (ds/json->edn katalogi puu)))))

(deftest vanhan-katalogimuodon-validointi
  (let [vanha (update (ds/katalogi) "komponentit"
                (fn [komponentit]
                  (mapv #(dissoc % "designTuki") (filter #(get % "designTuki") komponentit))))]
    (is (= [] (:virheet (ds/tarkista vanha fixture-a))))))

(deftest katalogi-kattaa-koko-rekisterin
  (let [k (ds/katalogi)
        katalogin-idt (set (map #(get % "id") (get k "komponentit")))
        rekisterin-idt (set (map #(name (:id %)) rekisteri/komponentit))]
    (is (= (count rekisteri/komponentit) (count (get k "komponentit"))))
    (is (= rekisterin-idt katalogin-idt))
    (testing "vain design-tuki komponentit saavat design-asetukset"
      (is (= (set (map (comp name :id) (filter :design-sopimus rekisteri/komponentit)))
            (set (keep #(when (get % "designTuki") (get % "id")) (get k "komponentit"))))))))

(deftest katalogi-kuvaa-rajaukset-ja-tuotantoasetukset-ilman-ei-viety-luokkaa
  (let [k (ds/katalogi)
        muut (remove #(get % "designTuki") (get k "komponentit"))
        rajaukset (set (map #(get % "designRajaus") muut))]
    (testing "rajaus ei väitä rendererin puuttuvan rekisterin metatietojen perusteella"
      (is (= #{"design-sopimus-puuttuu"} rajaukset)))
    (testing "design-komponentilla ei ole rajausta"
      (is (every? #(not (contains? % "designRajaus"))
            (filter #(get % "designTuki") (get k "komponentit")))))
    (testing "tuotantoasetukset ovat JSON-kuvauksia kaikille komponenteille"
      (is (every? map? (map #(get % "tuotantoAsetukset") (get k "komponentit"))))
      (is (= "vali" (get-in (first (filter #(= "pino" (get % "id")) (get k "komponentit")))
                      ["sanastot" "vali"])))
      (doseq [komponentti rekisteri/komponentit
              :let [vienti (first (filter #(= (name (:id komponentti)) (get % "id"))
                                    (get k "komponentit")))]]
        (is (= (set (map name (:sallitut-vanhemmat komponentti)))
              (set (get vienti "tuotantoSallitutVanhemmat")))
          (str (:id komponentti) " tuotannon vanhempisuhteet"))
        (is (= (into {} (map (fn [[asetus sanasto]] [(name asetus) (name sanasto)])) (:sanastot komponentti))
              (get vienti "sanastot"))
          (str (:id komponentti) " sanastosidonnat"))))
    (testing "funktiot ja muut ei-JSON-arvot hylätään"
      (is (thrown? Exception (ds/json-kuvaus {"a" (fn [])})))
      (is (thrown? Exception (ds/json-kuvaus (atom 1))))
      (is (= {"a" ["b" 1 nil]} (ds/json-kuvaus {:a [:b 1 nil]}))))))

(defn- rekursiiviset-avaimet-ok? [arvo]
  (cond
    (map? arvo) (every? (fn [[k v]]
                          (and (or (not (contains? #{"avaimet"} k)) (map? v))
                            (or (not (contains? #{"alkio"} k)) (map? v))
                            (rekursiiviset-avaimet-ok? v)))
                  arvo)
    (sequential? arvo) (every? rekursiiviset-avaimet-ok? arvo)
    :else true))

(deftest katalogi-tuotanto-ja-simulaattori-rekursiivisesti
  (let [k (ds/katalogi)
        kohde (fn [id] (first (filter #(= id (get % "id")) (get k "komponentit"))))]
    (testing "sisäkkäiset avaimet ja alkiot säilyvät kaikille komponenteille"
      (is (every? #(rekursiiviset-avaimet-ok? (get % "tuotantoAsetukset")) (get k "komponentit"))))
    (testing "map-asetuksen avaimet exportataan rekursiivisesti"
      (let [merkki (get-in (kohde "kortti") ["tuotantoAsetukset" "merkki"])]
        (is (= "merkkijono" (get-in merkki ["avaimet" "teksti" "tyyppi"])))
        (is (true? (get-in merkki ["avaimet" "teksti" "pakollinen?"])))))
    (testing "vektorin alkion kuvaus exportataan"
      (is (map? (get-in (kohde "tietolista") ["tuotantoAsetukset" "rivit" "alkio"]))))
    (testing "simulaattorin poikkeus korvaa tuotannon avaimen simulaattoriAsetukset-kentässä"
      (let [pudotus (kohde "livi-pudotusvalikko")]
        (is (contains? (get pudotus "simulaattoriAsetukset") "optiot"))
        (is (not= (get-in pudotus ["tuotantoAsetukset" "optiot"])
              (get-in pudotus ["simulaattoriAsetukset" "optiot"])))))
    (testing "simulaattoriAsetukset ja tuotantoAsetukset vastaavat rekisterin projektioita"
      (doseq [komponentti rekisteri/komponentit
              :let [vienti (kohde (name (:id komponentti)))]]
        (is (= (ds/json-kuvaus (or (:simulaattori-asetukset komponentti) {}))
              (get vienti "simulaattoriAsetukset")))
        (is (= (ds/json-kuvaus (or (:asetukset komponentti) {}))
              (get vienti "tuotantoAsetukset")))))
    (testing "simulaattorin tehokas asetusjoukko on tuotannon ja poikkeusten yhdiste"
      (doseq [komponentti rekisteri/komponentit]
        (is (= (set (keys (rekisteri/simulaattori-asetukset komponentti)))
              (set (concat (keys (:asetukset komponentti))
                     (keys (:simulaattori-asetukset komponentti))))))))))

(deftest sanastoavaimet-tulevat-katalogista
  (testing "keyword-muunnos seuraa katalogin sanastomerkintöjä, ei kiinteää nimilistaa"
    (let [k (ds/katalogi)
          laatikko (indeksi k "laatikko")
          k2 (assoc-in k ["komponentit" laatikko "asetukset" "tyyli"]
               {"tyyppi" "sanasto" "sanasto" "savy" "arvot" ["ei"] "oletus" "ei"})
          puu [{"komponentti" "laatikko" "asetukset" {"tyyli" "ei" "data-cy" "vali"}}]]
      (is (= [{:komponentti :laatikko
               :asetukset {:tyyli :ei :data-cy "vali"}}]
            (ds/json->edn k2 puu))
        "sanastoavain muuttuu keywordiksi, vapaa teksti pysyy merkkijonona"))))

(deftest vapaa-teksti-ei-muutu-keywordiksi
  (let [puu [{"komponentti" "pino" "asetukset" {"vali" "keski" "data-cy" "keski"}}]]
    (is (= [{:komponentti :pino :asetukset {:vali :keski :data-cy "keski"}}]
          (ds/json->edn puu)))))

(deftest skalaarit-hylataan-tyyppivirheena-polulla
  (doseq [arvo ["false" "0" "null" "1" "{}" "[]"]]
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/vali"]]
          (koodit (dokumentti (str "[{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":" arvo "}}]"))))
      arvo)))

(deftest tyhja-merkkijono-ei-kelpaa-sanastossa-eika-data-cyssa
  (is (= [[:tuntematon-arvo "/puu/0/asetukset/vali"]]
        (koodit (dokumentti "[{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":\"\"}}]"))))
  (is (= [[:virheellinen-data-cy "/puu/0/asetukset/data-cy"]]
        (koodit (dokumentti "[{\"komponentti\":\"pino\",\"asetukset\":{\"data-cy\":\"\"}}]")))))

(deftest sisakkaisen-lapsen-virhe-saa-tarkan-polun
  (is (= [[:tuntematon-arvo "/puu/0/lapset/1/asetukset/sisennys"]]
        (koodit (dokumentti "[{\"komponentti\":\"pino\",\"lapset\":[{\"komponentti\":\"laatikko\"},{\"komponentti\":\"laatikko\",\"asetukset\":{\"sisennys\":\"x\"}}]}]")))))

(deftest sisakkainen-asetusrakenne-hylataan-design-polussa
  (is (= [[:vaara-tyyppi "/puu/0/asetukset/vali"]]
        (koodit (dokumentti "[{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":{\"x\":{\"y\":1}}}}]")))))

(deftest sanastojen-viennit-vastaavat-sanastotyyppisia-asetuksia
  (let [k (ds/katalogi)
        sanastotyyppiset (set (for [c (get k "komponentit") [_ m] (get c "asetukset")
                                    :when (= "sanasto" (get m "tyyppi"))]
                                (get m "sanasto")))]
    (testing "design-asetusten sanastot ovat katalogissa"
      (is (set/subset? sanastotyyppiset (set (keys (get k "sanastot"))))))
    (testing "katalogin sanastot ovat täsmälleen rekisterin käyttösidonnat"
      (is (= (set (map name (ds/sanastojen-kayttosidonnat))) (set (keys (get k "sanastot"))))))))


(defn- pino-asetuksilla [asetukset-json]
  (dokumentti (str "[{\"komponentti\":\"pino\",\"asetukset\":" asetukset-json ",\"lapset\":[]}]")))

(deftest vaara-tyyppi-hylataan-kaikilla-skalaarilla
  (testing "numero, totuusarvo ja nolla eivät ole design-asetuksia, vaikka ne olisivat JSONissa skalaareja"
    (doseq [arvo ["1" "false" "true" "0"]]
      (is (= [[:vaara-tyyppi "/puu/0/asetukset/vali"]]
            (koodit (pino-asetuksilla (str "{\"vali\":" arvo "}")))))))
  (testing "data-cy ei hyväksy numeroa eikä totuusarvoa"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/data-cy"]]
          (koodit (pino-asetuksilla "{\"data-cy\":0}"))))
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/data-cy"]]
          (koodit (pino-asetuksilla "{\"data-cy\":false}"))))))

(deftest null-hylataan-arvona-mutta-puuttuva-asetus-sallitaan
  (testing "null on annettu arvo, joka ei ole merkkijono"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/vali"]]
          (koodit (pino-asetuksilla "{\"vali\":null}")))))
  (testing "puuttuva valinnainen asetus on kelvollinen"
    (is (empty? (:virheet (ds/tarkista (pino-asetuksilla "{}")))))
    (is (empty? (:virheet (ds/tarkista (pino-asetuksilla "{\"data-cy\":\"ok\"}")))))))

(deftest sanastoarvo-ja-vapaa-mitta-tulevat-yhteisesta-validoinnista
  (testing "tuntematon sanastoarvo"
    (is (= [[:tuntematon-arvo "/puu/0/asetukset/vali"]]
          (koodit (pino-asetuksilla "{\"vali\":\"vapaa\"}")))))
  (testing "vapaa mitta saa oman koodinsa"
    (is (= [[:vapaa-mitta "/puu/0/asetukset/vali"]]
          (koodit (pino-asetuksilla "{\"vali\":\"12px\"}")))))
  (testing "tyhjä sanastoarvo ei ole sallittu"
    (is (= [[:tuntematon-arvo "/puu/0/asetukset/vali"]]
          (koodit (pino-asetuksilla "{\"vali\":\"\"}"))))))

;; Synteettinen katalogi: lisää pinolle numero-, totuusarvo- ja ehdollisesti pakollisia asetuksia.
;; Rekisteri ei vielä kuvaa niitä, joten simulaattorin sääntövirheet (tuntematon asetus rekisterissä)
;; suodatetaan pois; näissä testeissä todistetaan design-validaattorin sopimus.

(defn- katalogi-lisaasetuksilla [komponentti-id lisat]
  (let [k (ds/katalogi)]
    (update-in k ["komponentit" (indeksi k komponentti-id) "asetukset"] merge lisat)))

(def ^:private synteettinen
  (katalogi-lisaasetuksilla
    "pino"
    {"lukumaara" {"tyyppi" "numero"}
     "nakyvissa" {"tyyppi" "totuusarvo"}
     "nullable-luku" {"tyyppi" "numero" "nullable" true}
     "vaadittu-luku" {"tyyppi" "numero" "pakollinen" true}
     "otsikko" {"tyyppi" "merkkijono" "pakollinenKun" "nakyvissa"}}))

(defn- design-koodit [katalogi teksti]
  (->> (:virheet (ds/tarkista katalogi teksti))
    (remove #(= :simulaattori-saanto (:koodi %)))
    (mapv (juxt :koodi :polku))))

(defn- synteettiset [asetukset-json]
  (design-koodit synteettinen (pino-asetuksilla asetukset-json)))

(deftest numero-ja-totuusarvo-hyvaksytaan-synteettisessa-katalogissa
  (testing "false, 0 ja nullable null ovat sallittuja arvoja"
    (is (empty? (synteettiset "{\"lukumaara\":0,\"nakyvissa\":false,\"nullable-luku\":null,\"vaadittu-luku\":0}")))
    (is (empty? (synteettiset "{\"lukumaara\":3.5,\"nakyvissa\":true,\"nullable-luku\":2,\"vaadittu-luku\":1,\"otsikko\":\"O\"}"))))
  (testing "puuttuva valinnainen numero- ja totuusarvoasetus on kelvollinen"
    (is (empty? (synteettiset "{\"vaadittu-luku\":1}")))))

(deftest vaara-tyyppi-hylataan-numero-ja-totuusarvoasetuksissa
  (doseq [arvo ["\"3\"" "\"true\"" "null" "true" "[1]" "{}"]]
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/lukumaara"]]
          (synteettiset (str "{\"vaadittu-luku\":1,\"lukumaara\":" arvo "}")))
      (str "lukumaara " arvo)))
  (doseq [arvo ["1" "0" "\"true\"" "null" "[]"]]
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/nakyvissa"]]
          (synteettiset (str "{\"vaadittu-luku\":1,\"nakyvissa\":" arvo "}")))
      (str "nakyvissa " arvo))))

(deftest nullable-hyvaksyy-nullin-mutta-ei-muuta-vaaraa-tyyppia
  (is (= [[:vaara-tyyppi "/puu/0/asetukset/nullable-luku"]]
        (synteettiset "{\"vaadittu-luku\":1,\"nullable-luku\":\"x\"}"))))

(deftest pakollinen-numero-puuttuu-ja-nolla-kelpaa
  (is (= [[:puuttuu "/puu/0/asetukset/vaadittu-luku"]]
        (synteettiset "{}")))
  (is (= [[:puuttuu "/puu/0/asetukset/vaadittu-luku"]]
        (design-koodit synteettinen (dokumentti "[{\"komponentti\":\"pino\"}]"))))
  (is (empty? (synteettiset "{\"vaadittu-luku\":0}"))))

(deftest ehdollinen-pakollisuus-seuraa-totuusarvoa-design-validaattorin-kautta
  (testing "ehto tosi vaatii otsikon"
    (is (= [[:puuttuu "/puu/0/asetukset/otsikko"]]
          (synteettiset "{\"vaadittu-luku\":1,\"nakyvissa\":true}"))))
  (testing "ehto epätosi ei vaadi otsikkoa"
    (is (empty? (synteettiset "{\"vaadittu-luku\":1,\"nakyvissa\":false}"))))
  (testing "ehto tosi ja otsikko annettu"
    (is (empty? (synteettiset "{\"vaadittu-luku\":1,\"nakyvissa\":true,\"otsikko\":\"O\"}"))))
  (testing "annettu mutta väärän tyyppinen otsikko ei tuota puuttuu-virhettä"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/otsikko"]]
          (synteettiset "{\"vaadittu-luku\":1,\"nakyvissa\":true,\"otsikko\":null}")))))

(deftest numero-ja-totuusarvo-sasailyvat-json-edn-kierrossa
  (let [puu [{"komponentti" "pino"
              "asetukset" {"lukumaara" 0 "nakyvissa" false "vaadittu-luku" 2}}]
        edn (ds/json->edn synteettinen puu)]
    (is (= [{:komponentti :pino
             :asetukset {:lukumaara 0 :nakyvissa false :vaadittu-luku 2}}]
          edn))
    (is (= puu (ds/edn->json edn)))))

(deftest pino-laatikko-fixturet-ennallaan-laajennetussa-katalogissa
  (testing "lisätyt valinnaiset numero- ja totuusarvoasetukset eivät muuta vanhojen fixturejen tulosta"
    (let [laajennettu (katalogi-lisaasetuksilla
                        "pino"
                        {"lukumaara" {"tyyppi" "numero"}
                         "nakyvissa" {"tyyppi" "totuusarvo"}
                         "nullable-luku" {"tyyppi" "numero" "nullable" true}})]
      (doseq [teksti [fixture-a fixture-b]]
        (is (= (ds/tarkista teksti) (ds/tarkista laajennettu teksti)))))))

;; Sisäkkäinen puu design-katalogin todellisilla komponenteilla (pino, laatikko). Design-tuki
;; slot- ja gridkomponenteille puuttuu, joten nämä testit kattavat rekursion ja polut, eivät
;; slot-rajoja.
(deftest sisakkainen-puu-saa-EDN-rakenteen-jarjestyksessa
  (let [teksti (dokumentti "[{\"komponentti\":\"pino\",\"lapset\":[{\"komponentti\":\"laatikko\",\"asetukset\":{\"sisennys\":\"pieni\",\"data-cy\":\"ensimmainen\"},\"lapset\":[]},{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":\"suuri\"},\"lapset\":[{\"komponentti\":\"laatikko\",\"lapset\":[]}]}]}]")
        {:keys [virheet puu]} (ds/tarkista teksti)]
    (is (empty? virheet))
    (is (= [{:komponentti :pino
             :lapset [{:komponentti :laatikko
                       :asetukset {:sisennys :pieni :data-cy "ensimmainen"}
                       :lapset []}
                      {:komponentti :pino
                       :asetukset {:vali :suuri}
                       :lapset [{:komponentti :laatikko :lapset []}]}]}]
          puu))
    (is (= (:json (ds/tarkista teksti)) (ds/edn->json puu)))))

(deftest sisakkaisen-virheen-polku-syvalla-tasolla
  (is (= [[:tuntematon-arvo "/puu/0/lapset/0/lapset/0/asetukset/sisennys"]]
        (koodit (dokumentti "[{\"komponentti\":\"pino\",\"lapset\":[{\"komponentti\":\"pino\",\"lapset\":[{\"komponentti\":\"laatikko\",\"asetukset\":{\"sisennys\":\"x\"}}]}]}]")))))

(deftest ei-design-tukea-oleva-komponentti-syvalla-saa-polun
  ;; Design-katalogi sisältää vain design-tuetut komponentit (pino, laatikko), joten muut hylätään
  ;; tunnistamattomina jo komponenttikentässä.
  (is (= [[:tuntematon-komponentti "/puu/0/lapset/0/lapset/0/komponentti"]]
        (koodit (dokumentti "[{\"komponentti\":\"pino\",\"lapset\":[{\"komponentti\":\"pino\",\"lapset\":[{\"komponentti\":\"suodatin\"}]}]}]")))))

(deftest tuntematon-kentta-ja-vaara-lapset-syvalla-saavat-polun
  (is (= [[:tuntematon-kentta "/puu/0/lapset/0/lapset/0/ylimaarainen"]]
        (koodit (dokumentti "[{\"komponentti\":\"pino\",\"lapset\":[{\"komponentti\":\"pino\",\"lapset\":[{\"komponentti\":\"laatikko\",\"ylimaarainen\":1}]}]}]"))))
  (is (= [[:vaara-tyyppi "/puu/0/lapset/0/lapset"]]
        (koodit (dokumentti "[{\"komponentti\":\"pino\",\"lapset\":[{\"komponentti\":\"pino\",\"lapset\":{}}]}]")))))

(deftest lapset-ei-kelpaa-asetuksena-eika-grid-rivit-design-polussa
  (testing "lapsia ei voi antaa asetuksena"
    (is (= [[:tuntematon-asetus "/puu/0/asetukset/lapset"]]
          (koodit (dokumentti "[{\"komponentti\":\"pino\",\"asetukset\":{\"lapset\":[{\"komponentti\":\"laatikko\"}]}}]")))))
  (testing "perusgrid ilman sarakkeita hylätään puuttuvana asetuksena, rivejä ei tarkisteta ennen sarakkeita"
    (is (= [[:puuttuu "/puu/0/lapset/0/asetukset/sarakkeet"]]
          (koodit (dokumentti "[{\"komponentti\":\"pino\",\"lapset\":[{\"komponentti\":\"perusgrid\",\"asetukset\":{\"rivit\":[{\"id\":1}]}}]}]"))))))

(deftest sisakkainen-data-cy-suojattu-syvalla-tasolla
  (is (= [[:virheellinen-data-cy "/puu/0/lapset/0/lapset/0/asetukset/data-cy"]]
        (koodit (dokumentti "[{\"komponentti\":\"pino\",\"lapset\":[{\"komponentti\":\"pino\",\"lapset\":[{\"komponentti\":\"laatikko\",\"asetukset\":{\"data-cy\":\"<script>\"}}]}]}]")))))

;; ---------------------------------------------------------------------------
;; Task 04: layout, sisältö ja lomake design-polussa (oikea katalogi, ei synteettistä)

(def ^:private layout-sisalto-lomake-json
  (dokumentti
    (str "["
      "{\"komponentti\":\"vaaka\",\"asetukset\":{\"vali\":\"pieni\",\"rivita?\":false,\"data-cy\":\"layout\"},"
      "\"lapset\":[{\"komponentti\":\"tekstirooli\","
      "\"asetukset\":{\"teksti\":\"Otsikko\",\"tyyli\":\"alaotsikko\",\"vari\":\"toissijainen\"},\"lapset\":[]}]},"
      "{\"komponentti\":\"lomake\",\"asetukset\":{\"data-cy\":\"haku-lomake\"},"
      "\"lapset\":[{\"komponentti\":\"tekstirooli\","
      "\"asetukset\":{\"teksti\":\"Nimi\",\"vari\":\"perus\"},\"lapset\":[]}]}"
      "]")))

(deftest layout-sisalto-ja-lomake-kulkevat-JSON-EDN-polun-ilman-virheita
  (let [{:keys [virheet puu]} (ds/tarkista layout-sisalto-lomake-json)]
    (is (empty? virheet))
    (is (= [{:komponentti :vaaka
             :asetukset {:vali :pieni :rivita? false :data-cy "layout"}
             :lapset [{:komponentti :tekstirooli
                       :asetukset {:teksti "Otsikko" :tyyli :alaotsikko :vari :toissijainen}
                       :lapset []}]}
            {:komponentti :lomake
             :asetukset {:data-cy "haku-lomake"}
             :lapset [{:komponentti :tekstirooli
                       :asetukset {:teksti "Nimi" :vari :perus}
                       :lapset []}]}]
          puu))))

(deftest rivita-vaara-tyyppi-ja-tuntematon-sanasto-arvo-hylataan
  (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivita?"]]
        (koodit (dokumentti "[{\"komponentti\":\"vaaka\",\"asetukset\":{\"rivita?\":\"false\"},\"lapset\":[]}]"))))
  (is (= [[:tuntematon-arvo "/puu/0/asetukset/tyyli"]]
        (koodit (dokumentti "[{\"komponentti\":\"tekstirooli\",\"asetukset\":{\"teksti\":\"x\",\"tyyli\":\"iso\"},\"lapset\":[]}]")))))

(deftest tekstirooli-vaatii-tekstin
  (is (= [[:puuttuu "/puu/0/asetukset/teksti"]]
        (koodit (dokumentti "[{\"komponentti\":\"tekstirooli\",\"asetukset\":{\"vari\":\"virhe\"},\"lapset\":[]}]")))))

(deftest lomake-ei-ota-JSONissa-funktiota-tai-id-asetusta
  (is (= [[:tuntematon-asetus "/puu/0/asetukset/submit-fn"]]
        (koodit (dokumentti "[{\"komponentti\":\"lomake\",\"asetukset\":{\"data-cy\":\"a\",\"submit-fn\":\"x\"},\"lapset\":[]}]"))))
  (is (= [[:tuntematon-asetus "/puu/0/asetukset/id"]]
        (koodit (dokumentti "[{\"komponentti\":\"lomake\",\"asetukset\":{\"id\":\"a\",\"data-cy\":\"a\"},\"lapset\":[]}]")))))

(deftest tekstirooli-ei-ota-asetusta-joka-ei-ole-design-markerissa
  (is (= [[:tuntematon-asetus "/puu/0/asetukset/elementti"]]
        (koodit (dokumentti "[{\"komponentti\":\"tekstirooli\",\"asetukset\":{\"teksti\":\"x\",\"elementti\":\"rivi\"},\"lapset\":[]}]")))))

(deftest lomake-ei-kelpaa-lomakkeen-lapsena
  (is (= [[:vanhempi-ei-sallittu "/puu/0/lapset/0/komponentti"]]
        (koodit (dokumentti "[{\"komponentti\":\"lomake\",\"asetukset\":{\"data-cy\":\"a\"},\"lapset\":[{\"komponentti\":\"lomake\",\"asetukset\":{\"data-cy\":\"b\"},\"lapset\":[]}]}]")))))

;; Task 04: laajennetut turvalliset komponentit (sailio, ruudukko, suodatinrivi, toimintoryhma, nappi)

(def ^:private sailio-ruudukko-nappi-json
  (dokumentti
    (str "[{\"komponentti\":\"sailio\",\"asetukset\":{\"leveys\":\"keski\",\"keskita?\":true},"
      "\"lapset\":[{\"komponentti\":\"ruudukko\",\"asetukset\":{\"vali\":\"pieni\"},"
      "\"lapset\":[{\"komponentti\":\"toimintoryhma\",\"asetukset\":{\"data-cy\":\"toiminnot\"},"
      "\"lapset\":[{\"komponentti\":\"nappi\",\"asetukset\":{\"teksti\":\"Tallenna\",\"variantti\":\"ensisijainen\","
      "\"disabled\":false},\"lapset\":[]}]}]}]}]")))

(deftest sailio-ruudukko-nappi-kulkevat-JSON-EDN-polun-ilman-virheita
  (let [{:keys [virheet puu]} (ds/tarkista sailio-ruudukko-nappi-json)]
    (is (empty? virheet))
    (is (= [{:komponentti :sailio
             :asetukset {:leveys :keski :keskita? true}
             :lapset [{:komponentti :ruudukko
                       :asetukset {:vali :pieni}
                       :lapset [{:komponentti :toimintoryhma
                                 :asetukset {:data-cy "toiminnot"}
                                 :lapset [{:komponentti :nappi
                                           :asetukset {:teksti "Tallenna" :variantti :ensisijainen :disabled false}
                                           :lapset []}]}]}]}]
          puu))))

(deftest nappi-ei-ota-JSONissa-toimintoa-eika-sailio-vaaralla-vanhemmalla
  (is (= [[:tuntematon-asetus "/puu/0/lapset/0/asetukset/toiminto"]]
        (koodit (dokumentti "[{\"komponentti\":\"sailio\",\"asetukset\":{},\"lapset\":[{\"komponentti\":\"nappi\",\"asetukset\":{\"teksti\":\"x\",\"toiminto\":\"y\"},\"lapset\":[]}]}]"))))
  (is (= [[:vanhempi-ei-sallittu "/puu/0/lapset/0/komponentti"]]
        (koodit (dokumentti "[{\"komponentti\":\"vaaka\",\"asetukset\":{},\"lapset\":[{\"komponentti\":\"sailio\",\"asetukset\":{},\"lapset\":[]}]}]")))))

;; Task 05: sanastojen export käyttösidonnoista ja tokenisidonnan raportti

(def ^:private testi-sanastot
  {:x {:arvot #{:a :b :c} :jarjestys [:a :b :c] :oletus nil :sidonnat {:a :t-a :b :puuttuva}}
   :y {:arvot #{:k :l} :oletus :k}
   :z {:arvot #{:k} :oletus :k :sidonnat {:k :t-a}}})

(def ^:private testi-tokenit
  {:t-a {:tyyppi :vari :viittaus :harmaa-25}})

(deftest sanastojen-kuvaus-sietaa-nil-oletuksen-ja-raportoi-sidonnat
  (let [kuvaus (ds/sanastojen-kuvaus testi-sanastot testi-tokenit [:x :y :z])]
    (testing "nil-oletus viedään nullina eikä kaadu"
      (is (contains? (get kuvaus "x") "oletus"))
      (is (nil? (get-in kuvaus ["x" "oletus"]))))
    (testing "järjestys ja kanoniset sidonnat säilyvät"
      (is (= ["a" "b" "c"] (get-in kuvaus ["x" "arvot"])))
      (is (= {"a" "t-a" "b" "puuttuva"} (get-in kuvaus ["x" "sidonnat"]))))
    (testing "arvo ilman sidontaa on raportissa"
      (is (= ["c"] (get-in kuvaus ["x" "sidonnatPuuttuvat"]))))
    (testing "sidonta tuntemattomaan tokeniin on nimettynä rajana"
      (is (= ["puuttuva"] (get-in kuvaus ["x" "tuntemattomatTokenit"]))))
    (testing "sidonnaton sanasto raportoi kaikki arvot puuttuviksi"
      (is (= ["k" "l"] (get-in kuvaus ["y" "sidonnatPuuttuvat"]))))
    (testing "täysin sidotussa sanastossa raportti on tyhjä"
      (is (= [] (get-in kuvaus ["z" "sidonnatPuuttuvat"])))
      (is (= [] (get-in kuvaus ["z" "tuntemattomatTokenit"]))))))

(deftest katalogin-sanastot-kertovat-puuttuvat-tokenisidonnat
  (let [savy (get-in (ds/katalogi) ["sanastot" "savy"])]
    (is (= ["ei" "info" "onnistui" "varoitus" "virhe"] (get savy "sidonnatPuuttuvat")
          ) "savy-sävyt ilman tokenisidontaa näkyvät nimettyinä")
    (is (= [] (get savy "tuntemattomatTokenit")))))

(deftest sanastojen-kayttosidonnat-kattaa-sisakkaiset-avaimet
  (let [komponentit [{:id :x
                      :sanastot {:a :s1}
                      :asetukset {:lista {:tyyppi :vektori
                                          :alkio {:tyyppi :map
                                                  :avaimet {:v {:tyyppi :keyword :sanasto :s2}
                                                            :w {:tyyppi :merkkijono}}}}}}
                     {:id :y
                      :sanastot {}
                      :asetukset {:kartta {:tyyppi :map
                                           :avaimet {:n {:tyyppi :keyword :sanasto :s3}}}}}]]
    (is (= #{:s1 :s2 :s3} (ds/sanastojen-kayttosidonnat komponentit))
      "sekä :sanastot-kartan että sisäkkäisten :avaimet- ja :alkio-kuvausten sanastot viedään")))

(deftest katalogin-sanastot-sisaltavat-koko-rekisterin-kayttosidonnat
  (let [sanastot (get (ds/katalogi) "sanastot")
        kaytossa (ds/sanastojen-kayttosidonnat rekisteri/komponentit)]
    (testing "kaikki rekisterin käyttämät sanastot ovat katalogissa, myös ei-design-komponenttien"
      (is (= (set (map name kaytossa)) (set (keys sanastot)))))
    (testing "sisäkkäisesti käytetyt sanastot ovat mukana"
      (is (contains? sanastot "merkki-muoto"))
      (is (contains? sanastot "ikoni")))
    (testing "omistaja viedään jokaiselle sanastolle"
      (is (= "jaettu" (get-in sanastot ["vali" "omistaja"])))
      (is (= "merkki" (get-in sanastot ["merkki-muoto" "omistaja"]))))
    (testing "nil-oletus viedään nullina eikä kadota avainta"
      (is (contains? (get sanastot "ikoni") "oletus"))
      (is (nil? (get-in sanastot ["ikoni" "oletus"]))))
    (testing "vanha snapshot: vali-sanasto säilyy ennallaan"
      (is (= ["minimi" "pieni" "keski" "suuri"] (get-in sanastot ["vali" "arvot"])))
      (is (= "keski" (get-in sanastot ["vali" "oletus"])))
      (is (= {"minimi" "vali-minimi" "pieni" "vali-pieni" "keski" "vali-keski" "suuri" "vali-suuri"}
            (get-in sanastot ["vali" "sidonnat"]))))
    (testing "ilman sidontaa olevat arvot raportoituvat"
      (is (= ["ei" "info" "onnistui" "varoitus" "virhe"] (get-in sanastot ["savy" "sidonnatPuuttuvat"]))))
    (testing "kaikki rekisterin sanastot ovat tunnettuja"
      (doseq [id kaytossa]
        (is (contains? sanasto/sanastot id) (str "tuntematon sanasto " id))))))

;; ---------------------------------------------------------------------------
;; Tietolista: rekisterin :alkio/:avaimet -kuvaus JSON -> tarkista -> EDN -> simulaattori

(deftest tietolista-rivit-kulkevat-JSON-EDN-simulaattori-polun
  (let [tulos (ds/tarkista (dokumentti "[{\"komponentti\":\"tietolista\",\"asetukset\":{\"rivit\":[{\"otsikko\":\"Otsikko 1\",\"arvo\":\"Arvo 1\",\"sisennys\":\"pieni\",\"korostettu?\":true}]}}]"))]
    (is (= [] (:virheet tulos)))
    (is (= [{:komponentti :tietolista
             :asetukset {:rivit [{:otsikko "Otsikko 1" :arvo "Arvo 1" :sisennys :pieni :korostettu? true}]}}]
          (:puu tulos)))
    (is (= [] (simulaattori/koneelliset-virheet (:puu tulos))))))

(deftest tietolista-virheellinen-sisainen-alkio-saa-polun
  (testing "puuttuva pakollinen kenttä"
    (is (= [[:puuttuu "/puu/0/asetukset/rivit/0/otsikko"]]
          (koodit (dokumentti "[{\"komponentti\":\"tietolista\",\"asetukset\":{\"rivit\":[{\"arvo\":\"Arvo 1\"}]}}]")))))
  (testing "tuntematon sisennys-arvo"
    (is (= [[:tuntematon-arvo "/puu/0/asetukset/rivit/0/sisennys"]]
          (koodit (dokumentti "[{\"komponentti\":\"tietolista\",\"asetukset\":{\"rivit\":[{\"otsikko\":\"a\",\"arvo\":\"b\",\"sisennys\":\"vaara\"}]}}]")))))
  (testing "toinen rivi puuttuu arvo"
    (is (= [[:puuttuu "/puu/0/asetukset/rivit/1/arvo"]]
          (koodit (dokumentti "[{\"komponentti\":\"tietolista\",\"asetukset\":{\"rivit\":[{\"otsikko\":\"a\",\"arvo\":\"b\"},{\"otsikko\":\"c\"}]}}]")))))
  (testing "otsikko ei ole JSONissa olio (hiccup ei ole sallittu)"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit/0/otsikko"]]
          (koodit (dokumentti "[{\"komponentti\":\"tietolista\",\"asetukset\":{\"rivit\":[{\"otsikko\":{\"x\":1},\"arvo\":\"b\"}]}}]")))))
  (testing "tuntematon rivikohtainen avain"
    (is (= [[:tuntematon-asetus "/puu/0/asetukset/rivit/0/x"]]
          (koodit (dokumentti "[{\"komponentti\":\"tietolista\",\"asetukset\":{\"rivit\":[{\"otsikko\":\"a\",\"arvo\":\"b\",\"x\":1}]}}]")))))
  (testing "boolean-kenttä ei hyväksy merkkijonoa"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit/0/korostettu?"]]
          (koodit (dokumentti "[{\"komponentti\":\"tietolista\",\"asetukset\":{\"rivit\":[{\"otsikko\":\"a\",\"arvo\":\"b\",\"korostettu?\":\"kylla\"}]}}]"))))))

(deftest tietolista-nullit-ja-suojatut-arvot-hylataan-polulla
  (testing "null sisäkkäisessä kentässä hylätään yhdellä virheellä"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit/0/otsikko"]]
          (koodit (dokumentti "[{\"komponentti\":\"tietolista\",\"asetukset\":{\"rivit\":[{\"otsikko\":null,\"arvo\":\"b\"}]}}]"))))
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit/0/sisennys"]]
          (koodit (dokumentti "[{\"komponentti\":\"tietolista\",\"asetukset\":{\"rivit\":[{\"otsikko\":\"a\",\"arvo\":\"b\",\"sisennys\":null}]}}]")))))
  (testing "arvo ei voi olla olio (muu-tyyppi rajataan JSON-merkkijonoksi)"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit/0/arvo"]]
          (koodit (dokumentti "[{\"komponentti\":\"tietolista\",\"asetukset\":{\"rivit\":[{\"otsikko\":\"a\",\"arvo\":{\"x\":1}}]}}]")))))
  (testing "rivit pitää olla taulukko"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit"]]
          (koodit (dokumentti "[{\"komponentti\":\"tietolista\",\"asetukset\":{\"rivit\":\"x\"}}]"))))))

(deftest tietolista-json-edn-json-kierros-sailyy
  (let [json "[{\"komponentti\":\"tietolista\",\"asetukset\":{\"rivit\":[{\"otsikko\":\"Otsikko 1\",\"arvo\":\"Arvo 1\",\"sisennys\":\"pieni\",\"korostettu?\":true},{\"otsikko\":\"Otsikko 2\",\"arvo\":\"Arvo 2\"}]}}]"
        tulos (ds/tarkista (dokumentti json))]
    (is (= [] (:virheet tulos)))
    (is (= [{:komponentti :tietolista
             :asetukset {:rivit [{:otsikko "Otsikko 1" :arvo "Arvo 1" :sisennys :pieni :korostettu? true}
                                 {:otsikko "Otsikko 2" :arvo "Arvo 2"}]}}]
          (:puu tulos)))
    (is (= [] (simulaattori/koneelliset-virheet (:puu tulos))))
    (is (= (:puu tulos) (ds/json->edn (ds/edn->json (:puu tulos)))))))

(deftest tietolista-nil-arvo-jattaa-rivin-pois
  (let [tulos (ds/tarkista (dokumentti "[{\"komponentti\":\"tietolista\",\"asetukset\":{\"rivit\":[{\"otsikko\":\"Otsikko 1\",\"arvo\":null},{\"otsikko\":\"Otsikko 2\",\"arvo\":\"Arvo 2\"}]}}]"))]
    (is (= [] (:virheet tulos)) "rekisterin mukaan nil-arvoinen rivi on sallittu ja jätetään pois")
    (is (= [] (simulaattori/koneelliset-virheet (:puu tulos))))
    (is (contains? (get-in (:puu tulos) [0 :asetukset :rivit 0]) :arvo))
    (is (nil? (get-in (:puu tulos) [0 :asetukset :rivit 0 :arvo])))))

(def ^:private muokkausgrid-json
  (str "[{\"komponentti\":\"pino\",\"lapset\":[{\"komponentti\":\"muokkausgrid\","
    "\"asetukset\":{\"otsikko\":\"Arvot\","
    "\"sarakkeet\":[{\"nimi\":\"hoitokausi\",\"otsikko\":\"Hoitokausi\",\"tyyppi\":\"numero\",\"muokattava?\":false},"
    "{\"nimi\":\"selite\",\"otsikko\":\"Selite\",\"tyyppi\":\"string\"}],"
    "\"rivit\":[{\"id\":1,\"hoitokausi\":2023,\"selite\":\"Arvo 1\"}]}}]}]"))

(deftest muokkausgrid-rivit-kulkevat-JSON-EDN-simulaattori-polun
  (let [tulos (ds/tarkista (dokumentti muokkausgrid-json))]
    (is (= [] (:virheet tulos)))
    (is (= [{:komponentti :pino
             :lapset [{:komponentti :muokkausgrid
                       :asetukset {:otsikko "Arvot"
                                   :sarakkeet [{:nimi :hoitokausi :otsikko "Hoitokausi" :tyyppi :numero :muokattava? false}
                                               {:nimi :selite :otsikko "Selite" :tyyppi :string}]
                                   :rivit [{:id 1 :hoitokausi 2023 :selite "Arvo 1"}]}
                       }]}]
          (:puu tulos)))
    (is (= [] (simulaattori/koneelliset-virheet (:puu tulos))))))

(deftest muokkausgrid-virheelliset-rivit-saavat-polun
  (testing "tuntematon sarakeavain riviltä"
    (is (= [[:tuntematon-arvo "/puu/0/lapset/0/asetukset/rivit/0/muu"]]
          (koodit (dokumentti (str/replace muokkausgrid-json "\"selite\":\"Arvo 1\"}" "\"muu\":\"x\"}"))))))
  (testing "numerosarakkeeseen merkkijono"
    (is (= [[:vaara-tyyppi "/puu/0/lapset/0/asetukset/rivit/0/hoitokausi"]]
          (koodit (dokumentti (str/replace muokkausgrid-json "\"hoitokausi\":2023" "\"hoitokausi\":\"2023\"")))))))

(def ^:private tabs-json
  (str "[{\"komponentti\":\"tabs\",\"asetukset\":{\"valilehdet\":["
    "{\"otsikko\":\"Otsikko 1\",\"teksti\":\"Arvo 1\"},"
    "{\"otsikko\":\"Otsikko 2\",\"teksti\":\"Arvo 2\"}]}}]"))

(deftest tabs-valilehdet-kulkevat-JSON-EDN-simulaattori-polun
  (let [tulos (ds/tarkista (dokumentti tabs-json))]
    (is (= [] (:virheet tulos)))
    (is (= [{:komponentti :tabs
             :asetukset {:valilehdet [{:otsikko "Otsikko 1" :teksti "Arvo 1"}
                                      {:otsikko "Otsikko 2" :teksti "Arvo 2"}]}}]
          (:puu tulos)))
    (is (= [] (simulaattori/koneelliset-virheet (:puu tulos))))
    (is (= (:puu tulos) (ds/json->edn (ds/edn->json (:puu tulos)))))))

(deftest tabs-virheelliset-valilehdet-saavat-polun
  (testing "puuttuva teksti"
    (is (= [[:puuttuu "/puu/0/asetukset/valilehdet/0/teksti"]]
          (koodit (dokumentti "[{\"komponentti\":\"tabs\",\"asetukset\":{\"valilehdet\":[{\"otsikko\":\"Otsikko 1\"}]}}]")))))
  (testing "tuntematon välilehden avain"
    (is (= [[:tuntematon-asetus "/puu/0/asetukset/valilehdet/1/x"]]
          (koodit (dokumentti (str/replace tabs-json "\"teksti\":\"Arvo 2\"" "\"teksti\":\"Arvo 2\",\"x\":1"))))))
  (testing "hiccup-otsikko ei ole sallittu JSONissa"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/valilehdet/0/otsikko"]]
          (koodit (dokumentti "[{\"komponentti\":\"tabs\",\"asetukset\":{\"valilehdet\":[{\"otsikko\":[\"p\",\"x\"],\"teksti\":\"Arvo 1\"}]}}]")))))
  (testing "funktiomainen on-change ei ole sallittu"
    (is (= [[:tuntematon-asetus "/puu/0/asetukset/on-change"]]
          (koodit (dokumentti "[{\"komponentti\":\"tabs\",\"asetukset\":{\"on-change\":\"x\",\"valilehdet\":[]}}]"))))))

(def ^:private perusgrid-json
  (str "[{\"komponentti\":\"perusgrid\",\"asetukset\":{\"otsikko\":\"Maarat\","
    "\"sarakkeet\":[{\"nimi\":\"nimi\",\"otsikko\":\"Nimi\",\"leveys\":2},"
    "{\"nimi\":\"maara\",\"otsikko\":\"Maara\",\"leveys\":1,\"tyyppi\":\"numero\"}],"
    "\"rivit\":[{\"id\":1,\"nimi\":\"Arvo 1\",\"maara\":10}]}}]"))

(deftest perusgrid-rivit-kulkevat-JSON-EDN-simulaattori-polun
  (let [tulos (ds/tarkista (dokumentti perusgrid-json))]
    (is (= [] (:virheet tulos)))
    (is (= [{:komponentti :perusgrid
             :asetukset {:otsikko "Maarat"
                         :sarakkeet [{:nimi :nimi :otsikko "Nimi" :leveys 2}
                                     {:nimi :maara :otsikko "Maara" :leveys 1 :tyyppi :numero}]
                         :rivit [{:id 1 :nimi "Arvo 1" :maara 10}]}}]
          (:puu tulos)))
    (is (= [] (simulaattori/koneelliset-virheet (:puu tulos))))
    (is (= (:puu tulos) (ds/json->edn (ds/edn->json (:puu tulos)))))))

(deftest perusgrid-virheelliset-rivit-saavat-polun
  (testing "numerosarakkeeseen merkkijono"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit/0/maara"]]
          (koodit (dokumentti (str/replace perusgrid-json "\"maara\":10" "\"maara\":\"10\"")))))
    )
  (testing "sarakkeeseen ilman tyyppiä vain merkkijono"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit/0/nimi"]]
          (koodit (dokumentti (str/replace perusgrid-json "\"nimi\":\"Arvo 1\"" "\"nimi\":5")))))
    )
  (testing "tuntematon sarakeavain"
    (is (= [[:tuntematon-arvo "/puu/0/asetukset/rivit/0/x"]]
          (koodit (dokumentti (str/replace perusgrid-json "\"maara\":10" "\"maara\":10,\"x\":1"))))))
  (testing "rivityyppi ei ole EDN-sopimuksessa datarivi"
    (is (some #{[:tuntematon-arvo "/puu/0/asetukset/rivit/0/rivityyppi"]}
          (koodit (dokumentti (str/replace perusgrid-json "{\"id\":1," "{\"rivityyppi\":\"otsikko\",\"id\":1,"))))))
  (testing "vetolaatikko on funktio- tai muu-tyyppinen eikä sisälly sopimukseen"
    (is (= [[:tuntematon-asetus "/puu/0/asetukset/vetolaatikko"]]
          (koodit (dokumentti (str/replace perusgrid-json "\"otsikko\":\"Maarat\"" "\"otsikko\":\"Maarat\",\"vetolaatikko\":\"rivin-tiedot\"")))))))

(deftest design-kattavuus-on-rekisterista-kaksisuuntainen
  (let [k (ds/katalogi)]
    (testing "katalogin designTuki vastaa rekisterin :design-sopimus-merkintää kaikissa komponenteissa"
      (doseq [komponentti rekisteri/komponentit]
        (is (= (boolean (:design-sopimus komponentti))
              (get (nth (get k "komponentit") (indeksi k (name (:id komponentti)))) "designTuki")))))
    (testing "design-tuettu asetus on olemassa rekisterissä eikä ole koskaan serialisoitumaton tyyppi"
      (doseq [komponentti (filter :design-sopimus rekisteri/komponentit)
              :let [design (get-in komponentti [:design-sopimus :asetukset])
                    poissuljetut (set (map first (ds/poissuljetut-asetukset komponentti)))]]
        (is (every? #(contains? (:asetukset komponentti) %) (keys design)))
        (is (empty? (set/intersection poissuljetut (set (keys design))))
          (str (:id komponentti) " sisältää design-tuetun ja poissuljetun asetuksen"))))
    (testing "poissuljetut asetukset ovat aina perusteltuja rekisterin tyypin perusteella"
      (doseq [komponentti rekisteri/komponentit
              [avain syy] (ds/poissuljetut-asetukset komponentti)]
        (is (not (str/blank? syy)) (str (:id komponentti) "/" avain))
        (is (contains? #{:funktio :hiccup :atomi :muu}
              (get-in komponentti [:asetukset avain :tyyppi])))))
    (testing "perusgrid: solu, muokattava? ja vetolaatikko ovat poissuljettuja, design-tuetut eivät"
      (let [grid (first (filter #(= :perusgrid (:id %)) rekisteri/komponentit))
            poissuljetut (set (map first (ds/poissuljetut-asetukset grid)))]
        (is (contains? poissuljetut :vetolaatikko))
        (is (not (contains? poissuljetut :sarakkeet)))
        (is (not (contains? poissuljetut :rivit)))))))

(deftest simulaattorin-esimerkit-sailyvat-formaatin-vaihdossa
  ;; Käytä samoja EDN-tiedostoja kuin simulaattori, jotta testi huomaa myös niihin lisätyt asetukset
  (doseq [id [:lomake-perus :asettelut :tilaviestit-ja-toiminnot]]
    (let [puu (:puu (esimerkkisivut/hae id))
          data {"formaattiversio" tokenit/formaattiversio "puu" (ds/edn->json puu)}
          tulos (ds/tarkista #?(:clj  (json/generate-string data)
                                :cljs (js/JSON.stringify (clj->js data))))]
      (is (seq puu) (name id))
      (is (= puu (:puu tulos)) (pr-str [id (:virheet tulos)])))))
