(ns harja.palvelin.integraatiot.api.paallystyskohteiden-pituudet-test
  (:require [clojure.test :refer [deftest is testing]]
            [harja.domain.tierekisteri :as tr]
            [harja.domain.oikeudet :as oikeudet]
            [harja.domain.yllapitokohde :as kohde-domain]
            [harja.kyselyt.konversio :as konversio]
            [harja.kyselyt.paallystys-kyselyt :as kyselyt]
            [harja.palvelin.integraatiot.api.analytiikka :as analytiikka]
            [harja.palvelin.palvelut.yllapitokohteet.maaramuutokset :as maaramuutokset]
            [harja.palvelin.palvelut.yllapitokohteet.paallystys :as paallystys]
            [harja.palvelin.palvelut.yllapitokohteet.yleiset :as yleiset]))

(def osoite {:tr-numero 20 :tr-alkuosa 1 :tr-alkuetaisyys 100
             :tr-loppuosa 2 :tr-loppuetaisyys 200})

(deftest hyvaksytty-pituus-ja-uudelleenkasittely
  (let [kutsut (atom [])
        valmis {:tila :valmis}
        hyvaksytty {:tila :lukittu :tekninen-osa_paatos "hyvaksytty"}]
    (with-redefs [kyselyt/jaadyta-paallystyskohteen-pituudet!
                  (fn [db parametrit] (swap! kutsut conj [db parametrit]))]
      (kyselyt/jaadyta-pituudet-hyvaksyttaessa :transaktio 10 20 valmis hyvaksytty)
      (kyselyt/jaadyta-pituudet-hyvaksyttaessa :transaktio 10 20 hyvaksytty hyvaksytty)
      (kyselyt/jaadyta-pituudet-hyvaksyttaessa :transaktio 10 20 valmis {:tila :lukittu})
      (is (= [[:transaktio {:yllapitokohde_id 20 :muokkaaja 10}]] @kutsut))
      (kyselyt/jaadyta-pituudet-hyvaksyttaessa :transaktio 10 20 valmis hyvaksytty)
      (is (= 2 (count @kutsut))))))

(deftest pituuden-lukeminen
  (let [hyvaksytty (assoc osoite :pituus-jaadytetty? true :hyvaksytty-pituus 700)]
    (is (= 700 (tr/laske-tien-pituus {1 900 2 1000} hyvaksytty)))
    (is (= 700 (tr/laske-tien-pituus {1 1200 2 1000} hyvaksytty)))
    (is (= 1300 (tr/laske-tien-pituus {1 1200 2 1000} (assoc hyvaksytty :pituus-jaadytetty? false))))
    (is (nil? (tr/laske-tien-pituus {1 1200 2 1000} (assoc hyvaksytty :hyvaksytty-pituus nil))))
    (is (= 0 (tr/laske-tien-pituus {} (assoc hyvaksytty :hyvaksytty-pituus 0))))
    (is (nil? (tr/laske-tien-pituus {} (assoc osoite :tr-loppuosa nil))))
    (is (= 1200 (tr/laske-tien-pituus {1 1200 2 1000}
                                      (assoc osoite :tr-alkuetaisyys 200))))))

(deftest avattu-ilmoitus-kayttaa-nykyista-pituutta
  (let [rivi (assoc osoite :pituus-jaadytetty? true :hyvaksytty-pituus 700)
        osat {1 900 2 1000}]
    (is (= 700 (tr/laske-ilmoituksen-tien-pituus osat rivi :lukittu)))
    (is (= 1000 (tr/laske-ilmoituksen-tien-pituus osat rivi :valmis)))
    (is (= 900 (tr/laske-ilmoituksen-tien-pituus osat (assoc rivi :tr-alkuetaisyys 200) :valmis)))))

(deftest osoitteen-ulkopuoliset-tieosat-eivat-muuta-pituutta
  (let [osoite {:tr-alkuosa 3 :tr-alkuetaisyys 100 :tr-loppuosa 3 :tr-loppuetaisyys 200}]
    (is (= 100 (tr/laske-tien-pituus {1 1000 2 1000} osoite)))
    (is (= 100 (tr/laske-tien-pituus {4 1000} osoite)))
    (is (nil? (tr/laske-tien-pituus {1 1000 3 150} osoite)))))

(deftest hyvaksytysta-ilmoituksesta-haetaan-alikohteen-pituus-kirjoittamatta
  (let [versio (atom 1)
        kirjoitukset (atom [])
        rivi {:id 1 :tila "lukittu" :tekninen-osa_paatos "hyvaksytty"
              :kohdeosa_id 2 :kohdeosa_nimi "Alikohde" :kohdeosa_tr-numero 20
              :kohdeosa_tr-alkuosa 1 :kohdeosa_tr-alkuetaisyys 100
              :kohdeosa_tr-loppuosa 2 :kohdeosa_tr-loppuetaisyys 200
              :kohdeosa_hyvaksytty-pituus 700 :kohdeosa_pituus-jaadytetty? true}]
    (with-redefs [oikeudet/vaadi-lukuoikeus (fn [& _])
                  konversio/pgarray->vector (fn [_] [2021])
                  kohde-domain/yllapitokohteen-kokonaishinta (fn [& _] 0)
                  kyselyt/hae-paallystysilmoitus-kohdetietoineen-paallystyskohteella (fn [& _] [(assoc rivi :versio @versio)])
                  kyselyt/hae-kohdeosan-pot2-paallystekerrokset (fn [& _] [])
                  kyselyt/hae-pot2-alustarivit-ilmoitukseen (fn [& _] [])
                  kyselyt/hae-paallystysilmoituksen-kommentit (fn [& _] [])
                  kyselyt/jaadyta-paallystyskohteen-pituudet! (fn [& args] (swap! kirjoitukset conj args))
                  maaramuutokset/hae-ja-summaa-maaramuutokset (fn [& _] {})]
      (doseq [numero [1 2]]
        (reset! versio numero)
        (let [ilmoitus (paallystys/hae-urakan-paallystysilmoitus-paallystyskohteella
                         nil nil {:urakka-id 1 :paallystyskohde-id 1})
              alikohde (if (= numero 1)
                         (first (get-in ilmoitus [:ilmoitustiedot :osoitteet]))
                         (first (:paallystekerros ilmoitus)))]
          (is (= 700 (:hyvaksytty-pituus alikohde)))
          (is (= 700 (tr/laske-tien-pituus {1 1200 2 1000} alikohde)))))
      (is (empty? @kirjoitukset)))))

(deftest analytiikan-kohteen-ja-alikohteen-pituus
  (let [tieverkko (atom {20 {1 600 2 1000} 21 {1 800 2 1000}})
        jaadytetty? (atom true)
        parametrit {:alkuaika "2022-07-15T00:00:00Z" :loppuaika "2022-07-15T23:59:59Z"}
        kohde (assoc osoite :id 1 :hyvaksytty-pituus 700)
        alikohde (assoc osoite :id 2 :yllapitokohde 1 :tr-numero 21 :poistettu true :hyvaksytty-pituus 900)]
    (with-redefs [kyselyt/hae-paallystyskohteet-analytiikalle (fn [_ _] [(assoc kohde :pituus-jaadytetty? @jaadytetty?)])
                  kyselyt/hae-paallystyksen-alikohteet-analytiikalle (fn [_ _] [(assoc alikohde :pituus-jaadytetty? @jaadytetty?)])
                  yleiset/laske-osien-pituudet (fn [_ kohteet]
                                               (is (= #{20 21} (set (map :tr-numero kohteet))))
                                               @tieverkko)]
      (let [hae #(first (:paallystyskohteet (analytiikka/hae-paallystyskohteet nil parametrit)))
            ennen (hae)]
        (swap! tieverkko assoc 20 {1 900 2 1000} 21 {1 1100 2 1000})
        (let [jalkeen (hae)]
          (is (= 700 (:pituus ennen) (:pituus jalkeen)))
          (is (= 900 (-> ennen :alikohteet first :pituus) (-> jalkeen :alikohteet first :pituus)))
          (is (true? (-> jalkeen :alikohteet first :poistettu)))
          (is (not (contains? jalkeen :hyvaksytty-pituus)))
          (is (not (contains? (first (:alikohteet jalkeen)) :pituus-jaadytetty?))))
        (reset! jaadytetty? false)
        (let [avoin (hae)]
          (is (= 1000 (:pituus avoin)))
          (is (= 1200 (-> avoin :alikohteet first :pituus))))))))
