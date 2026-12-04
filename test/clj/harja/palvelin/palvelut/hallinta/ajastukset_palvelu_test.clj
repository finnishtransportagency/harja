(ns harja.palvelin.palvelut.hallinta.ajastukset-palvelu-test
  (:require [clojure.test :refer [deftest is use-fixtures]]
            [com.stuartsierra.component :as component]
            [harja.palvelin.ajastetut-tehtavat.tieturvallisuuspeitto :as tieturvallisuuspeitto]
            [harja.palvelin.komponentit.tietokanta :as tietokanta]
            [harja.palvelin.palvelut.hallinta.ajastukset-palvelu :as ajastukset-palvelu]
            [harja.testi :refer [+kayttaja-jvh+
                                 +kayttaja-urakan-vastuuhenkilo+
                                 hae-urakan-id-nimella
                                 jarjestelma
                                 kutsu-palvelua
                                 pudota-ja-luo-testitietokanta-templatesta
                                 testi-http-palvelin
                                 testitietokanta
                                 u]]))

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

(deftest ajotiedot-ovat-hallinnan-kaytettavissa
  (let [vastaus (kutsu-palvelua
                  (:http-palvelin jarjestelma)
                  :hae-tieturvallisuuspeiton-ajotiedot
                  +kayttaja-jvh+
                  {})]
    (is (seq (:urakat vastaus)))
    (is (= tieturvallisuuspeitto/+oletus-erankoko+
          (:oletus-erankoko vastaus)))
    (is (nat-int? (:laskettavia-yhteensa vastaus)))
    (is (contains? vastaus :viimeisin-yritys))
    (is (contains? vastaus :viimeisin-onnistunut))))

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
             :hoitokauden-alkuvuosi 2025})))))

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
