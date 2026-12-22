(ns harja.ui.perus.design-sopimus-test
  (:require [clojure.set :as set]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [harja.ui.perus.design-sopimus :as ds]
            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.simulaattori :as simulaattori]
            [harja.ui.perus.tokenit :as tokenit]))

(def fixture-a
  "{:formaattiversio \"1.0.0\",:julkaisuversio \"0.2.0\",:puu [{:komponentti :pino,:asetukset {:vali :keski,:data-cy \"design-pino\"},:lapset [{:komponentti :laatikko,:asetukset {:sisennys :pieni,:savy :neutraali,:data-cy \"design-laatikko-1\"},:lapset []},{:komponentti :laatikko,:asetukset {:sisennys :keski,:data-cy \"design-laatikko-2\"},:lapset []}]}]}")

(def fixture-b
  "{:formaattiversio \"1.0.0\",:julkaisuversio \"0.2.0\",:puu [{:komponentti :pino,:lapset [{:komponentti :laatikko,:lapset []},{:komponentti :laatikko,:lapset []}]}]}")

(defn- dokumentti [puu-edn]
  (str "{:formaattiversio \"1.0.0\",:julkaisuversio \"0.2.0\",:puu " puu-edn "}"))

(defn- indeksi [katalogi id]
  (first (keep-indexed #(when (= id (get %2 :id)) %1) (get katalogi :komponentit))))

(defn- koodit [teksti] (mapv (juxt :koodi :polku) (:virheet (ds/tarkista teksti))))

(deftest ruudukon-ja-lomakkeen-asetukset-design-dokumentissa
  (testing "nimetty palstajako ja määrä sekä lomakkeen tekstiotsikko hyväksytään"
    (is (empty? (koodit (dokumentti "[{:komponentti :ruudukko :asetukset {:palstoja 3 :jako :2-1}}]"))))
    (is (empty? (koodit (dokumentti "[{:komponentti :lomake :asetukset {:data-cy \"lomake\" :otsikko \"Otsikko\"}}]")))))
  (testing "väärät arvot ja hiccup hylätään"
    (is (seq (koodit (dokumentti "[{:komponentti :ruudukko :asetukset {:palstoja 7 :jako :tuntematon}}]"))))
    (is (seq (koodit (dokumentti "[{:komponentti :lomake :asetukset {:data-cy \"lomake\" :otsikko [:span \"Otsikko\"]}}]"))))))

(deftest ruudukon-responsiivinen-palstamaara-design-dokumentissa
  (let [ruudukko (some #(when (= :ruudukko (:id %)) %) (:komponentit (ds/katalogi)))]
    (is (= 2 (get-in ruudukko [:asetukset :palstoja :oletus]))))
  (doseq [asetukset ["{:palstoja {:oletus 3 :kapea 2}}"
                     "{:palstoja {:oletus 6 :kapea 1} :jako :tasainen}"]]
    (is (empty? (koodit (dokumentti (str "[{:komponentti :ruudukko :asetukset " asetukset "}]"))))))
  (doseq [asetukset ["{:palstoja nil}"
                     "{:palstoja {}}"
                     "{:palstoja {:oletus 3}}"
                     "{:palstoja {:oletus 3 :kapea nil}}"
                     "{:palstoja {:oletus 3 :kapea 7}}"
                     "{:palstoja {:oletus 3 :kapea 2 :mobiili 1}}"
                     "{:palstoja {:oletus 3 :kapea 2} :jako :2-1}"]]
    (is (seq (koodit (dokumentti (str "[{:komponentti :ruudukko :asetukset " asetukset "}]"))))))
  (is (some #(= "/puu/0/asetukset/palstoja/kapea" (second %))
        (koodit (dokumentti "[{:komponentti :ruudukko :asetukset {:palstoja {:oletus 3 :kapea 7}}}]"))))
  (let [polut (set (map second (koodit (dokumentti "[{:komponentti :ruudukko :asetukset {:palstoja {:oletus nil :kapea 7}}}]"))))]
    (is (contains? polut "/puu/0/asetukset/palstoja/oletus"))
    (is (contains? polut "/puu/0/asetukset/palstoja/kapea"))))

(deftest vanha-lomake-ja-kenttaryhma-ilman-data-cy-hyvaksytaan
  (is (empty? (koodit (dokumentti "[{:komponentti :lomake :asetukset {:otsikko \"Vanha lomake\"} :lapset [{:komponentti :kenttaryhma :asetukset {:otsikko \"Nimi\"} :lapset [{:komponentti :tekstikentta}]}]}]")))))

(deftest napin-nimetty-ikoni-design-dokumentissa
  (is (empty? (koodit (dokumentti "[{:komponentti :pino :lapset [{:komponentti :nappi :asetukset {:teksti \"Tallenna\" :ikoni :lisaa}}]}]"))))
  (is (seq (koodit (dokumentti "[{:komponentti :pino :lapset [{:komponentti :nappi :asetukset {:teksti \"Tallenna\" :ikoni :tuntematon}}]}]"))))
  (is (seq (koodit (dokumentti "[{:komponentti :pino :lapset [{:komponentti :nappi :asetukset {:teksti \"Tallenna\" :ikoni [:span \"ikoni\"]}}]}]")))))

(deftest dokumentin-formaattiversio-voi-olla-katalogia-vanhempi
  (let [katalogi (assoc (ds/katalogi) :formaattiversio "1.1.0")
        tarkista #(ds/tarkista katalogi (pr-str {:formaattiversio % :puu []}))]
    (doseq [versio ["1.0.0" "1.0.9" "1.1.0" "01.001.000"]]
      (is (empty? (:virheet (tarkista versio))) (str versio)))
    (doseq [versio ["1.1.1" "1.2.0" "1.10.0" "1.999999999999999999999.0" "2.0.0" "1.0" "1.x.0" "abc" nil]]
      (let [virhe (first (:virheet (tarkista versio)))]
        (is (= :tuntematon-formaattiversio (:koodi virhe)) (str versio))
        (is (str/includes? (:korjaus virhe) "1.1.0"))))))

(deftest perusgridin-anatomia-viittaa-katalogin-tokeneihin-ja-sarakeasetuksiin
  (let [katalogi (ds/katalogi)
        grid (some #(when (= :perusgrid (:id %)) %) (:komponentit katalogi))
        anatomia (:anatomia grid)
        osat (:osat anatomia)
        sarakeasetukset (get-in grid [:asetukset :sarakkeet :alkio :avaimet])]
    (is (= #{:otsikkorivi :datarivi :solu} (set (keys osat))))
    (is (seq (mapcat :tokenit (vals osat))))
    (doseq [token (mapcat :tokenit (vals osat))]
      (is (contains? (:tokenit katalogi) token)))
    (is (seq (:sarakeasetukset anatomia)))
    (doseq [asetus (:sarakeasetukset anatomia)]
      (is (contains? sarakeasetukset asetus)))))

(deftest perusgridin-euro-sarakkeen-kuvaus-viedaan-katalogiin
  (let [katalogi (ds/katalogi)
        komponentti (some #(when (= :perusgrid (:id %)) %) (:komponentit katalogi))
        kuvaus (get-in komponentti [:asetukset :sarakkeet :alkio :avaimet :tyyppi :kuvaus])]
    (is (string? kuvaus))
    (is (and (string? kuvaus) (str/includes? kuvaus ":euro") (str/includes? kuvaus ":leveys")))))

(deftest perusgridin-data-cy-design-dokumentissa
  (let [puu [{:komponentti :perusgrid
              :asetukset {:data-cy "kulut-grid"
                          :sarakkeet [{:nimi :summa :otsikko "Summa" :tyyppi :euro}]
                          :rivit [{:id 1 :summa 12.5}]}}]
        tarkista-puu #(koodit (pr-str {:formaattiversio "1.0.0" :puu %}))]
    (is (empty? (tarkista-puu puu)))
    (is (some #(= :vaara-tyyppi (first %))
          (tarkista-puu (assoc-in puu [0 :asetukset :data-cy] 123))))
    (is (some #(= :tuntematon-asetus (first %))
          (tarkista-puu (assoc-in puu [0 :asetukset :vali] :pieni))))))

(deftest suodatin-hoitokausi-ja-ikoni-design-dokumentissa
  (let [puu [{:komponentti :pino
              :lapset [{:komponentti :suodatin
                        :asetukset {:otsikko "Hoitokausi" :leveys :pieni :data-cy "hoitokauden-suodatin"}
                        :lapset [{:komponentti :hoitokausi}]}
                       {:komponentti :ikoni-ja-teksti
                        :asetukset {:teksti "Huomio" :ikoni :huomio}}]}]
        tarkista-puu #(koodit (pr-str {:formaattiversio "1.0.0" :puu %}))]
    (is (empty? (tarkista-puu puu)))
    (doseq [[polku arvo koodi]
            [[[0 :lapset 0 :asetukset :otsikko] 7 :vaara-tyyppi]
             [[0 :lapset 0 :asetukset :leveys] :tuntematon :tuntematon-arvo]
             [[0 :lapset 0 :asetukset :id] "oma-id" :tuntematon-asetus]
             [[0 :lapset 0 :lapset 0 :asetukset :valitse-fn] "callback" :tuntematon-asetus]
             [[0 :lapset 1 :asetukset :teksti] [:span "teksti"] :vaara-tyyppi]
             [[0 :lapset 1 :asetukset :ikoni] :tuntematon :tuntematon-arvo]
             [[0 :lapset 1 :asetukset :ikoni] [:span "ikoni"] :vaara-tyyppi]]]
      (is (some #(= koodi (first %)) (tarkista-puu (assoc-in puu polku arvo)))
        (str polku)))))

(deftest syotekentat-design-dokumentissa
  (doseq [[komponentti asetukset tekstiasetus callback]
          [[:paivamakentta {:placeholder "Päivämäärä" :disabled? true} :placeholder :on-change]
           [:tekstialue {:placeholder "Kuvaus" :disabled? true} :placeholder :on-change]
           [:valintaruutu {:teksti "Valinta" :disabled? true :iso-clickalue? true :data-cy "valinta"} :teksti :valitse!]
           [:checkbox {:teksti "Valinta" :tila-avain :valittu :disabled? true :iso-clickalue? true :data-cy "checkbox"} :teksti :vaihda-fn]]]
    (testing (name komponentti)
      (let [puu [{:komponentti :pino :lapset [{:komponentti komponentti :asetukset asetukset}]}]
            tarkista-asetukset (fn [uudet]
                                 (koodit (pr-str {:formaattiversio "1.0.0"
                                                  :puu (assoc-in puu [0 :lapset 0 :asetukset] uudet)})))
            polku "/puu/0/lapset/0/asetukset/"]
        (is (empty? (tarkista-asetukset asetukset)))
        (when (= :checkbox komponentti)
          (is (= [[:vaara-tyyppi (str polku "tila-avain")]]
                 (tarkista-asetukset (assoc asetukset :tila-avain "valittu"))))
          (is (= [[:puuttuu (str polku "teksti")]]
                 (tarkista-asetukset (dissoc asetukset :teksti)))))
        (is (= [[:vaara-tyyppi (str polku (name tekstiasetus))]]
               (tarkista-asetukset (assoc asetukset tekstiasetus [:span "teksti"]))))
        (doseq [avain [:tuntematon :arvo callback]]
          (is (= [[:tuntematon-asetus (str polku (name avain))]]
                 (tarkista-asetukset (assoc asetukset avain "ei-sallittu")))))))))

(deftest viestit-ja-linkki-design-dokumentissa
  (doseq [[komponentti asetukset]
          [[:info-laatikko {:tyyppi :neutraali :ensisijainen-viesti "Tieto"
                            :toissijainen-viesti "Lisätieto" :ikoni :huomio}]
           [:vihje {:teksti "Ohje"}]
           [:tilaviesti {:tila :virhe :viesti "Virhe"}]
           [:linkki {:otsikko "Raportti" :ikoni :raportti}]]]
    (testing (name komponentti)
      (let [puu [{:komponentti komponentti :asetukset asetukset}]
            tulos (ds/tarkista (pr-str {:formaattiversio "1.0.0" :puu puu}))]
        (is (empty? (:virheet tulos)) (pr-str (:virheet tulos)))
        (is (= puu (:puu tulos))))))
  (testing "kunkin komponentin tuntematon asetus ja väärä tekstityyppi hylätään"
    (doseq [[komponentti tekstiasetus perusasetukset]
            [[:info-laatikko :ensisijainen-viesti {:tyyppi :neutraali :ensisijainen-viesti "Tieto"}]
             [:vihje :teksti {:teksti "Ohje"}]
             [:tilaviesti :viesti {:tila :virhe :viesti "Virhe"}]
             [:linkki :otsikko {:otsikko "Linkki"}]]]
      (let [tarkista-asetukset (fn [asetukset]
                                 (koodit (pr-str {:formaattiversio "1.0.0"
                                                  :puu [{:komponentti komponentti :asetukset asetukset}]})))]
        (is (= [[:tuntematon-asetus "/puu/0/asetukset/tuntematon"]]
               (tarkista-asetukset (assoc perusasetukset :tuntematon "arvo"))) (name komponentti))
        (is (= [[:vaara-tyyppi (str "/puu/0/asetukset/" (name tekstiasetus))]]
               (tarkista-asetukset (assoc perusasetukset tekstiasetus [:span "teksti"]))) (name komponentti)))))
  (testing "dokumentti ei voi antaa linkin callbackia tai Hiccupia"
    (is (= [[:tuntematon-asetus "/puu/0/asetukset/toiminto"]]
           (koodit (dokumentti "[{:komponentti :linkki :asetukset {:otsikko \"Linkki\" :toiminto \"toiminto\"}}]"))))
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/otsikko"]]
           (koodit (dokumentti "[{:komponentti :linkki :asetukset {:otsikko [:span \"Linkki\"]}}]")))))
  (testing "tuntematon info-laatikon tyyppi hylätään"
    (is (= [[:tuntematon-arvo "/puu/0/asetukset/tyyppi"]]
           (koodit (dokumentti "[{:komponentti :info-laatikko :asetukset {:tyyppi :tuntematon :ensisijainen-viesti \"Tieto\"}}]"))))))

(deftest osio-ja-kortti-design-dokumentissa
  (let [puu [{:komponentti :osio
              :asetukset {:otsikko "Yhteenveto" :data-cy "yhteenveto" :vali :keski}
              :lapset [{:komponentti :kortti
                        :asetukset {:otsikko "Tila" :data-cy "tila" :kuvaus "Kuvaus"
                                    :merkki {:teksti "Valmis" :savy :onnistui :muoto :tunniste}}
                        :lapset [{:komponentti :tekstirooli :asetukset {:teksti "Sisältö"}}]}]}]
        tarkista (fn [puu] (ds/tarkista (pr-str {:formaattiversio "1.0.0" :puu puu})))]
    (testing "osio ja kortti sisältöineen validoituvat"
      (let [tulos (tarkista puu)]
        (is (empty? (:virheet tulos)) (pr-str (:virheet tulos)))
        (is (= puu (:puu tulos)))))
    (testing "otsikkotason kokonaislukuarvo hyväksytään myös desimaalimuodossa"
      (is (empty? (:virheet (tarkista (assoc-in puu [0 :asetukset :otsikkotaso] 2.0))))))
    (testing "kortti ei salli väärän vanhemman tekstikenttää"
      (let [virheet (:virheet (tarkista (assoc-in puu [0 :lapset 0 :lapset 0]
                                          {:komponentti :tekstikentta})))]
        (is (some #(= [:vanhempi-ei-sallittu "/puu/0/lapset/0/lapset/0/komponentti"]
                      ((juxt :koodi :polku) %)) virheet) (pr-str virheet))))
    (testing "kortin merkkiin ei voi lisätä vapaita asetuksia"
      (let [virheet (:virheet (tarkista (assoc-in puu [0 :lapset 0 :asetukset :merkki :toiminto] "x")))]
        (is (some #(= [:tuntematon-asetus "/puu/0/lapset/0/asetukset/merkki/toiminto"]
                      ((juxt :koodi :polku) %)) virheet) (pr-str virheet))))))

(deftest rakennekomponenttien-katalogi-kuvaa-validointirajat
  (let [komponentit (into {} (map (juxt :id identity)) (:komponentit (ds/katalogi)))]
    (doseq [id [:osio :kortti]]
      (is (= true (get-in komponentit [id :asetukset :data-cy :pakollinen])) (name id))
      (is (= [1 2 3 4 5 6] (get-in komponentit [id :asetukset :otsikkotaso :arvot])) (name id)))
    (doseq [id [:lomake :kenttaryhma]]
      (is (not (get-in komponentit [id :asetukset :data-cy :pakollinen])) (name id)))
    (is (= :avattava? (get-in komponentit [:kortti :asetukset :otsikko :pakollinenKun])))))

(deftest pudotusvalikko-ja-numerokentta-design-dokumentissa
  (let [puu [{:komponentti :pino
              :lapset [{:komponentti :livi-pudotusvalikko
                        :asetukset {:otsikko "Valitse"
                                    :valinnat ["Yksi" {:arvo :kaksi :nimi "Kaksi"} {:arvo 3 :nimi "Kolme"}]
                                    :optiot {:data-cy "valikko"} :valinta "Yksi"}}
                       {:komponentti :numerokentta
                        :asetukset {:desimaalien-maara 2 :kokonaisluku? false :vaadi-ei-negatiivinen? true}}]}]
        tarkista (fn [puu] (ds/tarkista (pr-str {:formaattiversio "1.0.0" :puu puu})))
        virheet (fn [puu] (set (map (juxt :koodi :polku) (:virheet (tarkista puu)))))]
    (testing "merkkijono- ja karttavaihtoehdot sekä numerokentän rajat hyväksytään"
      (let [tulos (tarkista puu)]
        (is (empty? (:virheet tulos)) (pr-str (:virheet tulos)))
        (is (= puu (:puu tulos)))))
    (testing "vaihtoehdot ovat rajattua dataa"
      (is (contains? (virheet (assoc-in puu [0 :lapset 0 :asetukset :valinnat 1 :toiminto] "x"))
            [:tuntematon-asetus "/puu/0/lapset/0/asetukset/valinnat/1/toiminto"]))
      (is (contains? (virheet (assoc-in puu [0 :lapset 0 :asetukset :valinnat 0] [:span "x"]))
            [:vaara-tyyppi "/puu/0/lapset/0/asetukset/valinnat/0"]))
      (is (seq (virheet (assoc-in puu [0 :lapset 0 :asetukset :valinnat 1 :arvo] nil))))
      (is (seq (virheet (update-in puu [0 :lapset 0 :asetukset :valinnat 1] dissoc :nimi))))
      (is (seq (virheet (assoc-in puu [0 :lapset 0 :asetukset :valinnat 1 :arvo] [:span "x"]))))
      (is (seq (virheet (assoc-in puu [0 :lapset 0 :asetukset :valinnat 1 :nimi] nil))))
      (is (empty? (virheet (assoc-in puu [0 :lapset 0 :asetukset :valinta] {:arvo :kaksi :nimi "Kaksi"}))))
      (is (seq (virheet (assoc-in puu [0 :lapset 0 :asetukset :valinta] {:arvo :kaksi :nimi "Kaksi" :fn "x"})))))
    (testing "numerokentän pituudet ovat kelvollisia kokonaislukuja"
      (doseq [[avain arvo] [[:desimaalien-maara -3] [:desimaalien-maara 1.5]
                            [:kokonaisosan-maara 0] [:kokonaisosan-maara 1.5]]]
        (is (seq (virheet (assoc-in puu [0 :lapset 1 :asetukset avain] arvo))) (str avain " " arvo)))
      (is (empty? (virheet (assoc-in puu [0 :lapset 1 :asetukset :desimaalien-maara] 0))))
      (is (empty? (virheet (assoc-in puu [0 :lapset 1 :asetukset :desimaalien-maara] 2.0)))))
    (testing "desimaalitarkkuus ei ylitä formatterin rajaa"
      (is (empty? (virheet (assoc-in puu [0 :lapset 1 :asetukset :desimaalien-maara] 308))))
      (is (seq (virheet (assoc-in puu [0 :lapset 1 :asetukset :desimaalien-maara] 309)))))
    (testing "sisäkkäinen data-cy vastaa katalogin kuviota"
      (is (contains? (virheet (assoc-in puu [0 :lapset 0 :asetukset :optiot :data-cy] "EI OLE OK"))
            [:virheellinen-data-cy "/puu/0/lapset/0/asetukset/optiot/data-cy"])))
    (testing "callbackit ja tilan atomi eivät kuulu dokumenttiin"
      (is (contains? (virheet (assoc-in puu [0 :lapset 0 :asetukset :optiot :valitse-fn] "x"))
            [:tuntematon-asetus "/puu/0/lapset/0/asetukset/optiot/valitse-fn"]))
      (is (contains? (virheet (assoc-in puu [0 :lapset 1 :asetukset :arvo] 1))
            [:tuntematon-asetus "/puu/0/lapset/1/asetukset/arvo"]))
      (doseq [[avain arvo] [[:elementin-id "oma-id"] [:lomake? true]]]
        (is (contains? (virheet (assoc-in puu [0 :lapset 1 :asetukset avain] arvo))
              [:tuntematon-asetus (str "/puu/0/lapset/1/asetukset/" (name avain))]))))))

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
  (testing "B: valinnaiset asetukset puuttuvat, EDN:ää ei täydennetä"
    (let [{:keys [virheet puu]} (ds/tarkista fixture-b)]
      (is (empty? virheet))
      (is (nil? (:asetukset (first puu))))
      (is (= [:laatikko :laatikko] (mapv :komponentti (:lapset (first puu))))))))

(deftest vanha-julkaisuversio-ei-peita-sisaltovirheita
  (is (empty? (koodit "{:formaattiversio \"1.0.0\",:julkaisuversio \"0.1.0\",:puu []}")))
  (is (= [[:vapaa-mitta "/puu/0/asetukset/vali"]]
         (koodit "{:formaattiversio \"1.0.0\",:julkaisuversio \"0.1.0\",:puu [{:komponentti :pino,:asetukset {:vali \"10rem\"}}]}"))))

(deftest sisaltotunniste-on-vain-informatiivinen
  (is (empty? (koodit "{:formaattiversio \"1.0.0\",:sisaltotunniste \"sha256:vanha\",:puu []}")))
  (is (= [[:vapaa-mitta "/puu/0/asetukset/vali"]]
         (koodit "{:formaattiversio \"1.0.0\",:sisaltotunniste \"sha256:nykyinen\",:puu [{:komponentti :pino,:asetukset {:vali \"10rem\"}}]}")))
  (is (empty? (koodit "{:formaattiversio \"1.0.0\",:puu []}"))))

(deftest edn-luku-sailyttaa-merkityksen
  (let [{:keys [puu]} (ds/tarkista fixture-a)]
    (is (= puu (:arvo (ds/lue-edn (pr-str puu)))))
    (is (= [:pino] (mapv :komponentti puu)))
    (is (= puu (:puu (:arvo (ds/lue-edn fixture-a))))
      "validoitu puu on sama kuin alkuperäinen EDN-data")))

(deftest virheelliset-fixturet
  (testing "C: vapaa mitta"
    (is (= [[:vapaa-mitta "/puu/0/asetukset/vali"]]
           (koodit (dokumentti "[{:komponentti :pino,:asetukset {:vali \"10rem\"}}]")))))
  (testing "tuntematon komponentti, luokka-asetus ja tuntematon asetus"
    (is (= [[:tuntematon-komponentti "/puu/0/komponentti"]]
           (koodit (dokumentti "[{:komponentti :ufo}]"))))
    (is (= [[:tuntematon-asetus "/puu/0/asetukset/luokka"]]
           (koodit (dokumentti "[{:komponentti :pino,:asetukset {:luokka \"x\"}}]")))
      ":luokka ei kuulu design-sopimuksen asetuksiin")
    (is (= [[:tuntematon-asetus "/puu/0/asetukset/ei-olevaa"]]
           (koodit (dokumentti "[{:komponentti :pino,:asetukset {:ei-olevaa \"x\"}}]"))))
    (is (= [[:tuntematon-arvo "/puu/0/asetukset/savy"]]
           (koodit (dokumentti "[{:komponentti :laatikko,:asetukset {:savy :virhe}}]")))
      "savy rajataan arvoihin ei ja neutraali"))
  (testing "väärä vanhempi (synteettinen katalogi, jossa laatikko sallii vain sivun)"
    (let [k (let [k0 (ds/katalogi)] (assoc-in k0 [:komponentit (indeksi k0 :laatikko) :sallitutVanhemmat] [:sivu]))
          teksti (dokumentti "[{:komponentti :pino,:lapset [{:komponentti :laatikko}]}]")]
      (is (= [[:vanhempi-ei-sallittu "/puu/0/lapset/0/komponentti"]]
             (mapv (juxt :koodi :polku) (:virheet (ds/tarkista k teksti)))))
      (is (empty? (:virheet (ds/tarkista teksti))))))
  (testing "tuntematon kenttä ja funktio/hiccup-tyyppiset arvot"
    (is (= [[:tuntematon-kentta "/puu/0/tyyli"]]
           (koodit (dokumentti "[{:komponentti :pino,:tyyli :x}]"))))
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/vali"]]
           (koodit (dokumentti "[{:komponentti :pino,:asetukset {:vali [\"div\"]}}]")))))
  (testing :data-cy-kuvio
    (is (= [[:virheellinen-data-cy "/puu/0/asetukset/data-cy"]]
           (koodit (dokumentti "[{:komponentti :pino,:asetukset {:data-cy \"Iso Kirjain\"}}]")))))
  (testing "tuntematon formaatti hylätään ilman fallbackia"
    (is (= [[:tuntematon-formaattiversio "/formaattiversio"]]
           (koodit "{:formaattiversio \"9.0.0\",:julkaisuversio \"0.2.0\",:puu []}"))))
  (testing "syntaksi ja duplikaatit"
    (is (= [[:syntaksi ""]] (koodit "{:puu ")))
    (is (= [[:duplikaattiavain "/puu/0"]]
           (koodit (dokumentti "[{:komponentti :pino,:komponentti :laatikko}]"))))
    (is (= [[:duplikaattiavain "/puu/0/asetukset"]]
           (koodit (dokumentti "[{:komponentti :pino :asetukset {\"vali\" :keski \"\\u0076ali\" :keski}}]")))
      "escape-muotoinen merkkijonoavain on sama avain"))
  (testing "puuttuva ja väärätyyppinen puu"
    (is (= [[:puuttuva-kentta "/puu"]]
           (koodit "{:formaattiversio \"1.0.0\",:julkaisuversio \"0.2.0\"}")))
    (is (= [[:vaara-tyyppi "/puu"]]
           (koodit "{:formaattiversio \"1.0.0\",:julkaisuversio \"0.2.0\",:puu {}}"))))
  (testing "väärätyyppiset lapset ja ylimääräinen juurikenttä"
    (is (= [[:vaara-tyyppi "/puu/0/lapset"]]
           (koodit (dokumentti "[{:komponentti :pino,:lapset {}}]"))))
    (is (= [[:tuntematon-kentta "/x"]]
           (koodit "{:formaattiversio \"1.0.0\",:julkaisuversio \"0.2.0\",:puu [],:x 1}")))))

(deftest virheet-ovat-koneellisia-ja-jarjestettyja
  (let [{:keys [virheet]} (ds/tarkista (dokumentti "[{:komponentti :pino,:asetukset {:vali :x}},{:komponentti :ufo}]"))]
    (is (every? #(and (keyword? (:koodi %)) (string? (:polku %)) (= :virhe (:vakavuus %))
                   (string? (:viesti %)) (string? (:korjaus %)))
          virheet))
    (is (= ["/puu/0/asetukset/vali" "/puu/1/komponentti"] (mapv :polku virheet))))
  (testing "numeeriset indeksit järjestyvät numeerisesti (/puu/2 ennen /puu/10)"
    (let [solmut (str/join "," (repeat 12 "{:komponentti :ufo}"))
          polut (mapv :polku (:virheet (ds/tarkista (dokumentti (str "[" solmut "]")))))]
      (is (= ["/puu/2/komponentti" "/puu/10/komponentti"] [(nth polut 2) (nth polut 10)]))))
  (testing "toisto on deterministinen"
    (is (= (ds/tarkista fixture-a) (ds/tarkista fixture-a)))))

(deftest syoterajat-raja-ja-raja-plus-yksi
  (let [solmu "{:komponentti :pino}"
        puu (fn [n] (dokumentti (str "[" (str/join "," (repeat n solmu)) "]")))
        sisakkain (fn [syvyys]
                    ;; dokumentti-olio + puu-taulukko = 2 tasoa; jokainen solmu lisää 2 (olio + lapset)
                    (let [n (quot (- syvyys 2) 2)
                          alku (apply str (repeat n "{:komponentti :pino,:lapset ["))
                          loppu (apply str (repeat n "]}"))]
                      (dokumentti (str "[" alku "]" loppu "]"))))]
    (testing "solmumäärä"
      (is (empty? (:virheet (ds/tarkista (puu 500)))))
      (is (= [[:liian-monta-solmua "/puu"]] (koodit (puu 501)))))
    (testing "syvyys"
      (is (not= [[:liian-syva ""]] (koodit (str "{:a " (apply str (repeat 31 "[")) (apply str (repeat 31 "]")) "}"))))
      (is (= [[:liian-syva ""]] (koodit (str "{:a " (apply str (repeat 32 "[")) (apply str (repeat 32 "]")) "}")))))
    (testing "tavukoko"
      (let [tayte (fn [n] (str "{:formaattiversio \"1.0.0\",:julkaisuversio \"0.2.0\",:puu [],:x \""
                            (apply str (repeat n "a")) "\"}"))
            perus (count (tayte 0))
            raja (:tavut ds/rajat)]
        (is (not= :liian-iso (ffirst (koodit (tayte (- raja perus))))))
        (is (= [[:liian-iso ""]] (koodit (tayte (inc (- raja perus))))))))
    (is some? sisakkain)))

(deftest katalogi-johdetaan-kanonisesta-datasta
  (let [k (ds/katalogi)
        kohde (fn [id] (get-in k [:komponentit (indeksi k id)]))]
    (is (= tokenit/formaattiversio (get k :formaattiversio)))
    (is (= :keski (get-in (kohde :pino) [:asetukset :vali :oletus])))
    (is (= :ei (get-in (kohde :laatikko) [:asetukset :savy :oletus])))
    (is (contains? (get-in (kohde :laatikko) [:asetukset :data-cy]) :oletus))
    (is (nil? (get-in (kohde :tietolista) [:asetukset :rivit :alkio :avaimet :sisennys :oletus] ::puuttuu)))
    (is (= [:ei :neutraali] (get-in (kohde :laatikko) [:asetukset :savy :arvot])))
    (is (= [:minimi :pieni :keskipieni :keski :suuri :erittain-suuri :valtava] (get-in k [:sanastot :vali :arvot])))
    (is (= #{:sivu :pino :laatikko :vaaka :ruudukko :sailio :osio :kortti}
           (set (get (kohde :laatikko) :sallitutVanhemmat))))))

(deftest perassa-oleva-sisalto-hylataan
  (doseq [loppu [" {}" " garbage" " null" " 123"]]
    (is (seq (:virheet (ds/tarkista (str fixture-a loppu)))) loppu))
  (is (empty? (:virheet (ds/tarkista (str fixture-a "\n  "))))))

(deftest edn-kierto-sailyttaa-puun
  (let [puu (:puu (ds/tarkista fixture-a))]
    (is (= puu (:arvo (ds/lue-edn (pr-str puu)))))))

(deftest katalogi-kayttaa-sidottua-sanastoa
  (let [pino (first (filter #(= :pino (:id %)) rekisteri/komponentit))]
    (with-redefs [rekisteri/komponentit [(assoc-in pino [:sanastot :vali] :sisennys)]]
      (let [katalogi (ds/katalogi)]
        (is (= #{:sisennys} (set (keys (get katalogi :sanastot)))))
        (is (= :sisennys (get-in katalogi [:komponentit 0 :asetukset :vali :sanasto])))))))

(deftest lukija-sailyttaa-asetuksen-tyypin
  (let [puu [{:komponentti :a :asetukset {:arvo :valinta}}
             {:komponentti :b :asetukset {:arvo "teksti"}}]]
    (is (= puu (:arvo (ds/lue-edn (pr-str puu)))))))

(deftest vanhan-katalogimuodon-validointi
  (let [vanha (update (ds/katalogi) :komponentit
                (fn [komponentit]
                  (mapv #(dissoc % :designTuki) (filter #(get % :designTuki) komponentit))))]
    (is (= [] (:virheet (ds/tarkista vanha fixture-a))))))

(deftest katalogi-kattaa-koko-rekisterin
  (let [k (ds/katalogi)
        katalogin-idt (set (map #(get % :id) (get k :komponentit)))
        rekisterin-idt (set (map :id rekisteri/komponentit))]
    (is (= (count rekisteri/komponentit) (count (get k :komponentit))))
    (is (= rekisterin-idt katalogin-idt))
    (testing "Katalogissa on design-tuki samoille komponenteille kuin rekisterissä"
      (is (= (set (map :id (filter :design-sopimus rekisteri/komponentit)))
             (set (map :id (filter :designTuki (:komponentit k)))))))))

(deftest katalogi-kuvaa-rajaukset-ja-tuotantoasetukset-ilman-ei-viety-luokkaa
  (let [k (ds/katalogi)
        muut (remove #(get % :designTuki) (get k :komponentit))
        rajaukset (set (map #(get % :designRajaus) muut))]
    (testing "rajaus ei väitä rendererin puuttuvan rekisterin metatietojen perusteella"
      (is (= #{:design-sopimus-puuttuu} rajaukset)))
    (testing "design-komponentilla ei ole rajausta"
      (is (every? #(not (contains? % :designRajaus))
            (filter #(get % :designTuki) (get k :komponentit)))))
    (testing "tuotantoasetukset ovat EDN-kuvauksia kaikille komponenteille"
      (is (every? map? (map #(get % :tuotantoAsetukset) (get k :komponentit))))
      (is (= :vali (get-in (first (filter #(= :pino (get % :id)) (get k :komponentit)))
                     [:sanastot :vali])))
      (doseq [komponentti rekisteri/komponentit
              :let [vienti (first (filter #(= (:id komponentti) (get % :id))
                                    (get k :komponentit)))]]
        (is (= (set (:sallitut-vanhemmat komponentti))
               (set (get vienti :tuotantoSallitutVanhemmat)))
          (str (:id komponentti) " tuotannon vanhempisuhteet"))
        (is (= (or (:sanastot komponentti) {})
               (get vienti :sanastot))
          (str (:id komponentti) " sanastosidonnat"))))
    (testing "funktiot ja muut ei-EDN-arvot hylätään"
      (is (thrown? #?(:clj Exception :cljs js/Error) (ds/edn-kuvaus {:a (fn [])})))
      (is (thrown? #?(:clj Exception :cljs js/Error) (ds/edn-kuvaus (atom 1))))
      (is (= {:a [:b 1 nil]} (ds/edn-kuvaus {:a [:b 1 nil]}))))))

(defn- rekursiiviset-avaimet-ok? [arvo]
  (cond
    (map? arvo) (every? (fn [[k v]]
                          (and (or (not (contains? #{:avaimet} k)) (map? v))
                            (or (not (contains? #{:alkio} k)) (map? v))
                            (rekursiiviset-avaimet-ok? v)))
                  arvo)
    (sequential? arvo) (every? rekursiiviset-avaimet-ok? arvo)
    :else true))

(deftest katalogi-tuotanto-ja-simulaattori-rekursiivisesti
  (let [k (ds/katalogi)
        kohde (fn [id] (first (filter #(= id (get % :id)) (get k :komponentit))))]
    (testing "sisäkkäiset avaimet ja alkiot säilyvät kaikille komponenteille"
      (is (every? #(rekursiiviset-avaimet-ok? (get % :tuotantoAsetukset)) (get k :komponentit))))
    (testing "map-asetuksen avaimet exportataan rekursiivisesti"
      (let [merkki (get-in (kohde :kortti) [:tuotantoAsetukset :merkki])]
        (is (= :merkkijono (get-in merkki [:avaimet :teksti :tyyppi])))
        (is (true? (get-in merkki [:avaimet :teksti :pakollinen?])))))
    (testing "vektorin alkion kuvaus exportataan"
      (is (map? (get-in (kohde :tietolista) [:tuotantoAsetukset :rivit :alkio]))))
    (testing "simulaattorin poikkeus korvaa tuotannon avaimen simulaattoriAsetukset-kentässä"
      (let [pudotus (kohde :livi-pudotusvalikko)]
        (is (contains? (get pudotus :simulaattoriAsetukset) :optiot))
        (is (not= (get-in pudotus [:tuotantoAsetukset :optiot])
              (get-in pudotus [:simulaattoriAsetukset :optiot])))))
    (testing "simulaattoriAsetukset ja tuotantoAsetukset vastaavat rekisterin projektioita"
      (doseq [komponentti rekisteri/komponentit
              :let [vienti (kohde (:id komponentti))]]
        (is (= (ds/edn-kuvaus (or (:simulaattori-asetukset komponentti) {}))
               (get vienti :simulaattoriAsetukset)))
        (is (= (ds/edn-kuvaus (or (:asetukset komponentti) {}))
               (get vienti :tuotantoAsetukset)))))
    (testing "simulaattorin tehokas asetusjoukko on tuotannon ja poikkeusten yhdiste"
      (doseq [komponentti rekisteri/komponentit]
        (is (= (set (keys (rekisteri/simulaattori-asetukset komponentti)))
               (set (concat (keys (:asetukset komponentti))
                      (keys (:simulaattori-asetukset komponentti))))))))))

(deftest sanastoavaimet-tulevat-katalogista
  (testing "katalogin sanastomerkintä validoi avainsanan ja säilyttää vapaan tekstin"
    (let [k (ds/katalogi)
          laatikko (indeksi k :laatikko)
          k2 (assoc-in k [:komponentit laatikko :asetukset :tyyli]
               {:tyyppi :sanasto :sanasto :savy :arvot [:ei] :oletus :ei})
          puu [{:komponentti :laatikko :asetukset {:tyyli :ei :data-cy "vali"}}]]
      (let [teksti (pr-str {:formaattiversio "1.0.0" :puu puu})]
        (is (= puu (:puu (:arvo (ds/lue-edn teksti)))))
        (is (empty? (remove #(= :simulaattori-saanto (:koodi %)) (:virheet (ds/tarkista k2 teksti)))))))))

(deftest vapaa-teksti-ei-muutu-keywordiksi
  (let [puu [{:komponentti :pino :asetukset {:vali :keski :data-cy "keski"}}]]
    (is (= puu (:puu (ds/tarkista (pr-str {:formaattiversio "1.0.0" :puu puu})))))))

(deftest skalaarit-hylataan-tyyppivirheena-polulla
  (doseq [arvo ["false" "0" "nil" "1" "{}" "[]"]]
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/vali"]]
           (koodit (dokumentti (str "[{:komponentti :pino,:asetukset {:vali " arvo "}}]"))))
      arvo)))

(deftest tyhja-merkkijono-ei-kelpaa-sanastossa-eika-data-cyssa
  (is (= [[:vaara-tyyppi "/puu/0/asetukset/vali"]]
         (koodit (dokumentti "[{:komponentti :pino,:asetukset {:vali \"\"}}]"))))
  (is (= [[:virheellinen-data-cy "/puu/0/asetukset/data-cy"]]
         (koodit (dokumentti "[{:komponentti :pino,:asetukset {:data-cy \"\"}}]")))))

(deftest sisakkaisen-lapsen-virhe-saa-tarkan-polun
  (is (= [[:tuntematon-arvo "/puu/0/lapset/1/asetukset/sisennys"]]
         (koodit (dokumentti "[{:komponentti :pino,:lapset [{:komponentti :laatikko},{:komponentti :laatikko,:asetukset {:sisennys :x}}]}]")))))

(deftest sisakkainen-asetusrakenne-hylataan-design-polussa
  (is (= [[:vaara-tyyppi "/puu/0/asetukset/vali"]]
         (koodit (dokumentti "[{:komponentti :pino,:asetukset {:vali {:x {:y 1}}}}]")))))

(deftest sanastojen-viennit-vastaavat-sanastotyyppisia-asetuksia
  (let [k (ds/katalogi)
        sanastotyyppiset (set (for [c (get k :komponentit) [_ m] (get c :asetukset)
                                    :when (= :sanasto (get m :tyyppi))]
                                (get m :sanasto)))]
    (testing "design-asetusten sanastot ovat katalogissa"
      (is (set/subset? sanastotyyppiset (set (keys (get k :sanastot))))))
    (testing "katalogin sanastot ovat täsmälleen rekisterin käyttösidonnat"
      (is (= (ds/sanastojen-kayttosidonnat) (set (keys (get k :sanastot))))))))


(defn- pino-asetuksilla [asetukset-edn]
  (dokumentti (str "[{:komponentti :pino,:asetukset " asetukset-edn ",:lapset []}]")))

(deftest vaara-tyyppi-hylataan-kaikilla-skalaarilla
  (testing "numero, totuusarvo ja nolla eivät ole design-asetuksia, vaikka ne olisivat EDN:ssä skalaareja"
    (doseq [arvo ["1" "false" "true" "0"]]
      (is (= [[:vaara-tyyppi "/puu/0/asetukset/vali"]]
             (koodit (pino-asetuksilla (str "{:vali " arvo "}")))))))
  (testing "data-cy ei hyväksy numeroa eikä totuusarvoa"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/data-cy"]]
           (koodit (pino-asetuksilla "{:data-cy 0}"))))
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/data-cy"]]
           (koodit (pino-asetuksilla "{:data-cy false}"))))))

(deftest null-hylataan-arvona-mutta-puuttuva-asetus-sallitaan
  (testing "null on annettu arvo, joka ei ole merkkijono"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/vali"]]
           (koodit (pino-asetuksilla "{:vali nil}")))))
  (testing "puuttuva valinnainen asetus on kelvollinen"
    (is (empty? (:virheet (ds/tarkista (pino-asetuksilla "{}")))))
    (is (empty? (:virheet (ds/tarkista (pino-asetuksilla "{:data-cy \"ok\"}")))))))

(deftest sanastoarvo-ja-vapaa-mitta-tulevat-yhteisesta-validoinnista
  (testing "tuntematon sanastoarvo"
    (is (= [[:tuntematon-arvo "/puu/0/asetukset/vali"]]
           (koodit (pino-asetuksilla "{:vali :vapaa}")))))
  (testing "vapaa mitta saa oman koodinsa"
    (is (= [[:vapaa-mitta "/puu/0/asetukset/vali"]]
           (koodit (pino-asetuksilla "{:vali \"12px\"}")))))
  (testing "tyhjä merkkijono ei ole sanastoavainsana"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/vali"]]
           (koodit (pino-asetuksilla "{:vali \"\"}"))))))

;; Synteettinen katalogi: lisää pinolle numero-, totuusarvo- ja ehdollisesti pakollisia asetuksia.
;; Rekisteri ei vielä kuvaa niitä, joten simulaattorin sääntövirheet (tuntematon asetus rekisterissä)
;; suodatetaan pois; näissä testeissä todistetaan design-validaattorin sopimus.

(defn- katalogi-lisaasetuksilla [komponentti-id lisat]
  (let [k (ds/katalogi)]
    (update-in k [:komponentit (indeksi k komponentti-id) :asetukset] merge lisat)))

(def ^:private synteettinen
  (katalogi-lisaasetuksilla
    :pino
    {:lukumaara {:tyyppi :numero}
     :nakyvissa {:tyyppi :totuusarvo}
     :nullable-luku {:tyyppi :numero :nullable true}
     :vaadittu-luku {:tyyppi :numero :pakollinen true}
     :otsikko {:tyyppi :merkkijono :pakollinenKun :nakyvissa}}))

(defn- design-koodit [katalogi teksti]
  (->> (:virheet (ds/tarkista katalogi teksti))
    (remove #(= :simulaattori-saanto (:koodi %)))
    (mapv (juxt :koodi :polku))))

(defn- synteettiset [asetukset-edn]
  (design-koodit synteettinen (pino-asetuksilla asetukset-edn)))

(deftest vaihtoehtojen-sisaiset-nilit-tarkistetaan-oikeasta-vaihtoehdosta
  (let [katalogi (katalogi-lisaasetuksilla
                   :pino
                   {:koe {:tyyppi :yksi-naista
                          :vaihtoehdot [{:tyyppi :olio :avaimet {:a {:tyyppi :merkkijono}}}
                                        {:tyyppi :olio :avaimet {:b {:tyyppi :merkkijono :pakollinen true}}}]}})
        nullable-katalogi (katalogi-lisaasetuksilla
                            :pino
                            {:koe {:tyyppi :yksi-naista
                                   :vaihtoehdot [{:tyyppi :olio :avaimet {:b {:tyyppi :merkkijono}}}
                                                 {:tyyppi :olio :avaimet {:b {:tyyppi :merkkijono :nullable true}}}]}})]
    (doseq [[syote polku] [["{:koe {:a nil}}" "/puu/0/asetukset/koe/a"]
                           ["{:koe {:b nil}}" "/puu/0/asetukset/koe/b"]]]
      (is (= [[:vaara-tyyppi polku]] (design-koodit katalogi (pino-asetuksilla syote))) syote))
    (is (empty? (design-koodit katalogi (pino-asetuksilla "{:koe {:b \"arvo\"}}"))))
    (is (empty? (design-koodit nullable-katalogi (pino-asetuksilla "{:koe {:b nil}}"))))))

(deftest numero-ja-totuusarvo-hyvaksytaan-synteettisessa-katalogissa
  (testing "false, 0 ja nullable null ovat sallittuja arvoja"
    (is (empty? (synteettiset "{:lukumaara 0,:nakyvissa false,:nullable-luku nil,:vaadittu-luku 0}")))
    (is (empty? (synteettiset "{:lukumaara 3.5,:nakyvissa true,:nullable-luku 2,:vaadittu-luku 1,:otsikko \"O\"}"))))
  (testing "puuttuva valinnainen numero- ja totuusarvoasetus on kelvollinen"
    (is (empty? (synteettiset "{:vaadittu-luku 1}")))))

(deftest vaara-tyyppi-hylataan-numero-ja-totuusarvoasetuksissa
  (doseq [arvo ["\"3\"" "\"true\"" "nil" "true" "[1]" "{}"]]
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/lukumaara"]]
           (synteettiset (str "{:vaadittu-luku 1,:lukumaara " arvo "}")))
      (str "lukumaara " arvo)))
  (doseq [arvo ["1" "0" "\"true\"" "nil" "[]"]]
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/nakyvissa"]]
           (synteettiset (str "{:vaadittu-luku 1,:nakyvissa " arvo "}")))
      (str "nakyvissa " arvo))))

(deftest nullable-hyvaksyy-nullin-mutta-ei-muuta-vaaraa-tyyppia
  (is (= [[:vaara-tyyppi "/puu/0/asetukset/nullable-luku"]]
         (synteettiset "{:vaadittu-luku 1,:nullable-luku \"x\"}"))))

(deftest pakollinen-numero-puuttuu-ja-nolla-kelpaa
  (is (= [[:puuttuu "/puu/0/asetukset/vaadittu-luku"]]
         (synteettiset "{}")))
  (is (= [[:puuttuu "/puu/0/asetukset/vaadittu-luku"]]
         (design-koodit synteettinen (dokumentti "[{:komponentti :pino}]"))))
  (is (empty? (synteettiset "{:vaadittu-luku 0}"))))

(deftest ehdollinen-pakollisuus-seuraa-totuusarvoa-design-validaattorin-kautta
  (testing "ehto tosi vaatii otsikon"
    (is (= [[:puuttuu "/puu/0/asetukset/otsikko"]]
           (synteettiset "{:vaadittu-luku 1,:nakyvissa true}"))))
  (testing "ehto epätosi ei vaadi otsikkoa"
    (is (empty? (synteettiset "{:vaadittu-luku 1,:nakyvissa false}"))))
  (testing "ehto tosi ja otsikko annettu"
    (is (empty? (synteettiset "{:vaadittu-luku 1,:nakyvissa true,:otsikko \"O\"}"))))
  (testing "annettu mutta väärän tyyppinen otsikko ei tuota puuttuu-virhettä"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/otsikko"]]
           (synteettiset "{:vaadittu-luku 1,:nakyvissa true,:otsikko nil}")))))

(deftest numero-ja-totuusarvo-sailyvat-edn-kierrossa
  (let [puu [{:komponentti :pino
              :asetukset {:lukumaara 0 :nakyvissa false :vaadittu-luku 2}}]
        luettu (:arvo (ds/lue-edn (pr-str puu)))]
    (is (= [{:komponentti :pino
             :asetukset {:lukumaara 0 :nakyvissa false :vaadittu-luku 2}}]
           luettu))
    (is (= puu luettu))))

(deftest pino-laatikko-fixturet-ennallaan-laajennetussa-katalogissa
  (testing "lisätyt valinnaiset numero- ja totuusarvoasetukset eivät muuta vanhojen fixturejen tulosta"
    (let [laajennettu (katalogi-lisaasetuksilla
                        :pino
                        {:lukumaara {:tyyppi :numero}
                         :nakyvissa {:tyyppi :totuusarvo}
                         :nullable-luku {:tyyppi :numero :nullable true}})]
      (doseq [teksti [fixture-a fixture-b]]
        (is (= (ds/tarkista teksti) (ds/tarkista laajennettu teksti)))))))

;; Sisäkkäinen puu design-katalogin todellisilla komponenteilla (pino, laatikko). Design-tuki
;; slot- ja gridkomponenteille puuttuu, joten nämä testit kattavat rekursion ja polut, eivät
;; slot-rajoja.
(deftest sisakkainen-puu-saa-EDN-rakenteen-jarjestyksessa
  (let [teksti (dokumentti "[{:komponentti :pino,:lapset [{:komponentti :laatikko,:asetukset {:sisennys :pieni,:data-cy \"ensimmainen\"},:lapset []},{:komponentti :pino,:asetukset {:vali :suuri},:lapset [{:komponentti :laatikko,:lapset []}]}]}]")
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
    (is (= puu (:arvo (ds/lue-edn (pr-str puu)))))))

(deftest sisakkaisen-virheen-polku-syvalla-tasolla
  (is (= [[:tuntematon-arvo "/puu/0/lapset/0/lapset/0/asetukset/sisennys"]]
         (koodit (dokumentti "[{:komponentti :pino,:lapset [{:komponentti :pino,:lapset [{:komponentti :laatikko,:asetukset {:sisennys :x}}]}]}]")))))

(deftest ei-design-tukea-oleva-komponentti-syvalla-saa-polun
  ;; Design-katalogi sisältää vain design-tuetut komponentit (pino, laatikko), joten muut hylätään
  ;; tunnistamattomina jo komponenttikentässä.
  (is (= [[:tuntematon-komponentti "/puu/0/lapset/0/lapset/0/komponentti"]]
         (koodit (dokumentti "[{:komponentti :pino,:lapset [{:komponentti :pino,:lapset [{:komponentti :liitteet}]}]}]")))))

(deftest tukematon-komponentti-voidaan-sallia-varoituksena
  (with-redefs [rekisteri/komponentit (mapv #(if (= :merkki (:id %)) (dissoc % :design-sopimus) %) rekisteri/komponentit)]
    (let [teksti (dokumentti "[{:komponentti :pino,:lapset [{:komponentti :merkki,:asetukset {:teksti \"Valmis\",:data-cy \"merkki-1\"}}]}]")
          tulos (ds/tarkista nil teksti {:tukematon :varoitus})]
      (testing "oletuksena virhe"
        (is (= [[:tuntematon-komponentti "/puu/0/lapset/0/komponentti"]] (koodit teksti))))
      (testing "rekisterin komponentti ilman design-tukea on varoitus ja puu säilyy"
        (is (empty? (:virheet tulos)))
        (is (= [[:ei-design-tukea "/puu/0/lapset/0/komponentti"]]
               (mapv (juxt :koodi :polku) (:varoitukset tulos))))
        (is (some? (:puu tulos))))
      (testing "legacy-komponentti ei anna havaintoa mutta puu säilyy"
        (let [legacy (ds/tarkista nil (dokumentti "[{:komponentti :pino,:lapset [{:komponentti :panel}]}]") {:tukematon :varoitus})]
          (is (empty? (:virheet legacy)))
          (is (empty? (:varoitukset legacy)))
          (is (some? (:puu legacy)))))
      (testing "rekisterin ulkopuolinen tunnus on aina virhe"
        (is (= [[:tuntematon-komponentti "/puu/0/komponentti"]]
               (mapv (juxt :koodi :polku)
                 (:virheet (ds/tarkista nil (dokumentti "[{:komponentti :olematon}]") {:tukematon :varoitus})))))))))

(deftest tuntematon-kentta-ja-vaara-lapset-syvalla-saavat-polun
  (is (= [[:tuntematon-kentta "/puu/0/lapset/0/lapset/0/ylimaarainen"]]
         (koodit (dokumentti "[{:komponentti :pino,:lapset [{:komponentti :pino,:lapset [{:komponentti :laatikko,:ylimaarainen 1}]}]}]"))))
  (is (= [[:vaara-tyyppi "/puu/0/lapset/0/lapset"]]
         (koodit (dokumentti "[{:komponentti :pino,:lapset [{:komponentti :pino,:lapset {}}]}]")))))

(deftest lapset-ei-kelpaa-asetuksena-eika-grid-rivit-design-polussa
  (testing "lapsia ei voi antaa asetuksena"
    (is (= [[:tuntematon-asetus "/puu/0/asetukset/lapset"]]
           (koodit (dokumentti "[{:komponentti :pino,:asetukset {:lapset [{:komponentti :laatikko}]}}]")))))
  (testing "perusgrid ilman sarakkeita hylätään puuttuvana asetuksena, rivejä ei tarkisteta ennen sarakkeita"
    (is (= [[:puuttuu "/puu/0/lapset/0/asetukset/sarakkeet"]]
           (koodit (dokumentti "[{:komponentti :pino,:lapset [{:komponentti :perusgrid,:asetukset {:rivit [{:id 1}]}}]}]"))))))

(deftest sisakkainen-data-cy-suojattu-syvalla-tasolla
  (is (= [[:virheellinen-data-cy "/puu/0/lapset/0/lapset/0/asetukset/data-cy"]]
         (koodit (dokumentti "[{:komponentti :pino,:lapset [{:komponentti :pino,:lapset [{:komponentti :laatikko,:asetukset {:data-cy \"<script>\"}}]}]}]")))))

;; ---------------------------------------------------------------------------
;; Task 04: layout, sisältö ja lomake design-polussa (oikea katalogi, ei synteettistä)

(def ^:private layout-sisalto-lomake-edn
  (dokumentti
    (str "["
      "{:komponentti :vaaka,:asetukset {:vali :pieni,:rivita? false,:data-cy \"layout\"},"
      ":lapset [{:komponentti :tekstirooli,"
      ":asetukset {:teksti \"Otsikko\",:tyyli :alaotsikko,:vari :toissijainen},:lapset []}]},"
      "{:komponentti :lomake,:asetukset {:data-cy \"haku-lomake\"},"
      ":lapset [{:komponentti :tekstirooli,"
      ":asetukset {:teksti \"Nimi\",:vari :perus},:lapset []}]}"
      "]")))

(deftest layout-sisalto-ja-lomake-kulkevat-EDN-polun-ilman-virheita
  (let [{:keys [virheet puu]} (ds/tarkista layout-sisalto-lomake-edn)]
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
         (koodit (dokumentti "[{:komponentti :vaaka,:asetukset {:rivita? \"false\"},:lapset []}]"))))
  (is (= [[:tuntematon-arvo "/puu/0/asetukset/tyyli"]]
         (koodit (dokumentti "[{:komponentti :tekstirooli,:asetukset {:teksti \"x\",:tyyli :iso},:lapset []}]")))))

(deftest tekstirooli-vaatii-tekstin
  (is (= [[:puuttuu "/puu/0/asetukset/teksti"]]
         (koodit (dokumentti "[{:komponentti :tekstirooli,:asetukset {:vari :virhe},:lapset []}]")))))

(deftest lomake-ei-ota-EDN:ssä-funktiota-tai-id-asetusta
  (is (= [[:tuntematon-asetus "/puu/0/asetukset/submit-fn"]]
         (koodit (dokumentti "[{:komponentti :lomake,:asetukset {:data-cy \"a\",:submit-fn \"x\"},:lapset []}]"))))
  (is (= [[:tuntematon-asetus "/puu/0/asetukset/id"]]
         (koodit (dokumentti "[{:komponentti :lomake,:asetukset {:id \"a\",:data-cy \"a\"},:lapset []}]")))))

(deftest tekstirooli-ei-ota-asetusta-joka-ei-ole-design-markerissa
  (is (= [[:tuntematon-asetus "/puu/0/asetukset/elementti"]]
         (koodit (dokumentti "[{:komponentti :tekstirooli,:asetukset {:teksti \"x\",:elementti \"rivi\"},:lapset []}]")))))

(deftest lomake-ei-kelpaa-lomakkeen-lapsena
  (is (= [[:vanhempi-ei-sallittu "/puu/0/lapset/0/komponentti"]]
         (koodit (dokumentti "[{:komponentti :lomake,:asetukset {:data-cy \"a\"},:lapset [{:komponentti :lomake,:asetukset {:data-cy \"b\"},:lapset []}]}]")))))

;; Task 04: laajennetut turvalliset komponentit (sailio, ruudukko, suodatinrivi, toimintoryhma, nappi)

(def ^:private sailio-ruudukko-nappi-edn
  (dokumentti
    (str "[{:komponentti :sailio,:asetukset {:leveys :keski,:keskita? true},"
      ":lapset [{:komponentti :ruudukko,:asetukset {:vali :pieni},"
      ":lapset [{:komponentti :toimintoryhma,:asetukset {:data-cy \"toiminnot\"},"
      ":lapset [{:komponentti :nappi,:asetukset {:teksti \"Tallenna\",:variantti :ensisijainen,"
      ":disabled false},:lapset []}]}]}]}]")))

(deftest sailio-ruudukko-nappi-kulkevat-EDN-polun-ilman-virheita
  (let [{:keys [virheet puu]} (ds/tarkista sailio-ruudukko-nappi-edn)]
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

(deftest nappi-ei-ota-EDN:ssä-toimintoa-eika-sailio-vaaralla-vanhemmalla
  (is (= [[:tuntematon-asetus "/puu/0/lapset/0/asetukset/toiminto"]]
         (koodit (dokumentti "[{:komponentti :sailio,:asetukset {},:lapset [{:komponentti :nappi,:asetukset {:teksti \"x\",:toiminto \"y\"},:lapset []}]}]"))))
  (is (= [[:vanhempi-ei-sallittu "/puu/0/lapset/0/komponentti"]]
         (koodit (dokumentti "[{:komponentti :vaaka,:asetukset {},:lapset [{:komponentti :sailio,:asetukset {},:lapset []}]}]")))))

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
      (is (contains? (get kuvaus :x) :oletus))
      (is (nil? (get-in kuvaus [:x :oletus]))))
    (testing "järjestys ja kanoniset sidonnat säilyvät"
      (is (= [:a :b :c] (get-in kuvaus [:x :arvot])))
      (is (= {:a :t-a :b :puuttuva} (get-in kuvaus [:x :sidonnat]))))
    (testing "arvo ilman sidontaa on raportissa"
      (is (= [:c] (get-in kuvaus [:x :sidonnatPuuttuvat]))))
    (testing "sidonta tuntemattomaan tokeniin on nimettynä rajana"
      (is (= [:puuttuva] (get-in kuvaus [:x :tuntemattomatTokenit]))))
    (testing "sidonnaton sanasto raportoi kaikki arvot puuttuviksi"
      (is (= [:k :l] (get-in kuvaus [:y :sidonnatPuuttuvat]))))
    (testing "täysin sidotussa sanastossa raportti on tyhjä"
      (is (= [] (get-in kuvaus [:z :sidonnatPuuttuvat])))
      (is (= [] (get-in kuvaus [:z :tuntemattomatTokenit]))))))

(deftest katalogin-sanastot-kertovat-puuttuvat-tokenisidonnat
  (let [savy (get-in (ds/katalogi) [:sanastot :savy])]
    (is (= [:ei :info :onnistui :varoitus :virhe] (get savy :sidonnatPuuttuvat)) "savy-sävyt ilman tokenisidontaa näkyvät nimettyinä")
    (is (= [] (get savy :tuntemattomatTokenit)))))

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
  (let [sanastot (get (ds/katalogi) :sanastot)
        kaytossa (ds/sanastojen-kayttosidonnat rekisteri/komponentit)]
    (testing "kaikki rekisterin käyttämät sanastot ovat katalogissa, myös ei-design-komponenttien"
      (is (= kaytossa (set (keys sanastot)))))
    (testing "sisäkkäisesti käytetyt sanastot ovat mukana"
      (is (contains? sanastot :merkki-muoto))
      (is (contains? sanastot :ikoni)))
    (testing "omistaja viedään jokaiselle sanastolle"
      (is (= :jaettu (get-in sanastot [:vali :omistaja])))
      (is (= :merkki (get-in sanastot [:merkki-muoto :omistaja]))))
    (testing "nil-oletus viedään nullina eikä kadota avainta"
      (is (contains? (get sanastot :ikoni) :oletus))
      (is (nil? (get-in sanastot [:ikoni :oletus]))))
    (testing "vali-sanasto kattaa seitsemän askelta"
      (is (= [:minimi :pieni :keskipieni :keski :suuri :erittain-suuri :valtava] (get-in sanastot [:vali :arvot])))
      (is (= :keski (get-in sanastot [:vali :oletus])))
      (is (= {:minimi :vali-minimi :pieni :vali-pieni :keskipieni :vali-keskipieni :keski :vali-keski
              :suuri :vali-suuri :erittain-suuri :vali-erittain-suuri :valtava :vali-valtava}
             (get-in sanastot [:vali :sidonnat]))))
    (testing "ilman sidontaa olevat arvot raportoituvat"
      (is (= [:ei :info :onnistui :varoitus :virhe] (get-in sanastot [:savy :sidonnatPuuttuvat]))))
    (testing "kaikki rekisterin sanastot ovat tunnettuja"
      (doseq [id kaytossa]
        (is (contains? sanasto/sanastot id) (str "tuntematon sanasto " id))))))

;; ---------------------------------------------------------------------------
;; Tietolista: rekisterin :alkio/:avaimet -kuvaus EDN -> tarkista -> simulaattori

(deftest tietolista-rivit-kulkevat-EDN-simulaattori-polun
  (let [tulos (ds/tarkista (dokumentti "[{:komponentti :tietolista,:asetukset {:rivit [{:otsikko \"Otsikko 1\",:arvo \"Arvo 1\",:sisennys :pieni,:korostettu? true}]}}]"))]
    (is (= [] (:virheet tulos)))
    (is (= [{:komponentti :tietolista
             :asetukset {:rivit [{:otsikko "Otsikko 1" :arvo "Arvo 1" :sisennys :pieni :korostettu? true}]}}]
           (:puu tulos)))
    (is (= [] (simulaattori/koneelliset-virheet (:puu tulos))))))

(deftest tietolista-virheellinen-sisainen-alkio-saa-polun
  (testing "puuttuva pakollinen kenttä"
    (is (= [[:puuttuu "/puu/0/asetukset/rivit/0/otsikko"]]
           (koodit (dokumentti "[{:komponentti :tietolista,:asetukset {:rivit [{:arvo \"Arvo 1\"}]}}]")))))
  (testing "tuntematon sisennys-arvo"
    (is (= [[:tuntematon-arvo "/puu/0/asetukset/rivit/0/sisennys"]]
           (koodit (dokumentti "[{:komponentti :tietolista,:asetukset {:rivit [{:otsikko \"a\",:arvo \"b\",:sisennys :vaara}]}}]")))))
  (testing "toinen rivi puuttuu arvo"
    (is (= [[:puuttuu "/puu/0/asetukset/rivit/1/arvo"]]
           (koodit (dokumentti "[{:komponentti :tietolista,:asetukset {:rivit [{:otsikko \"a\",:arvo \"b\"},{:otsikko \"c\"}]}}]")))))
  (testing "otsikko ei ole EDN:ssä olio (hiccup ei ole sallittu)"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit/0/otsikko"]]
           (koodit (dokumentti "[{:komponentti :tietolista,:asetukset {:rivit [{:otsikko {:x 1},:arvo \"b\"}]}}]")))))
  (testing "tuntematon rivikohtainen avain"
    (is (= [[:tuntematon-asetus "/puu/0/asetukset/rivit/0/x"]]
           (koodit (dokumentti "[{:komponentti :tietolista,:asetukset {:rivit [{:otsikko \"a\",:arvo \"b\",:x 1}]}}]")))))
  (testing "boolean-kenttä ei hyväksy merkkijonoa"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit/0/korostettu?"]]
           (koodit (dokumentti "[{:komponentti :tietolista,:asetukset {:rivit [{:otsikko \"a\",:arvo \"b\",:korostettu? \"kylla\"}]}}]"))))))

(deftest tietolista-nullit-ja-suojatut-arvot-hylataan-polulla
  (testing "null sisäkkäisessä kentässä hylätään yhdellä virheellä"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit/0/otsikko"]]
           (koodit (dokumentti "[{:komponentti :tietolista,:asetukset {:rivit [{:otsikko nil,:arvo \"b\"}]}}]"))))
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit/0/sisennys"]]
           (koodit (dokumentti "[{:komponentti :tietolista,:asetukset {:rivit [{:otsikko \"a\",:arvo \"b\",:sisennys nil}]}}]")))))
  (testing "arvo ei voi olla olio (muu-tyyppi rajataan EDN-merkkijonoksi)"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit/0/arvo"]]
           (koodit (dokumentti "[{:komponentti :tietolista,:asetukset {:rivit [{:otsikko \"a\",:arvo {:x 1}}]}}]")))))
  (testing "rivit pitää olla taulukko"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit"]]
           (koodit (dokumentti "[{:komponentti :tietolista,:asetukset {:rivit \"x\"}}]"))))))

(deftest tietolista-edn-kierros-sailyy
  (let [edn "[{:komponentti :tietolista,:asetukset {:rivit [{:otsikko \"Otsikko 1\",:arvo \"Arvo 1\",:sisennys :pieni,:korostettu? true},{:otsikko \"Otsikko 2\",:arvo \"Arvo 2\"}]}}]"
        tulos (ds/tarkista (dokumentti edn))]
    (is (= [] (:virheet tulos)))
    (is (= [{:komponentti :tietolista
             :asetukset {:rivit [{:otsikko "Otsikko 1" :arvo "Arvo 1" :sisennys :pieni :korostettu? true}
                                 {:otsikko "Otsikko 2" :arvo "Arvo 2"}]}}]
           (:puu tulos)))
    (is (= [] (simulaattori/koneelliset-virheet (:puu tulos))))
    (is (= (:puu tulos) (:arvo (ds/lue-edn (pr-str (:puu tulos))))))))

(deftest tietolista-nil-arvo-jattaa-rivin-pois
  (let [tulos (ds/tarkista (dokumentti "[{:komponentti :tietolista,:asetukset {:rivit [{:otsikko \"Otsikko 1\",:arvo nil},{:otsikko \"Otsikko 2\",:arvo \"Arvo 2\"}]}}]"))]
    (is (= [] (:virheet tulos)) "rekisterin mukaan nil-arvoinen rivi on sallittu ja jätetään pois")
    (is (= [] (simulaattori/koneelliset-virheet (:puu tulos))))
    (is (contains? (get-in (:puu tulos) [0 :asetukset :rivit 0]) :arvo))
    (is (nil? (get-in (:puu tulos) [0 :asetukset :rivit 0 :arvo])))))

(def ^:private muokkausgrid-edn
  (str "[{:komponentti :pino,:lapset [{:komponentti :muokkausgrid,"
    ":asetukset {:otsikko \"Arvot\","
    ":sarakkeet [{:nimi :hoitokausi,:otsikko \"Hoitokausi\",:tyyppi :numero,:muokattava? false},"
    "{:nimi :selite,:otsikko \"Selite\",:tyyppi :string}],"
    ":rivit [{:id 1,:hoitokausi 2023,:selite \"Arvo 1\"}]}}]}]"))

(deftest muokkausgrid-rivit-kulkevat-EDN-simulaattori-polun
  (let [tulos (ds/tarkista (dokumentti muokkausgrid-edn))]
    (is (= [] (:virheet tulos)))
    (is (= [{:komponentti :pino
             :lapset [{:komponentti :muokkausgrid
                       :asetukset {:otsikko "Arvot"
                                   :sarakkeet [{:nimi :hoitokausi :otsikko "Hoitokausi" :tyyppi :numero :muokattava? false}
                                               {:nimi :selite :otsikko "Selite" :tyyppi :string}]
                                   :rivit [{:id 1 :hoitokausi 2023 :selite "Arvo 1"}]}}]}]
           (:puu tulos)))
    (is (= [] (simulaattori/koneelliset-virheet (:puu tulos))))))

(deftest muokkausgridin-tuntemattoman-kentan-nil-varoittaa
  (let [tarkista (fn [arvo]
                   (ds/tarkista (dokumentti (str/replace muokkausgrid-edn
                                              ":selite \"Arvo 1\"}"
                                              (str ":selite \"Arvo 1\",:muu " arvo "}")))))
        tulos (tarkista "nil")]
    (is (empty? (:virheet tulos)))
    (is (some #(= :tyhja-tuntematon-kentta (:koodi %)) (:varoitukset tulos)))
    (is (seq (:virheet (tarkista "1"))))))

(deftest muokkausgridin-toistuva-tunniste-varoittaa
  (let [edn (str/replace muokkausgrid-edn
              ":rivit [{:id 1,:hoitokausi 2023,:selite \"Arvo 1\"}]"
              ":rivit [{:id 1,:hoitokausi 2023,:selite \"Arvo 1\"} {:id 1,:hoitokausi 2024,:selite \"Arvo 2\"}]")
        tulos (ds/tarkista (dokumentti edn))]
    (is (empty? (:virheet tulos)))
    (is (= [[:paallekkainen-tunniste "/puu/0/lapset/0/asetukset/rivit/1/id"]]
           (mapv (juxt :koodi :polku) (:varoitukset tulos))))
    (is (str/includes? (:viesti (first (:varoitukset tulos))) "rivi voi jäädä pois"))))

(deftest muokkausgridin-erimuotoiset-samat-tunnisteet-varoittavat
  (let [edn (str/replace muokkausgrid-edn
              ":rivit [{:id 1,:hoitokausi 2023,:selite \"Arvo 1\"}]"
              ":rivit [{:id 1,:hoitokausi 2023,:selite \"A\"} {:id 1.0,:hoitokausi 2024,:selite \"B\"}]")
        tulos (ds/tarkista (dokumentti edn))]
    (is (empty? (:virheet tulos)))
    (is (some #(= :paallekkainen-tunniste (:koodi %)) (:varoitukset tulos)))))

(deftest muokkausgridin-samanlaiset-toistuvat-sarakkeet-varoittavat
  (let [tarkista (fn [tyyppi]
                   (ds/tarkista (dokumentti
                                  (str/replace muokkausgrid-edn
                                    "{:nimi :selite,:otsikko \"Selite\",:tyyppi :string}"
                                    (str "{:nimi :selite,:otsikko \"Selite\",:tyyppi :string},"
                                      "{:nimi :selite,:otsikko \"Toinen\",:tyyppi " tyyppi "}")))))
        tulos (tarkista ":string")]
    (is (empty? (:virheet tulos)))
    (is (some #(= :paallekkainen-sarake (:koodi %)) (:varoitukset tulos)))
    (is (seq (:virheet (tarkista ":numero"))))))

(deftest muokkausgridin-tunnistesarakkeen-tyyppiristiriita-varoittaa
  (let [edn (str/replace muokkausgrid-edn
              "{:nimi :selite,:otsikko \"Selite\",:tyyppi :string}"
              "{:nimi :id,:otsikko \"Tunniste\",:tyyppi :string},{:nimi :selite,:otsikko \"Selite\",:tyyppi :string}")
        tulos (ds/tarkista (dokumentti edn))]
    (is (empty? (:virheet tulos)))
    (is (some #(= :tunnisteen-tyyppiristiriita (:koodi %)) (:varoitukset tulos)))))

(deftest muokkausgrid-virheelliset-rivit-saavat-polun
  (testing "tuntematon sarakeavain riviltä"
    (is (= [[:tuntematon-arvo "/puu/0/lapset/0/asetukset/rivit/0/muu"]]
           (koodit (dokumentti (str/replace muokkausgrid-edn ":selite \"Arvo 1\"}" ":muu \"x\"}"))))))
  (testing "numerosarakkeeseen merkkijono"
    (is (= [[:vaara-tyyppi "/puu/0/lapset/0/asetukset/rivit/0/hoitokausi"]]
           (koodit (dokumentti (str/replace muokkausgrid-edn ":hoitokausi 2023" ":hoitokausi \"2023\"")))))))

(def ^:private tabs-edn
  (str "[{:komponentti :tabs,:asetukset {:valilehdet ["
    "{:otsikko \"Otsikko 1\",:teksti \"Arvo 1\"},"
    "{:otsikko \"Otsikko 2\",:teksti \"Arvo 2\"}]}}]"))

(deftest tabs-valilehdet-kulkevat-EDN-simulaattori-polun
  (let [tulos (ds/tarkista (dokumentti tabs-edn))]
    (is (= [] (:virheet tulos)))
    (is (= [{:komponentti :tabs
             :asetukset {:valilehdet [{:otsikko "Otsikko 1" :teksti "Arvo 1"}
                                      {:otsikko "Otsikko 2" :teksti "Arvo 2"}]}}]
           (:puu tulos)))
    (is (= [] (simulaattori/koneelliset-virheet (:puu tulos))))
    (is (= (:puu tulos) (:arvo (ds/lue-edn (pr-str (:puu tulos))))))))

(deftest tabs-virheelliset-valilehdet-saavat-polun
  (testing "puuttuva teksti"
    (is (= [[:puuttuu "/puu/0/asetukset/valilehdet/0/teksti"]]
           (koodit (dokumentti "[{:komponentti :tabs,:asetukset {:valilehdet [{:otsikko \"Otsikko 1\"}]}}]")))))
  (testing "tuntematon välilehden avain"
    (is (= [[:tuntematon-asetus "/puu/0/asetukset/valilehdet/1/x"]]
           (koodit (dokumentti (str/replace tabs-edn ":teksti \"Arvo 2\"" ":teksti \"Arvo 2\",:x 1"))))))
  (testing "hiccup-otsikko ei ole sallittu EDN:ssä"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/valilehdet/0/otsikko"]]
           (koodit (dokumentti "[{:komponentti :tabs,:asetukset {:valilehdet [{:otsikko [\"p\",\"x\"],:teksti \"Arvo 1\"}]}}]")))))
  (testing "funktiomainen on-change ei ole sallittu"
    (is (= [[:tuntematon-asetus "/puu/0/asetukset/on-change"]]
           (koodit (dokumentti "[{:komponentti :tabs,:asetukset {:on-change \"x\",:valilehdet []}}]"))))))

(def ^:private perusgrid-edn
  (str "[{:komponentti :perusgrid,:asetukset {:otsikko \"Maarat\","
    ":sarakkeet [{:nimi :nimi,:otsikko \"Nimi\",:leveys 2},"
    "{:nimi :maara,:otsikko \"Maara\",:leveys 1,:tyyppi :numero}],"
    ":rivit [{:id 1,:nimi \"Arvo 1\",:maara 10}]}}]"))

(deftest perusgridin-otsikko-ja-yhteenvetorivit
  (let [tarkista-rivit (fn [rivit]
                         (:virheet
                          (ds/tarkista
                            (pr-str {:formaattiversio "1.0.0"
                                     :puu [{:komponentti :perusgrid
                                            :asetukset {:sarakkeet [{:nimi :nimi :otsikko "Nimi"}
                                                                    {:nimi :maara :otsikko "Määrä" :tyyppi :numero}]
                                                        :rivit rivit}}]}))))]
    (testing "otsikko ja yhteenveto voidaan esittää datarivien rinnalla"
      (let [rivit [{:rivityyppi :otsikko :teksti "Ryhmä"}
                   {:id 1 :nimi "A" :maara 2}
                   {:id :yhteensa :rivityyppi :yhteenveto :nimi "Yhteensä" :maara 2}]
            puu [{:komponentti :perusgrid
                  :asetukset {:sarakkeet [{:nimi :nimi :otsikko "Nimi"}
                                          {:nimi :maara :otsikko "Määrä" :tyyppi :numero}]
                              :rivit rivit}}]]
        (is (empty? (tarkista-rivit rivit)))
        (is (empty? (simulaattori/koneelliset-virheet puu)))))
    (testing "rivityypit eivät salli toistensa kenttiä tai virheellisiä arvoja"
      (doseq [rivit [[{:rivityyppi :otsikko}]
                     [{:rivityyppi :otsikko :teksti nil}]
                     [{:rivityyppi :otsikko :teksti "  "}]
                     [{:rivityyppi :otsikko :teksti "A" :maara 1}]
                     [{:rivityyppi :otsikko :teksti "A" :muu nil}]
                     [{:rivityyppi :muu :teksti "A"}]
                     [{:rivityyppi nil :teksti "A"}]
                     [{:id nil :rivityyppi :yhteenveto}]
                     [{:id :x :nimi "Datarivi"}]
                     [{:id :x :rivityyppi :yhteenveto :maara "2"}]
                     [{:id :x :rivityyppi :yhteenveto :muu 1}]]]
        (is (seq (tarkista-rivit rivit)) (pr-str rivit))))))

(deftest katalogi-kuvaa-perusgridin-nimien-ja-rivien-rajaukset
  (let [k (ds/katalogi)
        grid (get-in k [:komponentit (indeksi k :perusgrid)])
        kielletyt (set (get-in grid [:asetukset :sarakkeet :alkio :avaimet :nimi :kielletytArvot]))]
    (is (contains? kielletyt :oikealle?))
    (is (contains? kielletyt :yhteenveto))
    (is (not (contains? kielletyt :nimi)))
    (is (= :id (get-in grid [:asetukset :rivit :yksilollinenAvain])))))

(deftest perusgridin-tuntemattoman-kentan-nil-on-varoitus
  (let [tarkista-arvolla (fn [arvo]
                           (ds/tarkista (dokumentti (str/replace perusgrid-edn ":maara 10}"
                                                      (str ":maara 10,:muu " arvo "}")))))
        tulos (tarkista-arvolla "nil")]
    (is (empty? (:virheet tulos)))
    (is (= [[:tyhja-tuntematon-kentta "/puu/0/asetukset/rivit/0/muu"]]
           (mapv (juxt :koodi :polku) (:varoitukset tulos))))
    (is (seq (:virheet (tarkista-arvolla "1"))))))

(deftest perusgridin-toistuva-tunniste-on-varoitus
  (let [teksti (str/replace perusgrid-edn ":rivit [{:id 1,:nimi \"Arvo 1\",:maara 10}]"
                 ":rivit [{:id 1,:nimi \"A\",:maara 1} {:id 1,:nimi \"B\",:maara 2}]")
        tulos (ds/tarkista (dokumentti teksti))]
    (is (empty? (:virheet tulos)))
    (is (= [[:toistuva-tunniste "/puu/0/asetukset/rivit/1/id"]]
           (mapv (juxt :koodi :polku) (:varoitukset tulos))))
    (is (seq (:virheet (ds/tarkista (dokumentti "[{:komponentti :pino :asetukset {:vali #=(+ 1 2)}}]")))))))

(deftest perusgridin-toistuvat-numeeriset-tunnisteet-varoittavat
  (doseq [[eka toka] [["1" "1"] ["1" "1.0"] ["0" "-0.0"]]]
    (let [teksti (str/replace perusgrid-edn ":rivit [{:id 1,:nimi \"Arvo 1\",:maara 10}]"
                   (str ":rivit [{:id " eka ",:nimi \"A\",:maara 1} {:id " toka ",:nimi \"B\",:maara 2}]"))
          tulos (ds/tarkista (dokumentti teksti))]
      (is (empty? (:virheet tulos)) (str eka " " toka))
      (is (some #{[:toistuva-tunniste "/puu/0/asetukset/rivit/1/id"]}
            (map (juxt :koodi :polku) (:varoitukset tulos)))
        (str eka " " toka)))))

(deftest perusgridin-toistuva-sarake-varoittaa-jos-tyyppi-on-sama
  (let [tarkista (fn [tyyppi]
                   (ds/tarkista (pr-str {:formaattiversio "1.0.0"
                                         :puu [{:komponentti :perusgrid
                                                :asetukset {:sarakkeet [{:nimi :arvo :otsikko "Arvo" :tyyppi :string}
                                                                        {:nimi :arvo :otsikko "Toinen" :tyyppi tyyppi}]
                                                            :rivit [{:id 1 :arvo "teksti"}]}}]})))
        tulos (tarkista :string)]
    (is (empty? (:virheet tulos)))
    (is (some #{[:paallekkainen-sarake "/puu/0/asetukset/sarakkeet/1/nimi"]}
          (map (juxt :koodi :polku) (:varoitukset tulos))))
    (is (seq (:virheet (tarkista :numero))))))

(deftest perusgridin-varattu-sarakenimi-varoittaa
  (let [teksti (pr-str {:formaattiversio "1.0.0"
                        :puu [{:komponentti :perusgrid
                               :asetukset {:sarakkeet [{:nimi :oikealle? :otsikko "Arvo"}]
                                           :rivit []}}]})
        tulos (ds/tarkista teksti)]
    (is (empty? (:virheet tulos)))
    (is (= [[:varattu-sarakenimi "/puu/0/asetukset/sarakkeet/0/nimi"]]
           (mapv (juxt :koodi :polku) (:varoitukset tulos))))))

(deftest perusgridin-varatut-riviavaimet-eivat-ole-sarakenimia
  (let [dokumentti-sarakkeella (fn [avain rivi]
                                 (pr-str {:formaattiversio "1.0.0"
                                          :puu [{:komponentti :perusgrid
                                                 :asetukset {:sarakkeet [{:nimi avain :otsikko "Arvo"}]
                                                             :rivit rivi}}]}))]
    (doseq [avain [:rivityyppi :colspan :oikealle? :yhteenveto :yhteenveto-vayla
                   :korosta :korosta-hennosti :korosta-harmaa :himmennetty :valkoinen
                   :lihavoi :rivin-luokka :isanta-rivin-id :poistettu :koskematon]]
      (testing (str avain)
        (if (= :rivin-luokka avain)
          (is (seq (koodit (dokumentti-sarakkeella avain []))))
          (is (some #{[:varattu-sarakenimi "/puu/0/asetukset/sarakkeet/0/nimi"]}
                (map (juxt :koodi :polku) (:varoitukset (ds/tarkista (dokumentti-sarakkeella avain [])))))))
        (let [tulos (ds/tarkista (dokumentti-sarakkeella avain [(assoc {:id 1} avain 42)]))]
          (is (or (seq (:virheet tulos)) (seq (:varoitukset tulos)))))
        (is (some #{[:tuntematon-arvo (str "/puu/0/asetukset/rivit/0/" (name avain))]}
              (koodit (dokumentti-sarakkeella :nimi [(assoc {:id 1 :nimi "Arvo"} avain 42)]))))))
    (is (seq (koodit (dokumentti-sarakkeella :rivin-luokka [{:id 1 :rivin-luokka "mielivaltainen-luokka"}]))))
    (doseq [avain [:nimi :teksti :id]]
      (is (= [] (koodit (dokumentti-sarakkeella avain [(assoc {:id 1} avain (if (= avain :id) 1 "Arvo"))])))
        (str avain)))))

(deftest perusgridin-tunnistesarakkeen-tyyppiristiriita-on-varoitus
  (let [puu [{:komponentti :perusgrid
              :asetukset {:sarakkeet [{:nimi :id :otsikko "Id" :tyyppi :string}]
                          :rivit [{:id 1}]}}]
        tulos (ds/tarkista (pr-str {:formaattiversio "1.0.0" :puu puu}))]
    (is (empty? (:virheet tulos)))
    (is (= [[:tunnisteen-tyyppiristiriita "/puu/0/asetukset/rivit/0/id"]]
           (mapv (juxt :koodi :polku) (:varoitukset tulos))))))

(deftest perusgridin-saraketyyppi-koskee-myos-toistuvia-sarakkeita
  (let [tarkista (fn [sarakkeet rivit]
                   (koodit (pr-str {:formaattiversio "1.0.0"
                                    :puu [{:komponentti :perusgrid
                                           :asetukset {:sarakkeet sarakkeet :rivit rivit}}]})))]
    (is (empty? (tarkista [{:nimi :id :otsikko "Id" :tyyppi :numero}]
                  [{:id :yhteensa :rivityyppi :yhteenveto}])))
    (is (empty? (tarkista [{:nimi :id :otsikko "Id" :tyyppi :string}] [{:id 1}])))
    (is (some #{[:vaara-tyyppi "/puu/0/asetukset/rivit/0/x"]}
          (tarkista [{:nimi :x :otsikko "A" :tyyppi :string}
                     {:nimi :x :otsikko "B" :tyyppi :numero}]
            [{:id 1 :x "abc"}])))
    (is (empty? (tarkista [{:nimi :x :otsikko "A" :tyyppi :string}
                           {:nimi :x :otsikko "B" :tyyppi :string}]
                  [{:id 1 :x "abc"}])))))

(deftest perusgridin-solu-on-rekisteroity
  (let [solulla #(dokumentti (str/replace perusgrid-edn ":nimi :nimi,:otsikko \"Nimi\"" (str ":nimi :nimi,:otsikko \"Nimi\",:solu " %)))]
    (doseq [arvo [":linkki" ":tila-indikaattori"]]
      (is (= [] (koodit (solulla arvo))) arvo))
    (doseq [arvo [":muu" "\"linkki\"" "[:div \"x\"]"]]
      (is (seq (koodit (solulla arvo))) arvo))))

(deftest perusgridin-tunniste-on-id
  (let [tunnisteella #(dokumentti (str/replace perusgrid-edn ":otsikko \"Maarat\"" (str ":otsikko \"Maarat\",:tunniste " %)))]
    (is (= [] (koodit (tunnisteella ":id"))))
    (doseq [arvo [":muu" "\"id\"" "nil"]]
      (is (seq (koodit (tunnisteella arvo))) arvo))))

(deftest perusgridin-suuri-sivukoko-on-varoitus
  (let [dokumentti-sivutuksella #(dokumentti (str/replace perusgrid-edn ":otsikko \"Maarat\"" (str ":otsikko \"Maarat\",:sivuta " %)))
        tulos (ds/tarkista (dokumentti-sivutuksella "9001"))]
    (is (empty? (:virheet tulos)))
    (is (= [[:suuri-sivukoko "/puu/0/asetukset/sivuta"]]
           (mapv (juxt :koodi :polku) (:varoitukset tulos))))
    (is (seq (:virheet (ds/tarkista (dokumentti-sivutuksella "1.5")))))))

(deftest perusgridin-sivutus-kuuluu-design-sopimukseen
  (let [katalogi (ds/katalogi)
        perusgrid (nth (:komponentit katalogi) (indeksi katalogi :perusgrid))
        dokumentti-sivutuksella #(dokumentti (str/replace perusgrid-edn ":otsikko \"Maarat\"" (str ":otsikko \"Maarat\",:sivuta " %)))]
    (is (contains? (:asetukset perusgrid) :sivuta))
    (doseq [arvo ["1" "2" "4.0" "9000"]]
      (is (= [] (koodit (dokumentti-sivutuksella arvo))) arvo))
    (doseq [arvo ["0" "-1" "1.5" "nil"]]
      (is (seq (koodit (dokumentti-sivutuksella arvo))) arvo))))

(deftest perusgrid-rivit-kulkevat-EDN-simulaattori-polun
  (let [tulos (ds/tarkista (dokumentti perusgrid-edn))]
    (is (= [] (:virheet tulos)))
    (is (= [{:komponentti :perusgrid
             :asetukset {:otsikko "Maarat"
                         :sarakkeet [{:nimi :nimi :otsikko "Nimi" :leveys 2}
                                     {:nimi :maara :otsikko "Maara" :leveys 1 :tyyppi :numero}]
                         :rivit [{:id 1 :nimi "Arvo 1" :maara 10}]}}]
           (:puu tulos)))
    (is (= [] (simulaattori/koneelliset-virheet (:puu tulos))))
    (is (= (:puu tulos) (:arvo (ds/lue-edn (pr-str (:puu tulos))))))))

(deftest perusgrid-virheelliset-rivit-saavat-polun
  (testing "numerosarakkeeseen merkkijono"
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit/0/maara"]]
           (koodit (dokumentti (str/replace perusgrid-edn ":maara 10" ":maara \"10\""))))))
  (testing "sarakkeeseen ilman tyyppiä sallitaan merkkijono tai numero, mutta ei hiccupia"
    (is (= [] (koodit (dokumentti (str/replace perusgrid-edn ":nimi \"Arvo 1\"" ":nimi 5")))))
    (is (= [[:vaara-tyyppi "/puu/0/asetukset/rivit/0/nimi"]]
           (koodit (dokumentti (str/replace perusgrid-edn ":nimi \"Arvo 1\"" ":nimi [:div \"x\"]"))))))
  (testing "tuntematon sarakeavain"
    (is (= [[:tuntematon-arvo "/puu/0/asetukset/rivit/0/x"]]
           (koodit (dokumentti (str/replace perusgrid-edn ":maara 10" ":maara 10,:x 1"))))))
  (testing "otsikkoriviltä vaaditaan teksti"
    (is (some #{[:puuttuu "/puu/0/asetukset/rivit/0/teksti"]}
          (koodit (dokumentti (str/replace perusgrid-edn "{:id 1," "{:rivityyppi :otsikko,:id 1,"))))))
  (testing "vetolaatikko on funktio- tai muu-tyyppinen eikä sisälly sopimukseen"
    (is (= [[:tuntematon-asetus "/puu/0/asetukset/vetolaatikko"]]
           (koodit (dokumentti (str/replace perusgrid-edn ":otsikko \"Maarat\"" ":otsikko \"Maarat\",:vetolaatikko \"rivin-tiedot\"")))))))

(deftest design-kattavuus-on-rekisterista-kaksisuuntainen
  (let [k (ds/katalogi)]
    (testing "katalogin designTuki vastaa rekisterin :design-sopimus-merkintää kaikissa komponenteissa"
      (doseq [komponentti rekisteri/komponentit]
        (is (= (boolean (:design-sopimus komponentti))
               (get (nth (get k :komponentit) (indeksi k (:id komponentti))) :designTuki)))))
    (testing "design-tuettu asetus on olemassa rekisterissä eikä ole koskaan serialisoitumaton tyyppi"
      (doseq [komponentti (filter :design-sopimus rekisteri/komponentit)
              :let [design (get-in komponentti [:design-sopimus :asetukset])
                    poissuljetut (set (map first (ds/poissuljetut-asetukset komponentti)))]]
        (is (every? #(contains? (rekisteri/simulaattori-asetukset komponentti) %) (keys design)))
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
