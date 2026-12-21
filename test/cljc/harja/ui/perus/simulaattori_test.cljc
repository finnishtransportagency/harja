(ns harja.ui.perus.simulaattori-test
  (:require [clojure.test :refer [deftest is testing]]
            [harja.ui.perus :as perus]
            [harja.ui.perus.simulaattori :as simulaattori]))

(deftest kelvollinen-puu-hyvaksytaan
  (is (simulaattori/kelvollinen?
        [{:komponentti :lomake
          :asetukset {:data-cy "kelvollinen-lomake"}
          :lapset [{:komponentti :pino
                    :lapset [{:komponentti :livi-pudotusvalikko :asetukset {:otsikko "Urakka" :valinnat []}}]}]}])))

(deftest vanha-lomake-ja-kenttaryhma-ilman-data-cy-hyvaksytaan
  (is (simulaattori/kelvollinen?
        [{:komponentti :lomake
          :lapset [{:komponentti :kenttaryhma
                    :asetukset {:otsikko "Nimi"}
                    :lapset [{:komponentti :tekstikentta}]}]}])))

(deftest luokka-hylataan-layout-komponentissa
  (is (not (simulaattori/kelvollinen?
             [{:komponentti :ruudukko
               :asetukset {:luokka "vanha-ruudukko"}}]))))

(deftest vanha-classes-sailyy-tabs-komponentissa
  (is (simulaattori/kelvollinen?
        [{:komponentti :tabs
          :asetukset {:classes "vanha-tabs"
                      :valilehdet [{:otsikko "A" :teksti "Teksti"}]}}])))

(deftest luokka-hylataan-simulaattorin-komponenteissa
  (doseq [[vanhempi komponentti asetukset]
          [[:sivu :pino {:luokka "pino-luokka"}]
           [:sivu :vaaka {:luokka "vaaka-luokka"}]
           [:sivu :sailio {:luokka "sailio-luokka"}]
           [:pino :laatikko {:luokka "laatikko-luokka"}]
           [:pino :osio {:otsikko "Osio" :data-cy "osio" :luokka "osio-luokka"}]
           [:pino :kortti {:data-cy "kortti" :luokka "kortti-luokka"}]
           [:pino :tietolista {:rivit [] :luokka "tietolista-luokka"}]
           [:pino :nappi {:teksti "Tallenna" :luokka "nappi-luokka"}]]]
    (let [puu (if (= :sivu vanhempi)
                [{:komponentti komponentti :asetukset asetukset}]
                [{:komponentti vanhempi
                  :lapset [{:komponentti komponentti :asetukset asetukset}]}])]
      (is (not (simulaattori/kelvollinen? puu))
        (str komponentti " ei hyväksy :luokka-asetusta")))))

(deftest tuntematon-komponentti-hylataan
  (is (= ["Tuntematon komponentti: :ei-ole"]
         (simulaattori/virheet [{:komponentti :ei-ole}]))))

(deftest vaarallinen-vanhempi-lapsi-suhde-hylataan
  (testing "lomake ei voi sisältää nappia suoraan sivun juurena"
    (is (= [":nappi: vanhempi=:sivu ei ole sallittu"]
           (simulaattori/virheet [{:komponentti :nappi :asetukset {:teksti "Hae"}}])))))

(deftest lomake-hyvaksyy-vain-rakenteelliset-lapset
  (is (simulaattori/kelvollinen?
        [{:komponentti :lomake
          :asetukset {:data-cy "lomake"}
          :lapset [{:komponentti :kenttaryhma
                    :asetukset {:otsikko "Nimi" :data-cy "nimi"}
                    :lapset [{:komponentti :tekstikentta}]}
                   {:komponentti :pino}
                   {:komponentti :toimintoryhma}
                   {:komponentti :tilaviesti
                    :asetukset {:tila :onnistui}}]}]))
  (is (= [":nappi: vanhempi=:lomake ei ole sallittu"]
         (simulaattori/virheet
           [{:komponentti :lomake
             :asetukset {:data-cy "lomake"}
             :lapset [{:komponentti :nappi :asetukset {:teksti "Hae"}}]}]))))

(defn- livi-asetuksilla [asetukset]
  [{:komponentti :lomake
    :asetukset {:data-cy "livi-lomake"}
    :lapset [{:komponentti :kenttaryhma
              :asetukset {:otsikko "Urakkatyyppi"
                          :data-cy "urakkatyyppi"}
              :lapset [{:komponentti :livi-pudotusvalikko
                        :asetukset (merge {:otsikko "Urakkatyyppi"
                                           :valinnat [{:arvo :hoito :nimi "Hoito"}]}
                                     asetukset)}]}]}])

(deftest tuntematon-asetus-hylataan
  (is (= ["livi-pudotusvalikko: tuntematon asetus :ei-ole"]
         (simulaattori/virheet (livi-asetuksilla {:ei-ole "x"})))))

(deftest ruudukon-palstajako-validoidaan
  (let [ruudukko-asetuksilla
        (fn [asetukset]
          [{:komponentti :sailio
            :lapset [{:komponentti :ruudukko
                      :asetukset asetukset}]}])]
    (doseq [asetukset [{:palstoja 5}
                       {:palstoja 6}
                       {:jako :7-5}
                       {:jako :5-7}]]
      (is (simulaattori/kelvollinen? (ruudukko-asetuksilla asetukset))))
    (doseq [asetukset [{:palstoja 7}
                       {:jako :vapaa}]]
      (is (seq (simulaattori/virheet (ruudukko-asetuksilla asetukset)))))))

(deftest ruudukon-responsiivinen-palstamaara-validoidaan
  (let [puu (fn [asetukset] [{:komponentti :ruudukko :asetukset asetukset}])]
    (doseq [asetukset [{:palstoja {:oletus 3 :kapea 2}}
                       {:palstoja {:kapea 1 :oletus 6} :jako :tasainen}]]
      (is (simulaattori/kelvollinen? (puu asetukset)) (pr-str asetukset)))
    (doseq [asetukset [{:palstoja nil}
                       {:palstoja {}}
                       {:palstoja {:oletus 3}}
                       {:palstoja {:oletus nil :kapea 2}}
                       {:palstoja {:oletus 3 :kapea 0}}
                       {:palstoja {:oletus 3 :kapea 2 :mobiili 1}}
                       {:palstoja {:oletus 3 :kapea 2} :jako :2-1}
                       {:vali {:oletus :keski :kapea :pieni}}]]
      (is (seq (simulaattori/virheet (puu asetukset))) (pr-str asetukset)))))

(deftest suojattu-asetus-hylataan
  (testing "komponentin omistamia avaimia ei voi ylikirjoittaa"
    (doseq [avain [:id :arvo :vaihda-fn]]
      (is (= [(str "livi-pudotusvalikko: suojattu asetus " avain " ei ole sallittu")]
             (simulaattori/virheet (livi-asetuksilla {avain "x"})))
        (str "avain " avain)))))

(deftest funktio-hylataan-asetuksessa
  (is (= ["livi-pudotusvalikko: asetus :otsikko on funktio, ei sallittu"]
         (simulaattori/virheet (livi-asetuksilla {:otsikko (fn [] "x")})))))

(deftest symboli-hylataan-asetuksessa
  (is (= ["livi-pudotusvalikko: asetus :otsikko on symboli, ei sallittu"]
         (simulaattori/virheet (livi-asetuksilla {:otsikko 'puhelin})))))

(deftest funktio-hylataan-sisempaan-arvoon
  (is (= ["livi-pudotusvalikko: asetus :valinnat on funktio, ei sallittu"]
         (simulaattori/virheet
           (livi-asetuksilla {:valinnat [{:arvo :hoito :nimi (fn [] "x")}]})))))

#?(:clj
   (deftest tagattu-literaali-hylataan
     (is (= ["livi-pudotusvalikko: asetus :otsikko on tagattu literaali, ei sallittu"]
            (simulaattori/virheet
              (livi-asetuksilla {:otsikko (tagged-literal 'foo 1)}))))))

(deftest kelvolliset-asetukset-hyvaksytaan
  (is (simulaattori/kelvollinen?
        (livi-asetuksilla {:otsikko "Urakkatyyppi"
                           :valinta "Hoito"
                           :valinnat [{:arvo :hoito :nimi "Hoito"}]
                           :optiot {:data-cy "urakkatyyppi"}}))))

(deftest asetusarvon-tyyppi-tarkistetaan
  (is (= ["pino: asetus :vali on väärän tyyppinen; odotettiin :keyword"]
         (simulaattori/virheet
           [{:komponentti :pino
             :asetukset {:vali "keski"}}]))))

(deftest asetusarvon-sallittu-token-tarkistetaan
  (is (= ["pino: asetus :vali sisältää tuntemattoman arvon :olemattomaksi"]
         (simulaattori/virheet
           [{:komponentti :pino
             :asetukset {:vali :olemattomaksi}}]))))

(deftest poistettu-valintaryhma-hylataan
  (is (= ["Tuntematon komponentti: :valintaryhma"]
         (simulaattori/virheet [{:komponentti :valintaryhma}]))))

(deftest sivutilasopimus-kattaa-pilotin-rajatilat
  (is (= [:normaali :lataus :tyhja :virhe :ei-oikeutta]
         (mapv :id simulaattori/sivutilat)))
  (doseq [tila simulaattori/sivutilat]
    (is (= tila (simulaattori/sivutila (:id tila)))
      (str "tila " (:id tila) " löytyy sopimuksesta"))))

(deftest sivutilan-esitys-kayttaa-tilaviestin-aria-sopimusta
  (doseq [tila (remove (comp #{:normaali} :id) simulaattori/sivutilat)]
    (let [{:keys [tilaviesti rooli]} tila]
      (is (some? (:viesti tilaviesti))
        (str (:id tila) " sisältää käyttäjälle näkyvän viestin"))
      (is (= rooli (get perus/tilaviestin-roolit (:tila tilaviesti)))
        (str (:id tila) " käyttää tilaviestin roolia")))))

(deftest virheellinen-rakenne-antaa-virheen-eika-kaadu
  (testing "asetukset ei ole map"
    (doseq [asetukset ["x" [1 2] 5]]
      (is (= [":lomake: asetukset ei ole map"]
             (simulaattori/virheet [{:komponentti :lomake :asetukset asetukset}]))
        (pr-str asetukset))))
  (testing "lapset ei ole lista"
    (is (= [":lomake: lapset ei ole lista"]
           (simulaattori/virheet [{:komponentti :lomake :asetukset {:data-cy "lomake"} :lapset "abc"}]))))
  (testing "lapsi ei ole map"
    (is (= ["Solmun pitää olla map: 1"]
           (simulaattori/virheet [{:komponentti :lomake :asetukset {:data-cy "lomake"} :lapset [1]}])))))

(deftest layout-komponentit-hyvaksyvat-tyypilliset-lapsensa
  (testing "listaussivu: suodattimet, taulukko ja toiminnot"
    (is (simulaattori/kelvollinen?
          [{:komponentti :pino
            :lapset [{:komponentti :suodatinrivi
                      :lapset [{:komponentti :hoitokausi}
                               {:komponentti :livi-pudotusvalikko :asetukset {:otsikko "Urakka" :valinnat []}}
                               {:komponentti :checkbox-pudotusvalikko :asetukset {:valinnat [] :teksti "Valinta"}}
                               {:komponentti :nappi :asetukset {:teksti "Hae"}}]}
                     {:komponentti :perusgrid :asetukset {:sarakkeet [] :rivit []}}
                     {:komponentti :toimintoryhma
                      :lapset [{:komponentti :nappi :asetukset {:teksti "Hae"}}
                               {:komponentti :linkki :asetukset {:otsikko "Näytä"}}]}]}])))
  (testing "panel sisältää tietoja ja muita pinoja"
    (is (simulaattori/kelvollinen?
          [{:komponentti :pino
            :lapset [{:komponentti :panel
                      :lapset [{:komponentti :tietoja}
                               {:komponentti :taulukkotietonakyma}
                               {:komponentti :info-laatikko :asetukset {:ensisijainen-viesti "Info"}}]}]}])))
  (testing "säiliö, osio, ruudukko ja vaaka yhdistyvät pinoon, tilaviesteihin ja nappeihin"
    (is (simulaattori/kelvollinen?
          [{:komponentti :sailio
            :lapset [{:komponentti :osio
                      :asetukset {:otsikko "Osio" :data-cy "layout-osio"}
                      :lapset [{:komponentti :pino
                                :lapset [{:komponentti :tietoja}]}
                               {:komponentti :ruudukko
                                :lapset [{:komponentti :pino
                                          :lapset [{:komponentti :nappi :asetukset {:teksti "Hae"}}]}
                                         {:komponentti :vaaka
                                          :lapset [{:komponentti :nappi :asetukset {:teksti "Hae"}}
                                                   {:komponentti :linkki :asetukset {:otsikko "Näytä"}}]}
                                         {:komponentti :tilaviesti :asetukset {:tila :lataus}}]}]}]}])))
  (testing "suodatin kuuluu suodatinriviin, ei suoraan sivulle"
    (is (seq (simulaattori/virheet [{:komponentti :suodatin}])))
    (is (simulaattori/kelvollinen?
          [{:komponentti :suodatinrivi
            :lapset [{:komponentti :suodatin}
                     {:komponentti :livi-pudotusvalikko :asetukset {:otsikko "Urakka" :valinnat []}}]}]))))

(deftest suodatinrivi-sallii-checkboxin-lapsena
  (testing "checkbox-pudotusvalikko on sallittu suodatinrivin lapsena rekisterin mukaan"
    (is (simulaattori/kelvollinen?
          [{:komponentti :lomake
            :asetukset {:data-cy "checkbox-lomake"}
            :lapset [{:komponentti :pino
                      :lapset [{:komponentti :suodatinrivi
                                :lapset [{:komponentti :checkbox-pudotusvalikko :asetukset {:valinnat [] :teksti "Valinta"}}]}]}]}]))))

(deftest suodatinrivi-sallii-yksittaisen-checkboxin-lapsena
  (testing "plain checkbox on sallittu suodatinrivin lapsena"
    (is (simulaattori/kelvollinen?
          [{:komponentti :suodatinrivi
            :lapset [{:komponentti :checkbox :asetukset {:teksti "Näytä"}}]}])))
  (testing "plain checkbox hylätään osion alla"
    (is (seq (simulaattori/virheet
               [{:komponentti :osio
                 :asetukset {:otsikko "Osio" :data-cy "checkbox-osio"}
                 :lapset [{:komponentti :checkbox :asetukset {:teksti "Näytä"}}]}])))))

(deftest liitteet-sallitaan-lomakkeen-lapsena-ja-hylataan-osion-alla
  (is (simulaattori/kelvollinen?
        [{:komponentti :lomake
          :asetukset {:data-cy "liite-lomake"}
          :lapset [{:komponentti :pino
                    :lapset [{:komponentti :liitteet}]}]}]))
  (is (= [":liitteet: vanhempi=:osio ei ole sallittu"]
         (simulaattori/virheet
           [{:komponentti :lomake
             :asetukset {:data-cy "liite-lomake"}
             :lapset [{:komponentti :pino
                       :lapset [{:komponentti :osio
                                 :asetukset {:otsikko "Osio" :data-cy "liite-osio"}
                                 :lapset [{:komponentti :liitteet}]}]}]}]))))

(deftest sailio-sallitaan-vain-sivun-juuressa
  (is (simulaattori/kelvollinen? [{:komponentti :sailio}]))
  (is (= [":sailio: vanhempi=:lomake ei ole sallittu"]
         (simulaattori/virheet
           [{:komponentti :lomake
             :asetukset {:data-cy "lomake"}
             :lapset [{:komponentti :sailio}]}]))))

(deftest suodatinrivi-sallii-tekstikentan-lapsena
  (is (simulaattori/kelvollinen?
        [{:komponentti :lomake
          :asetukset {:data-cy "suodatin-lomake"}
          :lapset [{:komponentti :pino
                    :lapset [{:komponentti :suodatinrivi
                              :lapset [{:komponentti :tekstikentta}]}]}]}])))

(deftest suodatin-ottaa-enintaan-yhden-kenttalapsen
  (testing "ilman lasta suodatin käyttää oletuskenttää"
    (is (simulaattori/kelvollinen?
          [{:komponentti :suodatinrivi
            :lapset [{:komponentti :suodatin}]}])))
  (testing "yksi rekisteröity kenttä on sallittu"
    (is (simulaattori/kelvollinen?
          [{:komponentti :suodatinrivi
            :lapset [{:komponentti :suodatin
                      :lapset [{:komponentti :tekstikentta
                                :asetukset {:placeholder "Hae urakan nimellä..."}}]}]}])))
  (testing "toinen lapsi hylätään, ettei renderer pudota sitä äänettömästi"
    (is (= ["suodatin: slotin :kentta lapsimäärä 2 on virheellinen"]
           (simulaattori/virheet
             [{:komponentti :suodatinrivi
               :lapset [{:komponentti :suodatin
                         :lapset [{:komponentti :tekstikentta}
                                  {:komponentti :radio-group :asetukset {:vaihtoehdot []}}]}]}])))))

(deftest pakollinen-simulaattoriasetus-hylataan
  (is (= ["perusgrid: pakollinen asetus :sarakkeet puuttuu"]
         (simulaattori/virheet
           [{:komponentti :perusgrid
             :asetukset {:rivit []}}]))))

(deftest kortti-vaatii-vakaan-simulaattoriankkurin
  (is (= ["kortti: pakollinen asetus :data-cy puuttuu"]
         (simulaattori/virheet [{:komponentti :kortti}]))))

(deftest osio-vaatii-vakaan-simulaattoriankkurin
  (is (= ["osio: pakollinen asetus :data-cy puuttuu"]
         (simulaattori/virheet
           [{:komponentti :osio
             :asetukset {:otsikko "Otsikko"}}]))))

(deftest kortti-hylkaa-virheellisen-tokenin
  (is (= ["kortti: asetus :data-cy ei saa olla tyhjä"
          "kortti: asetus :otsikkotaso sisältää tuntemattoman arvon 7"
          "kortti: asetus :sisennys sisältää tuntemattoman arvon :iso"]
         (simulaattori/virheet
           [{:komponentti :kortti
             :asetukset {:data-cy " "
                         :sisennys :iso
                         :otsikkotaso 7}}]))))

(deftest avattava-kortti-vaatii-kontrolloidun-tilan-ja-otsikon
  (is (= ["kortti: pakollinen asetus :auki? puuttuu, kun :avattava? on tosi"
          "kortti: pakollinen asetus :otsikko puuttuu, kun :avattava? on tosi"]
         (simulaattori/virheet
           [{:komponentti :kortti
             :asetukset {:data-cy "paatos"
                         :avattava? true}}]))))

(deftest merkki-hylkaa-tuntemattoman-savyn
  (is (= ["merkki: asetus :savy sisältää tuntemattoman arvon :tuntematon"
          "merkki: pakollinen asetus :data-cy puuttuu"]
         (simulaattori/virheet
           [{:komponentti :merkki
             :asetukset {:teksti "Avoin"
                         :savy :tuntematon}}]))))

(deftest kortti-hylkaa-tuntemattoman-merkin-asetuksen
  (is (= ["kortti: tuntematon asetus :merkki.variantti"]
         (simulaattori/virheet
           [{:komponentti :kortti
             :asetukset {:data-cy "paatos"
                         :otsikko "Päätös"
                         :merkki {:teksti "Avoin"
                                  :variantti :pilla}}}]))))

(deftest kortti-hylkaa-tuntemattoman-merkin-muodon-ja-sijainnin
  (is (= ["kortti: asetus :merkki.muoto sisältää tuntemattoman arvon :neliö"
          "kortti: asetus :merkki-sijainti sisältää tuntemattoman arvon :satunnainen"]
         (simulaattori/virheet
           [{:komponentti :kortti
             :asetukset {:data-cy "paatos"
                         :merkki {:teksti "Avoin" :muoto :neliö}
                         :merkki-sijainti :satunnainen}}]))))

(deftest kortti-ja-tekstirooli-hylkaavat-tuntemattomat-nimetyt-tyylit
  (is (= ["kortti: asetus :reuna sisältää tuntemattoman arvon :mainos"]
         (simulaattori/virheet
           [{:komponentti :kortti
             :asetukset {:data-cy "kortti"
                         :reuna :mainos}}])))
  (is (= ["tekstirooli: asetus :tyyli sisältää tuntemattoman arvon :mainos"]
         (simulaattori/virheet
           [{:komponentti :tekstirooli
             :asetukset {:teksti "Urakka" :tyyli :mainos}}]))))

(deftest tekstirooli-hylkaa-tuntemattoman-elementin
  (is (= ["tekstirooli: asetus :elementti sisältää tuntemattoman arvon :otsikko"]
         (simulaattori/virheet
           [{:komponentti :tekstirooli
             :asetukset {:teksti "Urakka"
                         :elementti :otsikko}}]))))

(deftest laatikko-hylkaa-tuntemattomat-nimetyt-arvot
  (is (= ["laatikko: asetus :leveys sisältää tuntemattoman arvon :massiivinen"]
         (simulaattori/virheet
           [{:komponentti :laatikko
             :asetukset {:leveys :massiivinen}}]))))

(deftest laatikko-sallii-tekstirooli-lapsen
  (is (empty?
        (simulaattori/virheet
          [{:komponentti :laatikko
            :asetukset {:data-cy "kuvaus"}
            :lapset [{:komponentti :tekstirooli
                      :asetukset {:teksti "Sisältö"}}]}]))))

(deftest simulaattori-hylkaa-tuntemattoman-ikoni-tunnuksen
  (doseq [[komponentti asetukset]
          [[:nappi {:teksti "Tallenna" :ikoni :mainos}]
           [:linkki {:otsikko "Raportti" :ikoni :mainos}]
           [:info-laatikko {:tyyppi :vahva-ilmoitus
                            :ensisijainen-viesti "Huomio"
                            :ikoni :mainos}]]]
    (let [solmu {:komponentti komponentti :asetukset asetukset}
          puu [(if (= :nappi komponentti)
                 {:komponentti :toimintoryhma
                  :lapset [solmu]}
                 solmu)]]
      (is (= [(str (name komponentti)
                ": asetus :ikoni sisältää tuntemattoman arvon :mainos")]
             (simulaattori/virheet puu))))))

(deftest tietolista-hylkaa-virheellisen-rivin
  (is (= ["tietolista: asetus :rivit[1] on väärän tyyppinen; odotettiin :map"]
         (simulaattori/virheet
           [{:komponentti :tietolista
             :asetukset {:rivit [{:otsikko "Nimi" :arvo "Urakka"}
                                 "rikki"]}}]))))

(deftest tietolista-hylkaa-skalaaririvit
  (is (= ["tietolista: asetus :rivit on väärän tyyppinen; odotettiin :vektori"]
         (simulaattori/virheet
           [{:komponentti :tietolista
             :asetukset {:rivit "ei-vektori"}}]))))

(deftest tietolista-vaatii-rivit-ilman-asetuskarttaa
  (is (= ["tietolista: pakollinen asetus :rivit puuttuu"]
         (simulaattori/virheet [{:komponentti :tietolista}]))))

(deftest tietolista-hylkaa-virheelliset-asetelmat
  (is (= ["tietolista: asetus :otsikkoleveys sisältää tuntemattoman arvon :massive"
          "tietolista: asetus :tiivis? on väärän tyyppinen; odotettiin :boolean"
          "tietolista: asetus :viivat? on väärän tyyppinen; odotettiin :boolean"]
         (simulaattori/virheet
           [{:komponentti :tietolista
             :asetukset {:rivit []
                         :otsikkoleveys :massive
                         :tiivis? "kyllä"
                         :viivat? 1}}]))))

(deftest tietolista-hylkaa-virheelliset-summariviasetukset
  (is (= ["tietolista: asetus :rivit[0].korostettu? on väärän tyyppinen; odotettiin :boolean"
          "tietolista: asetus :rivit[0].sisennys sisältää tuntemattoman arvon :massive"]
         (simulaattori/virheet
           [{:komponentti :tietolista
             :asetukset {:rivit [{:otsikko "Rivi"
                                  :arvo "Arvo"
                                  :sisennys :massive
                                  :korostettu? "kyllä"}]}}]))))

(deftest kenttaryhma-sallii-yhden-rekisteroidyn-kenttakomponentin
  (doseq [kentta [:tekstikentta
                  :numerokentta
                  :paivamakentta
                  :livi-pudotusvalikko
                  :tekstialue]]
    (is (simulaattori/kelvollinen?
          [{:komponentti :lomake
            :asetukset {:data-cy (str "kenttaryhma-lomake-" (name kentta))}
            :lapset [{:komponentti :kenttaryhma
                      :asetukset {:otsikko "Kenttä"
                                  :data-cy (str "kenttaryhma-" (name kentta))}
                      :lapset [(cond-> {:komponentti kentta}
                                 (= :livi-pudotusvalikko kentta)
                                 (assoc :asetukset {:otsikko "Kenttä" :valinnat []}))]}]}])
      (name kentta))))

(deftest paatoskortin-lapsiketju-on-kelpollinen
  (is (simulaattori/kelvollinen?
        [{:komponentti :kortti
          :asetukset {:data-cy "paatos"
                      :otsikko "Kattohinnan ylitys"}
          :lapset [{:komponentti :kenttaryhma
                    :asetukset {:otsikko "Maksaja"
                                :data-cy "maksaja"}
                    :lapset [{:komponentti :radio-group
                              :asetukset {:vaihtoehdot ["Tilaaja" "Urakoitsija"]}}]}
                   {:komponentti :toimintoryhma
                    :lapset [{:komponentti :nappi
                              :asetukset {:teksti "Vahvista päätös"}}]}]}])))

(deftest kenttaryhma-vaatii-tasmalleen-yhden-kenttakomponentin
  (doseq [lapset [[] [{:komponentti :tekstikentta}
                      {:komponentti :numerokentta}]]]
    (is (= ["kenttaryhma: vaatii täsmälleen yhden kenttäkomponentin"]
           (simulaattori/virheet
             [{:komponentti :lomake
               :asetukset {:data-cy "lomake"}
               :lapset [{:komponentti :kenttaryhma
                         :asetukset {:otsikko "Kenttä"
                                     :data-cy "kenttaryhma-testi"}
                         :lapset lapset}]}])))))

(deftest kenttaryhman-data-cy-on-valinnainen
  (is (empty? (simulaattori/virheet
                [{:komponentti :lomake
                  :asetukset {:data-cy "lomake"}
                  :lapset [{:komponentti :kenttaryhma
                            :asetukset {:otsikko "Kenttä"}
                            :lapset [{:komponentti :tekstikentta}]}]}])))
  (is (= ["kenttaryhma: asetus :data-cy ei saa olla tyhjä"]
         (simulaattori/virheet
           [{:komponentti :lomake
             :asetukset {:data-cy "lomake"}
             :lapset [{:komponentti :kenttaryhma
                       :asetukset {:otsikko "Kenttä" :data-cy ""}
                       :lapset [{:komponentti :tekstikentta}]}]}]))))

(defn- perusgrid-sarakkeella [sarake]
  [{:komponentti :perusgrid
    :asetukset {:sarakkeet [sarake] :rivit []}}])

(deftest tuntematon-solutyyppi-hylataan
  (is (= ["perusgrid: tuntematon solutyyppi :ei-ole"]
         (simulaattori/virheet (perusgrid-sarakkeella {:nimi :tila :solu :ei-ole})))))

(deftest tila-indikaattori-solutyyppi-sallitaan
  (is (simulaattori/kelvollinen?
        (perusgrid-sarakkeella {:nimi :tila :solu :tila-indikaattori}))))

(deftest linkki-solutyyppi-sallitaan
  (is (empty? (simulaattori/virheet
                (perusgrid-sarakkeella {:nimi :tila :solu :linkki})))))

(deftest vetolaatikko-rivin-tiedot-sallitaan
  (is (empty? (simulaattori/virheet
                [{:komponentti :perusgrid
                  :asetukset {:sarakkeet [{:nimi :tiedot :tyyppi :vetolaatikon-tila}]
                              :vetolaatikko :rivin-tiedot
                              :rivit []}}]))))

(deftest vetolaatikko-muokkausgrid-sallitaan-datana
  (is (empty?
        (simulaattori/virheet
          [{:komponentti :perusgrid
            :asetukset {:sarakkeet [{:nimi :tiedot :tyyppi :vetolaatikon-tila}]
                        :vetolaatikko {:tyyppi :muokkausgrid
                                       :rivit-avain :tarjoushinnat
                                       :sarakkeet [{:otsikko "Hoitokausi"
                                                    :nimi :hoitokausi
                                                    :leveys 4
                                                    :tyyppi :numero
                                                    :muokattava? false}
                                                   {:otsikko "Tarjoushinta"
                                                    :nimi :tarjous-tavoitehinta
                                                    :leveys 4
                                                    :tyyppi :euro}]}
                        :rivit [{:id 1
                                 :tarjoushinnat [{:id 1
                                                  :hoitokausi 2023
                                                  :tarjous-tavoitehinta 3450000}]}]}}]))))

(deftest tuntematon-vetolaatikko-hylataan
  (is (= ["perusgrid: tuntematon vetolaatikko :ei-ole"]
         (simulaattori/virheet
           [{:komponentti :perusgrid
             :asetukset {:sarakkeet [] :vetolaatikko :ei-ole :rivit []}}]))))

(deftest ryhmaotsikko-rivityyppi-sallitaan
  (is (empty? (simulaattori/virheet
                [{:komponentti :perusgrid
                  :asetukset {:sarakkeet [{:nimi :nimi}]
                              :rivit [{:rivityyppi :otsikko
                                       :teksti "Päättyneet urakat"}
                                      {:id 1 :nimi "Pohjois-Suomi"}]}}]))))

(deftest ryhmaotsikko-vaatii-tekstin
  (is (= ["perusgrid: :otsikko-riviltä puuttuu :teksti"]
         (simulaattori/virheet
           [{:komponentti :perusgrid
             :asetukset {:sarakkeet [{:nimi :nimi}]
                         :rivit [{:rivityyppi :otsikko}]}}]))))

(deftest tuntematon-rivityyppi-hylataan
  (is (= ["perusgrid: tuntematon rivityyppi :ei-ole"]
         (simulaattori/virheet
           [{:komponentti :perusgrid
             :asetukset {:sarakkeet [{:nimi :nimi}]
                         :rivit [{:id 1 :rivityyppi :ei-ole :nimi "Pohjois-Suomi"}]}}]))))

(deftest yhteenvetorivi-sallitaan
  (is (empty? (simulaattori/virheet
                [{:komponentti :perusgrid
                  :asetukset {:sarakkeet [{:nimi :nimi}]
                              :rivit [{:id :yhteensa
                                       :rivityyppi :yhteenveto
                                       :nimi "Yhteensä"}]}}]))))

(deftest sivutus-sallitaan-positiivisella-kokonaisluvulla
  (is (empty? (simulaattori/virheet
                [{:komponentti :perusgrid
                  :asetukset {:sarakkeet [{:nimi :nimi}]
                              :sivuta 2
                              :rivit []}}]))))

(deftest sivutus-hylataan-nollana
  (is (= ["perusgrid: :sivuta pitää olla positiivinen kokonaisluku"]
         (simulaattori/virheet
           [{:komponentti :perusgrid
             :asetukset {:sarakkeet [{:nimi :nimi}]
                         :sivuta 0
                         :rivit []}}]))))

(deftest sivutus-hyvaksyy-kokonaislukuarvon-desimaalimuodossa
  (is (empty? (simulaattori/virheet
                [{:komponentti :perusgrid
                  :asetukset {:sarakkeet [{:nimi :nimi}]
                              :sivuta 4.0
                              :rivit []}}]))))

(deftest sivutus-hylataan-aarettomana
  (is (= ["perusgrid: :sivuta pitää olla positiivinen kokonaisluku"]
         (simulaattori/virheet
           [{:komponentti :perusgrid
             :asetukset {:sarakkeet [{:nimi :nimi}]
                         :sivuta #?(:clj Double/POSITIVE_INFINITY :cljs js/Infinity)
                         :rivit []}}]))))

(deftest funktio-solutyyppina-hylataan-kerran
  (is (= ["perusgrid: asetus :sarakkeet on funktio, ei sallittu"]
         (simulaattori/virheet
           (perusgrid-sarakkeella {:nimi :tila :solu (fn [] nil)})))))

(deftest koneelliset-virheet-sisaltavat-polun-ja-koodin
  (let [puu [{:komponentti :pino
              :lapset [{:komponentti :ei-ole-olemassa}]}]
        [virhe :as kaikki] (simulaattori/koneelliset-virheet puu)]
    (is (= 1 (count kaikki)))
    (is (= [0 "lapset" 0] (:polku virhe)))
    (is (= :tuntematon-komponentti (:koodi virhe)))
    (is (= (mapv :viesti kaikki) (simulaattori/virheet puu)))))

(deftest sisakkaisen-rivin-virhe-saa-tarkan-polun
  (let [[virhe :as kaikki] (simulaattori/koneelliset-virheet
                             [{:komponentti :tietolista
                               :asetukset {:rivit [{:otsikko "Nimi" :arvo "Urakka"}
                                                   "rikki"]}}])]
    (is (= 1 (count kaikki)))
    (is (= :vaara-tyyppi (:koodi virhe)))
    (is (= [0 "asetukset" "rivit" 1] (:polku virhe)))))


(deftest sisakkaisen-rivin-tuntematon-asetus-saa-tarkan-polun
  (let [[virhe :as kaikki] (simulaattori/koneelliset-virheet
                             [{:komponentti :tietolista
                               :asetukset {:rivit [{:otsikko "Nimi" :arvo "Urakka"}
                                                   {:otsikko "Tyyppi" :arvo "Kuukausi" :ylimaarainen 1}]}}])]
    (is (= 1 (count kaikki)))
    (is (= :tuntematon-asetus (:koodi virhe)))
    (is (= [0 "asetukset" "rivit" 1 "ylimaarainen"] (:polku virhe)))
    (is (= ["tietolista: tuntematon asetus :rivit[1].ylimaarainen"] (mapv :viesti kaikki)))))

(deftest sisakkainen-virhe-ei-muuta-kelvollisen-rivin-tulosta
  (is (empty? (simulaattori/koneelliset-virheet
                [{:komponentti :tietolista
                  :asetukset {:rivit [{:otsikko "Nimi" :arvo "Urakka"}]}}]))))

(deftest vanha-syote-hyvaksytaan-ennen-renderointia
  (testing "lomakkeen vakioankkuri korvaa puuttuvan data-cy-tunnisteen"
    (is (empty? (simulaattori/virheet [{:komponentti :lomake}]))))
  (testing "komponenttipuun ulkopuolista Hiccupia ja CSS:ää ei hyväksytä"
    (is (seq (simulaattori/virheet [{:komponentti :kortti
                                     :asetukset {:alatunniste [:button "Ohita"]
                                                 :data-cy "kortti"}}])))
    (is (not (simulaattori/kelvollinen?
               [{:komponentti :kortti
                 :asetukset {:data-cy "kortti" :luokka "oma-luokka"}}]))))
  (testing "virheellinen taulukko tuottaa validointivirheen, ei poikkeusta"
    (doseq [sarakkeet [1 [nil]]]
      (is (seq (simulaattori/virheet [{:komponentti :perusgrid
                                       :asetukset {:sarakkeet sarakkeet :rivit []}}]))))))
