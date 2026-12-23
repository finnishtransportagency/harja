(ns harja.ui.perus.esimerkkisivut-test
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [harja.ui.perus.esimerkkisivut :as esimerkkisivut]
            [harja.ui.perus.simulaattori :as simulaattori]))

(deftest esimerkkisivut-latautuvat
  (is (seq esimerkkisivut/esimerkkisivut)))

(deftest esimerkkisivujen-id-t-ovat-yksilollisia
  (let [idt (map :id esimerkkisivut/esimerkkisivut)]
    (is (= (count idt) (count (set idt))))))

(deftest jokaisella-esimerkkisivulla-on-kuvaus-ja-kelvollinen-puu
  (doseq [{:keys [id nimi kuvaus puu]} esimerkkisivut/esimerkkisivut]
    (testing (str id)
      (is (keyword? id))
      (is (not (str/blank? nimi)) "nimi puuttuu")
      (is (not (str/blank? kuvaus)) "kuvaus puuttuu")
      (is (seq puu) "puu puuttuu")
      (is (empty? (simulaattori/virheet puu))
          "esimerkkisivun puun pitää läpäistä simulaattorin validointi"))))

(deftest hae-palauttaa-esimerkkisivun-id-lla
  (is (= :listaussivu (:id (esimerkkisivut/hae :listaussivu))))
  (is (nil? (esimerkkisivut/hae :ei-ole))))

(deftest esimerkkisivut-ryhmitellaan-metadataan
  (let [ryhmat (esimerkkisivut/ryhmittele)]
    (is (= [:perusesimerkit :pilottisivut] (mapv :id ryhmat)))
    (is (= (set (map :id esimerkkisivut/esimerkkisivut))
           (set (map :id (mapcat :komponentit ryhmat)))))
    (doseq [{:keys [id komponentit]} ryhmat]
      (is (every? #(= (= id :pilottisivut) (boolean (:pilottisivu %)))
            komponentit)
          (str id " on ryhmitelty pilottimetadatan perusteella")))))

(deftest esimerkkisivut-eivat-kayta-poistettua-valintaryhmaa
  (doseq [{:keys [id puu]} esimerkkisivut/esimerkkisivut]
    (testing (str id)
      (is (not-any? #(= :valintaryhma (:komponentti %))
            (tree-seq coll? seq puu))))))

(deftest tuotantosivujen-pilottiesimerkit-ovat-kuvattuna
  (let [pilottisivut (->> esimerkkisivut/esimerkkisivut
                         (filter :pilottisivu)
                         (map #(select-keys % [:id :pilottisivu]))
                         set)]
    (is (= #{{:id :pilotti-tarjoushinnat
              :pilottisivu {:tyyppi :listaus :lahde "src/cljs/harja/views/hallinta/tarjoushinnat.cljs" :less "dev-resources/less/pages/tarjoushinnat.less"}}
             {:id :pilotti-kulujen-kirjaus
              :pilottisivu {:tyyppi :lomake :lahde "src/cljs/harja/views/urakka/kulut/kululomake.cljs" :less "dev-resources/less/pages/kulujenkirjaus.less"}}
             {:id :pilotti-urakoiden-tilanne
              :pilottisivu {:tyyppi :yhteenveto :lahde "src/cljs/harja/views/urakkatilanne/kojelauta.cljs" :less "dev-resources/less/pages/kojelauta.less"}}
             {:id :pilotti-tilannekuva
              :pilottisivu {:tyyppi :kartta-paneeli :lahde "src/cljs/harja/views/tilannekuva/tilannekuva.cljs" :less "dev-resources/less/pages/tilannekuva.less"}}
             {:id :pilotti-paallystysilmoitus
              :pilottisivu {:tyyppi :laaja-lomake :lahde "src/cljs/harja/views/urakka/pot2/pot2_lomake.cljs" :less "dev-resources/less/pages/paallystys_ja_paikkaus.less"}}
             {:id :pilotti-tyomaapaivakirja
              :pilottisivu {:tyyppi :asiakirja :lahde "src/cljs/harja/views/urakka/tyomaapaivakirja/paivakirja.cljs" :less "dev-resources/less/pages/tyomaapaivakirja.less"}}
             {:id :pilotti-kustannussuunnitelma
              :pilottisivu {:tyyppi :yhteenveto :lahde "src/cljs/harja/views/urakka/suunnittelu/tarjous_kustannussuunnitelma/kustannussuunnitelma_nakyma.cljs" :less "dev-resources/less/pages/kustannussuunnitelma.less"}}
             {:id :pilotti-valikatselmus
              :pilottisivu {:tyyppi :yhteenveto :lahde "src/cljs/harja/views/urakka/valikatselmus/valikatselmus_nakyma.cljs" :less "dev-resources/less/pages/valikatselmus.less"}}
             {:id :pilotti-lupaukset
              :pilottisivu {:tyyppi :mittari :lahde "src/cljs/harja/views/urakka/lupaus_nakyma.cljs" :less "dev-resources/less/pages/lupaus_tyylit.less"}}
             {:id :pilotti-ilmoitukset
              :pilottisivu {:tyyppi :detail :lahde "src/cljs/harja/views/ilmoitukset/ilmoituksen_tiedot.cljs" :less "dev-resources/less/pages/ilmoitukset.less"}}
             {:id :pilotti-raportti
              :pilottisivu {:tyyppi :raportti :lahde "src/cljs/harja/views/raportit.cljs" :less "dev-resources/less/pages/raportit.less"}}}
           pilottisivut))
    (is (= #{:listaus :lomake :yhteenveto :kartta-paneeli :laaja-lomake :asiakirja :mittari :detail :raportti}
           (set (map (comp :tyyppi :pilottisivu) pilottisivut)))
        "tuotantosivujen skenaariokategoriat puuttuvat")))

(deftest pilottien-auditoidut-rajatilat-ovat-esimerkeissa
  (let [komponentit (fn [id komponentti]
                      (->> (esimerkkisivut/hae id)
                           :puu
                           (tree-seq coll? seq)
                           (filter #(and (map? %) (= komponentti (:komponentti %))))
                           count))]
    (doseq [id [:pilotti-urakoiden-tilanne
                :pilotti-kustannussuunnitelma
                :pilotti-tyomaapaivakirja]]
      (is (pos? (komponentit id :linkki)) (str id " ei sisällä tuotannon linkkiä")))

    (doseq [id [:pilotti-urakoiden-tilanne
                :pilotti-raportti
                :pilotti-paallystysilmoitus
                :pilotti-ilmoitukset
                :pilotti-tilannekuva]]
      (is (pos? (komponentit id :vihje)) (str id " ei sisällä tuotannon vihjettä")))

    (doseq [id [:pilotti-kustannussuunnitelma
                :pilotti-paallystysilmoitus]]
      (is (pos? (komponentit id :muokkausgrid)) (str id " ei sisällä tuotannon muokkausgridiä")))))

(deftest kulujen-kirjauksen-kohdistukset-ovat-korteissa
  (let [solmut (->> (esimerkkisivut/hae :pilotti-kulujen-kirjaus)
                    :puu
                    (tree-seq coll? seq)
                    (filter map?)
                    vec)
        kohdistukset (->> solmut
                          (filter #(and (= :kortti (:komponentti %))
                                        (re-matches #"Kohdistus [12]"
                                                    (get-in % [:asetukset :otsikko] ""))))
                          vec)
        lisaysnappi (first (filter #(and (= :nappi (:komponentti %))
                                         (= "Lisää kohdistus" (get-in % [:asetukset :teksti])))
                                   solmut))]
    (is (= ["Kohdistus 1" "Kohdistus 2"]
           (mapv #(get-in % [:asetukset :otsikko]) kohdistukset)))
    (is (every? #(= "Poista kohdistus" (get-in % [:asetukset :toiminto]))
                kohdistukset))
    (is (some? lisaysnappi))))

(deftest tarjoushintojen-pilotti-nayttaa-kuvaustekstit-ja-muokkausvetolaatikon
  (let [solmut (->> (esimerkkisivut/hae :pilotti-tarjoushinnat)
                    :puu
                    (tree-seq coll? seq)
                    (filter map?)
                    vec)
        osiomuoto (mapv :komponentti
                     (-> (esimerkkisivut/hae :pilotti-tarjoushinnat)
                         (get-in [:puu 0 :lapset 0 :lapset])))
        tekstit (filterv #(= :tekstirooli (:komponentti %)) solmut)
        suodatinrivi (first (filter #(= :suodatinrivi (:komponentti %)) solmut))
        perusgrid (first (filter #(= :perusgrid (:komponentti %)) solmut))
        vetolaatikko (get-in perusgrid [:asetukset :vetolaatikko])
        tila-avaimet (->> solmut
                          (keep #(get-in % [:asetukset :tila-avain]))
                          set)]
    (is (= [:tekstirooli :tekstirooli :suodatinrivi :perusgrid] osiomuoto))
    (is (= ["Tarjouksen mukaisten tavoitehintojen syöttö."
            "Mikäli kentän syöttö on estetty, kyseiselle hoitokaudelle on kirjattu välikatselmuksessa lupauksia, eikä tarjoushintaa voi muokata ennen kuin päätös perutaan."]
           (mapv #(get-in % [:asetukset :teksti]) tekstit)))
    (is (= #{:urakkahaku :vain-puutteelliset?} tila-avaimet))
    (is (= [:suodatin :suodatin]
           (mapv :komponentti (:lapset suodatinrivi))))
    (is (= :sisalto
           (get-in (first (filter #(= :suodatin (:komponentti %)) solmut))
             [:asetukset :leveys])))
    (is (= [{:tyyppi :sisaltaa-teksti
             :tila-avain :urakkahaku
             :rivi-avain :urakka-nimi}
            {:tyyppi :totuus
             :tila-avain :vain-puutteelliset?
             :rivi-avain :puutteellisia?}]
           (get-in perusgrid [:asetukset :suodattimet])))
    (is (= :muokkausgrid (:tyyppi vetolaatikko)))
    (is (= :tarjoushinnat (:rivit-avain vetolaatikko)))
    (is (some #(= "EPO MHU Kokkola 2024-2029, P"
                   (:urakka-nimi %))
          (get-in perusgrid [:asetukset :rivit])))
    (is (not-any? #(= :muokkausgrid (:komponentti %)) solmut))))

(deftest kulujen-kirjauksen-rajatilat-ja-ohjeet-ovat-esimerkeissa
  (let [solmut (->> (esimerkkisivut/hae :pilotti-kulujen-kirjaus)
                    :puu
                    (tree-seq coll? seq)
                    (filter map?)
                    vec)
        info-viestit (->> solmut
                          (filter #(= :info-laatikko (:komponentti %)))
                          (map #(get-in % [:asetukset :ensisijainen-viesti])))
        ohjeet (->> solmut
                    (filter #(= :kenttaryhma (:komponentti %)))
                    (map #(get-in % [:asetukset :ohje])))]
    (is (some #(str/includes? % "määräpäivä") info-viestit))
    (is (some #(str/includes? % "lukittu") info-viestit))
    (is (some #(and (= :tilaviesti (:komponentti %))
                    (= :lataus (get-in % [:asetukset :tila])))
              solmut))
    (is (some #(and % (str/includes? % "Yhdellä laskun numerolla")) ohjeet))
    (is (some #(and % (str/includes? % "miinusmerkkisenä")) ohjeet))))

(deftest kulujen-kirjauksen-toiminnot-alkavat-tallennuksella
  (let [toimintoryhma (->> (esimerkkisivut/hae :pilotti-kulujen-kirjaus)
                            :puu
                            (tree-seq coll? seq)
                            (filter #(and (map? %)
                                          (= :toimintoryhma (:komponentti %))))
                            first)]
    (is (= ["Tallenna kulu" "Peruuta"]
           (mapv #(get-in % [:asetukset :teksti]) (:lapset toimintoryhma))))))

(deftest valikatselmuksen-pilotti-mallintaa-paatoskortit-ja-yhteenvedon
  (let [solmut (->> (esimerkkisivut/hae :pilotti-valikatselmus)
                    :puu
                    (tree-seq coll? seq)
                    (filter map?)
                    vec)
        ruudukot (filter #(= :ruudukko (:komponentti %)) solmut)
        otsake (first (filter #(= "pilotti-valikatselmus-otsake" (get-in % [:asetukset :data-cy])) solmut))
        urakkanimi (first (filter #(= "pilotti-valikatselmus-urakka" (get-in % [:asetukset :data-cy])) solmut))
        yhteenveto-otsake (first (filter #(= "pilotti-valikatselmus-yhteenveto-otsake" (get-in % [:asetukset :data-cy])) solmut))
        paatoskortit (filter #(and (= :kortti (:komponentti %))
                                   (true? (get-in % [:asetukset :avattava?])))
                             solmut)
        sailio (first (filter #(= :sailio (:komponentti %)) solmut))
        hoitovuosi (first (filter #(= :livi-pudotusvalikko (:komponentti %)) solmut))
        vahvistusnapit (->> solmut
                           (filter #(and (= :nappi (:komponentti %))
                                         (= "Vahvista päätös" (get-in % [:asetukset :teksti]))))
                           vec)
        nappi-ikonit (frequencies (keep #(get-in % [:asetukset :ikoni])
                                      (filter #(= :nappi (:komponentti %)) solmut)))
        linkki-ikonit (frequencies (keep #(get-in % [:asetukset :ikoni])
                                       (filter #(= :linkki (:komponentti %)) solmut)))
        varoituslaatikot (filter #(and (= :info-laatikko (:komponentti %))
                                       (= :huomio (get-in % [:asetukset :ikoni])))
                              solmut)
        yhteenvetokortit (filter #(and (= :kortti (:komponentti %))
                                       (str/starts-with? (get-in % [:asetukset :data-cy] "") "pilotti-valikatselmus-yhteenveto-"))
                             solmut)
        summarivit (->> solmut
                        (filter #(= :tietolista (:komponentti %)))
                        (mapcat #(get-in % [:asetukset :rivit]))
                        vec)]
    (is (= :taysi (get-in sailio [:asetukset :leveys])))
    (is (some #(= :7-5 (get-in % [:asetukset :jako])) ruudukot))
    (is (= :2-1 (get-in otsake [:asetukset :jako])))
    (is (= :7-5 (get-in yhteenveto-otsake [:asetukset :jako])))
    (is (= [:vaaka :vaaka] (mapv :komponentti (:lapset yhteenveto-otsake))))
    (is (= "Raahen MHU 2023-2028"
           (get-in urakkanimi [:asetukset :teksti])))
    (is (= :alaotsikko (get-in urakkanimi [:asetukset :tyyli])))
    (is (= "4. hoitovuosi (01.10.2026 − 30.09.2027)"
           (get-in hoitovuosi [:asetukset :valinta])))
    (is (some #(= :info-laatikko (:komponentti %)) solmut))
    (is (= ["Tavoitehinnan muutokset"
            "Hoitovuoden lopun tavoite- ja kattohinta"
            "Tavoitehinnan alitus"
            "Lupaukset"
            "Hoidonjohtopalkkion muutos"
            "Raportit"]
           (mapv #(get-in % [:asetukset :otsikko]) paatoskortit)))
    (is (= [true true true false false true]
           (mapv #(get-in % [:asetukset :auki?]) paatoskortit)))
    (is (every? #(= :otsikon-jalkeen (get-in % [:asetukset :merkki-sijainti]))
          paatoskortit))
    (is (every? #(= {:teksti "Avoin" :savy :varoitus :muoto :tunniste}
                    (get-in % [:asetukset :merkki]))
          paatoskortit))
    (is (every? #(some (fn [lapsi]
                         (= :toimintoryhma (:komponentti lapsi)))
                       (:lapset %))
                (filter #(get-in % [:asetukset :auki?]) paatoskortit)))
    (is (= 4 (count vahvistusnapit)))
    (is (every? #(true? (get-in % [:asetukset :disabled])) vahvistusnapit))
    (is (= {:lisaa 1 :vahvista 4 :lataa 1} nappi-ikonit))
    (is (= {:raportti 3} linkki-ikonit))
    (is (= 3 (count varoituslaatikot)))
    (is (every? #(= :vahva-ilmoitus (get-in % [:asetukset :tyyppi]))
          varoituslaatikot))
    (is (= 5 (count yhteenvetokortit)))
    (is (some #(and (= "pilotti-valikatselmus-tavoitehinnan-alitus-yhteenveto" (get-in % [:asetukset :data-cy]))
                    (= :onnistui (get-in % [:asetukset :reuna])))
          solmut))
    (is (some :korostettu? summarivit))
    (is (some #(contains? #{:pieni :keski :suuri} (:sisennys %)) summarivit))
    (is (some #(= "0,00" (:arvo %)) summarivit))
    (is (some #(and (= :nappi (:komponentti %))
                    (= "Tallenna PDF" (get-in % [:asetukset :teksti])))
              solmut))))

(deftest nappi-esimerkit-valitsevat-tyylin-variantilla
  (let [nappi-asetukset (fn [esimerkki-id]
                          (->> (esimerkkisivut/hae esimerkki-id)
                               :puu
                               (tree-seq coll? seq)
                               (filter #(and (map? %) (= :nappi (:komponentti %))))
                               (map :asetukset)))]
    (testing "napit_ja_kentat näyttää kaikki variantit"
      (is (= #{:ensisijainen :toissijainen :reunaton :myonteinen :kielteinen :varoitus}
             (set (keep :variantti (nappi-asetukset :napit-ja-kentat))))))
    (testing "mikään esimerkki ei aseta nappiluokkaa"
      (doseq [{:keys [id]} esimerkkisivut/esimerkkisivut]
        (is (every? #(not (contains? % :luokka)) (nappi-asetukset id))
            (str id " asettaa napille :luokka-asetuksen"))))))
