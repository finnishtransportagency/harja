(ns harja.palvelin.palvelut.hallinta.ajastukset-palvelu-test
  (:require [clojure.test :refer [deftest is use-fixtures]]
            [com.stuartsierra.component :as component]
              [harja.kyselyt.ajastetut-tehtavat-kyselyt :as ajastetut-tehtavat-kyselyt]
              [harja.kyselyt.tieturvallisuuspeitto :as tieturvallisuuspeitto-kyselyt]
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
                         (:db jarjestelma))))
               rajaus {:kohde :elinvoimakeskus
                       :evk-id evk-id
                       :maksimikesto-sekunteina 600}]
              (with-redefs [tieturvallisuuspeitto/aja-tieturvallisuuspeiton-historiataytto
                            (fn [_db saatu-rajaus]
                                (is (= rajaus saatu-rajaus))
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
                         (:db jarjestelma))))
               rajaus {:kohde :elinvoimakeskus
                       :evk-id evk-id
                       :maksimikesto-sekunteina 600}
               tyo-kaynnistetty (promise)
               vapauta-tyo (promise)]
              (with-redefs
               [tieturvallisuuspeitto/aja-tieturvallisuuspeiton-historiataytto
                (fn [_db saatu-rajaus]
                    (is (= rajaus saatu-rajaus))
                    (deliver tyo-kaynnistetty true)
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
                      :virhe-tiedot nil}])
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

(deftest historiatayton-virhe-ei-vuoda-teknisia-tietoja
         (let [evk-id (:evk-id
                       (first
                        (tieturvallisuuspeitto-kyselyt/hae-ajon-rajaukset
                         (:db jarjestelma))))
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
                    (is (= :aloitettu (:tila vastaus)))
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
               (is (not (re-find #"palvelimen salaisuus"
                                 (str vastaus)))))))

(deftest historiatayton-tunnistetiedot-tallentuvat-tietokantaan
         (let [db (:db jarjestelma)
               evk-id (:evk-id
                       (first
                        (tieturvallisuuspeitto-kyselyt/hae-ajon-rajaukset db)))
               rajaus {:kohde :elinvoimakeskus
                       :evk-id evk-id
                       :maksimikesto-sekunteina 600}]
              (u "DELETE FROM ajastetut_tehtavat
                   WHERE tyyppi = 'tieturvallisuuspeiton_historiataytto'")
              (try
               (with-redefs
                [tieturvallisuuspeitto-kyselyt/hae-laskettavat-jaksot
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
