(ns harja.palvelin.palvelut.hallinta.ajastukset-palvelu-test
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is use-fixtures]]
            [cheshire.core :as cheshire]
            [com.stuartsierra.component :as component]
            [harja.kyselyt.ajastetut-tehtavat-kyselyt :as ajastetut-tehtavat-kyselyt]
            [harja.domain.tieturvallisuuspeitto :as peitto-domain]
            [harja.kyselyt.tieturvallisuuspeitto-kyselyt :as tieturvallisuuspeitto-kyselyt]
            [harja.palvelin.ajastetut-tehtavat.tieturvallisuuspeitto :as tieturvallisuuspeitto]
            [harja.palvelin.asetukset :as asetukset]
            [harja.palvelin.tyokalut.jatkuva-ajo :as jatkuva-ajo]
            [harja.palvelin.tyokalut.lukot :as lukitus]
            [harja.palvelin.komponentit.tietokanta :as tietokanta]
            [harja.palvelin.palvelut.hallinta.ajastukset-palvelu :as ajastukset-palvelu]
            [harja.testi :refer [+kayttaja-jvh+
                                 +kayttaja-urakan-vastuuhenkilo+
                                 hae-urakan-id-nimella
                                 jarjestelma
                                 kutsu-palvelua
                                 pudota-ja-luo-testitietokanta-templatesta
                                 q-map
                                 testi-http-palvelin
                                 testitietokanta
                                 u]]))

(def peitto-sql-parametrit
  {:peittolaskennan_alkuvuosi peitto-domain/+peittolaskennan-alkuvuosi+
   :peittolaskennan_kayttoonottopaiva peitto-domain/+peittolaskennan-kayttoonottopaiva+})

(defn jarjestelma-fixture [testit]
  (pudota-ja-luo-testitietokanta-templatesta)
  (alter-var-root
    #'jarjestelma
    (fn [_]
      (component/start
        (component/system-map
          :db (tietokanta/luo-tietokanta testitietokanta)
          :http-palvelin (testi-http-palvelin)
          :ajastukset-hallinta (component/using
                                 (ajastukset-palvelu/->AjastuksetHallinta)
                                 [:http-palvelin :db])))))
  (testit)
  (alter-var-root #'jarjestelma component/stop))

(use-fixtures :once jarjestelma-fixture)

(deftest jatkuva-ajo-ilman-lokirajausta-tallentuu-oikeaan-tietokantaan
  (let [db (:db jarjestelma)
        lukon-tunniste "testi_ilman_lokirajausta"
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "siirra_toteumat_analytiikalle"
                   :suoritustapa :yoajo
                   :maksimikesto-sekunteina 60
                   :rajaus {}})
        adapteri {:lukon-tunniste lukon-tunniste
                  :lukon-vanhenemisaika-sekunteina 180
                  :hae-tyot (fn [_ _] [])
                  :kasittele-tyo (fn [_ _] nil)}
        rivi (first (do
                      (jatkuva-ajo/aja! db aloitus adapteri)
                      (ajastetut-tehtavat-kyselyt/hae-viimeisin-jatkuva-ajo
                        db {:tyyppi "siirra_toteumat_analytiikalle"
                            :lukon_tunniste lukon-tunniste
                            :lukon_vanhenemisaika 180})))
        lokirajaus (first (q-map "SELECT urakka, elinvoimakeskus, hoitokauden_alkuvuosi "
                            "FROM ajastetut_tehtavat WHERE id = " (:id rivi)))]
    (is (= "valmis" (:tila rivi)))
    (is (= {:urakka nil :elinvoimakeskus nil :hoitokauden_alkuvuosi nil} lokirajaus))
    (let [ennen (:id rivi)]
      (doseq [lokirajaus [{:urakka_id "1" :evk_id nil :hoitokauden_alkuvuosi nil}
                          {:tyyppi "ylikirjoitus" :urakka_id nil
                           :evk_id nil :hoitokauden_alkuvuosi nil}
                          [:ei-map]]]
        (let [virhe (try
                      (jatkuva-ajo/aja!
                        db aloitus
                        (assoc adapteri :muunna-lokin-rajaus (fn [_] lokirajaus)))
                      nil
                      (catch clojure.lang.ExceptionInfo e e))]
          (is virhe)
          (is (:kentta (ex-data virhe)))
          (is (:odotettu (ex-data virhe)))
          (is (:todellinen-tyyppi (ex-data virhe)))))
      (is (= ennen
             (:id (first (ajastetut-tehtavat-kyselyt/hae-viimeisin-jatkuva-ajo
                           db {:tyyppi "siirra_toteumat_analytiikalle"
                               :lukon_tunniste lukon-tunniste
                               :lukon_vanhenemisaika 180}))))))))

(deftest ajotiedot-ovat-hallinnan-kaytettavissa
  (let [vastaus (kutsu-palvelua
                  (:http-palvelin jarjestelma)
                  :hae-tieturvallisuuspeiton-ajotiedot
                  +kayttaja-jvh+
                  {:laskettavat? true})]
    (is (seq (:urakat vastaus)))
    (is (= tieturvallisuuspeitto/+oletus-erankoko+
           (:oletus-erankoko vastaus)))
    (is (nat-int? (:laskettavia-yhteensa vastaus)))
    (is (contains? vastaus :viimeisin-yritys))
    (is (contains? vastaus :viimeisin-onnistunut))))

(deftest ajotiedot-eivat-laske-laskettavia-jaksoja-ilman-pyyntoa
  (doseq [kysely [{} {:laskettavat? false}]]
    (let [vastaus (kutsu-palvelua
                    (:http-palvelin jarjestelma)
                    :hae-tieturvallisuuspeiton-ajotiedot
                    +kayttaja-jvh+
                    kysely)]
      (is (seq (:urakat vastaus)))
      (is (not (contains? vastaus :laskettavia-yhteensa))))))

(deftest ajotietojen-kysely-hylkaa-virheellisen-laskettavat-arvon
  (is (thrown?
        Exception
        (kutsu-palvelua
          (:http-palvelin jarjestelma)
          :hae-tieturvallisuuspeiton-ajotiedot
          +kayttaja-jvh+
          {:laskettavat? "kyllä"}))))

(deftest ajotietoja-ei-saa-ilman-oikeutta
  (let [urakka-id (hae-urakan-id-nimella "POP MHU Kajaani 2025-2030")]
    (is (thrown?
          Exception
          (kutsu-palvelua
            (:http-palvelin jarjestelma)
            :hae-tieturvallisuuspeiton-ajotiedot
            +kayttaja-urakan-vastuuhenkilo+
            {})))
    (is (thrown?
          Exception
          (kutsu-palvelua
            (:http-palvelin jarjestelma)
            :aja-tieturvallisuuspeitto
            +kayttaja-urakan-vastuuhenkilo+
            {:urakka-id urakka-id
             :hoitokauden-alkuvuosi 2025})))
    (is (thrown?
          Exception
          (kutsu-palvelua
            (:http-palvelin jarjestelma)
            :aja-tieturvallisuuspeiton-historiataytto
            +kayttaja-urakan-vastuuhenkilo+
            {:kohde :urakka
             :urakka-id urakka-id
             :maksimikesto-sekunteina 600})))
    (is (thrown?
          Exception
          (kutsu-palvelua
            (:http-palvelin jarjestelma)
            :pysayta-tieturvallisuuspeiton-historiataytto
            +kayttaja-urakan-vastuuhenkilo+
            {})))))

(deftest rajattu-ajo-palauttaa-kasitellyn-maaran
  (let [urakka-id (hae-urakan-id-nimella "POP MHU Kajaani 2025-2030")
        rajaus {:urakka-id urakka-id
                :hoitokauden-alkuvuosi 2025
                :erankoko 10}]
    (with-redefs [tieturvallisuuspeitto/aja-tieturvallisuuspeitto
                  (fn [_db saatu-rajaus]
                    (is (= rajaus saatu-rajaus))
                    {:tila :ok :kasitelty-maara 1})]
      (is (= {:tila :ok :kasitelty-maara 1}
             (kutsu-palvelua
               (:http-palvelin jarjestelma)
               :aja-tieturvallisuuspeitto
               +kayttaja-jvh+
               rajaus))))))

(deftest virheellinen-erankoko-estetaan
  (let [urakka-id (hae-urakan-id-nimella "POP MHU Kajaani 2025-2030")]
    (is (thrown?
          Exception
          (kutsu-palvelua
            (:http-palvelin jarjestelma)
            :aja-tieturvallisuuspeitto
            +kayttaja-jvh+
            {:urakka-id urakka-id
             :hoitokauden-alkuvuosi 2025
             :erankoko -1})))))

(deftest ajon-rajaus-validoidaan-ennen-tietokantahakua-ja-ajoa
  (let [haut (atom 0)
        ajot (atom [])
        rivi {:urakka-id 7 :urakka-nimi "Testiurakka" :evk-id 8
              :evk-nimi "Testialue" :hoitokauden-alkuvuosi 2023}
        rajaus {:urakka-id 7 :hoitokauden-alkuvuosi 2023 :erankoko 1000}]
    (with-redefs [tieturvallisuuspeitto-kyselyt/hae-ajon-rajaukset
                  (fn [& _] (swap! haut inc) [rivi])
                  tieturvallisuuspeitto/aja-tieturvallisuuspeitto
                  (fn [_db saatu-rajaus]
                    (swap! ajot conj saatu-rajaus)
                    {:tila :ok :kasitelty-maara 1})]
      (doseq [virheellinen [{:urakka-id {:id 7}}
                            {:urakka-id 7 :erankoko 1001}]]
        (is (thrown? Exception
              (kutsu-palvelua (:http-palvelin jarjestelma)
                :aja-tieturvallisuuspeitto +kayttaja-jvh+ virheellinen))))
      (is (zero? @haut))
      (is (empty? @ajot))
      (is (= {:tila :ok :kasitelty-maara 1}
             (kutsu-palvelua (:http-palvelin jarjestelma)
               :aja-tieturvallisuuspeitto +kayttaja-jvh+ rajaus)))
      (is (= [rajaus] @ajot))
      (is (thrown? Exception
            (kutsu-palvelua (:http-palvelin jarjestelma)
              :aja-tieturvallisuuspeitto +kayttaja-jvh+
              (assoc rajaus :evk-id 9))))
      (is (= [rajaus] @ajot)))))

(deftest onnistuneen-ajon-tiedot-palautuvat-lokin-haussa
  (let [urakka-id (hae-urakan-id-nimella "POP MHU Kajaani 2025-2030")
        rajaus {:urakka-id urakka-id :hoitokauden-alkuvuosi 2025}]
    (u "DELETE FROM ajastetut_tehtavat
         WHERE tyyppi = 'tieturvallisuuspeiton_paivitys'")
    (try
      (with-redefs [tieturvallisuuspeitto/laske-laskettavat-jaksot
                    (fn [& _] 0)]
        (kutsu-palvelua
          (:http-palvelin jarjestelma)
          :aja-tieturvallisuuspeitto
          +kayttaja-jvh+
          rajaus))
      (let [vastaus (kutsu-palvelua
                      (:http-palvelin jarjestelma)
                      :hae-tieturvallisuuspeiton-ajotiedot
                      +kayttaja-jvh+
                      {})]
        (is (= 0 (get-in vastaus [:viimeisin-onnistunut :kasitelty-maara])))
        (is (true? (get-in vastaus [:viimeisin-yritys :onnistunut]))))
      (finally
        (u "DELETE FROM ajastetut_tehtavat
             WHERE tyyppi = 'tieturvallisuuspeiton_paivitys'")))))

(deftest keskeytynyt-ajo-ei-jaata-kaynnissa-tilaan
  (u "DELETE FROM ajastetut_tehtavat
       WHERE tyyppi = 'tieturvallisuuspeiton_paivitys'")
  (try
    (u "INSERT INTO ajastetut_tehtavat
         (tyyppi, onnistunut, luotu, kaynnistetty)
       VALUES
         ('tieturvallisuuspeiton_paivitys', NULL, NOW(), NOW())")
    (let [vastaus (kutsu-palvelua
                    (:http-palvelin jarjestelma)
                    :hae-tieturvallisuuspeiton-ajotiedot
                    +kayttaja-jvh+
                    {})]
      (is (false? (get-in vastaus [:viimeisin-yritys :onnistunut])))
      (is (= "Tieturvallisuuspeiton päivitys epäonnistui. Tarkista palvelinloki."
             (get-in vastaus [:viimeisin-yritys :virheviesti]))))
    (finally
      (u "DELETE FROM ajastetut_tehtavat
           WHERE tyyppi = 'tieturvallisuuspeiton_paivitys'"))))

(deftest virheellinen-rajaus-estetaan
  (is (thrown?
        Exception
        (kutsu-palvelua
          (:http-palvelin jarjestelma)
          :aja-tieturvallisuuspeitto
          +kayttaja-jvh+
          {:urakka-id 2147483647 :hoitokauden-alkuvuosi 2025}))))

(deftest ajovirhe-ei-palauta-teknista-virhetta
  (let [urakka-id (hae-urakan-id-nimella "POP MHU Kajaani 2025-2030")]
    (with-redefs [tieturvallisuuspeitto/aja-tieturvallisuuspeitto
                  (fn [& _] (throw (Exception. "yhteystiedot salaisuudella")))]
      (let [vastaus (kutsu-palvelua
                      (:http-palvelin jarjestelma)
                      :aja-tieturvallisuuspeitto
                      +kayttaja-jvh+
                      {:urakka-id urakka-id
                       :hoitokauden-alkuvuosi 2025})]
        (is (= :virhe (:tila vastaus)))
        (is (not-any? #(= "yhteystiedot" %) (keys vastaus)))
        (is (not (re-find #"salaisuudella" (str vastaus))))))))

(deftest historiataytto-kaynnistyy-hallintapalvelusta
  (let [evk-id (:evk-id
                (first
                  (tieturvallisuuspeitto-kyselyt/hae-ajon-rajaukset
                    (:db jarjestelma) peitto-sql-parametrit)))
        rajaus {:kohde :elinvoimakeskus
                :evk-id evk-id
                :maksimikesto-sekunteina 600}]
    (with-redefs [tieturvallisuuspeitto/aja-tieturvallisuuspeiton-historiataytto
                  (fn [_db saatu-rajaus ilmoita-aloituksesta!]
                    (is (= rajaus saatu-rajaus))
                    (ilmoita-aloituksesta!)
                    {:tila :budjetti-taynna
                     :kasitelty-maara 5})]
      (is (= {:tila :aloitettu}
             (kutsu-palvelua
               (:http-palvelin jarjestelma)
               :aja-tieturvallisuuspeiton-historiataytto
               +kayttaja-jvh+
               rajaus))))))

(deftest historiatayton-kaynnistys-ei-odota-ajon-valmistumista
  (let [evk-id (:evk-id
                (first
                  (tieturvallisuuspeitto-kyselyt/hae-ajon-rajaukset
                    (:db jarjestelma) peitto-sql-parametrit)))
        rajaus {:kohde :elinvoimakeskus
                :evk-id evk-id
                :maksimikesto-sekunteina 600}
        tyo-kaynnistetty (promise)
        vapauta-tyo (promise)]
    (with-redefs
      [tieturvallisuuspeitto/aja-tieturvallisuuspeiton-historiataytto
       (fn [_db saatu-rajaus ilmoita-aloituksesta!]
         (is (= rajaus saatu-rajaus))
         (deliver tyo-kaynnistetty true)
         (ilmoita-aloituksesta!)
         @vapauta-tyo
         {:tila :valmis})]
      (let [palvelukutsu
            (future
              (kutsu-palvelua
                (:http-palvelin jarjestelma)
                :aja-tieturvallisuuspeiton-historiataytto
                +kayttaja-jvh+
                rajaus))]
        (try
          (is (= {:tila :aloitettu}
                 (deref palvelukutsu 500 ::aikakatkaistiin)))
          (is (true? (deref tyo-kaynnistetty 500 false)))
          (finally
            (deliver vapauta-tyo true)
            (deref palvelukutsu 1000 nil)))))))

(deftest historiataytto-hylkaa-kaksiselitteisen-rajauksen
  (is (thrown?
        Exception
        (kutsu-palvelua
          (:http-palvelin jarjestelma)
          :aja-tieturvallisuuspeiton-historiataytto
          +kayttaja-jvh+
          {:kohde :kaikki
           :urakka-id 10
           :maksimikesto-sekunteina 600}))))

(deftest historiatayton-pysaytys-kohdistuu-viimeiseen-aktiiviseen-ajoon
  (let [pysaytetty-id (atom nil)]
    (with-redefs
      [ajastetut-tehtavat-kyselyt/hae-viimeisin-jatkuva-ajo
       (fn [& _]
         [{:id 55
           :tila "kaynnissa"
           :kaynnistetty (java.util.Date.)
           :valmistunut nil
           :kasitelty-maara 2
           :maksimikesto-sekunteina 600
           :onnistunut nil
           :rajaus {:kohde "kaikki"}
           :virhe-tiedot nil
           :mittaus nil}])
       ajastetut-tehtavat-kyselyt/pyyda-jatkuvan-ajon-pysaytysta!
       (fn [_db {:keys [id]}]
         (reset! pysaytetty-id id)
         1)]
      (is (= {:tila :pysaytys-pyydetty}
             (kutsu-palvelua
               (:http-palvelin jarjestelma)
               :pysayta-tieturvallisuuspeiton-historiataytto
               +kayttaja-jvh+
               {})))
      (is (= 55 @pysaytetty-id)))))

(deftest ajohistoria-nayttaa-aiemmat-urakkakohtaiset-ajot-uusin-ensin
  (let [urakka-id (hae-urakan-id-nimella "Oulun MHU 2019-2024")
        tyyppi "tieturvallisuuspeiton_historiataytto"]
    (u "DELETE FROM ajastetut_tehtavat WHERE tyyppi = 'tieturvallisuuspeiton_historiataytto'")
    (try
      (doseq [[vuosi tila] [[(inc peitto-domain/+peittolaskennan-alkuvuosi+) "valmis"]
                            [(+ 2 peitto-domain/+peittolaskennan-alkuvuosi+) "pysaytetty"]]]
        (u (str "INSERT INTO ajastetut_tehtavat
                  (tyyppi, luotu, kaynnistetty, valmistunut, tila, suoritustapa,
                   maksimikesto_sekunteina, rajaus, urakka, hoitokauden_alkuvuosi,
                   kasitelty_maara, onnistunut)
                VALUES ('" tyyppi "', NOW(), NOW(), NOW(), '" tila "', 'historiataytto',
                        600, '{\"kohde\":\"urakka\",\"taukokerroin\":2}'::jsonb, "
             urakka-id ", " vuosi ", 3, TRUE)")))
      (let [historia (:historiataytto-ajohistoria
                      (kutsu-palvelua
                        (:http-palvelin jarjestelma)
                        :hae-tieturvallisuuspeiton-ajotiedot
                        +kayttaja-jvh+
                        {}))]
        (is (= [(+ 2 peitto-domain/+peittolaskennan-alkuvuosi+)
                (inc peitto-domain/+peittolaskennan-alkuvuosi+)]
               (mapv :hoitokauden-alkuvuosi historia)))
        (is (= ["pysaytetty" "valmis"] (mapv :tila historia)))
        (is (every? (comp seq :urakka-nimi) historia))
        (is (= 2 (get-in (first historia) [:rajaus :taukokerroin]))))
      (finally
        (u "DELETE FROM ajastetut_tehtavat WHERE tyyppi = 'tieturvallisuuspeiton_historiataytto'")))))

(defn- hae-kattavuus [tiedot]
  (kutsu-palvelua
    (:http-palvelin jarjestelma)
    :hae-ajon-kattavuus
    +kayttaja-jvh+
    (merge {:tyyppi peitto-domain/+historiatayton-ajotyyppi+} tiedot)))

(defn- laskettavien-maara [rajaus]
  (count
    (tieturvallisuuspeitto-kyselyt/hae-laskettavat-tieturvallisuuspeiton-jaksot
      (:db jarjestelma)
      (merge {:laskenta_aika (java.util.Date.)
              :yoajon_alku nil
              :laskentaversio tieturvallisuuspeitto/+laskentaversio+
              :urakka_annettu false :urakka_id nil
              :evk_annettu false :evk_id nil
              :hoitovuosi_annettu false :hoitokauden_alkuvuosi nil}
        peitto-sql-parametrit
        rajaus))))

(deftest kattavuus-tasmaa-ajon-laskettaviin-jaksoihin
  (let [vastaus (hae-kattavuus {})]
    (is (seq (:rivit vastaus)))
    (is (every? (comp some? :vanhentunut) (:rivit vastaus)))
    (is (= (laskettavien-maara {})
           (get-in vastaus [:yhteenveto :jaljella]))
      "Kattavuus ja ajon työjono käyttävät samaa ajamattomuuden määritelmää")))

(deftest kattavuus-tasmaa-laskettaviin-myos-urakkarajauksella
  (let [urakka-id (hae-urakan-id-nimella "POP MHU Kajaani 2025-2030")
        vastaus (hae-kattavuus {:urakka-id urakka-id})]
    (is (= #{urakka-id} (set (map :ryhma-id (:rivit vastaus)))))
    (is (= (laskettavien-maara {:urakka_annettu true :urakka_id urakka-id})
           (get-in vastaus [:yhteenveto :jaljella])))))

(deftest kattavuus-hylkaa-tuntemattoman-ajotyypin-ja-virheellisen-kyselyn
  (is (thrown? Exception (hae-kattavuus {:tyyppi "tuntematon_ajo"})))
  (is (thrown? Exception (hae-kattavuus {:urakka-id "1"}))))

(deftest kattavuuden-aikakatkaisu-palautetaan-virheena-eika-poikkeuksena
  (with-redefs [tieturvallisuuspeitto/hae-kattavuus
                (fn [& _]
                  (throw (java.sql.SQLException. "canceling statement due to statement timeout"
                           "57014")))]
    (is (= {:tyyppi peitto-domain/+historiatayton-ajotyyppi+
            :virhe :aikakatkaisu}
           (hae-kattavuus {})))))

(deftest kattavuuden-muu-sql-virhe-heitetaan-edelleen
  (with-redefs [tieturvallisuuspeitto/hae-kattavuus
                (fn [& _] (throw (java.sql.SQLException. "muu virhe" "XX000")))]
    (is (thrown? Exception (hae-kattavuus {})))))

(deftest kattavuuden-kysely-asettaa-aikarajan-vain-omaan-transaktioonsa
  (let [db (:db jarjestelma)]
    (with-redefs [tieturvallisuuspeitto/+kattavuuden-aikakatkaisu-ms+ 1]
      (is (thrown? java.sql.SQLException
            (tieturvallisuuspeitto/hae-kattavuus db {}))))
    (is (not= "1ms" (first (map :statement_timeout
                             (clojure.java.jdbc/query db ["SHOW statement_timeout"]))))
      "Aikaraja ei vuoda transaktion ulkopuolelle")))

(deftest kattavuuden-virheellinen-rivi-ei-mene-lapi
  (with-redefs [tieturvallisuuspeitto/hae-kattavuus
                (fn [& _] [{:ryhma-id 1 :ryhma-nimi "X" :odotettu 1

                            :tallennettu 2 :vanhentunut 0}])]
    (is (thrown-with-msg?
          clojure.lang.ExceptionInfo
          #"kattavuus ei vastaa odotettua muotoa"
          (ajastukset-palvelu/hae-ajon-kattavuus
            (:db jarjestelma) +kayttaja-jvh+
            {:tyyppi peitto-domain/+historiatayton-ajotyyppi+})))))

(deftest ajohistorian-virheellinen-rivi-ei-mene-lapi
  (with-redefs [ajastetut-tehtavat-kyselyt/hae-jatkuvan-ajon-historia
                (fn [& _] [{:id 1 :tila "valmis"}])]
    (is (thrown-with-msg?
          clojure.lang.ExceptionInfo
          #"ajohistoria ei vastaa odotettua muotoa"
          (ajastukset-palvelu/hae-tieturvallisuuspeiton-ajotiedot
            (:db jarjestelma) +kayttaja-jvh+ {})))))

(deftest historiatayton-lokirivin-validointi-sailyttaa-vanhat-tietomuodot
  (let [rivi {:id 55 :tila "valmis" :kaynnistetty (java.util.Date.)
              :valmistunut nil :kasitelty-maara nil :maksimikesto-sekunteina 1
              :onnistunut nil :rajaus {} :virhe-tiedot nil :mittaus nil}
        loki (atom rivi)
        kutsu (fn []
                (kutsu-palvelua (:http-palvelin jarjestelma)
                  :hae-tieturvallisuuspeiton-ajotiedot +kayttaja-jvh+ {}))]
    (with-redefs [ajastetut-tehtavat-kyselyt/hae-viimeisin-jatkuva-ajo
                  (fn [& _] [@loki])]
      (let [vastaus (kutsu)]
        (is (= 1 (get-in vastaus [:viimeisin-historiataytto :maksimikesto-sekunteina])))
        (is (nil? (get-in vastaus [:viimeisin-historiataytto :mittaus]))))
      (reset! loki (assoc rivi :mittaus {:kasitellyt-jaksot 1
                                         :jaljella-olevat-jaksot nil
                                         :tarkastuksia 2
                                         :kesto-ms 3
                                         :viimeisin-jakso nil
                                         :viimeisin-virhe nil}))
      (is (= 2 (get-in (kutsu) [:viimeisin-historiataytto :mittaus :tarkastuksia])))
      (reset! loki (assoc rivi :maksimikesto-sekunteina 0))
      (is (thrown? clojure.lang.ExceptionInfo (kutsu)))
      (reset! loki (assoc rivi :mittaus {:kasitellyt-jaksot 0 :jaljella-olevat-jaksot nil
                                         :tarkastuksia 0 :kesto-ms 0
                                         :viimeisin-jakso {:urakka-id 7 :jakso-alku 2025
                                                           :jakso-loppu "2025-10-15"
                                                           :kesto-ms 0 :tila "valmis"}
                                         :viimeisin-virhe nil}))
      (is (thrown? clojure.lang.ExceptionInfo (kutsu))))))

(deftest historiatayton-virhe-ei-vuoda-teknisia-tietoja
  (let [evk-id (:evk-id
                (first
                  (tieturvallisuuspeitto-kyselyt/hae-ajon-rajaukset
                    (:db jarjestelma) peitto-sql-parametrit)))
        tyo-kaynnistetty (promise)]
    (with-redefs
      [tieturvallisuuspeitto/aja-tieturvallisuuspeiton-historiataytto
       (fn [& _]
         (deliver tyo-kaynnistetty true)
         (throw (Exception. "palvelimen salaisuus")))]
      (let [vastaus
            (kutsu-palvelua
              (:http-palvelin jarjestelma)
              :aja-tieturvallisuuspeiton-historiataytto
              +kayttaja-jvh+
              {:kohde :elinvoimakeskus
               :evk-id evk-id
               :maksimikesto-sekunteina 600})]
        (is (= :virhe (:tila vastaus)))
        (is (not (re-find #"salaisuus" (str vastaus))))
        (is (true? (deref tyo-kaynnistetty 500 false)))))))

(deftest historiatayton-loki-ei-palauta-teknista-virhetta
  (with-redefs
    [ajastetut-tehtavat-kyselyt/hae-viimeisin-jatkuva-ajo
     (fn [& _]
       [{:id 55
         :tila "virhe"
         :kaynnistetty (java.util.Date.)
         :valmistunut (java.util.Date.)
         :kasitelty-maara 2
         :maksimikesto-sekunteina 600
         :onnistunut false
         :rajaus {:kohde "kaikki"}
         :virhe-tiedot
         {:viesti "palvelimen salaisuus"
          :tyoyksikko {:urakka-id 44
                       :jakso-alku "2025-10-01"}}}])]
    (let [vastaus
          (kutsu-palvelua
            (:http-palvelin jarjestelma)
            :hae-tieturvallisuuspeiton-ajotiedot
            +kayttaja-jvh+
            {})]
      (is (= {:urakka-id 44
              :jakso-alku "2025-10-01"}
             (get-in vastaus
               [:viimeisin-historiataytto
                :virhe-tiedot
                :tyoyksikko])))
      (is (= "Historiatäytön jakso epäonnistui."
             (get-in vastaus
               [:viimeisin-historiataytto
                :virhe-tiedot
                :viesti])))
      (is (not (re-find #"palvelimen salaisuus"
                 (str vastaus)))))))

(deftest historiatayton-edistyminen-lasketaan-mittauslokista
  (with-redefs
    [ajastetut-tehtavat-kyselyt/hae-viimeisin-jatkuva-ajo
     (fn [& _]
       [{:id 56
         :tila "budjetti-taynna"
         :kaynnistetty (java.util.Date.)
         :valmistunut (java.util.Date.)
         :kasitelty-maara 17
         :maksimikesto-sekunteina 600
         :onnistunut nil
         :rajaus {:kohde "kaikki"}
         :virhe-tiedot nil
         :mittaus {:kasitellyt-jaksot 17
                   :jaljella-olevat-jaksot 8
                   :tarkastuksia 34864
                   :kesto-ms 5209000
                   :viimeisin-jakso nil
                   :viimeisin-virhe nil}}])]
    (let [ajo (get-in
                (kutsu-palvelua
                  (:http-palvelin jarjestelma)
                  :hae-tieturvallisuuspeiton-ajotiedot
                  +kayttaja-jvh+
                  {})
                [:viimeisin-historiataytto])]
      (is (= "budjetti-taynna" (:tila ajo)))
      (is (= 34864 (get-in ajo [:mittaus :tarkastuksia])))
      (is (= 6.7 (get-in ajo [:mittaus :tarkastuksia-sekunnissa])))
      (is (= 8 (get-in ajo [:mittaus :jaljella-olevat-jaksot])))
      (is (pos-int? (get-in ajo [:mittaus :arvio-jaljella-ms]))))))

(deftest historiatayton-edistyminen-puuttuvalla-jonomaaralla-ei-heita
  (with-redefs
    [ajastetut-tehtavat-kyselyt/hae-viimeisin-jatkuva-ajo
     (fn [& _]
       [{:id 57
         :tila "kaynnissa"
         :kaynnistetty (java.util.Date.)
         :valmistunut nil
         :kasitelty-maara 17
         :maksimikesto-sekunteina 600
         :onnistunut nil
         :rajaus {:kohde "kaikki"}
         :virhe-tiedot nil
         :mittaus {:kasitellyt-jaksot 17
                   :jaljella-olevat-jaksot nil
                   :tarkastuksia 34864
                   :kesto-ms 5209000
                   :viimeisin-jakso nil
                   :viimeisin-virhe nil}}])]
    (let [ajo (get-in
                (kutsu-palvelua
                  (:http-palvelin jarjestelma)
                  :hae-tieturvallisuuspeiton-ajotiedot
                  +kayttaja-jvh+
                  {})
                [:viimeisin-historiataytto])]
      (is (= "kaynnissa" (:tila ajo)))
      (is (= 34864 (get-in ajo [:mittaus :tarkastuksia])))
      (is (= 6.7 (get-in ajo [:mittaus :tarkastuksia-sekunnissa])))
      (is (nil? (get-in ajo [:mittaus :jaljella-olevat-jaksot])))
      (is (nil? (get-in ajo [:mittaus :arvio-jaljella-ms]))))))

(declare odota-viimeisin-historiataytto)

(defn- viimeisin-virhe-ajossa [viimeisin-virhe-mittauksessa]
  (with-redefs
    [ajastetut-tehtavat-kyselyt/hae-viimeisin-jatkuva-ajo
     (fn [& _]
       [{:id 58
         :tila "virhe"
         :kaynnistetty (java.util.Date.)
         :valmistunut (java.util.Date.)
         :kasitelty-maara 3
         :maksimikesto-sekunteina 600
         :onnistunut false
         :rajaus {:kohde "kaikki"}
         :virhe-tiedot nil
         :mittaus (merge {:kasitellyt-jaksot 3
                          :jaljella-olevat-jaksot 5
                          :tarkastuksia 10
                          :kesto-ms 5000
                          :viimeisin-jakso nil}
                    viimeisin-virhe-mittauksessa)}])]
    (kutsu-palvelua
      (:http-palvelin jarjestelma)
      :hae-tieturvallisuuspeiton-ajotiedot
      +kayttaja-jvh+
      {})))

(deftest viimeisin-virhe-sisaisella-tyoyksikolla-palautuu-tasaisena
  (let [vastaus (viimeisin-virhe-ajossa
                  {:viimeisin-virhe
                   {:viesti "palvelimen salaisuus"
                    :tyoyksikko {:urakka-id 44
                                 :jakso-alku "2025-10-01"
                                 :jakso-loppu "2025-10-15"}}})]
    (is (= {:urakka-id 44
            :jakso-alku "2025-10-01"
            :jakso-loppu "2025-10-15"
            :tila "epaonnistunut"
            :tarkastuksia nil
            :kesto-ms nil
            :viesti "Historiatäytön jakso epäonnistui."}
           (get-in vastaus [:viimeisin-historiataytto :mittaus :viimeisin-virhe])))
    (is (not (re-find #"salaisuus" (str vastaus))))))

(deftest viimeisin-virhe-ilman-tyoyksikkoa-palautuu-tasaisena
  (let [vastaus (viimeisin-virhe-ajossa
                  {:viimeisin-virhe {:viesti "palvelimen salaisuus"}})]
    (is (= {:urakka-id nil
            :jakso-alku nil
            :jakso-loppu nil
            :tila "epaonnistunut"
            :tarkastuksia nil
            :kesto-ms nil
            :viesti "Historiatäytön jakso epäonnistui."}
           (get-in vastaus [:viimeisin-historiataytto :mittaus :viimeisin-virhe])))
    (is (not (re-find #"salaisuus" (str vastaus))))))

(deftest viimeisin-virhe-puuttuvalla-avaimella-palautuu-tasaisena
  (let [vastaus (viimeisin-virhe-ajossa {})]
    (is (= "virhe" (get-in vastaus [:viimeisin-historiataytto :tila])))
    (is (nil? (get-in vastaus [:viimeisin-historiataytto :mittaus :viimeisin-virhe])))))

(deftest jakson-paivat-ovat-suomen-paivia
  (u "DELETE FROM ajastetut_tehtavat
      WHERE tyyppi = 'tieturvallisuuspeiton_historiataytto'")
  (try
    ;; 1.9.2026 00:00 Suomen aikaa on 31.8.2026 21:00 UTC
    (let [suomen-keskiyo (fn [paiva]
                           (java.sql.Timestamp/from
                             (.toInstant
                              (java.time.ZonedDateTime/of
                                paiva (java.time.LocalTime/MIDNIGHT)
                                (java.time.ZoneId/of "Europe/Helsinki")))))
          alku (suomen-keskiyo (java.time.LocalDate/of 2026 9 1))
          loppu (suomen-keskiyo (java.time.LocalDate/of 2026 9 15))]
      (with-redefs [tieturvallisuuspeitto/hae-laskettavat-jaksot
                    (fn [& _]
                      [{:urakka-id 44
                        :jakso-alku alku
                        :jakso-loppu loppu}])
                    tieturvallisuuspeitto/kasittele-jakso!
                    (fn [& _]
                      {:tarkastuksia 1
                       :tila "valmis"})]
        (is (= {:tila :aloitettu}
               (kutsu-palvelua
                 (:http-palvelin jarjestelma)
                 :aja-tieturvallisuuspeiton-historiataytto
                 +kayttaja-jvh+
                 {:kohde :kaikki
                  :maksimikesto-sekunteina 600})))
        (let [ajo (odota-viimeisin-historiataytto)]
          (is (= "valmis" (:tila ajo)))
          (is (= {:urakka-id 44
                  :jakso-alku "2026-09-01"
                  :jakso-loppu "2026-09-15"
                  :tila "valmis"
                  :tarkastuksia 1}
                 (dissoc (get-in ajo [:mittaus :viimeisin-jakso]) :kesto-ms))))))
    (finally
      (u "DELETE FROM ajastetut_tehtavat
          WHERE tyyppi = 'tieturvallisuuspeiton_historiataytto'"))))

(deftest virheellinen-mittaus-ei-tallennu-onnistuneena-tietokantaan
  (let [evk-id (:evk-id
                (first
                  (tieturvallisuuspeitto-kyselyt/hae-ajon-rajaukset
                    (:db jarjestelma) peitto-sql-parametrit)))
        rajaus {:kohde :elinvoimakeskus
                :evk-id evk-id
                :maksimikesto-sekunteina 600}]
    (with-redefs [tieturvallisuuspeitto/hae-laskettavat-jaksot
                  (fn [& _]
                    [{:urakka-id 44
                      :jakso-alku "2026-01-01"
                      :jakso-loppu "2026-01-14"}])
                  tieturvallisuuspeitto/kasittele-jakso!
                  (fn [& _] "virheellinen-mittaus")]
      (is (= {:tila :aloitettu}
             (kutsu-palvelua
               (:http-palvelin jarjestelma)
               :aja-tieturvallisuuspeiton-historiataytto
               +kayttaja-jvh+
               rajaus)))
      (loop [yrityksia 20]
        (let [vastaus (kutsu-palvelua
                        (:http-palvelin jarjestelma)
                        :hae-tieturvallisuuspeiton-ajotiedot
                        +kayttaja-jvh+
                        {})
              ajo (get-in vastaus [:viimeisin-historiataytto])]
          (if (or (= "virhe" (:tila ajo)) (zero? yrityksia))
            (do
              (is (= "virhe" (:tila ajo)))
              (is (false? (:onnistunut ajo)))
              (is (not (and (true? (:onnistunut ajo))
                         (= 0 (get-in ajo [:mittaus :tarkastuksia])))))
              (is (= "Historiatäytön jakso epäonnistui."
                     (get-in ajo [:mittaus :viimeisin-virhe :viesti])))
              (is (not (re-find #"virheellinen-mittaus" (str vastaus)))))
            (do
              (Thread/sleep 50)
              (recur (dec yrityksia)))))))))

(defn- odota-viimeisin-historiataytto []
  (loop [yrityksia 40]
    (let [ajo (get-in
                (kutsu-palvelua
                  (:http-palvelin jarjestelma)
                  :hae-tieturvallisuuspeiton-ajotiedot
                  +kayttaja-jvh+
                  {})
                [:viimeisin-historiataytto])]
      (if (or (not (contains? #{"aloitettu" "kaynnissa"} (:tila ajo)))
            (zero? yrityksia))
        ajo
        (do
          (Thread/sleep 50)
          (recur (dec yrityksia)))))))

(deftest epaonnistunut-jakso-palauttaa-tunnisteen-keston-maaran-ja-tilan
  (u "DELETE FROM ajastetut_tehtavat
      WHERE tyyppi = 'tieturvallisuuspeiton_historiataytto'")
  (try
    (with-redefs [tieturvallisuuspeitto/hae-laskettavat-jaksot
                  (fn [& _]
                    [{:urakka-id 44
                      :jakso-alku "2026-01-01"
                      :jakso-loppu "2026-01-14"}])
                  tieturvallisuuspeitto/kasittele-jakso!
                  (fn [& _]
                    (throw (Exception. "palvelimen salaisuus")))]
      (is (= {:tila :aloitettu}
             (kutsu-palvelua
               (:http-palvelin jarjestelma)
               :aja-tieturvallisuuspeiton-historiataytto
               +kayttaja-jvh+
               {:kohde :kaikki
                :maksimikesto-sekunteina 600})))
      (let [ajo (odota-viimeisin-historiataytto)
            virhe (get-in ajo [:mittaus :viimeisin-virhe])]
        (is (= "virhe" (:tila ajo)))
        (is (= {:urakka-id 44
                :jakso-alku "2026-01-01"
                :jakso-loppu "2026-01-14"
                :tila "epaonnistunut"
                :tarkastuksia 0}
               (select-keys virhe [:urakka-id :jakso-alku :jakso-loppu
                                   :tila :tarkastuksia])))
        (is (= "Historiatäytön jakso epäonnistui." (:viesti virhe)))
        (is (nat-int? (:kesto-ms virhe)))
        (is (not (re-find #"salaisuus" (str ajo))))))
    (finally
      (u "DELETE FROM ajastetut_tehtavat
          WHERE tyyppi = 'tieturvallisuuspeiton_historiataytto'"))))

(deftest puutteellinen-jakso-on-datatila-eika-virhe
  (u "DELETE FROM ajastetut_tehtavat
      WHERE tyyppi = 'tieturvallisuuspeiton_historiataytto'")
  (try
    (with-redefs [tieturvallisuuspeitto/hae-laskettavat-jaksot
                  (fn [& _]
                    [{:urakka-id 44
                      :jakso-alku "2026-01-01"
                      :jakso-loppu "2026-01-14"}])
                  tieturvallisuuspeitto/kasittele-jakso!
                  (fn [& _]
                    {:tarkastuksia 7
                     :tila "puutteellinen"})]
      (is (= {:tila :aloitettu}
             (kutsu-palvelua
               (:http-palvelin jarjestelma)
               :aja-tieturvallisuuspeiton-historiataytto
               +kayttaja-jvh+
               {:kohde :kaikki
                :maksimikesto-sekunteina 600})))
      (let [ajo (odota-viimeisin-historiataytto)]
        (is (= "valmis" (:tila ajo)))
        (is (nil? (:virhe-tiedot ajo)))
        (is (nil? (get-in ajo [:mittaus :viimeisin-virhe])))
        (is (= {:urakka-id 44
                :jakso-alku "2026-01-01"
                :jakso-loppu "2026-01-14"
                :tila "puutteellinen"
                :tarkastuksia 7}
               (dissoc (get-in ajo [:mittaus :viimeisin-jakso]) :kesto-ms)))))
    (finally
      (u "DELETE FROM ajastetut_tehtavat
          WHERE tyyppi = 'tieturvallisuuspeiton_historiataytto'"))))

(deftest onnistuneen-ei-tyhjan-mittauksen-palveluraja
  (let [evk-id (:evk-id
                (first
                  (tieturvallisuuspeitto-kyselyt/hae-ajon-rajaukset
                    (:db jarjestelma) peitto-sql-parametrit)))
        rajaus {:kohde :elinvoimakeskus
                :evk-id evk-id
                :maksimikesto-sekunteina 600}]
    (with-redefs [tieturvallisuuspeitto/hae-laskettavat-jaksot
                  (fn [& _]
                    [{:urakka-id 44
                      :jakso-alku "2026-01-01"
                      :jakso-loppu "2026-01-14"}])
                  tieturvallisuuspeitto/kasittele-jakso!
                  (fn [& _] {:tarkastuksia 7})]
      (is (= {:tila :aloitettu}
             (kutsu-palvelua
               (:http-palvelin jarjestelma)
               :aja-tieturvallisuuspeiton-historiataytto
               +kayttaja-jvh+
               rajaus)))
      (loop [yrityksia 20]
        (let [ajo (get-in
                    (kutsu-palvelua
                      (:http-palvelin jarjestelma)
                      :hae-tieturvallisuuspeiton-ajotiedot
                      +kayttaja-jvh+
                      {})
                    [:viimeisin-historiataytto])]
          (if (or (= "valmis" (:tila ajo)) (zero? yrityksia))
            (do
              (is (= "valmis" (:tila ajo)))
              (is (= 7 (get-in ajo [:mittaus :tarkastuksia])))
              (is (= {:urakka-id 44
                      :jakso-alku "2026-01-01"
                      :jakso-loppu "2026-01-14"
                      :tila "valmis"
                      :tarkastuksia 7}
                     (dissoc (get-in ajo [:mittaus :viimeisin-jakso]) :kesto-ms))))
            (do
              (Thread/sleep 50)
              (recur (dec yrityksia)))))))))

(deftest olemassa-oleva-mittaus-sailyy-geneerisessa-paivityksessa
  (let [db (:db jarjestelma)
        mittaus "{\"tarkastuksia\":7}"]
    (u "DELETE FROM ajastetut_tehtavat
        WHERE tyyppi = 'tieturvallisuuspeiton_historiataytto'")
    (try
      (u (str "INSERT INTO ajastetut_tehtavat
               (tyyppi, onnistunut, luotu, tila, mittaus)
               VALUES ('tieturvallisuuspeiton_historiataytto', NULL, NOW(),
                       'kaynnissa', '" mittaus "'::jsonb)"))
      (let [id (:id (first (q-map "SELECT id FROM ajastetut_tehtavat
                                  WHERE tyyppi = 'tieturvallisuuspeiton_historiataytto'")))]
        (ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
          db {:id id
              :tila "kaynnissa"
              :onnistunut nil
              :kasitelty_maara 1
              :virhe nil
              :virhe_tiedot nil
              :mittaus nil
              :valmistunut false})
        (let [rivi (first (q-map (str "SELECT mittaus FROM ajastetut_tehtavat WHERE id = " id)))]
          (is (= {:tarkastuksia 7}
                 (cheshire/parse-string (.getValue (:mittaus rivi)) true)))))
      (finally
        (u "DELETE FROM ajastetut_tehtavat
            WHERE tyyppi = 'tieturvallisuuspeiton_historiataytto'")))))

(deftest vanha-null-mittausrivi-on-luettavissa-ja-paivitettavissa
  (let [db (:db jarjestelma)]
    (u "DELETE FROM ajastetut_tehtavat
        WHERE tyyppi = 'tieturvallisuuspeiton_historiataytto'")
    (try
      (u "INSERT INTO ajastetut_tehtavat
          (tyyppi, onnistunut, luotu, tila)
          VALUES ('tieturvallisuuspeiton_historiataytto', NULL, NOW(), 'aloitettu')")
      (let [id (:id (first (q-map "SELECT id FROM ajastetut_tehtavat
                                  WHERE tyyppi = 'tieturvallisuuspeiton_historiataytto'")))]
        (let [rivi (first
                     (ajastetut-tehtavat-kyselyt/hae-viimeisin-jatkuva-ajo
                       db {:tyyppi tieturvallisuuspeitto/+historiatayton-ajotyyppi+
                           :lukon_tunniste tieturvallisuuspeitto/+lukon-tunniste+
                           :lukon_vanhenemisaika tieturvallisuuspeitto/+lukon-vanhenemisaika-sekunteina+}))]
          (is (nil? (:mittaus rivi))))
        (ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
          db {:id id
              :tila "kaynnissa"
              :onnistunut nil
              :kasitelty_maara 1
              :virhe nil
              :virhe_tiedot nil
              :mittaus nil
              :valmistunut false})
        (let [rivi (first (q-map (str "SELECT mittaus FROM ajastetut_tehtavat WHERE id = " id)))]
          (is (nil? (:mittaus rivi)))))
      (finally
        (u "DELETE FROM ajastetut_tehtavat
            WHERE tyyppi = 'tieturvallisuuspeiton_historiataytto'")))))

(deftest historiatayton-tunnistetiedot-tallentuvat-tietokantaan
  (let [db (:db jarjestelma)
        evk-id (:evk-id
                (first
                  (tieturvallisuuspeitto-kyselyt/hae-ajon-rajaukset db peitto-sql-parametrit)))
        rajaus {:kohde :elinvoimakeskus
                :evk-id evk-id
                :maksimikesto-sekunteina 600}]
    (u "DELETE FROM ajastetut_tehtavat
                   WHERE tyyppi = 'tieturvallisuuspeiton_historiataytto'")
    (try
      (with-redefs
        [tieturvallisuuspeitto-kyselyt/hae-laskettavat-tieturvallisuuspeiton-jaksot
         (fn [& _] [])]
        (is (= {:tila :aloitettu}
               (kutsu-palvelua
                 (:http-palvelin jarjestelma)
                 :aja-tieturvallisuuspeiton-historiataytto
                 +kayttaja-jvh+
                 rajaus)))
        (let [ajotiedot
              (loop [yrityksia 20]
                (let [vastaus
                      (kutsu-palvelua
                        (:http-palvelin jarjestelma)
                        :hae-tieturvallisuuspeiton-ajotiedot
                        +kayttaja-jvh+
                        {})]
                  (if (or (= "valmis"
                             (get-in vastaus
                               [:viimeisin-historiataytto
                                :tila]))
                        (zero? yrityksia))
                    vastaus
                    (do
                      (Thread/sleep 50)
                      (recur (dec yrityksia))))))]
          (is (= "valmis"
                 (get-in ajotiedot
                   [:viimeisin-historiataytto :tila])))
          (is (= 0
                 (get-in ajotiedot
                   [:viimeisin-historiataytto
                    :kasitelty-maara])))
          (is (= {:kohde "elinvoimakeskus"
                  :evk-id evk-id}
                 (get-in ajotiedot
                   [:viimeisin-historiataytto
                    :rajaus])))))
      (finally
        (u "DELETE FROM ajastetut_tehtavat
                     WHERE tyyppi = 'tieturvallisuuspeiton_historiataytto'")))))

(defn- siivoa-peittoajot! []
  (u (str "DELETE FROM lukko WHERE tunniste = '" peitto-domain/+peittolaskennan-lukon-tunniste+ "'"))
  (u "DELETE FROM ajastetut_tehtavat
       WHERE tyyppi IN ('tieturvallisuuspeiton_paivitys', 'tieturvallisuuspeiton_historiataytto')"))

(defn- luo-jumittunut-peittoajo! []
  (siivoa-peittoajot!)
  (u (str "INSERT INTO lukko (tunniste, lukko, lukittu)
            VALUES ('" peitto-domain/+peittolaskennan-lukon-tunniste+ "', 'kuollut', NOW())
            ON CONFLICT (tunniste) DO UPDATE SET lukko = 'kuollut', lukittu = NOW()"))
  (u "INSERT INTO ajastetut_tehtavat (tyyppi, onnistunut, luotu, kaynnistetty)
       VALUES ('tieturvallisuuspeiton_paivitys', NULL, NOW(), NOW())")
  (u "INSERT INTO ajastetut_tehtavat (tyyppi, onnistunut, tila, luotu, kaynnistetty)
       VALUES ('tieturvallisuuspeiton_historiataytto', NULL, 'kaynnissa', NOW(), NOW())"))

(defn- peittoajojen-tilat []
  (q-map "SELECT tyyppi, onnistunut, tila, valmistunut IS NOT NULL AS valmistunut
            FROM ajastetut_tehtavat
           WHERE tyyppi IN ('tieturvallisuuspeiton_paivitys', 'tieturvallisuuspeiton_historiataytto')
           ORDER BY tyyppi"))

(defn- lukon-omistaja []
  (some-> (first (q-map (str "SELECT lukko FROM lukko WHERE tunniste = '"
                          peitto-domain/+peittolaskennan-lukon-tunniste+ "'"))) :lukko str/trim))

(deftest jumittunut-ajo-vapautetaan-kun-sita-ei-suorita-kukaan
  (luo-jumittunut-peittoajo!)
  (try
    (let [vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                    :vapauta-jumittunut-tieturvallisuuspeiton-ajo +kayttaja-jvh+ {})]
      (is (= :vapautettu (:tila vastaus)))
      (is (nil? (lukon-omistaja)))
      (is (= #{{:tyyppi "tieturvallisuuspeiton_historiataytto" :onnistunut false :tila "virhe" :valmistunut true}
               {:tyyppi "tieturvallisuuspeiton_paivitys" :onnistunut false :tila nil :valmistunut true}}
             (set (peittoajojen-tilat)))))
    (finally
      (siivoa-peittoajot!))))

(deftest elavaa-ajoa-ei-vapauteta
  (luo-jumittunut-peittoajo!)
  (try
    (let [vastaus (lukitus/aja-istuntolukolla
                    (:db jarjestelma) peitto-domain/+peittolaskennan-lukon-tunniste+
                    (fn [_]
                      (kutsu-palvelua (:http-palvelin jarjestelma)
                        :vapauta-jumittunut-tieturvallisuuspeiton-ajo +kayttaja-jvh+ {})))]
      (is (= :ajo-kaynnissa (:tila vastaus)))
      (is (= "kuollut" (lukon-omistaja)))
      (is (every? #(nil? (:onnistunut %)) (peittoajojen-tilat))))
    (finally
      (siivoa-peittoajot!))))

(deftest vapautus-vaatii-kirjoitusoikeuden
  (is (thrown? Exception
        (kutsu-palvelua (:http-palvelin jarjestelma)
          :vapauta-jumittunut-tieturvallisuuspeiton-ajo +kayttaja-urakan-vastuuhenkilo+ {}))))

(deftest testiajot-vaativat-toteumatyokalu-ominaisuuden
  (with-redefs [asetukset/ominaisuus-kaytossa? (fn [ominaisuus] (not= :toteumatyokalu ominaisuus))]
    (doseq [palvelu [:aja-kustannusarviot-toteumiksi :aja-kasittele-maksuerat]]
      (is (thrown? Exception
            (kutsu-palvelua (:http-palvelin jarjestelma) palvelu +kayttaja-jvh+ {}))
        (str palvelu " ei saa toimia, kun toteumatyökalu on pois käytöstä")))))
