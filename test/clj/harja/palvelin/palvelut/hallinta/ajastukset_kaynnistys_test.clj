(ns harja.palvelin.palvelut.hallinta.ajastukset-kaynnistys-test
  (:require [clojure.spec.alpha :as s]
            [clojure.test :refer [deftest is]]
            [harja.domain.oikeudet :as oikeudet]
            [harja.domain.tieturvallisuuspeitto :as peitto-domain]
            [harja.kyselyt.ajastetut-tehtavat-kyselyt :as ajastetut-tehtavat]
            [harja.kyselyt.lukot :as lukot]
            [harja.kyselyt.tieturvallisuuspeitto-kyselyt :as peitto-kyselyt]
            [harja.palvelin.ajastetut-tehtavat.tieturvallisuuspeitto :as peitto]
            [harja.palvelin.palvelut.hallinta.ajastukset-palvelu :as palvelu]
            [harja.palvelin.tyokalut.lukot :as lukitus]))

(def rajaus {:kohde :kaikki :maksimikesto-sekunteina 600})

(deftest virheellinen-historiarajaus-hylataan-molemmilla-julkisilla-rajoilla
  (let [virheellinen (assoc rajaus :urakka-id 1)
        tietokantakutsut (atom 0)
        virhe (fn [f]
                (try (f) nil (catch clojure.lang.ExceptionInfo e e)))]
    (with-redefs [oikeudet/vaadi-kirjoitusoikeus (fn [& _])
                  peitto-kyselyt/hae-ajon-rajaukset (fn [& _] (swap! tietokantakutsut inc))
                  lukitus/aja-istuntolukolla (fn [& _] (swap! tietokantakutsut inc))]
      (let [odotettu (virhe #(peitto/muodosta-historiatayton-aloitus virheellinen))
            suora (virhe #(peitto/aja-tieturvallisuuspeiton-historiataytto :db virheellinen))
            palvelun (virhe #(palvelu/aja-tieturvallisuuspeiton-historiataytto
                               :db :kayttaja virheellinen))]
        (is (= "Tieturvallisuuspeiton historiatäytön rajaus ei vastaa sopimusta"
               (some-> odotettu .getMessage) (some-> suora .getMessage) (some-> palvelun .getMessage)))
        (is (= (ex-data odotettu) (ex-data suora) (ex-data palvelun)))
        (is (zero? @tietokantakutsut))))))

(deftest virheellisen-aikabudjetin-kyselyselitys-sailyy
  ;; HTTP-palvelin palauttaa tämän sellaisenaan virheellisen pyynnön vastauksessa.
  (is (= (str "59 - failed: (<= +minimi-aikabudjetti-sekunteina+ % "
           "+maksimi-aikabudjetti-sekunteina+) in: [:maksimikesto-sekunteina] "
           "at: [:maksimikesto-sekunteina] spec: "
           ":harja.domain.tieturvallisuuspeitto/maksimikesto-sekunteina\n")
         (s/explain-str ::peitto-domain/historiatayton-rajaus
           {:kohde :kaikki :maksimikesto-sekunteina 59}))))

(deftest varattu-lukko-ilmoitetaan-kaynnistajalle
  (with-redefs [lukitus/aja-istuntolukolla (fn [db _ suorita] (suorita db))
                oikeudet/vaadi-kirjoitusoikeus (fn [& _])
                peitto-kyselyt/hae-ajon-rajaukset (fn [& _] [])
                lukot/varaa-lukko! (fn [& _] nil)]
    (is (= {:tila :lukossa}
           (palvelu/aja-tieturvallisuuspeiton-historiataytto :db :kayttaja rajaus)))))

(deftest kaynnistysvastauksen-jalkeen-ajo-saa-jatkua-taustalla
  (let [vapauta-tyo (promise)
        tyo-valmis (promise)
        loki-aloitettu (atom false)]
    (with-redefs [lukitus/aja-istuntolukolla (fn [db _ suorita] (suorita db))
                  oikeudet/vaadi-kirjoitusoikeus (fn [& _])
                  peitto-kyselyt/hae-ajon-rajaukset (fn [& _] [])
                  lukot/varaa-lukko! (fn [& _] "omistaja")
                  lukot/vapauta-lukko! (fn [& _] (deliver tyo-valmis true) true)
                  ajastetut-tehtavat/aloita-jatkuva-ajo<! (fn [& _] {:id 1})
                  ajastetut-tehtavat/paivita-jatkuvan-ajon-tila!
                  (fn [_ {:keys [tila]}]
                    (when (= "kaynnissa" tila) (reset! loki-aloitettu true)))
                  peitto-kyselyt/hae-laskettavat-tieturvallisuuspeiton-jaksot
                  (fn [& _] @vapauta-tyo [])]
      (try
        (is (= {:tila :aloitettu}
               (palvelu/aja-tieturvallisuuspeiton-historiataytto :db :kayttaja rajaus)))
        (is @loki-aloitettu)
        (is (not (realized? tyo-valmis)))
        (finally
          (deliver vapauta-tyo true)
          (is (true? (deref tyo-valmis 5000 nil))))))))

(deftest kaynnistysvirhe-ei-vuoda-teknisia-tietoja
  (with-redefs [lukitus/aja-istuntolukolla (fn [db _ suorita] (suorita db))
                oikeudet/vaadi-kirjoitusoikeus (fn [& _])
                peitto-kyselyt/hae-ajon-rajaukset (fn [& _] [])
                lukot/varaa-lukko! (fn [& _] (throw (Exception. "tekninen virhe")))]
    (let [vastaus (palvelu/aja-tieturvallisuuspeiton-historiataytto :db :kayttaja rajaus)]
      (is (= :virhe (:tila vastaus)))
      (is (not (re-find #"tekninen virhe" (str vastaus)))))))

(deftest kaynnistys-ei-jaa-odottamaan-ikuisesti
  (let [vapauta (promise)]
    (with-redefs [palvelu/+historiatayton-kaynnistyksen-aikaraja-ms+ 50
                  lukitus/aja-istuntolukolla (fn [& _] @vapauta)
                  oikeudet/vaadi-kirjoitusoikeus (fn [& _])
                  peitto-kyselyt/hae-ajon-rajaukset (fn [& _] [])]
      (try
        (is (= :virhe
               (:tila (palvelu/aja-tieturvallisuuspeiton-historiataytto :db :kayttaja rajaus))))
        (finally (deliver vapauta true))))))

(deftest kaynnistys-kasittelee-myos-error-poikkeuksen
  (with-redefs [lukitus/aja-istuntolukolla (fn [& _] (throw (StackOverflowError.)))
                oikeudet/vaadi-kirjoitusoikeus (fn [& _])
                peitto-kyselyt/hae-ajon-rajaukset (fn [& _] [])]
    (is (= :virhe
           (:tila (palvelu/aja-tieturvallisuuspeiton-historiataytto :db :kayttaja rajaus))))))
