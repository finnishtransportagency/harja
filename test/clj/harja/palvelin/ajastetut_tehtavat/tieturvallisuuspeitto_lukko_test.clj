(ns harja.palvelin.ajastetut-tehtavat.tieturvallisuuspeitto-lukko-test
  (:require [clojure.java.jdbc :as jdbc]
            [clojure.test :refer [deftest is]]
            [com.stuartsierra.component :as component]
            [harja.kyselyt.ajastetut-tehtavat-kyselyt :as ajastetut-tehtavat]
            [harja.kyselyt.kayttajat :as kayttajat]
            [harja.kyselyt.lukot :as lukot]
            [harja.kyselyt.tieturvallisuuspeitto-kyselyt :as peitto-kyselyt]
            [harja.palvelin.ajastetut-tehtavat.tieturvallisuuspeitto :as peitto]
            [harja.palvelin.tyokalut.ajastettu-tehtava :as ajastettu-tehtava]
            [harja.palvelin.tyokalut.jatkuva-ajo :as jatkuva-ajo]
            [harja.palvelin.tyokalut.lukot :as lukitus]
            [taoensso.timbre :as log]))

(deftest ajon-yhteenveto-kertoo-jaljelle-jaaneet-jaksot
  (doseq [[yhteensa kasitelty jaljella rajaus ajotapa]
          [[3 2 1 {:yoajon-alku (java.util.Date.)} :yoajo]
           [0 0 0 {} :kasinajo]]]
    (let [lokit (atom [])
          asetukset (assoc log/*config*
                      :min-level :info
                      :appenders {:testi {:enabled? true
                                          :async? false
                                          :fn #(swap! lokit conj (:vargs %))}})]
      (log/with-config asetukset
        (with-redefs [lukitus/aja-istuntolukolla (fn [db _ suorita] (suorita db))
                      lukitus/aja-lukkoa-uusien (fn [_ _ _ _ suorita] (suorita))
                      lukot/varaa-lukko! (fn [& _] "oma")
                      lukot/vapauta-lukko! (fn [& _] true)
                      ajastetut-tehtavat/aloita-tieturvallisuuspeiton-paivitys<! (fn [& _] {:id 1})
                      ajastetut-tehtavat/paivita-tieturvallisuuspeiton-paivityksen-edistyminen! (fn [& _])
                      ajastetut-tehtavat/paata-tieturvallisuuspeiton-paivitys! (fn [& _])
                      peitto/laske-laskettavat-jaksot
                      (fn [_ _ _ edistyminen!]
                        (edistyminen! {:kasitelty-maara kasitelty
                                       :laskettavia-yhteensa yhteensa
                                       :laskettavia-jaljella jaljella})
                        kasitelty)]
          (peitto/aja-tieturvallisuuspeitto :db rajaus)))
      (let [yhteenveto (some #(when (= "Tieturvallisuuspeiton laskenta käsitteli" (first %))
                                (some (fn [arvo] (when (map? arvo) arvo)) %))
                         @lokit)]
        (is (= ajotapa (:ajotapa yhteenveto)))
        (is (= yhteensa (:laskettavia-yhteensa yhteenveto)))
        (is (= kasitelty (:kasitelty-maara yhteenveto)))
        (is (= jaljella (:laskettavia-jaljella yhteenveto)))
        (is (nat-int? (:kesto-ms yhteenveto)))))))

(deftest virheellinen-istuntolukon-tunniste-hylataan-ennen-tietokantayhteytta
  (with-redefs [jdbc/get-connection (fn [& _] (throw (ex-info "Yhteyttä ei saa avata" {})))]
    (doseq [tunniste [nil "" 123]]
      (is (thrown-with-msg? clojure.lang.ExceptionInfo #"Istuntolukon tunniste"
            (lukitus/aja-istuntolukolla {} tunniste identity))))))

(deftest virheellinen-istuntolukon-vastaus-ei-jata-yhteytta-pooliin
  (doseq [vastaus [nil [] [{}] [{:saatu true} {:saatu false}]]]
    (let [katkaistu? (atom false)]
      (with-redefs [jdbc/get-connection (fn [& _]
                                          (proxy [java.sql.Connection] []
                                            (close [])
                                            (abort [_] (reset! katkaistu? true))))
                    lukot/varaa-istuntolukko (fn [& _] vastaus)]
        (is (thrown-with-msg? clojure.lang.ExceptionInfo #"varaustulos"
              (lukitus/aja-istuntolukolla {} "testi" identity)))
        (is (true? @katkaistu?))))))

(deftest vapautusvirhe-ei-peita-ajon-virhetta
  (let [katkaistu? (atom false)]
    (with-redefs [jdbc/get-connection (fn [& _]
                                        (proxy [java.sql.Connection] []
                                          (close [])
                                          (abort [_] (reset! katkaistu? true))))
                  lukot/varaa-istuntolukko (fn [& _] [{:saatu true}])
                  lukot/vapauta-istuntolukko (fn [& _] (throw (ex-info "vapautusvirhe" {})))]
      (let [poikkeus (try
                       (lukitus/aja-istuntolukolla {} "testi"
                         (fn [_] (throw (ex-info "ajovirhe" {}))))
                       nil
                       (catch Exception e e))]
        (is (= "ajovirhe" (ex-message poikkeus)))
        (is (some #(= "vapautusvirhe" (ex-message %)) (.getSuppressed poikkeus)))
        (is (true? @katkaistu?))))))

(deftest pitka-ajo-estaa-toisen-ajon-myos-lukon-vanhennuttua
  (let [istuntolukko (atom nil)
        aloitettu (promise)
        jatka (promise)
        laskennat (atom 0)
        aika-loppunut? (atom false)]
    (with-redefs [jdbc/get-connection (fn [& _] (proxy [java.sql.Connection] [] (close [])))
                  jdbc/query (fn [db [sql & _] & _]
                               (let [yhteys (:connection db)]
                                 (cond
                                   (.contains sql "pg_try_advisory_lock")
                                   [{:saatu (compare-and-set! istuntolukko nil yhteys)}]
                                   (.contains sql "pg_advisory_unlock")
                                   [{:vapautettu (compare-and-set! istuntolukko yhteys nil)}])))
                  lukot/varaa-lukko! (fn [& _] (if @aika-loppunut? "uusi" "vanha"))
                  lukot/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat/aloita-tieturvallisuuspeiton-paivitys<! (fn [& _] {:id 1})
                  ajastetut-tehtavat/paata-tieturvallisuuspeiton-paivitys! (fn [& _])
                  jatkuva-ajo/aja! (fn [& _] (swap! laskennat inc) {:tila :valmis})
                  peitto/laske-laskettavat-jaksot (fn [& _]
                                                    (when (= 1 (swap! laskennat inc))
                                                      (deliver aloitettu true)
                                                      @jatka)
                                                    0)]
      (let [ajo (future (peitto/aja-tieturvallisuuspeitto {} {}))]
        (try
          (is (= true (deref aloitettu 5000 false)))
          (reset! aika-loppunut? true)
          (is (= {:tila :lukossa} (peitto/aja-tieturvallisuuspeitto {} {})))
          (is (= {:tila :lukossa}
                 (peitto/aja-tieturvallisuuspeiton-historiataytto
                   {} {:kohde :kaikki :maksimikesto-sekunteina 600})))
          (is (= 1 @laskennat))
          (finally
            (deliver jatka true)
            (deref ajo 5000 nil)))))))

(deftest vanha-ajo-ei-vapauta-uuden-ajon-lukkoa
  (let [omistaja (atom "vanha")]
    (with-redefs [lukitus/aja-istuntolukolla (fn [db _ suorita] (suorita db))
                  lukot/aseta-lukko? (fn [& _] true)
                  lukot/varaa-lukko! (fn [& _] "vanha")
                  lukot/avaa-lukko? (fn [& _] (reset! omistaja nil) true)
                  lukot/vapauta-lukko!
                  (fn [_ _ tunniste]
                    (when (= tunniste @omistaja)
                      (reset! omistaja nil)
                      true))
                  ajastetut-tehtavat/aloita-tieturvallisuuspeiton-paivitys<!
                  (fn [& _] {:id 1})
                  ajastetut-tehtavat/paata-tieturvallisuuspeiton-paivitys! (fn [& _])
                  peitto/laske-laskettavat-jaksot (fn [& _] (reset! omistaja "uusi") 0)]
      (peitto/aja-tieturvallisuuspeitto :db {})
      (is (= "uusi" @omistaja)))))

(deftest varattu-lukko-estaa-tavallisen-ajon
  (with-redefs [lukitus/aja-istuntolukolla (fn [db _ suorita] (suorita db))
                lukot/varaa-lukko! (fn [& _] nil)]
    (is (= {:tila :lukossa} (peitto/aja-tieturvallisuuspeitto :db {})))))

(deftest oma-lukko-vapautetaan-onnistumisen-ja-virheen-jalkeen
  (doseq [epaonnistu? [false true]]
    (let [omistaja (atom "oma")]
      (with-redefs [lukitus/aja-istuntolukolla (fn [db _ suorita] (suorita db))
                    lukot/varaa-lukko! (fn [& _] "oma")
                    lukot/vapauta-lukko!
                    (fn [_ _ tunniste]
                      (when (= tunniste @omistaja)
                        (reset! omistaja nil)
                        true))
                    ajastetut-tehtavat/aloita-tieturvallisuuspeiton-paivitys<!
                    (fn [& _] {:id 1})
                    ajastetut-tehtavat/paata-tieturvallisuuspeiton-paivitys! (fn [& _])
                    peitto/laske-laskettavat-jaksot
                    (fn [& _]
                      (if epaonnistu?
                        (throw (ex-info "testivirhe" {}))
                        0))]
        (if epaonnistu?
          (is (thrown-with-msg? clojure.lang.ExceptionInfo #"testivirhe"
                (peitto/aja-tieturvallisuuspeitto :db {})))
          (is (= :ok (:tila (peitto/aja-tieturvallisuuspeitto :db {})))))
        (is (nil? @omistaja))))))

(deftest paatoksen-tallennusvirhe-ei-peita-laskennan-virhetta
  (let [omistaja (atom "oma")]
    (with-redefs [lukitus/aja-istuntolukolla (fn [db _ suorita] (suorita db))
                  lukot/varaa-lukko! (fn [& _] "oma")
                  lukot/vapauta-lukko! (fn [_ _ tunniste]
                                         (when (= tunniste @omistaja)
                                           (reset! omistaja nil)
                                           true))
                  ajastetut-tehtavat/aloita-tieturvallisuuspeiton-paivitys<! (fn [& _] {:id 1})
                  ajastetut-tehtavat/paata-tieturvallisuuspeiton-paivitys!
                  (fn [_ {:keys [onnistunut]}]
                    (when-not onnistunut
                      (throw (ex-info "tallennusvirhe" {}))))
                  peitto/laske-laskettavat-jaksot (fn [& _] (throw (ex-info "laskentavirhe" {})))]
      (is (thrown-with-msg? clojure.lang.ExceptionInfo #"laskentavirhe"
            (peitto/aja-tieturvallisuuspeitto :db {})))
      (is (nil? @omistaja)))))

(deftest lukon-vapautusvirhe-ei-peita-laskennan-virhetta
  (with-redefs [lukitus/aja-istuntolukolla (fn [db _ suorita] (suorita db))
                lukot/varaa-lukko! (fn [& _] "oma")
                lukot/vapauta-lukko! (fn [& _] (throw (ex-info "vapautusvirhe" {})))
                ajastetut-tehtavat/aloita-tieturvallisuuspeiton-paivitys<! (fn [& _] {:id 1})
                ajastetut-tehtavat/paata-tieturvallisuuspeiton-paivitys! (fn [& _])
                peitto/laske-laskettavat-jaksot (fn [& _] (throw (ex-info "laskentavirhe" {})))]
    (is (thrown-with-msg? clojure.lang.ExceptionInfo #"laskentavirhe"
          (peitto/aja-tieturvallisuuspeitto :db {})))))

(deftest yoajo-jattaa-historian-kasinajolle
  (let [raja #inst "2026-10-01T00:00:00.000-00:00"
        vanha {:urakka-id 1 :jakso-alku #inst "2023-10-01T00:00:00.000-00:00"
               :jakso-loppu #inst "2023-10-15T00:00:00.000-00:00"}
        uusi {:urakka-id 1 :jakso-alku #inst "2026-10-01T00:00:00.000-00:00"
              :jakso-loppu #inst "2026-10-15T00:00:00.000-00:00"}
        tallennetut (atom [])
        ajastettu (atom nil)
        tulos {:vaadittu_pituus 0 :tarkka_pituus 0 :toleroitu_pituus 0
               :tarkka_pois_suljettu_pituus 0 :toleroitu_pois_suljettu_pituus 0
               :tarkastuksia 0 :api_tarkastuksia 0 :ui_tarkastuksia 0
               :puutteellisia_tarkastuksia 0 :laskennan_tila "ei-tarkastuksia"
               :tarkastusten_aikasumma 0M}]
    (with-redefs [ajastettu-tehtava/ajasta-paivittain (fn [_ toiminto] (reset! ajastettu toiminto) (fn []))
                  jdbc/query (fn [& _] [{:yoajon_alku raja}])
                  jdbc/db-transaction* (fn [db toiminto & _] (toiminto db))
                  lukitus/aja-istuntolukolla (fn [db _ suorita] (suorita db))
                  lukot/varaa-lukko! (fn [& _] "omistaja")
                  lukot/vapauta-lukko! (fn [& _] true)
                  kayttajat/hae-kayttaja-kayttajanimella (fn [& _] [{:id 1}])
                  ajastetut-tehtavat/aloita-tieturvallisuuspeiton-paivitys<! (fn [& _] {:id 1})
                  ajastetut-tehtavat/paivita-tieturvallisuuspeiton-paivityksen-edistyminen! (fn [& _])
                  ajastetut-tehtavat/paata-tieturvallisuuspeiton-paivitys! (fn [& _])
                  peitto-kyselyt/hae-laskettavat-tieturvallisuuspeiton-jaksot
                  (fn [_ parametrit]
                    (if (= raja (:yoajon_alku parametrit)) [uusi] [vanha uusi]))
                  peitto-kyselyt/laske-urakan-tieturvallisuuspeitto (fn [& _] [tulos])
                  peitto-kyselyt/tallenna-urakan-jakso! (fn [_ parametrit] (swap! tallennetut conj (:jakso_alku parametrit)))]
      (let [jarjestelma (component/start (assoc (peitto/->TieturvallisuuspeitonLaskenta) :db {}))]
        (try
          (@ajastettu nil)
          (is (= [(:jakso-alku uusi)] @tallennetut))
          (reset! tallennetut [])
          (peitto/aja-tieturvallisuuspeitto {} {})
          (is (= [(:jakso-alku vanha) (:jakso-alku uusi)] @tallennetut))
          (finally
            (component/stop jarjestelma)))))))

(deftest virheellinen-yoajon-alku-estaa-ajon
  (doseq [vastaus [nil [] [{}] [{:yoajon_alku "virhe"}]
                   [{:yoajon_alku #inst "2026-01-01T00:00:00Z"}
                    {:yoajon_alku #inst "2026-01-02T00:00:00Z"}]]]
    (let [ajastettu (atom nil)
          aloitettu? (atom false)]
      (with-redefs [ajastettu-tehtava/ajasta-paivittain (fn [_ toiminto] (reset! ajastettu toiminto) (fn []))
                    jdbc/query (fn [& _] vastaus)
                    lukitus/aja-istuntolukolla (fn [& _] (reset! aloitettu? true))]
        (let [jarjestelma (component/start (assoc (peitto/->TieturvallisuuspeitonLaskenta) :db {}))]
          (try
            (is (thrown-with-msg? clojure.lang.ExceptionInfo #"Yöajon alkuajan"
                  (@ajastettu nil)))
            (is (false? @aloitettu?))
            (finally
              (component/stop jarjestelma))))))))
