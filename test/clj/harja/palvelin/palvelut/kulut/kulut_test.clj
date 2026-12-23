(ns harja.palvelin.palvelut.kulut.kulut-test
  (:require [clojure.test :refer :all]
            [clojure.string :as s]
            [harja.palvelin.integraatiot.api.tyokalut.virheet :as tyokalut-virheet]
            [slingshot.slingshot :refer [try+]]
            [com.stuartsierra.component :as component]
            [harja.testi :refer :all]
            [harja.palvelin.palvelut.kulut.kulut :as kulut]
            [harja.palvelin.palvelut.valikatselmus.paatos-apurit :as paatos-apurit]
            [harja.kyselyt.paatos-kyselyt :as paatos-kyselyt]
            [harja.kyselyt.valikatselmus :as valikatselmus-kyselyt]
            [harja.kyselyt.urakat :as urakka-kyselyt]
            [harja.kyselyt.sopimukset :as sopimukset-kyselyt]
            [harja.kyselyt.yksikkohintaiset-tyot :as yksikkohintaiset-kyselyt]
            [harja.kyselyt.konversio :as konversio]
            [harja.palvelin.palvelut.tehtavamaarat :as tehtavamaarat-palvelu]
            [harja.pvm :as pvm]
            [harja.palvelin.ajastetut-tehtavat.kustannusarvioiden-toteumat :as kustannusarvioiden-toteumat]))

(defn jarjestelma-fixture [testit]
  (alter-var-root #'jarjestelma
    (fn [_]
      (component/start
        (component/system-map
          :db (luo-testitietokanta)
          :http-palvelin (testi-http-palvelin)
          :kulut (component/using
                   (kulut/->Kulut)
                   [:http-palvelin :db])))))

  (testit)
  (alter-var-root #'jarjestelma component/stop))

(use-fixtures :each (compose-fixtures
                      jarjestelma-fixture
                      urakkatieto-fixture))

(def uusi-kulu
  {:id nil
   :urakka (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
   :viite "6666668"
   :erapaiva #inst "2021-12-15T21:00:00.000-00:00"
   :kokonaissumma 1332
   :tyyppi "laskutettava"
   :kohdistukset [{:kohdistus-id nil
                   :rivi 1
                   :summa 666
                   :toimenpideinstanssi (hae-oulun-maanteiden-hoitourakan-toimenpideinstanssi "23116")
                   :tehtavaryhma (hae-tehtavaryhman-id "V - Vesakonraivaukset ja puun poisto")
                   :tehtava (hae-tehtavan-id-nimella "Runkopuiden poisto")
                   :tavoitehintainen :true
                   :tyyppi "hankintakulu"}
                  {:kohdistus-id nil
                   :rivi 2
                   :summa 666
                   :toimenpideinstanssi (hae-oulun-maanteiden-hoitourakan-toimenpideinstanssi "23116")
                   :tehtavaryhma (hae-tehtavaryhman-id "V - Vesakonraivaukset ja puun poisto")
                   :tehtava {:id (hae-tehtavan-id-nimella "Runkopuiden poisto")}
                   :tavoitehintainen :true
                   :tyyppi "hankintakulu"}]
   :liitteet [{:liite-id 1
               :liite-tyyppi "image/png"
               :liite-nimi "pensas-2021-01.jpg"
               :liite-koko nil
               :liite-oid nil}
              {:liite-id 2
               :liite-tyyppi "image/png"
               :liite-nimi "pensas-2021-02.jpg"
               :liite-koko nil
               :liite-oid nil}]
   :koontilaskun-kuukausi "joulukuu/3-hoitovuosi"})

(def uusi-kohdistus
  {:rivi 3
   :summa 987
   :toimenpideinstanssi (hae-oulun-maanteiden-hoitourakan-toimenpideinstanssi "23116")
   :tehtavaryhma (hae-tehtavaryhman-id "V - Vesakonraivaukset ja puun poisto")
   :tehtava (hae-tehtavan-id-nimella "Runkopuiden poisto")
   :tavoitehintainen :true
   :tyyppi "hankintakulu"})


(def kulun-paivitys
  {:id nil
   :urakka (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
   :viite "2019080022"
   :erapaiva #inst "2021-12-15T21:00:00.000-00:00"
   :kokonaissumma 3999.33
   :tyyppi "laskutettava"
   :kohdistukset [{:kohdistus-id nil
                   :rivi 1
                   :summa 666
                   :toimenpideinstanssi (hae-oulun-maanteiden-hoitourakan-toimenpideinstanssi "23116")
                   :tehtavaryhma (hae-tehtavaryhman-id "V - Vesakonraivaukset ja puun poisto")
                   :tehtava (hae-tehtavan-id-nimella "Runkopuiden poisto")
                   :tavoitehintainen :true
                   :tyyppi "hankintakulu"}
                  {:kohdistus-id nil
                   :rivi 2
                   :summa 3333.33
                   :toimenpideinstanssi (hae-oulun-maanteiden-hoitourakan-toimenpideinstanssi "23116")
                   :tehtavaryhma (hae-tehtavaryhman-id "K - Kuivatusjärjestelmät")
                   :tehtava nil
                   :tavoitehintainen :true
                   :tyyppi "hankintakulu"}]
   :koontilaskun-kuukausi "joulukuu/3-hoitovuosi"})

(def kulu-akillinen-hoitotyo
  {:id nil
   :urakka (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
   :viite "666017"
   :erapaiva #inst "2021-10-15T21:00:00.000-00:00"
   :kokonaissumma 666.66
   :tyyppi "laskutettava"
   :kohdistukset [{:kohdistus-id nil
                   :rivi 1
                   :summa 666.66
                   :toimenpideinstanssi (hae-oulun-maanteiden-hoitourakan-toimenpideinstanssi "23116")
                   :tehtavaryhma (hae-tehtavaryhman-id "T1 - Äkilliset hoitotyöt, Liikenneympäristön hoito")
                   :tehtava nil
                   :tavoitehintainen :true
                   :tyyppi "hankintakulu"
                   :rahavaraus (hae-rahavaraus-nimella "Rahavaraus B - Äkilliset hoitotyöt")}]
   :liitteet []
   :koontilaskun-kuukausi "lokakuu/3-hoitovuosi"})

(def kulu-rahavaraus
  {:id nil
   :urakka (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
   :viite "666017"
   :erapaiva #inst "2021-10-15T21:00:00.000-00:00"
   :kokonaissumma 666.66
   :tyyppi "laskutettava"
   :kohdistukset [{:kohdistus-id nil
                   :rivi 1
                   :summa 666.66
                   :toimenpideinstanssi (hae-oulun-maanteiden-hoitourakan-toimenpideinstanssi "23116")
                   :tehtavaryhma (hae-tehtavaryhman-id "T2 - Vahinkojen korjaukset, Liikenneympäristön hoito")
                   :tehtava nil
                   :tavoitehintainen :true
                   :tyyppi "hankintakulu"
                   :rahavaraus (hae-rahavaraus-nimella "Rahavaraus C - Vahinkojen korjaukset")}]
   :liitteet []
   :koontilaskun-kuukausi "lokakuu/3-hoitovuosi"})



(deftest kulu-formatteri-testi
  (let [munklattava-rakenne [{:id 1 :toimenpideinstanssi 1 :laskun-numero 666 :erapaiva (pvm/->pvm "11.10.2021") :summa 100}
                             {:id 2 :toimenpideinstanssi 1 :laskun-numero 667 :erapaiva (pvm/->pvm "10.10.2021") :summa 100}
                             {:id 3 :toimenpideinstanssi 2 :laskun-numero 667 :erapaiva (pvm/->pvm "10.10.2021") :summa 100}
                             {:id 4 :toimenpideinstanssi 3 :laskun-numero 667 :erapaiva (pvm/->pvm "10.10.2021") :summa 100}
                             {:id 5 :toimenpideinstanssi 3 :laskun-numero 667 :erapaiva (pvm/->pvm "10.10.2021") :summa 100}
                             {:id 6 :toimenpideinstanssi 3 :laskun-numero 665 :erapaiva (pvm/->pvm "12.09.2021") :summa 100}
                             {:id 7 :toimenpideinstanssi 6 :laskun-numero nil :erapaiva (pvm/->pvm "10.09.2021") :summa 100}
                             {:id 8 :toimenpideinstanssi 4 :laskun-numero 664 :erapaiva (pvm/->pvm "10.08.2021") :summa 100}]

        paha-rakenne [{:id 1 :toimenpideinstanssi 1 :laskun-numero 666 :erapaiva nil :summa 100}
                      {:id 2 :toimenpideinstanssi 1 :laskun-numero 667 :erapaiva (pvm/->pvm "10.10.2021") :summa 100}
                      {:id 3 :toimenpideinstanssi 2 :laskun-numero 667 :erapaiva (pvm/->pvm "10.10.2021") :summa 100}
                      {:id 4 :toimenpideinstanssi nil :laskun-numero 667 :erapaiva (pvm/->pvm "10.10.2021") :summa 100}
                      {:id 5 :toimenpideinstanssi 3 :laskun-numero 667 :erapaiva nil :summa nil}
                      {:id 6 :toimenpideinstanssi 3 :laskun-numero 665 :erapaiva (pvm/->pvm "12.09.2021") :summa 100}
                      {:id 7 :toimenpideinstanssi 6 :laskun-numero nil :erapaiva (pvm/->pvm "10.09.2021") :summa nil}
                      {:id 8 :toimenpideinstanssi nil :laskun-numero 664 :erapaiva (pvm/->pvm "10.08.2021") :summa 100}]

        odotettu-bad-case [[:pvm "2021/10" 300]
                           [:laskun-numero 667 300]
                           [:tpi 1 100
                            [{:id 2 :toimenpideinstanssi 1 :laskun-numero 667
                              :erapaiva (pvm/->pvm "10.10.2021") :summa 100}]]
                           [:tpi 2 100
                            [{:id 3 :toimenpideinstanssi 2 :laskun-numero 667
                              :erapaiva (pvm/->pvm "10.10.2021") :summa 100}]]
                           [:tpi nil 100
                            [{:id 4 :toimenpideinstanssi nil :laskun-numero 667
                              :erapaiva (pvm/->pvm "10.10.2021") :summa 100}]]
                           [:pvm "2021/09" 100]
                           [:laskun-numero 665 100]
                           [:tpi 3 100
                            [{:id 6 :toimenpideinstanssi 3 :laskun-numero 665
                              :erapaiva (pvm/->pvm "12.09.2021") :summa 100}]]
                           [:laskun-numero 0 0]
                           [:tpi 6 0
                            [{:id 7 :toimenpideinstanssi 6 :laskun-numero nil
                              :erapaiva (pvm/->pvm "10.09.2021") :summa nil}]]
                           [:pvm "2021/08" 100]
                           [:laskun-numero 664 100]
                           [:tpi nil 100
                            [{:id 8 :toimenpideinstanssi nil :laskun-numero 664
                              :erapaiva (pvm/->pvm "10.08.2021") :summa 100}]]
                           [:pvm nil 100]
                           [:laskun-numero 666 100]
                           [:tpi 1 100 [{:id 1 :toimenpideinstanssi 1 :laskun-numero 666 :erapaiva nil :summa 100}]]
                           [:laskun-numero 667 0]
                           [:tpi 3 0 [{:id 5 :toimenpideinstanssi 3 :laskun-numero 667 :erapaiva nil :summa nil}]]]
        odotettu-rakenne [[:pvm "2021/10" 500] ; :tagi, pvm, kokonaissumma
                          [:laskun-numero 666 100] ; :tagi, laskun-nro, kokonaissumma
                          [:tpi 1 100 ; :tagi, toimenpideinstanssin id, kokonaissumma
                           [{:id 1 :toimenpideinstanssi 1 :laskun-numero 666
                             :erapaiva (pvm/->pvm "11.10.2021") :summa 100}]]
                          [:laskun-numero 667 400]
                          [:tpi 1 100
                           [{:id 2 :toimenpideinstanssi 1 :laskun-numero 667
                             :erapaiva (pvm/->pvm "10.10.2021") :summa 100}]]
                          [:tpi 2 100
                           [{:id 3 :toimenpideinstanssi 2 :laskun-numero 667
                             :erapaiva (pvm/->pvm "10.10.2021") :summa 100}]]
                          [:tpi 3 200
                           [{:id 4 :toimenpideinstanssi 3 :laskun-numero 667
                             :erapaiva (pvm/->pvm "10.10.2021") :summa 100}
                            {:id 5 :toimenpideinstanssi 3 :laskun-numero 667
                             :erapaiva (pvm/->pvm "10.10.2021") :summa 100}]]
                          [:pvm "2021/09" 200]
                          [:laskun-numero 665 100]
                          [:tpi 3 100
                           [{:id 6 :toimenpideinstanssi 3 :laskun-numero 665
                             :erapaiva (pvm/->pvm "12.09.2021") :summa 100}]]
                          [:laskun-numero 0 100]
                          [:tpi 6 100
                           [{:id 7 :toimenpideinstanssi 6 :laskun-numero nil
                             :erapaiva (pvm/->pvm "10.09.2021") :summa 100}]]
                          [:pvm "2021/08" 100]
                          [:laskun-numero 664 100]
                          [:tpi 4 100
                           [{:id 8 :toimenpideinstanssi 4 :laskun-numero 664
                             :erapaiva (pvm/->pvm "10.08.2021") :summa 100}]]]
        odotettu-ryhmittely [["2021/10"
                              {:rivit
                               [[666
                                 {:rivit
                                  [[1
                                    {:rivit [{:id 1 :toimenpideinstanssi 1 :laskun-numero 666 :erapaiva (pvm/->pvm "11.10.2021") :summa 100}]
                                     :summa 100}]]
                                  :summa 100}]
                                [667 {:rivit
                                      [[1 {:rivit [{:id 2 :toimenpideinstanssi 1 :laskun-numero 667 :erapaiva (pvm/->pvm "10.10.2021") :summa 100}]
                                           :summa 100}]
                                       [2 {:rivit [{:id 3 :toimenpideinstanssi 2 :laskun-numero 667 :erapaiva (pvm/->pvm "10.10.2021") :summa 100}]
                                           :summa 100}]
                                       [3 {:rivit [{:id 4 :toimenpideinstanssi 3 :laskun-numero 667 :erapaiva (pvm/->pvm "10.10.2021") :summa 100}
                                                   {:id 5 :toimenpideinstanssi 3 :laskun-numero 667 :erapaiva (pvm/->pvm "10.10.2021") :summa 100}]
                                           :summa 200}]]
                                      :summa 400}]]
                               :summa 500}]
                             ["2021/09"
                              {:rivit
                               [[665
                                 {:rivit
                                  [[3
                                    {:rivit [{:id 6 :toimenpideinstanssi 3 :laskun-numero 665 :erapaiva (pvm/->pvm "12.09.2021") :summa 100}]
                                     :summa 100}]]
                                  :summa 100}]
                                [0 {:rivit
                                    [[6 {:rivit [{:id 7 :toimenpideinstanssi 6 :laskun-numero nil :erapaiva (pvm/->pvm "10.09.2021") :summa 100}]
                                         :summa 100}]]
                                    :summa 100}]]
                               :summa 200}]
                             ["2021/08"
                              {:rivit
                               [[664
                                 {:rivit
                                  [[4
                                    {:rivit [{:id 8 :toimenpideinstanssi 4 :laskun-numero 664 :erapaiva (pvm/->pvm "10.08.2021")
                                              :summa 100}]
                                     :summa 100}]]
                                  :summa 100}]]
                               :summa 100}]]
        ryhmitelty-rakenne (kulut/ryhmittele-urakan-kulut munklattava-rakenne)
        valmis-rakenne (kulut/muodosta-naytettava-rakenne ryhmitelty-rakenne)
        bad-case (-> paha-rakenne kulut/ryhmittele-urakan-kulut kulut/muodosta-naytettava-rakenne)]
    (is (= odotettu-ryhmittely ryhmitelty-rakenne))
    (is (= odotettu-rakenne valmis-rakenne))
    (is (= odotettu-bad-case bad-case))))

;; testit hyödyntävät tallennettua testidataa

(deftest hae-kulu-testi
  (let [
        kulut (kutsu-http-palvelua :kulut +kayttaja-jvh+ {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
                                                          :alkupvm "2019-10-01"
                                                          :loppupvm "2020-09-30"})
        kulu-kohdistuksineen (kutsu-http-palvelua :hae-kulu +kayttaja-jvh+
                               {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
                                :id 3})
        kulut-urakan-vastaavalle (kutsu-http-palvelua :kulut (oulun-2019-urakan-urakoitsijan-urakkavastaava)
                                   {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
                                    :alkupvm "2019-10-01"
                                    :loppupvm "2020-09-30"})
        kulu-kohdistuksineen-urakan-vastaavalle (kutsu-http-palvelua :hae-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
                                                  {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
                                                   :id 3})]

    (is (= kulut kulut-urakan-vastaavalle) "Urakan vastuuhenkilö saa samat tiedot kuluista kuin järjestelmävalvoja.")
    (is (= kulu-kohdistuksineen kulu-kohdistuksineen-urakan-vastaavalle) "Urakan vastuuhenkilö saa samat tiedot kulusta kuin järjestelmävalvoja.")
    (is (count (distinct (map :id kulu-kohdistuksineen))) "Urakan kulujen haku palauttaa kolme kulua.")
    (is (apply = (map :id kulu-kohdistuksineen)) "Kulukohdistuksissa on vain yhden kulun tietoja.")
    (is (count (map :kohdistus-id kulu-kohdistuksineen)) "Kulu sisältää kolme kohdistusta.")
    (is (= (:kokonaissumma kulu-kohdistuksineen) 666.66M) "Kokonaissumma palautuu.")
    (is (= (:summa (first (filter #(= 2 (:rivi %)) (:kohdistukset kulu-kohdistuksineen)))) 222.22M) "Yksittäisen rivin summatieto palautuu.")
    (is (= (:nimi (:tehtava (first (:kohdistukset kulu-kohdistuksineen)))) "Runkopuiden poisto") "Kulukohdistuksen tehtävän nimi palautuu.")))


(deftest tallenna-kulu-testi
  (with-redefs [pvm/nyt (constantly #inst "2021-12-16T00:00:00.000-00:00")]
    (let [tallennettu-kulu
        (kutsu-http-palvelua :tallenna-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
          {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
            :kulu-kohdistuksineen uusi-kulu})
          tallennettu-id (:id tallennettu-kulu)
        paivitetty-kulu (kutsu-http-palvelua :tallenna-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
                          {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
                           :kulu-kohdistuksineen (assoc tallennettu-kulu :lisatieto "lisätieto" :id tallennettu-id)})
        kohdistus-idt (map :kohdistus-id (:kohdistukset paivitetty-kulu))
        paivitetty-kohdistus (kutsu-http-palvelua :tallenna-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
                               {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
                                :kulu-kohdistuksineen (-> (assoc kulun-paivitys :id tallennettu-id)
                                                        (assoc-in [:kulut 0 :kohdistus-id] (nth kohdistus-idt 0))
                                                        (assoc-in [:kulut 1 :kohdistus-id] (nth kohdistus-idt 1)))})
        lisatty-kohdistus (kutsu-http-palvelua :tallenna-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
                            {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
                             :kulu-kohdistuksineen (assoc paivitetty-kohdistus
                                                     :id tallennettu-id
                                                     :kohdistukset (merge (:kohdistukset paivitetty-kohdistus)
                                                                      uusi-kohdistus))})
        poistettu-kohdistus (kutsu-http-palvelua :poista-kohdistus (oulun-2019-urakan-urakoitsijan-urakkavastaava)
                              {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
                               :id tallennettu-id
                               :kohdistuksen-id (-> lisatty-kohdistus
                                                  :kohdistukset
                                                  first
                                                  :kohdistus-id)})
        poistettu-kulu (kutsu-http-palvelua :poista-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
                         {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
                          :id tallennettu-id})
        poistetun-kulun-haku (kutsu-http-palvelua :hae-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
                               {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
                                :id tallennettu-id})
        tehtava (-> tallennettu-kulu :kohdistukset first :tehtava)
        tehtava-map-muodossa (-> tallennettu-kulu :kohdistukset second :tehtava)]

    ;; Tallennus
    (is (not (nil? (:id tallennettu-kulu))) "Kulu tallentui (tallennettu-kulu).")
    (is (= (count (:kohdistukset tallennettu-kulu)) 2) "Kohdistuksia tallentui kaksi (tallennettu-kulu).")

    ;; Päivitys: arvon muuttaminen
    (is (= (count (:kohdistukset paivitetty-kulu)) 2) "Päivitetyssä kulussa on kaksi kohdistusta (paivitetty-kulu).")
    (is (= (:lisatieto paivitetty-kulu) "lisätieto") "Päivitetyn kulun lisätieto päivittyi (paivitetty-kulu).")
    (is (= (count (:kohdistukset paivitetty-kohdistus)) 2) "Kohdistuksen päivityksen jälkeen on on kaksi kohdistusta (paivitetty-kohdistus).")
    ;;(is (= (map #(:summa %) paivitetty-kohdistus) (2222.22M 3333.33M)) "Päivitetyn kohdistuksen summa päivittyi. Toinen kohdistus säilyi muuttumattomana. (paivitetty-kohdistus)")
    (is (= (:kokonaissumma paivitetty-kohdistus) 3999.33M) "Päivitetyn kulun kokonaissumma päivittyi (paivitetty-kohdistus).")

    ;; Päivitys: kohdistuksen lisääminen
    (is (= (count (:kohdistukset lisatty-kohdistus)) 3) "Kohdistuksen lisääminen kasvatti kohdistusten määrää yhdellä (lisatty-kohdistus).")

    ;; Päivitys: kohdistuksen ja kulun poistaminen
    (is (= (count (:kohdistukset poistettu-kohdistus)) 2) "Kohdistuksen poistaminen vähensi kohdistusten määrää yhdellä (poistettu-kohdistus).")
    (is (= (:id poistettu-kulu) tallennettu-id) "kulun poistaminen palauttaa poistetun kulun (poistettu-kulu)")
    (is (empty? poistetun-kulun-haku) "Poistettua kulua ei palaudu (poistetun-kulun-haku).")

    ;; Tehtävä tallennuksessa
    (is (map? tehtava) "Tehtava tallentui kohdistukseen.")
    (is (contains? tehtava :id) "Tehtavalla on ID.")
    (is (contains? tehtava :nimi) "Tehtavalla on nimi.")
    (is (contains? tehtava-map-muodossa :nimi) "Map muotoisena annetulla tehtavalla on nimi."))))

(deftest tallenna-kulun-kohdistuksen-maara-ja-yksikkohinta
  (with-redefs [pvm/nyt (constantly #inst "2024-12-16T00:00:00.000-00:00")]
    (let [urakka-id (hae-urakan-id-nimella "Rentoselän urakka")
          hoitokausi [(pvm/vesivaylien-hoitokauden-alkupvm 2024)
                      (pvm/vesivaylien-hoitokauden-loppupvm 2025)]
          vhu-tehtavaryhma (first (filter #(= "Kelluvien turvalaitteiden huoltotyöt ajomatkoineen" (:tehtavaryhma-nimi %))
                                     (tehtavamaarat-palvelu/tehtavaryhmat-ja-toimenpiteet
                                       (:db jarjestelma) +kayttaja-jvh+ {:urakka-id urakka-id})))
          tehtava (first (filter #(= "Poijujen ja suurviittojen ankkuroinnin tarkastus" (:nimi %))
                           (tehtavamaarat-palvelu/hae-tehtavaryhman-tehtavat-urakalle
                             (:db jarjestelma) +kayttaja-jvh+
                             {:urakka-id urakka-id
                              :tehtavaryhma-id (:tehtavaryhma-id vhu-tehtavaryhma)
                              :valittu-hoitokausi hoitokausi})))
          tehtava-id (:id tehtava)
          sopimus-id (:id (first (sopimukset-kyselyt/hae-urakan-paasopimus (:db jarjestelma) urakka-id)))
          [alkupvm loppupvm] (map konversio/sql-date hoitokausi)
          yksikkohinta 12.34M
          maara 3M
          paivitetty-maara 4M
          paivitetty-yksikkohinta 4.3M
          uusi-kulu (assoc uusi-kulu
                      :urakka urakka-id
                      :erapaiva #inst "2024-12-15T21:00:00.000-00:00"
                      :kokonaissumma 999M
                      :tyyppi "laskutettava"
                      :viite "123456789"
                      :koontilaskun-kuukausi "joulukuu/2-hoitovuosi")
          _ (yksikkohintaiset-kyselyt/lisaa-urakan-yksikkohintainen-tyo<!
              (:db jarjestelma)
              {:maara maara
               :yksikko "kpl"
               :yksikkohinta yksikkohinta
               :indeksi_kaytossa false
               :indeksikorjattu_yksikkohinta yksikkohinta
               :arvioitu_kustannus (* maara yksikkohinta)
               :kayttaja (:id +kayttaja-jvh+)
               :kuukausi nil
               :vuosi nil
               :urakka urakka-id
               :sopimus sopimus-id
               :tehtava tehtava-id
               :alkupvm alkupvm
               :loppupvm loppupvm})
          kohdistus (-> (first (:kohdistukset uusi-kulu))
                      (assoc :summa (* maara yksikkohinta)
                        :maara maara
                        :yksikkohinta yksikkohinta
                        :tehtavaryhma (:tehtavaryhma-id vhu-tehtavaryhma)
                        :toimenpideinstanssi (:toimenpideinstanssi vhu-tehtavaryhma)
                        :tehtava {:id tehtava-id
                                  :yksikkohinta yksikkohinta}))
          paivitettava-kulu (assoc uusi-kulu
                              :kokonaissumma (* paivitetty-maara yksikkohinta)
                              :kohdistukset [kohdistus]
                              :liitteet [])
          tallennettu (kutsu-http-palvelua :tallenna-kulu
                        +kayttaja-jvh+
                        {:urakka-id urakka-id
                         :kulu-kohdistuksineen paivitettava-kulu})
          _ (println "(:kohdistukset tallennettu)" (pr-str (:kohdistukset tallennettu)))
          tallennettu-kohdistus (first (:kohdistukset tallennettu))
          paivitetty-kohdistus (-> tallennettu-kohdistus
                                 (assoc :maara paivitetty-maara
                                   :summa (* paivitetty-maara yksikkohinta)
                                   :yksikkohinta paivitetty-yksikkohinta
                                   :tehtava {:id tehtava-id
                                             :yksikkohinta paivitetty-yksikkohinta}))
          paivitetty (kutsu-http-palvelua :tallenna-kulu
                       +kayttaja-jvh+
                       {:urakka-id urakka-id
                        :kulu-kohdistuksineen (-> tallennettu
                                                (assoc :kokonaissumma (* paivitetty-maara yksikkohinta))
                                                (assoc :kohdistukset [paivitetty-kohdistus]))})
          paivitetty-kohdistus (first (:kohdistukset paivitetty))]
      (is (= maara (:maara tallennettu-kohdistus)))
      (is (= yksikkohinta (:yksikkohinta tallennettu-kohdistus)))
      (is (= (* maara yksikkohinta) (:summa tallennettu-kohdistus)))
      (is (= paivitetty-maara (:maara paivitetty-kohdistus)))
      (is (= paivitetty-yksikkohinta (:yksikkohinta paivitetty-kohdistus)))
      (is (= (* paivitetty-maara yksikkohinta) (:summa paivitetty-kohdistus))))))

(defn- feilaa-tallenna-kulu-validointi [vaara-kulu odotettu-poikkeus]
  (try
    (kutsu-http-palvelua :tallenna-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
      {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
       :kulu-kohdistuksineen vaara-kulu})
    (is false "Ei saa tulla tänne, kutsu pitäisi heittää poikkeuksen")
    (catch Exception e (is (s/includes? (.getMessage e) odotettu-poikkeus)
                         "Odotamme että tulee validointi poikkeus"))))

(deftest tallenna-kulu-erapaiva-validointi-testi
  (let [uusi-kulu-vaara-erapaiva (assoc uusi-kulu :erapaiva #inst "1921-12-15T21:00:00.000-00:00")]
    (feilaa-tallenna-kulu-validointi uusi-kulu-vaara-erapaiva
      "Laskun pvm 15.12.1921 ei ole koontilaskun kuukauden sisällä.")))

(deftest tallenna-kulu-koontilaskun-kuukausi-validointi-testi
  (let [uusi-kulu-vaara-koontilaskun-kuukausi (assoc uusi-kulu :koontilaskun-kuukausi "vaara-muoto")]
    (feilaa-tallenna-kulu-validointi uusi-kulu-vaara-koontilaskun-kuukausi
      "Palvelun :tallenna-kulu kysely ei ole validi")))

(deftest tallenna-kulu-toimii-testi
  (let [_kulu-ensimmainen-paiva
        (kutsu-http-palvelua :tallenna-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
          {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
           :kulu-kohdistuksineen (assoc uusi-kulu :erapaiva #inst "2021-12-01T00:00:00.000+02:00")})]))

(deftest paivita-kulua-eri-erapaivalla-ennen-valikatselmusta
  (let [urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
        uusi-kulu-laskun-numerolla (assoc uusi-kulu :laskun-numero "1233333")
        ;; Tallenna alkuperäinen kulu
        alkuperainen (kutsu-http-palvelua :tallenna-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
                       {:urakka-id urakka-id
                        :kulu-kohdistuksineen uusi-kulu-laskun-numerolla})
        uusi-kulu-laskun-numerolla-eri-paiva (assoc uusi-kulu-laskun-numerolla
                                               :erapaiva #inst "2021-09-30T21:00:00.000-00:00"
                                               :koontilaskun-kuukausi "lokakuu/3-hoitovuosi")
        paivitetty (kutsu-http-palvelua :tallenna-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
                     {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
                      :kulu-kohdistuksineen uusi-kulu-laskun-numerolla-eri-paiva})]
    (is (= (dissoc alkuperainen :id :kohdistukset :erapaiva :koontilaskun-kuukausi)
          (dissoc paivitetty :id :kohdistukset :erapaiva :koontilaskun-kuukausi))
      "Erapäivä muutetaan")
    (is (not= (:erapaiva alkuperainen) (:erapaiva paivitetty)) "Erapäivä muutetaan")
    (is (not= (:koontilaskun-kuukausi alkuperainen) (:koontilaskun-kuukausi paivitetty)) "Erapäivä muutetaan")))

(deftest saako-kulua-tallentaa?
  (let [erapaiva #inst "2020-09-30T23:00:00.000-00:00"
        urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
        vanha-erapaiva nil
        ;; Feikkaa, että välikatselmus on pidetty
        ei-saa-koska-valikatselmus-pidetty (with-redefs [valikatselmus-kyselyt/hintapaatos-tehty? (fn [_ _] true)]
                                             (kulut/tarkista-saako-kulua-tallentaa (:db jarjestelma) urakka-id erapaiva vanha-erapaiva))
        ;; Feikkaa, että välikatselmusta ei ole vielä ehditty pitää
        saa-koska-valikatselmus-pitamatta (with-redefs [valikatselmus-kyselyt/hintapaatos-tehty? (fn [_ _] false)]
                                            (kulut/tarkista-saako-kulua-tallentaa (:db jarjestelma) urakka-id erapaiva vanha-erapaiva))]
    (is (= false ei-saa-koska-valikatselmus-pidetty))
    (is (= true saa-koska-valikatselmus-pitamatta))))

(deftest kulun-myohainen-muokkaus-roolirajoitus
  (let [urakka-id 1
        vanha-erapaiva #inst "2021-12-15T21:00:00.000-00:00"
        urakoitsijan-kayttaja {:roolit #{}
                               :organisaatioroolit {}
                               :urakkaroolit {urakka-id #{"vastuuhenkilo"}}}
        kutsu #(#'kulut/tarkista-myohainen-kulun-muokkaus urakoitsijan-kayttaja urakka-id vanha-erapaiva)]
    (testing "Muokkaus estetään yli kahden kuukauden jälkeen"
      (with-redefs [pvm/nyt (constantly #inst "2022-02-16T00:00:00.000-00:00")]
        (is (thrown? IllegalArgumentException (kutsu)))))
    (testing "Tasan kaksi kuukautta ei vielä estä muokkausta"
      (with-redefs [pvm/nyt (constantly #inst "2022-02-15T21:00:00.000-00:00")]
        (is (nil? (kutsu)))))
    (testing "Uuden kulun tallennus ei kuulu rajoitukseen"
      (with-redefs [pvm/nyt (constantly #inst "2022-02-16T00:00:00.000-00:00")]
        (is (nil? (#'kulut/tarkista-myohainen-kulun-muokkaus urakoitsijan-kayttaja urakka-id nil)))))))

(deftest kulun-myohainen-muokkaus-sallitut-roolit
  (let [urakka-id 1
        vanha-erapaiva #inst "2021-12-15T21:00:00.000-00:00"
        sallitut-roolit ["ELY_Urakanvalvoja" "ELY_Paakayttaja" "Tilaajan_Urakanvalvoja"]]
    (with-redefs [pvm/nyt (constantly #inst "2022-02-16T00:00:00.000-00:00")]
      (doseq [rooli sallitut-roolit]
        (is (nil? (#'kulut/tarkista-myohainen-kulun-muokkaus
                    {:roolit #{rooli}
                     :organisaatioroolit {}
                     :urakkaroolit {}}
                    urakka-id
                    vanha-erapaiva))
            (str "Roolin " rooli " pitää sallia myöhäinen muokkaus"))))))

(deftest paivita-kulua-eri-erapaivalla-valikatselmuksen-jalkeen
  (let [urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
        ;; Kulu on vuonna 2021
        uusi-kulu-laskun-numerolla (assoc uusi-kulu :laskun-numero "1233333")
        ;; Tallenna alkuperäinen kulu
        tallennettu-kulu (kutsu-http-palvelua :tallenna-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
                           {:urakka-id urakka-id
                            :kulu-kohdistuksineen uusi-kulu-laskun-numerolla})
        ;; Lisätään hoitokauden-alkuvuodelle 2020 uusi välikatselmus, jotta päivitys ei varmasti on
        hoitokauden-alkuvuosi 2020
        ;; Tehdään tavoitehinnan-alitus-paatos


        ;; Hae urakan hoitokauden alun tavoitehinta
        hoitokauden-alun-tavoitehinta (valikatselmus-kyselyt/hae-hoitokauden-alun-indeksikorjattu-tavoitehinta (:db jarjestelma) {:urakka-id urakka-id :hoitokauden-alkuvuosi hoitokauden-alkuvuosi})
        hoitokauden-lopun-tavoitehinta (valikatselmus-kyselyt/hae-oikaistu-tavoitehinta (:db jarjestelma) {:urakka-id urakka-id :hoitokauden-alkuvuosi hoitokauden-alkuvuosi})
        ;; Haetaan urakan parametrit
        urakan-parametrit (first (urakka-kyselyt/hae-urakan-parametrit (:db jarjestelma) {:urakkaid urakka-id}))
        kayttajaid (:id +kayttaja-jvh+)
        toteutuneet-kustannukset 5M
        alituksen-maara 10M
        siirron-maara 100M
        tavoitepalkkio 150M
        tavoitepalkkion-maksuprosentti (:tavoitepalkkion_maksuprosentti urakan-parametrit)
        tavoitepalkkion_maksimi_prosentti (:tavoitepalkkion_maksimi urakan-parametrit)
        kulu-id 1
        paatos (paatos-apurit/tavoitehinnan-alituspaatos urakka-id hoitokauden-alkuvuosi hoitokauden-alun-tavoitehinta hoitokauden-lopun-tavoitehinta toteutuneet-kustannukset
                 alituksen-maara siirron-maara tavoitepalkkio tavoitepalkkion-maksuprosentti tavoitepalkkion_maksimi_prosentti kulu-id false kayttajaid)

        _ (paatos-kyselyt/tee-tavoitehinnan-alituspaatos (:db jarjestelma) paatos)

        muokattu-kulu-eri-hoitokausi (assoc tallennettu-kulu
                                       :erapaiva #inst "2021-09-29T21:00:00.000-00:00"
                                       :koontilaskun-kuukausi "syyskuu/2-hoitovuosi")]

    (is (thrown? Exception (kutsu-http-palvelua :tallenna-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
                             {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
                              :kulu-kohdistuksineen muokattu-kulu-eri-hoitokausi})))))

(deftest paivita-valikatselmuksen-jalkeen
  (let [urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
        uusi-kulu-laskun-numerolla (assoc uusi-kulu :laskun-numero "1234567")
        ;; Tallenna alkuperäinen kulu - Menee hoitokaudelle 2021
        tallennettu-kulu (kutsu-http-palvelua :tallenna-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
                           {:urakka-id urakka-id
                            :kulu-kohdistuksineen uusi-kulu-laskun-numerolla})
        ;; Lisätään hoitokauden-alkuvuodelle 2021 uusi tavoitehinnan-alituspäätös, jotta päivitys ei varmasti onnistu
        hoitokauden-alkuvuosi 2021
        ;; Hae urakan hoitokauden alun tavoitehinta
        hoitokauden-alun-tavoitehinta (valikatselmus-kyselyt/hae-hoitokauden-alun-indeksikorjattu-tavoitehinta (:db jarjestelma) {:urakka-id urakka-id :hoitokauden-alkuvuosi hoitokauden-alkuvuosi})
        hoitokauden-lopun-tavoitehinta (valikatselmus-kyselyt/hae-oikaistu-tavoitehinta (:db jarjestelma) {:urakka-id urakka-id :hoitokauden-alkuvuosi hoitokauden-alkuvuosi})
        ;; Haetaan urakan parametrit
        urakan-parametrit (first (urakka-kyselyt/hae-urakan-parametrit (:db jarjestelma) {:urakkaid urakka-id}))
        kayttajaid (:id +kayttaja-jvh+)
        toteutuneet-kustannukset 5M
        alituksen-maara 10M
        siirron-maara 100M
        tavoitepalkkio 150M
        tavoitepalkkion-maksuprosentti (:tavoitepalkkion_maksuprosentti urakan-parametrit)
        tavoitepalkkion_maksimi_prosentti (:tavoitepalkkion_maksimi urakan-parametrit)
        kulu-id 1
        paatos (paatos-apurit/tavoitehinnan-alituspaatos urakka-id hoitokauden-alkuvuosi hoitokauden-alun-tavoitehinta hoitokauden-lopun-tavoitehinta toteutuneet-kustannukset
                 alituksen-maara siirron-maara tavoitepalkkio tavoitepalkkion-maksuprosentti tavoitepalkkion_maksimi_prosentti kulu-id false kayttajaid)

        _ (paatos-kyselyt/tee-tavoitehinnan-alituspaatos (:db jarjestelma) paatos)
        ;; Ja koitetaan siirtää kulu seuraavalle hoitokaudelle, jolla ei ole välikatselmusta tehtynä
        muokattu-kulu-eri-hoitokausi (assoc tallennettu-kulu
                                       :erapaiva #inst "2022-09-29T21:00:00.000-00:00"
                                       :koontilaskun-kuukausi "syyskuu/3-hoitovuosi")]

    ;; Tallennus ei saa onnistua, koska välikatselmus on pidetty ja hoitoivuosi 2021 "lukittu"
    (is (thrown? Exception (kutsu-http-palvelua :tallenna-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
                             {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
                              :kulu-kohdistuksineen muokattu-kulu-eri-hoitokausi})))))

(deftest paivita-maksuera-testi
  (let [vastaus-kulu-kokonaishintainen-tyo
        (kutsu-http-palvelua :tallenna-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
          {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
           :kulu-kohdistuksineen (assoc uusi-kulu :viite "1413418")})
        vastaus-kulu-akillinen-hoitotyo
        (kutsu-http-palvelua :tallenna-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
          {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
           :kulu-kohdistuksineen kulu-akillinen-hoitotyo})
        vastaus-kulu-muu
        (kutsu-http-palvelua :tallenna-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
          {:urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
           :kulu-kohdistuksineen kulu-rahavaraus})]

    (is (= (:maksueratyyppi (first (:kohdistukset vastaus-kulu-kokonaishintainen-tyo))) "kokonaishintainen"))
    (is (= (:maksueratyyppi (first (:kohdistukset vastaus-kulu-akillinen-hoitotyo))) "akillinen-hoitotyo"))
    (is (= (:maksueratyyppi (first (:kohdistukset vastaus-kulu-muu))) "muu"))))

(defn riisu-kilkkeet
  [kaikki rivi]
  (if (not= :tpi (first rivi))
    kaikki
    (let [[_ _ _ rivit] rivi]
      (apply conj kaikki rivit))))

(def odotettu-kulu_kohdistus-id-9
  {:maksuera-numero 115 :id 9, :tyyppi "lisatyo", :tavoitehintainen false,
   :kokonaissumma 400.77M, :erapaiva #inst "2019-10-15T21:00:00.000-00:00",
   :laskun-numero nil, :maksuera-alias nil, :koontilaskun-kuukausi "lokakuu/1-hoitovuosi",
   :liitteet [], :lisatyon-lisatieto nil, :lisatyonumero nil, :maksueratyyppi "lisatyo",
   :tehtava {:nimi nil, :id nil},
   :muu-tehtava-kaytossa false
   :summa 400.77M, :kohdistus-id 12,
   :muutos-voimassa-alkaen nil, :muutos-nimi nil, :muutos-id nil,
   :rahavaraus nil
   :toimenpideinstanssi (ffirst (q "SELECT id FROM toimenpideinstanssi WHERE nimi = 'Oulu MHU Soratien hoito TP'")),
   :tehtavaryhma 358, :lisatieto nil, :rivi 1})

(deftest hae-aikavalilla-kaikki-kulu-kohdistuksineen
  (testing "hae-aikavalilla-kaikki-kulu-kohdistuksineen"
    (let [urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
          alkupvm (pvm/->pvm "1.1.2019")
          loppupvm (pvm/->pvm "30.9.2024")
          vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                    :kulut-kohdistuksineen
                    +kayttaja-jvh+
                    {:urakka-id urakka-id
                     :alkupvm alkupvm
                     :loppupvm loppupvm})
          vastaus (reduce riisu-kilkkeet [] vastaus)
          odotettu-count 37
          kulu-id-9 (first (filter #(= 9 (:id %))
                             vastaus))]
      (is (= odotettu-count (count vastaus)))
      (is (= odotettu-kulu_kohdistus-id-9 kulu-id-9)))))

(deftest hae-hoitokauden-kulu-kohdistuksineen
  (testing "hae-hoitokauden-kulu-kohdistuksineent"
    (let [urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
          hoitokauden-alkupvm (pvm/->pvm "1.10.2019")
          hoitokauden-loppupvm (pvm/->pvm "30.9.2024")
          vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                    :kulut-kohdistuksineen
                    +kayttaja-jvh+
                    {:urakka-id urakka-id
                     :alkupvm hoitokauden-alkupvm
                     :loppupvm hoitokauden-loppupvm})
          vastaus (reduce riisu-kilkkeet [] vastaus)
          odotettu-count 36 ;; yksi kulu on päivätty ennen hoitokauden alkua
          kulu-id-9 (first (filter #(= 9 (:id %))
                             vastaus))]
      (is (= odotettu-count (count vastaus)))
      (is (= odotettu-kulu_kohdistus-id-9 kulu-id-9)))))

(deftest tallenna-kulu-vaaralla-tehtavaryhmalla
  (let [urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
        ;; Päivitetään testiä varten ykden tehtäväryhmän voimassaolo niin, että se ei ole voimassa
        ;; Käytetään tehtäväryhmää: Talvihoito (A)
        tehtavaryhmaid (:id (first (q-map "SELECT id FROM tehtavaryhma WHERE nimi = 'A - Talvihoito'")))
        talvihoito-toimenpideinstanssi-id (hae-toimenpideinstanssi-id urakka-id "23104")
        _ (u (format "UPDATE tehtavaryhma SET voimassaolo_alkuvuosi = '2000', voimassaolo_loppuvuosi = '2001' WHERE id = %s;" tehtavaryhmaid))
        virhe (try+ (kutsu-http-palvelua :tallenna-kulu (oulun-2019-urakan-urakoitsijan-urakkavastaava)
                      {:urakka-id urakka-id
                       :kulu-kohdistuksineen (-> uusi-kulu
                                               (assoc :erapaiva #inst "2021-12-01T00:00:00.000+02:00")
                                               (assoc-in [:kohdistukset 0 :tehtavaryhma] tehtavaryhmaid)
                                               (assoc-in [:kohdistukset 0 :toimenpideinstanssi] talvihoito-toimenpideinstanssi-id)
                                               (assoc-in [:kohdistukset 1 :tehtavaryhma] tehtavaryhmaid)
                                               (assoc-in [:kohdistukset 1 :toimenpideinstanssi] talvihoito-toimenpideinstanssi-id))})
                (catch [:type tyokalut-virheet/+viallinen-kutsu+] {:keys [virheet]}
                  (:virhe (first virheet)))
                (catch Exception e
                  (.getMessage e)))]

    (is (= "Kululle valittu tehtäväryhmä: 317, joka ei ole voimassa. Tehtäväryhmän voimassaolovuodet 2000 - 2001" virhe))))

(deftest koontilaskun-kuukausi->kuukausi-toimii
  (is (= 1 (harja.domain.kulut/koontilaskun-kuukausi->kuukausi "tammikuu/1-hoitovuosi" (pvm/->pvm "1.10.2022") (pvm/->pvm "30.9.2024"))) "tammikuu ei muuttunut 1:ksi")
  (is (= 2 (harja.domain.kulut/koontilaskun-kuukausi->kuukausi "helmikuu/1-hoitovuosi" (pvm/->pvm "1.10.2022") (pvm/->pvm "30.9.2024"))) "helmikuu ei muuttunut 2:ksi")
  (is (= 3 (harja.domain.kulut/koontilaskun-kuukausi->kuukausi "maaliskuu/1-hoitovuosi" (pvm/->pvm "1.10.2022") (pvm/->pvm "30.9.2024"))) "maaliskuu ei muuttunut 3:ksi")
  (is (= 4 (harja.domain.kulut/koontilaskun-kuukausi->kuukausi "huhtikuu/1-hoitovuosi" (pvm/->pvm "1.10.2022") (pvm/->pvm "30.9.2024"))) "huhtikuu ei muuttunut 4:ksi")
  (is (= 5 (harja.domain.kulut/koontilaskun-kuukausi->kuukausi "toukokuu/1-hoitovuosi" (pvm/->pvm "1.10.2022") (pvm/->pvm "30.9.2024"))) "toukokuu ei muuttunut 5:ksi")
  (is (= 6 (harja.domain.kulut/koontilaskun-kuukausi->kuukausi "kesäkuu/1-hoitovuosi" (pvm/->pvm "1.10.2022") (pvm/->pvm "30.9.2024"))) "kesäkuu ei muuttunut 6:ksi")
  (is (= 7 (harja.domain.kulut/koontilaskun-kuukausi->kuukausi "heinäkuu/1-hoitovuosi" (pvm/->pvm "1.10.2022") (pvm/->pvm "30.9.2024"))) "heinäkuu ei muuttunut 7:ksi")
  (is (= 8 (harja.domain.kulut/koontilaskun-kuukausi->kuukausi "elokuu/1-hoitovuosi" (pvm/->pvm "1.10.2022") (pvm/->pvm "30.9.2024"))) "elokuu ei muuttunut 8:ksi")
  (is (= 9 (harja.domain.kulut/koontilaskun-kuukausi->kuukausi "syyskuu/1-hoitovuosi" (pvm/->pvm "1.10.2022") (pvm/->pvm "30.9.2024"))) "syyskuu ei muuttunut 9:ksi")
  (is (= 10 (harja.domain.kulut/koontilaskun-kuukausi->kuukausi "lokakuu/1-hoitovuosi" (pvm/->pvm "1.10.2022") (pvm/->pvm "30.9.2024"))) "lokakuu ei muuttunut 10:ksi")
  (is (= 11 (harja.domain.kulut/koontilaskun-kuukausi->kuukausi "marraskuu/1-hoitovuosi" (pvm/->pvm "1.10.2022") (pvm/->pvm "30.9.2024"))) "marraskuu ei muuttunut 11:ksi")
  (is (= 12 (harja.domain.kulut/koontilaskun-kuukausi->kuukausi "joulukuu/1-hoitovuosi" (pvm/->pvm "1.10.2022") (pvm/->pvm "30.9.2024"))) "joulukuu ei muuttunut 12:ksi"))

(deftest koontilaskun-kuukausi->vuosi-toimii
  (is (= 2023 (harja.domain.kulut/koontilaskun-kuukausi->vuosi "lokakuu/1-hoitovuosi" (pvm/->pvm "1.10.2023") (pvm/->pvm "30.9.2028"))) "vuosi ei muuttunut 2023:ksi")
  (is (= 2024 (harja.domain.kulut/koontilaskun-kuukausi->vuosi "marraskuu/2-hoitovuosi" (pvm/->pvm "1.10.2023") (pvm/->pvm "30.9.2028"))) "vuosi ei muuttunut 2024:ksi")
  (is (= 2025 (harja.domain.kulut/koontilaskun-kuukausi->vuosi "maaliskuu/2-hoitovuosi" (pvm/->pvm "1.10.2023") (pvm/->pvm "30.9.2028"))) "vuosi ei muuttunut 2025:ksi")
  (is (= 2025 (harja.domain.kulut/koontilaskun-kuukausi->vuosi "lokakuu/3-hoitovuosi" (pvm/->pvm "1.10.2023") (pvm/->pvm "30.9.2028"))) "vuosi ei muuttunut 2025:ksi")
  (is (= 2026 (harja.domain.kulut/koontilaskun-kuukausi->vuosi "lokakuu/4-hoitovuosi" (pvm/->pvm "1.10.2023") (pvm/->pvm "30.9.2028"))) "vuosi ei muuttunut 2026:ksi")
  (is (= 2027 (harja.domain.kulut/koontilaskun-kuukausi->vuosi "huhtikuu/4-hoitovuosi" (pvm/->pvm "1.10.2023") (pvm/->pvm "30.9.2028"))) "vuosi ei muuttunut 2026:ksi")
  (is (= 2028 (harja.domain.kulut/koontilaskun-kuukausi->vuosi "toukokuu/5-hoitovuosi" (pvm/->pvm "1.10.2023") (pvm/->pvm "30.9.2028"))) "vuosi ei muuttunut 2027:ksi"))

(deftest harjan-generoimat-kulut-haetaan-toteutuneet-kustannukset-taulusta
  (let [urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
        alkupvm (pvm/->pvm "1.2.2020")
        loppupvm (pvm/->pvm "31.3.2020")
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :kulut-kohdistuksineen
                  +kayttaja-jvh+
                  {:urakka-id urakka-id
                   :alkupvm alkupvm
                   :loppupvm loppupvm})
        vastaus (reduce riisu-kilkkeet [] vastaus)
        harjan-generoimat (filter #(true? (:harjan-generoima %)) vastaus)]

    ;; Varmistetaan että Harjan generoimat kulut löytyvät
    (is (= (count harjan-generoimat) 3) "Harjan generoimia kuluja pitäisi löytyä 3")

    ;; Tarkistetaan että harjan-generoima-lippu on asetettu
    (is (every? true? (map :harjan-generoima harjan-generoimat))
      "Kaikilla toteutuneet_kustannukset-taulusta haetuilla kuluilla pitää olla harjan-generoima=true")

    ;; Tarkistetaan että summat ovat oikein (indeksikorjatut summat kannassa)
    (let [summat (set (map :summa harjan-generoimat))]
      (is (contains? summat 49.55M) "Maaliskuun kulujen summa pitää löytyä")
      (is (contains? summat 252.954M) "Helmikuun kulun summa pitää löytyä"))

    ;; Tarkistetaan että eräpäivät ovat oikein (kuukauden ensimmäinen päivä)
    (let [erapaivat (set (map #(pvm/pvm (:erapaiva %)) harjan-generoimat))]
      (is (contains? erapaivat "01.02.2020") "Helmikuun kulu pitää löytyä")
      (is (contains? erapaivat "01.03.2020") "Maaliskuun kulu pitää löytyä"))

    ;; Tarkistetaan että lisätieto on oikein
    (is (every? #(= "Harjan automaattisesti luoma kulu." (:lisatieto %)) harjan-generoimat)
      "Harjan generoimilla kuluilla pitää olla oikea lisätieto")))

(deftest harjan-generoimat-kulut-erotetaan-tavallista-kuluista
  (let [urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
        alkupvm (pvm/->pvm "1.2.2020")
        loppupvm (pvm/->pvm "31.3.2020")
        vastaus (kutsu-palvelua (:http-palvelin jarjestelma)
                  :kulut-kohdistuksineen
                  +kayttaja-jvh+
                  {:urakka-id urakka-id
                   :alkupvm alkupvm
                   :loppupvm loppupvm})
        vastaus (reduce riisu-kilkkeet [] vastaus)
        harjan-generoimat (filter #(true? (:harjan-generoima %)) vastaus)
        tavalliset-kulut (filter #(not (:harjan-generoima %)) vastaus)]

    ;; Varmistetaan että molempia tyyppejä löytyy
    (is (pos? (count harjan-generoimat)) "Harjan generoimia kuluja pitäisi löytyä")
    (is (pos? (count tavalliset-kulut)) "Tavallisia kuluja pitäisi löytyä")

    ;; Varmistetaan että harjan-generoima-lippu erottaa kulut oikein
    (is (every? true? (map :harjan-generoima harjan-generoimat))
      "Harjan generoimilla kuluilla pitää olla harjan-generoima=true")
    (is (every? #(or (nil? (:harjan-generoima %)) (false? (:harjan-generoima %))) tavalliset-kulut)
      "Tavallisilla kuluilla ei pitäisi olla harjan-generoima=true")))

(deftest harjan-generoimat-kulut-eivat-nay-jos-ei-dataa
  (let [urakka-id (hae-oulun-maanteiden-hoitourakan-2019-2024-id)
        ;; Haetaan ajalta jolloin ei ole toteutuneet_kustannukset-taulun dataa
        alkupvm (pvm/->pvm "1.1.2030")
        loppupvm (pvm/->pvm "31.3.2030")
        kulut (kutsu-palvelua (:http-palvelin jarjestelma)
                :kulut-kohdistuksineen
                +kayttaja-jvh+
                {:urakka-id urakka-id
                 :alkupvm alkupvm
                 :loppupvm loppupvm})
        vastaus (reduce riisu-kilkkeet [] kulut)
        harjan-generoimat (filter #(true? (:harjan-generoima %)) vastaus)]

    ;; Varmistetaan että Harjan generoimia kuluja ei löydy kun ei ole dataa
    (is (zero? (count harjan-generoimat))
      "Harjan generoimia kuluja ei pitäisi löytyä kun toteutuneet_kustannukset-taulussa ei ole dataa aikavälillä")))

(deftest erillishankintakulu-siirtyy-toteutuneet-kustannukset-tauluun
  (let [db (:db jarjestelma)
        kayttaja-id (:id +kayttaja-jvh+)
        tpi-id (hae-oulun-maanteiden-hoitourakan-toimenpideinstanssi "23151")
        sopimus-id (hae-oulun-maanteiden-hoitourakan-2019-2024-sopimus-id)
        tehtavaryhma-id (hae-tehtavaryhman-id "W - Erillishankinnat")

        ;; Luodaan rivi menneeseen kuukauteen (2021/10), jotta siirtoehto täyttyy
        _ (i (format "INSERT INTO kustannusarvioitu_tyo
                        (vuosi, kuukausi, summa, tyyppi, tehtava, tehtavaryhma,
                         toimenpideinstanssi, sopimus, luotu, luoja,
                         summa_indeksikorjattu, versio, osio, \"siirretty?\")
                      VALUES (2021, 10, 500, 'laskutettava-tyo', null, %s,
                              %s, %s, NOW(), %s, 500, 0, 'erillishankinnat', false);"
               tehtavaryhma-id tpi-id sopimus-id kayttaja-id))
        uusi-rivi-id (ffirst (q "SELECT id FROM kustannusarvioitu_tyo
                                  WHERE osio = 'erillishankinnat'
                                    AND vuosi = 2021 AND kuukausi = 10
                                    AND summa = 500
                                  ORDER BY id DESC LIMIT 1;"))

        ;; Kutsutaan siirtofunktiota pvm:llä joka on lisätyn rivin kuukauden jälkeen
        ;; siirra-kustannukset käyttää idempotenssitarkistusta, joten nollataan
        ;; siirretty?-lippu ensin koko taulussa (sama kuin kustannusarvioiden_toteumat_siirto_test.clj:ssä)
        _ (u "UPDATE kustannusarvioitu_tyo SET \"siirretty?\" = false WHERE id = " uusi-rivi-id ";")
        siirto-pvm (pvm/luo-pvm 2021 10 11)
        _ (kustannusarvioiden-toteumat/siirra-kustannukset db siirto-pvm)

        ;; Tarkistetaan tulos
        toteutunut (first (q-map (format "SELECT * FROM toteutuneet_kustannukset
                                           WHERE toimenpideinstanssi = %s
                                             AND vuosi = 2021 AND kuukausi = 10
                                             AND summa = 500;"
                                   tpi-id)))
        siirretty? (ffirst (q (format "SELECT \"siirretty?\" FROM kustannusarvioitu_tyo
                                        WHERE id = %s;" uusi-rivi-id)))]

    (is (some? toteutunut) "Erillishankintarivi löytyy toteutuneet_kustannukset-taulusta siirron jälkeen.")
    (is (true? siirretty?) "kustannusarvioitu_tyo-rivin siirretty?-lippu on true siirron jälkeen.")

    ;; Siivotaan luodut rivit
    (u (format "DELETE FROM toteutuneet_kustannukset WHERE toimenpideinstanssi = %s
                  AND vuosi = 2021 AND kuukausi = 10 AND summa = 500;" tpi-id))
    (u (format "DELETE FROM kustannusarvioitu_tyo WHERE id = %s;" uusi-rivi-id))))
