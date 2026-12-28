(ns harja.palvelin.palvelut.suunnittelu.uusi-kustannussuunnitelma-test
  (:require [clojure.string :as str]
            [clojure.test :refer :all]
            [com.stuartsierra.component :as component]

            [harja.pvm :as pvm]
            [harja.testi :refer :all]
            [harja.tyokalut.yleiset :refer :all]
            [harja.kyselyt.urakat :as urakat-q]
            [harja.palvelin.palvelut.suunnittelu.apurit :as apurit]
            [harja.kyselyt.indeksit :as indeksi-kyselyt]
            [harja.kyselyt.tarjous-kyselyt :as tarjous-kyselyt]
            [harja.kyselyt.rahavaraukset :as rahavaraus-kyselyt]
            [harja.kyselyt.toimenpideinstanssit :as tpi-kyselyt]
            [harja.kyselyt.tehtavaryhmat :as tehtavaryhma-kyselyt]
            [harja.kyselyt.toimenpidekoodit :as toimenpidekoodi-kyselyt]
            [harja.kyselyt.uusi-kustannussuunnitelma-kyselyt :as uusi-kust-kyselyt]

            [harja.palvelin.palvelut.muutos.muutos-palvelu :as muutos-palvelu]
            [harja.palvelin.palvelut.suunnittelu.tarjous-palvelu :as tarjous-palvelu]
            [harja.palvelin.palvelut.suunnittelu.uusi-kustannussuunnitelma-palvelu :as kust-palvelu]))

(defn jarjestelma-fixture [testit]
  (alter-var-root #'jarjestelma
    (fn [_]
      (component/start
        (component/system-map
          :db (luo-testitietokanta)
          :http-palvelin (testi-http-palvelin)
          :muutokset (component/using
                       (muutos-palvelu/->Muutos {:kehitysmoodi true})
                       [:http-palvelin :db])
          :uusi-kustannussuunnitelma (component/using
                                       (kust-palvelu/->UusiKustannussuunnitelmaPalvelu)
                                       [:http-palvelin :db])
          :tarjous (component/using
                     (tarjous-palvelu/->Tarjous)
                     [:http-palvelin :db])))))

  (testit)
  (alter-var-root #'jarjestelma component/stop))

(use-fixtures :each (compose-fixtures tietokanta-fixture jarjestelma-fixture))


(defn urakkakohtaiset-toimenpideinstanssit-toimenpiteille
  "Tietomallissa toimenpideinstanssi on kovakoodattu. Aseta toimenpideinstanssi-id urakkakohtaisista toimenpiteistä."
  [h-tietomalli urakkakohtaiset-toimenpiteet]
  (assoc h-tietomalli :toimenpiteet
    (map (fn [toimenpide]
           (let [tpi (first (filter #(= (:nimi %) (:nimi toimenpide)) urakkakohtaiset-toimenpiteet))]
             (if tpi
               (assoc toimenpide :toimenpideinstanssi-id (:toimenpideinstanssi-id tpi))
               toimenpide)))
      (:toimenpiteet h-tietomalli))))


(deftest hae-kilpailutettavat-hankinnat-tietokannasta-onnistuneesti
  (testing "Hoitovuosi 2024"
    (let [db (:db jarjestelma)
          urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
          toimenpiteet (uusi-kust-kyselyt/hae-urakan-toimenpiteet db {:urakkaid urakka-id})
          hoitovuoden-alkuvuosi 2024
          ;; Päivitä toimenpideinstanssien id:t tietokannasta haetuilla id:illä
          h-tietomalli (urakkakohtaiset-toimenpideinstanssit-toimenpiteille apurit/hankinnat-tietomalli toimenpiteet)
          ;; Poista yhteenvetorivi ennen tallennusta
          h-tietomalli (apurit/poista-yhteenvetorivi-toimenpiteilta h-tietomalli)
          _ (uusi-kust-kyselyt/tallenna-kilpailutettavat-hankinnat db +kayttaja-jvh+ urakka-id hoitovuoden-alkuvuosi (:toimenpiteet h-tietomalli))
          tiedot {:urakka-id urakka-id :hoitovuoden-alkuvuosi hoitovuoden-alkuvuosi}
          kilpailutettavat-hankinnat (kutsu-palvelua (:http-palvelin jarjestelma) :hae-kustannussuunnitelman-tiedot +kayttaja-jvh+ tiedot)
          hankinnat (get-in kilpailutettavat-hankinnat [:kustannussuunnitelma :kilpailutettavat-hankinnat])]

      (is (boolean? (:lukittu? kilpailutettavat-hankinnat)))
      (is (= (count (:toimenpiteet hankinnat)) 7))
      (is (true? (some #(str/includes? (str/lower-case (:nimi %)) "talvihoito") (:toimenpiteet hankinnat))))
      (is (= (:nimi (last (:toimenpiteet hankinnat))) "Yhteensä"))
      (is (= (:kaikki-alkukausi (last (:toimenpiteet hankinnat))) 600M))))

  (testing "Pysyvät muutokset 2025"
    (let [urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
          hoitovuoden-alkuvuosi 2025
          tiedot {:urakka-id urakka-id :hoitovuoden-alkuvuosi hoitovuoden-alkuvuosi}
          kilpailutettavat-hankinnat (kutsu-palvelua (:http-palvelin jarjestelma) :hae-kustannussuunnitelman-tiedot +kayttaja-jvh+ tiedot)
          pysyvat-muutokset (get-in kilpailutettavat-hankinnat [:kustannussuunnitelma :pysyvat-muutokset])
          pysyvat-muutokset-maara (get-in kilpailutettavat-hankinnat [:kustannussuunnitelma :pysyvat-muutokset-maara])]

      (is (= 1000 pysyvat-muutokset-maara))
      (is (= {:tavoitehinnan-muutos 1000
              :tavoitehinnan-muutos-indeksikorjattu 1374.0} (select-keys (first pysyvat-muutokset)
                                                              [:tavoitehinnan-muutos :tavoitehinnan-muutos-indeksikorjattu]))))))


(deftest tallenna-kilpailutettavat-hankinnat-tietokantaan-onnistuneesti-2021-urakalle
  (let [db (:db jarjestelma)
        urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        sopimus-id (urakat-q/urakan-paasopimus-id db urakka-id)
        hoitovuoden-alkuvuosi 2024
        ;; Poista yhteenvetorivi ennen tallennusta
        h-tietomalli (apurit/poista-yhteenvetorivi-toimenpiteilta apurit/hankinnat-tietomalli)
        tietomallin-alkukausisumma (apply + (map :alkukausi (:toimenpiteet h-tietomalli)))
        _ (uusi-kust-kyselyt/tallenna-kilpailutettavat-hankinnat db +kayttaja-jvh+ urakka-id hoitovuoden-alkuvuosi (:toimenpiteet h-tietomalli))
        alkukausi-tietokannasta (q-map (format "SELECT SUM(summa) as summa FROM kiinteahintainen_tyo
                                                  WHERE sopimus = %s
                                                    AND vuosi = %s AND kuukausi IN (10,11,12)"
                                         sopimus-id hoitovuoden-alkuvuosi))]

    (is (= (bigdec tietomallin-alkukausisumma) (bigdec (:summa (first alkukausi-tietokannasta)))))))


(deftest tallenna-kilpailutettavat-hankinnat-tietokantaan-onnistuneesti-2019-urakalle
  (let [db (:db jarjestelma)
        urakka-id (hae-urakan-id-nimella "Oulun MHU 2019-2024")
        sopimus-id (urakat-q/urakan-paasopimus-id db urakka-id)
        hoitovuoden-alkuvuosi 2020
        ;; Poista yhteenvetorivi ennen tallennusta
        h-tietomalli (apurit/poista-yhteenvetorivi-toimenpiteilta apurit/hankinnat-tietomalli)
        tietomallin-alkukausisumma (apply + (map :alkukausi (:toimenpiteet h-tietomalli)))
        _ (uusi-kust-kyselyt/tallenna-kilpailutettavat-hankinnat db +kayttaja-jvh+ urakka-id hoitovuoden-alkuvuosi (:toimenpiteet h-tietomalli))
        alkukausi-tietokannasta (q-map (format "SELECT SUM(summa) as summa FROM kiinteahintainen_tyo
                                                  WHERE sopimus = %s
                                                    AND vuosi = %s AND kuukausi IN (10,11,12)"
                                         sopimus-id hoitovuoden-alkuvuosi))]

    (is (= (bigdec tietomallin-alkukausisumma) (bigdec (:summa (first alkukausi-tietokannasta)))))))


(deftest tallenna-kilpailutettavat-hankinnat-rajapinnasta-ei-toimi
  (let [vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma) :tallenna-kilpailutettavat-hankinnat +kayttaja-jvh+ {:jee "jee"})
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))]

    (is (true? (str/includes? (:error vastaus) "Palvelun :tallenna-kilpailutettavat-hankinnat kysely ei ole validi.")))))


(deftest tallenna-kilpailutettavat-hankinnat-rajapinnasta-toimii
  (let [db (:db jarjestelma)
        urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        sopimus-id (urakat-q/urakan-paasopimus-id db urakka-id)
        hoitovuoden-alkuvuosi 2024
        toimenpiteet (uusi-kust-kyselyt/hae-urakan-toimenpiteet db {:urakkaid urakka-id})
        ;; Päivitä toimenpideinstanssien id:t tietokannasta haetuilla id:illä
        h-tietomalli (urakkakohtaiset-toimenpideinstanssit-toimenpiteille apurit/hankinnat-tietomalli toimenpiteet)
        ;; Poista yhteenvetorivi ennen tallennusta
        h-tietomalli (apurit/poista-yhteenvetorivi-toimenpiteilta h-tietomalli)
        vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma) :tallenna-kilpailutettavat-hankinnat +kayttaja-jvh+
                    (merge
                      {:urakka-id urakka-id
                       :hoitovuoden-alkuvuosi hoitovuoden-alkuvuosi
                       :kopioi-tuleville-vuosille? false
                       :muutosten-hallinta-kaytossa? false}
                      h-tietomalli))
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))

        toimenkuvat (butlast (get-in vastaus [:kustannussuunnitelma :kilpailutettavat-hankinnat :toimenpiteet]))
        alkukausi-summa-vastauksesta (apply + (map :alkukausi toimenkuvat))

        alkukausi-tietokannasta (q-map (format "SELECT * FROM kiinteahintainen_tyo
                                                  WHERE sopimus = %s
                                                    AND vuosi = %s AND kuukausi IN (10,11,12)"
                                         sopimus-id hoitovuoden-alkuvuosi))]
    (is (true? (nil? (:error vastaus))))
    (is (= (bigdec alkukausi-summa-vastauksesta) (bigdec (apply + (map :summa alkukausi-tietokannasta)))))))


(deftest tallenna-kilpailutettavat-hankinnat-rajapinnasta-tuleville-vuosille-toimii
  (let [db (:db jarjestelma)
        urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        sopimus-id (urakat-q/urakan-paasopimus-id db urakka-id)
        hoitovuoden-alkuvuosi 2021
        toimenpiteet (uusi-kust-kyselyt/hae-urakan-toimenpiteet db {:urakkaid urakka-id})
        ;; Poista yhteenvetorivi ennen tallennusta
        h-tietomalli (apurit/poista-yhteenvetorivi-toimenpiteilta apurit/hankinnat-tietomalli)
        toimenpiteet (uusi-kust-kyselyt/hae-urakan-toimenpiteet db {:urakkaid urakka-id})
        h-tietomalli (apurit/paivita-hankintojen-toimenpideinstanssi-id h-tietomalli toimenpiteet)
        vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma) :tallenna-kilpailutettavat-hankinnat +kayttaja-jvh+
                    (merge
                      {:urakka-id urakka-id
                       :hoitovuoden-alkuvuosi hoitovuoden-alkuvuosi
                       :kopioi-tuleville-vuosille? true
                       :muutosten-hallinta-kaytossa? false}
                      h-tietomalli))
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))
        toimenkuvat (get-in vastaus [:kustannussuunnitelma :kilpailutettavat-hankinnat :toimenpiteet])
        alkukausi-vastauksesta (bigdec (apply + (keep :alkukausi toimenkuvat)))



        ;; Vastauksesta saatiin kilpailutettavat hankinnat vuodelle 2021
        ;; Haetaan kilpailutettavat hankinnat myös tuleville vuosille ja tarkistetaan, että ne on kopioitu oikein
        alkukausi-tietokannasta (q-map (format "SELECT SUM(summa) as summa FROM kiinteahintainen_tyo
                                                  WHERE sopimus = %s
                                                    AND vuosi = %s AND kuukausi IN (10,11,12)"
                                         sopimus-id (inc hoitovuoden-alkuvuosi)))
        tietokantasumma (bigdec (:summa (first alkukausi-tietokannasta)))]
    (is (= (bigdec alkukausi-vastauksesta) tietokantasumma))))


(deftest tallenna-erillishankinnat-tietokantaan-onnistuneesti
  (let [db (:db jarjestelma)
        urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        sopimus-id (urakat-q/urakan-paasopimus-id db urakka-id)
        hoitovuoden-alkuvuosi 2024
        tietomallin-summa (apply + (map :summa (:erillishankinnat apurit/erillishankinnat-tietomalli)))

        hoidonjohto-tpi-id (:id (first (tpi-kyselyt/hae-urakan-toimenpideinstanssi-toimenpidekoodilla db
                                         {:urakka urakka-id
                                          :koodi "23151"})))

        _ (uusi-kust-kyselyt/tallenna-erillishankinnat db +kayttaja-jvh+ urakka-id
            (:erillishankinnat apurit/erillishankinnat-tietomalli) hoitovuoden-alkuvuosi)
        tehtavaryhma-erillishankinnat (first (tehtavaryhma-kyselyt/hae-tehtavaryhma-tunnisteella db "37d3752c-9951-47ad-a463-c1704cf22f4c"))
        erillishankinnat-tietokannasta (q-map (format "SELECT SUM(summa) as summa
                                                         FROM kustannusarvioitu_tyo
                                                  WHERE sopimus = %s
                                                    AND toimenpideinstanssi = %s
                                                    AND tehtavaryhma = %s
                                                    AND (
                                                    (vuosi = %s AND kuukausi in (10,11,12)) OR
                                                    (vuosi = %s AND kuukausi IN (1,2,3,4,5,6,7,8,9)))"
                                                sopimus-id hoidonjohto-tpi-id (:id tehtavaryhma-erillishankinnat) hoitovuoden-alkuvuosi (inc hoitovuoden-alkuvuosi)))]

    (is (= (bigdec tietomallin-summa) (bigdec (:summa (first erillishankinnat-tietokannasta)))))))


(deftest tallenna-erillishankinnat-rajapinnasta-ei-toimi
  (let [vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma) :tallenna-erillishankinnat +kayttaja-jvh+ {:jee "jee"})
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))]

    (is (true? (str/includes? (:error vastaus) "Palvelun :tallenna-erillishankinnat kysely ei ole validi.")))
    (is (true? (str/includes? (:error vastaus) "failed: (contains? % :erillishankinnat)")))))


(deftest tallenna-erillishankinnat-rajapinnasta-ei-toimi2
  (let [vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma)
                    :tallenna-erillishankinnat +kayttaja-jvh+ apurit/erillishankinnat-tietomalli)
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))]

    (is (str/includes? (:error vastaus) "Palvelun :tallenna-erillishankinnat kysely ei ole validi."))
    ;; Urakka-id puuttuu
    (is (str/includes? (:error vastaus) "failed: (contains? % :urakka-id)"))))


(deftest tallenna-erillishankinnat-rajapinnasta-toimii
  (let [urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        tietomallin-summa (apply + (map :summa (:erillishankinnat apurit/erillishankinnat-tietomalli)))
        vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma)
                    :tallenna-erillishankinnat +kayttaja-jvh+ (merge apurit/erillishankinnat-tietomalli
                                                                {:urakka-id urakka-id
                                                                 :hoitovuoden-alkuvuosi 2024}))
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))
        vastaus-summa (apply + (map :summa (get-in vastaus [:kustannussuunnitelma :erillishankinnat])))]

    ;; Ei ole erroreita
    (is (nil? (:error vastaus)))
    (is (= (bigdec tietomallin-summa) (bigdec vastaus-summa)))))


(deftest kopioi-erillishankinnat-tuleville-vuosille-toimii
  (let [urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        hoitovuoden-alkuvuosi 2021
        db (:db jarjestelma)
        sopimus-id (urakat-q/urakan-paasopimus-id db urakka-id)
        hoidonjohto-tpi-id (:id (first (tpi-kyselyt/hae-urakan-toimenpideinstanssi-toimenpidekoodilla db
                                         {:urakka urakka-id
                                          :koodi "23151"})))
        tehtavaryhma (first (tehtavaryhma-kyselyt/hae-tehtavaryhma-tunnisteella db
                              {:yksiloiva_tunniste "37d3752c-9951-47ad-a463-c1704cf22f4c"}))

        tietomallin-summa (apply + (map :summa (:erillishankinnat apurit/erillishankinnat-tietomalli)))
        vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma)
                    :tallenna-erillishankinnat +kayttaja-jvh+ (merge apurit/erillishankinnat-tietomalli
                                                                {:urakka-id urakka-id
                                                                 :hoitovuoden-alkuvuosi hoitovuoden-alkuvuosi
                                                                 :kopioi-tuleville-vuosille? true
                                                                 :muutosten-hallinta-kaytossa? false}))
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))
        vastaus-summa (apply + (map :summa (get-in vastaus [:kustannussuunnitelma :erillishankinnat])))

        ;; Hae seuraavan vuoden summa
        seuraava-vuosi (inc hoitovuoden-alkuvuosi)
        erillishankinnat-seuraava-vuosi (q-map (format "SELECT SUM(summa) as summa
                                                         FROM kustannusarvioitu_tyo
                                                  WHERE sopimus = %s
                                                    AND toimenpideinstanssi = %s
                                                    AND tehtavaryhma = %s
                                                    AND (
                                                    (vuosi = %s AND kuukausi in (10,11,12)) OR
                                                    (vuosi = %s AND kuukausi IN (1,2,3,4,5,6,7,8,9)))"
                                                 sopimus-id hoidonjohto-tpi-id (:id tehtavaryhma)
                                                 seuraava-vuosi (inc seuraava-vuosi)))]

    ;; Ei ole erroreita
    (is (nil? (:error vastaus)))
    (is (= (bigdec tietomallin-summa) (bigdec vastaus-summa)))
    (is (= (bigdec tietomallin-summa) (bigdec (:summa (first erillishankinnat-seuraava-vuosi)))))))


(deftest muokkaa-erillishankinnat-rajapinnasta-toimii
  (let [urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        ;; Tallenna ensin tietomallin tiedot
        vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma)
                    :tallenna-erillishankinnat +kayttaja-jvh+ (merge apurit/erillishankinnat-tietomalli
                                                                {:urakka-id urakka-id
                                                                 :hoitovuoden-alkuvuosi 2024}))
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))
        vastaus-erillishankinnat (into [] (get-in vastaus [:kustannussuunnitelma :erillishankinnat]))

        ;; Varmistetaan, ettei ole erroreita
        _ (is (nil? (:error vastaus)))

        ;; Tallenna muokattu tietomalli
        muokattu-vastaus (-> vastaus-erillishankinnat
                           (assoc-in [0 :summa] 1500)
                           (assoc-in [1 :summa] 2500)
                           (assoc-in [2 :summa] 3500))
        muokattu-summa (apply + (map :summa muokattu-vastaus))
        muokattu-vastaus (try
                           (kutsu-palvelua (:http-palvelin jarjestelma)
                             :tallenna-erillishankinnat +kayttaja-jvh+
                             (merge {:erillishankinnat muokattu-vastaus}
                               {:urakka-id urakka-id
                                :hoitovuoden-alkuvuosi 2024}))
                           (catch Exception e
                             (println "Tapahtui virhe:" (.getMessage e))
                             {:error (.getMessage e)}))
        muokattu-vastaus-summa (apply + (map :summa (get-in muokattu-vastaus [:kustannussuunnitelma :erillishankinnat])))]

    (is (= (bigdec muokattu-summa) (bigdec muokattu-vastaus-summa)))))


(deftest tallenna-hoidonjohtopalkkiot-tietokantaan-onnistuneesti
  (let [db (:db jarjestelma)
        urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        sopimus-id (urakat-q/urakan-paasopimus-id db urakka-id)
        hoidonjohto-tpi-id (:id (first (tpi-kyselyt/hae-urakan-toimenpideinstanssi-toimenpidekoodilla db
                                         {:urakka urakka-id
                                          :koodi "23151"})))
        hoitovuoden-alkuvuosi 2024
        tietomallin-summa (apply + (map :summa (:hoidonjohtopalkkiot apurit/hoidonjohtopalkkiot-tietomalli)))
        _ (uusi-kust-kyselyt/tallenna-hoidonjohtopalkkiot db +kayttaja-jvh+ urakka-id
            (:hoidonjohtopalkkiot apurit/hoidonjohtopalkkiot-tietomalli) hoitovuoden-alkuvuosi)
        tehtava-hoidonjohtopalkkio (first (toimenpidekoodi-kyselyt/hae-tehtava-tunnisteella db "53647ad8-0632-4dd3-8302-8dfae09908c8"))
        hoidonjohtopalkkiot-tietokannasta (q-map (format "SELECT SUM(summa) as summa
                                                            FROM kustannusarvioitu_tyo
                                                           WHERE sopimus = %s
                                                             AND toimenpideinstanssi = %s
                                                             AND tehtava = %s
                                                             AND (
                                                                  (vuosi = %s AND kuukausi in (10,11,12)) OR
                                                                  (vuosi = %s AND kuukausi IN (1,2,3,4,5,6,7,8,9)))"
                                                   sopimus-id hoidonjohto-tpi-id (:id tehtava-hoidonjohtopalkkio)
                                                   hoitovuoden-alkuvuosi (inc hoitovuoden-alkuvuosi)))]

    (is (= (bigdec tietomallin-summa) (bigdec (:summa (first hoidonjohtopalkkiot-tietokannasta)))))))


(deftest tallenna-hoidonjohtopalkkiot-rajapinnasta-ei-toimi
  (let [vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma) :tallenna-hoidonjohtopalkkiot +kayttaja-jvh+ {:jee "jee"})
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))]

    (is (true? (str/includes? (:error vastaus) "Palvelun :tallenna-hoidonjohtopalkkiot kysely ei ole validi.")))
    (is (true? (str/includes? (:error vastaus) "failed: (contains? % :hoidonjohtopalkkiot)")))))


(deftest tallenna-hoidonjohtopalkkiot-rajapinnasta-toimii
  (let [db (:db jarjestelma)
        urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        sopimus-id (urakat-q/urakan-paasopimus-id db urakka-id)
        hoidonjohto-tpi-id (:id (first (tpi-kyselyt/hae-urakan-toimenpideinstanssi-toimenpidekoodilla db
                                         {:urakka urakka-id
                                          :koodi "23151"})))
        tehtava-id (:id (first (toimenpidekoodi-kyselyt/hae-tehtava-tunnisteella db {:tunniste "53647ad8-0632-4dd3-8302-8dfae09908c8"})))
        hoitovuoden-alkuvuosi 2021
        vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma) :tallenna-hoidonjohtopalkkiot +kayttaja-jvh+
                    (merge {:urakka-id urakka-id
                            :hoitovuoden-alkuvuosi hoitovuoden-alkuvuosi
                            :kopioi-tuleville-vuosille? false
                            :muutosten-hallinta-kaytossa? false}
                      apurit/hoidonjohtopalkkiot-tietomalli))
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))

        tietomallin-summa (apply + (map :summa (:hoidonjohtopalkkiot apurit/hoidonjohtopalkkiot-tietomalli)))

        hoidonjohtopalkkiot-tietokannasta (q-map (format "SELECT SUM(summa) as summa
                                                            FROM kustannusarvioitu_tyo
                                                           WHERE sopimus = %s
                                                             AND toimenpideinstanssi = %s
                                                             AND tehtava = %s
                                                             AND (
                                                                  (vuosi = %s AND kuukausi in (10,11,12)) OR
                                                                  (vuosi = %s AND kuukausi IN (1,2,3,4,5,6,7,8,9)))"
                                                   sopimus-id hoidonjohto-tpi-id tehtava-id
                                                   hoitovuoden-alkuvuosi (inc hoitovuoden-alkuvuosi)))]
    (is (nil? (:error vastaus)))
    (is (= (bigdec tietomallin-summa) (bigdec (:summa (first hoidonjohtopalkkiot-tietokannasta)))))))


(deftest tallenna-hoidonjohtopalkkiot-tuleville-vuosille-toimi
  (let [hoitovuoden-alkuvuosi 2021
        seuraava-vuosi 2023
        urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        hae-tulevaisuudessa-arvoja-fn (fn [vuosi]
                                        (kutsu-palvelua
                                          (:http-palvelin jarjestelma)
                                          :hae-kustannussuunnitelman-tiedot +kayttaja-jvh+
                                          {:urakka-id urakka-id :hoitovuoden-alkuvuosi vuosi}))

        kustannussuunnitelma (hae-tulevaisuudessa-arvoja-fn seuraava-vuosi)
        tulevaisuudessa-arvoja-ennen? (get-in kustannussuunnitelma [:tulevaisuudessa-arvoja? :hoidonjohtopalkkiot])

        vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma) :tallenna-hoidonjohtopalkkiot +kayttaja-jvh+
                    (merge {:urakka-id urakka-id
                            :hoitovuoden-alkuvuosi hoitovuoden-alkuvuosi
                            :kopioi-tuleville-vuosille? true
                            :muutosten-hallinta-kaytossa? false}
                      apurit/hoidonjohtopalkkiot-tietomalli))
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))

        kustannussuunnitelma (hae-tulevaisuudessa-arvoja-fn seuraava-vuosi)
        tulevaisuudessa-arvoja-jalkeen? (get-in kustannussuunnitelma [:tulevaisuudessa-arvoja? :hoidonjohtopalkkiot])]
    (is (nil? (:error vastaus)))
    (is (false? tulevaisuudessa-arvoja-ennen?))
    (is (true? tulevaisuudessa-arvoja-jalkeen?))))


(deftest tallenna-hoidonjohtopalkkiot-rajapinnasta-ei-toimi2
  (let [vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma)
                    :tallenna-hoidonjohtopalkkiot +kayttaja-jvh+ apurit/hoidonjohtopalkkiot-tietomalli)
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))]

    (is (true? (str/includes? (:error vastaus) "Palvelun :tallenna-hoidonjohtopalkkiot kysely ei ole validi.")))
    ;; Urakka-id puuttuu
    (is (true? (str/includes? (:error vastaus) "failed: (contains? % :urakka-id)")))))


(deftest tallenna-hoidonjohtopalkkiot-rajapinnasta-toimii-2
  (let [urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        tietomallin-summa (apply + (map :summa (:hoidonjohtopalkkiot apurit/hoidonjohtopalkkiot-tietomalli)))
        vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma)
                    :tallenna-hoidonjohtopalkkiot +kayttaja-jvh+ (merge apurit/hoidonjohtopalkkiot-tietomalli
                                                                   {:urakka-id urakka-id
                                                                    :hoitovuoden-alkuvuosi 2024}))
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))
        vastaus-summa (apply + (map :summa (get-in vastaus [:kustannussuunnitelma :hoidonjohtopalkkiot])))]

    ;; Ei ole erroreita
    (is (nil? (:error vastaus)))
    (is (= (bigdec tietomallin-summa) (bigdec vastaus-summa)))))


(deftest muokkaa-hoidonjohtopalkkiot-rajapinnasta-toimii
  (let [urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        ;; Tallenna ensin tietomallin tiedot
        vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma)
                    :tallenna-hoidonjohtopalkkiot +kayttaja-jvh+ (merge apurit/hoidonjohtopalkkiot-tietomalli
                                                                   {:urakka-id urakka-id
                                                                    :hoitovuoden-alkuvuosi 2024}))
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))
        vastaus-hoidonjohtopalkkiot (into [] (get-in vastaus [:kustannussuunnitelma :hoidonjohtopalkkiot]))

        ;; Varmistetaan, ettei ole erroreita
        _ (is (nil? (:error vastaus)))

        ;; Tallenna muokattu tietomalli
        muokattu-vastaus (-> vastaus-hoidonjohtopalkkiot
                           (assoc-in [0 :summa] 1500)
                           (assoc-in [1 :summa] 2500)
                           (assoc-in [2 :summa] 3500))
        muokattu-summa (apply + (map :summa muokattu-vastaus))
        muokattu-vastaus (try
                           (kutsu-palvelua (:http-palvelin jarjestelma)
                             :tallenna-hoidonjohtopalkkiot +kayttaja-jvh+
                             (merge {:hoidonjohtopalkkiot muokattu-vastaus}
                               {:urakka-id urakka-id
                                :hoitovuoden-alkuvuosi 2024}))
                           (catch Exception e
                             (println "Tapahtui virhe:" (.getMessage e))
                             {:error (.getMessage e)}))
        muokattu-vastaus-summa (apply + (map :summa (get-in muokattu-vastaus [:kustannussuunnitelma :hoidonjohtopalkkiot])))]

    (is (= (bigdec muokattu-summa) (bigdec muokattu-vastaus-summa)))))


;; Johto- ja hallintokorvaukset
(deftest tallenna-johto-ja-hallintokorvaukset-2019-rajapinnasta-toimii
  (let [urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        tietomallin-summa (apply + (map
                                     (fn [kuukausi]
                                       (* (or (:tunnit kuukausi) 0) (or (:tuntipalkka kuukausi) 0)))
                                     (flatten (map :kuukaudet (:johto-ja-hallintokorvaukset-2019 apurit/johto-ja-hallinto-tietomalli-2019)))))
        vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma)
                    :tallenna-johto-ja-hallintokorvaukset-2019 +kayttaja-jvh+ (merge apurit/johto-ja-hallinto-tietomalli-2019
                                                                                {:urakka-id urakka-id
                                                                                 :hoitovuoden-alkuvuosi 2024}))
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))
        vastaus-summa (apply + (map :summa (get-in vastaus [:kustannussuunnitelma :johto-ja-hallintokorvaukset])))]

    ;; Ei ole erroreita
    (is (nil? (:error vastaus)))
    (is (= (bigdec (round2 tietomallin-summa 2)) (bigdec (round2 vastaus-summa 2))))
    ;; Viimeinen rivi on "Muut kulut"
    (is (= "Muut kulut" (:toimenkuva (last (get-in vastaus [:kustannussuunnitelma :johto-ja-hallintokorvaukset])))))))


(deftest kopioi-johto-ja-hallintokorvaukset-2019-tuleville-vuosille-toimii
  (let [urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        hoitokauden-alkuvuosi 2021
        tietomallin-summa (apply + (map
                                     (fn [kuukausi]
                                       (* (or (:tunnit kuukausi) 0) (or (:tuntipalkka kuukausi) 0)))
                                     (flatten (map :kuukaudet (:johto-ja-hallintokorvaukset-2019 apurit/johto-ja-hallinto-tietomalli-2019)))))
        vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma)
                    :tallenna-johto-ja-hallintokorvaukset-2019 +kayttaja-jvh+ (merge apurit/johto-ja-hallinto-tietomalli-2019
                                                                                {:urakka-id urakka-id
                                                                                 :hoitovuoden-alkuvuosi hoitokauden-alkuvuosi
                                                                                 :kopioi-tuleville-vuosille? true
                                                                                 :muutosten-hallinta-kaytossa? false}))
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))
        vastaus-summa (apply + (map :summa (get-in vastaus [:kustannussuunnitelma :johto-ja-hallintokorvaukset])))

        ;; Hae seuraavan vuoden summa
        seuraava-vuosi (inc hoitokauden-alkuvuosi)
        toimenkuvat-seuraava-vuosi (q-map (format "SELECT *
                                                            FROM johto_ja_hallintokorvaus
                                                           WHERE \"urakka-id\" = %s
                                                             AND (
                                                                  (vuosi = %s AND kuukausi in (10,11,12)) OR
                                                                  (vuosi = %s AND kuukausi IN (1,2,3,4,5,6,7,8,9)))"
                                            urakka-id seuraava-vuosi (inc seuraava-vuosi)))]

    ;; Ei ole erroreita
    (is (nil? (:error vastaus)))
    (is (= (bigdec (round2 tietomallin-summa 2)) (bigdec (round2 vastaus-summa 2))))
    (is (= (bigdec (round2 2 tietomallin-summa)) (bigdec (round2 2 (apply + (map :tuntipalkka toimenkuvat-seuraava-vuosi))))))
    ;; Viimeinen rivi on "Muut kulut"
    (is (= "Muut kulut" (:toimenkuva (last (get-in vastaus [:kustannussuunnitelma :johto-ja-hallintokorvaukset])))))))


(deftest muokkaa-johto-ja-hallintokorvaukset-2025-rajapinnasta-toimii
  (let [urakka-id (hae-urakan-id-nimella "Kittilän MHU 2025-2030")
        hoitovuoden-alkuvuosi 2025
        ;; Tallenna ensin tietomallin tiedot
        vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma)
                    :tallenna-johto-ja-hallintokorvaukset-2025 +kayttaja-jvh+ (merge apurit/johto-ja-hallinto-tietomalli-2025
                                                                                {:urakka-id urakka-id
                                                                                 :hoitovuoden-alkuvuosi hoitovuoden-alkuvuosi}))
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))
        vastaus-toimenkuvat (into [] (get-in vastaus [:kustannussuunnitelma :johto-ja-hallintokorvaukset]))

        ;; Varmistetaan, ettei ole erroreita
        _ (is (nil? (:error vastaus)))

        ;; Tallenna muokattu tietomalli
        muokattu-vastaus (-> vastaus-toimenkuvat
                           (assoc-in [0 :summa] 1500)
                           (assoc-in [1 :summa] 2500)
                           (assoc-in [2 :summa] 3500))
        muokattu-summa (apply + (map :summa muokattu-vastaus))
        muokattu-vastaus (try
                           (kutsu-palvelua (:http-palvelin jarjestelma)
                             :tallenna-johto-ja-hallintokorvaukset-2025 +kayttaja-jvh+
                             (merge {:johto-ja-hallintokorvaukset-2025 muokattu-vastaus}
                               {:urakka-id urakka-id
                                :hoitovuoden-alkuvuosi hoitovuoden-alkuvuosi}))
                           (catch Exception e
                             (println "Tapahtui virhe:" (.getMessage e))
                             {:error (.getMessage e)}))
        muokattu-vastaus-summa (apply +
                                 (map :summa (get-in muokattu-vastaus [:kustannussuunnitelma :johto-ja-hallintokorvaukset])))]

    (is (= (bigdec muokattu-summa) (bigdec muokattu-vastaus-summa)))
    ;; Viimeinen rivi ei ole "Muut kulut" - -25 urakoilla ei ole muita kuluja
    (is (not= "Muut kulut" (:toimenkuva (last (get-in vastaus [:kustannussuunnitelma :johto-ja-hallintokorvaukset])))))))


(deftest kopioi-johto-ja-hallintokorvaukset-2025-tuleville-vuosille-toimii
  (let [urakka-id (hae-urakan-id-nimella "Kittilän MHU 2025-2030")
        hoitovuoden-alkuvuosi 2025
        ;; Tallenna ensin tietomallin tiedot
        vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma)
                    :tallenna-johto-ja-hallintokorvaukset-2025 +kayttaja-jvh+ (merge apurit/johto-ja-hallinto-tietomalli-2025
                                                                                {:urakka-id urakka-id
                                                                                 :hoitovuoden-alkuvuosi hoitovuoden-alkuvuosi
                                                                                 :kopioi-tuleville-vuosille? true
                                                                                 :muutosten-hallinta-kaytossa? true}))
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))
        vastaus-toimenkuvat (into [] (get-in vastaus [:kustannussuunnitelma :johto-ja-hallintokorvaukset]))
        vastaus-toimenkuvat (into [] (get-in vastaus [:kustannussuunnitelma :johto-ja-hallintokorvaukset]))
        vastaus-summa (apply + (map :summa vastaus-toimenkuvat))
        ;; Varmistetaan, ettei ole erroreita
        _ (is (nil? (:error vastaus)))

        ;; Hae seuraavan vuoden summa
        seuraava-vuosi (inc hoitovuoden-alkuvuosi)
        toimenkuvat-seuraava-vuosi (q-map (format "SELECT *
                                                            FROM johto_ja_hallintokorvaus
                                                           WHERE \"urakka-id\" = %s
                                                             AND (
                                                                  (vuosi = %s AND kuukausi in (10,11,12)) OR
                                                                  (vuosi = %s AND kuukausi IN (1,2,3,4,5,6,7,8,9)))"
                                            urakka-id seuraava-vuosi (inc seuraava-vuosi)))]
    (is (= (bigdec (round2 2 vastaus-summa)) (bigdec (round2 2 (apply + (map :tuntipalkka toimenkuvat-seuraava-vuosi))))))))


(deftest muokkaa-johto-ja-hallintokorvaukset-2019-rajapinnasta-toimii
  (let [urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        ;; Tallenna ensin tietomallin tiedot
        vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma)
                    :tallenna-johto-ja-hallintokorvaukset-2019 +kayttaja-jvh+ (merge apurit/johto-ja-hallinto-tietomalli-2019
                                                                                {:urakka-id urakka-id
                                                                                 :hoitovuoden-alkuvuosi 2024}))
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))
        vastaus-hoidonjohtopalkkiot (into [] (get-in vastaus [:kustannussuunnitelma :johto-ja-hallintokorvaukset]))

        ;; Varmistetaan, ettei ole erroreita
        _ (is (nil? (:error vastaus)))

        ;; Tallenna muokattu tietomalli
        muokattu-vastaus (-> vastaus-hoidonjohtopalkkiot
                           (assoc-in [0 :kuukaudet 0 :tuntipalkka] 1500)
                           (assoc-in [1 :kuukaudet 0 :tuntipalkka] 2500)
                           (assoc-in [2 :kuukaudet 0 :tuntipalkka] 3500))
        muokattu-summa (apply + (map
                                  (fn [rivi]
                                    (* (or (:tunnit rivi) 0) (or (:tuntipalkka rivi) 0)))
                                  (flatten (map :kuukaudet muokattu-vastaus))))
        muokattu-vastaus (try
                           (kutsu-palvelua (:http-palvelin jarjestelma)
                             :tallenna-johto-ja-hallintokorvaukset-2019 +kayttaja-jvh+
                             (merge {:johto-ja-hallintokorvaukset-2019 muokattu-vastaus}
                               {:urakka-id urakka-id
                                :hoitovuoden-alkuvuosi 2024}))
                           (catch Exception e
                             (println "Tapahtui virhe:" (.getMessage e))
                             {:error (.getMessage e)}))

        muokattu-vastaus-summa (apply +
                                 (map #(or (:yhteensa-kk %) 0)
                                   (flatten (map :kuukaudet (get-in muokattu-vastaus [:kustannussuunnitelma :johto-ja-hallintokorvaukset])))))]

    (is (= (bigdec muokattu-summa) (bigdec muokattu-vastaus-summa)))))


(deftest testaa-kasin-syotettava-kattohinta-2021-urakalle
  (let [kayttaja-id (:id +kayttaja-jvh+)
        urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        hoitovuoden-alkuvuosi 2024
        ;; Poistetaan kaikki tarjoukseen liittyvä tietokannasta
        _ (apurit/poista-tarjoukset-tietokannasta! urakka-id)
        ;; Lisätään ensin kilpailutettavat hankinnat - Poista yhteenvetorivi ennen tallennusta
        h-tietomalli (apurit/poista-yhteenvetorivi-toimenpiteilta apurit/hankinnat-tietomalli)
        _ (uusi-kust-kyselyt/tallenna-kilpailutettavat-hankinnat (:db jarjestelma) +kayttaja-jvh+ urakka-id hoitovuoden-alkuvuosi (:toimenpiteet h-tietomalli))
        ;; Lisätään erillishankinnat
        _ (uusi-kust-kyselyt/tallenna-erillishankinnat (:db jarjestelma) +kayttaja-jvh+ urakka-id
            (:erillishankinnat apurit/erillishankinnat-tietomalli) hoitovuoden-alkuvuosi)
        ;; Lisätään hoidonjohtopalkkiot
        _ (uusi-kust-kyselyt/tallenna-hoidonjohtopalkkiot (:db jarjestelma) +kayttaja-jvh+ urakka-id
            (:hoidonjohtopalkkiot apurit/hoidonjohtopalkkiot-tietomalli) hoitovuoden-alkuvuosi)
        ;; Lisätään johto- ja hallintokorvaukset
        _ (uusi-kust-kyselyt/tallenna-johto-ja-hallintokorvaukset (:db jarjestelma) +kayttaja-jvh+ urakka-id
            (:johto-ja-hallintokorvaukset-2019 apurit/johto-ja-hallinto-tietomalli-2019) hoitovuoden-alkuvuosi)

        ;; Rahavaraukset vaativat tarjouksen täyttämisen.

        ;; Käytetään kattohintana 1.1 x tavoitehintaa
        kattohintakerroin 1.1

        ;; Haetaan urakan rahavaraukset
        rahavaraukset (rahavaraus-kyselyt/hae-urakan-rahavaraukset (:db jarjestelma) {:urakka_id urakka-id})
        ;; Vuodet tietomallista
        vuodet (tarjous-kyselyt/vuodet-tietomallista apurit/tarjous-tietomalli-2019)
        tarjous (apurit/muodosta-tarjous-rahavarauksista rahavaraukset vuodet)
        vahvistetut-vuodet #{}
        _ (tarjous-kyselyt/tallenna-tarjous-tietokantaan (:db jarjestelma) urakka-id kayttaja-id tarjous vahvistetut-vuodet)

        ;; Vahvistetaan tavoite ja kattohinta
        tiedot {:urakka-id urakka-id
                :hoitovuoden-alkuvuosi hoitovuoden-alkuvuosi
                :vahvista? true
                :paivitetty-kattohinta 5} ;; Bäkkärin pitäisi jättää tämä huomioimatta 2024 urakoilla
        vastaus (try
                  (kutsu-palvelua (:http-palvelin jarjestelma)
                    :vahvista-tavoite-ja-kattohinta +kayttaja-jvh+ tiedot)
                  (catch Exception e
                    (println "Tapahtui virhe:" (.getMessage e))
                    {:error (.getMessage e)}))

        _ (is (true? (get-in vastaus [:kustannussuunnitelma :vahvistettu?])) "Vahvistettu pitäisi olla true")

        ;; Haetaan kustannussuunnitelma ja tarkistetaan kattohinta
        kustannussuunnitelma (kutsu-palvelua (:http-palvelin jarjestelma)
                               :hae-kustannussuunnitelman-tiedot +kayttaja-jvh+
                               {:urakka-id urakka-id :hoitovuoden-alkuvuosi hoitovuoden-alkuvuosi})

        tavoitehinta (get-in kustannussuunnitelma [:kustannussuunnitelma :hoitovuoden-alun-tavoitehinta])
        kattohinta (bigdec (round2 2 (get-in kustannussuunnitelma [:kustannussuunnitelma :hoitovuoden-alun-kattohinta])))

        ;; Tarkistetaan että kattohinta on 1.1 x tavoitehinta 2021 alkavalla urakalla
        _ (is (false? (get-in kustannussuunnitelma [:kustannussuunnitelma :muokkaa-kattohinta-kasin])) "2024 urakoilla ei voi muokata kattohintaa käsin")
        _ (is (<= 0.0M kattohinta))
        odotettu-kattohinta (bigdec (round2 2 (* kattohintakerroin tavoitehinta)))
        _ (is (= kattohinta odotettu-kattohinta)
            (str "Kattohinnan pitäisi olla " kattohintakerroin " x tavoitehinta. Tavoitehinta: " tavoitehinta ", odotettu kattohinta: " odotettu-kattohinta ", todellinen kattohinta: " kattohinta))]))


(deftest testaa-kasin-syotettava-kattohinta-2019-urakalle
  (let [db (:db jarjestelma)
        kayttaja-id (:id +kayttaja-jvh+)
        urakka-id (hae-urakan-id-nimella "Oulun MHU 2019-2024")
        urakan-tiedot (first (urakat-q/hae-urakan-tiedot db urakka-id))
        hoitovuoden-alkuvuosi 2021
        hoitovuosinumero (pvm/hoitokausivuosi->mhu-hoitovuosi-nro (:alkupvm urakan-tiedot) hoitovuoden-alkuvuosi)
        ;; Poistetaan kaikki tarjoukseen liittyvä tietokannasta
        _ (apurit/poista-tarjoukset-tietokannasta! urakka-id)
        ;; Haetaan urakan rahavaraukset
        rahavaraukset (rahavaraus-kyselyt/hae-urakan-rahavaraukset (:db jarjestelma) {:urakka_id urakka-id})
        ;; Vuodet tietomallista
        vuodet (tarjous-kyselyt/vuodet-tietomallista apurit/tarjous-tietomalli-2019)
        tarjous (apurit/muodosta-tarjous-rahavarauksista rahavaraukset vuodet)
        ;; Lisää käsin kattohinta tarjouksen vuosille
        hoitovuoden-kattohinta 21
        kattohinta-rivi {:nimi "Tarjouksen kattohinta" :osio "yhteensa"
                         :hoitovuosittaiset-arvot [{:vuosi 2019 :summa 11}
                                                   {:vuosi 2020 :summa hoitovuoden-kattohinta}
                                                   {:vuosi 2021 :summa 8500}
                                                   {:vuosi 2022 :summa 7000}
                                                   {:vuosi 2023 :summa 8000}]
                         :yhteensa 11532}
        tarjous (update tarjous :tarjous #(conj % kattohinta-rivi))
        ;; 2019-urakoille ei anneta kattohintakerrointa, vaan kattohinta syötetään käsin urakan_parametrit-tauluun
        kattohintakerroin nil
        vahvistetut-vuodet #{}
        ;; Mahdollistetaan kustiksen vahvistus
        ;; Lisätään ensin kilpailutettavat hankinnat - Poista yhteenvetorivi ennen tallennusta
        h-tietomalli (apurit/poista-yhteenvetorivi-toimenpiteilta apurit/hankinnat-tietomalli)
        toimenpiteet (uusi-kust-kyselyt/hae-urakan-toimenpiteet db {:urakkaid urakka-id})
        h-tietomalli (apurit/paivita-hankintojen-toimenpideinstanssi-id h-tietomalli toimenpiteet)
        _ (uusi-kust-kyselyt/tallenna-kilpailutettavat-hankinnat (:db jarjestelma) +kayttaja-jvh+ urakka-id hoitovuoden-alkuvuosi (:toimenpiteet h-tietomalli))

        ;; Lisätään erillishankinnat
        _ (uusi-kust-kyselyt/tallenna-erillishankinnat (:db jarjestelma) +kayttaja-jvh+ urakka-id
            (:erillishankinnat apurit/erillishankinnat-tietomalli) hoitovuoden-alkuvuosi)
        ;; Lisätään hoidonjohtopalkkiot
        _ (uusi-kust-kyselyt/tallenna-hoidonjohtopalkkiot (:db jarjestelma) +kayttaja-jvh+ urakka-id
            (:hoidonjohtopalkkiot apurit/hoidonjohtopalkkiot-tietomalli) hoitovuoden-alkuvuosi)
        ;; Lisätään johto- ja hallintokorvaukset
        _ (uusi-kust-kyselyt/tallenna-johto-ja-hallintokorvaukset (:db jarjestelma) +kayttaja-jvh+ urakka-id
            (:johto-ja-hallintokorvaukset-2019 apurit/johto-ja-hallinto-tietomalli-2019) hoitovuoden-alkuvuosi)
        ;; Tarjous
        _ (tarjous-kyselyt/tallenna-tarjous-tietokantaan (:db jarjestelma) urakka-id kayttaja-id tarjous vahvistetut-vuodet)

        kasin-paivitetty-kattohinta 1500000M
        tiedot2 {:urakka-id urakka-id
                 :hoitovuoden-alkuvuosi hoitovuoden-alkuvuosi
                 :vahvista? true
                 :paivitetty-kattohinta kasin-paivitetty-kattohinta}

        toimiva-vastaus (try
                          (kutsu-palvelua (:http-palvelin jarjestelma)
                            :vahvista-tavoite-ja-kattohinta +kayttaja-jvh+ tiedot2)
                          (catch Exception e
                            (println "Tapahtui virhe:" e (.getMessage e))
                            {:error (.getMessage e)}))
        dbtavoite (first (q-map (format "SELECT * from urakka_tavoite where urakka = %s AND hoitokausi = %s" urakka-id hoitovuosinumero)))]
    (is (true? (get-in toimiva-vastaus [:kustannussuunnitelma :vahvistettu?])) "Vahvistettu pitäisi olla true")
    (is (= (:kattohinta dbtavoite) kasin-paivitetty-kattohinta) "urakka_tavoite -taulusta löytyy oikea kattohinta")
    (is (= kasin-paivitetty-kattohinta (get-in toimiva-vastaus [:kustannussuunnitelma :hoitovuoden-alun-kattohinta])) "Käsin asetettu kattohinta täsmää")))


(deftest paivita-tavoite-ja-kattohinta-toimii-muutoksilla-ja-ilman
  (let [db (:db jarjestelma)
        urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        urakan-tiedot (first (urakat-q/hae-urakan-tiedot (:db jarjestelma) urakka-id))
        urakan-parametrit (first (urakat-q/hae-urakan-parametrit (:db jarjestelma) {:urakkaid urakka-id}))
        kattohintakerroin (:hoitokauden_lopun_kattohinta_kerroin urakan-parametrit)
        ;; Poistetaan kaikki tarjoukseen liittyvä tietokannasta
        _ (apurit/poista-tarjoukset-tietokannasta! urakka-id)
        urakan-indeksit (indeksi-kyselyt/hae-urakan-indeksikertoimet (:db jarjestelma) urakka-id)
        toimenpiteet (uusi-kust-kyselyt/hae-urakan-toimenpiteet (:db jarjestelma) {:urakkaid urakka-id})
        hoitovuoden-alkuvuosi 2024
        hoitokausinumero (pvm/hoitokausivuosi->mhu-hoitovuosi-nro (:alkupvm urakan-tiedot) hoitovuoden-alkuvuosi)
        hae-tavoitetiedot (fn [urakka-id hoitokausinumero]
                            (q-map (format "SELECT tavoitehinta, tavoitehinta_indeksikorjattu, kattohinta, kattohinta_indeksikorjattu
                                        FROM urakka_tavoite WHERE urakka = %s AND hoitokausi = %s"
                                     urakka-id hoitokausinumero)))

        ;; Poistetaan kaikki tiedot, jotta tavoitehinnan laskenta menee varmasti uudestaan
        _ (u (format "DELETE FROM kiinteahintainen_tyo WHERE sopimus = %s AND ((vuosi = %s AND kuukausi IN (10,11,12))
        OR (vuosi = %s AND kuukausi IN (1,2,3,4,5,6,7,8,9)))"
               (hae-sopimus-id-urakka-idlla urakka-id) hoitovuoden-alkuvuosi (inc hoitovuoden-alkuvuosi)))
        _ (u (format "DELETE FROM kustannusarvioitu_tyo WHERE sopimus = %s AND ((vuosi = %s AND kuukausi IN (10,11,12))
        OR (vuosi = %s AND kuukausi IN (1,2,3,4,5,6,7,8,9)))"
               (hae-sopimus-id-urakka-idlla urakka-id) hoitovuoden-alkuvuosi (inc hoitovuoden-alkuvuosi)))
        _ (u (format "DELETE FROM johto_ja_hallintokorvaus WHERE \"urakka-id\" = %s AND ((vuosi = %s AND kuukausi IN (10,11,12))
        OR (vuosi = %s AND kuukausi IN (1,2,3,4,5,6,7,8,9)))"
               urakka-id hoitovuoden-alkuvuosi (inc hoitovuoden-alkuvuosi)))
        _ (u (format "DELETE FROM urakka_tavoite WHERE urakka = %s AND hoitokausi = %s" urakka-id hoitokausinumero))

        ;; Hankinnat - Päivitä toimenpideinstanssien id:t tietokannasta haetuilla id:illä
        h-tietomalli (urakkakohtaiset-toimenpideinstanssit-toimenpiteille apurit/hankinnat-tietomalli toimenpiteet)
        h-tietomalli (apurit/poista-yhteenvetorivi-toimenpiteilta h-tietomalli)
        hankinnat-yhteensa (bigdec (apply + (map :yhteensa (:toimenpiteet h-tietomalli))))
        hankinnat-indeksikorjattu-yhteensa (bigdec (indeksi-kyselyt/indeksikorjaa (indeksi-kyselyt/indeksikerroin urakan-indeksit hoitokausinumero) hankinnat-yhteensa))

        ;; Valmistellaan testejä varten muutostiedot
        ei-muutosta nil
        muutos '({:tavoitehinnan-muutos 1200 :tyyppi "pysyva"} {:tavoitehinnan-muutos 1300 :tyyppi "pysyva"})
        muutos-yhteensa 2500
        muutos-yhteensa-indeksikorjattu (bigdec (indeksi-kyselyt/indeksikorjaa (indeksi-kyselyt/indeksikerroin urakan-indeksit hoitokausinumero) muutos-yhteensa))

        ;; Tallenna hankinnat
        _ (uusi-kust-kyselyt/tallenna-kilpailutettavat-hankinnat db +kayttaja-jvh+ urakka-id hoitovuoden-alkuvuosi (:toimenpiteet h-tietomalli))

        ;; Tallenna tarjous
        tarjous (apurit/generoi-tarjous-tasmaa-kustannuksia
                  urakka-id
                  hankinnat-yhteensa
                  0
                  0)
        tallennettu-tarjous (tarjous-kyselyt/tallenna-tarjous-tietokantaan (:db jarjestelma) urakka-id (:id +kayttaja-jvh+) tarjous #{})

        ;; Tallennetaan tavoite- ja kattohintahinta, kun muutostenhallinta ei ole käytössä (välitetään funktiolle kustannussunnitelman tavoitehintaan kuuluvat yhteen laskettuna).
        _ (uusi-kust-kyselyt/paivita-tavoite-ja-kattohinta db (:id +kayttaja-jvh+) urakka-id hoitovuoden-alkuvuosi ei-muutosta {:yhteenlaskettu-tavoitehinta hankinnat-yhteensa})
        tavoitetiedot-ei-muutostehallintaa (first (hae-tavoitetiedot urakka-id hoitokausinumero))

        ;; Testataan muutoksen huomiointia tavoite- ja kattohinnan päivityksessä. Testi ei testaa muutostenhallintaa koko laajuudessaan, siksi mukana vain testissä tarvittu tieto.
        _ (uusi-kust-kyselyt/paivita-tavoite-ja-kattohinta db (:id +kayttaja-jvh+) urakka-id hoitovuoden-alkuvuosi muutos {:yhteenlaskettu-tavoitehinta hankinnat-yhteensa})
        tavoitetiedot-ei-muutostehallintaa-muutoksella (first (hae-tavoitetiedot urakka-id hoitokausinumero))

        ;; Päivitetään muutostenhallinta käyttöön ja tallennetaan tavoite- ja kattohinta uudelleen.
        _ (u (format "UPDATE urakka_parametrit SET muutosten_hallinta = TRUE WHERE urakkaid = %s;" urakka-id))
        _ (uusi-kust-kyselyt/paivita-tavoite-ja-kattohinta db (:id +kayttaja-jvh+) urakka-id hoitovuoden-alkuvuosi ei-muutosta)
        tavoitetiedot-muutostenhallinta (first (hae-tavoitetiedot urakka-id hoitokausinumero))

        _ (uusi-kust-kyselyt/paivita-tavoite-ja-kattohinta db (:id +kayttaja-jvh+) urakka-id hoitovuoden-alkuvuosi muutos)
        tavoitetiedot-muutostenhallinta-muutoksella (first (hae-tavoitetiedot urakka-id hoitokausinumero))]

    ;; Lopputuloksen tarkastelu: ei muutostenhallintaa, ei muutoksia
    (is (= (:tavoitehinta tavoitetiedot-ei-muutostehallintaa) hankinnat-yhteensa) "Muutostenhallinta ei ole käytössä. Edellisiltä hoitovuosilta ei ole muutoksia. Tavoitehinnan pitäisi vastata hankintojen summaa.")
    (is (= (:tavoitehinta_indeksikorjattu tavoitetiedot-ei-muutostehallintaa) hankinnat-indeksikorjattu-yhteensa) "Muutostenhallinta ei ole käytössä. Edellisiltä hoitovuosilta ei ole muutoksia. Indeksikorjatun tavoitehinnan pitäisi vastata indeksikorjattujen hankintojen summaa")
    (is (= (:kattohinta tavoitetiedot-ei-muutostehallintaa) (* kattohintakerroin hankinnat-yhteensa)) "Muutostenhallinta ei ole käytössä. Edellisiltä hoitovuosilta ei ole muutoksia. Kattohinnan pitäisi vastata hankintojen summaa kerrottuna kattohintakertoimella.")
    (is (= (:kattohinta tavoitetiedot-ei-muutostehallintaa) (* kattohintakerroin (:tavoitehinta tavoitetiedot-ei-muutostehallintaa))) "Muutostenhallinta ei ole käytössä. Edellisiltä hoitovuosilta ei ole muutoksia. Kattohinnan pitäisi vastata tavoitehintaa kerrottuna kattohintakertoimella.")
    (is (= (:kattohinta_indeksikorjattu tavoitetiedot-ei-muutostehallintaa) (* kattohintakerroin hankinnat-indeksikorjattu-yhteensa)) "Muutostenhallinta ei ole käytössä. Edellisiltä hoitovuosilta ei ole muutoksia. Indeksikorjatun kattohinnan pitäisi vastata indeksikorjattujen hankintojen summaa kerrottuna kattohintakertoimella.")

    ;; Lopputuloksen tarkastelu: ei muutostenhallintaa, muutoksia (tosielämässä muutoksia ei pitäisi löytyä, jos muutostenhallinta ei ole käytössä)
    (is (= (:tavoitehinta tavoitetiedot-ei-muutostehallintaa-muutoksella) hankinnat-yhteensa) "Muutostenhallinta ei ole käytössä. Urakassa on pysyviä muutoksia. Tavoitehinnan pitäisi vastata hankintojen summaa, koska pysyviä muutoksia ei lasketa mukaan.")
    (is (= (:tavoitehinta_indeksikorjattu tavoitetiedot-ei-muutostehallintaa-muutoksella) hankinnat-indeksikorjattu-yhteensa) "Muutostenhallinta ei ole käytössä. Urakassa on pysyviä muutoksia. Indeksikorjatun tavoitehinnan pitäisi vastata indeksikorjattujen hankintojen summaa, koska pysyviä muutoksia ei lasketa mukaan.")
    (is (= (:kattohinta tavoitetiedot-ei-muutostehallintaa-muutoksella) (* kattohintakerroin hankinnat-yhteensa)) "Muutostenhallinta ei ole käytössä. Urakassa on pysyviä muutoksia. Kattohinnan pitäisi vastata hankintojen summaa kerrottuna kattohintakertoimella, koska pysyviä muutoksia ei lasketa mukaan..")
    (is (= (:kattohinta tavoitetiedot-ei-muutostehallintaa-muutoksella) (* kattohintakerroin (:tavoitehinta tavoitetiedot-ei-muutostehallintaa-muutoksella))) "Muutostenhallinta ei ole käytössä. Urakassa on pysyviä muutoksia. Kattohinnan pitäisi vastata tavoitehintaa kerrottuna kattohintakertoimella, koska pysyviä muutoksia ei lasketa mukaan..")
    (is (= (:kattohinta_indeksikorjattu tavoitetiedot-ei-muutostehallintaa-muutoksella) (* kattohintakerroin hankinnat-indeksikorjattu-yhteensa)) "Muutostenhallinta ei ole käytössä. Urakassa on pysyviä muutoksia. Indeksikorjatun kattohinnan pitäisi vastata indeksikorjattujen hankintojen summaa kerrottuna kattohintakertoimella, koska pysyviä muutoksia ei lasketa mukaan..")

    ;; Lopputuloksen tarkastelu: muutostenhallinta käytössä, ei muutoksia
    (is (= (:tavoitehinta tavoitetiedot-muutostenhallinta) hankinnat-yhteensa) "Muutostenhallinta on käytössä. Edellisiltä hoitovuosilta ei ole muutoksia. Tavoitehinnan pitäisi vastata tarjouksen hankintojen summaa, koska pysyviä muutoksia ei ole.")
    (is (= (:tavoitehinta_indeksikorjattu tavoitetiedot-muutostenhallinta) hankinnat-indeksikorjattu-yhteensa) "Muutostenhallinta on käytössä. Edellisiltä hoitovuosilta ei ole muutoksia. Indeksikorjatun tavoitehinnan pitäisi vastata tarjouksen indeksikorjattujen hankintojen summaa, koska pysyviä muutoksia ei ole.")
    (is (= (:kattohinta tavoitetiedot-muutostenhallinta) (* kattohintakerroin hankinnat-yhteensa)) "Muutostenhallinta on käytössä. Edellisiltä hoitovuosilta ei ole muutoksia. Kattohinnan pitäisi vastata tarjouksen hankintojen summaa kerrottuna kattohintakertoimella, koska pysyviä muutoksia ei ole.")
    (is (= (:kattohinta tavoitetiedot-muutostenhallinta) (* kattohintakerroin (:tavoitehinta tavoitetiedot-muutostenhallinta))) "Muutostenhallinta on käytössä. Edellisiltä hoitovuosilta ei ole muutoksia. Kattohinnan pitäisi vastata tarjouksen tavoitehintaa kerrottuna kattohintakertoimella.")
    (is (= (:kattohinta_indeksikorjattu tavoitetiedot-muutostenhallinta) (* kattohintakerroin hankinnat-indeksikorjattu-yhteensa)) "Muutostenhallinta on käytössä. Edellisiltä hoitovuosilta ei ole muutoksia. Indeksikorjatun kattohinnan pitäisi vastata tarjouksen indeksikorjattujen hankintojen summaa kerrottuna kattohintakertoimella, koska pysyviä muutoksia ei ole.")

    ;; Lopputuloksen tarkastelu: muutostenhallinta käytössä, muutoksia
    (is (= (:tavoitehinta tavoitetiedot-muutostenhallinta-muutoksella) (+ hankinnat-yhteensa muutos-yhteensa)) "Muutostenhallinta on käytössä. Urakassa on pysyviä muutoksia. Tavoitehinnan pitäisi olla tarjouksen tavoitehinta + pysyvät muutokset.")
    (is (= (:tavoitehinta_indeksikorjattu tavoitetiedot-muutostenhallinta-muutoksella) (+ hankinnat-indeksikorjattu-yhteensa muutos-yhteensa-indeksikorjattu)) "Muutostenhallinta on käytössä. Urakassa on pysyviä muutoksia. Indeksikorjatun tavoitehinnan pitäisi olla tarjouksen tavoitehinta + pysyvät muutokset indeksikorjattuna.")
    (is (= (:kattohinta tavoitetiedot-muutostenhallinta-muutoksella) (* kattohintakerroin (+ hankinnat-yhteensa muutos-yhteensa))) "Muutostenhallinta on käytössä. Urakassa on pysyviä muutoksia. Kattohinnan pitäisi olla tarjouksen tavoitehinta + pysyvät muutokset indeksikorjattuna kattohintakertoimella kerrottuna.")
    (is (= (:kattohinta tavoitetiedot-muutostenhallinta-muutoksella) (* kattohintakerroin (:tavoitehinta tavoitetiedot-muutostenhallinta-muutoksella))) "Muutostenhallinta on käytössä. Urakassa on pysyviä muutoksia. Kattohinnan pitäisi vastata tarjouksen tavoitehintaa kerrottuna kattohintakertoimella.")
    (is (= (:kattohinta_indeksikorjattu tavoitetiedot-muutostenhallinta-muutoksella) (* kattohintakerroin (+ hankinnat-indeksikorjattu-yhteensa muutos-yhteensa-indeksikorjattu))) "Muutostenhallinta on käytössä. Urakassa on pysyviä muutoksia. Indeksikorjatun kattohinnan pitäisi olla tarjouksen tavoitehinta + pysyvät muutokset indeksikorjattuna ja katohintakertoimella kerrottuna.")))


(deftest laske-hoitovuoden-tavoitehinta-kustannussuunnitelman-tiedoista-toimii
  (let [db (:db jarjestelma)
        urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        urakan-tiedot (first (urakat-q/hae-urakan-tiedot (:db jarjestelma) urakka-id))
        urakan-parametrit (first (urakat-q/hae-urakan-parametrit (:db jarjestelma) {:urakkaid urakka-id}))
        kattohintakerroin (:hoitokauden_lopun_kattohinta_kerroin urakan-parametrit)
        ;; Poistetaan kaikki tarjoukseen liittyvä tietokannasta
        _ (apurit/poista-tarjoukset-tietokannasta! urakka-id)
        urakan-indeksit (indeksi-kyselyt/hae-urakan-indeksikertoimet (:db jarjestelma) urakka-id)
        toimenpiteet (uusi-kust-kyselyt/hae-urakan-toimenpiteet (:db jarjestelma) {:urakkaid urakka-id})
        hoitovuoden-alkuvuosi 2024
        hoitokausinumero (pvm/hoitokausivuosi->mhu-hoitovuosi-nro (:alkupvm urakan-tiedot) hoitovuoden-alkuvuosi)
        hae-tavoitetiedot (fn [urakka-id hoitokausinumero]
                            (q-map (format "SELECT tavoitehinta, tavoitehinta_indeksikorjattu, kattohinta, kattohinta_indeksikorjattu
                                        FROM urakka_tavoite WHERE urakka = %s AND hoitokausi = %s"
                                     urakka-id hoitokausinumero)))

        ;; Riisuttu versio kustannussuunnitelman tiedoista. Mukana lähinnä vain ne osat, jotka yhteissumman laskenta vaatii ja niitäkin vähemmän kuin kustannussuunnitelmassa normaalisti.
        kustannussuunnitelma {:rahavaraukset '({:rahavaraus_id 1, :nimi "Äkilliset hoitotyöt", :suunniteltu-summa 10, :suunniteltu-summa-indeksikorjattu 10.2}
                                               {:rahavaraus_id 2, :nimi "Vahinkojen korjaukset", :suunniteltu-summa 10, :suunniteltu-summa-indeksikorjattu 10.2}
                                               {:rahavaraus_id 3, :nimi "Tilaajan rahavaraus kannustinjärjestelmään", :suunniteltu-summa 10, :suunniteltu-summa-indeksikorjattu 10.2}),
                              :kilpailutettavat-hankinnat {:toimenpiteet '({:nimi "Yhteensä", :kaikki-yhteensa 10000, :kaikki-yhteensa-indeksikorjattu 102000, :kaikki-pysyvat-muutokset "Ei muutoksia"})}
                              :erillishankinnat '({:summa 1} {:summa 2} {:summa 3})
                              :johto-ja-hallintokorvaukset [{:toimenkuva "harjoittelija" :summa 100}
                                                            {:toimenkuva "vastaava" :summa 100}
                                                            {:toimenkuva "2. vastaava" :summa 100}]
                              :hoidonjohtopalkkiot '({:summa 11} {:summa 12})}
        indeksikorjaamattomat-yhteensa 10359

        ;; laske-hoitovuoden-tavoitehinta-kustannussuunnitelman-tiedoista
        tavoitehinta (kust-palvelu/laske-hoitovuoden-tavoitehinta-kustannussuunnitelman-tiedoista kustannussuunnitelma)]
    (is (= (:yhteenlaskettu-tavoitehinta tavoitehinta) indeksikorjaamattomat-yhteensa) "Kaikki indeksikorjaamattomat, tavoitehintaan vaikuttavat luvut pitäisi laskea mukaan kustannussuunnitelman yhteissummaan.")))


(defn- aseta-toimenpideinstanssin-loppupvm! [tpi-id loppupvm-sql]
  (u "UPDATE toimenpideinstanssi SET loppupvm = " loppupvm-sql " WHERE id = " tpi-id))

(defn- luo-kustannussuunnitelma-maksueralle! [maksuera-numero]
  (u "INSERT INTO kustannussuunnitelma (maksuera, likainen, luotu) VALUES (" maksuera-numero ", TRUE, current_timestamp)"))

(defn- kustannussuunnitelman-muokattu [maksuera-numero]
  (:muokattu (first (q-map (format "SELECT muokattu FROM kustannussuunnitelma WHERE maksuera = %s" maksuera-numero)))))

(defn- maksuera-tpilla [tpi-id]
  (:numero (first (q-map (format "SELECT numero FROM maksuera WHERE toimenpideinstanssi = %s" tpi-id)))))

(deftest kilpailutettavat-hankinnat-merkitsee-voimassaolevan-kustannussuunnitelman-likaiseksi
  (let [db (:db jarjestelma)
        urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        tpi-id (:id (first (tpi-kyselyt/hae-urakan-toimenpideinstanssi-toimenpidekoodilla db {:urakka urakka-id :koodi "23104"})))
        maksuera-numero (maksuera-tpilla tpi-id)]
    (aseta-toimenpideinstanssin-loppupvm! tpi-id "current_timestamp + INTERVAL '1 year'")
    (luo-kustannussuunnitelma-maksueralle! maksuera-numero)
    (uusi-kust-kyselyt/tallenna-kilpailutettavat-hankinnat db +kayttaja-jvh+ urakka-id 2024
      [{:alkukausi 1000 :loppukausi 9000 :toimenpideinstanssi-id tpi-id}])
    (is (some? (kustannussuunnitelman-muokattu maksuera-numero)))))

(deftest kilpailutettavat-hankinnat-ei-merkitse-yli-3kk-sitten-paattyneen-kustannussuunnitelmaa-likaiseksi
  (let [db (:db jarjestelma)
        urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        tpi-id (:id (first (tpi-kyselyt/hae-urakan-toimenpideinstanssi-toimenpidekoodilla db {:urakka urakka-id :koodi "23104"})))
        maksuera-numero (maksuera-tpilla tpi-id)]
    (aseta-toimenpideinstanssin-loppupvm! tpi-id "current_timestamp - INTERVAL '4 months'")
    (luo-kustannussuunnitelma-maksueralle! maksuera-numero)
    (uusi-kust-kyselyt/tallenna-kilpailutettavat-hankinnat db +kayttaja-jvh+ urakka-id 2024
      [{:alkukausi 1000 :loppukausi 9000 :toimenpideinstanssi-id tpi-id}])
    (is (nil? (kustannussuunnitelman-muokattu maksuera-numero)))))

(deftest erillishankinnat-merkitsee-hoidonjohdon-kustannussuunnitelman-likaiseksi
  (let [db (:db jarjestelma)
        urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        tpi-id (:id (first (tpi-kyselyt/hae-urakan-toimenpideinstanssi-toimenpidekoodilla db {:urakka urakka-id :koodi "23151"})))
        maksuera-numero (maksuera-tpilla tpi-id)]
    (aseta-toimenpideinstanssin-loppupvm! tpi-id "current_timestamp + INTERVAL '1 year'")
    (luo-kustannussuunnitelma-maksueralle! maksuera-numero)
    (uusi-kust-kyselyt/tallenna-erillishankinnat db +kayttaja-jvh+ urakka-id
      [{:kuukausi 10 :summa 100}] 2024)
    (is (some? (kustannussuunnitelman-muokattu maksuera-numero)))))

(deftest hoidonjohtopalkkiot-merkitsee-hoidonjohdon-kustannussuunnitelman-likaiseksi
  (let [db (:db jarjestelma)
        urakka-id (hae-urakan-id-nimella "Iin MHU 2021-2026")
        tpi-id (:id (first (tpi-kyselyt/hae-urakan-toimenpideinstanssi-toimenpidekoodilla db {:urakka urakka-id :koodi "23151"})))
        maksuera-numero (maksuera-tpilla tpi-id)]
    (aseta-toimenpideinstanssin-loppupvm! tpi-id "current_timestamp + INTERVAL '1 year'")
    (luo-kustannussuunnitelma-maksueralle! maksuera-numero)
    (uusi-kust-kyselyt/tallenna-hoidonjohtopalkkiot db +kayttaja-jvh+ urakka-id
      [{:kuukausi 10 :summa 100}] 2024)
    (is (some? (kustannussuunnitelman-muokattu maksuera-numero)))))
