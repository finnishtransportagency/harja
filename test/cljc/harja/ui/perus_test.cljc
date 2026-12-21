(ns harja.ui.perus-test
  "Shared-komponenttien sopimus hiccup-tasolla: id-yhteydet, roolit ja arvojen välitys."
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [clojure.walk :as walk]
            [harja.ui.perus :as ui]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

(deftest poistettua-valintaryhmaa-ei-ole-public-apina
  (is (nil? (ns-resolve 'harja.ui.perus 'valintaryhma))))

(defn- loyda
  "Palauttaa ensimmäisen hiccup-elementin, jonka tagi on `tagi` ja joka täyttää `ehto`:n."
  [hiccup tagi ehto]
  (let [tulos (atom nil)]
    (walk/postwalk
      (fn [x]
        (when (and (vector? x) (= tagi (first x)) (nil? @tulos)
                (ehto (when (map? (second x)) (second x))))
          (reset! tulos x))
        x)
      hiccup)
    @tulos))

(defn- attribuutit [elementti]
  (when (map? (second elementti)) (second elementti)))

(deftest tekstirooli-renderoi-kappaleen-ja-vakaan-ankkurin
  (let [renderoi (ns-resolve 'harja.ui.perus 'tekstirooli)]
    (is (ifn? renderoi) "tekstirooli-komponentti puuttuu public API:sta")
    (when renderoi
      (let [hiccup (renderoi {:teksti "Tarjouksen mukaisten tavoitehintojen syöttö."
                              :tyyli :alaotsikko
                              :data-cy "tarjoushinnat-kuvaus"})]
        (is (= :p (first hiccup)))
        (is (= "ui-tekstirooli ui-tekstityyli-alaotsikko ui-tekstivari-perus" (:class (attribuutit hiccup))))
        (is (= "tarjoushinnat-kuvaus" (:data-cy (attribuutit hiccup))))
        (is (= "Tarjouksen mukaisten tavoitehintojen syöttö." (get hiccup 2)))))))

(deftest tekstirooli-valitsee-tekstivarin
  (is (= "ui-tekstirooli ui-tekstityyli-perus ui-tekstivari-virhe"
         (:class (attribuutit (ui/tekstirooli {:teksti "Virhe" :vari :virhe})))))
  (is (= "ui-tekstirooli ui-tekstityyli-perus ui-tekstivari-perus"
         (:class (attribuutit (ui/tekstirooli {:teksti "Oletus"})))))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/tekstirooli {:teksti "Urakka" :vari :mainos}))))

(deftest tekstirooli-hylkaa-tuntemattoman-tekstityylin
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/tekstirooli {:teksti "Urakka" :tyyli :mainos}))))

(deftest tekstirooli-tukee-rivielementtia
  (let [hiccup (ui/tekstirooli {:teksti "Avoin"
                                :elementti :rivi
                                :data-cy "tilateksti"})]
    (is (= :span (first hiccup)))
    (is (= "ui-tekstirooli ui-tekstityyli-perus ui-tekstivari-perus"
           (:class (attribuutit hiccup))))
    (is (= "tilateksti" (:data-cy (attribuutit hiccup))))))

(deftest tekstirooli-hylkaa-tuntemattoman-elementin
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/tekstirooli {:teksti "Urakka" :elementti :otsikko}))))

(deftest laatikko-renderoi-nimetyn-pinnan-reunan-sisennyksen-ja-leveyden
  (let [hiccup (ui/laatikko {:savy :info
                             :reuna :varoitus
                             :sisennys :pieni
                             :leveys :sisalto
                             :data-cy "kohdistus"}
                 [:span "Sisältö"])]
    (is (= :div (first hiccup)))
    (is (= "ui-laatikko ui-savy-info ui-sisennys-pieni ui-vali-keski ui-leveys-sisalto ui-reuna-varoitus"
           (:class (attribuutit hiccup))))
    (is (= "kohdistus" (:data-cy (attribuutit hiccup))))
    (is (= [:span "Sisältö"] (get hiccup 2)))))

(deftest laatikko-erottaa-sisennyksen-ja-valin
  (let [attribuutit (attribuutit (ui/laatikko {:sisennys :pieni :vali :suuri}))]
    (is (= "ui-laatikko ui-savy-ei ui-sisennys-pieni ui-vali-suuri ui-leveys-taysi ui-reuna-ei"
           (:class attribuutit)))))

(deftest laatikko-tukee-sivukohtaista-sisennysta-ja-nollausta
  (let [hiccup (ui/laatikko {:sisennys :keski
                             :ylasisennys :suuri
                             :oikeasisennys :ei}
                 [:span "Sisältö"])
        luokat (:class (attribuutit hiccup))]
    (is (str/includes? luokat "ui-sisennys-keski"))
    (is (str/includes? luokat "ui-ylasisennys-suuri"))
    (is (str/includes? luokat "ui-oikeasisennys-ei"))
    (is (not (str/includes? luokat "ui-alasisennys")))
    (is (thrown? #?(:clj AssertionError :cljs js/Error)
          (ui/laatikko {:vasensisennys :massiivinen})))))

(deftest laatikko-hylkaa-tuntemattomat-nimetyt-arvot
  (doseq [asetukset [{:savy :mainos}
                     {:reuna :mainos}
                     {:sisennys :massiivinen}
                     {:vali :massiivinen}
                     {:leveys :massiivinen}]]
    (is (thrown? #?(:clj AssertionError :cljs js/Error)
          (ui/laatikko asetukset)))))

(deftest lomake-omistaa-formin-submit-rakenteen
  (let [oletus-ehkaisty? (atom false)
        submit-kutsuja (atom 0)
        lomake (ui/lomake
                 {:id "urakan-lisays"
                  :otsikko "Lisää urakka"
                  :submit-fn #(swap! submit-kutsuja inc)
                  :vali :pieni
                  :data-cy "urakan-lisays-lomake"}
                 [:div {:data-cy "urakan-lisays-kentat"}])]
    (is (= :form (first lomake)))
    (is (= {:id "urakan-lisays"
            :class "ui-lomake ui-vali-pieni"
            :data-cy "urakan-lisays-lomake"
            :aria-labelledby "urakan-lisays-otsikko"}
           (dissoc (attribuutit lomake) :on-submit)))
    (is (fn? (:on-submit (attribuutit lomake))))
    (is (= "urakan-lisays-otsikko"
           (:id (attribuutit
                  (loyda lomake :h2 (constantly true))))))
    (is (some? (loyda lomake :div
                 #(= "urakan-lisays-kentat" (:data-cy %)))))
    ((:on-submit (attribuutit lomake))
     #?(:clj {:preventDefault #(reset! oletus-ehkaisty? true)}
        :cljs #js {:preventDefault #(reset! oletus-ehkaisty? true)}))
    (is @oletus-ehkaisty?)
    (is (= 1 @submit-kutsuja))))

(deftest lomake-vaatii-id-n-ja-submit-callbackin
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/lomake {:submit-fn identity})))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/lomake {:id "urakan-lisays"}))))

(deftest kenttaryhma-yhdistaa-labelin-ohjeen-ja-virheen-kenttaan
  (let [saatu (atom nil)
        hiccup (ui/kenttaryhma
                 {:otsikko "Nimi" :id "nimi" :ohje "Anna nimi." :virhe "Nimi puuttuu"
                  :pakollinen? true}
                 (fn [attribuutit] (reset! saatu attribuutit) [:input]))]
    (is (= "nimi" (:for (attribuutit (loyda hiccup :label (constantly true)))))
      "label osoittaa kentän id:hen")
    (is (= {:id "nimi"
            :aria-describedby "nimi-ohje nimi-virhe"
            :aria-invalid true
            :aria-required true}
           @saatu)
      "kenttä saa id:n ja kuvaus-/virheyhteydet")
    (is (= "nimi-ohje" (:id (attribuutit (loyda hiccup :p.ui-ohje (constantly true))))))
    (is (= {:id "nimi-virhe" :role "alert"}
           (attribuutit (loyda hiccup :p.ui-virhe (constantly true)))))))

(deftest kenttaryhma-ilman-ohjetta-ja-virhetta-ei-viittaa-puuttuviin-elementteihin
  (let [saatu (atom nil)]
    (ui/kenttaryhma {:otsikko "Nimi" :id "nimi"}
      (fn [attribuutit] (reset! saatu attribuutit) [:input]))
    (is (= {:id "nimi"} @saatu))))

(deftest kenttaryhma-hyvaksyy-valmiin-hiccupin
  (is (some? (loyda (ui/kenttaryhma {:otsikko "Nimi" :id "nimi"} [:input#nimi])
               :input#nimi (constantly true)))))

(deftest tilaviesti-renderoi-sailion-aina-ja-valitsee-roolin-tilan-mukaan
  (testing "virhe on alert, muut status"
    (is (= "alert" (:role (attribuutit (ui/tilaviesti {:tila :virhe :viesti "Virhe"})))))
    (is (= "status" (:role (attribuutit (ui/tilaviesti {:tila :lataus :viesti "Ladataan"})))))
    (is (= "status" (:role (attribuutit (ui/tilaviesti {:tila :onnistui :viesti "Valmis"}))))))
  (testing "tyhjä viesti säilyttää säiliön, jotta ruudunlukija huomaa muutoksen"
    (is (some? (ui/tilaviesti {:tila :onnistui :viesti nil}))))
  (testing "tuntematon tila hylätään"
    (is (thrown? #?(:clj AssertionError :cljs js/Error)
          (ui/tilaviesti {:tila :tuntematon :viesti "x"})))))

(deftest suodatin-antaa-kentalle-id-n-ja-ohittaa-puuttuvan-labelin
  (let [saatu (atom nil)
        otsikollinen (ui/suodatin {:otsikko "Urakka" :id "urakka"}
                       (fn [attribuutit] (reset! saatu attribuutit) [:input]))
        otsikoton (ui/suodatin {:data-cy "valinta"} [:input])]
    (is (= {:id "urakka"} @saatu))
    (is (= "urakka" (:for (attribuutit (loyda otsikollinen :label (constantly true))))))
    (is (nil? (loyda otsikoton :label (constantly true))))
    (is (= "ui-suodatin ui-leveys-taysi ui-suodatin-ilman-otsikkoa"
           (:class (attribuutit otsikoton))))
    (is (= "valinta" (:data-cy (attribuutit otsikoton))))))

(deftest vaaka-renderoi-lapset-ja-public-api-luokat
  (let [hiccup (ui/vaaka {:data-cy "toiminnot"
                          :vali :suuri
                          :rivita? true
                          :tasaus :valiin
                          :ristitasaus :loppu}
                 [:button "Tallenna"]
                 [:button "Peruuta"])]
    (is (= "ui-vaaka ui-vali-suuri ui-vaaka-rivita ui-paatasaus-valiin ui-ristitasaus-loppu"
           (:class (attribuutit hiccup))))
    (is (= "toiminnot" (:data-cy (attribuutit hiccup))))
    (is (= [[:button "Tallenna"] [:button "Peruuta"]]
           (subvec hiccup 2)))))

(deftest vaaka-hylkaa-tuntemattomat-asetelmat
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/vaaka {:vali :massiivinen} [:button "Tallenna"])))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/vaaka {:rivita? :kylla} [:button "Tallenna"])))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/vaaka {:tasaus :satunnaisesti} [:button "Tallenna"])))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/vaaka {:ristitasaus :diagonaali} [:button "Tallenna"]))))

(deftest sailio-renderoi-tokenit-ja-ei-aseta-marginaalia
  (let [hiccup (ui/sailio {:data-cy "sivu"
                           :leveys :suuri
                           :sisareuna :pieni}
                 [:main "Sisältö"])]
    (is (= "ui-sailio ui-sailio-leveys-suuri ui-vali-pieni"
           (:class (attribuutit hiccup))))
    (is (= "sivu" (:data-cy (attribuutit hiccup))))
    (is (nil? (:style (attribuutit hiccup))))
    (is (= [:main "Sisältö"] (get hiccup 2)))))

(deftest sailio-hylkaa-tuntemattomat-tokenit
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/sailio {:leveys :tayteleveys} [:main])))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/sailio {:sisareuna :ei-vapaata-css} [:main]))))

(deftest sailio-tukee-tayden-leveyden-sanastoa
  (is (= "ui-sailio ui-sailio-leveys-taysi ui-vali-pieni"
         (:class (attribuutit
                   (ui/sailio {:leveys :taysi
                               :sisareuna :pieni}
                     [:main]))))))

(deftest sailio-keskittaa-vain-kun-keskita-on-tosi
  (is (= "ui-sailio ui-sailio-leveys-suuri ui-vali-keski ui-sailio-keskita"
         (:class (attribuutit (ui/sailio {:keskita? true} [:main])))))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/sailio {:keskita? :kylla} [:main]))))

(deftest osio-yhdistaa-otsikon-ja-sisallon-saavutettavasti
  (let [hiccup (ui/osio {:id "urakkakatsaus"
                         :otsikko "Urakan yhteenveto"
                         :otsikkotaso 3
                         :vali :pieni}
                 [:p "Sisältö"])]
    (is (= "urakkakatsaus-otsikko" (:aria-labelledby (attribuutit hiccup))))
    (is (= "urakkakatsaus" (:data-cy (attribuutit hiccup))))
    (is (= "ui-osio ui-vali-pieni" (:class (attribuutit hiccup))))
    (is (= "urakkakatsaus-otsikko"
           (:id (attribuutit (loyda hiccup :h3 (constantly true))))))
    (is (= [:p "Sisältö"]
           (get (loyda hiccup :div
                  #(= "ui-osio-sisalto" (:class %)))
             2)))))

(deftest otsikkotaso-renderoidaan-kokonaislukuna
  (let [osio (ui/osio {:id "osio" :otsikko "Otsikko" :otsikkotaso 2.0})
        kortti (ui/kortti {:id "kortti" :otsikko "Otsikko" :otsikkotaso 2.0})]
    (is (some? (loyda osio :h2 (constantly true))))
    (is (some? (loyda kortti :h2 (constantly true))))))

(deftest osio-ei-renderoi-tyhjaa-sisalto-wrapperia
  (doseq [lapset [[] [nil] [false nil]]
          :let [hiccup (apply ui/osio {:id "urakkakatsaus"
                                       :otsikko "Urakan yhteenveto"} lapset)]]
    (is (nil? (loyda hiccup :div
                #(= "ui-osio-sisalto" (:class %)))))))

(deftest osio-hylkaa-puuttuvan-id-n-ja-tuntemattoman-otsikkotason
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/osio {:otsikko "Otsikko"} [:p "Sisältö"])))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/osio {:id "osio" :otsikko "Otsikko" :otsikkotaso 7} [:p "Sisältö"]))))

(deftest ruudukon-kokonaislukuarvo-renderoidaan-kokonaislukuna
  (is (str/includes? (:class (attribuutit (ui/ruudukko {:palstoja 2.0}))) "ui-ruudukko-palstoja-2"))
  (is (not (str/includes? (:class (attribuutit (ui/ruudukko {:palstoja 2.0}))) "ui-ruudukko-palstoja-2.0"))))

(deftest ruudukko-renderoi-rajatun-palstamaaran-ja-valin
  (doseq [palstoja [1 2 3 4 5 6]]
    (let [hiccup (ui/ruudukko {:data-cy "yhteenvedot"
                               :palstoja palstoja
                               :vali :suuri}
                   [:article "A"])]
      (is (= (str "ui-ruudukko ui-ruudukko-palstoja-" palstoja
               " ui-ruudukko-jako-tasainen ui-vali-suuri")
             (:class (attribuutit hiccup))))
      (is (= "yhteenvedot" (:data-cy (attribuutit hiccup))))
      (is (= 1 (count (subvec hiccup 2)))))))

(deftest ruudukko-hyvaksyy-responsiivisen-palstamaaran
  (doseq [jako [nil :tasainen]]
    (let [asetukset (cond-> {:palstoja {:oletus 3 :kapea 2}}
                      jako (assoc :jako jako))
          luokat (:class (attribuutit (ui/ruudukko asetukset)))]
      (is (str/includes? luokat "ui-ruudukko-palstoja-3"))
      (is (str/includes? luokat "ui-ruudukko-palstoja-kapea-2"))))
  (doseq [palstoja (range 1 7)]
    (let [luokat (:class (attribuutit (ui/ruudukko {:palstoja {:oletus palstoja :kapea palstoja}})))]
      (is (str/includes? luokat (str "ui-ruudukko-palstoja-" palstoja)))
      (is (str/includes? luokat (str "ui-ruudukko-palstoja-kapea-" palstoja))))))

(deftest ruudukko-hylkaa-virheellisen-responsiivisen-palstamaaran
  (doseq [asetukset [{:palstoja nil}
                     {:palstoja {}}
                     {:palstoja {:oletus 3}}
                     {:palstoja {:kapea 2}}
                     {:palstoja {:oletus 3 :kapea nil}}
                     {:palstoja {:oletus 3 :kapea 7}}
                     {:palstoja {:oletus 3 :kapea 1.5}}
                     {:palstoja {:oletus 3 :kapea 2 :mobiili 1}}
                     {:palstoja {:oletus 3 :kapea {:oletus 2}}}
                     {:palstoja {:oletus 3 :kapea 2} :jako :2-1}]]
    (is (thrown? #?(:clj AssertionError :cljs js/Error)
          (ui/ruudukko asetukset)) (pr-str asetukset))))

(deftest ruudukon-karttavalidointi-toimii-ilman-assertteja
  (with-redefs [asetusvalidointi/varmista! (fn [& _] nil)]
    (is (thrown? #?(:clj AssertionError :cljs js/Error)
          (ui/ruudukko {:palstoja {:oletus 3 :kapea 2} :jako :2-1})))))

(deftest ruudukko-renderoi-epasymmetrisen-jaon
  (doseq [jako [:1-4 :2-1 :7-5 :5-7]]
    (let [hiccup (ui/ruudukko {:jako jako}
                   [:article "Ensimmäinen"]
                   [:article "Toinen"])]
      (is (= (str "ui-ruudukko ui-ruudukko-palstoja-2 ui-ruudukko-jako-"
               (name jako) " ui-vali-keski")
             (:class (attribuutit hiccup)))))))

(deftest ruudukko-hylkaa-tuettamattoman-palstamaaran
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/ruudukko {:palstoja 0} [:article])))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/ruudukko {:palstoja 7} [:article])))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/ruudukko {:vali :vapaa} [:article]))))

(deftest ruudukko-hylkaa-tuettamattoman-jaon
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/ruudukko {:jako :vapaa} [:article]))))

(deftest kortti-asettaa-savy-sanaston-oletuksen-ja-arvon
  (is (= "ui-kortti ui-savy-ei ui-reuna-ei ui-sisennys-keski ui-vali-keski"
         (:class (attribuutit (ui/kortti {:id "kortti"})))))
  (is (= "ui-kortti ui-savy-info ui-reuna-ei ui-sisennys-keski ui-vali-keski"
         (:class (attribuutit (ui/kortti {:id "kortti" :savy :info})))))
  (is (= "ui-kortti ui-savy-ei ui-reuna-onnistui ui-sisennys-keski ui-vali-keski"
         (:class (attribuutit (ui/kortti {:id "kortti" :reuna :onnistui})))))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/kortti {:id "kortti" :savy :tuntematon})))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/kortti {:id "kortti" :reuna :mainos}))))

(deftest avattava-kortti-kayttaa-natiivipainiketta-ja-kontrolloitua-tilaa
  (let [muutos (atom nil)
        hiccup (ui/kortti {:id "tavoitehinnan-ylitys"
                           :otsikko "Tavoitehinnan ylitys"
                           :avattava? true
                           :auki? false
                           :vaihda-fn #(reset! muutos %)}
                 [:p "Päätöksen sisältö"])
        avauspainike (loyda hiccup :button
                       #(= "tavoitehinnan-ylitys-avauspainike" (:id %)))
        sisalto (loyda hiccup :div
                  #(= "tavoitehinnan-ylitys-sisalto" (:id %)))
        avausikoni (loyda avauspainike :img
                     #(= "ui-kortti-avausikoni-kuva" (:class %)))]
    (is (= {:id "tavoitehinnan-ylitys-avauspainike"
            :type "button"
            :aria-expanded false
            :aria-controls "tavoitehinnan-ylitys-sisalto"
            :data-cy "tavoitehinnan-ylitys-avauspainike"
            :class "ui-kortti-avauspainike"}
           (dissoc (attribuutit avauspainike) :on-click)))
    (is (= true (:hidden (attribuutit sisalto))))
    (is (= "images/harja-icons/navigation/down.svg" (:src (attribuutit avausikoni))))
    (is (= "" (:alt (attribuutit avausikoni))))
    (is (= true (:aria-hidden (attribuutit avausikoni))))
    ((:on-click (attribuutit avauspainike)) nil)
    (is (= true @muutos))))

(deftest avattava-kortti-hylkaa-puuttuvan-tilan-ja-otsikon
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/kortti {:id "kortti"
                    :avattava? true
                    :auki? true
                    :vaihda-fn identity})))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/kortti {:id "kortti"
                    :otsikko "Kortti"
                    :avattava? true
                    :vaihda-fn identity})))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/kortti {:id "kortti"
                    :otsikko "Kortti"
                    :avattava? true
                    :auki? true}))))

(deftest merkki-renderoi-tekstin-ja-savy-sanaston
  (let [hiccup (ui/merkki {:id "paatos-tila"
                           :teksti "Päätetty"
                           :savy :onnistui
                           :muoto :tunniste})]
    (is (= :span (first hiccup)))
    (is (= "paatos-tila" (:id (attribuutit hiccup))))
    (is (= "paatos-tila" (:data-cy (attribuutit hiccup))))
    (is (= "ui-merkki ui-savy-onnistui ui-merkki-muoto-tunniste" (:class (attribuutit hiccup))))
    (is (= "Päätetty" (nth hiccup 2)))))

(deftest merkki-hylkaa-puuttuvat-tiedot-ja-tuntemattoman-savyn
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/merkki {:teksti "Avoin"})))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/merkki {:id "paatos-tila"})))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/merkki {:id "paatos-tila" :teksti 1})))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/merkki {:id "paatos-tila" :teksti "Avoin" :savy :tuntematon})))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/merkki {:id "paatos-tila" :teksti "Avoin" :muoto :neliö}))))

(deftest kortti-voi-sijoittaa-merkin-otsikon-jalkeen
  (let [hiccup (ui/kortti {:id "paatos"
                           :otsikko "Tavoitehinnan muutokset"
                           :merkki {:teksti "Avoin"
                                    :savy :varoitus
                                    :muoto :tunniste}
                           :merkki-sijainti :otsikon-jalkeen}
                 [:p "Sisältö"])
        otsikkorivi (loyda hiccup :div
                      #(= "ui-kortti-otsikkorivi" (:class %)))
        merkki-komponentti (last otsikkorivi)]
    (is (some? (loyda otsikkorivi :h3 (constantly true))))
    (is (= ui/merkki (first merkki-komponentti)))
    (is (= "ui-merkki ui-savy-varoitus ui-merkki-muoto-tunniste"
           (:class (attribuutit
                     ((first merkki-komponentti) (second merkki-komponentti))))))
    (is (nil? (loyda hiccup :div #(= "ui-kortti-toiminto" (:class %)))))))

(deftest kortti-hylkaa-tuntemattoman-merkkisijainnin
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/kortti {:id "paatos"
                    :merkki-sijainti :satunnainen}))))

(deftest kortti-hylkaa-tuntemattoman-merkki-asetuksen
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/kortti {:id "kortti"
                    :otsikko "Kortti"
                    :merkki {:teksti "Avoin" :variantti :pilla}}))))

(deftest kenttaryhma-ja-suodatin-asettavat-leveyden
  (is (= "ui-kenttaryhma ui-leveys-taysi"
         (:class (attribuutit
                   (ui/kenttaryhma {:id "nimi" :otsikko "Nimi"} [:input])))))
  (is (= "ui-kenttaryhma ui-leveys-pieni"
         (:class (attribuutit
                   (ui/kenttaryhma {:id "nimi" :otsikko "Nimi" :leveys :pieni}
                     [:input])))))
  (is (= "ui-suodatin ui-leveys-suuri ui-suodatin-ilman-otsikkoa"
         (:class (attribuutit
                   (ui/suodatin {:id "haku" :leveys :suuri} [:input])))))
  (is (= "ui-suodatin ui-leveys-sisalto ui-suodatin-ilman-otsikkoa"
         (:class (attribuutit
                   (ui/suodatin {:id "haku" :leveys :sisalto} [:input])))))
  (is (= "ui-suodatin ui-leveys-taysi ui-suodatin-ilman-otsikkoa"
         (:class (attribuutit (ui/suodatin {:id "haku"} [:input])))))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/kenttaryhma {:id "nimi" :otsikko "Nimi" :leveys :massiivinen}
          [:input])))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/suodatin {:id "haku" :leveys :vapaa} [:input]))))

(deftest luokka-lisataan-juurielementille
  (is (= "ui-pino ui-vali-keski oma" (:class (attribuutit (ui/pino {:luokka "oma"})))))
  (is (= "ui-toimintoryhma" (:class (attribuutit (ui/toimintoryhma {}))))))

(deftest pino-valitsee-valin-nimetyn-tokenin-mukaan
  (is (= "ui-pino ui-vali-pieni" (:class (attribuutit (ui/pino {:vali :pieni})))))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/pino {:vali :vapaa}))))

(deftest tietolista-renderoi-semanttiset-rivit-ja-sailyttaa-hiccup-arvon
  (let [hiccup (ui/tietolista {:data-cy "urakan-tiedot"
                               :otsikkoleveys :suuri
                               :arvojen-tasaus :loppu
                               :tiivis? true
                               :viivat? false
                               :rivit [{:otsikko "Urakka" :arvo "Esimerkkiurakka"}
                                       {:otsikko "Puuttuva" :arvo nil}
                                       {:otsikko "Tila" :arvo [:a {:href "#tila"} "Käsittelyssä"]}]})
        juuri (attribuutit hiccup)]
    (is (= :dl (first hiccup)))
    (is (= "urakan-tiedot" (:data-cy juuri)))
    (is (= "ui-tietolista ui-tietolista-otsikkoleveys-suuri ui-tekstintasaus-loppu ui-tietolista-tiivis ui-tietolista-ilman-viivoja"
           (:class juuri)))
    (is (= ["Urakka" "Tila"]
           (->> hiccup
             (filter vector?)
             (filter #(= :dt (first %)))
             (map #(nth % 2)))))
    (is (some? (loyda hiccup :a #(= "#tila" (:href %)))))
    (is (empty? (filter #(and (vector? %)
                           (= "Puuttuva" (nth % 2 nil)))
                  hiccup)))))

(deftest tietolista-hylkaa-tuntemattoman-otsikkoleveyden
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/tietolista {:otsikkoleveys :liian-levea :rivit []})))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/tietolista {:arvojen-tasaus :oikea :rivit []}))))

(deftest tietolista-hylkaa-puutteen-ja-virheellisen-rivikartan
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/tietolista {})))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/tietolista {:rivit [{:otsikko nil :arvo "Arvo"}]})))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/tietolista {:rivit [{:arvo "Arvo"}]}))))

(deftest tietolista-renderoi-sisennetyt-ja-korostetut-summarivit
  (let [hiccup (ui/tietolista
                 {:data-cy "valikatselmuksen-yhteenveto"
                  :viivat? false
                  :rivit [{:otsikko "Tavoitehinnan muutokset"
                           :arvo "120 000 €"
                           :korostettu? true}
                          {:otsikko "Kirjallisesti sovitut muutokset"
                           :arvo "35 000 €"
                           :sisennys :pieni}
                          {:otsikko "Piilotettu rivi"
                           :arvo nil
                           :korostettu? true}]})
        korostettu (loyda hiccup :dt
                     #(str/includes? (:class %) "ui-tietolista-rivi-korostettu"))
        sisennetty (loyda hiccup :dt
                     #(str/includes? (:class %) "ui-vali-pieni"))]
    (is (= "Tavoitehinnan muutokset" (nth korostettu 2)))
    (is (= "Kirjallisesti sovitut muutokset" (nth sisennetty 2)))
    (is (empty? (filter #(and (vector? %)
                           (= "Piilotettu rivi" (nth % 2 nil)))
                  hiccup)))))

(deftest kortti-sisennys-ja-vali-kayttavat-omia-sanastojaan
  (is (= "ui-kortti ui-savy-ei ui-reuna-ei ui-sisennys-minimi ui-vali-suuri"
         (:class (attribuutit (ui/kortti {:id "kortti"
                                          :sisennys :minimi
                                          :vali :suuri})))))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/kortti {:id "kortti" :sisennys :iso}))))

(deftest tietolista-sisennys-ei-hyvaksy-ei-arvoa
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/tietolista {:rivit [{:otsikko "Rivi" :arvo "Arvo" :sisennys :ei}]}))
    "ei sisennystä tarkoittaa asetuksen puuttumista"))

(deftest tietolista-hylkaa-virheellisen-summariviasetuksen
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/tietolista {:rivit [{:otsikko "Rivi"
                                 :arvo "Arvo"
                                 :sisennys :massive}]})))
  (is (thrown? #?(:clj AssertionError :cljs js/Error)
        (ui/tietolista {:rivit [{:otsikko "Rivi"
                                 :arvo "Arvo"
                                 :korostettu? "kyllä"}]}))))

(deftest kortti-erottaa-sisennyksen-ja-sisallon-valin
  (let [attribuutit (attribuutit (ui/kortti {:id "kortti" :sisennys :pieni :vali :suuri}))]
    (is (= "ui-kortti ui-savy-ei ui-reuna-ei ui-sisennys-pieni ui-vali-suuri"
           (:class attribuutit)))))

(deftest kortti-yhdistaa-otsikon-ja-sisallot-kokonaisuudeksi
  (let [hiccup (ui/kortti {:id "urakkatiedot"
                           :otsikko "Urakkatiedot"
                           :otsikkotaso 2
                           :kuvaus "Keskeiset tiedot valitusta urakasta."
                           :toiminto [:button "Muokkaa"]
                           :alatunniste [:button "Sulje"]
                           :sisennys :pieni
                           :luokka "oma-kortti"}
                 [:p "Sisältö"])]
    (is (= :article (first hiccup)))
    (is (= "urakkatiedot"
           (:id (attribuutit hiccup))))
    (is (= "urakkatiedot"
           (:data-cy (attribuutit hiccup))))
    (is (= "urakkatiedot-otsikko"
           (:aria-labelledby (attribuutit hiccup))))
    (is (= "ui-kortti ui-savy-ei ui-reuna-ei ui-sisennys-pieni ui-vali-keski oma-kortti"
           (:class (attribuutit hiccup))))
    (is (= "Urakkatiedot"
           (nth (loyda hiccup :h2 (constantly true)) 2)))
    (is (some? (loyda hiccup :header #(= "ui-kortti-otsake" (:class %)))))
    (is (some? (loyda hiccup :div #(= "ui-kortti-sisalto" (:class %)))))
    (is (some? (loyda hiccup :footer #(= "ui-kortti-alatunniste" (:class %)))))))
