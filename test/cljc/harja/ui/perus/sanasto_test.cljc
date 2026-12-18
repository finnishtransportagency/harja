(ns harja.ui.perus.sanasto-test
  (:require [clojure.set]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.ui.perus.sanasto :as sanasto]))

(deftest luokat-validoi-ja-kayttaa-oletusta
  (testing "jaettu luokka käyttää oletusta"
    (is (= "ui-vali-keski" (sanasto/luokka :vali)))
    (is (= "ui-sailio-leveys-suuri" (sanasto/luokka :sailio-leveys)))
    (is (= "ui-savy-ei ui-leveys-taysi"
           (sanasto/luokat {:savy :savy :leveys :leveys} {}))))
  (testing "annetun arvon luokka palautetaan"
    (is (= "ui-vali-pieni" (sanasto/luokka :vali :pieni)))
    (is (= "ui-sailio-leveys-keski" (sanasto/luokka :sailio-leveys :keski)))
    (is (= "ui-savy-info ui-leveys-pieni"
           (sanasto/luokat {:savy :savy :leveys :leveys}
             {:savy :info :leveys :pieni})))
    (is (= "ui-leveys-sisalto"
           (sanasto/luokka :leveys :sisalto))))
  (testing "tuntematon sanasto tai arvo hylätään"
    (is (thrown? #?(:clj AssertionError :cljs js/Error)
          (sanasto/luokka :vali :massiivinen)))
    (is (thrown? #?(:clj AssertionError :cljs js/Error)
          (sanasto/luokka :tuntematon :pieni)))
    (is (thrown? #?(:clj AssertionError :cljs js/Error)
          (sanasto/luokat {:savy :savy} {:savy :ei-tama})))))

(deftest oletusarvottoman-sanaston-puuttuva-arvo-ei-tuota-luokkaa
  (with-redefs [sanasto/sanastot (assoc sanasto/sanastot :koe {:arvot #{:pieni :suuri}
                                                               :oletus nil})]
    (is (nil? (sanasto/luokka :koe)))
    (is (= "" (sanasto/luokat {:asetus :koe} {})))
    (is (= "ui-koe-pieni" (sanasto/luokat {:asetus :koe} {:asetus :pieni})))
    (is (= "ui-koe-suuri ui-vali-keski"
           (sanasto/luokat {:asetus :koe :vali :vali} {:asetus :suuri})))
    (is (thrown? #?(:clj AssertionError :cljs js/Error)
          (sanasto/luokka :koe :tuntematon)))))

(deftest nappivariantti-johtaa-nykyiset-nappiluokat
  (testing "kaikki kuusi varianttia kääntyvät nykyisiksi nappiluokiksi"
    (is (= {:ensisijainen "nappi-ensisijainen"
            :toissijainen "nappi-toissijainen"
            :reunaton "nappi-reunaton"
            :myonteinen "nappi-myonteinen"
            :kielteinen "nappi-kielteinen"
            :varoitus "nappi-varoitus"}
           (into {}
             (map (fn [variantti]
                    [variantti (sanasto/nappi-luokka variantti)]))
             (get-in sanasto/sanastot [:nappivariantti :arvot])))))
  (testing "tuntematon variantti hylätään"
    (is (thrown? #?(:clj AssertionError :cljs js/Error)
          (sanasto/nappi-luokka :pilla)))))

(deftest tekstivari-sanasto
  (is (= {:arvot #{:perus :toissijainen :varoitus :onnistui :virhe}
          :oletus :perus
          :less "sanasto.less"}
         (select-keys (:tekstivari sanasto/sanastot) [:arvot :oletus :less])))
  (is (= "ui-tekstivari-virhe" (sanasto/luokka :tekstivari :virhe)))
  (is (= "ui-tekstivari-perus" (sanasto/luokka :tekstivari))))

(deftest sisennys-sanastot-kattavat-nollauksen-ja-sivut
  (let [asteikko #{:minimi :pieni :keskipieni :keski :suuri :erittain-suuri :valtava}]
    (is (= (conj asteikko :ei) (get-in sanasto/sanastot [:sisennys :arvot])))
    (doseq [[sanasto-id kanava] [[:sisennys "--ui-sisennys"]
                                 [:ylasisennys "--ui-ylasisennys"]
                                 [:oikeasisennys "--ui-oikeasisennys"]
                                 [:alasisennys "--ui-alasisennys"]
                                 [:vasensisennys "--ui-vasensisennys"]]]
      (testing (str sanasto-id)
        (is (= (conj asteikko :ei) (get-in sanasto/sanastot [sanasto-id :arvot])))
        (is (= [:ei :minimi :pieni :keskipieni :keski :suuri :erittain-suuri :valtava]
               (get-in sanasto/sanastot [sanasto-id :jarjestys])))
        (is (= #{kanava} (get-in sanasto/sanastot [sanasto-id :kanavat])))
        (is (= :jaettu (get-in sanasto/sanastot [sanasto-id :omistaja])))))
    (is (= :keski (get-in sanasto/sanastot [:sisennys :oletus])))
    (doseq [sanasto-id [:ylasisennys :oikeasisennys :alasisennys :vasensisennys]]
      (is (contains? (get sanasto/sanastot sanasto-id) :oletus))
      (is (nil? (get-in sanasto/sanastot [sanasto-id :oletus]))))))

(deftest sisennys-sivut-ohittavat-yleisen-sanaston-luokkina
  (is (= "ui-sisennys-ei" (sanasto/luokka :sisennys :ei)))
  (is (= "ui-ylasisennys-suuri" (sanasto/luokka :ylasisennys :suuri)))
  (is (= "ui-oikeasisennys-ei" (sanasto/luokka :oikeasisennys :ei)))
  (is (nil? (sanasto/luokka :ylasisennys)))
  (is (= "ui-sisennys-ei ui-ylasisennys-suuri"
         (sanasto/luokat {:sisennys :sisennys :ylasisennys :ylasisennys}
           {:sisennys :ei :ylasisennys :suuri}))))

(deftest sanastovariaatio-sailyttaa-eksplisiittisen-nil-oletuksen
  (with-redefs [sanasto/sanastot (assoc sanasto/sanastot :koe
                                   {:arvot #{:ei :pieni}
                                    :jarjestys [:ei :pieni]
                                    :oletus nil})]
    (is (= [{:asetus :asetus
             :sanasto :koe
             :arvot [:ei :pieni]
             :oletus nil}]
           (sanasto/variaatiot {:asetus :koe})))))

(deftest savy-ja-leveys-sanastot
  (is (= {:arvot #{:ei :neutraali :info :varoitus :onnistui :virhe}
          :oletus :ei}
         (select-keys (:savy sanasto/sanastot) [:arvot :oletus])))
  (is (= {:arvot #{:pieni :keski :suuri :taysi}
          :oletus :suuri}
         (select-keys (:sailio-leveys sanasto/sanastot) [:arvot :oletus])))
  (is (= {:arvot #{:pieni :keski :suuri :taysi :sisalto}
          :oletus :taysi}
         (select-keys (:leveys sanasto/sanastot) [:arvot :oletus])))
  (is (= {:arvot #{:alku :keskelle :loppu}
          :oletus :alku}
         (select-keys (:tekstintasaus sanasto/sanastot) [:arvot :oletus])))
  (is (= {:arvot #{:perus :alaotsikko}
          :oletus :perus}
         (select-keys (:tekstityyli sanasto/sanastot) [:arvot :oletus])))
  (is (= {:arvot #{:pilleri :tunniste}
          :oletus :pilleri}
         (select-keys (:merkki-muoto sanasto/sanastot) [:arvot :oletus])))
  (is (= {:arvot #{:tasainen :1-4 :2-1 :7-5 :5-7}
          :oletus :tasainen}
         (select-keys (:ruudukko-jako sanasto/sanastot) [:arvot :oletus]))))

(deftest reuna-sanasto-on-jaettu-savysta-erillinen
  (is (= {:arvot #{:ei :neutraali :info :varoitus :onnistui :virhe}
          :oletus :ei
          :less "sanasto.less"}
         (select-keys (:reuna sanasto/sanastot) [:arvot :oletus :less])))
  (is (= "ui-reuna-info" (sanasto/luokka :reuna :info)))
  (is (= "ui-reuna-ei" (sanasto/luokka :reuna)))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (sanasto/luokka :reuna :pilla))))

(deftest sanastovariaatio-ohjaimet-ovat-vakaita
  (is (= [{:asetus :leveys
           :sanasto :leveys
           :arvot [:pieni :keski :suuri :sisalto :taysi]
           :oletus :taysi}
          {:asetus :savy
           :sanasto :savy
           :arvot [:ei :info :neutraali :onnistui :varoitus :virhe]
           :oletus :ei}]
         (sanasto/variaatiot {:savy :savy :leveys :leveys})))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (sanasto/variaatiot {:leveys :tuntematon}))))

(def ^:private yleisen-sanaston-poikkeukset
  {:tekstityyli "Typografinen tyyli on yleinen käsite, vaikka tekstirooli on tällä hetkellä ainoa käyttäjä."
   :tekstivari "Semanttinen tekstiväri on yleinen käsite, vaikka tekstirooli on tällä hetkellä ainoa käyttäjä."
   :tekstintasaus "Tekstin tasaus on yleinen käsite, vaikka tietolista on tällä hetkellä ainoa käyttäjä."
   :paatasaus "Päätasaus on yleinen layout-käsite, vaikka vaaka on tällä hetkellä ainoa käyttäjä."
   :ristitasaus "Ristitasaus on yleinen layout-käsite, vaikka vaaka on tällä hetkellä ainoa käyttäjä."})

(deftest sanastojen-omistajat-johdetaan-rekisterista
  (let [kayttajat (reduce (fn [tulos {:keys [id sanastot]}]
                            (reduce-kv (fn [tulos _ sanasto-id]
                                         (update tulos sanasto-id (fnil conj #{}) id))
                              tulos sanastot))
                    {}
                    rekisteri/komponentit)]
    (doseq [[sanasto-id {:keys [omistaja]}] sanasto/sanastot
            :let [kayttavat (get kayttajat sanasto-id #{})]]
      (testing (str sanasto-id)
        (is (or (= omistaja :jaettu)
              (= omistaja :legacy)
              (contains? (set (map :id rekisteri/komponentit)) omistaja)))
        (if (= omistaja :legacy)
          (is (= :legacy omistaja) "Legacy-sanasto on nimetty poikkeus")
          (if (= omistaja :jaettu)
            (is (or (<= 2 (count kayttavat))
                  (contains? yleisen-sanaston-poikkeukset sanasto-id))
              (str "Sanastolla " sanasto-id " pitää olla vähintään kaksi käyttäjää tai perusteltu poikkeus"))
            (is (= #{omistaja} kayttavat)
              (str "Komponentin oma sanasto " sanasto-id " kuuluu vain omistajalle " omistaja))))))))

(defn sanaston-nimivirheet [sanastot komponentit]
  (into []
    (keep (fn [[id {:keys [omistaja]}]]
            (when (or (not (keyword? id))
                    (namespace id)
                    (not (re-matches #"[a-z][a-z0-9-]*" (name id)))
                    (and (= :jaettu omistaja)
                      (or (str/includes? (name id) "-") (contains? komponentit id))))
              (str "Sanaston " id " nimen pitää olla nimiavaruudeton ASCII-avainsana; "
                "jaetun nimen pitää olla yksi sana eikä komponentin id. Nimeä sanasto uudelleen."))))
    sanastot))

(defn tarpeettomat-poikkeukset [poikkeukset kayttajat]
  (into []
    (for [id (keys poikkeukset)
          :when (<= 2 (count (get kayttajat id)))]
      (str "Sanastolla " id " on vähintään kaksi käyttäjää. Poista tarpeeton jaetun sanaston poikkeus."))))

(deftest nimisaannot-tunnistavat-virheelliset-sanastot
  (let [komponentit #{:kortti :iso-kortti}
        virheet (sanaston-nimivirheet
                  {:hyva {:omistaja :jaettu :arvot #{:erittain-suuri}}
                   :liian-pitka {:omistaja :jaettu}
                   :kortti {:omistaja :jaettu}
                   :avaruus/vali {:omistaja :jaettu}
                   :iso-kortti-savy {:omistaja :iso-kortti}}
                  komponentit)]
    (is (= 3 (count virheet)))
    (doseq [nimi [":liian-pitka" ":kortti" ":avaruus/vali"]]
      (is (some #(str/includes? % nimi) virheet)))
    (is (empty? (sanaston-nimivirheet sanasto/sanastot (set (map :id rekisteri/komponentit)))))))

(deftest jaetun-sanaston-tarpeeton-poikkeus-tunnistetaan
  (let [poikkeukset {:yksi "Yleinen merkitys" :kaksi "Yleinen merkitys"}
        virheet (tarpeettomat-poikkeukset poikkeukset {:yksi #{:a} :kaksi #{:a :b}})]
    (is (= 1 (count virheet)))
    (is (some #(str/includes? % ":kaksi") virheet))
    (is (empty? (tarpeettomat-poikkeukset yleisen-sanaston-poikkeukset
                  (reduce (fn [tulos {:keys [id sanastot]}]
                            (reduce-kv (fn [tulos _ sanasto-id]
                                         (update tulos sanasto-id (fnil conj #{}) id))
                              tulos sanastot))
                    {} rekisteri/komponentit))))))

(deftest komponentin-oman-sanaston-nimi-alkaa-omistajalla
  (doseq [[sanasto-id {:keys [omistaja]}] sanasto/sanastot
          :when (not (#{:jaettu :legacy} omistaja))]
    (is (str/starts-with? (name sanasto-id) (str (name omistaja) "-"))
      (str "Nimeä sanasto " sanasto-id " omistajan " omistaja " etuliitteellä ja yhdysmerkillä"))))

(deftest jaettu-leveyssanasto
  (is (= "ui-leveys-sisalto" (sanasto/luokka :leveys :sisalto)))
  (is (= [:pieni :keski :suuri :sisalto :taysi]
         (get-in sanasto/sanastot [:leveys :jarjestys])))
  (is (= :taysi (get-in sanasto/sanastot [:leveys :oletus]))))

(defn kanavaomistajuusvirheet [sanastot]
  (let [omistajat (reduce-kv (fn [tulos id {:keys [kanavat]}]
                               (reduce #(update %1 %2 (fnil conj #{}) id) tulos kanavat))
                    {} sanastot)]
    (into []
      (for [[kanava ids] omistajat
            :when (< 1 (count ids))]
        (str "Kanavalla " kanava " on useita sanasto-omistajia " (pr-str ids)
          ". Erota kanavat tai nimeä perusteltu poikkeus.")))))

(deftest kanavalla-on-yksi-sanasto-omistaja
  (let [sanastot {:a {:kanavat #{"--ui-yhteinen" "--ui-toinen"}}
                  :b {:kanavat #{"--ui-oma"}}}
        ristiriita (assoc-in sanastot [:b :kanavat] #{"--ui-yhteinen"})]
    (is (empty? (kanavaomistajuusvirheet sanastot)))
    (let [virhe (first (kanavaomistajuusvirheet ristiriita))]
      (is (string? virhe))
      (is (and virhe (str/includes? virhe "--ui-yhteinen")))
      (is (and virhe (str/includes? virhe ":a") (str/includes? virhe ":b")))))
  (is (empty? (kanavaomistajuusvirheet sanasto/sanastot))))

(deftest sanastojen-kanavat-on-ilmoitettu
  (doseq [[nimi {:keys [kanavat omistaja toteutus]}] sanasto/sanastot]
    (testing (str nimi)
      (is (set? kanavat) "kanavat ilmoitetaan joukkona")
      (if (or (= :legacy omistaja) (= :renderoija toteutus))
        (is (empty? kanavat) "legacy ja renderöijä eivät kirjoita sanastokanavia")
        (is (seq kanavat) "LESS-sanasto kirjoittaa vähintään yhden kanavan")))))

(deftest sanastoilla-on-metadata
  (doseq [[nimi {:keys [arvot oletus kuvaus omistaja less toteutus] :as maaritys}] sanasto/sanastot]
    (testing (str nimi)
      (is (string? kuvaus) "kuvaus on merkkijono")
      (is (not (str/blank? kuvaus)) "kuvaus ei ole tyhjä")
      (is (keyword? omistaja) "omistaja on avainsana")
      (if (= :renderoija toteutus)
        (is (nil? less) "renderöijäsanasto ei tarvitse LESS-tiedostoa")
        (is (and (string? less) (not (str/blank? less))) "less on tiedostonimi"))
      (is (contains? maaritys :oletus) "oletus määritellään myös silloin, kun sitä ei ole")
      (is (or (nil? oletus) (contains? arvot oletus)) "oletus kuuluu arvoihin tai on nil"))))

(deftest vaaka-tasaukset-ovat-sanastoja
  (is (= {:arvot #{:alku :keskelle :loppu :valiin}
          :oletus :alku
          :less "sanasto.less"}
         (select-keys (:paatasaus sanasto/sanastot) [:arvot :oletus :less])))
  (is (= {:arvot #{:alku :keskelle :loppu :venyta}
          :oletus :keskelle
          :less "sanasto.less"}
         (select-keys (:ristitasaus sanasto/sanastot) [:arvot :oletus :less])))
  (is (= "ui-paatasaus-valiin" (sanasto/luokka :paatasaus :valiin)))
  (is (= "ui-ristitasaus-venyta" (sanasto/luokka :ristitasaus :venyta)))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (sanasto/luokka :paatasaus :venyta))))

(deftest otsikkoleveys-on-sanasto
  (testing "tietolistan otsikkoleveys käyttää sanastoa, oletus keski"
    (is (= {:arvot #{:pieni :keski :suuri} :oletus :keski}
           (select-keys (get sanasto/sanastot :tietolista-otsikkoleveys) [:arvot :oletus])))
    (is (= "ui-tietolista-otsikkoleveys-suuri" (sanasto/luokka :tietolista-otsikkoleveys :suuri)))))

(deftest asteikkojen-jarjestys-on-pienimmasta-suurimpaan
  (doseq [[nimi {:keys [arvot jarjestys]}] sanasto/sanastot
          :when jarjestys]
    (is (= arvot (set jarjestys)) (str nimi ": arvot johdetaan järjestyksestä"))
    (is (apply distinct? jarjestys) (str nimi ": järjestyksessä ei ole toistoa")))
  (is (= [:minimi :pieni :keskipieni :keski :suuri :erittain-suuri :valtava]
         (get-in sanasto/sanastot [:vali :jarjestys]))))

(deftest jarjestetyt-arvot-noudattaa-asteikkoa-ja-aakkosia
  (is (= [:minimi :pieni :keskipieni :keski :suuri :erittain-suuri :valtava]
         (sanasto/jarjestetyt-arvot (:vali sanasto/sanastot))))
  (is (= (vec (sort-by name (:arvot (:savy sanasto/sanastot))))
         (sanasto/jarjestetyt-arvot (:savy sanasto/sanastot)))))

(deftest merkitys-ja-tasaussanastot-jakavat-perusjoukon
  (let [{savy :arvot} (:savy sanasto/sanastot)
        {reuna :arvot} (:reuna sanasto/sanastot)
        {teksti :arvot} (:tekstintasaus sanasto/sanastot)]
    (is (= savy reuna) "savy ja reuna eivät eriä")
    (is (clojure.set/subset? teksti (:arvot (:paatasaus sanasto/sanastot))))
    (is (clojure.set/subset? teksti (:arvot (:ristitasaus sanasto/sanastot))))))

(deftest etuliite-johdetaan-nimesta
  (is (= "ui-vali" (sanasto/etuliite :vali)))
  (is (= "nappi" (sanasto/etuliite :nappivariantti)) "legacy-poikkeus on nimetty sanastossa")
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (sanasto/etuliite :tuntematon))))

(deftest arvo-kysely-validoi-sanaston
  (is (sanasto/arvo? :tietolista-otsikkoleveys :keski))
  (is (not (sanasto/arvo? :tietolista-otsikkoleveys :massiivinen)))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (sanasto/arvo? :tuntematon :keski))))
