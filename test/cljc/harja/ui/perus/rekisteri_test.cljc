(ns harja.ui.perus.rekisteri-test
  (:require [clojure.set]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.rekisteri :as rekisteri]))

(deftest rekisteri-on-ehja
  (is (empty? (rekisteri/virheet))))

(deftest design-asetukset-eivat-ole-komponentin-slotit
  (doseq [{:keys [id slotit design-sopimus]} rekisteri/komponentit
          :when design-sopimus]
    (is (empty? (clojure.set/intersection slotit (set (keys (:asetukset design-sopimus)))))
      (str id " sisältää saman avaimen sloteissa ja design-asetuksissa"))))

(deftest virheet-tunnistaa-rikkinaisen-rekisterin
  (let [ok (first rekisteri/komponentit)]
    (testing "tupla-id"
      (is (seq (rekisteri/virheet rekisteri/ryhmat [ok ok]))))
    (testing "tuntematon ryhmä, luonne ja bootstrap-tila"
      (is (= 3 (count (rekisteri/virheet rekisteri/ryhmat
                        (cons (assoc ok :ryhma :ei-ole :luonne :ei-ole :bootstrap-tila :ei-ole)
                          (rest rekisteri/komponentit)))))))
    (testing "puuttuva kuvaus"
      (is (seq (rekisteri/virheet rekisteri/ryhmat [(dissoc ok :kuvaus)]))))))

(deftest checkbox-pudotusvalikon-vaihtoehdot-sailyttavat-metadatan
  (let [asetukset {:valinnat [{:id 1 :arvo :hoito :evknumero 123
                               :nimi "Hoito" :valittu? false}]
                   :valitse-fn identity
                   :teksti [" valinta" " valintaa"]}
        virheet (asetusvalidointi/virheet :checkbox-pudotusvalikko asetukset)]
    (is (empty? virheet) (pr-str virheet))
    (is (empty? (asetusvalidointi/virheet :checkbox-pudotusvalikko
                  (assoc-in asetukset [:valinnat 0 :nimi] :kaikki))))
    (is (empty? (asetusvalidointi/virheet :checkbox-pudotusvalikko
                  (update asetukset :valinnat
                    #(remove (comp #{:poistettu} :arvo)
                       (conj % {:id 2 :arvo :poistettu :nimi "Poistettu" :valittu? false})))))
      "Tuotannon remove palauttaa validin valintasekvenssin.")
    (is (some #(clojure.string/includes? % "nimi")
          (asetusvalidointi/virheet :checkbox-pudotusvalikko
            (assoc-in asetukset [:valinnat 0 :nimi] :ei-tuettu)))
      "Vain tuotannon tukema keyword :kaikki hyväksytään.")
    (is (some #(clojure.string/includes? % "nimi")
          (asetusvalidointi/virheet :checkbox-pudotusvalikko
            (assoc-in asetukset [:valinnat 0 :nimi] 42))))
    (is (some #(clojure.string/includes? % "valittu?")
          (asetusvalidointi/virheet :checkbox-pudotusvalikko
            (assoc-in asetukset [:valinnat 0 :valittu?] "false"))))
    (is (some #(clojure.string/includes? % "valittu?")
          (asetusvalidointi/virheet :checkbox-pudotusvalikko
            (update-in asetukset [:valinnat 0] dissoc :valittu?))))))

(deftest checkbox-pudotusvalikon-sekvenssipoikkeus-ei-laajenna-vektorisopimusta
  (let [laiska-sekvenssi (remove (comp #{:poistettu} :arvo)
                           [{:id 1 :arvo :hoito :nimi "Hoito" :valittu? false}
                            {:id 2 :arvo :poistettu :nimi "Poistettu" :valittu? false}])
        checkbox-asetukset {:valinnat laiska-sekvenssi
                            :valitse-fn identity
                            :teksti [" valinta" " valintaa"]}
        yleinen-vektori {:arvot laiska-sekvenssi}]
    (is (empty? (asetusvalidointi/virheet :checkbox-pudotusvalikko checkbox-asetukset)))
    (is (some #(clojure.string/includes? % "arvot")
          (asetusvalidointi/asetusvirheet "yleinen"
            {:arvot {:tyyppi :vektori}}
            yleinen-vektori)))))

(deftest virheet-tunnistaa-rakenteelliset-puutteet
  ;; Testaa tyhjä :asetukset ilman katalogin sääntöjä
  (let [ok (dissoc (first rekisteri/komponentit) :design-sopimus)
        virheet (fn [komponentti]
                  (rekisteri/virheet rekisteri/ryhmat (cons komponentti (rest rekisteri/komponentit))))]
    (testing "puuttuva rooli"
      (is (seq (virheet (dissoc ok :rooli)))))
    (testing "tuntematon rooli"
      (is (seq (virheet (assoc ok :rooli :ei-ole)))))
    (testing "puuttuvat ja tyhjät tilat ja sallitut vanhemmat"
      (doseq [avain [:tilat :sallitut-vanhemmat]]
        (is (seq (virheet (dissoc ok avain))) (str "puuttuva " avain))
        (is (seq (virheet (assoc ok avain #{}))) (str "tyhjä " avain))))
    (testing "slotit ja asetukset saavat olla tyhjiä, mutta eivät puuttua"
      (doseq [[avain tyhja] [[:slotit #{}] [:asetukset {}]]]
        (is (seq (virheet (dissoc ok avain))) (str "puuttuva " avain))
        (is (empty? (virheet (assoc ok avain tyhja))) (str "tyhjä " avain))))
    (testing "tuntematon vanhempi"
      (is (seq (virheet (assoc ok :sallitut-vanhemmat #{:ei-ole})))))
    (testing "variantit on erillinen avain eikä sekoitu tiloihin"
      (let [laatikko (rekisteri/hae :info-laatikko)]
        (is (contains? laatikko :variantit))
        (is (empty? (clojure.set/intersection (:tilat laatikko) (:variantit laatikko))))))))

(deftest virheet-tunnistaa-rikkinaiset-sopimusavaimet
  (let [ok (rekisteri/hae :osio)
        virheet (fn [asetus]
                  (rekisteri/virheet rekisteri/ryhmat
                    [(assoc-in ok [:asetukset :testi] (merge {:tyyppi :merkkijono :pakollinen? false} asetus))]))]
    (testing "pakollinen-kun viittaa tuntemattomaan asetukseen"
      (is (some #(str/includes? % "pakollinen-kun") (virheet {:pakollinen-kun :ei-ole}))))
    (testing "ei-tyhja? sopii vain merkkijonolle"
      (is (some #(str/includes? % "ei-tyhja?") (virheet {:tyyppi :boolean :ei-tyhja? true}))))
    (testing "tuntematon sanasto"
      (is (some #(str/includes? % "tuntematon sanasto") (virheet {:tyyppi :keyword :sanasto :ei-ole}))))
    (testing "sisäkkäisen asetuksen virhe löytyy polulla"
      (is (some #(str/includes? % ":testi.:sisainen")
            (virheet {:tyyppi :map :avaimet {:sisainen {:tyyppi :boolean :ei-tyhja? true}}}))))))

(deftest ryhmittele-jarjestaa-ryhmat-ja-jattaa-tyhjat-pois
  (let [ryhmat [{:id :a :nimi "A"} {:id :tyhja :nimi "Tyhjä"} {:id :b :nimi "B"}]
        komponentit [{:id :x :ryhma :b} {:id :y :ryhma :a} {:id :z :ryhma :b}]]
    (is (= [[:a [:y]] [:b [:x :z]]]
           (map (fn [{:keys [id komponentit]}] [id (mapv :id komponentit)])
             (rekisteri/ryhmittele ryhmat komponentit))))))

(deftest layout-on-ensimmainen-ja-sen-ydinkomponentit-ovat-yhdessa
  (is (= {:id :layout :nimi "Layout"} (first rekisteri/ryhmat)))
  (is (= #{:sailio :pino :vaaka :laatikko :osio :ruudukko :kortti :rivi :panel}
         (set (map :id (filter #(= :layout (:ryhma %)) rekisteri/komponentit))))))

(deftest sisaltokomponentit-nakyvat-layoutin-jalkeen
  (let [ryhmat (rekisteri/ryhmittele)
        sisalto (second ryhmat)]
    (is (= :layout (:id (first ryhmat))))
    (is (= [:sisalto "Sisältö"] [(:id sisalto) (:nimi sisalto)]))
    (is (= #{:tekstirooli :koodi :puu :tietolista :ikoni-ja-teksti}
           (set (map :id (:komponentit sisalto)))))))

(deftest hae-palauttaa-nil-tuntemattomalle-idlle
  (is (= :nappi (:id (rekisteri/hae :nappi))))
  (is (nil? (rekisteri/hae :ei-ole))))

(defn- puuttuvat-sanastoviitteet
  "Asetukset, joiden inline :arvot vastaa sanastoa, mutta joita ei ole viitattu :sanastot-kentässä."
  [komponentit]
  (for [{:keys [id sanastot asetukset]} komponentit
        [asetus {:keys [arvot]}] asetukset
        :when arvot
        :let [osumat (set (for [[sanasto-id {sanasto-arvot :arvot}] sanasto/sanastot
                                :when (= sanasto-arvot arvot)]
                            sanasto-id))]
        :when (and (seq osumat) (not (contains? osumat (get sanastot asetus))))]
    [id asetus osumat]))

(defn paallekkaiset-sanastosidonnat [komponentit]
  (into []
    (mapcat (fn [{:keys [id sanastot]}]
              (let [sidonnat (reduce-kv
                               (fn [tulos asetus sanasto-id]
                                 (reduce (fn [tulos kanava]
                                           (update tulos kanava (fnil conj []) [asetus sanasto-id]))
                                   tulos (get-in sanasto/sanastot [sanasto-id :kanavat])))
                               {} sanastot)]
                (for [[kanava asetukset] sidonnat
                      :when (< 1 (count asetukset))]
                  (str "Komponentin " id " asetukset " (pr-str asetukset) " kirjoittavat kanavan " kanava
                    ". Erota sidonnat tai nimeä perusteltu poikkeus."))))
      komponentit)))

(deftest komponentin-asetukset-eivat-kirjoita-samaa-kanavaa
  (let [komponentti {:id :koe :sanastot {:vali :vali :sisennys :vali}}
        virhe (first (paallekkaiset-sanastosidonnat [komponentti]))]
    (is (and virhe (str/includes? virhe ":koe") (str/includes? virhe ":vali")
          (str/includes? virhe ":sisennys") (str/includes? virhe "--ui-vali")))
    (is (empty? (paallekkaiset-sanastosidonnat
                  [(assoc komponentti :sanastot {:vali :vali :savy :savy})])))
    (is (empty? (paallekkaiset-sanastosidonnat rekisteri/komponentit)))))

(deftest rekisterin-sanastoviitteet-johdetaan-sanastosta
  (doseq [{:keys [id sanastot]} rekisteri/komponentit
          [asetus sanasto-id] sanastot
          :let [{:keys [arvot oletus]} (get sanasto/sanastot sanasto-id)
                asetuksen-maaritys (get-in (rekisteri/hae id) [:asetukset asetus])]
          :when (not= :renderoija (:toteutus (get sanasto/sanastot sanasto-id)))]
    (is (= arvot (:arvot asetuksen-maaritys)))
    ;; :nappivariantti on nimetty poikkeus (D6): sen oletus ei ole rekisterissä.
    (when-not (= :nappivariantti sanasto-id)
      (is (= oletus (:oletus asetuksen-maaritys)))
      (if (nil? oletus)
        (is (nil? (sanasto/luokka sanasto-id)))
        (is (= (str "ui-" (name sanasto-id) "-" (name oletus))
               (sanasto/luokka sanasto-id)))))))

(deftest sanastoviitteisten-asetusten-kuvaukset-eivat-vanhene
  (doseq [{:keys [id sanastot asetukset]} rekisteri/komponentit
          [asetus sanasto-id] sanastot
          :let [kuvaus (get-in asetukset [asetus :kuvaus])
                arvot (get-in sanasto/sanastot [sanasto-id :arvot])
                mainitut-arvot (if (string? kuvaus)
                                 (filter #(str/includes? kuvaus (str %)) arvot)
                                 [])]
          :when (seq mainitut-arvot)]
    (doseq [arvo arvot]
      (is (str/includes? kuvaus (str arvo))
        (str id " :" asetus " -kuvauksesta puuttuu sanaston arvo " arvo)))))

(deftest rekisterissa-ei-ole-sanastoa-kopioivia-inline-arvoja-ilman-viitetta
  (is (empty? (puuttuvat-sanastoviitteet rekisteri/komponentit)))
  (is (= [[:testi :vali #{:vali}]]
         (vec (puuttuvat-sanastoviitteet
                [{:id :testi
                  :sanastot {}
                  :asetukset {:vali {:arvot #{:minimi :pieni :keskipieni :keski :suuri :erittain-suuri :valtava}}}}])))))

(deftest sanastoviitteet-osoittavat-olemassaoleviin-sanastoihin
  (let [viitatut (set (for [{:keys [sanastot]} rekisteri/komponentit
                            sanasto-id (vals sanastot)]
                        sanasto-id))]
    (is (every? #(contains? sanasto/sanastot %) viitatut))
    (is (= (set (keys sanasto/sanastot)) viitatut)
      "jokainen sanasto on käytössä vähintään yhdessä komponentissa")))

(deftest simulaattorin-ikonit-ovat-johdettu-yhteinen-tunnusjoukko
  (doseq [id [:ikoni-ja-teksti :nappi :linkki :info-laatikko]]
    (is (= rekisteri/simulaattori-ikonit
           (get-in (rekisteri/hae id)
             [:simulaattori-asetukset :ikoni :arvot]))
      (str id " ei käytä yhteistä simulaattori-ikonijoukkoa"))))

(deftest ankkuri-johdetaan-id-sta
  (is (= "ui-komponenttien-tarkastelu-nappi" (rekisteri/ankkuri {:id :nappi}))))

(deftest sallitut-lapset-johdetaan-sallitusta-vanhemmista
  (doseq [{:keys [id sallitut-vanhemmat]} rekisteri/komponentit
          vanhempi sallitut-vanhemmat]
    (is (contains? (get (rekisteri/sallitut-lapset) vanhempi) id)
      (str id " on " vanhempi "n lapsi molempiin suuntiin"))))

(deftest api-teksti-generoituu-asetuksista
  (let [komponentti {:funktio "harja.ui.esimerkki/komponentti"
                     :asetukset {:teksti {:tyyppi :merkkijono :pakollinen? true :oletus nil :kuvaus "Teksti"}
                                 :disabled {:tyyppi :boolean :pakollinen? false :oletus false :kuvaus "Pois käytöstä"}}}]
    (is (= "harja.ui.esimerkki/komponentti: {:disabled :boolean, :teksti :merkkijono (pakollinen)}"
           (rekisteri/api-teksti komponentti)))))

(deftest nappi-kuvaa-asetuksensa
  (let [nappi (rekisteri/hae :nappi)]
    (is (contains? (:asetukset nappi) :data-cy))
    (is (contains? (:asetukset nappi) :luokka)
      "vanha :luokka-polku säilyy")
    (is (= "harja.ui.napit/nappi" (:funktio nappi)))
    (is (str/starts-with? (rekisteri/api-teksti nappi) "harja.ui.napit/nappi: "))))

(deftest nappi-variantti-johdetaan-jaetusta-sanastosta
  (let [nappi (rekisteri/hae :nappi)
        {:keys [arvot oletus]} (:nappivariantti sanasto/sanastot)]
    (is (= {:variantti :nappivariantti
            :ikoni :ikoni}
           (:sanastot nappi)))
    (is (= arvot (get-in nappi [:asetukset :variantti :arvot])))
    (is (= #{:ensisijainen :toissijainen :reunaton :myonteinen :kielteinen :varoitus} arvot))
    (is (= :ensisijainen oletus))
    (is (= :osittain-riippuvainen (:bootstrap-tila nappi)))))

(deftest viestin-variantit-vastaavat-toteutusta
  (let [viesti (rekisteri/hae :viesti)]
    (is (= (:variantit viesti)
           (set (vals (:yhteiset-variantit viesti)))))))

(deftest yhteiset-variantit-osoittavat-komponentin-omiin-variantteihin
  (doseq [{:keys [id variantit yhteiset-variantit]} rekisteri/komponentit
          :when (seq yhteiset-variantit)]
    (is (every? variantit (vals yhteiset-variantit))
      (str id ": yhteinen variantti osoittaa tuntemattomaan omaan varianttiin"))))

(deftest info-laatikon-legacy-varoitus-on-virhe
  (let [{:keys [yhteiset-variantit]} (rekisteri/hae :info-laatikko)]
    (is (= :varoitus (:virhe yhteiset-variantit))
      "legacy :varoitus on punainen ja tarkoittaa virhettä")
    (is (= :vahva-ilmoitus (:varoitus yhteiset-variantit))
      "keltainen varoitus on legacy :vahva-ilmoitus")))

(deftest virheet-tunnistaa-suosituksen-puutteet
  (let [ok (first rekisteri/komponentit)
        virheet (fn [komponentti]
                  (rekisteri/virheet rekisteri/ryhmat (cons komponentti (rest rekisteri/komponentit))))]
    (testing "tuntematon suositus"
      (is (seq (virheet (assoc ok :suositus :ei-ole)))))
    (testing "puuttuva suositus"
      (is (seq (virheet (dissoc ok :suositus)))))
    (testing "korvaa on oltava vektori"
      (is (seq (virheet (assoc ok :korvaa "yleiset/pudotusvalikko")))))))

(deftest legacy-paatos-on-yksiselitteinen
  (testing "uuteen UI:hin suositeltu komponentti on aktiivinen"
    (is (= :aktiivinen
           (rekisteri/legacy-paatos (rekisteri/hae :livi-pudotusvalikko)))))
  (testing "vanha suositus on legacy"
    (is (= :legacy
           (rekisteri/legacy-paatos (rekisteri/hae :rivi)))))
  (testing "eksplisiittinen päätös voi korjata suosituksen"
    (is (= :legacy
           (-> (rekisteri/hae :panel)
             (assoc :suositus :ei-suositusta)
             rekisteri/legacy-paatos))))
  (testing "päätöstä ei ole päätelty ei-suositusta-komponentille"
    (is (= :paatamatta
           (rekisteri/legacy-paatos (dissoc (rekisteri/hae :dropdown)
                                      :legacy-paatos)))))
  (testing "tuntematon legacy-päätös hylätään"
    (is (some #(str/includes? % "tuntematon legacy-paatos")
          (rekisteri/virheet
            rekisteri/ryhmat
            (cons (assoc (first rekisteri/komponentit) :legacy-paatos :epaselva)
              (rest rekisteri/komponentit)))))))

(deftest uuden-merkinnan-nimeamiskaytanto-tarkistetaan
  (let [ok (assoc (first rekisteri/komponentit) :suositus :uuteen-ui)
        virheet (fn [komponentti]
                  (rekisteri/virheet rekisteri/ryhmat (cons komponentti (rest rekisteri/komponentit))))
        disabled? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Pois käytöstä."}]
    (testing "uudessa merkinnässä vanha nimi on virhe"
      (is (seq (virheet (assoc-in ok [:asetukset :disabled?] disabled?)))))
    (testing "vanhassa merkinnässä vanha nimi on sallittu"
      (is (empty? (virheet (assoc-in (assoc ok :suositus :vanha) [:asetukset :disabled?] disabled?)))))
    (testing "-fn-avaimen on oltava funktio"
      (is (seq (virheet (assoc-in ok [:asetukset :vaihda-fn]
                          {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Väärin."})))))
    (testing "?-avaimen on oltava boolean"
      (is (seq (virheet (assoc-in ok [:asetukset :tyhja?]
                          {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Väärin."})))))))

(deftest palautekomponentit-ovat-yhdessa-ryhmassa
  (is (= #{:palautteet}
         (set (map :ryhma (filter #(= :palaute (:rooli %)) rekisteri/komponentit))))))

(deftest nimeamispoikkeus-sallii-vain-kielletyn-asetuksen
  (let [disabled? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Pois käytöstä."}
        livi (-> (rekisteri/hae :livi-pudotusvalikko)
               (assoc :suositus :uuteen-ui)
               (assoc-in [:asetukset :disabled?] disabled?)
               (assoc :nimeamispoikkeukset #{:disabled?}))
        virheet (fn [komponentti]
                  (rekisteri/virheet rekisteri/ryhmat
                    (map #(if (= (:id %) (:id komponentti)) komponentti %) rekisteri/komponentit)))]
    (is (empty? (virheet livi)))
    (testing "ilman poikkeusta uuden merkinnän :disabled? on virhe"
      (is (seq (virheet (dissoc livi :nimeamispoikkeukset)))))
    (testing "poikkeus asetukselle, jota ei ole, on virhe"
      (is (seq (virheet (assoc livi :nimeamispoikkeukset #{:ei-ole})))))
    (testing "poikkeus sallitulle asetusnimelle on virhe"
      (is (seq (virheet (assoc livi :nimeamispoikkeukset #{:disabled? :otsikko})))))))

(deftest palautekomponentin-variantit-vaativat-yhteiset-variantit
  (let [viesti (rekisteri/hae :viesti)
        virheet (fn [komponentti]
                  (rekisteri/virheet rekisteri/ryhmat
                    (map #(if (= (:id %) (:id komponentti)) komponentti %) rekisteri/komponentit)))]
    (is (empty? (virheet viesti)))
    (testing "puuttuva kartta"
      (is (seq (virheet (dissoc viesti :yhteiset-variantit)))))
    (testing "tuntematon yhteinen variantti"
      (is (seq (virheet (assoc-in viesti [:yhteiset-variantit :ei-ole] :success)))))
    (testing "kartan on oltava map"
      (is (seq (virheet (assoc viesti :yhteiset-variantit [:info])))))))

(deftest pudotusvalikon-suositus-on-yksiselitteinen
  (testing "livi-pudotusvalikko on suositeltu yksivalinta ja käytössä"
    (is (= :kaytossa (:suositus (rekisteri/hae :livi-pudotusvalikko))))
    (is (= :aktiivinen (rekisteri/legacy-paatos (rekisteri/hae :livi-pudotusvalikko))))
    (is (nil? (rekisteri/hae :valintaryhma)))
    (is (= #{"perus/valintaryhma" "kentat/tee-kentta :valinta"}
           (set (:korvaa (rekisteri/hae :livi-pudotusvalikko))))))
  (testing "komponentti ei korvaa itseään"
    (doseq [{:keys [funktio korvaa]} rekisteri/komponentit
            :let [lyhyt (str/replace funktio #"^harja\.ui\." "")
                  lyhyt (str/replace lyhyt "." "/")]]
      (is (not (some #{lyhyt} korvaa)) funktio))))

(deftest kortti-ja-tietolista-ovat-uuden-ui-n-korvaajat
  (let [kortti (rekisteri/hae :kortti)
        tietolista (rekisteri/hae :tietolista)]
    (is (= :uuteen-ui (:suositus kortti)))
    (is (= :uuteen-ui (:suositus tietolista)))
    (is (some #{"bootstrap/panel"} (:korvaa kortti)))
    (is (some #{"yleiset/tietoja"} (:korvaa tietolista)))
    (is (= :legacy (rekisteri/legacy-paatos (rekisteri/hae :panel))))
    (is (= :legacy (rekisteri/legacy-paatos (rekisteri/hae :tietoja))))))

(deftest uudet-peruskomponentit-suositellaan-uuteen-uihin
  (doseq [id [:pino :suodatinrivi :tilaviesti]]
    (is (= :uuteen-ui (:suositus (rekisteri/hae id))) (name id)))
  (is (not (str/includes? (:kuvaus (rekisteri/hae :suodatinrivi))
             "ei ole vielä simulaattorissa"))))

(deftest tuotannon-aktiiviset-komponentit-erotetaan-avoimista
  (is (contains? rekisteri/suositukset :kaytossa))
  (is (= #{:dropdown :dropdown-panel :puu}
         (set (map :id (filter #(= :ei-suositusta (:suositus %))
                         rekisteri/komponentit)))))
  (doseq [id [:nappi :perusgrid :muokkausgrid :modal :ajax-loader :info-laatikko]]
    (is (= :kaytossa (:suositus (rekisteri/hae id))) (name id))
    (is (= :aktiivinen (rekisteri/legacy-paatos (rekisteri/hae id))) (name id)))
  (doseq [id [:panel :tietoja]]
    (is (= :vanha (:suositus (rekisteri/hae id))) (name id)))
  (is (= "Tuettu käytössä oleva komponentti"
         (rekisteri/suositus-teksti (rekisteri/hae :nappi)))))

(deftest kortti-sallii-panelin-tyypilliset-lapset
  (let [lapset (get (rekisteri/sallitut-lapset) :kortti)]
    (doseq [lapsi [:pino :vaaka :perusgrid :muokkausgrid :tietoja :tietolista :info-laatikko]]
      (is (contains? lapset lapsi) (str lapsi " ei ole sallittu kortin lapsi")))))

(deftest paatoskortin-ketjut-ovat-rekisterissa
  (is (contains? (get (rekisteri/sallitut-lapset) :kortti) :toimintoryhma))
  (is (contains? (get (rekisteri/sallitut-lapset) :kenttaryhma) :radio-group))
  (let [kortti (rekisteri/hae :kortti)
        merkki (rekisteri/hae :merkki)]
    (is (contains? (:asetukset kortti) :avattava?))
    (is (contains? (:asetukset kortti) :auki?))
    (is (contains? (:asetukset kortti) :vaihda-fn))
    (is (= :merkkijono (get-in merkki [:asetukset :teksti :tyyppi])))
    (is (= :savy (get-in merkki [:sanastot :savy])))))

(defn- design-virheet [komponentit]
  (#'rekisteri/design-sopimuksen-virheet komponentit))

(deftest vapaa-avainsana-sallitaan-vain-simulaattorin-tila-avaimelle
  (let [perus {:id :a :asetukset {:tila-avain {:tyyppi :keyword}
                                  :tyyli {:tyyppi :keyword}}
               :simulaattori-asetukset {:tila-avain {:tyyppi :keyword}}
               :sallitut-vanhemmat #{:sivu}
               :design-sopimus {:asetukset {:tila-avain {:simulaattori-asetus? true}}}}]
    (is (empty? (design-virheet [perus])))
    (is (seq (design-virheet [(assoc-in perus [:design-sopimus :asetukset :tila-avain] {})])))
    (is (seq (design-virheet [(assoc-in perus [:design-sopimus :asetukset :tyyli] {})])))))

(deftest design-vaihtoehdot-eivat-salli-funktioita
  (let [sallittu? #(rekisteri/design-sopimuksen-asetus-sallittu? {:tyyppi :muu} nil %)]
    (is (sallittu? {:vaihtoehdot [{:kuvaus {:tyyppi :merkkijono}}
                                  {:kuvaus {:tyyppi :keyword}}]}))
    (is (not (sallittu? {:vaihtoehdot [{:kuvaus {:tyyppi :funktio}}]})))
    (is (not (sallittu? {:vaihtoehdot [{:kuvaus {:tyyppi :muu}
                                        :vaihtoehdot [{:kuvaus {:tyyppi :funktio}}]}]})))
    (is (not (rekisteri/design-sopimuksen-asetus-sallittu?
               {:tyyppi :vektori} nil
               {:alkio {:kuvaus {:tyyppi :muu} :vaihtoehdot [{:kuvaus {:tyyppi :funktio}}]}})))))

(deftest design-viety-lapsi-saa-vanhemmakseen-viedyn-komponentin
  (let [juuri {:id :a :asetukset {} :sallitut-vanhemmat #{:sivu} :design-sopimus {:asetukset {}}}
        lapsi {:id :b :asetukset {} :sallitut-vanhemmat #{:a} :design-sopimus {:asetukset {}}}]
    (testing "lapsi ei tarvitse :sivu-vanhempaa, kun sen vanhempi on saavutettavissa juuresta"
      (is (empty? (design-virheet [juuri lapsi]))))
    (testing "lapsi ilman saavutettavaa vanhempaa on virhe"
      (is (seq (design-virheet [juuri (assoc lapsi :sallitut-vanhemmat #{:ei-viety})]))))
    (testing "vanhempi, joka ei itse ole saavutettavissa, ei kelpaa ketjun alkuna"
      (let [irrallinen {:id :c :asetukset {} :sallitut-vanhemmat #{:d} :design-sopimus {:asetukset {}}}
            d-lapsi {:id :d :asetukset {} :sallitut-vanhemmat #{:c} :design-sopimus {:asetukset {}}}]
        (is (= 2 (count (design-virheet [irrallinen d-lapsi]))))))
    (testing "ketju juuresta kulkee useamman tason läpi"
      (let [syvä {:id :e :asetukset {} :sallitut-vanhemmat #{:b} :design-sopimus {:asetukset {}}}]
        (is (empty? (design-virheet [juuri lapsi syvä])))))))
