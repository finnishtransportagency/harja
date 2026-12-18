(ns harja.palvelin.palvelut.hallinta.ajastukset-kaynnistys-test
  (:require [clojure.test :refer [deftest is]]
            [harja.domain.oikeudet :as oikeudet]
            [harja.kyselyt.ajastetut-tehtavat-kyselyt :as ajastetut-tehtavat]
            [harja.kyselyt.lukot :as lukot]
            [harja.kyselyt.tieturvallisuuspeitto-kyselyt :as peitto-kyselyt]
            [harja.palvelin.palvelut.hallinta.ajastukset-palvelu :as palvelu]
            [harja.palvelin.tyokalut.lukot :as lukitus]))

(def rajaus {:kohde :kaikki :maksimikesto-sekunteina 600})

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
