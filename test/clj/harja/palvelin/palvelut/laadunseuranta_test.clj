(ns harja.palvelin.palvelut.laadunseuranta-test
  (:require [clojure.test :refer :all]
            [clojure.java.jdbc :as jdbc]
            [clojure.java.io :as io]
            [slingshot.slingshot :refer [try+ throw+]]
            [clojure.string :as str]
            [com.stuartsierra.component :as component]

            [harja.testi :refer :all]
            [harja.jms-test :refer [feikki-jms]]
            [harja.tyokalut.testidatan-kaytto :as testidatan-kaytto]
            [harja.pvm :as pvm]
            [harja.fmt :as fmt]

            [harja.domain.laadunseuranta.sanktio :as sanktio-domain]




            [harja.palvelin.komponentit.fim :as fim]
            [harja.palvelin.komponentit.fim-test :refer [+testi-fim+]]
            [harja.palvelin.integraatiot.sms.sms-test :refer [+testi-sms-url+]]
            [harja.palvelin.integraatiot.integraatioloki :as integraatioloki]
            [harja.palvelin.integraatiot.vayla-rest.sahkoposti :as sahkoposti-api]
            [harja.palvelin.integraatiot.sms.sms-komponentti :as sms]
            [harja.palvelin.komponentit.tietokanta :as tietokanta]
            [harja.kyselyt.paatos-kyselyt :as paatos-kyselyt]
            [harja.kyselyt.laatupoikkeamat :as laatupoikkeamat-q]
            [harja.palvelin.palvelut.laadunseuranta :as ls]
            [harja.palvelin.palvelut.karttakuvat :as karttakuvat]
            [harja.palvelin.raportointi.raportit.laskutusyhteenveto-yhteiset :as lyv-yhteiset]
            [harja.palvelin.raportointi.testiapurit :as raportti-apurit]
            [harja.palvelin.palvelut.raportit :as raportit]
            [harja.palvelin.raportointi :as raportointi]
            [harja.palvelin.komponentit.pdf-vienti :as pdf-vienti]
            [harja.kyselyt.sanktiot :as sanktiot-q]
            [harja.kyselyt.urakat :as urakat]
            [harja.kyselyt.bonus-konfiguraatio :as bonus-konfig-q]
            [harja.palvelin.palvelut.laadunseuranta.bonus-konfiguraatio :as ls-bonus-konfiguraatio]
            [harja.palvelin.palvelut.laadunseuranta.laadunseuranta-tulosteet :as laadunseuranta-tulosteet]
            [harja.palvelin.palvelut.laadunseuranta.sanktio-konfiguraatio :as ls-sanktio-konfiguraatio]
            [harja.palvelin.palvelut.valikatselmus.valikatselmus-lukitus :as valikatselmus-lukitus]
            [harja.kyselyt.konversio :as konv])
  (:import (java.util UUID)
           (clojure.lang ExceptionInfo)
           (harja.domain.roolit EiOikeutta))
  (:use org.httpkit.fake))

(defn jarjestelma-fixture [testit]
  (pudota-ja-luo-testitietokanta-templatesta)
  (alter-var-root #'jarjestelma
    (fn [_]
      (component/start
        (component/system-map
          :db (tietokanta/luo-tietokanta testitietokanta)
          :http-palvelin (testi-http-palvelin)
          :karttakuvat (component/using
                         (karttakuvat/luo-karttakuvat)
                         [:http-palvelin :db])
          :fim (component/using
                 (fim/->FIM {:url +testi-fim+})
                 [:db :integraatioloki])
          :integraatioloki (component/using
                             (integraatioloki/->Integraatioloki nil)
                             [:db])
          :pdf-vienti (component/using
                        (pdf-vienti/luo-pdf-vienti)
                        [:http-palvelin])
          :raportointi (component/using
                         (raportointi/luo-raportointi)
                         [:db :pdf-vienti])
          :raportit (component/using
                      (raportit/->Raportit)
                      [:http-palvelin :db :raportointi :pdf-vienti])
          :itmf (feikki-jms "itmf")
          :api-sahkoposti (component/using
                            (sahkoposti-api/->ApiSahkoposti {:api-sahkoposti {:suora? false
                                                                              :sahkoposti-lahetys-url "/harja/api/sahkoposti/xml"
                                                                              :sahkoposti-ja-liite-lahetys-url "/harja/api/sahkoposti-ja-liite/xml"
                                                                              :palvelin "http://localhost:8084"
                                                                              :vastausosoite "harja-ala-vastaa@vayla.fi"}
                                                             :tloik {:toimenpidekuittausjono "Harja.HarjaToT-LOIK.Ack"}})
                            [:http-palvelin :db :integraatioloki :itmf])
          :sms (component/using (sms/luo-tekstiviesti-komponentti
                                  {:url +testi-sms-url+ :apiavain "testiapiavain"})
                 [:http-palvelin :db :integraatioloki])
          :laadunseuranta (component/using
                            (ls/->Laadunseuranta)
                            [:http-palvelin :db :fim :api-sahkoposti :sms])))))
  (testit)
  (alter-var-root #'jarjestelma component/stop))

(use-fixtures :each jarjestelma-fixture)

(deftest tallenna-laatupoikkeama
  (let [laatupoikkeama {:yllapitokohde nil
                        :sijainti {:type :point
                                   :coordinates [382554.0523636384 6675978.549765582]}
                        :kuvaus "Kuvaus"
                        :aika #inst "2016-09-15T09:00:01.000-00:00"
                        :tr {:alkuosa 1
                             :numero 1
                             :alkuetaisyys 1
                             :loppuetaisyys 2
                             :loppuosa 2}
                        :urakka (hae-oulun-alueurakan-2014-2019-id)
                        :sanktiot nil
                        :tekija :tilaaja
                        :kohde "Kohde"}

        olemassa-olevan-sanktion-id 1
        olemassa-oleva-sanktio {:id olemassa-olevan-sanktion-id
                                :perintapvm #inst "2016-09-15T09:00:01.000-00:00"
                                :laji :A
                                :tyyppi {:id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 13;"))}
                                :summa 100
                                :indeksi "MAKU 2010"
                                :suorasanktio false
                                :toimenpideinstanssi 4
                                :vakiofraasi nil}
        uusi-sanktio {:perintapvm #inst "2016-09-15T09:00:01.000-00:00"
                      :laji :A
                      :tyyppi {:id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 13;"))}
                      :summa 100
                      :indeksi "MAKU 2010"
                      :suorasanktio false
                      :toimenpideinstanssi 4
                      :vakiofraasi nil}
        paatos {:paatos :sanktio
                :kasittelytapa :puhelin
                :kasittelyaika #inst "2016-09-15T09:00:01.000-00:00"
                :perustelu "Testi"}]

    (testing "Laatupoikkeaman tallennus"
      (let [vastaus (kutsu-http-palvelua :tallenna-laatupoikkeama
                      +kayttaja-jvh+
                      laatupoikkeama)
            id (:id vastaus)]

        (is (number? id) "Tallennus palauttaa uuden id:n")))

    (testing "sanktiollisen-laatupoikkeaman-tallennus"
      (let [vastaus (kutsu-http-palvelua :tallenna-laatupoikkeama
                      +kayttaja-jvh+
                      (assoc laatupoikkeama
                        :paatos paatos
                        :sanktiot [uusi-sanktio]))]
        (is (number? (:id vastaus)) "Tallennus palauttaa uuden id:n")
        (is (= 1 (count (:sanktiot vastaus))) "Uudella laatupoikkeamalla pitäisi olla yksi sanktio")
        (is (number? (get-in vastaus [:sanktiot 0 :id])) "Uudelle sanktiolle luodaan uusi id")))

    (testing "Laatupoikkeaman luominen epäonnistuu jos sanktio ei kuulu urakkaan"
      (is (thrown? SecurityException
            (kutsu-http-palvelua :tallenna-laatupoikkeama
              +kayttaja-jvh+
              (assoc laatupoikkeama
                :urakka 1
                :paatos paatos
                :sanktiot [olemassa-oleva-sanktio])))))

    ;; Siivoa roskat
    (testidatan-kaytto/poista-sanktio-perustelulla "Testi")))

(deftest tallenna-laatupoikkeama-hylkaa-usean-tyypin-sanktion-ilman-tyyppia
  (let [perustelu "ABC laatupoikkeaman sanktion tyyppi puuttuu"
        laatupoikkeama {:sijainti {:type :point
                                   :coordinates [382554.0523636384 6675978.549765582]}
                        :kuvaus "Kuvaus"
                        :aika #inst "2016-09-15T09:00:01.000-00:00"
                        :urakka (hae-oulun-alueurakan-2014-2019-id)
                        :tekija :tilaaja
                        :kohde "Kohde"
                        :paatos {:paatos :sanktio
                                 :kasittelytapa :puhelin
                                 :kasittelyaika #inst "2016-09-15T09:00:01.000-00:00"
                                 :perustelu perustelu}
                        ;; Lajilla A on useita tyyppejä, joten tyyppiä ei voi päätellä
                        :sanktiot [{:perintapvm #inst "2016-09-15T09:00:01.000-00:00"
                                    :laji :A
                                    :summa 100
                                    :indeksi "MAKU 2010"
                                    :suorasanktio false
                                    :toimenpideinstanssi 4}]}]
    (try
      (is (thrown-with-msg? IllegalArgumentException
            #"Sanktion tyyppi on pakollinen"
            (kutsu-http-palvelua :tallenna-laatupoikkeama +kayttaja-jvh+ laatupoikkeama)))
      (is (zero? (ffirst (q "SELECT count(*) FROM sanktio s JOIN laatupoikkeama lp ON lp.id = s.laatupoikkeama
                              WHERE lp.perustelu = '" perustelu "';")))
        "Sanktiota ei tallenneta ilman tyyppiä")
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-laatupoikkeama-hylkaa-sanktion-ilman-lajia-ja-tyyppia
  (let [perustelu "ABC laatupoikkeaman sanktiolta puuttuu laji ja tyyppi"
        laatupoikkeama {:sijainti {:type :point
                                   :coordinates [382554.0523636384 6675978.549765582]}
                        :kuvaus "Kuvaus"
                        :aika #inst "2016-09-15T09:00:01.000-00:00"
                        :urakka (hae-oulun-alueurakan-2014-2019-id)
                        :tekija :tilaaja
                        :kohde "Kohde"
                        :paatos {:paatos :sanktio
                                 :kasittelytapa :puhelin
                                 :kasittelyaika #inst "2016-09-15T09:00:01.000-00:00"
                                 :perustelu perustelu}
                        :sanktiot [{:perintapvm #inst "2016-09-15T09:00:01.000-00:00"
                                    :summa 100
                                    :suorasanktio false
                                    :toimenpideinstanssi 4}]}]
    (try
      (is (thrown-with-msg? IllegalArgumentException
            #"Sanktion tyyppi on pakollinen"
            (kutsu-http-palvelua :tallenna-laatupoikkeama +kayttaja-jvh+ laatupoikkeama)))
      (is (zero? (ffirst (q "SELECT count(*) FROM sanktio s JOIN laatupoikkeama lp ON lp.id = s.laatupoikkeama
                              WHERE lp.perustelu = '" perustelu "';")))
        "Sanktiota ei tallenneta ilman lajia ja tyyppiä")
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest laatupoikkeaman-selvityspyynnosta-lahtee-sms
  (let [laatupoikkeama {:sijainti {:type :point
                                   :coordinates [382554.0523636384 6675978.549765582]}
                        :kuvaus "Kuvaus"
                        :aika #inst "2016-09-15T09:00:01.000-00:00"
                        :tr {:alkuosa 1
                             :numero 1
                             :alkuetaisyys 1
                             :loppuetaisyys 2
                             :loppuosa 2}
                        :urakka (hae-oulun-alueurakan-2014-2019-id)
                        :sanktiot nil
                        :selvitys-pyydetty true
                        :tekija :tilaaja
                        :kohde "Kohde"}
        tekstiviesti-valitetty (atom false)
        fim-vastaus (slurp (io/resource "xsd/fim/esimerkit/hae-oulun-hoidon-urakan-kayttajat.xml"))
        viesti-id (str (UUID/randomUUID))]

    (with-fake-http
      [+testi-fim+ fim-vastaus
       +testi-sms-url+ (fn [_ _ _]
                         (reset! tekstiviesti-valitetty true)
                         "ok")
       {:url "http://localhost:8084/harja/api/sahkoposti/xml" :method :post} (onnistunut-sahkopostikuittaus viesti-id)]
      (kutsu-http-palvelua :tallenna-laatupoikkeama +kayttaja-jvh+ laatupoikkeama)
      (odota-ehdon-tayttymista #(true? @tekstiviesti-valitetty) "Tekstiviesti lähetettiin" 5000)
      (is (true? @tekstiviesti-valitetty) "Tekstiviesti lähetettiin"))))

(deftest laatupoikkeaman-selvityspyynnosta-lahtee-sahkoposti
  (let [laatupoikkeama {:sijainti {:type :point
                                   :coordinates [382554.0523636384 6675978.549765582]}
                        :kuvaus "Kuvaus"
                        :aika #inst "2016-09-15T09:00:01.000-00:00"
                        :tr {:alkuosa 1
                             :numero 1
                             :alkuetaisyys 1
                             :loppuetaisyys 2
                             :loppuosa 2}
                        :urakka (hae-oulun-alueurakan-2014-2019-id)
                        :sanktiot nil
                        :selvitys-pyydetty true
                        :tekija :tilaaja
                        :kohde "Kohde"}
        fim-vastaus (slurp (io/resource "xsd/fim/esimerkit/hae-oulun-hoidon-urakan-kayttajat.xml"))
        viesti-id (str (UUID/randomUUID))]

    (with-fake-http
      [+testi-fim+ fim-vastaus
       +testi-sms-url+ "ok"
       {:url "http://localhost:8084/harja/api/sahkoposti/xml" :method :post} (onnistunut-sahkopostikuittaus viesti-id)]
      (kutsu-http-palvelua :tallenna-laatupoikkeama +kayttaja-jvh+ laatupoikkeama))

    (is (< 0 (count (hae-ulos-lahtevat-integraatiotapahtumat))) "Sähköposti lähetettiin")))

(defn palvelukutsu-tallenna-suorasanktio [kayttaja s lp hk-alkupvm hk-loppupvm]
  (kutsu-http-palvelua
    :tallenna-suorasanktio kayttaja {:sanktio s
                                     :laatupoikkeama lp
                                     :hoitokausi [hk-alkupvm hk-loppupvm]}))

(defn palvelukutsu-poista-sanktio [kayttaja sanktio-id urakka-id]
  (kutsu-http-palvelua
    :poista-sanktio kayttaja {:id sanktio-id
                              :urakka-id urakka-id}))

(deftest tallenna-suorasanktio-paallystysurakassa-sakko-ja-bonus
  (let [urakka-id (hae-urakan-id-nimella "Muhoksen päällystysurakka")
        perustelu "ABC kissa kävelee"
        perintapvm (pvm/->pvm-aika "3.1.2017 22:00:00")
        sanktiorunko {:suorasanktio true
                      :tyyppi {:id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 4;"))}
                      :toimenpideinstanssi (hae-muhoksen-paallystysurakan-tpi-id)
                      :perintapvm perintapvm
                      :vakiofraasi :laadunvalvontaan-liittyvien-mittausten-ym-toimien-laiminlyonnit}
        sakko (merge sanktiorunko {:laji :yllapidon_sakko :tyyppi {:id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 3;"))} :summa 1234})
        bonus (merge sanktiorunko {:laji :yllapidon_bonus :tyyppi {:id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 4;"))} :summa -4321})
        muistutus (merge sanktiorunko {:laji :yllapidon_muistutus :tyyppi {:id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 5;"))} :summa nil})
        laatupoikkeama {:tekijanimi "Järjestelmä Vastaava"
                        :paatos {:paatos "sanktio", :kasittelyaika (pvm/->pvm-aika "2.1.2017 22:00:00"), :kasittelytapa :kommentit, :perustelu perustelu}
                        :aika (pvm/->pvm-aika "1.1.2017 08:00:00"), :urakka urakka-id,
                        :yllapitokohde (hae-muhoksen-paallystysurakan-testikohteen-id)}
        hk-alkupvm (pvm/->pvm "1.1.2017")
        hk-loppupvm (pvm/->pvm "31.12.2017")]
    (testing "Päällystysurakan suorasanktion ja bonuksen tallennus"
      (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                         +kayttaja-jvh+ sakko laatupoikkeama hk-alkupvm hk-loppupvm)
            sanktiot-ja-bonukset-sakon-jalkeen (kutsu-palvelua (:http-palvelin jarjestelma)
                                                 :hae-urakan-sanktiot-ja-bonukset +kayttaja-jvh+ {:urakka-id urakka-id
                                                                                                  :alku hk-alkupvm
                                                                                                  :loppu hk-loppupvm})
            _ (palvelukutsu-tallenna-suorasanktio
                +kayttaja-jvh+ bonus laatupoikkeama hk-alkupvm hk-loppupvm)
            sanktiot-ja-bonukset-bonuksen-jalkeen (kutsu-palvelua (:http-palvelin jarjestelma)
                                                    :hae-urakan-sanktiot-ja-bonukset +kayttaja-jvh+ {:urakka-id urakka-id
                                                                                                     :alku hk-alkupvm
                                                                                                     :loppu hk-loppupvm})
            muistutus-id (palvelukutsu-tallenna-suorasanktio
                           +kayttaja-jvh+ muistutus laatupoikkeama hk-alkupvm hk-loppupvm)
            sanktiot-ja-bonukset-muistutuksen-jalkeen (kutsu-palvelua (:http-palvelin jarjestelma)
                                                        :hae-urakan-sanktiot-ja-bonukset +kayttaja-jvh+ {:urakka-id urakka-id
                                                                                                         :alku hk-alkupvm
                                                                                                         :loppu hk-loppupvm})
            lisatty-sakko (first (filter #(= -1234.0 (:summa %)) sanktiot-ja-bonukset-sakon-jalkeen))
            lisatty-bonus (first (filter #(= 4321.0 (:summa %)) sanktiot-ja-bonukset-bonuksen-jalkeen))
            lisatty-muistutus (first (filter #(and (= nil (:summa %))) sanktiot-ja-bonukset-muistutuksen-jalkeen))]
        (is (number? (:id lisatty-sakko)) "Tallennus palauttaa uuden id:n")
        (is (= :yllapidon_sakko (:laji lisatty-sakko)) "Päällystysurakan bonuksen oikea sanktiolaji")
        (is (= "Ylläpidon sakko" (:nimi (:tyyppi lisatty-sakko))) "Päällystysurakan sakon oikea sanktiotyyppi")
        (is (= :yllapidon_bonus (:laji lisatty-bonus)) "Päällystysurakan bonuksen oikea bonuslaji")
        (is (nil? (:laji-nimi lisatty-bonus)) "Legacy-ylläpitobonukselle ei liitetä bonusprofiilin nimeä")
        (is (= "Ylläpidon muistutus" (:nimi (:tyyppi lisatty-muistutus))) "Päällystysurakan muistutuksen oikea sanktiotyyppi")
        (is (= -1234.0 (:summa lisatty-sakko)) "Päällystysurakan sakon oikea summa")
        (is (= 4321.0 (:summa lisatty-bonus)) "Päällystysurakan bonuksen oikea summa")
        (is (= nil (:summa lisatty-muistutus)) "Päällystysurakan bonuksen oikea summa")
        (is (= (hae-urakan-id-nimella "Muhoksen päällystysurakka") (get-in lisatty-sakko [:laatupoikkeama :urakka])) "Päällystysurakan sanktiorunko oikea summa")
        (is (= perustelu (get-in lisatty-sakko [:laatupoikkeama :paatos :perustelu])) "Päällystysurakan sanktiorunko oikea summa")))

    ;; Siivoa roskat
    (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))

(deftest tallenna-suorasanktio-paallystysurakassa-johtaa-tyypin-lajista
  (let [urakka-id (hae-urakan-id-nimella "Muhoksen päällystysurakka")
        perustelu "ABC tyyppi johdetaan ylläpidon lajista"
        sanktiorunko {:suorasanktio true
                      :toimenpideinstanssi (hae-muhoksen-paallystysurakan-tpi-id)
                      :perintapvm (pvm/->pvm-aika "3.1.2017 22:00:00")
                      :vakiofraasi :laadunvalvontaan-liittyvien-mittausten-ym-toimien-laiminlyonnit}
        laatupoikkeama {:tekijanimi "Järjestelmä Vastaava"
                        :paatos {:paatos "sanktio" :kasittelyaika (pvm/->pvm-aika "2.1.2017 22:00:00")
                                 :kasittelytapa :kommentit :perustelu perustelu}
                        :aika (pvm/->pvm-aika "1.1.2017 08:00:00") :urakka urakka-id
                        :yllapitokohde (hae-muhoksen-paallystysurakan-testikohteen-id)}
        hk-alkupvm (pvm/->pvm "1.1.2017")
        hk-loppupvm (pvm/->pvm "31.12.2017")
        tallennetun-tyyppi-koodi (fn [sanktio-id]
                                   (ffirst (q (str "SELECT st.koodi FROM sanktio s JOIN sanktiotyyppi st ON st.id = s.tyyppi WHERE s.id = " sanktio-id))))]
    (try
      (doseq [[laji summa koodi] [[:yllapidon_sakko 1234 3]
                                  [:yllapidon_bonus -4321 4]
                                  [:yllapidon_muistutus nil 5]]]
        (testing (str "Lajin " laji " tyyppi johdetaan, kun sitä ei anneta")
          (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                             +kayttaja-jvh+ (assoc sanktiorunko :laji laji :summa summa)
                             laatupoikkeama hk-alkupvm hk-loppupvm)]
            (is (= koodi (tallennetun-tyyppi-koodi sanktio-id))))))
      (testing "Ylläpidon lajille annettu väärä tyyppi hylätään"
        (try+
          (palvelukutsu-tallenna-suorasanktio
            +kayttaja-jvh+
            (assoc sanktiorunko :laji :yllapidon_sakko :summa 1
              :tyyppi {:id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 4;"))})
            laatupoikkeama hk-alkupvm hk-loppupvm)
          (is false "Väärä sanktiotyyppi pitäisi hylätä")
          (catch [:type :sanktio-kirjausvirhe] {:keys [virheet]}
            (is (= :sanktiotyyppi-ei-sallittu (:koodi (first virheet)))))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-suorasanktio-hoidon-urakassa-sakko
  (let [urakka-id (hae-oulun-alueurakan-2014-2019-id)
        perustelu "ABC gorilla gävelee hoidon urakka-alueella"
        perintapvm (pvm/->pvm-aika "3.1.2017 22:00:00")
        sanktiorunko-hoito {:suorasanktio true
                            :toimenpideinstanssi (hae-oulun-alueurakan-talvihoito-tpi-id)
                            :perintapvm perintapvm}
        hoidon-sakko (merge sanktiorunko-hoito {:laji :A :summa 665.9
                                                :tyyppi {:id (ffirst (q (str "SELECT id FROM sanktiotyyppi where koodi = 13;")))
                                                         :nimi "Talvihoito, päätiet"}
                                                :indeksi "MAKU 2010"})
        hoidon-muistutus (merge sanktiorunko-hoito {:laji :muistutus :summa nil :tyyppi
                                                    {:id (ffirst (q (str "SELECT id FROM sanktiotyyppi where koodi = 13;")))
                                                     :nimi "Talvihoito, päätiet"}})
        laatupoikkeama {:tekijanimi "Järjestelmä Vastaava"
                        :paatos {:paatos "sanktio", :kasittelyaika (pvm/->pvm-aika "2.1.2017 22:00:00"), :kasittelytapa :kommentit, :perustelu perustelu}
                        :aika (pvm/->pvm-aika "1.1.2017 08:00:00"), :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "1.1.2017")
        hk-loppupvm (pvm/->pvm "31.12.2017")]
    (testing "Hoitourakan suorasanktion tallennus"
      (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                         +kayttaja-jvh+ hoidon-sakko laatupoikkeama hk-alkupvm hk-loppupvm)
            sanktiot-sakon-jalkeen (kutsu-palvelua (:http-palvelin jarjestelma)
                                     :hae-urakan-sanktiot-ja-bonukset +kayttaja-jvh+ {:urakka-id urakka-id
                                                                                      :alku hk-alkupvm
                                                                                      :loppu hk-loppupvm})
            muistutus-id (palvelukutsu-tallenna-suorasanktio
                           +kayttaja-jvh+ hoidon-muistutus laatupoikkeama hk-alkupvm hk-loppupvm)
            sanktiot-muistutuksen-jalkeen (kutsu-palvelua (:http-palvelin jarjestelma)
                                            :hae-urakan-sanktiot-ja-bonukset +kayttaja-jvh+ {:urakka-id urakka-id
                                                                                             :alku hk-alkupvm
                                                                                             :loppu hk-loppupvm})
            lisatty-hoidon-sakko (first (filter #(= -665.9 (:summa %)) sanktiot-sakon-jalkeen))
            lisatty-hoidon-muistutus (first (filter #(= nil (:summa %)) sanktiot-muistutuksen-jalkeen))]
        (is (number? (:id lisatty-hoidon-sakko)) "Tallennus palauttaa uuden id:n")
        (is (number? (:id lisatty-hoidon-muistutus)) "Tallennus palauttaa uuden id:n")
        (is (= :A (:laji lisatty-hoidon-sakko)) "Hoitourakan bonuksen oikea sanktiolaji")
        (is (= "Talvihoito, päätiet" (:nimi (:tyyppi lisatty-hoidon-sakko))) "Hoitourakan sakon oikea sanktiotyyppi")
        (is (= :muistutus (:laji lisatty-hoidon-muistutus)) "Hoitourakan muistutuksen oikea sanktiolaji")
        (is (= "Talvihoito, päätiet" (:nimi (:tyyppi lisatty-hoidon-muistutus))) "Hoitourakan bonuksen oikea sanktiotyyppi")
        (is (= -665.9 (:summa lisatty-hoidon-sakko)) "Hoitourakan sakon oikea summa")
        (is (= "MAKU 2010" (:indeksi lisatty-hoidon-sakko)) "Indeksi oikein")
        (is (= nil (:summa lisatty-hoidon-muistutus)) "Hoitourakan bonuksen oikea summa")
        (is (= (hae-oulun-alueurakan-2014-2019-id) (get-in lisatty-hoidon-sakko [:laatupoikkeama :urakka])) "Hoitourakan sanktiorunko-hoito oikea summa")
        (is (= perustelu (get-in lisatty-hoidon-sakko [:laatupoikkeama :paatos :perustelu])) "Hoitourakan sanktiorunko-hoito oikea summa")

        (testing "Poista suorasanktio ja siihen liittyvä laatupoikkeama :poista-sanktio-rajapinnan kautta"
          (let [poistettu-sanktio-id (palvelukutsu-poista-sanktio
                                       +kayttaja-jvh+ (:id lisatty-hoidon-sakko) (hae-oulun-alueurakan-2014-2019-id))
                poistettu-suorasanktio-kannassa (q-sanktio-leftjoin-laatupoikkeama poistettu-sanktio-id)]
            (is (= true (:poistettu poistettu-suorasanktio-kannassa)))
            (is (= true (:lp_poistettu poistettu-suorasanktio-kannassa)))))))


    ;; Siivoa roskat
    (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))

(deftest tallenna-suorasanktio-liittaa-laatupoikkeamaan-liitteen
  (let [urakka-id (hae-oulun-alueurakan-2014-2019-id)
        perustelu "ABC suorasanktion liite linkitetään laatupoikkeamaan"
        sanktiorunko {:suorasanktio true
                      :toimenpideinstanssi (hae-oulun-alueurakan-talvihoito-tpi-id)
                      :perintapvm (pvm/->pvm-aika "3.1.2017 22:00:00")
                      :laji :A
                      :summa 665.9
                      :tyyppi {:id (ffirst (q "SELECT id FROM sanktiotyyppi where koodi = 13;"))}
                      :indeksi "MAKU 2010"}
        laatupoikkeama {:tekijanimi "Järjestelmä Vastaava"
                        :paatos {:paatos "sanktio" :kasittelyaika (pvm/->pvm-aika "2.1.2017 22:00:00")
                                 :kasittelytapa :kommentit :perustelu perustelu}
                        :aika (pvm/->pvm-aika "1.1.2017 08:00:00") :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "1.1.2017")
        hk-loppupvm (pvm/->pvm "31.12.2017")
        _ (u "INSERT INTO liite (tyyppi, nimi, liite_oid, lahde) VALUES ('image/jpeg', 'sanktion-liite.jpg', '123', 'harja-ui')")
        liite-id (ffirst (q "SELECT id FROM liite WHERE nimi = 'sanktion-liite.jpg';"))
        liitteet-laatupoikkeamassa (fn [sanktio-id]
                                     (ffirst (q (str "SELECT count(*) FROM laatupoikkeama_liite pl
                                                        JOIN sanktio s ON s.laatupoikkeama = pl.laatupoikkeama
                                                       WHERE s.id = " sanktio-id " AND pl.liite = " liite-id ";"))))]
    (testing "Sanktiolomakkeen liite avaimella :uudet-liitteet linkitetään laatupoikkeamaan"
      (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                         +kayttaja-jvh+ sanktiorunko
                         (assoc laatupoikkeama :uudet-liitteet [{:id liite-id}])
                         hk-alkupvm hk-loppupvm)]
        (is (= 1 (liitteet-laatupoikkeamassa sanktio-id)))))))

(deftest poista-laatupoikkeaman-sanktio-peruu-paatoksen-eika-poista-laatupoikkeamaa
  ;; Laatupoikkeaman kautta määrätyn (ei-suora)sanktion poisto eroaa suorasanktion poistosta:
  ;; laatupoikkeamaa EI poisteta, vaan sen päätös perutaan (nollataan), jolloin laatupoikkeaman
  ;; lukitus poistuu ja sitä voi taas muokata (vrt. HARJA-1954). Päätös perutaan silloinkin,
  ;; kun laatupoikkeamalle jää muita aktiivisia sanktioita.
  (let [urakka-id (hae-oulun-alueurakan-2014-2019-id)
        perustelu "Poistotesti: laatupoikkeaman sanktion poisto"
        sanktiorunko {:perintapvm #inst "2016-09-15T09:00:01.000-00:00"
                      :laji :A
                      :tyyppi {:id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 13;"))}
                      :indeksi "MAKU 2010"
                      :suorasanktio false
                      :toimenpideinstanssi 4
                      :vakiofraasi nil}
        laatupoikkeama {:yllapitokohde nil
                        :sijainti {:type :point
                                   :coordinates [382554.0523636384 6675978.549765582]}
                        :kuvaus "Poistotesti kuvaus"
                        :aika #inst "2016-09-15T09:00:01.000-00:00"
                        :tr {:numero 1 :alkuosa 1 :alkuetaisyys 1 :loppuosa 2 :loppuetaisyys 2}
                        :urakka urakka-id
                        :tekija :tilaaja
                        :kohde "Poistotesti kohde"
                        :paatos {:paatos :sanktio
                                 :kasittelytapa :puhelin
                                 :kasittelyaika #inst "2016-09-15T09:00:01.000-00:00"
                                 :perustelu perustelu}
                        :sanktiot [(assoc sanktiorunko :summa 100)
                                   (assoc sanktiorunko :summa 200)]}
        ;; Rakennuttajakonsultilla on kirjoitusoikeus (W) muttei "poisto"-oikeutta.
        rakennuttajakonsultti {:sahkoposti "rk@example.org"
                               :kayttajanimi "rk-testi"
                               :sukunimi "Konsultti"
                               :etunimi "Reijo"
                               :roolit #{}
                               :id 22
                               :organisaatio {:id 10 :nimi "Pohjois-Pohjanmaa" :tyyppi "hallintayksikko"}
                               :organisaation-urakat #{urakka-id}
                               :organisaatioroolit {}
                               :urakkaroolit {urakka-id #{"Rakennuttajakonsultti"}}}
        tallennettu (kutsu-http-palvelua :tallenna-laatupoikkeama +kayttaja-jvh+ laatupoikkeama)
        lp-id (:id tallennettu)
        sanktiot (:sanktiot tallennettu)
        poistettava-id (get-in sanktiot [0 :id])
        jaava-id (get-in sanktiot [1 :id])]

    (is (= 2 (count sanktiot)) "Laatupoikkeamalla on kaksi sanktiota")

    (testing "Ennen poistoa laatupoikkeamalla on päätös"
      (let [lp (first (q-map "SELECT kasittelyaika, paatos, perustelu FROM laatupoikkeama WHERE id = " lp-id ";"))]
        (is (some? (:kasittelyaika lp)) "Käsittelyaika on asetettu")
        (is (some? (:paatos lp)) "Päätös on asetettu")))

    (testing "Ilman poisto-oikeutta laatupoikkeaman sanktiota ei voi poistaa"
      (let [vastaus (try
                      (palvelukutsu-poista-sanktio rakennuttajakonsultti jaava-id urakka-id)
                      (catch ExceptionInfo e e))]
        (is (= ExceptionInfo (type vastaus)) "Poisto heittää poikkeuksen")
        (is (= EiOikeutta (type (ex-data vastaus))) "Poikkeus on oikeuksien puutteesta")
        (is (false? (boolean (:poistettu (q-sanktio-leftjoin-laatupoikkeama jaava-id))))
          "Sanktio jää aktiiviseksi kun poisto estyy")
        (let [lp (first (q-map "SELECT kasittelyaika, paatos FROM laatupoikkeama WHERE id = " lp-id ";"))]
          (is (some? (:kasittelyaika lp)) "Laatupoikkeaman päätös säilyy kun poisto estyy"))))

    (testing "Poisto-oikeudella laatupoikkeaman sanktion poisto peruu päätöksen mutta säilyttää laatupoikkeaman"
      (let [poistettu-id (palvelukutsu-poista-sanktio +kayttaja-jvh+ poistettava-id urakka-id)
            poistettu-sanktio (q-sanktio-leftjoin-laatupoikkeama poistettava-id)
            jaava-sanktio (q-sanktio-leftjoin-laatupoikkeama jaava-id)
            lp (first (q-map (str "SELECT poistettu, kasittelyaika, paatos, perustelu, "
                               "kasittelytapa, muu_kasittelytapa "
                               "FROM laatupoikkeama WHERE id = ") lp-id ";"))]
        (is (= poistettava-id poistettu-id) "Poisto palauttaa poistetun sanktion id:n")
        (is (true? (:poistettu poistettu-sanktio)) "Poistettu sanktio on merkitty poistetuksi")
        (is (false? (boolean (:lp_poistettu poistettu-sanktio))) "Laatupoikkeamaa EI ole poistettu")
        (is (false? (boolean (:poistettu jaava-sanktio))) "Toinen sanktio jää aktiiviseksi")
        (is (nil? (:kasittelyaika lp)) "Käsittelyaika on nollattu")
        (is (nil? (:paatos lp)) "Päätös on nollattu")
        (is (nil? (:perustelu lp)) "Perustelu on nollattu")
        (is (nil? (:kasittelytapa lp)) "Käsittelytapa on nollattu")
        (is (nil? (:muu_kasittelytapa lp)) "Muu käsittelytapa on nollattu")))))

(deftest tallenna-suorasanktio-2021-alkavassa-mhu-urakassa-sakko
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        perustelu "ABC koira kävelee MHU-alueella"
        tpi-id-iin-talvihoito (ffirst (q "SELECT id FROM toimenpideinstanssi where nimi = 'Iin MHU 2021-2026 Talvihoito TP';"))
        ;; asetetaan tähän indeksi jolla on arvo, jotta varmistetaan että backendin varmistus toimii, indeksi pitää siis tässä tapauksessa nillata
        sanktio {:suorasanktio true, :laji :A, :summa 777, :indeksi "MAKU 2015", :toimenpideinstanssi tpi-id-iin-talvihoito, :perintapvm #inst "2021-10-02T21:00:00.000-00:00"
                 :maaraystapa "tyomaakokous"
                 :tyyppi {:id (ffirst (q (str "SELECT id FROM sanktiotyyppi where koodi = 13;"))),
                          :nimi "Talvihoito, päätiet", :toimenpidekoodi 618}}
        laatupoikkeama {:tekijanimi "Max Power"
                        :paatos {:paatos "sanktio", :kasittelyaika (pvm/->pvm-aika "2.10.2021 22:00:00"), :kasittelytapa :kommentit, :perustelu perustelu}
                        :aika (pvm/->pvm-aika "1.10.2021 08:00:00"), :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "1.10.2021")
        hk-loppupvm (pvm/->pvm "31.12.2021")
        sanktio-id (palvelukutsu-tallenna-suorasanktio
                     +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm)
        sanktiot-sakon-jalkeen (kutsu-palvelua (:http-palvelin jarjestelma)
                                 :hae-urakan-sanktiot-ja-bonukset +kayttaja-jvh+ {:urakka-id urakka-id
                                                                                  :alku hk-alkupvm
                                                                                  :loppu hk-loppupvm})
        lisatty-hoidon-sakko (first (filter #(= (get-in % [:laatupoikkeama :paatos :perustelu]) perustelu)
                                      sanktiot-sakon-jalkeen))]
    (is (number? (:id lisatty-hoidon-sakko)) "Tallennus palauttaa uuden id:n")
    (is (= :A (:laji lisatty-hoidon-sakko)) "Hoitourakan bonuksen oikea sanktiolaji")
    (is (= "Talvihoito, päätiet" (:nimi (:tyyppi lisatty-hoidon-sakko))) "Hoitourakan sakon oikea sanktiotyyppi")
    (is (= -777.0 (:summa lisatty-hoidon-sakko)) "Hoitourakan sakon oikea summa")
    (is (nil? (:indeksi lisatty-hoidon-sakko)) "Indeksi oltava nil koska MHU jonka alkuvuosi > 2020")
    (is (= "tyomaakokous" (ffirst (q "SELECT maaraystapa FROM sanktio WHERE id = " sanktio-id)))
      "Määräystapa tallentuu lisäyksessä")
    (is (= (hae-iin-maanteiden-hoitourakan-2021-2026-id) (get-in lisatty-hoidon-sakko [:laatupoikkeama :urakka])) "Hoitourakan sanktiorunko-hoito oikea summa")
    (is (= perustelu (get-in lisatty-hoidon-sakko [:laatupoikkeama :paatos :perustelu])) "Hoitourakan sanktiorunko-hoito oikea summa")

    (palvelukutsu-tallenna-suorasanktio
      +kayttaja-jvh+ (assoc sanktio :id sanktio-id :maaraystapa "valikatselmus") laatupoikkeama hk-alkupvm hk-loppupvm)
    (is (= "valikatselmus" (ffirst (q "SELECT maaraystapa FROM sanktio WHERE id = " sanktio-id)))
      "Määräystapa päivittyy updatessa")


    ;; Siivoa roskat
    (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))

(deftest tallenna-suorasanktio-validoi-aktiivisen-sanktio-konfiguraation
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        perustelu "ABC aktiivinen sanktio-konfiguraatio"
        tpi-id-iin-talvihoito (ffirst (q "SELECT id FROM toimenpideinstanssi where nimi = 'Iin MHU 2021-2026 Talvihoito TP';"))
        sanktiotyyppi-id (ffirst (q (str "SELECT id FROM sanktiotyyppi where koodi = 13;")))
        sanktio {:suorasanktio true
                 :laji :A
                 :summa 777
                 :toimenpideinstanssi tpi-id-iin-talvihoito
                 :perintapvm #inst "2021-10-02T21:00:00.000-00:00"
                 :tyyppi {:id sanktiotyyppi-id
                          :nimi "Talvihoito, päätiet"
                          :toimenpidekoodi 618}}
        laatupoikkeama {:tekijanimi "Max Power"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "2.10.2021 22:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "1.10.2021 08:00:00")
                        :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "1.10.2021")
        hk-loppupvm (pvm/->pvm "31.12.2021")
        validointikutsu (atom nil)]
    (try
      (with-redefs [ls-sanktio-konfiguraatio/vaadi-sallittu-sanktiokonfiguraatiorivi
                    (fn [_ params]
                      (reset! validointikutsu params))]
        (palvelukutsu-tallenna-suorasanktio
          +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))
    (is (= {:urakka-id urakka-id
            :hoitovuosi 1
            :soveltuvuuskonteksti :urakka
            :laji :A
            :sanktiotyyppi-id sanktiotyyppi-id
            :sanktio-id nil
            :poistettu nil}
           @validointikutsu)
      "Suorasanktion tallennuksen pitää validoida aktiivinen sanktio-konfiguraatio oikeassa kontekstissa")))

(deftest tallenna-vhu-portaittainen-sanktio-laskee-summan-jarjestysnumerolla
  (let [urakka-id (hae-urakan-id-nimella "Rentoselän urakka")
        perustelu "VHU portaittainen sopimussanktio"
        sanktiotyyppi-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 24"))
        sanktio {:suorasanktio true
                 :laji :sopimuksen_vastainen_toiminta
                 :tyyppi {:id sanktiotyyppi-id}
                 :perintapvm (pvm/->pvm "15.11.2024")}
        laatupoikkeama {:tekijanimi "Järjestelmä Vastaava"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "15.11.2024 08:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "14.11.2024 08:00:00")
                        :urakka urakka-id
                        :yllapitokohde nil}
        hk-alkupvm (pvm/->pvm "01.10.2024")
        hk-loppupvm (pvm/->pvm "30.09.2025")]
    (try
      (dotimes [_ 2]
        (palvelukutsu-tallenna-suorasanktio
          +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm))
      (is (= [4000.00M 5000.00M]
            (mapv :summa
              (q-map
                (str "SELECT s.maara AS summa
                        FROM sanktio s
                        JOIN laatupoikkeama lp ON lp.id = s.laatupoikkeama
                       WHERE lp.perustelu = '" perustelu "'
                       ORDER BY s.id")))))
      (is (= ["Urakan yhteiset kustannukset TP"]
            (mapv :nimi
              (q-map
                (str "SELECT DISTINCT tpi.nimi
                       FROM sanktio s
                        JOIN laatupoikkeama lp ON lp.id = s.laatupoikkeama
                        JOIN toimenpideinstanssi tpi ON tpi.id = s.toimenpideinstanssi
                       WHERE lp.perustelu = '" perustelu "'")))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-vhu-kirjallinen-muistutus-johtaa-tyypin-lajista
  (let [urakka-id (hae-urakan-id-nimella "Rentoselän urakka")
        perustelu "VHU kirjallisen muistutuksen tyyppi johdetaan lajista"
        sanktio {:suorasanktio true
                 :laji :kirjallinen_muistutus
                 :summa nil
                 :perintapvm (pvm/->pvm "15.11.2024")}
        laatupoikkeama {:tekijanimi "Järjestelmä Vastaava"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "15.11.2024 08:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "14.11.2024 08:00:00")
                        :urakka urakka-id
                        :yllapitokohde nil}
        hk-alkupvm (pvm/->pvm "01.10.2024")
        hk-loppupvm (pvm/->pvm "30.09.2025")]
    (try
      (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                         +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm)]
        (is (= 24
              (ffirst
                (q (str "SELECT st.koodi
                           FROM sanktio s
                           JOIN sanktiotyyppi st ON st.id = s.tyyppi
                          WHERE s.id = " sanktio-id))))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest suorasanktion-kirjausrajoitus-estaa-ylimaaraisen-mutta-sallii-muokkauksen
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        perustelu "Sanktion kirjausrajoitustesti"
        tpi-id (ffirst
                 (q "SELECT id FROM toimenpideinstanssi
                     WHERE nimi = 'Iin MHU 2021-2026 Talvihoito TP'"))
        sanktiotyyppi-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 13"))
        profiilirivi-id (ffirst
                          (q (str "SELECT spr.id
                                     FROM sanktio_profiili_rivi spr
                                          JOIN sanktio_profiili sp ON sp.id = spr.sanktio_profiili_id
                                          JOIN sanktio_laji sl ON sl.id = spr.sanktio_laji_id
                                     WHERE sp.nimi = 'teiden-hoito-2021-ja-uudemmat'
                                       AND sl.koodi = 'A'
                                       AND spr.sanktiotyyppi_id = " sanktiotyyppi-id "
                                       AND spr.soveltuvuuskonteksti = 'urakka'")))
        sanktio {:suorasanktio true
                 :laji :A
                 :summa 777
                 :toimenpideinstanssi tpi-id
                 :perintapvm #inst "2021-10-02T21:00:00.000-00:00"
                 :tyyppi {:id sanktiotyyppi-id
                          :nimi "Talvihoito, päätiet"
                          :toimenpidekoodi 618}}
        laatupoikkeama {:tekijanimi "Max Power"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "2.10.2021 22:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "1.10.2021 08:00:00")
                        :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "1.10.2021")
        hk-loppupvm (pvm/->pvm "30.9.2022")]
    (u (format "UPDATE sanktio_profiili_rivi
                   SET kirjausten_maksimimaara_hoitovuodessa = 1
                 WHERE id = %s"
         profiilirivi-id))
    (try
      (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                         +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm)]
        (let [konfiguraatio (ls-sanktio-konfiguraatio/hae-urakan-sanktio-konfiguraatio
                              (:db jarjestelma)
                              +kayttaja-jvh+
                              {:urakka-id urakka-id
                               :hoitovuosi 1
                               :soveltuvuuskonteksti :urakka})
              rajoitus (some (fn [tyyppi]
                               (when (= sanktiotyyppi-id (:id tyyppi))
                                 (:kirjausrajoitus tyyppi)))
                         (:sanktiotyypit
                           (first (filter #(= :A (:laji %))
                                    (:sanktio-lajit konfiguraatio)))))]
          (is (= {:maksimi 1 :kaytetty 1} rajoitus)))
        (palvelukutsu-tallenna-suorasanktio
          +kayttaja-jvh+ (assoc sanktio :id sanktio-id :summa 778)
          laatupoikkeama hk-alkupvm hk-loppupvm)
        (try+
          (palvelukutsu-tallenna-suorasanktio
            +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm)
          (is false "Toisen saman hoitovuoden sanktion kirjaamisen pitäisi epäonnistua")
          (catch [:type :sanktio-kirjausvirhe] {:keys [sanktio-kirjausvirhe]}
            (is (= :kirjausraja-taynna (:koodi sanktio-kirjausvirhe)))
            (is (= 1 (:maksimi sanktio-kirjausvirhe)))
            (is (= 1 (:kaytetty sanktio-kirjausvirhe))))))
      (finally
        (u (format "UPDATE sanktio_profiili_rivi
                       SET kirjausten_maksimimaara_hoitovuodessa = NULL
                     WHERE id = %s"
             profiilirivi-id))
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-a-sanktio-kayttaa-profiilin-automaattista-summaa
  (let [urakka-id (ffirst (q "SELECT id FROM urakka WHERE nimi = 'Sodankylän MHU 2026-2031'"))
        perustelu "HARJA-2611 profiilin automaattinen summa"
        tpi-id (ffirst (q (str "SELECT id FROM toimenpideinstanssi WHERE urakka = " urakka-id
                            " AND nimi = 'Sodankylän MHU 2026-2031 MHU ja HJU Hoidon johto'")))
        sanktiotyyppi-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 18"))
        sanktio {:suorasanktio true
                 :laji :A
                 :summa 777
                 :toimenpideinstanssi tpi-id
                 :perintapvm #inst "2026-10-02T21:00:00.000-00:00"
                 :tyyppi {:id sanktiotyyppi-id}
                 :soveltuvuuskonteksti :urakka}
        laatupoikkeama {:tekijanimi "Max Power"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "2.10.2026 22:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "1.10.2026 08:00:00")
                        :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "1.10.2026")
        hk-loppupvm (pvm/->pvm "30.9.2027")]
    (try
      (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                         +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm)
            tallennettu (first (q-map (str "SELECT maara FROM sanktio WHERE id = " sanktio-id)))]
        (is (= 6000M (:maara tallennettu))
          "MHU26 A-ryhmän määrä pitää ottaa aktiivisesta profiilista, ei pyynnön summasta"))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-a-sanktio-sailyttaa-profiilin-automaattisen-summan-uudelleentallennuksessa
  (let [urakka-id (ffirst (q "SELECT id FROM urakka WHERE nimi = 'Sodankylän MHU 2026-2031'"))
        perustelu "HARJA-2862 profiilin automaattinen summa save read resave"
        tpi-id (ffirst (q (str "SELECT id FROM toimenpideinstanssi WHERE urakka = " urakka-id
                            " AND nimi = 'Sodankylän MHU 2026-2031 MHU ja HJU Hoidon johto'")))
        sanktiotyyppi-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 18"))
        sanktio {:suorasanktio true
                 :laji :A
                 :summa 777
                 :toimenpideinstanssi tpi-id
                 :perintapvm #inst "2026-10-02T21:00:00.000-00:00"
                 :tyyppi {:id sanktiotyyppi-id}
                 :soveltuvuuskonteksti :urakka}
        laatupoikkeama {:tekijanimi "Max Power"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "2.10.2026 22:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "1.10.2026 08:00:00")
                        :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "1.10.2026")
        hk-loppupvm (pvm/->pvm "30.9.2027")
        lue-sanktio (fn [sanktio-id]
                      (first (filter #(= sanktio-id (:id %))
                                     (kutsu-palvelua (:http-palvelin jarjestelma)
                                                     :hae-urakan-sanktiot-ja-bonukset
                                                     +kayttaja-jvh+
                                                     {:urakka-id urakka-id
                                                      :alku hk-alkupvm
                                                      :loppu hk-loppupvm}))))]
    (try
      (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                         +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm)
            ensimmainen-luku (lue-sanktio sanktio-id)]
        (is (= -6000.0 (:summa ensimmainen-luku))
          "Ensimmäinen luku käyttää profiilin automaattista summaa")
        (palvelukutsu-tallenna-suorasanktio
          +kayttaja-jvh+
          (assoc sanktio :id sanktio-id :summa 1)
          laatupoikkeama hk-alkupvm hk-loppupvm)
        (is (= -6000.0 (:summa (lue-sanktio sanktio-id)))
          "Uudelleentallennus ei saa käyttää clientin summaa"))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-sanktio-kayttaa-profiilin-automaattista-summaa-ilman-vuosirajausta
  (let [urakka-id (hae-urakan-id-nimella "POP MHU Kajaani 2025-2030")
        perustelu "Profiili määrää sanktion summan ilman vuosirajausta"
        tpi-id (ffirst (q (str "SELECT id FROM toimenpideinstanssi WHERE urakka = " urakka-id " LIMIT 1")))
        sanktiotyyppi-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 13"))
        sanktio {:suorasanktio true
                 :laji :A
                 :summa 777
                 :toimenpideinstanssi tpi-id
                 :perintapvm #inst "2025-10-02T21:00:00.000-00:00"
                 :tyyppi {:id sanktiotyyppi-id}
                 :soveltuvuuskonteksti :urakka}
        laatupoikkeama {:tekijanimi "Max Power"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "2.10.2025 22:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "1.10.2025 08:00:00")
                        :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "1.10.2025")
        hk-loppupvm (pvm/->pvm "30.9.2026")]
    (try
      (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                         +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm)
            tallennettu (first (q-map (str "SELECT maara FROM sanktio WHERE id = " sanktio-id)))]
        (is (= 4000M (:maara tallennettu))
          "Aktiivisen sanktioprofiilin automaattinen summa ohittaa pyynnön summan myös MHU25-urakassa"))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-b-sanktiot-kayttavat-profiilin-normaalimaaraa
  (let [urakka-id (ffirst (q "SELECT id FROM urakka WHERE nimi = 'Sodankylän MHU 2026-2031'"))
        perustelu "HARJA-2612 B-profiilin normaalimäärät"
        tpi-id (ffirst (q (str "SELECT id FROM toimenpideinstanssi WHERE urakka = " urakka-id
                            " AND nimi = 'Sodankylän MHU 2026-2031 MHU ja HJU Hoidon johto'")))
        tyypit-ja-maarat {18 14000M 19 11000M 20 9000M 17 6000M 21 4000M}
        laatupoikkeama {:tekijanimi "Max Power"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "2.10.2026 22:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "1.10.2026 08:00:00")
                        :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "1.10.2026")
        hk-loppupvm (pvm/->pvm "30.9.2027")]
    (try
      (doseq [[tyyppi odotettu-maara] tyypit-ja-maarat]
        (let [sanktiotyyppi-id (ffirst (q (str "SELECT id FROM sanktiotyyppi WHERE koodi = " tyyppi)))
              sanktio {:suorasanktio true
                       :laji :B
                       :summa 777
                       :toimenpideinstanssi tpi-id
                       :perintapvm #inst "2026-10-02T21:00:00.000-00:00"
                       :tyyppi {:id sanktiotyyppi-id}
                       :soveltuvuuskonteksti :urakka}
              sanktio-id (palvelukutsu-tallenna-suorasanktio
                           +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm)
              tallennettu (first (q-map (str "SELECT normaalimaara, omailmoitettu, maara FROM sanktio WHERE id = " sanktio-id)))]
          (is (= {:normaalimaara odotettu-maara
                  :omailmoitettu false
                  :maara odotettu-maara}
                 tallennettu)
            (str "MHU26 B-tyypin " tyyppi " määrät tulevat profiilista"))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-c-sanktio-validioi-manuaalisen-maaran
  (let [urakka-id (ffirst (q "SELECT id FROM urakka WHERE nimi = 'Sodankylän MHU 2026-2031'"))
        perustelu "HARJA-2614 C-ryhmän manuaalinen määrä"
        tpi-id (ffirst (q (str "SELECT id FROM toimenpideinstanssi WHERE urakka = " urakka-id
                            " AND nimi = 'Sodankylän MHU 2026-2031 MHU ja HJU Hoidon johto'")))
        sanktiotyyppi-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 18"))
        sanktio {:suorasanktio true
                 :laji :C
                 :summa 12.34M
                 :toimenpideinstanssi tpi-id
                 :perintapvm #inst "2026-10-02T21:00:00.000-00:00"
                 :tyyppi {:id sanktiotyyppi-id}
                 :soveltuvuuskonteksti :urakka}
        laatupoikkeama {:tekijanimi "Max Power"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "2.10.2026 22:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "1.10.2026 08:00:00")
                        :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "1.10.2026")
        hk-loppupvm (pvm/->pvm "30.9.2027")]
    (try
      (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                         +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm)
            tallennettu (first (q-map (str "SELECT sanktio_profiili_rivi, maaritystapa, normaalimaara, omailmoitettu, maara "
                                        "FROM sanktio WHERE id = " sanktio-id)))]
        (is (= "manuaalinen" (:maaritystapa tallennettu)))
        (is (number? (:sanktio_profiili_rivi tallennettu)))
        (is (= {:normaalimaara 4000M :omailmoitettu false :maara 12.34M}
               (select-keys tallennettu [:normaalimaara :omailmoitettu :maara])))
        (is (thrown-with-msg?
              IllegalArgumentException
              #"enintään kaksi desimaalia"
              (palvelukutsu-tallenna-suorasanktio
                +kayttaja-jvh+ (assoc sanktio :summa 12.345M) laatupoikkeama hk-alkupvm hk-loppupvm)))
        (is (thrown-with-msg?
              IllegalArgumentException
              #"vähintään 0"
              (palvelukutsu-tallenna-suorasanktio
                +kayttaja-jvh+ (assoc sanktio :summa -0.01M) laatupoikkeama hk-alkupvm hk-loppupvm))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(defn- mhu26-laskettavan-sanktion-testitiedot
  "Sodankylän MHU 2026-2031 -urakan urakka-kontekstin sanktio ja laatupoikkeama laskettavien sanktioiden testeihin."
  [{:keys [laji sanktiotyyppi-koodi perustelu] :as tiedot}]
  (let [urakka-id (ffirst (q "SELECT id FROM urakka WHERE nimi = 'Sodankylän MHU 2026-2031'"))
        tpi-id (ffirst (q (str "SELECT id FROM toimenpideinstanssi WHERE urakka = " urakka-id
                            " AND nimi = 'Sodankylän MHU 2026-2031 MHU ja HJU Hoidon johto'")))
        sanktiotyyppi-id (ffirst (q (str "SELECT id FROM sanktiotyyppi WHERE koodi = " sanktiotyyppi-koodi)))]
    {:urakka-id urakka-id
     :sanktio (merge {:suorasanktio true
                      :laji laji
                      :toimenpideinstanssi tpi-id
                      :perintapvm #inst "2026-10-02T21:00:00.000-00:00"
                      :tyyppi {:id sanktiotyyppi-id
                               :koodi sanktiotyyppi-koodi}
                      :soveltuvuuskonteksti :urakka}
                (dissoc tiedot :laji :sanktiotyyppi-koodi :perustelu))
     :laatupoikkeama {:tekijanimi "Max Power"
                      :tekija :tilaaja
                      :paatos {:paatos "sanktio"
                               :kasittelyaika (pvm/->pvm-aika "2.10.2026 22:00:00")
                               :kasittelytapa :kommentit
                               :perustelu perustelu}
                      :aika (pvm/->pvm-aika "1.10.2026 08:00:00")
                      :urakka urakka-id}
     :hk-alkupvm (pvm/->pvm "1.10.2026")
     :hk-loppupvm (pvm/->pvm "30.9.2027")}))

(defn- tallenna-mhu26-laskettava-sanktio
  [{:keys [sanktio laatupoikkeama hk-alkupvm hk-loppupvm]} sanktion-muutokset]
  (palvelukutsu-tallenna-suorasanktio
    +kayttaja-jvh+ (merge sanktio sanktion-muutokset) laatupoikkeama hk-alkupvm hk-loppupvm))

(defn- lue-laskettu-sanktio [sanktio-id]
  (-> (first (q-map (str "SELECT maaritystapa, normaalimaara, omailmoitettu, maara, laskennan_syote "
                      "FROM sanktio WHERE id = " sanktio-id)))
    (update :laskennan_syote konv/jsonb->clojuremap)))

(deftest tallenna-mhu26-tyon-tekematta-jattaminen-sohjo-oja-laskee-tiekm-kertaa-yksikkohinta
  (let [perustelu "Laskettava sanktio"
        testitiedot (mhu26-laskettavan-sanktion-testitiedot
                      {:laji :tyon_tekematta_jattaminen
                       :sanktiotyyppi-koodi 22})
        tallenna (partial tallenna-mhu26-laskettava-sanktio testitiedot)
        laske-kirjaukset #(ffirst (q (str "SELECT COUNT(*) FROM sanktio s JOIN laatupoikkeama lp ON lp.id = s.laatupoikkeama "
                                       "WHERE lp.perustelu = '" perustelu "'")))]
    (try
      (testing "Palvelin laskee summan itse eikä käytä selaimen lähettämää summaa"
        (let [sanktio-id (tallenna {:laskettava-syote 12.5
                                    :summa 1
                                    :normaalimaara 1
                                    :laskennan-syote {:syote 999}})
              tallennettu (lue-laskettu-sanktio sanktio-id)]
          (is (= "laskettu" (:maaritystapa tallennettu)))
          (is (= 2500M (:maara tallennettu)) "maara on lopullinen palvelimen laskema summa")
          (is (= 2500M (:normaalimaara tallennettu))
            "normaalimaara on laskettu summa ennen oikaisuja, ei raakasyöte")
          (is (false? (:omailmoitettu tallennettu)))
          (is (= perustelu
                 (ffirst (q (str "SELECT perustelu FROM laatupoikkeama WHERE id = (SELECT laatupoikkeama FROM sanktio WHERE id = " sanktio-id ")")))))
          (is (= {:syoteavain "tiekm"
                  :syote 12.5
                  :yksikko "tiekm"
                  :laskentaversio 1
                  :laskentatapa "tiekm_yksikkohinta"
                  :laskentaparametrit {:syoteavain "tiekm"
                                       :yksikko "tiekm"
                                       :desimaalit 2
                                       :yksikkohinta 200.0}}
                 (:laskennan_syote tallennettu))
            "Snapshot sisältää syötteen, laskentatavan ja profiiliparametrit")

          (testing "Virheellinen syöte ei muuta olemassa olevan tapahtuman määrää tai snapshotia"
            (is (thrown-with-msg? IllegalArgumentException #"tiekm.*nollaa suurempi"
                  (tallenna {:id sanktio-id
                             :laskettava-syote -1
                             :summa 1
                             :normaalimaara 1
                             :laskennan-syote {:syote 999}})))
            (is (= tallennettu (lue-laskettu-sanktio sanktio-id))))

          (testing "Muokkaus laskee summan uudelleen uudesta syötteestä"
            (tallenna {:id sanktio-id :laskettava-syote 20})
            (is (= {:maara 4000M :normaalimaara 4000M}
                   (select-keys (lue-laskettu-sanktio sanktio-id) [:maara :normaalimaara]))))

          (testing "Lukupolku palauttaa snapshotin lomakkeelle"
            (let [rivi (first (filter #(= sanktio-id (:id %))
                                (kutsu-palvelua (:http-palvelin jarjestelma)
                                  :hae-urakan-sanktiot-ja-bonukset
                                  +kayttaja-jvh+
                                  {:urakka-id (:urakka-id testitiedot)
                                   :alku (:hk-alkupvm testitiedot)
                                   :loppu (:hk-loppupvm testitiedot)})))]
              (is (= 20 (get-in rivi [:laskennan-syote :syote])))
              (is (= "tiekm_yksikkohinta" (get-in rivi [:laskennan-syote :laskentatapa])))))))

      (testing "Virheellinen syöte hylätään ennen tallennusta ja nimeää kentän, odotetun muodon ja saadun tyypin"
        (let [kirjauksia-ennen-hylkayksia (laske-kirjaukset)]
          (doseq [[syote odotetut-osat] [[nil ["tiekm" "skalaarinen numero" "nil"]]
                                         ["12" ["tiekm" "skalaarinen numero" "java.lang.String"]]
                                         [{:arvo 1} ["tiekm" "skalaarinen numero" "PersistentArrayMap"]]
                                         [0 ["tiekm" "nollaa suurempi"]]
                                         [-1 ["tiekm" "nollaa suurempi"]]
                                         [1.234 ["tiekm" "enintään 2 desimaalia"]]
                                         [Double/NaN ["tiekm" "äärellinen"]]]]
            (let [virhe (try (tallenna {:laskettava-syote syote})
                          nil
                          (catch IllegalArgumentException e (.getMessage e)))]
              (is (some? virhe) (str "Syöte " (pr-str syote) " pitää hylätä"))
              (doseq [osa odotetut-osat]
                (is (str/includes? (str virhe) osa) (str "Virheessä pitää olla " osa ": " virhe)))))
          (is (= kirjauksia-ennen-hylkayksia (laske-kirjaukset))
            "Hylätty syöte ei saa jättää kirjausta kantaan")))

      (testing "Laskettavassa polussa ei ole omailmoituspuolitusta"
        (is (thrown-with-msg? IllegalArgumentException #"Omailmoituspuolitus ei ole sallittu"
              (tallenna {:laskettava-syote 1 :omailmoitettu true}))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-laskettava-sanktio-tallentaa-tiekm-syotteen-palvelimen-laskemana
  (let [perustelu "HARJA-2793 tiekm-syötteen itsenäinen hyväksytty lasku"
        testitiedot (mhu26-laskettavan-sanktion-testitiedot
                      {:laji :tyon_tekematta_jattaminen
                       :sanktiotyyppi-koodi 22
                       :perustelu perustelu})]
    (try
      (let [sanktio-id (tallenna-mhu26-laskettava-sanktio
                         testitiedot
                         {:laskettava-syote 20
                          :summa 1
                          :normaalimaara 1
                          :laskennan-syote {:syote 999}})
            tallennettu (lue-laskettu-sanktio sanktio-id)]
        (is (= {:maara 4000M :normaalimaara 4000M}
               (select-keys tallennettu [:maara :normaalimaara])))
        (is (= {:syoteavain "tiekm"
                :syote 20
                :yksikko "tiekm"
                :laskentaversio 1
                :laskentatapa "tiekm_yksikkohinta"
                :laskentaparametrit {:syoteavain "tiekm"
                                     :yksikko "tiekm"
                                     :desimaalit 2
                                     :yksikkohinta 200.0}}
               (:laskennan_syote tallennettu))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest hae-suorasanktion-tiedot-palauttaa-laskennan-snapshotin-samassa-rakenteessa-kuin-listapolku
  (let [perustelu "HARJA-2616 yksittäisen sanktion snapshot"
        testitiedot (mhu26-laskettavan-sanktion-testitiedot
                      {:laji :tyon_tekematta_jattaminen
                       :sanktiotyyppi-koodi 22
                       :perustelu perustelu})]
    (try
      (let [sanktio-id (tallenna-mhu26-laskettava-sanktio testitiedot {:laskettava-syote 12.5})
            yksittainen (first (sanktiot-q/hae-suorasanktion-tiedot (:db jarjestelma) {:id sanktio-id}))
            listarivi (first (filter #(= sanktio-id (:id %))
                               (kutsu-palvelua (:http-palvelin jarjestelma)
                                 :hae-urakan-sanktiot-ja-bonukset
                                 +kayttaja-jvh+
                                 {:urakka-id (:urakka-id testitiedot)
                                  :alku (:hk-alkupvm testitiedot)
                                  :loppu (:hk-loppupvm testitiedot)})))]
        (is (= {:syoteavain "tiekm"
                :syote 12.5
                :yksikko "tiekm"
                :laskentaversio 1
                :laskentatapa "tiekm_yksikkohinta"
                :laskentaparametrit {:syoteavain "tiekm"
                                     :yksikko "tiekm"
                                     :desimaalit 2
                                     :yksikkohinta 200.0}}
               (:laskennan-syote yksittainen))
          "Yksittäisen sanktion snapshot on keyword-rakenne, ei JSONB-objekti")
        (is (= (:laskennan-syote listarivi) (:laskennan-syote yksittainen))
          "Yksittäinen ja listapolku palauttavat saman snapshotin"))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-laskettu-sanktio-laskee-uudelleen-kun-profiilin-parametrit-muuttuvat
  (let [perustelu "HARJA-2616 vanhan laskennan säilytys"
        testitiedot (mhu26-laskettavan-sanktion-testitiedot
                      {:laji :tyon_tekematta_jattaminen
                       :sanktiotyyppi-koodi 22
                       :perustelu perustelu})
        tallenna (partial tallenna-mhu26-laskettava-sanktio testitiedot)
        aseta-yksikkohinta #(u (str "UPDATE sanktio_profiili_rivi_summamaaritys "
                                 "SET laskentaparametrit = jsonb_set(laskentaparametrit, '{yksikkohinta}', '" % "') "
                                 "WHERE sanktio_profiili_rivi_id = "
                                 "(SELECT sanktio_profiili_rivi FROM sanktio WHERE id = " %2 ") "
                                 "AND maaritystapa = 'laskettu'"))
        yksikkohinta-snapshotissa #(get-in (lue-laskettu-sanktio %) [:laskennan_syote :laskentaparametrit :yksikkohinta])]
    (try
      (let [sanktio-id (tallenna {:laskettava-syote 12.5})]
        (try
          (is (= {:maara 2500M :normaalimaara 2500M} (select-keys (lue-laskettu-sanktio sanktio-id) [:maara :normaalimaara])))
          (aseta-yksikkohinta "300.0" sanktio-id)

          (testing "Profiilin parametrien muutos laskee tapahtuman uudelleen, kun syöte pysyy samana"
            (tallenna {:id sanktio-id
                       :laskettava-syote 12.50M
                       :summa 1
                       :normaalimaara 1
                       :laskennan-syote {:syote 999 :laskentaparametrit {:yksikkohinta 1}}})
            (is (= {:maara 3750.00M :normaalimaara 3750.00M}
                   (select-keys (lue-laskettu-sanktio sanktio-id) [:maara :normaalimaara])))
            (is (= 300.0 (yksikkohinta-snapshotissa sanktio-id)) "Aktiivisen profiilin snapshot tallentuu"))

          (testing "Syötteen muutos laskee uuden määrän ja snapshotin aktiivisella profiililla"
            (tallenna {:id sanktio-id :laskettava-syote 20})
            (is (= {:maara 6000M :normaalimaara 6000M} (select-keys (lue-laskettu-sanktio sanktio-id) [:maara :normaalimaara])))
            (is (= 300.0 (yksikkohinta-snapshotissa sanktio-id)))
            (is (= 20 (:syote (:laskennan_syote (lue-laskettu-sanktio sanktio-id))))))
          (finally
            (aseta-yksikkohinta "200.0" sanktio-id))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-laskettu-sanktio-sailyttaa-yhteensopivan-snapshotin
  (let [perustelu "HARJA-2793 yhteensopivan snapshotin säilytys"
        testitiedot (mhu26-laskettavan-sanktion-testitiedot
                      {:laji :tyon_tekematta_jattaminen
                       :sanktiotyyppi-koodi 22
                       :perustelu perustelu})
        tallenna (partial tallenna-mhu26-laskettava-sanktio testitiedot)]
    (try
      (let [sanktio-id (tallenna {:laskettava-syote 12.5})
            ennen (lue-laskettu-sanktio sanktio-id)]
        (tallenna {:id sanktio-id
                   :laskettava-syote 12.50M
                   :summa 1
                   :normaalimaara 1
                   :laskennan-syote {:syote 999
                                     :laskentaparametrit {:yksikkohinta 1}}})
        (is (= ennen (lue-laskettu-sanktio sanktio-id))
          "Sama raakasyöte ja yhteensopiva snapshot säilyttävät laskennan ja snapshotin"))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-laskettu-sanktio-laskee-uudelleen-kun-snapshotin-laskentatapa-tai-syoteavain-ei-vastaa-profiilia
  (let [perustelu "HARJA-2793 snapshotin laskentatavan vastaavuus"
        testitiedot (mhu26-laskettavan-sanktion-testitiedot
                      {:laji :tyon_tekematta_jattaminen
                       :sanktiotyyppi-koodi 22
                       :perustelu perustelu})
        tallenna (partial tallenna-mhu26-laskettava-sanktio testitiedot)
        maaritys-ehto #(str "sanktio_profiili_rivi_id = "
                         "(SELECT sanktio_profiili_rivi FROM sanktio WHERE id = " % ") "
                         "AND maaritystapa = 'laskettu'")
        lue-maaritys #(first (q (str "SELECT laskentatapa, laskentaparametrit::TEXT "
                                  "FROM sanktio_profiili_rivi_summamaaritys WHERE " (maaritys-ehto %))))
        lue-laskentaversio #(ffirst (q (str "SELECT laskentaversio "
                                         "FROM sanktio_profiili_rivi_summamaaritys WHERE " (maaritys-ehto %))))
        aseta-laskentaversio #(u (str "UPDATE sanktio_profiili_rivi_summamaaritys "
                                   "SET laskentaversio = " %2 " WHERE " (maaritys-ehto %)))
        aseta-maaritys #(u (str "UPDATE sanktio_profiili_rivi_summamaaritys "
                             "SET laskentatapa = '" %2 "', laskentaparametrit = '" %3 "'::JSONB "
                             "WHERE " (maaritys-ehto %)))
        lue-maara-ja-snapshot #(let [tallennettu (lue-laskettu-sanktio %)]
                                 {:maara (:maara tallennettu)
                                  :normaalimaara (:normaalimaara tallennettu)
                                  :laskentatapa (get-in tallennettu [:laskennan_syote :laskentatapa])
                                  :syoteavain (get-in tallennettu [:laskennan_syote :syoteavain])})]
    (try
      (let [sanktio-id (tallenna {:laskettava-syote 12.5})
            [alkuperainen-tapa alkuperaiset-parametrit] (lue-maaritys sanktio-id)]
        (try
          (is (= {:maara 2500M :normaalimaara 2500M :laskentatapa "tiekm_yksikkohinta" :syoteavain "tiekm"}
                 (lue-maara-ja-snapshot sanktio-id)))

          (testing "Laskentaversion vaihtuminen laskee snapshotin uudelleen"
            (aseta-laskentaversio sanktio-id 2)
            (tallenna {:id sanktio-id
                       :laskettava-syote 12.5
                       :summa 1
                       :normaalimaara 1
                       :laskennan-syote {:syote 999}})
            (is (= {:maara 2500M :normaalimaara 2500M :laskentatapa "tiekm_yksikkohinta" :syoteavain "tiekm"}
                   (lue-maara-ja-snapshot sanktio-id)))
            (is (= 2 (lue-laskentaversio sanktio-id))))

          (testing "Laskentatavan vaihtuminen samalla syöteavaimella ja raakasyötteellä laskee uuden määrän ja snapshotin"
            (aseta-maaritys sanktio-id "prosenttiosuus_syotteesta"
              "{\"syoteavain\": \"tiekm\", \"yksikko\": \"tiekm\", \"desimaalit\": 2, \"prosentti\": 10}")
            (tallenna {:id sanktio-id
                       :laskettava-syote 12.5
                       :summa 1
                       :normaalimaara 1
                       :laskennan-syote {:syote 999}})
            (is (= {:maara 1.25M :normaalimaara 1.25M :laskentatapa "prosenttiosuus_syotteesta" :syoteavain "tiekm"}
                   (lue-maara-ja-snapshot sanktio-id))))

          (testing "Syöteavaimen vaihtuminen samalla laskentatavalla ja raakasyötteellä laskee uuden snapshotin"
            (aseta-maaritys sanktio-id "prosenttiosuus_syotteesta"
              "{\"syoteavain\": \"muu_syote\", \"yksikko\": \"tiekm\", \"desimaalit\": 2, \"prosentti\": 20}")
            (tallenna {:id sanktio-id :laskettava-syote 12.5})
            (is (= {:maara 2.5M :normaalimaara 2.5M :laskentatapa "prosenttiosuus_syotteesta" :syoteavain "muu_syote"}
                   (lue-maara-ja-snapshot sanktio-id))))

          (testing "Laskentaparametrin vaihtuminen samalla laskentatavalla ja syöteavaimella laskee uuden määrän ja snapshotin"
            (aseta-maaritys sanktio-id "prosenttiosuus_syotteesta"
              "{\"syoteavain\": \"muu_syote\", \"yksikko\": \"tiekm\", \"desimaalit\": 2, \"prosentti\": 30}")
            (tallenna {:id sanktio-id
                       :laskettava-syote 12.5
                       :summa 1
                       :normaalimaara 1
                       :laskennan-syote {:syote 999}})
            (is (= {:maara 3.75M :normaalimaara 3.75M :laskentatapa "prosenttiosuus_syotteesta" :syoteavain "muu_syote"}
                   (lue-maara-ja-snapshot sanktio-id)))
            (is (= 30 (get-in (lue-laskettu-sanktio sanktio-id)
                        [:laskennan_syote :laskentaparametrit :prosentti]))))
          (finally
            (aseta-laskentaversio sanktio-id 1)
            (aseta-maaritys sanktio-id alkuperainen-tapa alkuperaiset-parametrit))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-tyon-tekematta-jattaminen-muu-kayttaa-kayttajan-lopullista-maaraa
  (let [perustelu "HARJA-2616 muu töiden tekemättä jättäminen"
        testitiedot (mhu26-laskettavan-sanktion-testitiedot
                      {:laji :tyon_tekematta_jattaminen
                       :sanktiotyyppi-koodi 23
                       :perustelu perustelu})]
    (try
      (let [sanktio-id (tallenna-mhu26-laskettava-sanktio testitiedot {:summa 321.5})
            tallennettu (lue-laskettu-sanktio sanktio-id)]
        (is (= 321.5M (:maara tallennettu)) "Käyttäjän syöttämä lopullinen euromäärä tallentuu sellaisenaan")
        (is (nil? (:laskennan_syote tallennettu)) "Manuaalinen määrä ei tallenna laskennan syötettä")
        (is (not= "laskettu" (:maaritystapa tallennettu))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-laskutus-ilman-laskutuskelpoisuutta-laskee-prosenttiosuuden-syotteesta
  (let [perustelu "HARJA-2621 laskutus ilman laskutuskelpoisuutta"
        testitiedot (mhu26-laskettavan-sanktion-testitiedot
                      {:laji :laskutus_ilman_laskutuskelpoisuutta
                       :sanktiotyyppi-koodi 0
                       :perustelu perustelu})
        tallenna (partial tallenna-mhu26-laskettava-sanktio testitiedot)]
    (try
      (let [sanktio-id (tallenna {:laskettava-syote 1234.56 :summa 1})
            tallennettu (lue-laskettu-sanktio sanktio-id)]
        (is (= "laskettu" (:maaritystapa tallennettu)))
        (is (= 246.91M (:maara tallennettu)) "20 % laskutuskelvottomana laskutetusta osuudesta, HALF_UP")
        (is (= 246.91M (:normaalimaara tallennettu)))
        (is (= {:syoteavain "laskutuskelvottomana_laskutettu_osuus"
                :syote 1234.56
                :yksikko "€"
                :laskentaversio 1
                :laskentatapa "prosenttiosuus_syotteesta"
                :laskentaparametrit {:syoteavain "laskutuskelvottomana_laskutettu_osuus"
                                     :yksikko "€"
                                     :desimaalit 2
                                     :prosentti 20}}
               (:laskennan_syote tallennettu)))
        (testing "Negatiivinen syöte ei muuta olemassa olevan tapahtuman määrää tai snapshotia"
          (is (thrown-with-msg? IllegalArgumentException #"laskutuskelvottomana_laskutettu_osuus.*nollaa suurempi"
                (tallenna {:id sanktio-id
                           :laskettava-syote -1
                           :summa 1
                           :normaalimaara 1
                           :laskennan-syote {:syote 999}})))
          (is (= tallennettu (lue-laskettu-sanktio sanktio-id)))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest hae-urakan-sanktio-konfiguraatio-palauttaa-mhu26-rakenteisen-laskentamaarityksen
  (let [urakka-id (ffirst (q "SELECT id FROM urakka WHERE nimi = 'Sodankylän MHU 2026-2031'"))
        vastaus (ls-sanktio-konfiguraatio/hae-urakan-sanktio-konfiguraatio
                  (:db jarjestelma)
                  +kayttaja-jvh+
                  {:urakka-id urakka-id
                   :hoitovuosi 1
                   :soveltuvuuskonteksti :urakka})
        tyyppi (fn [laji koodi]
                 (->> (sanktio-domain/sanktio-konfiguraation-sanktiotyypit vastaus laji)
                   (filter #(= koodi (:koodi %)))
                   first))]
    (is (= [{:maaritystapa :laskettu
             :summa-euroina nil
             :ohjeteksti nil
             :jarjestys 1
             :laskentatapa :tiekm-yksikkohinta
             :laskentaversio 1
             :laskentaparametrit {:syoteavain "tiekm"
                                  :yksikko "tiekm"
                                  :desimaalit 2
                                  :yksikkohinta 200.0}}]
           (:summamaaritykset (tyyppi :tyon_tekematta_jattaminen 22)))
      "Sohjo-ojan tyyppi kuvataan rakenteisena tiekm × yksikköhinta -määrityksenä")
    (is (= [:laskettu] (mapv :maaritystapa (:summamaaritykset (tyyppi :laskutus_ilman_laskutuskelpoisuutta 0)))))
    (is (= :prosenttiosuus-syotteesta
           (:laskentatapa (first (:summamaaritykset (tyyppi :laskutus_ilman_laskutuskelpoisuutta 0))))))
    (is (= 20 (get-in (first (:summamaaritykset (tyyppi :laskutus_ilman_laskutuskelpoisuutta 0)))
                [:laskentaparametrit :prosentti])))
    (is (empty? (:summamaaritykset (tyyppi :tyon_tekematta_jattaminen 23)))
      "Muu töiden tekemättä jättäminen ei ole laskettava")
    (is (empty? (:lukitut-summat (tyyppi :tyon_tekematta_jattaminen 22)))
      "Laskettu määritys ei ole lukittu kiinteä summa")))

(deftest tallenna-mhu26-asiakirjamerkinnan-sanktio-kayttaa-urakkaprofiilin-kiinteaa-summaa
  (let [urakka-id (ffirst (q "SELECT id FROM urakka WHERE nimi = 'Sodankylän MHU 2026-2031'"))
        perustelu "HARJA-2617 asiakirjamerkinnän sanktio"
        tpi-id (ffirst (q (str "SELECT id FROM toimenpideinstanssi WHERE urakka = " urakka-id
                            " AND nimi = 'Sodankylän MHU 2026-2031 MHU ja HJU Hoidon johto'")))
        sanktiotyyppi-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 0"))
        sanktio {:suorasanktio true
                 :laji :asiakirjamerkintojen_paikkansa_pitamattomyys
                 :summa 1
                 :toimenpideinstanssi tpi-id
                 :perintapvm #inst "2026-10-02T21:00:00.000-00:00"
                 :tyyppi {:id sanktiotyyppi-id}
                 :soveltuvuuskonteksti :urakka}
        laatupoikkeama {:tekijanimi "Max Power"
                        :tekija :tilaaja
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "2.10.2026 22:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "1.10.2026 08:00:00")
                        :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "1.10.2026")
        hk-loppupvm (pvm/->pvm "30.9.2027")]
    (try
      (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                         +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm)
            tallennettu (first (q-map (str "SELECT normaalimaara, omailmoitettu, maara FROM sanktio WHERE id = " sanktio-id)))]
        (is (= {:normaalimaara 20000M
                :omailmoitettu false
                :maara 20000M}
               tallennettu)
          "Urakka-kontekstin aktiivinen profiilirivi ohittaa pyynnön summan")
        (try+
          (kutsu-http-palvelua
            :tallenna-laatupoikkeama
            +kayttaja-jvh+
            (assoc (assoc-in laatupoikkeama [:paatos :paatos] :sanktio)
              :sanktiot [(assoc sanktio :suorasanktio false)]))
          (is false "Vain urakka-kontekstiin määriteltyä lajia ei saa tallentaa laatupoikkeaman kautta")
          (catch [:type :sanktio-kirjausvirhe] {:keys [sanktio-kirjausvirhe]}
            (is (= :sanktiolaji-ei-sallittu (:koodi sanktio-kirjausvirhe)))
            (is (= :laatupoikkeama (:soveltuvuuskonteksti sanktio-kirjausvirhe))))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-b-sanktion-omailmoituspuolitus-on-idempotentti-muokkauksessa
  (let [urakka-id (ffirst (q "SELECT id FROM urakka WHERE nimi = 'Sodankylän MHU 2026-2031'"))
        perustelu "HARJA-2612 B-omailmoituksen idempotenssi"
        tpi-id (ffirst (q (str "SELECT id FROM toimenpideinstanssi WHERE urakka = " urakka-id
                            " AND nimi = 'Sodankylän MHU 2026-2031 MHU ja HJU Hoidon johto'")))
        sanktiotyyppi-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 18"))
        sanktio {:suorasanktio true
                 :laji :B
                 :summa 777
                 :toimenpideinstanssi tpi-id
                 :perintapvm #inst "2026-10-03T21:00:00.000-00:00"
                 :tyyppi {:id sanktiotyyppi-id}
                 :soveltuvuuskonteksti :urakka}
        laatupoikkeama {:tekijanimi "Max Power"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "3.10.2026 22:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "3.10.2026 08:00:00")
                        :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "1.10.2026")
        hk-loppupvm (pvm/->pvm "30.9.2027")]
    (try
      (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                         +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm)
            listausrivi (first (filter #(= sanktio-id (:id %))
                                 (kutsu-palvelua (:http-palvelin jarjestelma)
                                   :hae-urakan-sanktiot-ja-bonukset
                                   +kayttaja-jvh+
                                   {:urakka-id urakka-id
                                    :alku hk-alkupvm
                                    :loppu hk-loppupvm})))
            lue #(first (q-map (str "SELECT normaalimaara, omailmoitettu, maara FROM sanktio WHERE id = " sanktio-id)))]
        (is (= {:normaalimaara 14000M :omailmoitettu false :maara 14000M} (lue)))
        (is (= 14000M (:normaalimaara listausrivi))
          "Muokkausnäkymän listaus palauttaa profiilin normaalimäärän")
        (is (false? (:omailmoitettu listausrivi))
          "Muokkausnäkymän listaus palauttaa tallennetun omailmoitusarvon")
        (palvelukutsu-tallenna-suorasanktio
          +kayttaja-jvh+ (assoc sanktio :id sanktio-id :omailmoitettu true) laatupoikkeama hk-alkupvm hk-loppupvm)
        (is (= {:normaalimaara 14000M :omailmoitettu true :maara 7000M} (lue)))
        (palvelukutsu-tallenna-suorasanktio
          +kayttaja-jvh+ (assoc sanktio :id sanktio-id :omailmoitettu false :summa 1) laatupoikkeama hk-alkupvm hk-loppupvm)
        (is (= {:normaalimaara 14000M :omailmoitettu false :maara 14000M} (lue))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-a-sanktion-tyypin-vaihto-paivittaa-summan
  (let [urakka-id (hae-urakan-id-nimella "Sodankylän MHU 2026-2031")
        perustelu "HARJA-2912 sanktion tyypin vaihto päivittää summan"
        tpi-id (hae-toimenpideinstanssi-id-nimella "Sodankylän MHU 2026-2031 MHU ja HJU Hoidon johto")
        tyyppi-18-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 18"))
        tyyppi-19-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 19"))
        sanktio {:suorasanktio true
                 :laji :A
                 :summa 1
                 :toimenpideinstanssi tpi-id
                 :perintapvm (pvm/->pvm-aika "04.10.2026 21:00:00")
                 :tyyppi {:id tyyppi-18-id}
                 :soveltuvuuskonteksti :urakka}
        laatupoikkeama {:tekijanimi "Max Power"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "04.10.2026 22:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "04.10.2026 08:00:00")
                        :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "01.10.2026")
        hk-loppupvm (pvm/->pvm "30.09.2027")]
    (try
      (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                         +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm)
            ennen (first (q-map (str "SELECT normaalimaara, maara, sanktio_profiili_rivi FROM sanktio WHERE id = " sanktio-id)))]
        (is (= {:normaalimaara 6000M :maara 6000M}
               (select-keys ennen [:normaalimaara :maara])))
        (palvelukutsu-tallenna-suorasanktio
          +kayttaja-jvh+
          (assoc sanktio :id sanktio-id :tyyppi {:id tyyppi-19-id} :summa 1)
          laatupoikkeama hk-alkupvm hk-loppupvm)
        (let [jalki (first (q-map (str "SELECT normaalimaara, maara, sanktio_profiili_rivi, tyyppi FROM sanktio WHERE id = " sanktio-id)))]
          (is (= {:normaalimaara 5000M :maara 5000M}
                 (select-keys jalki [:normaalimaara :maara])))
          (is (not= (:sanktio_profiili_rivi ennen) (:sanktio_profiili_rivi jalki)))
          (is (= tyyppi-19-id (:tyyppi jalki)))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-a-sanktion-tyypin-vaihto-sailyttaa-omailmoituksen-puolituksen
  (let [urakka-id (hae-urakan-id-nimella "Sodankylän MHU 2026-2031")
        perustelu "HARJA-2912 tyypin vaihto omailmoituksella"
        tpi-id (hae-toimenpideinstanssi-id-nimella "Sodankylän MHU 2026-2031 MHU ja HJU Hoidon johto")
        tyyppi-18-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 18"))
        tyyppi-19-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 19"))
        sanktio {:suorasanktio true
                 :laji :A
                 :summa 1
                 :omailmoitettu true
                 :toimenpideinstanssi tpi-id
                 :perintapvm (pvm/->pvm-aika "04.10.2026 21:00:00")
                 :tyyppi {:id tyyppi-18-id}
                 :soveltuvuuskonteksti :urakka}
        laatupoikkeama {:tekijanimi "Max Power"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "04.10.2026 22:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "04.10.2026 08:00:00")
                        :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "01.10.2026")
        hk-loppupvm (pvm/->pvm "30.09.2027")
        lue (fn [sanktio-id]
              (first (q-map (str "SELECT normaalimaara, maara, omailmoitettu FROM sanktio WHERE id = " sanktio-id))))]
    (try
      (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                         +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm)]
        (is (= {:normaalimaara 6000M :maara 3000M :omailmoitettu true} (lue sanktio-id)))
        (palvelukutsu-tallenna-suorasanktio
          +kayttaja-jvh+ (assoc sanktio :id sanktio-id :tyyppi {:id tyyppi-19-id})
          laatupoikkeama hk-alkupvm hk-loppupvm)
        (is (= {:normaalimaara 5000M :maara 2500M :omailmoitettu true} (lue sanktio-id))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-a-sanktion-lajin-vaihto-paivittaa-maaritystavan
  (let [urakka-id (hae-urakan-id-nimella "Sodankylän MHU 2026-2031")
        perustelu "HARJA-2912 lajin vaihto päivittää määritystavan"
        tpi-id (hae-toimenpideinstanssi-id-nimella "Sodankylän MHU 2026-2031 MHU ja HJU Hoidon johto")
        tyyppi-18-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 18"))
        sanktio {:suorasanktio true
                 :laji :A
                 :summa 1
                 :toimenpideinstanssi tpi-id
                 :perintapvm (pvm/->pvm-aika "04.10.2026 21:00:00")
                 :tyyppi {:id tyyppi-18-id}
                 :soveltuvuuskonteksti :urakka}
        laatupoikkeama {:tekijanimi "Max Power"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "04.10.2026 22:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "04.10.2026 08:00:00")
                        :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "01.10.2026")
        hk-loppupvm (pvm/->pvm "30.09.2027")
        lue (fn [sanktio-id]
              (first (q-map (str "SELECT maaritystapa, normaalimaara, maara FROM sanktio WHERE id = " sanktio-id))))]
    (try
      (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                         +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm)]
        (is (= "automaattinen" (:maaritystapa (lue sanktio-id))))
        (palvelukutsu-tallenna-suorasanktio
          +kayttaja-jvh+ (assoc sanktio :id sanktio-id :laji :C :summa 12.34M)
          laatupoikkeama hk-alkupvm hk-loppupvm)
        (is (= {:maaritystapa "manuaalinen" :normaalimaara 4000M :maara 12.34M} (lue sanktio-id))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-b-sanktio-sailyttaa-normaalimaaran-tilannekuvana
  (let [urakka-id (hae-urakan-id-nimella "Sodankylän MHU 2026-2031")
        perustelu "HARJA-2618 sanktion normaalimäärän tilannekuva"
        tpi-id (hae-toimenpideinstanssi-id-nimella "Sodankylän MHU 2026-2031 MHU ja HJU Hoidon johto")
        sanktiotyyppi-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 18"))
        sanktio {:suorasanktio true
                 :laji :B
                 :summa 777
                 :toimenpideinstanssi tpi-id
                 :perintapvm #inst "2026-10-04T21:00:00.000-00:00"
                 :tyyppi {:id sanktiotyyppi-id}
                 :soveltuvuuskonteksti :urakka}
        laatupoikkeama {:tekijanimi "Max Power"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "4.10.2026 22:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "4.10.2026 08:00:00")
                        :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "1.10.2026")
        hk-loppupvm (pvm/->pvm "30.9.2027")]
    (try
      (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                         +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm)
            profiilirivi-id (ffirst (q (str "SELECT sanktio_profiili_rivi FROM sanktio WHERE id = " sanktio-id)))]
        (u (str "UPDATE sanktio_profiili_rivi_summamaaritys "
             "SET summa_euroina = 19000 "
             "WHERE sanktio_profiili_rivi_id = " profiilirivi-id " AND maaritystapa = 'automaattinen'"))
        (palvelukutsu-tallenna-suorasanktio
          +kayttaja-jvh+ (assoc sanktio :id sanktio-id :omailmoitettu false :summa 1)
          laatupoikkeama hk-alkupvm hk-loppupvm)
        (is (= {:normaalimaara 14000M :omailmoitettu false :maara 14000M}
               (first (q-map (str "SELECT normaalimaara, omailmoitettu, maara FROM sanktio WHERE id = " sanktio-id))))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

;; Apurit MHU26-sanktion tyypin- ja lajinvaihtotesteille. Tallennus kulkee julkisen palvelukutsun kautta,
;; ja tilanne luetaan sekä tietokannasta että päälistan palvelusta.
(defn- mhu26-vaihtotestin-tiedot [perustelu]
  (let [urakka-id (ffirst (q "SELECT id FROM urakka WHERE nimi = 'Sodankylän MHU 2026-2031'"))]
    {:urakka-id urakka-id
     :tpi-id (ffirst (q (str "SELECT id FROM toimenpideinstanssi WHERE urakka = " urakka-id
                          " AND nimi = 'Sodankylän MHU 2026-2031 MHU ja HJU Hoidon johto'")))
     :laatupoikkeama {:tekijanimi "Max Power"
                      :paatos {:paatos "sanktio"
                               :kasittelyaika (pvm/->pvm-aika "5.10.2026 22:00:00")
                               :kasittelytapa :kommentit
                               :perustelu perustelu}
                      :aika (pvm/->pvm-aika "5.10.2026 08:00:00")
                      :urakka urakka-id}
     :hk-alkupvm (pvm/->pvm "1.10.2026")
     :hk-loppupvm (pvm/->pvm "30.9.2027")}))

(defn- tallenna-mhu26-sanktio-vaihtotestissa
  "Tallentaa uuden (ei :id) tai olemassa olevan (:id) sanktion. `muutokset` täydentää perussanktiota."
  [{:keys [tpi-id laatupoikkeama hk-alkupvm hk-loppupvm]} laji tyyppi-koodi muutokset]
  (palvelukutsu-tallenna-suorasanktio
    +kayttaja-jvh+
    (merge {:suorasanktio true
            :laji laji
            :summa 1
            :toimenpideinstanssi tpi-id
            :perintapvm #inst "2026-10-05T21:00:00.000-00:00"
            :tyyppi {:id (ffirst (q (str "SELECT id FROM sanktiotyyppi WHERE koodi = " tyyppi-koodi)))}
            :soveltuvuuskonteksti :urakka}
      muutokset)
    laatupoikkeama hk-alkupvm hk-loppupvm))

(defn- lue-sanktion-tilanne
  "Palauttaa tallennetun rivin ja päälistan summan samalta sanktiolta."
  [{:keys [urakka-id hk-alkupvm hk-loppupvm]} sanktio-id]
  (assoc (first (q-map (str "SELECT tyyppi, sakkoryhma::text AS laji, sanktio_profiili_rivi, maaritystapa, "
                         "normaalimaara, omailmoitettu, maara FROM sanktio WHERE id = " sanktio-id)))
    :listan-summa (:summa (first (filter #(= sanktio-id (:id %))
                                   (kutsu-palvelua (:http-palvelin jarjestelma)
                                     :hae-urakan-sanktiot-ja-bonukset
                                     +kayttaja-jvh+
                                     {:urakka-id urakka-id
                                      :alku hk-alkupvm
                                      :loppu hk-loppupvm}))))))

(deftest tallenna-mhu26-a-sanktion-tyypin-vaihto-paivittaa-summan
  (let [perustelu "HARJA-2862 A-sanktion tyypin vaihto"
        tiedot (mhu26-vaihtotestin-tiedot perustelu)]
    (try
      (let [sanktio-id (tallenna-mhu26-sanktio-vaihtotestissa tiedot :A 18 {})
            vanha (lue-sanktion-tilanne tiedot sanktio-id)]
        (is (= {:normaalimaara 6000M :maara 6000M :maaritystapa "automaattinen"}
               (select-keys vanha [:normaalimaara :maara :maaritystapa])))
        (tallenna-mhu26-sanktio-vaihtotestissa tiedot :A 17 {:id sanktio-id})
        (let [uusi (lue-sanktion-tilanne tiedot sanktio-id)]
          (is (not= (:sanktio_profiili_rivi vanha) (:sanktio_profiili_rivi uusi))
            "Tallennettu profiilirivi vaihtuu uuden tyypin riviksi")
          (is (= {:normaalimaara 3000M :maara 3000M :maaritystapa "automaattinen"}
                 (select-keys uusi [:normaalimaara :maara :maaritystapa])))
          (is (== -3000 (:listan-summa uusi))
            "Päälista näyttää uuden profiilin summan, ei vanhaa tallennettua")))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-a-sanktion-tyypin-edestakainen-vaihto-palauttaa-alkuperaisen-summan
  (let [perustelu "HARJA-2862 A-sanktion tyypin edestakainen vaihto"
        tiedot (mhu26-vaihtotestin-tiedot perustelu)]
    (try
      (let [sanktio-id (tallenna-mhu26-sanktio-vaihtotestissa tiedot :A 18 {})
            alku (lue-sanktion-tilanne tiedot sanktio-id)
            _ (tallenna-mhu26-sanktio-vaihtotestissa tiedot :A 17 {:id sanktio-id})
            valissa (lue-sanktion-tilanne tiedot sanktio-id)
            _ (tallenna-mhu26-sanktio-vaihtotestissa tiedot :A 18 {:id sanktio-id})
            lopussa (lue-sanktion-tilanne tiedot sanktio-id)]
        (is (= [6000M 3000M 6000M] (map :maara [alku valissa lopussa])))
        (is (= [6000M 3000M 6000M] (map :normaalimaara [alku valissa lopussa])))
        (is (= (:sanktio_profiili_rivi alku) (:sanktio_profiili_rivi lopussa)))
        (is (== -6000 (:listan-summa lopussa))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-b-sanktion-tyypin-vaihto-puolittaa-uuden-normaalimaaran
  (let [perustelu "HARJA-2862 B-sanktion tyypin vaihto omailmoituksella"
        tiedot (mhu26-vaihtotestin-tiedot perustelu)]
    (try
      (let [sanktio-id (tallenna-mhu26-sanktio-vaihtotestissa tiedot :B 18 {:omailmoitettu true})
            vanha (lue-sanktion-tilanne tiedot sanktio-id)]
        (is (= {:normaalimaara 14000M :omailmoitettu true :maara 7000M}
               (select-keys vanha [:normaalimaara :omailmoitettu :maara])))
        (tallenna-mhu26-sanktio-vaihtotestissa tiedot :B 17 {:id sanktio-id :omailmoitettu true})
        (let [uusi (lue-sanktion-tilanne tiedot sanktio-id)]
          (is (= {:normaalimaara 6000M :omailmoitettu true :maara 3000M}
                 (select-keys uusi [:normaalimaara :omailmoitettu :maara]))
            "Uusi normaalimäärä puolitetaan kerran, vanhaa 14000 ei käytetä")
          (is (== -3000 (:listan-summa uusi))))
        (tallenna-mhu26-sanktio-vaihtotestissa tiedot :B 17 {:id sanktio-id :omailmoitettu false})
        (is (= {:normaalimaara 6000M :omailmoitettu false :maara 6000M}
               (select-keys (lue-sanktion-tilanne tiedot sanktio-id)
                 [:normaalimaara :omailmoitettu :maara]))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-sanktion-lajin-vaihto-paivittaa-summan-ja-profiilirivin
  (let [perustelu "HARJA-2862 sanktion lajin vaihto"
        tiedot (mhu26-vaihtotestin-tiedot perustelu)]
    (try
      (let [sanktio-id (tallenna-mhu26-sanktio-vaihtotestissa tiedot :A 18 {})
            vanha (lue-sanktion-tilanne tiedot sanktio-id)]
        (tallenna-mhu26-sanktio-vaihtotestissa tiedot :B 18 {:id sanktio-id})
        (let [uusi (lue-sanktion-tilanne tiedot sanktio-id)]
          (is (= "B" (:laji uusi)))
          (is (= (:tyyppi vanha) (:tyyppi uusi)) "Sanktiotyyppi pysyy samana, vain laji vaihtuu")
          (is (not= (:sanktio_profiili_rivi vanha) (:sanktio_profiili_rivi uusi)))
          (is (= {:normaalimaara 14000M :maara 14000M}
                 (select-keys uusi [:normaalimaara :maara])))
          (is (== -14000 (:listan-summa uusi)))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-sanktion-tyypin-uudelleentallennus-ilman-vaihtoa-ei-muuta-rivia
  (let [perustelu "HARJA-2862 uudelleentallennus ilman tyypin vaihtoa"
        tiedot (mhu26-vaihtotestin-tiedot perustelu)]
    (try
      (let [sanktio-id (tallenna-mhu26-sanktio-vaihtotestissa tiedot :A 17 {})
            ensin (lue-sanktion-tilanne tiedot sanktio-id)]
        (tallenna-mhu26-sanktio-vaihtotestissa tiedot :A 17 {:id sanktio-id :summa 99999})
        (is (= ensin (lue-sanktion-tilanne tiedot sanktio-id))
          "Samalla tyypillä tallennus ei muuta riviä, summaa eikä päälistaa"))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-sanktion-vaihto-automaattisesta-manuaaliseen-vaihtaa-maaritystavan
  (let [perustelu "HARJA-2862 A -> C vaihto"
        tiedot (mhu26-vaihtotestin-tiedot perustelu)]
    (try
      (let [sanktio-id (tallenna-mhu26-sanktio-vaihtotestissa tiedot :A 18 {})]
        (tallenna-mhu26-sanktio-vaihtotestissa tiedot :C 18 {:id sanktio-id :summa 123.45M})
        (let [uusi (lue-sanktion-tilanne tiedot sanktio-id)]
          (is (= "manuaalinen" (:maaritystapa uusi))
            "Tallennettu määritystapa seuraa uutta profiiliriviä")
          (is (= {:normaalimaara 4000M :maara 123.45M :omailmoitettu false}
                 (select-keys uusi [:normaalimaara :maara :omailmoitettu]))
            "Normaalimäärä on C-rivin viitemäärä, ei vanhan A-rivin 6000")
          (is (== -123.45 (:listan-summa uusi)))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-sanktion-vaihto-manuaalisesta-automaattiseen-ei-kayta-vanhaa-manuaalista-summaa
  (let [perustelu "HARJA-2862 C -> A vaihto"
        tiedot (mhu26-vaihtotestin-tiedot perustelu)]
    (try
      (let [sanktio-id (tallenna-mhu26-sanktio-vaihtotestissa tiedot :C 18 {:summa 123.45M})]
        (is (= "manuaalinen" (:maaritystapa (lue-sanktion-tilanne tiedot sanktio-id))))
        (tallenna-mhu26-sanktio-vaihtotestissa tiedot :A 18 {:id sanktio-id :summa 123.45M})
        (let [uusi (lue-sanktion-tilanne tiedot sanktio-id)]
          (is (= "automaattinen" (:maaritystapa uusi)))
          (is (= {:normaalimaara 6000M :maara 6000M}
                 (select-keys uusi [:normaalimaara :maara])))
          (is (== -6000 (:listan-summa uusi)))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-sanktion-kielletty-tyypin-vaihto-ei-muuta-tallennettua-sanktiota
  (let [perustelu "HARJA-2862 kielletty tyypin vaihto"
        tiedot (mhu26-vaihtotestin-tiedot perustelu)]
    (try
      (let [sanktio-id (tallenna-mhu26-sanktio-vaihtotestissa tiedot :A 18 {})
            ennen (lue-sanktion-tilanne tiedot sanktio-id)
            kielletty-tyyppi-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 10"))]
        (try+
          (tallenna-mhu26-sanktio-vaihtotestissa tiedot :A 18
            {:id sanktio-id :tyyppi {:id kielletty-tyyppi-id}})
          (is false "Profiilin vastaisen tyypin vaihdon pitäisi hylätä")
          (catch [:type :sanktio-kirjausvirhe] {:keys [sanktio-kirjausvirhe]}
            (is (= :sanktiotyyppi-ei-sallittu (:koodi sanktio-kirjausvirhe)))))
        (is (= ennen (lue-sanktion-tilanne tiedot sanktio-id))
          "Hylätty tallennus ei saa muuttaa riviä, summaa eikä päälistaa"))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-mhu26-a-sanktio-kayttaa-seuraavaa-kelvollista-automaattista-summaa
  (let [urakka-id (ffirst (q "SELECT id FROM urakka WHERE nimi = 'Sodankylän MHU 2026-2031'"))
        perustelu "HARJA-2611 seuraava kelvollinen automaattinen summa"
        tpi-id (ffirst (q (str "SELECT id FROM toimenpideinstanssi WHERE urakka = " urakka-id
                            " AND nimi = 'Sodankylän MHU 2026-2031 MHU ja HJU Hoidon johto'")))
        sanktiotyyppi-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 18"))
        sanktio {:suorasanktio true
                 :laji :A
                 :summa 777
                 :toimenpideinstanssi tpi-id
                 :perintapvm #inst "2026-10-02T21:00:00.000-00:00"
                 :tyyppi {:id sanktiotyyppi-id}
                 :soveltuvuuskonteksti :urakka}
        laatupoikkeama {:tekijanimi "Max Power"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "2.10.2026 22:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "1.10.2026 08:00:00")
                        :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "1.10.2026")
        hk-loppupvm (pvm/->pvm "30.9.2027")]
    (try
      (with-redefs [ls-sanktio-konfiguraatio/vaadi-sallittu-sanktiokonfiguraatiorivi
                    (fn [_ _]
                      {:profiilirivi {:summamaaritykset [{:maaritystapa :automaattinen
                                                          :summa-euroina nil}
                                                         {:maaritystapa :automaattinen
                                                          :summa-euroina -1M}
                                                         {:maaritystapa :automaattinen
                                                          :summa-euroina 6000M}]}})]
        (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                           +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm)
              tallennettu (first (q-map (str "SELECT maara FROM sanktio WHERE id = " sanktio-id)))]
          (is (= 6000M (:maara tallennettu)))))
      (with-redefs [ls-sanktio-konfiguraatio/vaadi-sallittu-sanktiokonfiguraatiorivi
                    (fn [_ _]
                      {:profiilirivi {:summamaaritykset [{:maaritystapa :automaattinen
                                                          :summa-euroina nil}
                                                         {:maaritystapa :automaattinen
                                                          :summa-euroina 0M}
                                                         {:maaritystapa :automaattinen
                                                          :summa-euroina -1M}]}})]
        (is (thrown-with-msg?
              IllegalArgumentException
              #"Sanktiolajin A profiilin automaattinen summamääritys puuttuu tai on epäkelpo\."
              (palvelukutsu-tallenna-suorasanktio
                +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm))))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))))

(deftest tallenna-suorasanktio-ei-kayta-enaa-legacy-validointia-profiilipohjaisessa-polussa
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        perustelu "ABC ei legacy-validointia suorasanktiossa"
        tpi-id-iin-talvihoito (ffirst (q "SELECT id FROM toimenpideinstanssi where nimi = 'Iin MHU 2021-2026 Talvihoito TP';"))
        sanktiotyyppi-id (ffirst (q (str "SELECT id FROM sanktiotyyppi where koodi = 13;")))
        sanktio {:suorasanktio true
                 :laji :A
                 :summa 777
                 :toimenpideinstanssi tpi-id-iin-talvihoito
                 :perintapvm #inst "2021-10-02T21:00:00.000-00:00"
                 :tyyppi {:id sanktiotyyppi-id
                          :nimi "Talvihoito, päätiet"
                          :toimenpidekoodi 618}}
        laatupoikkeama {:tekijanimi "Max Power"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "2.10.2021 22:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "1.10.2021 08:00:00")
                        :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "1.10.2021")
        hk-loppupvm (pvm/->pvm "31.12.2021")
        legacy-validointeja (atom 0)]
    (try
      (with-redefs [ls/vaadi-sanktiolaji-ja-sanktiotyyppi-yhteensopivat
                    (fn [& _]
                      (swap! legacy-validointeja inc))
                    ls-sanktio-konfiguraatio/vaadi-sallittu-sanktiokonfiguraatiorivi
                    (fn [_ _])]
        (palvelukutsu-tallenna-suorasanktio
          +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))
    (is (zero? @legacy-validointeja)
      "Suorasanktion profiilipohjainen write-path ei saa käyttää legacy-validointia")))

(deftest tallenna-laatupoikkeama-validoi-aktiivisen-sanktio-konfiguraation-laatupoikkeama-kontekstissa
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        perustelu "ABC laatupoikkeaman aktiivinen sanktio-konfiguraatio"
        tpi-id-iin-talvihoito (ffirst (q "SELECT id FROM toimenpideinstanssi where nimi = 'Iin MHU 2021-2026 Talvihoito TP';"))
        sanktiotyyppi-id (ffirst (q (str "SELECT id FROM sanktiotyyppi where koodi = 13;")))
        sanktio {:perintapvm #inst "2021-10-02T21:00:00.000-00:00"
                 :laji :A
                 :tyyppi {:id sanktiotyyppi-id
                          :nimi "Talvihoito, päätiet"
                          :toimenpidekoodi 618}
                 :summa 777
                 :suorasanktio false
                 :toimenpideinstanssi tpi-id-iin-talvihoito
                 :vakiofraasi nil}
        laatupoikkeama {:tekijanimi "Max Power"
                        :aika (pvm/->pvm-aika "1.10.2021 08:00:00")
                        :urakka urakka-id
                        :tekija :tilaaja
                        :kuvaus "Kuvaus"
                        :kohde "Kohde"
                        :paatos {:paatos :sanktio
                                 :kasittelytapa :kommentit
                                 :kasittelyaika (pvm/->pvm-aika "2.10.2021 22:00:00")
                                 :perustelu perustelu}
                        :sanktiot [sanktio]}
        validointikutsu (atom nil)]
    (try
      (with-redefs [ls-sanktio-konfiguraatio/vaadi-sallittu-sanktiokonfiguraatiorivi
                    (fn [_ params]
                      (reset! validointikutsu params))]
        (kutsu-http-palvelua :tallenna-laatupoikkeama +kayttaja-jvh+ laatupoikkeama))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))
    (is (= {:urakka-id urakka-id
            :hoitovuosi 1
            :soveltuvuuskonteksti :laatupoikkeama
            :laji :A
            :poistettu nil
            :sanktio-id nil
            :sanktiotyyppi-id sanktiotyyppi-id}
           @validointikutsu)
      "Laatupoikkeaman sanktion tallennuksen pitää validoida aktiivinen sanktio-konfiguraatio laatupoikkeama-kontekstissa")))

(deftest tallenna-laatupoikkeama-ei-kayta-enaa-legacy-validointia-profiilipohjaisessa-polussa
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        perustelu "ABC ei legacy-validointia laatupoikkeamassa"
        tpi-id-iin-talvihoito (ffirst (q "SELECT id FROM toimenpideinstanssi where nimi = 'Iin MHU 2021-2026 Talvihoito TP';"))
        sanktiotyyppi-id (ffirst (q (str "SELECT id FROM sanktiotyyppi where koodi = 13;")))
        sanktio {:perintapvm #inst "2021-10-02T21:00:00.000-00:00"
                 :laji :A
                 :tyyppi {:id sanktiotyyppi-id
                          :nimi "Talvihoito, päätiet"
                          :toimenpidekoodi 618}
                 :summa 777
                 :suorasanktio false
                 :toimenpideinstanssi tpi-id-iin-talvihoito
                 :vakiofraasi nil}
        laatupoikkeama {:tekijanimi "Max Power"
                        :aika (pvm/->pvm-aika "1.10.2021 08:00:00")
                        :urakka urakka-id
                        :tekija :tilaaja
                        :kuvaus "Kuvaus"
                        :kohde "Kohde"
                        :paatos {:paatos :sanktio
                                 :kasittelytapa :kommentit
                                 :kasittelyaika (pvm/->pvm-aika "2.10.2021 22:00:00")
                                 :perustelu perustelu}
                        :sanktiot [sanktio]}
        legacy-validointeja (atom 0)]
    (try
      (with-redefs [ls/vaadi-sanktiolaji-ja-sanktiotyyppi-yhteensopivat
                    (fn [& _]
                      (swap! legacy-validointeja inc))
                    ls-sanktio-konfiguraatio/vaadi-sallittu-sanktiokonfiguraatiorivi
                    (fn [_ _])]
        (kutsu-http-palvelua :tallenna-laatupoikkeama +kayttaja-jvh+ laatupoikkeama))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))
    (is (zero? @legacy-validointeja)
      "Laatupoikkeaman profiilipohjainen write-path ei saa käyttää legacy-validointia")))

(deftest tallenna-suorasanktio-ei-validoi-yllapidon-bonusta-aktiivista-sanktio-konfiguraatiota-vasten
  (let [urakka-id (hae-urakan-id-nimella "Muhoksen päällystysurakka")
        perustelu "ABC yllapidon bonus ilman write-path-validointia"
        perintapvm (pvm/->pvm-aika "3.1.2017 22:00:00")
        bonus {:suorasanktio true
               :laji :yllapidon_bonus
               :tyyppi {:id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 4;"))}
               :summa -4321
               :toimenpideinstanssi (hae-muhoksen-paallystysurakan-tpi-id)
               :perintapvm perintapvm
               :vakiofraasi :laadunvalvontaan-liittyvien-mittausten-ym-toimien-laiminlyonnit}
        laatupoikkeama {:tekijanimi "Järjestelmä Vastaava"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "2.1.2017 22:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "1.1.2017 08:00:00")
                        :urakka urakka-id
                        :yllapitokohde (hae-muhoksen-paallystysurakan-testikohteen-id)}
        hk-alkupvm (pvm/->pvm "1.1.2017")
        hk-loppupvm (pvm/->pvm "31.12.2017")
        validointeja (atom 0)]
    (try
      (with-redefs [ls-sanktio-konfiguraatio/vaadi-sallittu-sanktiokonfiguraatiorivi
                    (fn [_ _]
                      (swap! validointeja inc))]
        (palvelukutsu-tallenna-suorasanktio
          +kayttaja-jvh+ bonus laatupoikkeama hk-alkupvm hk-loppupvm))
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))
    (is (zero? @validointeja)
      "Ylläpidon bonus jätetään ensimmäisellä kierroksella write-path-validoinnin ulkopuolelle")))


(deftest tallenna-suorasanktio-vaatii-olemassaolevan-ja-sallitun-tyypin
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        tpi-id (ffirst (q "SELECT id FROM toimenpideinstanssi where nimi = 'Iin MHU 2021-2026 Talvihoito TP';"))
        sallittu-tyyppi-id (ffirst (q "SELECT id FROM sanktiotyyppi where koodi = 13;"))
        perustelu "ABC suorasanktion tyyppi on pakollinen"
        laatupoikkeama {:tekijanimi "Max Power"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "2.10.2021 22:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "1.10.2021 08:00:00")
                        :urakka urakka-id}
        sanktio {:suorasanktio true
                 :laji :A
                 :summa 777
                 :toimenpideinstanssi tpi-id
                 :perintapvm #inst "2021-10-02T21:00:00.000-00:00"}
        hk-alkupvm (pvm/->pvm "1.10.2021")
        hk-loppupvm (pvm/->pvm "31.12.2021")]
    (testing "tyyppi puuttuu"
      (is (thrown-with-msg? IllegalArgumentException
            #"Sanktion tyyppi on pakollinen"
            (palvelukutsu-tallenna-suorasanktio
              +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm))))
    (testing "tyyppi-ID ei ole olemassa"
      (try+
        (palvelukutsu-tallenna-suorasanktio
          +kayttaja-jvh+
          (assoc sanktio :tyyppi {:id -1})
          laatupoikkeama hk-alkupvm hk-loppupvm)
        (is false "Olematon sanktiotyyppi-ID pitäisi hylätä")
        (catch [:type :sanktio-kirjausvirhe] {:keys [virheet]}
          (is (= :sanktiotyyppi-ei-sallittu (:koodi (first virheet)))))))
    (testing "sallittu tyyppi tallentuu onnistuneesti"
      (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                         +kayttaja-jvh+
                         (assoc sanktio :tyyppi {:id sallittu-tyyppi-id})
                         laatupoikkeama hk-alkupvm hk-loppupvm)]
        (is (number? sanktio-id)))
      (testidatan-kaytto/poista-sanktio-perustelulla perustelu))))

(deftest tallenna-suorasanktio-hylkaa-profiilin-vastaisen-yhdistelman-domain-virheena
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        perustelu "ABC profiilin vastainen suorasanktio"
        tpi-id-iin-talvihoito (ffirst (q "SELECT id FROM toimenpideinstanssi where nimi = 'Iin MHU 2021-2026 Talvihoito TP';"))
        profiilin-vastainen-tyyppi-id (ffirst (q (str "SELECT id FROM sanktiotyyppi where koodi = 10;")))
        sanktio {:suorasanktio true
                 :laji :A
                 :summa 777
                 :toimenpideinstanssi tpi-id-iin-talvihoito
                 :perintapvm #inst "2021-10-02T21:00:00.000-00:00"
                 :tyyppi {:id profiilin-vastainen-tyyppi-id
                          :nimi "Hallinnolliset laiminlyönnit"
                          :toimenpidekoodi nil}}
        laatupoikkeama {:tekijanimi "Max Power"
                        :paatos {:paatos "sanktio"
                                 :kasittelyaika (pvm/->pvm-aika "2.10.2021 22:00:00")
                                 :kasittelytapa :kommentit
                                 :perustelu perustelu}
                        :aika (pvm/->pvm-aika "1.10.2021 08:00:00")
                        :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "1.10.2021")
        hk-loppupvm (pvm/->pvm "31.12.2021")]
    (try+
      (palvelukutsu-tallenna-suorasanktio +kayttaja-jvh+ sanktio laatupoikkeama hk-alkupvm hk-loppupvm)
      (is false "Suorasanktion tallennuksen pitäisi hylätä profiilin vastainen yhdistelmä")
      (catch [:type :sanktio-kirjausvirhe] {:keys [virheet sanktio-kirjausvirhe]}
        (is (= :sanktiotyyppi-ei-sallittu (:koodi (first virheet))))
        (is (= :sanktiotyyppi-ei-sallittu (:koodi sanktio-kirjausvirhe)))
        (is (= (str "Sanktiolaji: A ei mahdollinen sanktiotyypille id: " profiilin-vastainen-tyyppi-id)
               (:viesti (first virheet)))))
      (catch SecurityException virhe
        (is false (str "Väärä virhetyyppi vuoti ulos legacy-validoinnista: " (.getMessage virhe)))))
    (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))

(deftest tavoitehintaan-vaikuttavan-arvonvahennyksen-poisto-estyy-paatosvuonna
  (let [db (:db jarjestelma)
        urakka-id (hae-urakan-id-nimella "POP MHU Suomussalmi 2024-2029")
        kayttaja-id (:id +kayttaja-jvh+)
        toimenpideinstanssi-id (ffirst (q (str "SELECT id FROM toimenpideinstanssi WHERE urakka = " urakka-id " ORDER BY id LIMIT 1")))
        sanktiotyyppi-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 0 LIMIT 1"))
        _ (paatos-kyselyt/tee-tavoitehinnan-muutospaatos
            db {:urakkaid urakka-id
                :hoitokauden_alkuvuosi 2026
                :tavoitehinta 1
                :kattohinta 1
                :muokkaa_kattohinta false
                :luoja kayttaja-id}
            kayttaja-id)
        lukitustiedot (kutsu-palvelua (:http-palvelin jarjestelma)
                        :hae-sanktioiden-lukitustiedot +kayttaja-jvh+ {:urakka-id urakka-id})
        _ (lisaa-suorasanktio-urakalle
                987654321 "arvonvahennyssanktio" "2026-11-12"
                urakka-id toimenpideinstanssi-id sanktiotyyppi-id nil nil)
        sanktio-id (ffirst (q "SELECT id FROM sanktio "
                              "WHERE sakkoryhma = 'arvonvahennyssanktio' "
                              "AND maara = 987654321 "
                              "AND perintapvm::date = '2026-11-12' "
                              "ORDER BY id DESC LIMIT 1"))
        perintapvm (pvm/->pvm "12.11.2026")]
    (is (vector? lukitustiedot))
    (is (true? (:arvonvahennys-lukittu?
                 (some #(when (= 2026 (:vuosi %)) %) lukitustiedot))))
    (is (thrown? ExceptionInfo
          (ls/tallenna-laatupoikkeaman-sanktio
            db +kayttaja-jvh+
            {:laji :arvonvahennyssanktio :perintapvm perintapvm :summa 1}
            nil urakka-id perintapvm {:paivamaara perintapvm :soveltuvuuskonteksti :urakka})))
    (is (thrown? ExceptionInfo
          (ls/tallenna-laatupoikkeaman-sanktio
            db +kayttaja-jvh+
            {:id sanktio-id :laji :arvonvahennyssanktio :perintapvm perintapvm :summa 1}
            nil urakka-id perintapvm {:paivamaara perintapvm :soveltuvuuskonteksti :urakka})))
    (is (thrown? ExceptionInfo
          (palvelukutsu-poista-sanktio +kayttaja-jvh+ sanktio-id urakka-id)))
    (is (= 1 (ffirst (q (str "SELECT COUNT(*) FROM sanktio WHERE id = " sanktio-id " AND poistettu IS NOT TRUE")))))))

(deftest tallenna-sanktio-ja-bonus-estyy-lukitussa-hoitovuodessa
  (let [db (:db jarjestelma)
        urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        paivamaara (pvm/->pvm "15.10.2024")
        tarkistetut (atom [])]
    (with-redefs [sanktio-domain/arvonvahennykset-vaikuttaa-tavoitehintaan? (fn [& _] false)
                  valikatselmus-lukitus/ominaisuuden-muokkaus-sallittu?
                  (fn [_ tarkistettava-urakka hoitovuosi ominaisuus]
                    (swap! tarkistetut conj [tarkistettava-urakka hoitovuosi ominaisuus])
                    false)]
      (doseq [laji [:A :yllapidon_sakko :yllapidon_bonus]]
        (is (thrown? ExceptionInfo
              (ls/tallenna-laatupoikkeaman-sanktio
                db +kayttaja-jvh+
                {:laji laji :perintapvm paivamaara :summa 1}
                nil urakka-id paivamaara {:paivamaara paivamaara :soveltuvuuskonteksti :urakka})))))
    (is (= [[urakka-id 2024 :sanktio]
            [urakka-id 2024 :sanktio]
            [urakka-id 2024 :sanktio]]
          @tarkistetut))))

(deftest sanktion-tallennuspalvelut-estavat-lukitun-hoitovuoden
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        paivamaara (pvm/->pvm-aika "15.10.2024 08:00:00")
        hoitovuoden-alku (pvm/->pvm "01.10.2024")
        hoitovuoden-loppu (pvm/->pvm "30.09.2025")
        tarkistetut (atom [])
        sanktio {:laji :A :perintapvm paivamaara :summa 1 :suorasanktio true}
        laatupoikkeama {:tekijanimi "Lukitustesti"
                        :aika paivamaara
                        :urakka urakka-id
                        :tekija :tilaaja
                        :kuvaus "Lukitustesti"
                        :kohde "Lukitustesti"
                        :paatos {:paatos :sanktio
                                 :kasittelytapa :kommentit
                                 :kasittelyaika paivamaara
                                 :perustelu "Lukitustesti"}
                        :sanktiot [(assoc sanktio :suorasanktio false)]}]
    (with-redefs [valikatselmus-lukitus/ominaisuuden-muokkaus-sallittu?
                  (fn [_ tarkistettava-urakka hoitovuosi ominaisuus]
                    (swap! tarkistetut conj [tarkistettava-urakka hoitovuosi ominaisuus])
                    false)]
      (is (thrown? ExceptionInfo
            (palvelukutsu-tallenna-suorasanktio
              +kayttaja-jvh+ sanktio laatupoikkeama hoitovuoden-alku hoitovuoden-loppu)))
      (is (thrown? ExceptionInfo
            (kutsu-http-palvelua :tallenna-laatupoikkeama +kayttaja-jvh+ laatupoikkeama))))
    (is (= [[urakka-id 2024 :sanktio]
            [urakka-id 2024 :sanktio]]
          @tarkistetut))))

(deftest poista-sanktio-ja-bonus-estyy-lukitussa-hoitovuodessa
  (let [db (:db jarjestelma)
        urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        paivamaara (pvm/->pvm "15.10.2024")
        tarkistetut (atom [])]
    (with-redefs [sanktio-domain/arvonvahennykset-vaikuttaa-tavoitehintaan? (fn [& _] false)
                  sanktiot-q/hae-suorasanktion-tiedot
                  (fn [& _] [{:id 2147483647 :perintapvm paivamaara}])
                  valikatselmus-lukitus/ominaisuuden-muokkaus-sallittu?
                  (fn [_ tarkistettava-urakka hoitovuosi ominaisuus]
                    (swap! tarkistetut conj [tarkistettava-urakka hoitovuosi ominaisuus])
                    false)]
      (doseq [laji [:A :yllapidon_bonus]]
        (with-redefs [sanktiot-q/hae-suorasanktion-tiedot
                      (fn [& _] [{:id 2147483647 :laji laji :perintapvm paivamaara}])]
          (is (thrown? ExceptionInfo
                (ls/poista-sanktio db +kayttaja-jvh+
                  {:id 2147483647 :urakka-id urakka-id}))))))
    (is (= [[urakka-id 2024 :sanktio]
            [urakka-id 2024 :sanktio]]
          @tarkistetut))))

(deftest laskettava-sanktio-noudattaa-lukitusta-ja-ohitus-sailyttaa-laskennan
  (let [testitiedot (mhu26-laskettavan-sanktion-testitiedot
                      {:laji :tyon_tekematta_jattaminen
                       :sanktiotyyppi-koodi 22
                       :perustelu "Lukittu laskettava sanktio"})
        {:keys [urakka-id laatupoikkeama hk-alkupvm hk-loppupvm]} testitiedot
        db (:db jarjestelma)
        tarkistetut (atom [])
        sanktio (assoc (:sanktio testitiedot) :laskettava-syote 12.5 :summa 1 :normaalimaara 1)]
    (try
      (with-redefs [valikatselmus-lukitus/ominaisuuden-muokkaus-sallittu?
                    (fn [_ tarkistettava-urakka hoitovuosi ominaisuus]
                      (swap! tarkistetut conj [tarkistettava-urakka hoitovuosi ominaisuus])
                      false)]
        (is (thrown? ExceptionInfo
              (ls/tallenna-suorasanktio db +kayttaja-jvh+ sanktio laatupoikkeama urakka-id
                [hk-alkupvm hk-loppupvm]))
            "Laskettavan sanktion tallennus estyy lukituksessa")
        (let [sanktio-id (ls/tallenna-suorasanktio db +kayttaja-jvh+ sanktio laatupoikkeama urakka-id
                            [hk-alkupvm hk-loppupvm true])]
          (is (= 2500M (:maara (lue-laskettu-sanktio sanktio-id)))
            "Lukituksen ohitus ei ohita laskentaa")))
      (is (= [[urakka-id 2026 :sanktio]] @tarkistetut)
        "Ohitus ei kutsu lukituksen tarkistusta uudelleen")
      (finally
        (testidatan-kaytto/poista-sanktio-perustelulla "Lukittu laskettava sanktio")))))

(deftest tallenna-laatupoikkeama-hylkaa-profiilin-vastaisen-yhdistelman-domain-virheena
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        perustelu "ABC profiilin vastainen laatupoikkeama"
        tpi-id-iin-talvihoito (ffirst (q "SELECT id FROM toimenpideinstanssi where nimi = 'Iin MHU 2021-2026 Talvihoito TP';"))
        profiilin-vastainen-tyyppi-id (ffirst (q (str "SELECT id FROM sanktiotyyppi where koodi = 10;")))
        sanktio {:perintapvm #inst "2021-10-02T21:00:00.000-00:00"
                 :laji :A
                 :tyyppi {:id profiilin-vastainen-tyyppi-id
                          :nimi "Hallinnolliset laiminlyönnit"
                          :toimenpidekoodi nil}
                 :summa 777
                 :suorasanktio false
                 :toimenpideinstanssi tpi-id-iin-talvihoito
                 :vakiofraasi nil}
        laatupoikkeama {:tekijanimi "Max Power"
                        :aika (pvm/->pvm-aika "1.10.2021 08:00:00")
                        :urakka urakka-id
                        :tekija :tilaaja
                        :kuvaus "Kuvaus"
                        :kohde "Kohde"
                        :paatos {:paatos :sanktio
                                 :kasittelytapa :kommentit
                                 :kasittelyaika (pvm/->pvm-aika "2.10.2021 22:00:00")
                                 :perustelu perustelu}
                        :sanktiot [sanktio]}]
    (try+
      (kutsu-http-palvelua :tallenna-laatupoikkeama +kayttaja-jvh+ laatupoikkeama)
      (is false "Laatupoikkeaman tallennuksen pitäisi hylätä profiilin vastainen yhdistelmä")
      (catch [:type :sanktio-kirjausvirhe] {:keys [virheet sanktio-kirjausvirhe]}
        (is (= :sanktiotyyppi-ei-sallittu (:koodi (first virheet))))
        (is (= :sanktiotyyppi-ei-sallittu (:koodi sanktio-kirjausvirhe)))
        (is (= (str "Sanktiolaji: A ei mahdollinen sanktiotyypille id: " profiilin-vastainen-tyyppi-id)
               (:viesti (first virheet)))))
      (catch SecurityException virhe
        (is false (str "Väärä virhetyyppi vuoti ulos legacy-validoinnista: " (.getMessage virhe)))))
    (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))

(deftest vaadi-sallittu-sanktiokonfiguraatiorivi-heittaa-paikallisen-domain-virheen
  (try+
    (with-redefs [ls-sanktio-konfiguraatio/hae-sanktio-profiilin-rivit-kontekstissa
                  (fn [_ _]
                    {:rivit []})]
      (ls-sanktio-konfiguraatio/vaadi-sallittu-sanktiokonfiguraatiorivi
        nil
        {:urakka-id 36
         :hoitovuosi 1
         :soveltuvuuskonteksti :urakka
         :laji :A
         :sanktiotyyppi-id 16})
      (is false "Validaattorin pitäisi heittää domain-virhe, jos laji puuttuu profiilista"))
    (catch [:type :sanktio-kirjausvirhe] {:keys [virheet sanktio-kirjausvirhe]}
      (is (= :sanktiolaji-ei-sallittu (:koodi (first virheet)))
        "Virheen pitää käyttää paikallista domain-koodia, jotta UI voi näyttää ymmärrettävän viestin")
      (is (= :sanktiolaji-ei-sallittu (:koodi sanktio-kirjausvirhe))
        "Lisätiedoissa pitää säilyttää sama domain-koodi myöhempää käyttöä varten")
      (is (= "Sanktiolaji A ei ole sallittu urakan sanktio-konfiguraatiossa."
             (:viesti (first virheet)))
        "Virheen pitää sisältää käyttäjälle näytettävä viesti"))))

(deftest tallenna-suorasanktio-ei-salli-vaaran-urakkatyypin-sanktiolajia
  (let [perustelu "ABC gorilla gävelee"
        perintapvm (pvm/->pvm-aika "3.1.2017 22:00:00")
        sanktiorunko {:suorasanktio true
                      :perintapvm perintapvm}
        hoidon-sakko (merge sanktiorunko {:laji :yllapidon_sakko :summa 1665.9 :tyyppi
                                          {:id (ffirst (q (str "SELECT id FROM sanktiotyyppi where koodi = 13;"))),
                                           :nimi "Talvihoito, päätiet"}})
        paallystys-sakko (merge sanktiorunko {:laji :A :summa 1234 :tyyppi {:id 4 :nimi "Ylläpidon sakko"}})
        laatupoikkeama-hoito {:tekijanimi "Järjestelmä Vastaava"
                              :paatos {:paatos "sanktio", :kasittelyaika (pvm/->pvm-aika "2.1.2017 22:00:00"), :kasittelytapa :kommentit, :perustelu perustelu}
                              :aika (pvm/->pvm-aika "1.1.2017 08:00:00"), :urakka (hae-oulun-alueurakan-2014-2019-id)}
        laatupoikkeama-paallystys {:tekijanimi "Järjestelmä Vastaava"
                                   :paatos {:paatos "sanktio", :kasittelyaika (pvm/->pvm-aika "2.1.2017 22:00:00"), :kasittelytapa :kommentit, :perustelu perustelu}
                                   :aika (pvm/->pvm-aika "1.1.2017 08:00:00"), :urakka (hae-urakan-id-nimella "Muhoksen päällystysurakka"),
                                   :yllapitokohde (hae-muhoksen-paallystysurakan-testikohteen-id)}
        hk-alkupvm (pvm/->pvm "1.1.2017")
        hk-loppupvm (pvm/->pvm "31.12.2017")]

    (testing "tallenna-suorasanktio-ei-salli-vaaran-urakkatyypin-sanktiolajia"
      (is (thrown? Exception (palvelukutsu-tallenna-suorasanktio
                               +kayttaja-jvh+ hoidon-sakko laatupoikkeama-hoito hk-alkupvm hk-loppupvm)))

      (is (thrown? Exception (palvelukutsu-tallenna-suorasanktio
                               +kayttaja-jvh+ paallystys-sakko laatupoikkeama-paallystys hk-alkupvm hk-loppupvm))))

    ;; Siivoa roskat
    (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))

(deftest paivita-eri-urakan-suorasanktiota
  (let [perustelu "ABC möhöfantti kävelee"
        perintapvm (pvm/->pvm-aika "3.1.2017 22:00:00")
        sanktiorunko {:suorasanktio true
                      :perintapvm perintapvm
                      :id 1} ;sanktio 1 kuuluu urakkaan 4
        paallystys-sakko (merge sanktiorunko {:laji :A :summa 1234 :tyyppi {:id 4 :nimi "Ylläpidon sakko"}})
        laatupoikkeama-paallystys {:tekijanimi "Järjestelmä Vastaava"
                                   :paatos {:paatos "sanktio", :kasittelyaika (pvm/->pvm-aika "2.1.2017 22:00:00"), :kasittelytapa :kommentit, :perustelu perustelu}
                                   :aika (pvm/->pvm-aika "1.1.2017 08:00:00"), :urakka (hae-urakan-id-nimella "Muhoksen päällystysurakka"),
                                   :yllapitokohde (hae-muhoksen-paallystysurakan-testikohteen-id)}
        hk-alkupvm (pvm/->pvm "1.1.2017")
        hk-loppupvm (pvm/->pvm "31.12.2017")]

    (testing "paivita-eri-urakan-suorasanktiota"
      (is (thrown? Exception (palvelukutsu-tallenna-suorasanktio
                               +kayttaja-jvh+ paallystys-sakko laatupoikkeama-paallystys hk-alkupvm hk-loppupvm))))

    ;; Siivoa roskat
    (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))

(deftest suorasanktion-poistaminen-vs-laatupoikkeamaan-liitetyn-sanktion-poistaminen
  (let [urakka-id (hae-oulun-alueurakan-2014-2019-id)
        perustelu "ABC lehmä lepäilee"
        lp-aika (pvm/->pvm-aika "1.1.2017 08:00:00")
        lp-aika2 (pvm/->pvm-aika "1.1.2017 09:00:00")
        perintapvm (pvm/->pvm "3.1.2017")
        sanktiorunko {:toimenpideinstanssi (hae-oulun-alueurakan-talvihoito-tpi-id)
                      :perintapvm perintapvm}
        hoidon-sakko-suorasanktio (merge sanktiorunko {:suorasanktio true :laji :A :summa 637.27
                                                       :tyyppi {:id (ffirst (q (str "SELECT id FROM sanktiotyyppi where koodi = 13;")))
                                                                :nimi "Talvihoito, päätiet"}})
        hoidon-sakko-laatupoikkeamaan-liittyva (merge sanktiorunko {:suorasanktio false :laji :A :summa 200.27
                                                                    :tyyppi {:id (ffirst (q (str "SELECT id FROM sanktiotyyppi where koodi = 13;")))
                                                                             :nimi "Talvihoito, päätiet"}})
        laatupoikkeama-ss {:tekijanimi "Järjestelmä Vastaava" :kuvaus "Suorasanktion laatupoikkeama joka pitää poistua kun suorasanktio poistetaan"
                           :paatos {:paatos "sanktio", :kasittelyaika (pvm/->pvm-aika "2.1.2017 22:00:00"), :kasittelytapa :kommentit, :perustelu perustelu}
                           :aika lp-aika, :urakka (hae-oulun-alueurakan-2014-2019-id)}
        laatupoikkeama-lp {:tekijanimi "Järjestelmä Vastaava" :kuvaus "Laatupoikkeaman laatupoikkeama joka ei saa poistua."
                           :paatos {:paatos "sanktio", :kasittelyaika (pvm/->pvm-aika "3.1.2017 12:00:00"), :kasittelytapa :kommentit, :perustelu perustelu}
                           :aika lp-aika2, :urakka (hae-oulun-alueurakan-2014-2019-id)}
        hk-alkupvm (pvm/->pvm "1.10.2016")
        hk-loppupvm (pvm/->pvm "30.09.2017")
        lisatyn-sanktion-id (palvelukutsu-tallenna-suorasanktio
                              +kayttaja-jvh+ hoidon-sakko-suorasanktio laatupoikkeama-ss hk-alkupvm hk-loppupvm)
        sanktiot-suorasanktion-jalkeen (kutsu-palvelua (:http-palvelin jarjestelma)
                                         :hae-urakan-sanktiot-ja-bonukset +kayttaja-jvh+ {:urakka-id urakka-id
                                                                                          :alku hk-alkupvm
                                                                                          :loppu hk-loppupvm})
        lp-sanktio-id (palvelukutsu-tallenna-suorasanktio
                        +kayttaja-jvh+ hoidon-sakko-laatupoikkeamaan-liittyva laatupoikkeama-lp hk-alkupvm hk-loppupvm)
        sanktiot-lp-liittyvan-sanktion-jalkeen (kutsu-palvelua (:http-palvelin jarjestelma)
                                                 :hae-urakan-sanktiot-ja-bonukset +kayttaja-jvh+ {:urakka-id urakka-id
                                                                                                  :alku hk-alkupvm
                                                                                                  :loppu hk-loppupvm})
        lisatty-hoidon-sakko (first (filter #(= -637.27 (:summa %)) sanktiot-suorasanktion-jalkeen))
        lisatyn-laatupoikkeaman-id (:id (:laatupoikkeama lisatty-hoidon-sakko))
        lisatty-hoidon-sakko-lp (first (filter #(= -200.27 (:summa %)) sanktiot-lp-liittyvan-sanktion-jalkeen))
        lisatyn-sanktion-id-lp (:id lisatty-hoidon-sakko-lp)
        lisatyn-laatupoikkeaman-id-lp (:id (:laatupoikkeama lisatty-hoidon-sakko-lp))]
    (let [poistettu-sanktio-id (palvelukutsu-tallenna-suorasanktio
                                 +kayttaja-jvh+
                                 (merge hoidon-sakko-suorasanktio {:id lisatyn-sanktion-id
                                                                   :poistettu true})
                                 (merge laatupoikkeama-ss {:id lisatyn-laatupoikkeaman-id}) hk-alkupvm hk-loppupvm)
          sanktiot-suorasanktion-poistamisen-jalkeen (kutsu-palvelua (:http-palvelin jarjestelma)
                                                       :hae-urakan-sanktiot-ja-bonukset +kayttaja-jvh+ {:urakka-id urakka-id
                                                                                                        :alku hk-alkupvm
                                                                                                        :loppu hk-loppupvm})
          poistetun-suorasanktion-id (palvelukutsu-tallenna-suorasanktio
                                       +kayttaja-jvh+
                                       (merge hoidon-sakko-laatupoikkeamaan-liittyva {:id lisatyn-sanktion-id-lp
                                                                                      :poistettu true})
                                       (merge laatupoikkeama-lp {:id lisatyn-laatupoikkeaman-id-lp}) hk-alkupvm hk-loppupvm)
          sanktiot-lp-sanktion-poistamisen-jalkeen (kutsu-palvelua (:http-palvelin jarjestelma)
                                                     :hae-urakan-sanktiot-ja-bonukset +kayttaja-jvh+ {:urakka-id urakka-id
                                                                                                      :alku hk-alkupvm
                                                                                                      :loppu hk-loppupvm})
          poistettu-suorasanktio-kannassa (q-sanktio-leftjoin-laatupoikkeama lisatyn-sanktion-id)
          poistettu-lp-sanktio-kannassa (q-sanktio-leftjoin-laatupoikkeama lisatyn-sanktion-id-lp)
          poistettu-hoidon-sakko (first (filter #(= -637.27 (:summa %)) sanktiot-suorasanktion-poistamisen-jalkeen))]
      (testing "poista-sanktio-hoitourakassa"
        (is (and (number? (:id lisatty-hoidon-sakko)) (number? (:id poistettu-suorasanktio-kannassa))) "Tallennus palauttaa uuden id:n")
        (is (= :A (:laji lisatty-hoidon-sakko) (keyword (:laji poistettu-suorasanktio-kannassa))) "Hoitourakan bonuksen oikea sanktiolaji")
        (is (not= true (:poistettu lisatty-hoidon-sakko)) "Sakkoa ei poistettu")
        (is (nil? poistettu-hoidon-sakko) "Sakko poistettu")
        (is (and (= true (:poistettu poistettu-suorasanktio-kannassa))
              (= true (:lp_poistettu poistettu-suorasanktio-kannassa))))
        (is (= lp-aika (get-in lisatty-hoidon-sakko [:laatupoikkeama :aika]) (:lp_aika poistettu-suorasanktio-kannassa)))
        (is (= "Talvihoito, päätiet" (:nimi (:tyyppi lisatty-hoidon-sakko))) "Hoitourakan sakon oikea sanktiotyyppi")
        (is (=marginaalissa? -637.27 (:summa lisatty-hoidon-sakko) (:summa poistettu-suorasanktio-kannassa)) "Hoitourakan sakon oikea summa")
        (is (= (hae-oulun-alueurakan-2014-2019-id) (get-in lisatty-hoidon-sakko [:laatupoikkeama :urakka])) "Hoitourakan sanktiorunko-hoito oikea summa")
        (is (= perustelu (get-in lisatty-hoidon-sakko [:laatupoikkeama :paatos :perustelu])) "Hoitourakan sanktiorunko-hoito oikea summa"))

      (testing "laatupoikkeamaan-liitetyn-sanktion-poistaminen-ei-poista-laatupoikkeamaa"
        (is (and (= true (:poistettu poistettu-lp-sanktio-kannassa))
              (= false (:lp_poistettu poistettu-lp-sanktio-kannassa))))))

    ;; Siivoa roskat
    (testidatan-kaytto/poista-sanktio-perustelulla perustelu)))


(deftest hae-laatupoikkeaman-tiedot
  (let [urakka-id (hae-urakan-id-nimella "Oulun alueurakka 2005-2012")
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-laatupoikkeaman-tiedot +kayttaja-jvh+ {:urakka-id urakka-id
                                                              :laatupoikkeama-id 3})]
    (is (not (empty? vastaus)))
    (is (string? (:kuvaus vastaus)))
    (is (>= (count (:kuvaus vastaus)) 10))))

(deftest hae-urakan-laatupoikkeamat
  (let [urakka-id (hae-urakan-id-nimella "Oulun alueurakka 2005-2012")
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakan-laatupoikkeamat +kayttaja-jvh+
                  {:listaus :kaikki
                   :urakka-id urakka-id
                   :alku (pvm/luo-pvm (+ 1900 100) 9 1)
                   :loppu (pvm/luo-pvm (+ 1900 110) 8 30)})]
    (is (not (empty? vastaus)))
    (is (>= (count vastaus) 1))))

(deftest hae-urakan-sanktiot
  (let [urakka-id (hae-oulun-alueurakan-2014-2019-id)
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakan-sanktiot-ja-bonukset +kayttaja-jvh+ {:urakka-id urakka-id
                                                                   :alku (pvm/luo-pvm 2015 10 1)
                                                                   :loppu (pvm/luo-pvm 2016 10 30)
                                                                   :hae-bonukset? false})]
    (is (not (empty? vastaus)))
    (is (>= (count vastaus) 8))))

(def maarapaivan-ylitys-sanktiotyyppi (first (q-map "SELECT id, toimenpidekoodi, nimi, koodi FROM sanktiotyyppi WHERE nimi = 'Määräpäivän ylitys'")))

(def odotettu-urakan-jalkeinen-sanktio
  [{:yllapitokohde {:tr {:loppuetaisyys nil, :loppuosa nil, :numero nil, :alkuetaisyys nil, :alkuosa nil}, :numero nil, :id nil, :nimi nil :yhaid nil}
    :suorasanktio false, :laji :C, :omailmoitettu false, :laskutusrajan-ylitys nil :maarattypvm #inst"2019-10-10T21:00:00.000-00:00" :maaraystapa nil :indeksikorjaus nil
    :tehtava {:id nil :nimi nil}
    :tehtavaryhma {:id nil :nimi nil}
    :laatupoikkeama {:sijainti {:type :point, :coordinates [418237.0 7207744.0]},
                     :kuvaus "Sanktion sisältävä laatupoikkeama 5b", :aika #inst "2019-10-10T21:06:06.370-00:00",
                     :tr {:alkuetaisyys 5, :loppuetaisyys 4, :numero 1, :loppuosa 3, :alkuosa 2}
                     :selvityspyydetty false, :urakka 4, :tekija "tilaaja", :kohde "Testikohde", :id 18, :tarkastuspiste 123, :tekijanimi " ", :selvitysannettu false,
                     :paatos {:paatos "hylatty", :perustelu "Ei tässä ole mitään järkeä", :kasittelyaika #inst "2019-10-10T21:06:06.370-00:00", :kasittelytapa :puhelin, :muukasittelytapa ""}}

    :summa -777.0, :normaalimaara nil, :indeksi "MAKU 2005", :toimenpideinstanssi 6, :kasittelytapa nil, :kasittelyaika (konv/java-date #inst "2019-10-10T21:06:06.370-00:00") :id 9,
    :perintapvm #inst "2019-10-11T21:00:00.000-00:00",
    :tyyppi maarapaivan-ylitys-sanktiotyyppi, :vakiofraasi nil}])


(deftest hae-urakan-jalkeiset-sanktiot
  (let [urakka-id (hae-oulun-alueurakan-2014-2019-id)
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakan-sanktiot-ja-bonukset +kayttaja-jvh+ {:urakka-id urakka-id
                                                                   :alku (pvm/luo-pvm 2018 10 1)
                                                                   :loppu (pvm/luo-pvm 2019 10 30)
                                                                   :vain-yllapitokohteettomat? nil})]
    (is (= vastaus odotettu-urakan-jalkeinen-sanktio))))

;;  Tämä testi varmistaa, että hoidon alueurakoissa (urakan tyyppi = 'hoito'), jotka ovat alkaneet 2018 tai aiemmin, sanktioiden indeksilaskenta menee oikein sanktiopalvelussa ja laskutusyhteenvedossa.
;;  Sanktioraportti EI näytä indeksikorotuksia (speksin mukaan indeksit on piilotettu raportilta), joten
;;  raportilta tarkistetaan vain indeksitön sanktioiden summa Yhteenveto-osiosta.
(deftest urakka-alkaen-2018-tai-ennen-indeksikorotus-perintapvm-pisteluvun-mukaan
  (let [urakka-id (hae-oulun-alueurakan-2014-2019-id)
        alkupvm (pvm/luo-pvm 2016 9 1)
        loppupvm (pvm/luo-pvm 2017 8 30)
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakan-sanktiot-ja-bonukset +kayttaja-jvh+ {:urakka-id urakka-id
                                                                   :alku alkupvm
                                                                   :loppu loppupvm
                                                                   :vain-yllapitokohteettomat? nil})
        sanktio-100e (first (filter #(= -100.0 (:summa %)) vastaus))
        summat-yhteensa-hae-sanktiot-palvelusta (- (reduce + 0 (remove nil? (map :summa vastaus))))

        sanktioraportti (kutsu-palvelua (:http-palvelin jarjestelma)
                          :suorita-raportti
                          +kayttaja-jvh+
                          {:nimi :sanktioraportti
                           :konteksti "urakka"
                           :urakka-id urakka-id
                           :parametrit {:urakkatyyppi :hoito
                                        :alkupvm alkupvm
                                        :loppupvm loppupvm}})
        sanktioraportti-sakot-yhteensa (raportti-apurit/hae-yhteenveto-arvo sanktioraportti "Sanktiot yhteensä")
        laskutusyhteenvedosta-samat-sanktiot (map
                                               #(select-keys % [:sakot_laskutetaan
                                                                :sakot_laskutetaan_ind_korotus
                                                                :sakot_laskutetaan_ind_korotettuna])
                                               (lyv-yhteiset/hae-laskutusyhteenvedon-tiedot
                                                 (:db jarjestelma)
                                                 +kayttaja-jvh+
                                                 {:urakka-id urakka-id
                                                  :alkupvm alkupvm
                                                  :loppupvm loppupvm}))
        sakkojen-indeksikorotukset-yhteensa-laskutusyhteenvedosta (reduce + 0 (remove nil? (map :sakot_laskutetaan_ind_korotus laskutusyhteenvedosta-samat-sanktiot)))]
    (is (= (count vastaus) 8) "Sanktioita odotettu määrä testikannassa.")

    (is (= (fmt/desimaaliluku summat-yhteensa-hae-sanktiot-palvelusta 2)
           (fmt/desimaaliluku sanktioraportti-sakot-yhteensa 2)
           "1900,67")
      "Sanktioiden summat palvelusta (raportti ei näytä indeksikorotusta).")

    (is (= (fmt/desimaaliluku sakkojen-indeksikorotukset-yhteensa-laskutusyhteenvedosta 2) "−571,66")
      "Kaikki indeksikorotkset summattuna laskutusyhteenvedosta")

    (is (= (:summa sanktio-100e) -100.0) "sanktion summa palautuu oikein")
    (is (= (:indeksikorjaus sanktio-100e) -30.07662835249042) "sanktion indeksikorjaus laskettu oikein")))


;;  Tämä testi varmistaa, että hoidon MHU-urakoissa (urakan tyyppi = 'teiden-hoito'), jotka ovat alkaneet 2019 tai 2020, sanktioiden indeksilaskenta menee oikein ja samalla tavalla sanktiopalvelussa, laskutusyhteenvedossa ja sanktioraportissa.
(deftest urakka-2019-alkaen-ed-syyskuun-indeksikorotus
  (let [urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
        alkupvm (pvm/luo-pvm 2020 2 1)
        loppupvm (pvm/luo-pvm 2020 2 31)
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakan-sanktiot-ja-bonukset +kayttaja-jvh+ {:urakka-id urakka-id
                                                                   :alku alkupvm
                                                                   :loppu loppupvm
                                                                   :vain-yllapitokohteettomat? nil
                                                                   ;; Haetaan vain sanktiot sanktioraporttiin
                                                                   ;; vertailua varten
                                                                   :hae-sanktiot? true
                                                                   :hae-bonukset? false})
        vastaus-bonuksineen (kutsu-palvelua (:http-palvelin jarjestelma)
                              :hae-urakan-sanktiot-ja-bonukset +kayttaja-jvh+ {:urakka-id urakka-id
                                                                               :alku alkupvm
                                                                               :loppu loppupvm
                                                                               :vain-yllapitokohteettomat? nil
                                                                               :hae-sanktiot? true
                                                                               :hae-bonukset? true})
        ei-bonus-pred #(not (str/includes? (name (:laji %)) "bonus"))
        sanktio (first vastaus)
        summat-yhteensa-hae-sanktiot-palvelusta (reduce + 0 (remove nil? (map :summa vastaus)))

        sanktioraportti (kutsu-palvelua (:http-palvelin jarjestelma)
                          :suorita-raportti
                          +kayttaja-jvh+
                          {:nimi :sanktioraportti
                           :konteksti "urakka"
                           :urakka-id urakka-id
                           :parametrit {:urakkatyyppi :teiden-hoito
                                        :alkupvm alkupvm
                                        :loppupvm loppupvm}})
        sanktioraportti-sakot-yhteensa (raportti-apurit/hae-yhteenveto-arvo sanktioraportti "Sanktiot yhteensä")
        laskutusyhteenvedosta-samat-sanktiot (map
                                               :sakot_laskutetaan
                                               (lyv-yhteiset/hae-laskutusyhteenvedon-tiedot
                                                 (:db jarjestelma)
                                                 +kayttaja-jvh+
                                                 {:urakka-id urakka-id
                                                  :alkupvm alkupvm
                                                  :loppupvm loppupvm
                                                  :urakkatyyppi "teiden-hoito"}))
        sakot-indeksikorotuksineen-laskutusyhteenvedosta (reduce + 0 (remove nil? laskutusyhteenvedosta-samat-sanktiot))]
    (is (= (count vastaus-bonuksineen) 3))
    (is (= (filter ei-bonus-pred vastaus-bonuksineen) vastaus))
    (is (= (count vastaus) 1))
    (is (= (:summa sanktio) -100.2) "sanktion summa palautuu oikein")
    (is (= (:indeksikorjaus sanktio) -8.1162) "sanktion indeksikorjaus laskettu oikein")
    (is (= (fmt/desimaaliluku (- summat-yhteensa-hae-sanktiot-palvelusta) 2)
           (fmt/desimaaliluku sanktioraportti-sakot-yhteensa 2)
           "100,20") "Sanktioiden summat palvelusta (raportti ei näytä indeksikorotusta).")
    (is (= (fmt/desimaaliluku (- sakot-indeksikorotuksineen-laskutusyhteenvedosta) 2) "108,32") "Kaikki indeksikorotkset summattuna laskutusyhteenvedosta")

    (is (= (fmt/desimaaliluku (+ (:summa sanktio) (:indeksikorjaus sanktio)) 3)
           (fmt/desimaaliluku (double sakot-indeksikorotuksineen-laskutusyhteenvedosta) 3)) "sanktiopalvelu ja laskutusyhteenveto antaa saman summat")))

;;  Tämä testi varmistaa, että hoidon MHU-urakoissa (urakan tyyppi = 'teiden-hoito'), jotka ovat alkaneet 2021 tai jälkeen, sanktioille EI TEHDÄ minkäänlaista indeksikorotusta. Varmistetaan että tämä menee oikein ja samalla tavalla sanktiopalvelussa, laskutusyhteenvedossa ja sanktioraportissa.
(deftest mhu-urakka-2021-alkaen-sanktioille-ei-indeksikorotusta
  (let [urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        alkupvm (pvm/luo-pvm 2022 8 1)
        loppupvm (pvm/luo-pvm 2022 8 30)
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakan-sanktiot-ja-bonukset +kayttaja-jvh+ {:urakka-id urakka-id
                                                                   :alku alkupvm
                                                                   :loppu loppupvm
                                                                   :vain-yllapitokohteettomat? nil})
        sanktio (first vastaus)
        summat-yhteensa-hae-sanktiot-palvelusta (- (reduce + 0 (remove nil? (map :summa vastaus))))
        indeksikorotukset-yhteensa-hae-sanktiot-palvelusta (reduce + 0 (remove nil? (map :indeksikorjaus vastaus)))

        sanktioraportti (kutsu-palvelua (:http-palvelin jarjestelma)
                          :suorita-raportti
                          +kayttaja-jvh+
                          {:nimi :sanktioraportti
                           :konteksti "urakka"
                           :urakka-id urakka-id
                           :parametrit {:urakkatyyppi :teiden-hoito
                                        :alkupvm alkupvm
                                        :loppupvm loppupvm}})
        sanktioraportti-sakot-yhteensa (raportti-apurit/hae-yhteenveto-arvo sanktioraportti "Sanktiot yhteensä")
        laskutusyhteenvedosta-samat-sanktiot (map
                                               :sakot_laskutetaan
                                               (lyv-yhteiset/hae-laskutusyhteenvedon-tiedot
                                                 (:db jarjestelma)
                                                 +kayttaja-jvh+
                                                 {:urakka-id urakka-id
                                                  :alkupvm alkupvm
                                                  :loppupvm loppupvm
                                                  :urakkatyyppi "teiden-hoito"}))
        sakot-indeksikorotuksineen-laskutusyhteenvedosta (reduce + 0 (remove nil? laskutusyhteenvedosta-samat-sanktiot))]
    (is (= (count vastaus) 1))
    (is (= (:summa sanktio) -1000.0) "sanktion summa palautuu oikein")
    (is (= (:indeksikorjaus sanktio) 0.0) "sanktion indeksikorjaus laskettu oikein")
    (is (= (fmt/desimaaliluku summat-yhteensa-hae-sanktiot-palvelusta 2)
           (fmt/desimaaliluku sanktioraportti-sakot-yhteensa 2)
           "1000,00") "Sanktioiden summat palvelusta (raportti ei näytä indeksikorotusta).")
    (is (= (fmt/desimaaliluku indeksikorotukset-yhteensa-hae-sanktiot-palvelusta 2) "0,00") "Sanktiopalvelu ei tee indeksikorotusta 2021 alkaen MHU-urakoille")
    (is (= (fmt/desimaaliluku sakot-indeksikorotuksineen-laskutusyhteenvedosta 2) "−1000,00") "Kaikki indeksikorotkset summattuna laskutusyhteenvedosta")

    (is (= (fmt/desimaaliluku (+ (:summa sanktio) (:indeksikorjaus sanktio)) 3)
           (fmt/desimaaliluku (double sakot-indeksikorotuksineen-laskutusyhteenvedosta) 3)) "sanktiopalvelu ja laskutusyhteenveto antaa saman summat")))

(deftest hae-sanktiotyypit
  (let [vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-sanktiotyypit +kayttaja-jvh+)]
    (is (not (empty? vastaus)))
    (is (>= (count vastaus) 9))))

(deftest hae-urakan-sanktiot-test
  (is (oikeat-sarakkeet-palvelussa?
        [:id :perintapvm :summa :laji :indeksi :suorasanktio :toimenpideinstanssi
         [:laatupoikkeama :id] [:laatupoikkeama :kohde] [:laatupoikkeama :aika] [:laatupoikkeama :tekija] [:laatupoikkeama :urakka]
         [:laatupoikkeama :tekijanimi] [:laatupoikkeama :kuvaus] [:laatupoikkeama :sijainti] [:laatupoikkeama :tarkastuspiste]
         [:laatupoikkeama :selvityspyydetty] [:laatupoikkeama :selvitysannettu]

         [:laatupoikkeama :paatos :kasittelyaika] [:laatupoikkeama :paatos :paatos] [:laatupoikkeama :paatos :kasittelytapa]
         [:laatupoikkeama :paatos :muukasittelytapa] [:laatupoikkeama :paatos :perustelu]

         [:laatupoikkeama :tr :numero] [:laatupoikkeama :tr :alkuosa] [:laatupoikkeama :tr :loppuosa]
         [:laatupoikkeama :tr :alkuetaisyys] [:laatupoikkeama :tr :loppuetaisyys]]
        :hae-urakan-sanktiot-ja-bonukset
        {:urakka-id (hae-oulun-alueurakan-2014-2019-id)
         :alku (pvm/luo-pvm 2015 10 1)
         :loppu (pvm/luo-pvm 2016 10 30)
         :tpi 1})))


(deftest vaadi-sanktio-kuuluu-urakkaan-testit
  (let [kohde-urakka (hae-urakan-id-nimella "Oulun alueurakka 2014-2019")
        kuuluva-sanktio (ffirst (q (str "SELECT id FROM sanktio where maara = 1000 AND perintapvm = '2016-10-12';")))
        kuulumaton-sanktio (ffirst (q (str "SELECT id FROM sanktio where maara = 10000 AND perintapvm = '2011-10-12';")))
        kutsu (partial laatupoikkeamat-q/vaadi-sanktio-kuuluu-urakkaan (:db jarjestelma) kohde-urakka)]
    (testing "Olemattomat id:t"
      (is (nil? (kutsu -1)) "Uutta sanktiota ei pitäisi validoida")
      (is (nil? (kutsu nil)) "Uutta sanktiota ei pitäisi validoida"))

    (testing "Kuulumaton sanktio"
      (is (thrown? SecurityException (kutsu kuulumaton-sanktio)) (str "Sanktio " kuulumaton-sanktio " ei kuulu urakkaan " kohde-urakka)))

    (testing "Kuuluva sanktio"
      (is (nil? (kutsu kuuluva-sanktio)) (str "Sanktio " kuuluva-sanktio " kuuluu urakkaan " kohde-urakka ", eli validoinnin pitäisi vastata nil")))))

(defn- legacy-rivin-tyyppi [laji]
  (cond
    (#{:muistutus :yllapidon_muistutus :vesivayla_muistutus} laji) :muistutukset
    (= :arvonvahennyssanktio laji) :arvonvahennykset
    (= :yllapidon_bonus laji) :bonukset
    :else :sanktiot))

(defn- legacy-sanktio-konfiguraatio-odotus [db urakka soveltuvuuskonteksti]
  (let [kaikki-sanktiotyypit (sanktiot-q/hae-sanktiotyypit db)
        ;; Legacy-odotus vastaa vanhaa toimintaa, jossa arvonvähennyssanktio on aina mukana hoidon urakoilla:
        ;; validoinnit käytössä (true) ja kuluvan hoitokauden alkuvuosi ennen vuotta 2026.
        kuluvan-hoitokauden-alkuvuosi 2025
        lajien-jarjestykset (into {}
                              (map (fn [{:keys [koodi jarjestys]}]
                                     [(keyword koodi) jarjestys]))
                              (jdbc/query db ["SELECT koodi, jarjestys FROM sanktio_laji"]))
        sanktiotyypit (fn [laji]
                        (if (and (= :C laji)
                              (= "teiden-hoito" (:tyyppi urakka))
                              (<= 2019 (pvm/vuosi (:alkupvm urakka)) 2025))
                          [8 9 10 12 11]
                          (mapv :koodi
                            (sanktio-domain/sanktiolaji->sanktiotyypit laji kaikki-sanktiotyypit (:alkupvm urakka)))))
        lajit (case soveltuvuuskonteksti
                :laatupoikkeama (sanktio-domain/laatupoikkeaman-sanktiolajit {:tyyppi (keyword (:tyyppi urakka))
                                                                              :alkupvm (:alkupvm urakka)})
                (sanktio-domain/urakan-sanktiolajit {:tyyppi (keyword (:tyyppi urakka))
                                                     :alkupvm (:alkupvm urakka)}
                  kuluvan-hoitokauden-alkuvuosi))]
    (->> (map (fn [jarjestys laji]
          {:laji laji
           :rivin-tyyppi (legacy-rivin-tyyppi laji)
           :jarjestys jarjestys
           :sanktiotyypit (mapv (fn [koodi] {:koodi koodi})
                    (sanktiotyypit laji))})
        (map lajien-jarjestykset lajit)
        lajit)
       (sort-by :jarjestys)
       vec)))

(defn- supista-sanktio-konfiguraatio [vastaus]
  (mapv (fn [{:keys [laji rivin-tyyppi jarjestys sanktiotyypit]}]
          {:laji laji
           :rivin-tyyppi rivin-tyyppi
           :jarjestys jarjestys
           :sanktiotyypit (mapv (fn [{:keys [koodi]}]
                                  {:koodi koodi})
                            sanktiotyypit)})
    (:sanktio-lajit vastaus)))

(deftest hae-urakan-sanktio-konfiguraatio-vastaa-legacy-odotusta
  (let [tapaukset [{:nimi "Oulun alueurakka 2014-2019"
                    :urakka-id (hae-oulun-alueurakan-2014-2019-id)
                    :soveltuvuuskontekstit [:urakka :laatupoikkeama]}
                   {:nimi "Iin MHU 2021-2026"
                    :urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
                    :soveltuvuuskontekstit [:urakka :laatupoikkeama]}
                   {:nimi "Muhoksen päällystysurakka"
                    :urakka-id (hae-urakan-id-nimella "Muhoksen päällystysurakka")
                    :soveltuvuuskontekstit [:urakka :laatupoikkeama]}]]
    (doseq [{:keys [nimi urakka-id soveltuvuuskontekstit]} tapaukset
            soveltuvuuskonteksti soveltuvuuskontekstit]
      (let [urakka (first (q-map (format "SELECT id, tyyppi, alkupvm FROM urakka WHERE id = %s" urakka-id)))
            odotettu (legacy-sanktio-konfiguraatio-odotus (:db jarjestelma) urakka soveltuvuuskonteksti)
            toteutunut (ls-sanktio-konfiguraatio/hae-urakan-sanktio-konfiguraatio
                         (:db jarjestelma)
                         +kayttaja-jvh+
                         {:urakka-id urakka-id
                          :hoitovuosi 1
                          :soveltuvuuskonteksti soveltuvuuskonteksti})]
        (is (= odotettu (supista-sanktio-konfiguraatio toteutunut))
          (str "Uuden resolverin pitää vastata legacy-odotusta tapauksessa " nimi
            " / " soveltuvuuskonteksti))))))

(deftest hae-urakan-sanktio-konfiguraatio-rajapinta-palauttaa-seedatun-profiilin
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakan-sanktio-konfiguraatio
                  +kayttaja-jvh+
                  {:urakka-id urakka-id
                   :hoitovuosi 1
                   :soveltuvuuskonteksti :urakka})
        muistutus (first (:sanktio-lajit vastaus))]
    (is (= :teiden-hoito (:urakkatyyppi (:profiili vastaus))))
    (is (= :urakka (:soveltuvuuskonteksti vastaus)))
    (is (= :muistutus (:laji muistutus)))
    (is (= [13 14 17 10]
           (mapv :koodi (:sanktiotyypit muistutus))))))

(deftest hae-vhu-urakan-sanktio-konfiguraatio-palauttaa-vhu-lajit
  (let [urakka-id (hae-urakan-id-nimella "Rentoselän urakka")
        urakka-konteksti (ls-sanktio-konfiguraatio/hae-urakan-sanktio-konfiguraatio
                           (:db jarjestelma)
                           +kayttaja-jvh+
                           {:urakka-id urakka-id
                            :hoitovuosi 1
                            :soveltuvuuskonteksti :urakka})
        lajit (into {} (map (juxt :laji identity) (:sanktio-lajit urakka-konteksti)))
        summamaaritykset (fn [laji]
                           (get-in lajit [laji :sanktiotyypit 0 :summamaaritykset]))]
    (is (= :vesivayla-hoito (get-in urakka-konteksti [:profiili :urakkatyyppi])))
    (is (= #{:kirjallinen_muistutus
             :sopimuksen_vastainen_toiminta
             :kilpailuttamisvelvoitteen_laiminlyonti
             :ymparistoasioiden_laiminlyonnit
             :pistokokeessa_havaittu_laadunalitus
             :raportin_tosiasioita_vastaamattomat_tiedot
             :koontiraportin_toimittamisen_viivastyminen
             :tyoturvallisuus_sanktio_6
             :tyoturvallisuus_sanktio_7
             :liikenteenhoitoon_liittyva_vakava_puute
             :laatuaineistojen_puutteet
             :toimenpiteiden_kirjausten_puutteet
             :kauppamerenkulun_turvalaitteen_vasteajan_ylitys
             :muun_vaylan_turvalaitteen_vasteajan_ylitys
             :vuositarkastuksen_viivastyminen
             :laskutuksen_virheellisyys
             :vastuuhenkilon_vaihto_tai_patevyys}
           (set (map :laji (:sanktio-lajit urakka-konteksti)))))
    (is (every? #(= [24] (mapv :koodi (:sanktiotyypit %)))
          (:sanktio-lajit urakka-konteksti)))
    (is (= :portaittainen-kertakohtainen-summa
          (get-in (summamaaritykset :sopimuksen_vastainen_toiminta) [0 :laskentatapa])))
    (is (= 1
          (get-in lajit [:sopimuksen_vastainen_toiminta
                         :sanktiotyypit 0 :kirjausrajoitus :kaytetty])))
    (is (= [2000M 4000M 5000M]
          (mapv :summa-euroina
            (get-in (summamaaritykset :sopimuksen_vastainen_toiminta)
              [0 :summaportaat]))))
    (is (= :portaittainen-kertakohtainen-summa
          (get-in (summamaaritykset :kilpailuttamisvelvoitteen_laiminlyonti) [0 :laskentatapa])))
    (is (thrown-with-msg? IllegalArgumentException
          #"puuttuu rivit soveltuvuuskontekstiin :laatupoikkeama"
          (ls-sanktio-konfiguraatio/hae-urakan-sanktio-konfiguraatio
            (:db jarjestelma)
            +kayttaja-jvh+
            {:urakka-id urakka-id
             :hoitovuosi 1
             :soveltuvuuskonteksti :laatupoikkeama})))
    (is (thrown-with-msg? IllegalArgumentException
          #"Sanktio-profiilia ei loytynyt"
          (ls-sanktio-konfiguraatio/hae-urakan-sanktio-konfiguraatio
            (:db jarjestelma)
            +kayttaja-jvh+
            {:urakka-id urakka-id
             :hoitovuosi 99
             :soveltuvuuskonteksti :urakka})))))

(deftest hae-urakan-sanktio-konfiguraatio-validoi-soveltuvuuskontekstin
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)]
    (testing "Virheellinen soveltuvuuskonteksti aiheuttaa eksplisiittisen validointivirheen"
      (is (thrown-with-msg? IllegalArgumentException
            #"Virheellinen soveltuvuuskonteksti"
            (ls-sanktio-konfiguraatio/hae-urakan-sanktio-konfiguraatio
              (:db jarjestelma)
              +kayttaja-jvh+
              {:urakka-id urakka-id
               :hoitovuosi 1
               :soveltuvuuskonteksti :virheellinen}))))

    (testing "Puuttuva soveltuvuuskonteksti ei saa johtaa hiljaiseen onnistumiseen"
      (is (thrown-with-msg? IllegalArgumentException
            #"Virheellinen soveltuvuuskonteksti"
            (ls-sanktio-konfiguraatio/hae-urakan-sanktio-konfiguraatio
              (:db jarjestelma)
              +kayttaja-jvh+
              {:urakka-id urakka-id
               :hoitovuosi 1
               :soveltuvuuskonteksti nil}))))

    (testing "Oikeustarkistus tapahtuu edelleen ennen datan palautusta"
      (is (thrown-with-msg? Exception
            #"EiOikeutta"
            (kutsu-palvelua (:http-palvelin jarjestelma)
              :hae-urakan-sanktio-konfiguraatio
              +kayttaja-ulle+
              {:urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
               :hoitovuosi 1
               :soveltuvuuskonteksti :urakka}))))))

(deftest hae-urakan-sanktio-konfiguraatio-epaonnistuu-jos-profiili-puuttuu
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)]
    (is (thrown-with-msg? IllegalArgumentException
          #"Sanktio-profiilia ei loytynyt"
          (ls-sanktio-konfiguraatio/hae-urakan-sanktio-konfiguraatio
            (:db jarjestelma)
            +kayttaja-jvh+
            {:urakka-id urakka-id
             :hoitovuosi 99
             :soveltuvuuskonteksti :urakka})))))

(deftest hae-urakan-sanktio-konfiguraatio-epaonnistuu-jos-profiileja-on-useita
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        integraatio-id (ffirst (q "SELECT id FROM kayttaja WHERE kayttajanimi = 'Integraatio'"))
        profiili-id (get-in (ls-sanktio-konfiguraatio/hae-urakan-sanktio-konfiguraatio
                              (:db jarjestelma)
                              +kayttaja-jvh+
                              {:urakka-id urakka-id
                               :hoitovuosi 1
                               :soveltuvuuskonteksti :urakka})
                      [:profiili :id])
        profiili (first (q-map (format "SELECT urakkatyyppi, hoitovuosi_alku, hoitovuosi_loppu, alkupvm, loppupvm FROM sanktio_profiili WHERE id = %s" profiili-id)))]
    (try
      (jdbc/insert! (:db jarjestelma) :sanktio_profiili
        {:nimi "iin-mhu-duplikaatti"
         :urakkatyyppi (:urakkatyyppi profiili)
         :hoitovuosi_alku (:hoitovuosi_alku profiili)
         :hoitovuosi_loppu (:hoitovuosi_loppu profiili)
         :alkupvm (:alkupvm profiili)
         :loppupvm (:loppupvm profiili)
         :aktiivinen true
         :luoja integraatio-id
         :muokkaaja integraatio-id})
      (is (thrown-with-msg? IllegalArgumentException
            #"Useita aktiivisia sanktio-profiileja"
            (ls-sanktio-konfiguraatio/hae-urakan-sanktio-konfiguraatio
              (:db jarjestelma)
              +kayttaja-jvh+
              {:urakka-id urakka-id
               :hoitovuosi 1
               :soveltuvuuskonteksti :urakka})))
      (finally
        (u "DELETE FROM sanktio_profiili WHERE nimi = 'iin-mhu-duplikaatti'")))))

(deftest hae-sanktio-profiilit-admin-palauttaa-profiilikeskeisen-listan
  (let [vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-sanktio-profiilit-admin
                  +kayttaja-jvh+
                  nil)
        profiili (first vastaus)]
    (is (seq vastaus) "Admin-listan pitää palauttaa ainakin seedattu profiili")
    (is (contains? profiili :aktiivinen) "Listassa pitää näkyä aktiivisuustieto")
    (is (contains? profiili :yhteenveto) "Listassa pitää näkyä käyttöä tukeva yhteenveto")
    (is (contains? profiili :soveltuvuuskontekstit) "Listassa pitää näkyä profiilin kontekstit")
    (is (not (contains? profiili :profiilirivi-id)) "Lista ei saa vuotaa sisäistä rivitason tietoa frontendille")
    (is (string? (:yhteenveto profiili)) "Yhteenvedon pitää olla frontendille valmis teksti")))

(deftest hae-bonus-profiilit-admin-palauttaa-profiilikeskeisen-listan
  (let [vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-bonus-profiilit-admin
                  +kayttaja-jvh+
                  nil)
        profiili (first vastaus)]
    (is (seq vastaus) "Admin-listan pitää palauttaa ainakin seedattu bonusprofiili")
    (is (contains? profiili :aktiivinen) "Listassa pitää näkyä aktiivisuustieto")
    (is (contains? profiili :yhteenveto) "Listassa pitää näkyä käyttöä tukeva yhteenveto")
    (is (not (contains? profiili :profiilirivi-id)) "Lista ei saa vuotaa sisäistä rivitason tietoa frontendille")
    (is (string? (:yhteenveto profiili)) "Yhteenvedon pitää olla frontendille valmis teksti")))

(deftest hae-bonus-profiilin-tiedot-admin-palauttaa-hierarkkisen-rakenteen
  (let [profiili-id (ffirst (q "SELECT id FROM bonus_profiili WHERE nimi = 'teiden-hoito-bonus-2021-2024'"))
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-bonus-profiilin-detalji-admin
                  +kayttaja-jvh+
                  {:bonus-profiili-id profiili-id})
        lajit (:lajit vastaus)
        laji (first lajit)
        ensimmainen-rivi (first (:rivit laji))]
    (is (= profiili-id (get-in vastaus [:profiili :id])))
    (is (string? (get-in vastaus [:profiili :yhteenveto])) "Profiilin yhteenvedon pitää tulla backendista valmiina")
    (is (= :asiakastyytyvaisyysbonus (:laji laji)) "Seedatun bonuslajin pitää löytyä palautuksesta")
    (is (= "Bonus tienkäyttäjien hyvästä palvelusta ja urakoitsijan innovatiivisuudesta" (:nimi laji))
      "MHU21-24 profiilissa asiakastyytyväisyysbonus pitää näyttää uudella nimellä")
    (is (= #{:asiakastyytyvaisyysbonus :alihankintabonus}
           (into #{} (map :laji lajit)))
      "Puutteellisessa testidatassa MHU21-24-liikennevahinkobonus ohitetaan")
    (is (= :t2-koodi (:toimenpiderajauksen-tyyppi ensimmainen-rivi))
      "Teiden-hoidon seedatun bonusrivin pitää näkyä eksplisiittisesti t2-koodiin rajattuna")
    (is (contains? ensimmainen-rivi :toimenpide-t2-koodi) "Palautetun rakenteen alimman tason pitää näyttää bonusprofiilirivin t2-koodi")
    (is (= "23150" (:toimenpide-t2-koodi ensimmainen-rivi)) "Teiden-hoidon seedatun bonusrivin pitää näyttää 23150-haara")))

(deftest hae-bonus-profiilin-tiedot-admin-palauttaa-kaikki-rajauksen-ilman-sentinelia
  (let [profiili-id (ffirst (q "SELECT id FROM bonus_profiili WHERE nimi = 'hoito-bonus-2021-ja-uudemmat'"))
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-bonus-profiilin-detalji-admin
                  +kayttaja-jvh+
                  {:bonus-profiili-id profiili-id})
        ensimmainen-rivi (-> vastaus :lajit first :rivit first)]
    (is (= :kaikki (:toimenpiderajauksen-tyyppi ensimmainen-rivi))
      "Hoitoprofiilin seedatun bonusrivin pitää näkyä eksplisiittisesti kaikki-rajauksena")
    (is (nil? (:toimenpide-t2-koodi ensimmainen-rivi))
      "Kaikki-rajauksessa t2-koodin pitää olla aidosti puuttuva, ei sentinel-merkkijono")
    (is (= "Kaikki" (:toimenpideinstanssi-teksti ensimmainen-rivi))
      "Backendin pitää muodostaa admin-näkymälle valmiiksi tulkittu teksti kaikki-rajauksesta")))

(deftest hae-bonus-profiilin-tiedot-admin-palauttaa-mhu2025-profiilin-mukaiset-bonuslajit
  (let [profiili-id (ffirst (q "SELECT id FROM bonus_profiili WHERE nimi = 'teiden-hoito-bonus-mhu2025'"))
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-bonus-profiilin-detalji-admin
                  +kayttaja-jvh+
                  {:bonus-profiili-id profiili-id})
        lajit (:lajit vastaus)
        laji (first lajit)]
    (is (= profiili-id (get-in vastaus [:profiili :id])))
    (is (= 1 (count lajit)) "Puutteellisessa testidatassa MHU25-liikennevahinkobonus ohitetaan")
    (is (= :asiakastyytyvaisyysbonus (:laji laji)))
    (is (= "Bonus tienkäyttäjien hyvästä palvelusta ja urakoitsijan innovatiivisuudesta" (:nimi laji))
      "MHU25 profiilissa sama looginen bonus pitää näyttää uudella nimellä")
    (is (= "Bonus tienkäyttäjien hyvästä palvelusta ja urakoitsijan innovatiivisuudesta" (:masterdatan-nimi laji))
      "MHU25 profiilissa masterdatan nimen pitää vastata uutta kanonista nimeä")
    (is (= false (:uudelleennimetty laji))
      "MHU25 profiilissa kanoninen nimi ei saa näkyä uudelleennimeämisenä")
    (is (nil? (:uudelleennimeaminen laji))
      "MHU25 profiilin ei pidä näyttää uudelleennimeämisen kuvausta, kun nimi tulee masterdatasta")))

(deftest hae-bonus-profiilin-tiedot-admin-palauttaa-mhu2026-profiilin-uudet-bonuslajit
  (let [profiili-id (ffirst (q "SELECT id FROM bonus_profiili WHERE nimi = 'teiden-hoito-bonus-mhu2026'"))
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-bonus-profiilin-detalji-admin
                  +kayttaja-jvh+
                  {:bonus-profiili-id profiili-id})
        lajit (:lajit vastaus)
        liikennevahinko-laji (first (filter #(= :liikennevahinkojen_aiheuttajien_selvitysbonus (:laji %)) lajit))]
    (is (= profiili-id (get-in vastaus [:profiili :id])))
    (is (= #{:asiakastyytyvaisyysbonus
             :alihankkijatyytyvaisyyskyselybonus
             :maaraaikaan_tehtavien_toiden_aiempi_toteutusbonus
             :liikennevahinkojen_aiheuttajien_selvitysbonus}
           (into #{} (map :laji lajit)))
      "MHU26 profiilissa pitää olla specin mukaiset uudet bonuslajit")
    (is (= "Bonus tienkäyttäjien hyvästä palvelusta ja urakoitsijan innovatiivisuudesta"
           (:nimi (first (filter #(= :asiakastyytyvaisyysbonus (:laji %)) lajit))))
      "MHU26 profiilissa vanha asiakastyytyväisyysbonus pitää näyttää uudella nimellä")
    (is (= 1 (count (:rivit liikennevahinko-laji))) "Urakkakohtainen bonus kuvataan yhtenä profiilirivinä")
    (is (contains? (first (:rivit liikennevahinko-laji)) :urakkarajausten-maara)
      "Urakkakohtaisen bonusrivin pitää palauttaa urakkarajausten määrä adminiin")
    (is (contains? (first (:rivit liikennevahinko-laji)) :urakat)
      "Admin-rajapinnan palautuksen pitää sisältää myös urakkarajausten nimet visualisointia varten")))

(deftest hae-bonus-profiilin-rivit-admin-palauttaa-urakkarajaukset-nimilla
  (let [integraatio-id (ffirst (q "SELECT id FROM kayttaja WHERE kayttajanimi = 'Integraatio'"))
        bonus-laji-id (ffirst (q "SELECT id FROM bonus_laji WHERE koodi = 'asiakastyytyvaisyysbonus'"))
        urakat (q-map "SELECT id, COALESCE(lyhyt_nimi, nimi) AS nimi
                         FROM urakka
                        WHERE nimi IN ('Iin MHU 2021-2026', 'Raahen MHU 2023-2028')
                     ORDER BY COALESCE(lyhyt_nimi, nimi)")
        urakka-idt (mapv :id urakat)
        odotetut-urakat (mapv :nimi urakat)
        profiili-id (-> (jdbc/insert! (:db jarjestelma) :bonus_profiili
                          {:nimi "bonus-admin-urakkarajaus-visualisointi-testi"
                           :urakkatyyppi "teiden-hoito"
                           :hoitovuosi_alku 1
                           :hoitovuosi_loppu 20
                           :alkupvm #inst "2026-10-01T00:00:00.000-00:00"
                           :loppupvm nil
                           :aktiivinen true
                           :luoja integraatio-id
                           :muokkaaja integraatio-id})
                      first
                      :id)]
    (try
      (u (str "INSERT INTO bonus_profiili_rivi (bonus_profiili_id, bonus_laji_id, toimenpiderajauksen_tyyppi, toimenpide_t2_koodi, jarjestys, aktiivinen, luoja, luotu, muokkaaja, muokattu) VALUES ("
           profiili-id ", " bonus-laji-id ", 't2-koodi', '23150', 1, TRUE, "
           integraatio-id ", CURRENT_TIMESTAMP, " integraatio-id ", CURRENT_TIMESTAMP)"))
      (let [profiilirivi-id (ffirst (q (str "SELECT id FROM bonus_profiili_rivi WHERE bonus_profiili_id = " profiili-id)))]
        (doseq [urakka-id urakka-idt]
          (u (str "INSERT INTO bonus_profiili_rivi_urakka (bonus_profiili_rivi_id, urakka_id, luoja, luotu, muokkaaja, muokattu) VALUES ("
               profiilirivi-id ", " urakka-id ", " integraatio-id ", CURRENT_TIMESTAMP, " integraatio-id ", CURRENT_TIMESTAMP)")))
        (let [rivit (bonus-konfig-q/hae-bonus-profiilin-rivit-admin (:db jarjestelma) {:bonus_profiili_id profiili-id})
              rivi (first rivit)]
          (is (= 1 (count rivit))
            "Custom-profiilin kyselyn pitää palauttaa yksi bonusprofiilirivi")
          (is (= 2 (get-in rivi [:profiilirivi :urakkarajausten-maara]))
            "Urakkarajausten määrä pitää näkyä kyselykerroksessa oikein")
          (is (= (set odotetut-urakat) (set (get-in rivi [:profiilirivi :urakat])))
            "Kyselykerroksen pitää palauttaa rajatut urakat nimillä")))
      (finally
        (u (str "DELETE FROM bonus_profiili_rivi_urakka WHERE bonus_profiili_rivi_id IN (SELECT id FROM bonus_profiili_rivi WHERE bonus_profiili_id = " profiili-id ")"))
        (u (str "DELETE FROM bonus_profiili_rivi WHERE bonus_profiili_id = " profiili-id))
        (u (str "DELETE FROM bonus_profiili WHERE id = " profiili-id))))))

(deftest hae-bonus-profiilin-tiedot-admin-kayttaa-profiilin-lajin-nayttonimea
  (let [integraatio-id (ffirst (q "SELECT id FROM kayttaja WHERE kayttajanimi = 'Integraatio'"))
        bonus-laji-id (ffirst (q "SELECT id FROM bonus_laji WHERE koodi = 'asiakastyytyvaisyysbonus'"))
        nayttonimi "Bonus testiprofiilin poikkeavalla nimella"
        profiili-id (-> (jdbc/insert! (:db jarjestelma) :bonus_profiili
                          {:nimi "bonus-admin-nayttonimi-testi"
                           :urakkatyyppi "teiden-hoito"
                           :hoitovuosi_alku 1
                           :hoitovuosi_loppu 20
                           :alkupvm #inst "2025-10-01T00:00:00.000-00:00"
                           :loppupvm nil
                           :aktiivinen true
                           :luoja integraatio-id
                           :muokkaaja integraatio-id})
                      first
                      :id)]
    (try
      (u (str "INSERT INTO bonus_profiili_rivi (bonus_profiili_id, bonus_laji_id, toimenpiderajauksen_tyyppi, toimenpide_t2_koodi, jarjestys, aktiivinen, luoja, luotu, muokkaaja, muokattu) VALUES ("
           profiili-id ", "
           bonus-laji-id ", 't2-koodi', '23150', 1, TRUE, "
           integraatio-id ", CURRENT_TIMESTAMP, "
           integraatio-id ", CURRENT_TIMESTAMP)"))
      (u (str "INSERT INTO bonus_profiili_laji_esitystiedot (bonus_profiili_id, bonus_laji_id, nimi, luoja, luotu, muokkaaja, muokattu) VALUES ("
           profiili-id ", "
           bonus-laji-id ", 'Bonus testiprofiilin poikkeavalla nimella', "
           integraatio-id ", CURRENT_TIMESTAMP, "
           integraatio-id ", CURRENT_TIMESTAMP)"))
      (let [vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                      :hae-bonus-profiilin-detalji-admin
                      +kayttaja-jvh+
                      {:bonus-profiili-id profiili-id})
            laji (first (:lajit vastaus))]
        (is (= :asiakastyytyvaisyysbonus (:laji laji)) "Testiprofiilin pitää palauttaa sama looginen bonuslaji")
        (is (= nayttonimi (:nimi laji)) "Profiilirivin näyttönimen pitää ohittaa bonuslajin masterdatan nimi admin-palautuksessa")
        (is (= "Bonus tienkäyttäjien hyvästä palvelusta ja urakoitsijan innovatiivisuudesta" (:masterdatan-nimi laji)) "Admin-palautuksen pitää näyttää myös bonuslajin masterdatan nimi")
        (is (= true (:uudelleennimetty laji)) "Erillinen otsikko pitää tunnistaa uudelleennimeämiseksi")
        (is (= "Bonus tienkäyttäjien hyvästä palvelusta ja urakoitsijan innovatiivisuudesta -> Bonus testiprofiilin poikkeavalla nimella"
               (:uudelleennimeaminen laji))
          "Admin-palautuksen pitää kertoa mistä nimestä bonus on nimetty uudelleen"))
      (finally
        (u (str "DELETE FROM bonus_profiili_laji_esitystiedot WHERE bonus_profiili_id = " profiili-id))
        (u (str "DELETE FROM bonus_profiili_rivi WHERE bonus_profiili_id = " profiili-id))
        (u (str "DELETE FROM bonus_profiili WHERE id = " profiili-id))))))

(deftest hae-bonus-profiilin-tiedot-admin-kayttaa-masterdatan-nimea-jos-esitystiedot-puuttuvat
  (let [integraatio-id (ffirst (q "SELECT id FROM kayttaja WHERE kayttajanimi = 'Integraatio'"))
        bonus-laji-id (ffirst (q "SELECT id FROM bonus_laji WHERE koodi = 'asiakastyytyvaisyysbonus'"))
        profiili-id (-> (jdbc/insert! (:db jarjestelma) :bonus_profiili
                          {:nimi "bonus-admin-tyhja-nayttonimi-testi"
                           :urakkatyyppi "teiden-hoito"
                           :hoitovuosi_alku 1
                           :hoitovuosi_loppu 20
                           :alkupvm #inst "2025-10-01T00:00:00.000-00:00"
                           :loppupvm nil
                           :aktiivinen true
                           :luoja integraatio-id
                           :muokkaaja integraatio-id})
                      first
                      :id)]
    (try
      (u (str "INSERT INTO bonus_profiili_rivi (bonus_profiili_id, bonus_laji_id, toimenpiderajauksen_tyyppi, toimenpide_t2_koodi, jarjestys, aktiivinen, luoja, luotu, muokkaaja, muokattu) VALUES ("
           profiili-id ", "
           bonus-laji-id ", 't2-koodi', '23150', 1, TRUE, "
           integraatio-id ", CURRENT_TIMESTAMP, "
           integraatio-id ", CURRENT_TIMESTAMP)"))
      (let [vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                      :hae-bonus-profiilin-detalji-admin
                      +kayttaja-jvh+
                      {:bonus-profiili-id profiili-id})
            laji (first (:lajit vastaus))]
        (is (= "Bonus tienkäyttäjien hyvästä palvelusta ja urakoitsijan innovatiivisuudesta" (:nimi laji)) "Puuttuvat esitystiedot eivät saa ohittaa masterdatan nimeä")
        (is (= "Bonus tienkäyttäjien hyvästä palvelusta ja urakoitsijan innovatiivisuudesta" (:masterdatan-nimi laji)) "Masterdatan nimi pitää säilyttää näkyvissä")
        (is (= false (:uudelleennimetty laji)) "Puuttuvat esitystiedot eivät saa näkyä uudelleennimeämisenä")
        (is (nil? (:uudelleennimeaminen laji)) "Uudelleennimeämisen kuvausta ei pidä muodostaa, jos esitystiedot puuttuvat"))
      (finally
        (u (str "DELETE FROM bonus_profiili_rivi WHERE bonus_profiili_id = " profiili-id))
        (u (str "DELETE FROM bonus_profiili WHERE id = " profiili-id))))))

(defn hae-toimenpideinstanssin-id-23150
  "Hakee ensimmäisen toimenpideinstanssin ID:n, joka kuuluu urakkaan ja jonka
   toimenpideen t2-koodi on '23150'."
  [urakka-id]
  (ffirst (q (str "SELECT tpi.id\n"
               "  FROM toimenpideinstanssi tpi\n"
               "       JOIN toimenpide t3 ON t3.id = tpi.toimenpide\n"
               "       JOIN toimenpide t2 ON t2.id = t3.emo\n"
               " WHERE tpi.urakka = " urakka-id "\n"
               "   AND t2.koodi = '23150'\n"
               " ORDER BY tpi.id\n"
               " LIMIT 1"))))

(deftest hae-urakan-bonus-konfiguraatio-rajapinta-palauttaa-seedatun-mhu-profiilin
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        toimenpideinstanssi-id (hae-toimenpideinstanssin-id-23150 urakka-id)
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakan-bonus-konfiguraatio
                  +kayttaja-jvh+
                  {:urakka-id urakka-id
                   :hoitovuosi 1
                   :toimenpideinstanssi-id toimenpideinstanssi-id})]
    (is (= :teiden-hoito (:urakkatyyppi (:profiili vastaus))))
    (is (= [:asiakastyytyvaisyysbonus :alihankintabonus]
           (mapv :laji (:bonus-lajit vastaus))))
    (is (= ["Bonus tienkäyttäjien hyvästä palvelusta ja urakoitsijan innovatiivisuudesta"
            "Bonus alihankintasopimusten maksuehdoista"]
          (mapv :nimi (:bonus-lajit vastaus))))
    (is (= [nil nil]
          (mapv #(get-in % [:summamaaritys :summa-euroina])
            (:bonus-lajit vastaus))))))

(deftest hae-vhu-urakan-bonus-konfiguraatio-palauttaa-vhu26-mallin
  (let [urakka-id (hae-urakan-id-nimella "Rentoselän urakka")
        toimenpideinstanssi-id (ffirst
                                 (q (str "SELECT id
                                           FROM toimenpideinstanssi
                                          WHERE urakka = " urakka-id "
                                          ORDER BY id
                                          LIMIT 1")))
        vastaus (ls-bonus-konfiguraatio/hae-urakan-bonus-konfiguraatio
                  (:db jarjestelma)
                  +kayttaja-jvh+
                  {:urakka-id urakka-id
                   :hoitovuosi 1
                   :toimenpideinstanssi-id toimenpideinstanssi-id})
        bonuslajit (:bonus-lajit vastaus)]
    (is (= :vesivayla-hoito (:urakkatyyppi (:profiili vastaus))))
    (is (= [:biohajoavan_oljyn_kayttobonus
            :korjausaikabonus]
           (mapv :laji bonuslajit)))
    (is (= [5000.00M nil]
           (mapv #(get-in % [:summamaaritys :summa-euroina]) bonuslajit)))
    (is (= [2 1]
          (mapv #(get-in % [:kirjausrajoitus :maksimi]) bonuslajit)))
    (is (= [1 0]
          (mapv #(get-in % [:kirjausrajoitus :kaytetty]) bonuslajit)))
    (is (thrown-with-msg? IllegalArgumentException
          #"Bonus-profiilia ei loytynyt"
          (ls-bonus-konfiguraatio/hae-urakan-bonus-konfiguraatio
            (:db jarjestelma)
            +kayttaja-jvh+
            {:urakka-id urakka-id
             :hoitovuosi 99
             :toimenpideinstanssi-id toimenpideinstanssi-id})))))

(deftest hae-urakan-sanktiot-ja-bonukset-palauttaa-mhu26-bonuksen-aktiivisen-profiilin-nimen
  (let [urakka-id (hae-urakan-id-nimella "Sodankylän MHU 2026-2031")
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-urakan-sanktiot-ja-bonukset
                  +kayttaja-jvh+
                  {:urakka-id urakka-id
                   :alku (pvm/->pvm "01.10.2026")
                   :loppu (pvm/->pvm "30.09.2027")})
        bonus (first (filter #(= :alihankkijatyytyvaisyyskyselybonus (:laji %)) vastaus))]
    (is (= "Bonus alihankkijatyytyväisyyden kyselytutkimuksen tuloksesta"
           (:laji-nimi bonus)))))

(deftest hae-urakan-sanktiot-ja-bonukset-toimii-ilman-alkupaivamaaraa
  (let [urakka-id 123
        bonus {:laji :alihankkijatyytyvaisyyskyselybonus
               :kasittelyaika (pvm/->pvm "15.10.2026")}
        hae-bonukset (fn [_ _] [bonus])]
    (with-redefs [sanktiot-q/hae-urakan-sanktiot (fn [_ _] [])
                  sanktiot-q/hae-urakan-bonukset hae-bonukset
                  urakat/hae-urakka (fn [_ _] [{:alkupvm (pvm/->pvm "01.10.2026")
                                                 :tyyppi "teiden-hoito"}])]
      (is (= [(assoc bonus
            :bonus? true
            :laji-nimi "Bonuksen nimi puuttuu aktiivisesta bonusprofiilista")]
             (ls/hae-urakan-sanktiot-ja-bonukset
               (:db jarjestelma)
               +kayttaja-jvh+
               {:urakka-id urakka-id
                :alku nil
                :loppu (pvm/->pvm "30.09.2027")}))))))

(deftest hae-urakan-sanktiot-ja-bonukset-ratkaisee-bonusprofiilin-hoitovuoden-rivikohtaisesti
  (let [urakka-id (hae-urakan-id-nimella "Sodankylän MHU 2026-2031")
        lajin-koodi :alihankkijatyytyvaisyyskyselybonus
        haetut-hoitovuodet (atom [])]
    (try
      (u "UPDATE erilliskustannus SET pvm = DATE '2027-10-01' WHERE lisatieto = 'Sanktioraportin Sodankylän MHU2026-testibonus' AND tyyppi = 'alihankkijatyytyvaisyyskyselybonus'")
      (with-redefs [ls-bonus-konfiguraatio/hae-urakan-bonus-lajien-nimet
                    (fn [_ {:keys [hoitovuosi]}]
                      (swap! haetut-hoitovuodet conj hoitovuosi)
                      {lajin-koodi (str "Profiilin nimi hoitovuodelle " hoitovuosi)})]
        (let [vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                        :hae-urakan-sanktiot-ja-bonukset
                        +kayttaja-jvh+
                        {:urakka-id urakka-id
                         :alku (pvm/->pvm "01.10.2026")
                         :loppu (pvm/->pvm "30.09.2027")})
              bonus (first (filter #(= lajin-koodi (:laji %)) vastaus))]
          (is (= #{1 2} (set @haetut-hoitovuodet)))
          (is (= "Profiilin nimi hoitovuodelle 2" (:laji-nimi bonus)))))
      (finally
        (u "UPDATE erilliskustannus SET pvm = DATE '2026-10-15' WHERE lisatieto = 'Sanktioraportin Sodankylän MHU2026-testibonus' AND tyyppi = 'alihankkijatyytyvaisyyskyselybonus'")))))

(deftest hae-urakan-sanktiot-ja-bonukset-nayttaa-puuttuvan-profiilin-nimen
  (let [urakka-id (hae-urakan-id-nimella "Sodankylän MHU 2026-2031")
        lajin-koodi :alihankkijatyytyvaisyyskyselybonus]
    (with-redefs [ls-bonus-konfiguraatio/hae-urakan-bonus-lajien-nimet (fn [_ _] {})]
      (let [vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                      :hae-urakan-sanktiot-ja-bonukset
                      +kayttaja-jvh+
                      {:urakka-id urakka-id
                       :alku (pvm/->pvm "01.10.2026")
                       :loppu (pvm/->pvm "30.09.2027")})
            bonus (first (filter #(= lajin-koodi (:laji %)) vastaus))]
        (is (= "Bonuksen nimi puuttuu aktiivisesta bonusprofiilista" (:laji-nimi bonus)))))))

(deftest hae-urakan-sanktiot-ja-bonukset-nayttaa-puuttuvan-profiilinimen
  (let [urakka-id (hae-urakan-id-nimella "Sodankylän MHU 2026-2031")
        lajin-koodi :alihankkijatyytyvaisyyskyselybonus]
    (with-redefs [ls-bonus-konfiguraatio/hae-urakan-bonus-lajien-nimet
                  (fn [_ _] {lajin-koodi nil})]
      (let [vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                      :hae-urakan-sanktiot-ja-bonukset
                      +kayttaja-jvh+
                      {:urakka-id urakka-id
                       :alku (pvm/->pvm "01.10.2026")
                       :loppu (pvm/->pvm "30.09.2027")})
            bonus (first (filter #(= lajin-koodi (:laji %)) vastaus))]
        (is (= "Bonuksen nimi puuttuu aktiivisesta bonusprofiilista" (:laji-nimi bonus)))))))

(deftest bonusraportti-kayttaa-profiilinimea-ja-sailyttaa-yllapidon-bonuksen-nimen
  (let [raportti (laadunseuranta-tulosteet/sanktiot-ja-bonukset-raportti
                   (pvm/->pvm "01.10.2026")
                   (pvm/->pvm "30.09.2027")
                   "Sodankylän MHU 2026-2031"
                   false
                   #{:bonukset}
                   #{:bonukset}
                   [{:kasittelyaika (pvm/->pvm "15.10.2026")
                     :laji :alihankkijatyytyvaisyyskyselybonus
                     :laji-nimi "Profiilin bonusnimi"
                     :bonus true
                     :summa 1200.0}
                    {:kasittelyaika (pvm/->pvm "15.10.2026")
                     :laji :yllapidon_bonus
                     :bonus true
                     :summa 100.0}])
        lajien-nimet (mapv second (take 2 (get-in raportti [4 3])))]
      (is (= ["Profiilin bonusnimi" "Bonus"] lajien-nimet))))

(deftest hae-urakan-bonus-konfiguraatio-epaonnistuu-jos-profiileja-on-useita
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        toimenpideinstanssi-id (hae-toimenpideinstanssin-id-23150 urakka-id)
        integraatio-id (ffirst (q "SELECT id FROM kayttaja WHERE kayttajanimi = 'Integraatio'"))
        profiili-id (get-in (ls-bonus-konfiguraatio/hae-urakan-bonus-konfiguraatio
                              (:db jarjestelma)
                              +kayttaja-jvh+
                              {:urakka-id urakka-id
                               :hoitovuosi 1
                               :toimenpideinstanssi-id toimenpideinstanssi-id})
                      [:profiili :id])
        profiili (first (q-map (format "SELECT urakkatyyppi, hoitovuosi_alku, hoitovuosi_loppu, alkupvm, loppupvm FROM bonus_profiili WHERE id = %s" profiili-id)))]
    (try
      (jdbc/insert! (:db jarjestelma) :bonus_profiili
        {:nimi "iin-mhu-bonus-duplikaatti"
         :urakkatyyppi (:urakkatyyppi profiili)
         :hoitovuosi_alku (:hoitovuosi_alku profiili)
         :hoitovuosi_loppu (:hoitovuosi_loppu profiili)
         :alkupvm (:alkupvm profiili)
         :loppupvm (:loppupvm profiili)
         :aktiivinen true
         :luoja integraatio-id
         :muokkaaja integraatio-id})
      (is (thrown-with-msg? IllegalArgumentException
            #"Useita aktiivisia bonus-profiileja"
            (ls-bonus-konfiguraatio/hae-urakan-bonus-konfiguraatio
              (:db jarjestelma)
              +kayttaja-jvh+
              {:urakka-id urakka-id
               :hoitovuosi 1
               :toimenpideinstanssi-id toimenpideinstanssi-id})))
      (finally
        (u "DELETE FROM bonus_profiili WHERE nimi = 'iin-mhu-bonus-duplikaatti'")))))

(deftest hae-urakan-bonus-konfiguraatio-palauttaa-tyhjan-lajilistan-tuntemattomalla-toimenpideinstanssi-idlla
  ;; Olematon toimenpideinstanssi-id → t2-konteksti puuttuu → t2-koodi-rivit eivät vastaa
  ;; → tyhjä lajilista (ei poikkeus)
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        vastaus (ls-bonus-konfiguraatio/hae-urakan-bonus-konfiguraatio
                  (:db jarjestelma)
                  +kayttaja-jvh+
                  {:urakka-id urakka-id
                   :hoitovuosi 1
                   :toimenpideinstanssi-id 999999999})]
    (is (= [] (:bonus-lajit vastaus))
      "Tuntemattomalla toimenpideinstanssi-id:llä pitää palauttaa tyhjä lajilista")))

(deftest vaadi-sallittu-aktiivisessa-bonus-konfiguraatiossa-heittaa-paikallisen-ei-riveja-domain-virheen
  (try+
    (with-redefs [ls-bonus-konfiguraatio/hae-bonus-profiilin-rivit-kontekstissa-write-pathiin
                  (fn [_ _]
                    (throw+ {:type :bonus-kirjausvirhe
                             :virheet [{:koodi :bonus-kirjausvirhe/ei-riveja
                                        :viesti "Bonukselle ei löytynyt aktiivisesta bonusprofiilista rivejä valittuun toimenpideinstanssiin."}]
                             :bonus-kirjausvirhe {:koodi :bonus-kirjausvirhe/ei-riveja}}))]
      (ls-bonus-konfiguraatio/vaadi-sallittu-aktiivisessa-bonus-konfiguraatiossa
        nil
        {:urakka-id 36
         :hoitovuosi 1
         :toimenpideinstanssi-id 123
         :bonuslaji :asiakastyytyvaisyysbonus})
      (is false "Validaattorin pitäisi heittää domain-virhe, jos aktiivisessa profiilissa ei ole rivejä"))
    (catch [:type :bonus-kirjausvirhe] {:keys [virheet bonus-kirjausvirhe]}
      (is (= :bonus-kirjausvirhe/ei-riveja (:koodi (first virheet))))
      (is (= :bonus-kirjausvirhe/ei-riveja (:koodi bonus-kirjausvirhe)))
      (is (= "Bonukselle ei löytynyt aktiivisesta bonusprofiilista rivejä valittuun toimenpideinstanssiin."
             (:viesti (first virheet)))))))

(deftest vaadi-sallittu-aktiivisessa-bonus-konfiguraatiossa-hylkaa-manipuloidun-automaattisumman
  (with-redefs [ls-bonus-konfiguraatio/hae-bonus-profiilin-rivit-kontekstissa-write-pathiin
                (fn [_ _]
                  {:profiili {:id 7}
                   :rivit (vector
                            {:laji {:koodi :alihankkijatyytyvaisyyskyselybonus}
                             :profiilirivi {:summamaaritys {:summa-euroina 5000.00M
                                                            :maaritystapa "automaattinen"}}})})]
    (try+
      (ls-bonus-konfiguraatio/vaadi-sallittu-aktiivisessa-bonus-konfiguraatiossa
        nil {:urakka-id 36
             :hoitovuosi 1
             :toimenpideinstanssi-id 123
             :bonuslaji :alihankkijatyytyvaisyyskyselybonus
             :rahasumma 4321.0})
      (is false "Manipuloitu automaattisumma pitää hylätä")
      (catch [:type :bonus-kirjausvirhe] {:keys [bonus-kirjausvirhe]}
        (is (= :bonus-kirjausvirhe/profiilin-automaattinen-summa
               (:koodi bonus-kirjausvirhe)))))))

(deftest taydenna-kirjausrajoitukset-muuntaa-hoitovuoden-kalenterivuodeksi
  (let [kyselyparametrit (atom nil)
        rivit [{:laji {:koodi :asiakastyytyvaisyysbonus}
               :profiilirivi {:kirjausten-maksimimaara-hoitovuodessa 1}}]]
    (with-redefs [urakat/hae-urakan-alkuvuosi (fn [_ _] 2023)
                 bonus-konfig-q/laske-bonus-kirjaukset-hoitovuodessa
                 (fn [_ parametrit]
                   (reset! kyselyparametrit parametrit)
                   [{:maara 0}])]
      (#'ls-bonus-konfiguraatio/taydenna-kirjausrajoitukset nil 123 4 rivit))
    (is (= (pvm/hoitokauden-alkupvm 2026)
        (:hoitokauden-alkupvm @kyselyparametrit)))
    (is (= (pvm/hoitokauden-loppupvm 2027)
        (:hoitokauden-loppupvm @kyselyparametrit)))))

(deftest vaadi-sallittu-aktiivisessa-bonus-konfiguraatiossa-heittaa-paikallisen-ei-profiilia-domain-virheen
  (try+
    (with-redefs [ls-bonus-konfiguraatio/hae-bonus-profiilin-rivit-kontekstissa-write-pathiin
                  (fn [_ _]
                    (throw+ {:type :bonus-kirjausvirhe
                             :virheet [{:koodi :bonus-kirjausvirhe/ei-profiilia
                                        :viesti "Bonukselle ei löytynyt aktiivista bonusprofiilia annetussa kontekstissa."}]
                             :bonus-kirjausvirhe {:koodi :bonus-kirjausvirhe/ei-profiilia}}))]
      (ls-bonus-konfiguraatio/vaadi-sallittu-aktiivisessa-bonus-konfiguraatiossa
        nil
        {:urakka-id 36
         :hoitovuosi 1
         :toimenpideinstanssi-id 123
         :bonuslaji :asiakastyytyvaisyysbonus})
      (is false "Validaattorin pitäisi heittää domain-virhe, jos aktiivista profiilia ei löydy"))
    (catch [:type :bonus-kirjausvirhe] {:keys [virheet bonus-kirjausvirhe]}
      (is (= :bonus-kirjausvirhe/ei-profiilia (:koodi (first virheet))))
      (is (= :bonus-kirjausvirhe/ei-profiilia (:koodi bonus-kirjausvirhe))))))

(deftest vaadi-sallittu-aktiivisessa-bonus-konfiguraatiossa-heittaa-paikallisen-ei-yksiselitteinen-profiili-domain-virheen
  (try+
    (with-redefs [ls-bonus-konfiguraatio/hae-bonus-profiilin-rivit-kontekstissa-write-pathiin
                  (fn [_ _]
                    (throw+ {:type :bonus-kirjausvirhe
                             :virheet [{:koodi :bonus-kirjausvirhe/ei-yksiselitteinen-profiili
                                        :viesti "Bonukselle löytyi useita aktiivisia bonusprofiileja annetussa kontekstissa."}]
                             :bonus-kirjausvirhe {:koodi :bonus-kirjausvirhe/ei-yksiselitteinen-profiili}}))]
      (ls-bonus-konfiguraatio/vaadi-sallittu-aktiivisessa-bonus-konfiguraatiossa
        nil
        {:urakka-id 36
         :hoitovuosi 1
         :toimenpideinstanssi-id 123
         :bonuslaji :asiakastyytyvaisyysbonus})
      (is false "Validaattorin pitäisi heittää domain-virhe, jos aktiivisia profiileja löytyy useita"))
    (catch [:type :bonus-kirjausvirhe] {:keys [virheet bonus-kirjausvirhe]}
      (is (= :bonus-kirjausvirhe/ei-yksiselitteinen-profiili (:koodi (first virheet))))
      (is (= :bonus-kirjausvirhe/ei-yksiselitteinen-profiili (:koodi bonus-kirjausvirhe))))))

(deftest bonus-profiilin-lajin-esitystiedot-eivat-salli-kahta-rivia-samalle-lajille
  (let [integraatio-id (ffirst (q "SELECT id FROM kayttaja WHERE kayttajanimi = 'Integraatio'"))
        bonus-laji-id (ffirst (q "SELECT id FROM bonus_laji WHERE koodi = 'asiakastyytyvaisyysbonus'"))
        profiili-id (-> (jdbc/insert! (:db jarjestelma) :bonus_profiili
                          {:nimi "bonus-admin-ristiriita-nayttonimi-testi"
                           :urakkatyyppi "teiden-hoito"
                           :hoitovuosi_alku 1
                           :hoitovuosi_loppu 20
                           :alkupvm #inst "2025-10-01T00:00:00.000-00:00"
                           :loppupvm nil
                           :aktiivinen true
                           :luoja integraatio-id
                           :muokkaaja integraatio-id})
                      first
                      :id)]
    (try
      (u (str "INSERT INTO bonus_profiili_rivi (bonus_profiili_id, bonus_laji_id, toimenpiderajauksen_tyyppi, toimenpide_t2_koodi, jarjestys, aktiivinen, luoja, luotu, muokkaaja, muokattu) VALUES ("
           profiili-id ", "
           bonus-laji-id ", 't2-koodi', '23150', 1, TRUE, "
           integraatio-id ", CURRENT_TIMESTAMP, "
           integraatio-id ", CURRENT_TIMESTAMP)"))
      (u (str "INSERT INTO bonus_profiili_laji_esitystiedot (bonus_profiili_id, bonus_laji_id, nimi, luoja, luotu, muokkaaja, muokattu) VALUES ("
           profiili-id ", "
           bonus-laji-id ", 'Ensimmäinen nimi', "
           integraatio-id ", CURRENT_TIMESTAMP, "
           integraatio-id ", CURRENT_TIMESTAMP)"))
      (is (thrown? Exception
            (u (str "INSERT INTO bonus_profiili_laji_esitystiedot (bonus_profiili_id, bonus_laji_id, nimi, luoja, luotu, muokkaaja, muokattu) VALUES ("
                 profiili-id ", "
                 bonus-laji-id ", 'Toinen nimi', "
                 integraatio-id ", CURRENT_TIMESTAMP, "
                 integraatio-id ", CURRENT_TIMESTAMP)")))
        "Tietomallin pitää estää kaksi esitystietoriviä samalle profiili+laji-yhdistelmälle")
      (finally
        (u (str "DELETE FROM bonus_profiili_laji_esitystiedot WHERE bonus_profiili_id = " profiili-id))
        (u (str "DELETE FROM bonus_profiili_rivi WHERE bonus_profiili_id = " profiili-id))
        (u (str "DELETE FROM bonus_profiili WHERE id = " profiili-id))))))

(deftest hae-sanktio-profiilin-tiedot-admin-palauttaa-hierarkkisen-rakenteen
  (let [profiili-id (ffirst (q "SELECT id FROM sanktio_profiili WHERE nimi = 'teiden-hoito-2021-ja-uudemmat'"))
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-sanktio-profiilin-detalji-admin
                  +kayttaja-jvh+
                  {:sanktio-profiili-id profiili-id})
        urakka-konteksti (first (filter #(= :urakka (:soveltuvuuskonteksti %)) (:sisalto vastaus)))
        muistutuslaji (first (filter #(= :muistutus (:laji %)) (:lajit urakka-konteksti)))
        ensimmainen-rivi (first (:rivit muistutuslaji))]
    (is (= profiili-id (get-in vastaus [:profiili :id])))
    (is (string? (get-in vastaus [:profiili :yhteenveto])) "Profiilin yhteenvedon pitää tulla backendista valmiina")
    (is (= #{:urakka :laatupoikkeama}
           (into #{} (map :soveltuvuuskonteksti (:sisalto vastaus))))
      "Palautuksen pitää ryhmitellä sisältö vähintään soveltuvuuskontekstin mukaan")
    (is (= :muistutus (:laji muistutuslaji)) "Urakkakontekstin muistutuslajin pitää löytyä ryhmittelystä")
    (is (contains? ensimmainen-rivi :sanktiotyyppi) "Palautuksen alimman tason pitää olla profiilirivi eikä sisäinen join-tulos")
    (is (contains? (:sanktiotyyppi ensimmainen-rivi) :toimenpidekoodi) "Sanktiotyypin tarpeellinen tieto pitää tulla backendin palautuksessa")))

(deftest hae-sanktio-profiilin-tiedot-admin-jarjestaa-profiilirivit-jarjestyksen-mukaan
  (let [integraatio-id (ffirst (q "SELECT id FROM kayttaja WHERE kayttajanimi = 'Integraatio'"))
        laji-id (ffirst (q "SELECT id FROM sanktio_laji WHERE koodi = 'muistutus'"))
        sanktiotyyppi-13-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 13"))
        sanktiotyyppi-14-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 14"))
        profiili-id (-> (jdbc/insert! (:db jarjestelma) :sanktio_profiili
                          {:nimi "admin-jarjestys-testi"
                           :urakkatyyppi "teiden-hoito"
                           :hoitovuosi_alku 1
                           :hoitovuosi_loppu 20
                           :alkupvm #inst "2021-01-01T00:00:00.000-00:00"
                           :loppupvm nil
                           :aktiivinen true
                           :luoja integraatio-id
                           :muokkaaja integraatio-id})
                      first
                      :id)]
    (try
      (jdbc/insert! (:db jarjestelma) :sanktio_profiili_rivi
        {:sanktio_profiili_id profiili-id
         :sanktio_laji_id laji-id
         :sanktiotyyppi_id sanktiotyyppi-13-id
         :soveltuvuuskonteksti "urakka"
         :jarjestys 2
         :aktiivinen true
         :luoja integraatio-id
         :muokkaaja integraatio-id})
      (jdbc/insert! (:db jarjestelma) :sanktio_profiili_rivi
        {:sanktio_profiili_id profiili-id
         :sanktio_laji_id laji-id
         :sanktiotyyppi_id sanktiotyyppi-14-id
         :soveltuvuuskonteksti "urakka"
         :jarjestys 1
         :aktiivinen true
         :luoja integraatio-id
         :muokkaaja integraatio-id})
      (let [vastaus (ls-sanktio-konfiguraatio/hae-sanktio-profiilin-detalji-admin
                      (:db jarjestelma)
                      +kayttaja-jvh+
                      {:sanktio-profiili-id profiili-id})
            rivit (-> vastaus :sisalto first :lajit first :rivit)]
        (is (= [1 2] (mapv :jarjestys rivit))
          "Admin-palautuksen pitää käyttää profiilirivin liiketoimintajärjestystä, ei rivi-id:tä")
        (is (= [14 13] (mapv #(get-in % [:sanktiotyyppi :koodi]) rivit))
          "Sanktiotyypit pitää palauttaa jarjestys-kentän määräämässä järjestyksessä"))
      (finally
        (u (format "DELETE FROM sanktio_profiili_rivi WHERE sanktio_profiili_id = %s" profiili-id))
        (u (format "DELETE FROM sanktio_profiili WHERE id = %s" profiili-id))))))

(deftest hae-sanktio-profiilin-tiedot-admin-ei-palauta-tyhjalle-profiilille-nil-kontekstia
  (let [integraatio-id (ffirst (q "SELECT id FROM kayttaja WHERE kayttajanimi = 'Integraatio'"))
        profiili-id (-> (jdbc/insert! (:db jarjestelma) :sanktio_profiili
                          {:nimi "admin-tyhja-profiili-testi"
                           :urakkatyyppi "teiden-hoito"
                           :hoitovuosi_alku 1
                           :hoitovuosi_loppu 20
                           :alkupvm #inst "2021-01-01T00:00:00.000-00:00"
                           :loppupvm nil
                           :aktiivinen true
                           :luoja integraatio-id
                           :muokkaaja integraatio-id})
                      first
                      :id)]
    (try
      (let [vastaus (ls-sanktio-konfiguraatio/hae-sanktio-profiilin-detalji-admin
                      (:db jarjestelma)
                      +kayttaja-jvh+
                      {:sanktio-profiili-id profiili-id})]
        (is (= [] (:sisalto vastaus))
          "Tyhjän profiilin palautuksen sisällön pitää olla tyhjä lista, ei nil-kontekstia sisältävä rakenne"))
      (finally
        (u (format "DELETE FROM sanktio_profiili WHERE id = %s" profiili-id))))))

(deftest sanktio-profiilien-admin-rajapinnat-vaativat-hallinnan-luvun
  (let [profiili-id (ffirst (q "SELECT id FROM sanktio_profiili WHERE nimi = 'teiden-hoito-2021-ja-uudemmat'"))]
    (is (thrown-with-msg? Exception
          #"EiOikeutta"
          (kutsu-palvelua (:http-palvelin jarjestelma)
            :hae-sanktio-profiilit-admin
            +kayttaja-ulle+
            nil)))
    (is (thrown-with-msg? Exception
          #"EiOikeutta"
          (kutsu-palvelua (:http-palvelin jarjestelma)
            :hae-sanktio-profiilin-detalji-admin
            +kayttaja-ulle+
            {:sanktio-profiili-id profiili-id})))))

(deftest hae-sanktio-profiilin-tiedot-admin-palauttaa-rivin-metadatan
  (let [integraatio-id (ffirst (q "SELECT id FROM kayttaja WHERE kayttajanimi = 'Integraatio'"))
        laji-id (ffirst (q "SELECT id FROM sanktio_laji WHERE koodi = 'A'"))
        profiilirivin-sanktiotyyppi-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 0"))
        profiili-id (-> (jdbc/insert! (:db jarjestelma) :sanktio_profiili
                          {:nimi "admin-rivimetadata-testi"
                           :urakkatyyppi "teiden-hoito"
                           :hoitovuosi_alku 30
                           :hoitovuosi_loppu 30
                           :alkupvm #inst "2021-01-01T00:00:00.000-00:00"
                           :loppupvm nil
                           :aktiivinen true
                           :luoja integraatio-id
                           :muokkaaja integraatio-id})
                      first
                      :id)
        profiilirivi-id (-> (jdbc/insert! (:db jarjestelma) :sanktio_profiili_rivi
                              {:sanktio_profiili_id profiili-id
                               :sanktio_laji_id laji-id
                               :sanktiotyyppi_id profiilirivin-sanktiotyyppi-id
                               :soveltuvuuskonteksti "laatupoikkeama"
                               :jarjestys 1
                               :aktiivinen true
                               :voi_puolittaa_omailmoituksella true
                               :luoja integraatio-id
                               :muokkaaja integraatio-id})
                          first
                          :id)]
    (try
      (jdbc/insert! (:db jarjestelma) :sanktio_profiili_rivi_summamaaritys
        {:sanktio_profiili_rivi_id profiilirivi-id
         :maaritystapa "automaattinen"
         :summa_euroina 6000M
         :ohjeteksti "alkavalta viikolta"
         :jarjestys 1
         :luoja integraatio-id
         :muokkaaja integraatio-id})
      (jdbc/insert! (:db jarjestelma) :sanktio_profiili_rivi_summamaaritys
        {:sanktio_profiili_rivi_id profiilirivi-id
         :maaritystapa "automaattinen"
         :summa_euroina 12000M
         :jarjestys 2
         :luoja integraatio-id
         :muokkaaja integraatio-id})
      (jdbc/insert! (:db jarjestelma) :sanktio_profiili_rivi_summamaaritys
        {:sanktio_profiili_rivi_id profiilirivi-id
         :maaritystapa "manuaalinen"
         :summa_euroina nil
         :ohjeteksti "tai sopimuksen mukaan"
         :jarjestys 3
         :luoja integraatio-id
         :muokkaaja integraatio-id})
      (let [vastaus (ls-sanktio-konfiguraatio/hae-sanktio-profiilin-detalji-admin
                      (:db jarjestelma)
                      +kayttaja-jvh+
                      {:sanktio-profiili-id profiili-id})
            rivi (-> vastaus :sisalto first :lajit first :rivit first)]
        (is (= true (:voi-puolittaa-omailmoituksella rivi))
          "Admin-palautuksen pitää näyttää profiilirivin 50 % -sääntö")
        (is (= [{:maaritystapa :automaattinen
                 :summa-euroina 6000M
                 :ohjeteksti "alkavalta viikolta"
                 :jarjestys 1}
                {:maaritystapa :automaattinen
                 :summa-euroina 12000M
                 :ohjeteksti nil
                 :jarjestys 2}
                {:maaritystapa :manuaalinen
                 :summa-euroina nil
                 :ohjeteksti "tai sopimuksen mukaan"
                 :jarjestys 3}]
               (:summamaaritykset rivi))
          "Admin-palautuksen pitää näyttää profiilirivin summamääritykset myös ohjetekstin kanssa")
        (is (= [6000M 12000M] (:lukitut-summat rivi))
          "Admin-palautuksen pitää näyttää profiiliriviin kytketyt lukitut summat"))
      (finally
        (u (format "DELETE FROM sanktio_profiili_rivi_summamaaritys WHERE sanktio_profiili_rivi_id = %s" profiilirivi-id))
        (u (format "DELETE FROM sanktio_profiili_rivi WHERE id = %s" profiilirivi-id))
        (u (format "DELETE FROM sanktio_profiili WHERE id = %s" profiili-id))))))

(deftest hae-urakan-sanktio-konfiguraatio-palauttaa-rivin-metadatan
  (let [urakka-id (hae-iin-maanteiden-hoitourakan-2021-2026-id)
        integraatio-id (ffirst (q "SELECT id FROM kayttaja WHERE kayttajanimi = 'Integraatio'"))
        laji-id (ffirst (q "SELECT id FROM sanktio_laji WHERE koodi = 'A'"))
        profiilirivin-sanktiotyyppi-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 0"))
        profiili-id (-> (jdbc/insert! (:db jarjestelma) :sanktio_profiili
                          {:nimi "konfiguraatio-rivimetadata-testi"
                           :urakkatyyppi "teiden-hoito"
                           :hoitovuosi_alku 30
                           :hoitovuosi_loppu 30
                           :alkupvm #inst "2021-01-01T00:00:00.000-00:00"
                           :loppupvm nil
                           :aktiivinen true
                           :luoja integraatio-id
                           :muokkaaja integraatio-id})
                      first
                      :id)
        profiilirivi-id (-> (jdbc/insert! (:db jarjestelma) :sanktio_profiili_rivi
                              {:sanktio_profiili_id profiili-id
                               :sanktio_laji_id laji-id
                               :sanktiotyyppi_id profiilirivin-sanktiotyyppi-id
                               :soveltuvuuskonteksti "laatupoikkeama"
                               :jarjestys 1
                               :aktiivinen true
                               :voi_puolittaa_omailmoituksella true
                               :luoja integraatio-id
                               :muokkaaja integraatio-id})
                          first
                          :id)]
    (try
      (jdbc/insert! (:db jarjestelma) :sanktio_profiili_rivi_summamaaritys
        {:sanktio_profiili_rivi_id profiilirivi-id
         :maaritystapa "automaattinen"
         :summa_euroina 6000M
         :jarjestys 1
         :luoja integraatio-id
         :muokkaaja integraatio-id})
      (jdbc/insert! (:db jarjestelma) :sanktio_profiili_rivi_summamaaritys
        {:sanktio_profiili_rivi_id profiilirivi-id
         :maaritystapa "automaattinen"
         :summa_euroina 12000M
         :jarjestys 2
         :luoja integraatio-id
         :muokkaaja integraatio-id})
      (jdbc/insert! (:db jarjestelma) :sanktio_profiili_rivi_summamaaritys
        {:sanktio_profiili_rivi_id profiilirivi-id
         :maaritystapa "manuaalinen"
         :summa_euroina nil
         :ohjeteksti "tai sopimuksen mukaan"
         :jarjestys 3
         :luoja integraatio-id
         :muokkaaja integraatio-id})
      (let [vastaus (ls-sanktio-konfiguraatio/hae-urakan-sanktio-konfiguraatio
                      (:db jarjestelma)
                      +kayttaja-jvh+
                      {:urakka-id urakka-id
                       :hoitovuosi 30
                       :soveltuvuuskonteksti :laatupoikkeama})
            sanktiotyyppi (-> vastaus :sanktio-lajit first :sanktiotyypit first)]
        (is (= true (:voi-puolittaa-omailmoituksella sanktiotyyppi))
          "Konfiguraatiohaun pitää palauttaa profiilirivin 50 % -metadata sanktiotyypin yhteydessä")
        (is (= [{:maaritystapa :automaattinen
                 :summa-euroina 6000M
                 :ohjeteksti nil
                 :jarjestys 1}
                {:maaritystapa :automaattinen
                 :summa-euroina 12000M
                 :ohjeteksti nil
                 :jarjestys 2}
                {:maaritystapa :manuaalinen
                 :summa-euroina nil
                 :ohjeteksti "tai sopimuksen mukaan"
                 :jarjestys 3}]
               (:summamaaritykset sanktiotyyppi))
          "Konfiguraatiohaun pitää palauttaa summamääritykset myös sanktiotyypin yhteydessä")
        (is (= [6000M 12000M] (:lukitut-summat sanktiotyyppi))
          "Konfiguraatiohaun pitää palauttaa profiiliriviin sidotut lukitut summat sanktiotyypin yhteydessä"))
      (finally
        (u (format "DELETE FROM sanktio_profiili_rivi_summamaaritys WHERE sanktio_profiili_rivi_id = %s" profiilirivi-id))
        (u (format "DELETE FROM sanktio_profiili_rivi WHERE id = %s" profiilirivi-id))
        (u (format "DELETE FROM sanktio_profiili WHERE id = %s" profiili-id))))))

(deftest hae-sanktio-profiilin-tiedot-admin-palauttaa-seedatun-mhu2026-metadatan
  (let [profiili-id (ffirst (q "SELECT id FROM sanktio_profiili WHERE nimi = 'teiden-hoito-mhu2026'"))
        vastaus (when profiili-id
                  (ls-sanktio-konfiguraatio/hae-sanktio-profiilin-detalji-admin
                    (:db jarjestelma)
                    +kayttaja-jvh+
                    {:sanktio-profiili-id profiili-id}))
        kaikki-rivit (mapcat :rivit (mapcat :lajit (:sisalto vastaus)))
        metadataa-sisaltavat-rivit (filter #(or (:voi-puolittaa-omailmoituksella %)
                                              (seq (:lukitut-summat %)))
                                     kaikki-rivit)]
    (is profiili-id "Seedatyn MHU2026-profiilin pitää olla olemassa admin-testausta varten")
    (is (seq metadataa-sisaltavat-rivit)
      "Seedatusta MHU2026-profiilista pitää löytyä ainakin yksi rivi, jossa uusi metadata näkyy admin-näkymässä")))

(deftest hae-sanktio-profiilin-tiedot-admin-palauttaa-seedatut-mhu2026-lajikohtaiset-otsikot
  (let [profiili-id (ffirst (q "SELECT id FROM sanktio_profiili WHERE nimi = 'teiden-hoito-mhu2026'"))
        odotetut-otsikot (into {}
                           (map (juxt :laji_koodi :nimi))
                           (q-map (str "SELECT sl.koodi AS laji_koodi, splet.nimi\n"
                                    "  FROM sanktio_profiili_laji_esitystiedot splet\n"
                                    "       JOIN sanktio_laji sl ON sl.id = splet.sanktio_laji_id\n"
                                    " WHERE splet.sanktio_profiili_id = " profiili-id "\n"
                                    "   AND sl.koodi IN ('A', 'B', 'C')")))
        vastaus (when profiili-id
                  (ls-sanktio-konfiguraatio/hae-sanktio-profiilin-detalji-admin
                    (:db jarjestelma)
                    +kayttaja-jvh+
                    {:sanktio-profiili-id profiili-id}))
        urakka-konteksti (first (filter #(= :urakka (:soveltuvuuskonteksti %)) (:sisalto vastaus)))
        abc-lajit (filterv #(contains? #{:A :B :C} (:laji %)) (:lajit urakka-konteksti))]
    (is profiili-id "Seedatyn MHU2026-profiilin pitää olla olemassa lajikohtaisten otsikoiden testausta varten")
    (is (= #{"A" "B" "C"} (set (keys odotetut-otsikot)))
      "Seedatun MHU2026-profiilin pitää sisältää lajikohtaiset otsikot A/B/C-lajeille")
    (is (= #{:A :B :C} (set (map :laji abc-lajit)))
      "Admin-palautuksen pitää sisältää A/B/C-lajit MHU2026-profiilista")
    (doseq [laji abc-lajit]
      (let [laji-koodi (name (:laji laji))
            odotettu-nimi (get odotetut-otsikot laji-koodi)]
        (is (= odotettu-nimi (:nimi laji))
          (str "MHU2026-profiilin lajin " laji-koodi " pitää käyttää seedattua lajikohtaista otsikkoa"))
        (is (= true (:uudelleennimetty laji))
          (str "MHU2026-profiilin lajin " laji-koodi " pitää näkyä uudelleennimettynä"))
        (is (not= (:masterdatan-nimi laji) (:nimi laji))
          (str "MHU2026-profiilin lajin " laji-koodi " erillinen otsikko ei saa palautua masterdatan nimenä"))
        (is (= (str (:masterdatan-nimi laji) " -> " odotettu-nimi)
               (:uudelleennimeaminen laji))
          (str "MHU2026-profiilin lajin " laji-koodi " pitää palauttaa läpinäkyvä uudelleennimeäminen"))))))

(deftest hae-sanktio-profiilin-tiedot-admin-rajaa-mhu2026-laatupoikkeaman-vain-ryhmalajeihin
  (let [profiili-id (ffirst (q "SELECT id FROM sanktio_profiili WHERE nimi = 'teiden-hoito-mhu2026'"))
        vastaus (when profiili-id
                  (ls-sanktio-konfiguraatio/hae-sanktio-profiilin-detalji-admin
                    (:db jarjestelma)
                    +kayttaja-jvh+
                    {:sanktio-profiili-id profiili-id}))
        laatupoikkeama-konteksti (first (filter #(= :laatupoikkeama (:soveltuvuuskonteksti %)) (:sisalto vastaus)))
        lajit (mapv :laji (:lajit laatupoikkeama-konteksti))]
    (is profiili-id "Seedatyn MHU2026-profiilin pitää olla olemassa laatupoikkeama-testausta varten")
    (is (= [:muistutus :A :B :C] lajit)
      "MHU2026-profiilin laatupoikkeama-kontekstin pitää sisältää vain ryhmälajit nykyisen speksitiedon perusteella")))

(deftest hae-sanktio-profiilin-tiedot-admin-kayttaa-vanhemmissa-profiileissa-masterdatan-nimia
  (let [profiili-id (ffirst (q "SELECT id FROM sanktio_profiili WHERE nimi = 'teiden-hoito-2021-ja-uudemmat'"))
        vastaus (when profiili-id
                  (ls-sanktio-konfiguraatio/hae-sanktio-profiilin-detalji-admin
                    (:db jarjestelma)
                    +kayttaja-jvh+
                    {:sanktio-profiili-id profiili-id}))
        urakka-konteksti (first (filter #(= :urakka (:soveltuvuuskonteksti %)) (:sisalto vastaus)))
        abc-lajit (filterv #(contains? #{:A :B :C} (:laji %)) (:lajit urakka-konteksti))]
    (is profiili-id "Vertailtavan aiemman MHU21-24-profiilin pitää olla olemassa")
    (is (= #{:A :B :C} (set (map :laji abc-lajit)))
      "Vanhemman profiilin pitää palauttaa A/B/C-lajit ilman erillisiä otsikoita")
    (doseq [laji abc-lajit]
      (is (= (:masterdatan-nimi laji) (:nimi laji))
        (str "Vanhemman profiilin lajin " (name (:laji laji)) " pitää käyttää masterdatan nimeä"))
      (is (= false (:uudelleennimetty laji))
        (str "Vanhemman profiilin laji " (name (:laji laji)) " ei saa näkyä turhaan uudelleennimettynä"))
      (is (nil? (:uudelleennimeaminen laji))
        (str "Vanhemman profiilin laji " (name (:laji laji)) " ei saa palauttaa uudelleennimeämisen kuvausta")))))

(deftest hae-sanktio-profiilin-tiedot-admin-kayttaa-masterdatan-nimea-jos-esitystiedot-puuttuvat
  (let [integraatio-id (ffirst (q "SELECT id FROM kayttaja WHERE kayttajanimi = 'Integraatio'"))
        laji-id (ffirst (q "SELECT id FROM sanktio_laji WHERE koodi = 'A'"))
        sanktiotyyppi-id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 18"))
        profiili-id (-> (jdbc/insert! (:db jarjestelma) :sanktio_profiili
                          {:nimi "sanktio-admin-masterdata-nayttonimi-testi"
                           :urakkatyyppi "teiden-hoito"
                           :hoitovuosi_alku 1
                           :hoitovuosi_loppu 20
                           :alkupvm #inst "2026-10-01T00:00:00.000-00:00"
                           :loppupvm nil
                           :aktiivinen true
                           :luoja integraatio-id
                           :muokkaaja integraatio-id})
                      first
                      :id)]
    (try
      (jdbc/insert! (:db jarjestelma) :sanktio_profiili_rivi
        {:sanktio_profiili_id profiili-id
         :sanktio_laji_id laji-id
         :sanktiotyyppi_id sanktiotyyppi-id
         :soveltuvuuskonteksti "urakka"
         :jarjestys 1
         :aktiivinen true
         :luoja integraatio-id
         :muokkaaja integraatio-id})
      (let [vastaus (ls-sanktio-konfiguraatio/hae-sanktio-profiilin-detalji-admin
                      (:db jarjestelma)
                      +kayttaja-jvh+
                      {:sanktio-profiili-id profiili-id})
            laji (->> vastaus :sisalto first :lajit first)]
        (is (= "A-ryhmä (tehtäväkohtainen sanktio)" (:nimi laji))
          "Puuttuvat esitystiedot eivät saa ohittaa sanktio-lajin masterdatan nimeä")
        (is (= "A-ryhmä (tehtäväkohtainen sanktio)" (:masterdatan-nimi laji))
          "Jos esitystiedot puuttuvat, masterdatan nimen pitää näkyä erikseenkin oikein")
        (is (= false (:uudelleennimetty laji))
          "Puuttuvat esitystiedot eivät saa näkyä uudelleennimeämisenä")
        (is (nil? (:uudelleennimeaminen laji))
          "Uudelleennimeämisen kuvausta ei pidä muodostaa, jos esitystiedot puuttuvat"))
      (finally
        (u (str "DELETE FROM sanktio_profiili_rivi WHERE sanktio_profiili_id = " profiili-id))
        (u (str "DELETE FROM sanktio_profiili WHERE id = " profiili-id))))))

(deftest sanktio-profiilin-lajin-esitystiedot-eivat-salli-kahta-rivia-samalle-lajille
  (let [integraatio-id (ffirst (q "SELECT id FROM kayttaja WHERE kayttajanimi = 'Integraatio'"))
        laji-id (ffirst (q "SELECT id FROM sanktio_laji WHERE koodi = 'A'"))
        profiili-id (-> (jdbc/insert! (:db jarjestelma) :sanktio_profiili
                          {:nimi "sanktio-admin-ristiriita-nayttonimi-testi"
                           :urakkatyyppi "teiden-hoito"
                           :hoitovuosi_alku 1
                           :hoitovuosi_loppu 20
                           :alkupvm #inst "2026-10-01T00:00:00.000-00:00"
                           :loppupvm nil
                           :aktiivinen true
                           :luoja integraatio-id
                           :muokkaaja integraatio-id})
                      first
                      :id)]
    (try
      (u (str "INSERT INTO sanktio_profiili_laji_esitystiedot (sanktio_profiili_id, sanktio_laji_id, nimi, luoja, luotu, muokkaaja, muokattu) VALUES ("
           profiili-id ", "
           laji-id ", 'Ensimmäinen nimi', "
           integraatio-id ", CURRENT_TIMESTAMP, "
           integraatio-id ", CURRENT_TIMESTAMP)"))
      (is (thrown? Exception
            (u (str "INSERT INTO sanktio_profiili_laji_esitystiedot (sanktio_profiili_id, sanktio_laji_id, nimi, luoja, luotu, muokkaaja, muokattu) VALUES ("
                 profiili-id ", "
                 laji-id ", 'Toinen nimi', "
                 integraatio-id ", CURRENT_TIMESTAMP, "
                 integraatio-id ", CURRENT_TIMESTAMP)")))
        "Tietomallin pitää estää kaksi esitystietoriviä samalle profiili+laji-yhdistelmälle")
      (finally
        (u (str "DELETE FROM sanktio_profiili_laji_esitystiedot WHERE sanktio_profiili_id = " profiili-id))
        (u (str "DELETE FROM sanktio_profiili WHERE id = " profiili-id))))))

(deftest hae-sanktio-profiilin-tiedot-admin-palauttaa-seedatun-mhu2025-profiilin-ja-jarjestyksen
  (letfn [(lajit->yhteenveto [lajit]
            (mapv (fn [{:keys [laji rivit]}]
                    {:laji laji
                     :sanktiotyyppi-koodit (mapv #(get-in % [:sanktiotyyppi :koodi]) rivit)})
              lajit))
          (vastaus->yhteenveto [vastaus]
            (into {}
              (map (fn [{:keys [soveltuvuuskonteksti lajit]}]
                     [soveltuvuuskonteksti (lajit->yhteenveto lajit)]))
              (:sisalto vastaus)))
          (muodosta-odotettu-mhu25-yhteenveto [yhteenveto]
            (update yhteenveto :urakka
              (fn [lajit]
                (->> lajit
                  (remove #(contains? #{:testikeskiarvo-sanktio :laskutus_yli_laskutusrajan} (:laji %)))
                  (mapcat (fn [laji]
                            (if (= :pohjavesisuolan_ylitys (:laji laji))
                              [{:laji :laskutus_yli_laskutusrajan
                                :sanktiotyyppi-koodit [0]}
                               laji]
                              [laji])))
                  vec))))]
    (let [mhu21-24-profiili-id (ffirst (q "SELECT id FROM sanktio_profiili WHERE nimi = 'teiden-hoito-2021-ja-uudemmat'"))
          mhu25-profiili-id (ffirst (q "SELECT id FROM sanktio_profiili WHERE nimi = 'teiden-hoito-mhu2025'"))
          mhu21-24-vastaus (when mhu21-24-profiili-id
                             (ls-sanktio-konfiguraatio/hae-sanktio-profiilin-detalji-admin
                               (:db jarjestelma)
                               +kayttaja-jvh+
                               {:sanktio-profiili-id mhu21-24-profiili-id}))
          mhu25-vastaus (when mhu25-profiili-id
                          (ls-sanktio-konfiguraatio/hae-sanktio-profiilin-detalji-admin
                            (:db jarjestelma)
                            +kayttaja-jvh+
                            {:sanktio-profiili-id mhu25-profiili-id}))
          mhu21-24-yhteenveto (vastaus->yhteenveto mhu21-24-vastaus)
          mhu25-yhteenveto (vastaus->yhteenveto mhu25-vastaus)
          odotettu-mhu25-yhteenveto (muodosta-odotettu-mhu25-yhteenveto mhu21-24-yhteenveto)
          mhu25-urakka-konteksti (first (filter #(= :urakka (:soveltuvuuskonteksti %)) (:sisalto mhu25-vastaus)))
          mhu25-laatupoikkeama-konteksti (first (filter #(= :laatupoikkeama (:soveltuvuuskonteksti %)) (:sisalto mhu25-vastaus)))
          mhu25-c-rivit (first (filter #(= :C (:laji %)) (:lajit mhu25-urakka-konteksti)))
          laskutus-laji (first (filter #(= :laskutus_yli_laskutusrajan (:laji %)) (:lajit mhu25-urakka-konteksti)))]
      (is mhu21-24-profiili-id "Vertailun pohjana käytettävän MHU21-24-profiilin pitää olla olemassa")
      (is mhu25-profiili-id "Seedatyn MHU2025-profiilin pitää olla olemassa admin-testausta varten")
      (is (= odotettu-mhu25-yhteenveto mhu25-yhteenveto)
        "MHU25-profiilin koko admin-palautuksen pitää vastata MHU21-24-profiilia ja sisältää lisäksi laskutusrajalaji vain urakkakontekstissa")
      (is (= [0] (mapv #(get-in % [:sanktiotyyppi :koodi]) (:rivit laskutus-laji)))
        "MHU25-profiilin laskutusrajalajin pitää käyttää koodi-0-sanktiotyyppiä")
      (is (= [8 9 10 12 11]
             (mapv #(get-in % [:sanktiotyyppi :koodi]) (:rivit mhu25-c-rivit)))
        "MHU19-25 C-ryhmän sanktiot pitää näyttää määrätyssä järjestyksessä")
      (is (not-any? #(= :testikeskiarvo-sanktio (:laji %)) (:lajit mhu25-urakka-konteksti))
        "MHU25-profiilin urakka-kontekstissa ei pidä olla testikeskiarvo-sanktiota")
      (is (not-any? #(= :laskutus_yli_laskutusrajan (:laji %)) (:lajit mhu25-laatupoikkeama-konteksti))
        "MHU25-profiilin laatupoikkeama-kontekstissa ei pidä olla laskutusrajalajia"))))

(deftest hae-sanktio-profiilin-tiedot-admin-palauttaa-mhu2026-lajit-speksin-mukaisessa-jarjestyksessa
  (let [profiili-id (ffirst (q "SELECT id FROM sanktio_profiili WHERE nimi = 'teiden-hoito-mhu2026'"))
        vastaus (when profiili-id
                  (ls-sanktio-konfiguraatio/hae-sanktio-profiilin-detalji-admin
                    (:db jarjestelma)
                    +kayttaja-jvh+
                    {:sanktio-profiili-id profiili-id}))
        urakka-konteksti (first (filter #(= :urakka (:soveltuvuuskonteksti %)) (:sisalto vastaus)))]
    (is profiili-id "Seedatyn MHU2026-profiilin pitää olla olemassa järjestystestausta varten")
    (is (= [:muistutus :A :B :C
            :tyon_tekematta_jattaminen
            :asiakirjamerkintojen_paikkansa_pitamattomyys
            :muu_sopimuksen_vastainen_toiminta
            :vastuuhenkilon_vaihto
            :vastuuhenkilon_tenttipistemaara_alentuminen
            :laskutus_yli_laskutusrajan
            :laskutus_ilman_laskutuskelpoisuutta
            :pohjavesisuolan_ylitys
            :talvisuolan_kokonaiskayton_ylitys
            :arvonvahennyssanktio]
           (mapv :laji (:lajit urakka-konteksti)))
      "MHU2026-lajien pitää ryhmitellä C-, vastuuhenkilö-, laskutus- ja suolalajit oikein")))

(deftest vaadi-talvisuolan-ylitys-ehto
  (let [urakan-tiedot {:loppupvm (pvm/->pvm "30.09.2026")}]
    (is (nil? (ls/vaadi-talvisuolan-ylitys-ehto urakan-tiedot (pvm/->pvm "15.09.2026"))))
    (is (nil? (ls/vaadi-talvisuolan-ylitys-ehto urakan-tiedot (pvm/->pvm "15.10.2025"))))
    (is (thrown? SecurityException (ls/vaadi-talvisuolan-ylitys-ehto urakan-tiedot (pvm/->pvm "15.09.2022"))))
    (is (thrown? SecurityException (ls/vaadi-talvisuolan-ylitys-ehto urakan-tiedot (pvm/->pvm "15.10.2026"))))))


(deftest suorasanktio-talvisuolan-ylitys-toimii
  (let [urakka-id (hae-urakan-id-nimella "Kittilän MHU 2025-2030")
        perustelu "testaus-perustelu"
        perintapvm (pvm/->pvm-aika "2.6.2030 22:00:00")
        sanktio {:suorasanktio true
                 :laji :talvisuolan_ylitys
                 :tyyppi {:id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 7;"))}
                 :summa 5000
                 :perintapvm perintapvm}
        laatupoikeama {:tekijanimi "testaus-tekija"
                       :paatos {:paatos "sanktio"
                                :kasittelyaika (pvm/->pvm-aika "2.6.2030 22:00:00")
                                :kasittelytapa :kommentit
                                :perustelu perustelu}
                       :aika (pvm/->pvm-aika "2.6.2030 08:00:00")
                       :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "01.10.2029")
        hk-loppupvm (pvm/->pvm "30.09.2030")]
    (testing "Talvisuolan ylitys -sanktio saadaan tallennettua"
      (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                         +kayttaja-jvh+ sanktio laatupoikeama hk-alkupvm hk-loppupvm)]
        (is (number? sanktio-id) "Sanktion id:n tulee olla numero")))))


(deftest suorasanktio-talvisuolan-ylitys-ei-toimi
  (let [urakka-id (hae-urakan-id-nimella "Kittilän MHU 2025-2030")
        perustelu "testaus-perustelu"
        perintapvm (pvm/->pvm-aika "2.6.2028 22:00:00")
        sanktio {:suorasanktio true
                 :laji :talvisuolan_ylitys
                 :tyyppi {:id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 7;"))}
                 :summa 5000
                 :perintapvm perintapvm}
        laatupoikeama {:tekijanimi "testaus-tekija"
                       :paatos {:paatos "sanktio"
                                :kasittelyaika (pvm/->pvm-aika "1.6.2028 22:00:00")
                                :kasittelytapa :kommentit
                                :perustelu perustelu}
                       :aika (pvm/->pvm-aika "01.6.2029 08:00:00")
                       :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "01.10.2029")
        hk-loppupvm (pvm/->pvm "30.09.2030")]
    (testing "Talvisuolan ylitys antaa virheen vääränä hoitovuotena"
      (is (thrown? SecurityException (palvelukutsu-tallenna-suorasanktio
                                       +kayttaja-jvh+ sanktio laatupoikeama hk-alkupvm hk-loppupvm))
        "Sanktion tallennus ei onnistu"))))

(deftest suorasanktio-laskutusrajan-ylitys-toimii
  (let [urakka-id (hae-urakan-id-nimella "Kittilän MHU 2025-2030")
        perustelu "ylityksen-perustelu"
        perintapvm (pvm/->pvm-aika "2.6.2030 22:00:00")
        laskutusrajan-ylitys 12345.60M
        sanktio {:suorasanktio true
                 :laji :laskutus_yli_laskutusrajan
                 :tyyppi {:id (ffirst (q "SELECT id FROM sanktiotyyppi WHERE koodi = 0;"))}
                 ;; Profiilin syöteavain on laskutusrajan ylitys; summa tulee palvelimelta.
                 :laskettava-syote laskutusrajan-ylitys
                 ;; Asiakkaan lähettämä summa ei saa ohittaa profiilin laskentaa.
                 :summa 1
                 :perintapvm perintapvm}
        laatupoikeama {:tekijanimi "testaus-tekija"
                       :paatos {:paatos "sanktio"
                                :kasittelyaika (pvm/->pvm-aika "2.6.2030 22:00:00")
                                :kasittelytapa :kommentit
                                :perustelu perustelu}
                       :aika (pvm/->pvm-aika "2.6.2030 08:00:00")
                       :urakka urakka-id}
        hk-alkupvm (pvm/->pvm "01.10.2029")
        hk-loppupvm (pvm/->pvm "30.09.2030")]
    (testing "Laskutusrajan ylitys -sanktio saadaan tallennettua"
      (let [sanktio-id (palvelukutsu-tallenna-suorasanktio
                         +kayttaja-jvh+ sanktio laatupoikeama hk-alkupvm hk-loppupvm)
            sanktiot-ja-bonukset (kutsu-palvelua (:http-palvelin jarjestelma)
                                   :hae-urakan-sanktiot-ja-bonukset +kayttaja-jvh+ {:urakka-id urakka-id
                                                                                    :alku hk-alkupvm
                                                                                    :loppu hk-loppupvm})
            lisatty-sanktio (first (filter #(= sanktio-id (:id %)) sanktiot-ja-bonukset))]
        (is (number? sanktio-id) "Sanktion id:n tulee olla numero")
        (is (zero? (compare -2469.12M (:summa lisatty-sanktio)))
          "Palvelin laskee sanktion summaksi 20 prosenttia profiilin syötteestä")
        (is (zero? (compare laskutusrajan-ylitys
                             (get-in lisatty-sanktio [:laskennan-syote :syote])))
          "Profiilin laskennan syöte tallentuu snapshotiin")))))
