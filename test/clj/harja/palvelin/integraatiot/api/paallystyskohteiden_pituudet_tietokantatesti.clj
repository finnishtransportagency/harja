(ns harja.palvelin.integraatiot.api.paallystyskohteiden-pituudet-tietokantatesti
  (:require [clojure.java.jdbc :as jdbc]
            [clojure.test :refer [deftest is testing]]
            [harja.domain.tierekisteri :as tr]
            [harja.kyselyt.paallystys-kyselyt :as kyselyt]
            [harja.kyselyt.yllapitokohteet :as yllapitokohteet]
            [harja.palvelin.integraatiot.api.analytiikka :as analytiikka]
            [harja.palvelin.palvelut.tilannekuva :as tilannekuva]
            [harja.palvelin.palvelut.tierekisteri-haku :as tierekisteri-haku]
            [harja.palvelin.palvelut.yllapitokohteet.yleiset :as yleiset]))

(defn pituus [db taulu id]
  (:hyvaksytty_pituus (first (jdbc/query db [(str "SELECT hyvaksytty_pituus FROM " taulu " WHERE id = ?") id]))))

(deftest tieosahaun-ja-sql-laskennan-vastaavuus
  (when-let [portti (System/getenv "HARJA_ERILLISEN_PITUUSTESTIN_PORTTI")]
    (let [db {:dbtype "postgresql" :dbname (or (System/getenv "HARJA_ERILLISEN_PITUUSTESTIN_KANTA") "postgres")
              :host "127.0.0.1" :port (Integer/parseInt portti) :user "postgres" :password "harja-testi"}
          osoitteet [{:tr-numero 30 :tr-alkuosa 1 :tr-alkuetaisyys 100 :tr-loppuosa 1 :tr-loppuetaisyys 200}
                     {:tr-numero 30 :tr-alkuosa 1 :tr-alkuetaisyys 100 :tr-loppuosa 2 :tr-loppuetaisyys 200}
                     {:tr-numero 30 :tr-alkuosa 5 :tr-alkuetaisyys 200 :tr-loppuosa 5 :tr-loppuetaisyys 100}
                     {:tr-numero 20 :tr-alkuosa 1 :tr-alkuetaisyys 100 :tr-loppuosa 2 :tr-loppuetaisyys 200}
                     {:tr-numero 20 :tr-alkuosa 1 :tr-alkuetaisyys 100 :tr-loppuosa 3 :tr-loppuetaisyys 200}]]
      (doseq [{:keys [tr-numero tr-alkuosa tr-alkuetaisyys tr-loppuosa tr-loppuetaisyys] :as osoite} osoitteet]
        (let [osat (tierekisteri-haku/hae-osien-pituudet db {:tie tr-numero :aosa tr-alkuosa :losa tr-loppuosa})
              clojure-pituus (tr/laske-tien-pituus osat osoite)
              sql-pituus (:pituus (first (jdbc/query db ["SELECT paallystyskohteen_tieosoitteen_pituus(?::integer, ?::integer, ?::integer, ?::integer, ?::integer) AS pituus"
                                                           tr-numero tr-alkuosa tr-alkuetaisyys tr-loppuosa tr-loppuetaisyys])))]
          (is (= clojure-pituus sql-pituus) (pr-str osoite))))
      (let [osoite (first osoitteet)
            osat (yleiset/laske-osien-pituudet db [osoite])]
        (is (= 100 (tr/laske-tien-pituus (osat 30) osoite)))))))

(deftest tilannekuvan-hyvaksytyn-ja-avoimen-kohteen-pituus
  (when-let [portti (System/getenv "HARJA_ERILLISEN_PITUUSTESTIN_PORTTI")]
    (let [db {:dbtype "postgresql" :dbname (or (System/getenv "HARJA_ERILLISEN_PITUUSTESTIN_KANTA") "postgres")
              :host "127.0.0.1" :port (Integer/parseInt portti) :user "postgres" :password "harja-testi"}
          parametrit {:x 1.0 :y 1.0 :toleranssi 10 :nykytilanne? true
                      :alku (java.sql.Date/valueOf "2020-01-01") :loppu (java.sql.Date/valueOf "2030-01-01")}]
      (jdbc/with-db-transaction [tx db]
        (with-redefs [tilannekuva/rajaa-urakat-hakuoikeudella (fn [& _] [1])]
          (let [hae #(tilannekuva/hae-paallystysten-tiedot-kartalle tx nil parametrit)]
            (is (= [1100 1100] (mapv #(get-in % [:yllapitokohde :pituus]) (hae))))
            (kyselyt/avaa-paallystysilmoituksen-lukko! tx {:yllapitokohde_id 1 :muokkaaja 10})
            (is (= [1400 1400] (mapv #(get-in % [:yllapitokohde :pituus]) (hae))))))
        (jdbc/db-set-rollback-only! tx)))))

(deftest hyvaksyminen-ja-uudelleenkasittely-eristetyssa-kannassa
  (when-let [portti (System/getenv "HARJA_ERILLISEN_PITUUSTESTIN_PORTTI")]
    (let [db {:dbtype "postgresql" :dbname (or (System/getenv "HARJA_ERILLISEN_PITUUSTESTIN_KANTA") "postgres") :host "127.0.0.1"
              :port (Integer/parseInt portti) :user "postgres" :password "harja-testi"}]
      (jdbc/with-db-transaction [tx db]
        (testing "Analytiikka käyttää oikeita SQL-kyselyitä ja palauttaa erilliset pituudet"
          (let [vastaus (analytiikka/hae-paallystyskohteet
                          tx {:alkuaika "2000-01-01T00:00:00Z" :loppuaika "2100-01-01T00:00:00Z"})
                kohteet (into {} (map (juxt :harjaId identity)) (:paallystyskohteet vastaus))
                hyvaksytty (kohteet 1)
                avoin (kohteet 2)
                alikohteet (into {} (map (juxt :harjaId identity)) (:alikohteet hyvaksytty))]
            (is (= 1100 (:pituus hyvaksytty)))
            (is (= 900 (:pituus (alikohteet 1))))
            (is (= 0 (:pituus (alikohteet 2))))
            (is (true? (:poistettu (alikohteet 2))))
            (is (= 1400 (:pituus avoin)))
            (is (= 1400 (-> avoin :alikohteet first :pituus)))
            (is (= 1400 (:pituus (kohteet 4))))
            (is (not (contains? hyvaksytty :hyvaksytty-pituus)))
            (is (not (contains? (alikohteet 1) :pituus-jaadytetty?)))))
        (testing "Käyttöliittymän kohdeosakysely palauttaa jäädytetyn pituuden"
          (let [osa (first (yllapitokohteet/hae-urakan-yllapitokohteen-yllapitokohdeosat
                             tx {:yllapitokohde 1}))]
            (is (true? (:pituus-jaadytetty? osa)))
            (is (= 900 (tr/laske-tien-pituus {1 1400 2 1000} osa)))))
        (testing "Vanha POT1 ja sen alikohde säilyttivät täydennetyt pituudet tieverkon muututtua"
          (is (= 1100 (pituus tx "yllapitokohde" 1)))
          (is (= 900 (pituus tx "yllapitokohdeosa" 1))))
        (testing "Uudelleenkäsittely avaa hyväksynnän ilman pituuksien muuttamista"
          (kyselyt/avaa-paallystysilmoituksen-lukko! tx {:yllapitokohde_id 1 :muokkaaja 10})
          (is (= 1100 (pituus tx "yllapitokohde" 1)))
          (is (= "valmis" (:tila (first (kyselyt/hae-paallystysilmoitus-paallystyskohteella
                                           tx {:paallystyskohde 1}))))))
        (testing "Avatun ilmoituksen käyttöliittymä käyttää jälleen tieverkkoa"
          (let [osa (first (yllapitokohteet/hae-urakan-yllapitokohteen-yllapitokohdeosat
                             tx {:yllapitokohde 1}))]
            (is (false? (:pituus-jaadytetty? osa)))
            (is (= 1500 (tr/laske-tien-pituus {1 1400 2 1000} osa)))))
        (testing "Uudelleenhyväksyntä jäädyttää uuden tieverkon saman transaktion sisällä"
          (kyselyt/lukitse-paallystysilmoitus! tx {:yllapitokohde_id 1})
          (kyselyt/jaadyta-pituudet-hyvaksyttaessa tx 10 1 {:tila :valmis}
                                                    {:tila :lukittu :tekninen-osa_paatos :hyvaksytty})
          (is (= 1400 (pituus tx "yllapitokohde" 1)))
          (is (= 900 (pituus tx "yllapitokohdeosa" 1)))
          (is (= 0 (pituus tx "yllapitokohdeosa" 2))))
        (testing "POT2:n pelkkä lukitus ei jäädytä pituutta, tekninen hyväksyntä jäädyttää"
          (kyselyt/lukitse-paallystysilmoitus! tx {:yllapitokohde_id 2})
          (kyselyt/jaadyta-pituudet-hyvaksyttaessa tx 10 2 {:tila :valmis} {:tila :lukittu})
          (kyselyt/jaadyta-pituudet-hyvaksyttaessa tx 10 2 {:tila :valmis}
                                                    {:tila :lukittu :tekninen-osa_paatos :hyvaksytty})
          (is (nil? (pituus tx "yllapitokohde" 2)))
          (kyselyt/avaa-paallystysilmoituksen-lukko! tx {:yllapitokohde_id 2 :muokkaaja 10})
          (jdbc/execute! tx ["UPDATE paallystysilmoitus SET paatos_tekninen_osa = 'hyvaksytty', tila = 'lukittu' WHERE paallystyskohde = 2"])
          (kyselyt/jaadyta-pituudet-hyvaksyttaessa tx 10 2 {:tila :valmis}
                                                    {:tila :lukittu :tekninen-osa_paatos :hyvaksytty})
          (is (= 1400 (pituus tx "yllapitokohde" 2)))
          (is (= 1400 (pituus tx "yllapitokohdeosa" 3))))
        (jdbc/db-set-rollback-only! tx))
      (testing "Transaktion peruminen palauttaa aiemmat pituudet"
        (is (= 1100 (pituus db "yllapitokohde" 1)))
        (is (nil? (pituus db "yllapitokohde" 2)))))))
