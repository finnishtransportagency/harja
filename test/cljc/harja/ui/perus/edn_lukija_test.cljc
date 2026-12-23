(ns harja.ui.perus.edn-lukija-test
  (:require #?(:clj [clojure.test :refer [deftest is testing]]
               :cljs [cljs.test :refer-macros [deftest is testing]])
            [harja.ui.perus.design-sopimus :as ds]
            [harja.ui.perus.esimerkkisivut :as esimerkkisivut]
            [harja.ui.perus.rekisteri :as rekisteri]))

(defn- koodit [teksti] (mapv (juxt :koodi :polku) (:virheet (ds/tarkista teksti))))

(deftest katalogi-on-tyypitettya-ednta
  (let [k (ds/katalogi)
        pino (first (filter #(= :pino (:id %)) (:komponentit k)))]
    (is (true? (:designTuki pino)))
    (is (contains? (:tuotantoAsetukset pino) :vali))
    (is (= :keski (get-in pino [:asetukset :vali :oletus])))
    (is (= :sanasto (get-in pino [:asetukset :vali :tyyppi])))
    (is (every? keyword? (:sallitutVanhemmat pino)))
    (is (vector? (:slotit pino)))
    (is (= k (:arvo (ds/lue-edn (pr-str k)))))))

(deftest edn-dokumentti-validoidaan-sellaisenaan
  (let [puu [{:komponentti :pino :asetukset {:vali :keski :data-cy "design-pino"}}]
        tulos (ds/tarkista (pr-str {:formaattiversio "1.0.0" :puu puu}))]
    (is (= [] (:virheet tulos)))
    (is (= puu (:puu tulos)))))

(deftest edn-syvyysskannaus-suojaa-lukijaa
  (testing "myös listojen hyvin syvä sisäkkäisyys pysäytetään ennen lukijaa"
    (is (= [[:liian-syva ""]]
           (koodit (str (apply str (repeat 10000 "("))
                     (apply str (repeat 10000 ")")))))))
  (testing "kommenttien ja merkkijonojen sulut eivät kasvata syvyyttä"
    (let [sulut (apply str (repeat 100 "["))]
      (is (not= :liian-syva (ffirst (koodit (str "; " sulut "\n{}")))))
      (is (not= :liian-syva (ffirst (koodit (pr-str sulut)))))
      (is (not= :liian-syva (ffirst (koodit (str "[" (apply str (repeat 100 "\\[ ")) "]")))))))
  (testing "poisheitettäväkin muoto luetaan, joten sen syvyys on rajattava"
    (is (= [[:liian-syva ""]]
           (koodit (str "#_" (apply str (repeat 100 "["))
                     (apply str (repeat 100 "]")) " {}"))))))

(deftest edn-lukijan-turvallisuus
  (testing "kielletyt arvot hylätään tarkan dokumenttipolun kanssa"
    (doseq [arvo ["#inst \"2020-01-01\"" "#uuid \"00000000-0000-0000-0000-000000000000\""
                  "#oma 1" "#=(+ 1 2)" "#{1}" "(1)" "foo" "\\a" "1/2" "1N" "1M"
                  "##Inf" "##-Inf" "##NaN" "#\"regex\"" ":nimi/avain"]]
      (is (= [[:kielletty-arvo "/puu/0/asetukset/vali"]]
             (koodit (str "{:formaattiversio \"1.0.0\" :puu [{:komponentti :pino :asetukset {:vali " arvo "}}]}")))
        arvo)))
  (testing "lukija ei saa ohittaa tokenin perässä olevia lukijamakroja"
    (doseq [teksti ["1#inst" "1@x" "1^x" "1'foo"]]
      (is (seq (:virheet (ds/lue-edn teksti))) teksti)))
  (testing "duplikaatin polku on sitä sisältävä map"
    (is (= [[:duplikaattiavain "/puu/0/asetukset"]]
           (koodit "{:formaattiversio \"1.0.0\" :puu [{:komponentti :pino :asetukset {:vali :keski :vali :pieni}}]}"))))
  (testing "samat avaimet eri escape-esityksillä ovat duplikaatteja"
    (is (= [[:duplikaattiavain "/puu/0/asetukset"]]
           (koodit "{:formaattiversio \"1.0.0\" :puu [{:komponentti :pino :asetukset {\"x\" 1 \"\\u0078\" 2}}]}"))))
  (testing "versio tarkistetaan ennen duplikaatteja"
    (is (= [[:tuntematon-formaattiversio "/formaattiversio"]]
           (koodit "{:formaattiversio \"9.0.0\" :puu [] :puu []}"))))
  (testing "syntaksi, ylimääräinen arvo ja vanha JSON"
    (is (= :syntaksi (ffirst (koodit "{:puu ["))))
    (is (= :syntaksi (ffirst (koodit "{:formaattiversio \"1.0.0\" :puu []} {}"))))
    (is (= :vaara-formaatti (ffirst (koodit "{\"formaattiversio\":\"1.0.0\",\"puu\":[]}"))))
    (is (= :vaara-formaatti (ffirst (koodit "{\"foo\":true}"))))
    (is (= :vaara-formaatti (ffirst (koodit "{\"foo\":true,\"formaattiversio\":\"1.0.0\",\"puu\":[]}"))))))

(deftest edn-lukija-rajat-ja-poisheitto
  (testing "sallitut tyypit ja poisheitto myös kokoelman lopussa"
    (is (= {:arvo {:a [nil true false 1 1.5 :arvo "teksti"]} :virheet []}
           (ds/lue-edn "{:a [nil true false 1 1.5 :arvo \"teksti\" #_ :pois]}")))
    (is (= {:arvo [3] :virheet []} (ds/lue-edn "[#_ #_ 1 2 3]")))
    (is (= {:arvo [255 5 8] :virheet []} (ds/lue-edn "[0xff 2r101 010]")))
    (is (= {:arvo [1 2 3] :virheet []} (ds/lue-edn "[1\f2\u20033]")))
    (is (= {:arvo {"a" :b} :virheet []} (ds/lue-edn "{\"a\" :b}")))
    (is (= {:arvo {"a" :true} :virheet []} (ds/lue-edn "{\"a\" :true}")))
    (is (= {:arvo {"a" :false} :virheet []} (ds/lue-edn "{\"a\":false}"))))
  (testing "merkkijonoavaimien perässä olevat keywordit ovat EDN:ää"
    (is (= {:arvo {"a" :1 "nested" {"b" :-1}} :virheet []}
           (ds/lue-edn "{\"a\":1 \"nested\" {\"b\":-1}}")))
    (let [avain (apply str (repeat 30000 "a"))]
      (is (= {:arvo {avain :1} :virheet []}
             (ds/lue-edn (str "{\"" avain "\":1}"))))))
  (testing "tavuraja ja solmuraja"
    (is (= :liian-iso (-> (ds/lue-edn (apply str (repeat (inc (:tavut ds/rajat)) "x"))) :virheet first :koodi)))
    (with-redefs [ds/katalogi (fn [] (throw (ex-info "Katalogia ei saa muodostaa ylisuurille syötteille" {})))]
      (is (= :liian-iso (-> (ds/tarkista (apply str (repeat (inc (:tavut ds/rajat)) "x"))) :virheet first :koodi))))
    (is (= :liian-iso (-> (ds/lue-edn (pr-str (apply str (repeat 131072 "ä")))) :virheet first :koodi)))
    (is (= [] (:virheet (ds/lue-edn (str (apply str (repeat 32 "[")) (apply str (repeat 32 "]")))))))
    (is (= :liian-syva (-> (ds/lue-edn (str (apply str (repeat 33 "[")) (apply str (repeat 33 "]")))) :virheet first :koodi)))
    (let [puu (vec (repeat 501 {:komponentti :pino}))]
      (is (= [] (koodit (pr-str {:formaattiversio "1.0.0" :puu (pop puu)}))))
      (is (= [[:liian-monta-solmua "/puu"]]
             (koodit (pr-str {:formaattiversio "1.0.0" :puu puu})))))))

(deftest edn-turvallisen-luvun-rajat
  (testing "täsmälliset kokonaisluvut ja rajan sisäpuoliset desimaalit hyväksytään"
    (doseq [teksti ["9007199254740991" "+9007199254740991" "-9007199254740991" "9007199254740990"
                    "0x1fffffffffffff" "0377777777777777777"
                    "2r11111111111111111111111111111111111111111111111111111"
                    "9007199254740991.0" "-9007199254740991.0" "9007199254740990.9"
                    "9.007199254740991e15" "90071992547409910e-1" "1.25" "1e-300"]]
      (is (= [] (:virheet (ds/lue-edn teksti))) teksti))
    (doseq [teksti ["9007199254740991" "0x1fffffffffffff" "0377777777777777777"
                    "2r11111111111111111111111111111111111111111111111111111"]]
      (is (= 9007199254740991 (:arvo (ds/lue-edn teksti))) teksti)))
  (testing "lukuliteraali tarkistetaan ennen mahdollista pyöristymistä"
    (doseq [teksti ["9007199254740992" "-9007199254740992" "9007199254740993"
                    "9223372036854775808" "-9223372036854775808"
                    "0x20000000000000" "0x20000000000001" "0400000000000000000"
                    "2r100000000000000000000000000000000000000000000000000000"]]
      (is (= [[:kielletty-arvo "/luku"]]
             (mapv (juxt :koodi :polku) (:virheet (ds/lue-edn (str "{:luku " teksti "}")))))
        teksti)
      (is (= [[:kielletty-arvo "/puu/0/asetukset/rivit/0/id"]]
             (koodit (str "{:formaattiversio \"1.0.0\" :puu [{:komponentti :perusgrid :asetukset "
                       "{:sarakkeet [{:nimi :teksti :otsikko \"Teksti\" :tyyppi :string}] "
                       ":rivit [{:id " teksti " :teksti \"x\"}]}}]}")))
        teksti)))
  (testing "rajalla oleva rivitunniste säilyy dokumentissa muuttumattomana"
    (let [teksti (str "{:formaattiversio \"1.0.0\" :puu [{:komponentti :perusgrid :asetukset "
                   "{:sarakkeet [{:nimi :teksti :otsikko \"Teksti\" :tyyppi :string}] "
                   ":rivit [{:id 9007199254740991 :teksti \"x\"}]}}]}")
          tulos (ds/tarkista teksti)]
      (is (= [] (:virheet tulos)))
      (is (= 9007199254740991 (get-in tulos [:puu 0 :asetukset :rivit 0 :id]))))))

(deftest numeeriset-map-avaimet-ovat-samat-molemmissa-ymparistoissa
  (doseq [teksti ["{1 :a 1.0 :b}" "{0 :a -0.0 :b}" "{[1] :a [1.0] :b}"]]
    (is (= :duplikaattiavain (-> (ds/lue-edn teksti) :virheet first :koodi)) teksti))
  (is (= {:arvo {1 :a 2.0 :b} :virheet []} (ds/lue-edn "{1 :a 2.0 :b}"))))

(deftest kantalukumerkinnan-numerot-validoidaan
  (doseq [[teksti arvo] [["36rN" 23] ["36rM" 22] ["16rF" 15] ["2r101" 5]]]
    (is (= {:arvo arvo :virheet []} (ds/lue-edn teksti)) teksti))
  (doseq [teksti ["2r102" "16rFG" "37r1" "1r1"]]
    (is (= :syntaksi (-> (ds/lue-edn teksti) :virheet first :koodi)) teksti)))

(deftest aanelliset-desimaalit-eivat-ole-kokonaislukuliteraaleja
  (testing "suuret äärelliset desimaalit hyväksytään lukijassa ja dokumentissa"
    (doseq [[teksti arvo] [["1.0e20" 1.0e20] ["-1.0e20" -1.0e20] ["1e20" 1.0e20]
                           ["9007199254740992.0" 9007199254740992.0]
                           ["-9007199254740992.0" -9007199254740992.0]
                           ["9007199254740991.1" 9007199254740991.0]
                           ["-9007199254740991.1" -9007199254740991.0]
                           ["90071992547409911e-1" 9007199254740991.0]
                           ["9.007199254740992e15" 9007199254740992.0]]]
      (let [luettu (ds/lue-edn (str "{:luku " teksti "}"))
            dokumentti (str "{:formaattiversio \"1.0.0\" :puu [{:komponentti :perusgrid :asetukset "
                         "{:sarakkeet [{:nimi :luku :otsikko \"Luku\" :tyyppi :numero}] "
                         ":rivit [{:id 1 :luku " teksti "}]}}]}")
            tulos (ds/tarkista dokumentti)]
        (is (= [] (:virheet luettu)) teksti)
        (is (and (number? (get-in luettu [:arvo :luku]))
              (== arvo (get-in luettu [:arvo :luku]))) teksti)
        (is (= [] (:virheet tulos)) teksti)
        (is (and (number? (get-in tulos [:puu 0 :asetukset :rivit 0 :luku]))
              (== arvo (get-in tulos [:puu 0 :asetukset :rivit 0 :luku]))) teksti))))
  (testing "äärettömäksi luettu desimaali hylätään"
    (doseq [teksti ["1.0e309" "-1.0e309"]]
      (is (= [[:kielletty-arvo "/luku"]]
             (mapv (juxt :koodi :polku) (:virheet (ds/lue-edn (str "{:luku " teksti "}")))))
        teksti))))

(deftest gridien-string-sarakkeen-nil-hylataan
  (doseq [[komponentti polku] [[:perusgrid "/puu/0/asetukset/rivit/0/teksti"]
                               [:muokkausgrid "/puu/0/lapset/0/asetukset/rivit/0/teksti"]]
          [tyyppi kelvollinen] [[:string ""] [:numero 0] [:euro 0]]
          :let [solmu {:komponentti komponentti
                       :asetukset {:otsikko "Taulukko"
                                   :sarakkeet [{:nimi :teksti :otsikko "Teksti" :tyyppi tyyppi}]
                                   :rivit [{:id 1 :teksti nil}]}}
                puu (if (= :muokkausgrid komponentti) [{:komponentti :pino :lapset [solmu]}] [solmu])
                dokumentti (fn [puu] (pr-str {:formaattiversio "1.0.0" :puu puu}))
                kuvaus (str komponentti " " tyyppi)]]
    (is (= [[:vaara-tyyppi polku]] (koodit (dokumentti puu))) kuvaus)
    (let [p (if (= :muokkausgrid komponentti)
              [0 :lapset 0 :asetukset :rivit 0 :teksti]
              [0 :asetukset :rivit 0 :teksti])]
      (is (= [] (koodit (dokumentti (assoc-in puu p kelvollinen)))) kuvaus)))
  (testing "perusgridin oletussarake ja puuttuva arvo"
    (let [doc (fn [rivi] (pr-str {:formaattiversio "1.0.0"
                                  :puu [{:komponentti :perusgrid
                                         :asetukset {:sarakkeet [{:nimi :teksti :otsikko "Teksti"}]
                                                     :rivit [rivi]}}]}))]
      (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit/0/teksti"]]
             (koodit (doc {:id 1 :teksti nil}))))
      (is (= [] (koodit (doc {:id 1})))))))

(deftest edn-asetusten-validoiminen
  (is (seq (koodit (pr-str {:formaattiversio "1.0.0"
                            :puu [{:komponentti :pino :asetukset {"vali" :keski}}]}))))
  (let [teksti (fn [asetukset] (pr-str {:formaattiversio "1.0.0"
                                        :puu [{:komponentti :pino :asetukset asetukset}]}))]
    (doseq [[asetukset koodi polku] [[{:vali "keski"} :vaara-tyyppi "/puu/0/asetukset/vali"]
                                     [{:vali nil} :vaara-tyyppi "/puu/0/asetukset/vali"]
                                     [{:vali false} :vaara-tyyppi "/puu/0/asetukset/vali"]
                                     [{:vali :tuntematon} :tuntematon-arvo "/puu/0/asetukset/vali"]
                                     [{:luokka nil} :tuntematon-asetus "/puu/0/asetukset/luokka"]
                                     [{:luokka "vanha-luokka"} :tuntematon-asetus "/puu/0/asetukset/luokka"]
                                     [{:ei-olevaa nil} :tuntematon-asetus "/puu/0/asetukset/ei-olevaa"]
                                     [{:data-cy "Väärin"} :virheellinen-data-cy "/puu/0/asetukset/data-cy"]]]
      (is (= [[koodi polku]] (koodit (teksti asetukset))) (pr-str asetukset)))
    (is (= [] (koodit (teksti {}))))
    (is (re-find #"avainsana" (:korjaus (first (:virheet (ds/tarkista (teksti {:vali "keski"})))))))
    (testing "epätavallinen map-avain ei saa kaataa validaattoria"
      (doseq [avain [false [] 1]]
        (is (seq (koodit (teksti {avain 1}))) (pr-str avain)))
      (let [dokumentti {:formaattiversio "1.0.0"
                        :puu [{:komponentti :tietolista
                               :asetukset {:rivit [{:otsikko "O" :arvo "A" false 1}]}}]}]
        (is (seq (koodit (pr-str dokumentti))))))))

(deftest edn-nolla-false-ja-ehdollinen-pakollisuus
  (let [k (ds/katalogi)
        i (first (keep-indexed #(when (= :pino (:id %2)) %1) (:komponentit k)))
        k (update-in k [:komponentit i :asetukset] merge
            {:nakyvissa {:tyyppi :totuusarvo}
             :maara {:tyyppi :numero :pakollinen true}
             :otsikko {:tyyppi :merkkijono :pakollinenKun :nakyvissa}})
        virheet (fn [asetukset]
                  (->> (ds/tarkista k (pr-str {:formaattiversio "1.0.0"
                                               :puu [{:komponentti :pino :asetukset asetukset}]}))
                    :virheet (remove #(= :simulaattori-saanto (:koodi %)))
                    (mapv (juxt :koodi :polku))))]
    (is (= [] (virheet {:maara 0 :nakyvissa false})))
    (is (= [[:puuttuu "/puu/0/asetukset/otsikko"]] (virheet {:maara 0 :nakyvissa true})))
    (is (= [[:puuttuu "/puu/0/asetukset/maara"]] (virheet {:nakyvissa false})))
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/maara"]] (virheet {:maara nil})))))

(deftest edn-virhejarjestys-on-deterministinen
  (let [teksti (pr-str {:formaattiversio "1.0.0" :puu (vec (repeat 12 {:komponentti :ufo}))})
        tulos (ds/tarkista teksti)
        polut (mapv :polku (:virheet tulos))]
    (is (= tulos (ds/tarkista teksti)))
    (is (= ["/puu/2/komponentti" "/puu/10/komponentti"] [(nth polut 2) (nth polut 10)]))
    (is (every? #(and (keyword? (:koodi %)) (string? (:polku %))
                   (string? (:viesti %)) (string? (:korjaus %))) (:virheet tulos)))))

(deftest edn-sisakkainen-data-ja-dynaamiset-rivit
  (let [dokumentti (fn [puu] (pr-str {:formaattiversio "1.0.0" :puu puu}))
        lista (fn [rivi] [{:komponentti :tietolista :asetukset {:rivit [rivi]}}])
        grid (fn [rivi] [{:komponentti :perusgrid
                          :asetukset {:sarakkeet [{:nimi :maara :otsikko "Määrä" :tyyppi :numero}]
                                      :rivit [rivi]}}])]
    (is (= [] (koodit (dokumentti (lista {:otsikko "O" :arvo nil})))))
    (is (= [[:puuttuu "/puu/0/asetukset/rivit/0/otsikko"]]
           (koodit (dokumentti (lista {:arvo "A"})))))
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit/0/otsikko"]]
           (koodit (dokumentti (lista {:otsikko nil :arvo "A"})))))
    (is (= [] (koodit (dokumentti (grid {:id 1 :maara 10})))))
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit/0/maara"]]
           (koodit (dokumentti (grid {:id 1 :maara "10"})))))
    (is (= [[:tuntematon-arvo "/puu/0/asetukset/rivit/0/muu"]]
           (koodit (dokumentti (grid {:id 1 :muu "x"})))))))

(deftest edn-turvallisuusportit-ja-vanhemmat
  (let [doc (fn [puu] (pr-str {:formaattiversio "1.0.0" :puu puu}))]
    (is (= [[:tuntematon-asetus "/puu/0/lapset/0/asetukset/toiminto"]]
           (koodit (doc [{:komponentti :pino :lapset [{:komponentti :nappi
                                                       :asetukset {:teksti "x" :toiminto "fn"}}]}]))))
    (is (= [[:vaara-tyyppi "/puu/0/lapset/0/asetukset/teksti"]]
           (koodit (doc [{:komponentti :pino :lapset [{:komponentti :nappi
                                                       :asetukset {:teksti [:span "x"]}}]}]))))
    (is (= [[:vanhempi-ei-sallittu "/puu/0/lapset/0/komponentti"]]
           (koodit (doc [{:komponentti :vaaka :lapset [{:komponentti :sailio}]}]))))
    (is (= [[:virheellinen-data-cy "/puu/0/lapset/0/asetukset/data-cy"]]
           (koodit (doc [{:komponentti :pino :lapset [{:komponentti :laatikko
                                                       :asetukset {:data-cy "<script>"}}]}]))))
    (is (some #(= :simulaattori-saanto (:koodi %))
          (:virheet (ds/tarkista (doc [{:komponentti :pino
                                        :lapset [{:komponentti :kenttaryhma
                                                  :asetukset {:otsikko "Nimi" :data-cy "nimi"}}]}])))))))

(deftest esimerkkisivujen-tukemattomilla-komponenteilla-on-tarkka-virhe
  (let [tuetut (set (map :id (filter :design-sopimus rekisteri/komponentit)))]
    (letfn [(puuttuvat [solmu polku]
              (concat (when-not (contains? tuetut (:komponentti solmu))
                        [(ds/json-pointer (conj polku :komponentti))])
                (mapcat (fn [i lapsi] (puuttuvat lapsi (conj polku :lapset i)))
                  (range) (:lapset solmu))))]
      (doseq [{:keys [id puu]} esimerkkisivut/esimerkkisivut]
        (let [odotetut (set (mapcat (fn [i solmu] (puuttuvat solmu [:puu i])) (range) puu))
              virheet (:virheet (ds/tarkista (pr-str {:formaattiversio "1.0.0" :puu puu})))
              perustellut (set (map :polku (filter #(= :tuntematon-komponentti (:koodi %)) virheet)))]
          (is (= odotetut perustellut) (str id)))))))

(deftest edn-oletuspuu-ja-ei-design-tuettu-komponentti
  (let [puu [{:komponentti :pino :lapset [{:komponentti :nappi :asetukset {:teksti "Tallenna"}}]}]]
    (is (= {:virheet [] :varoitukset [] :puu puu} (ds/tarkista (pr-str {:formaattiversio "1.0.0" :puu puu})))))
  (is (= [[:tuntematon-komponentti "/puu/0/komponentti"]]
         (koodit (pr-str {:formaattiversio "1.0.0" :puu [{:komponentti :murupolku}]})))))
