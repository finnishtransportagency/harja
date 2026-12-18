(ns harja.palvelin.tyokalut.jatkuva-ajo-test
  (:require [cheshire.core :as cheshire]
            [clojure.test :refer :all]
            [harja.palvelin.ajastetut-tehtavat.tieturvallisuuspeitto :as tieturvallisuuspeitto]
            [harja.kyselyt.ajastetut-tehtavat-kyselyt :as ajastetut-tehtavat-kyselyt]
            [harja.kyselyt.lukot :as lukot-kyselyt]
            [harja.palvelin.tyokalut.jatkuva-ajo :as jatkuva-ajo]
            [harja.palvelin.tyokalut.lukot :as lukitus]))

(deftest geneerinen-ajo-sailyy-mittauksettomana
  (let [lokit (atom [])
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "geneerinen_ajo"
                   :suoritustapa :yoajo
                   :maksimikesto-sekunteina 60
                   :rajaus {}})
        adapteri {:lukon-tunniste "geneerinen_ajo"
                  :lukon-vanhenemisaika-sekunteina 180
                  :hae-tyot (fn [_db _rajaus] [{:id 1}])
                  :kasittele-tyo (fn [_db _tyo] nil)}]
    (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/uudista-lukko? (fn [& _] true)
                  lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<! (fn [& _] {:id 10})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
                  (fn [_db parametrit] (swap! lokit conj parametrit))
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty false}])]
      (jatkuva-ajo/aja! :db aloitus adapteri)
      (is (every? #(nil? (:mittaus %)) @lokit)))))

(deftest virheellinen-tarkastusmaara-ei-muunnu-nollaksi
  (let [lokit (atom [])
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "tieturvallisuuspeiton_historiataytto"
                   :suoritustapa :historiataytto
                   :maksimikesto-sekunteina 60
                   :rajaus {:kohde :urakka :urakka-id 44}})
        adapteri {:lukon-tunniste "tieturvallisuuspeiton_laskenta"
                  :lukon-vanhenemisaika-sekunteina 180
                  :mittaus? true
                  :hae-tyot (fn [_db _rajaus] [{:urakka-id 44
                                                :jakso-alku "2026-01-01"
                                                :jakso-loppu "2026-01-14"}])
                  :kasittele-tyo (fn [_db _tyo] "ei-mittaus")
                  :kuvaa-tyo identity}]
    (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/uudista-lukko? (fn [& _] true)
                  lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<! (fn [& _] {:id 10})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
                  (fn [_db parametrit] (swap! lokit conj parametrit))
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty false}])]
      (is (thrown-with-msg? clojure.lang.ExceptionInfo
            #"työyksikkö epäonnistui"
            (jatkuva-ajo/aja! :db aloitus adapteri)))
      (is (= false (:onnistunut (last @lokit)))))))

(deftest historiatayton-mittaus-paivitetaan-ajolokiin
  (let [lokit (atom [])
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "tieturvallisuuspeiton_historiataytto"
                   :suoritustapa :historiataytto
                   :maksimikesto-sekunteina 60
                   :rajaus {:kohde :urakka :urakka-id 44}})
        adapteri {:lukon-tunniste "tieturvallisuuspeiton_laskenta"
                  :lukon-vanhenemisaika-sekunteina 180
                  :mittaus? true
                  :hae-tyot (fn [_db _rajaus]
                              [{:urakka-id 44
                                :jakso-alku "2026-01-01"
                                :jakso-loppu "2026-01-14"}])
                  :kasittele-tyo (fn [_db _tyo] {:tarkastuksia 7})
                  :kuvaa-tyo identity}]
    (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/uudista-lukko? (fn [& _] true)
                  lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<!
                  (fn [& _] {:id 10})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
                  (fn [_db parametrit] (swap! lokit conj parametrit))
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty false}])]
      (jatkuva-ajo/aja! :db aloitus adapteri)
      (let [mittaus (cheshire/parse-string (:mittaus (last @lokit)) true)]
        (is (= 1 (:kasitellyt-jaksot mittaus)))
        (is (= 0 (:jaljella-olevat-jaksot mittaus)))
        (is (= 7 (:tarkastuksia mittaus)))
        (is (= {:urakka-id 44
                :jakso-alku "2026-01-01"
                :jakso-loppu "2026-01-14"
                :tila "valmis"
                :tarkastuksia 7}
               (dissoc (:viimeisin-jakso mittaus) :kesto-ms)))))))

(deftest virheellinen-aloitusilmoitus-hylataan-ennen-lukitusta
  (let [aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "testi_ajo"
                   :suoritustapa :historiataytto
                   :maksimikesto-sekunteina 60
                   :rajaus {}})
        lukitusta-yritetty? (atom false)
        adapteri {:lukon-tunniste "testi_ajo"
                  :lukon-vanhenemisaika-sekunteina 180
                  :hae-tyot (fn [& _] [])
                  :kasittele-tyo (fn [& _])
                  :ilmoita-aloituksesta! "virheellinen"}]
    (with-redefs [lukot-kyselyt/varaa-lukko!
                  (fn [& _] (reset! lukitusta-yritetty? true) nil)]
      (is (thrown? clojure.lang.ExceptionInfo
            (jatkuva-ajo/aja! :db aloitus adapteri)))
      (is (false? @lukitusta-yritetty?)))))

(deftest historiatayton-aloitussopimus-on-yksiselitteinen
  (is (= {:tila :aloitettu
          :ajotyyppi "testi_ajo"
          :suoritustapa :historiataytto
          :maksimikesto-sekunteina 300
          :rajaus {:kohde :kaikki}}
         (jatkuva-ajo/muodosta-aloitus
           {:ajotyyppi "testi_ajo"
            :suoritustapa :historiataytto
            :maksimikesto-sekunteina 300
            :rajaus {:kohde :kaikki}})))
  (is (thrown-with-msg?
        clojure.lang.ExceptionInfo
        #"Jatkuvan ajon aloitus ei vastaa sopimusta"
        (jatkuva-ajo/muodosta-aloitus
          {:ajotyyppi "testi_ajo"
           :suoritustapa :historiataytto
           :rajaus {:kohde :kaikki}})))
  (is (thrown-with-msg?
        clojure.lang.ExceptionInfo
        #"Jatkuvan ajon aloitus ei vastaa sopimusta"
        (jatkuva-ajo/muodosta-aloitus
          {:ajotyyppi "testi_ajo"
           :suoritustapa :tuntematon
           :maksimikesto-sekunteina 300
           :rajaus {:kohde :kaikki}}))))

(deftest tieturvallisuuspeiton-historiarajaus-patkii
  (is (= {:tila :aloitettu
          :ajotyyppi "tieturvallisuuspeiton_historiataytto"
          :suoritustapa :historiataytto
          :maksimikesto-sekunteina 600
          :rajaus {:kohde :elinvoimakeskus
                   :evk-id 42
                   :hoitokauden-alkuvuosi 2025}}
         (tieturvallisuuspeitto/muodosta-historiatayton-aloitus
           {:kohde :elinvoimakeskus
            :evk-id 42
            :hoitokauden-alkuvuosi 2025
            :maksimikesto-sekunteina 600})))
  (is (thrown-with-msg?
        clojure.lang.ExceptionInfo
        #"Tieturvallisuuspeiton historiatäytön rajaus ei vastaa sopimusta"
        (tieturvallisuuspeitto/muodosta-historiatayton-aloitus
          {:kohde :kaikki
           :urakka-id 10
           :maksimikesto-sekunteina 600}))))

(deftest historiatayton-rajaus-hyvaksyy-aikarajat-ja-hylkaa-virheelliset-tiedot
  (doseq [aika [60 86400]]
    (is (= {:kohde :urakka :urakka-id 42 :hoitokauden-alkuvuosi 2023}
           (:rajaus (tieturvallisuuspeitto/muodosta-historiatayton-aloitus
                      {:kohde :urakka :urakka-id 42 :hoitokauden-alkuvuosi 2023
                       :maksimikesto-sekunteina aika})))))
  (doseq [rajaus [{:kohde :kaikki :maksimikesto-sekunteina 59}
                  {:kohde :kaikki :maksimikesto-sekunteina 86401}
                  {:kohde :kaikki :maksimikesto-sekunteina "600"}
                  {:kohde :kaikki}
                  {:kohde :urakka :urakka-id 42 :evk-id 10 :maksimikesto-sekunteina 600}
                  {:kohde :urakka :urakka-id {:id 42} :maksimikesto-sekunteina 600}
                  {:kohde :kaikki :hoitokauden-alkuvuosi 2022 :maksimikesto-sekunteina 600}
                  {:kohde :kaikki :ylimaarainen true :maksimikesto-sekunteina 600}]]
    (is (thrown-with-msg?
          clojure.lang.ExceptionInfo
          #"Tieturvallisuuspeiton historiatäytön rajaus ei vastaa sopimusta"
          (tieturvallisuuspeitto/muodosta-historiatayton-aloitus rajaus))
      (str "Virheellinen rajaus: " rajaus))))

(deftest elinkaaren-tilat-etenevat-valvottuna
  (let [aloitettu (jatkuva-ajo/muodosta-aloitus
                    {:ajotyyppi "testi_ajo"
                     :suoritustapa :historiataytto
                     :maksimikesto-sekunteina 300
                     :rajaus {:kohde :kaikki}})
        kaynnissa (jatkuva-ajo/siirry-tilaan aloitettu :kaynnissa)]
    (is (= :kaynnissa (:tila kaynnissa)))
    (is (= :budjetti-taynna
           (:tila (jatkuva-ajo/siirry-tilaan kaynnissa :budjetti-taynna))))
    (is (= :valmis
           (:tila (jatkuva-ajo/siirry-tilaan kaynnissa :valmis))))
    (is (thrown-with-msg?
          clojure.lang.ExceptionInfo
          #"Jatkuvan ajon tilasiirtymä ei ole sallittu"
          (jatkuva-ajo/siirry-tilaan aloitettu :valmis)))))

(deftest aikabudjetti-pysayttaa-tyoyksikkojen-valissa
  (let [aika-ms (atom 0)
        kasitellyt (atom [])
        lokit (atom [])
        lukon-uusinnat (atom 0)
        vapautukset (atom 0)
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "testi_ajo"
                   :suoritustapa :historiataytto
                   :maksimikesto-sekunteina 60
                   :rajaus {:kohde :kaikki}})
        adapteri {:lukon-tunniste "testi_ajo"
                  :lukon-vanhenemisaika-sekunteina 180
                  :nyt-ms-fn #(deref aika-ms)
                  :hae-tyot
                  (fn [_db _rajaus]
                    [{:id 1} {:id 2} {:id 3} {:id 4}
                     {:id 5} {:id 6} {:id 7}])
                  :kasittele-tyo (fn [_db tyo]
                                   (swap! kasitellyt conj (:id tyo))
                                   (swap! aika-ms + 60001))}]
    (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/uudista-lukko? (fn [& _]
                                                 (swap! lukon-uusinnat inc)
                                                 true)
                  lukot-kyselyt/vapauta-lukko! (fn [& _]
                                                 (swap! vapautukset inc))
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<!
                  (fn [& _] {:id 10})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
                  (fn [_db parametrit] (swap! lokit conj parametrit))
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty false}])]
      (is (= {:tila :budjetti-taynna
              :kasitelty-maara 1
              :laskettavia-yhteensa 7
              :laskettavia-jaljella 6}
             (jatkuva-ajo/aja! :db aloitus adapteri)))
      (is (= [1] @kasitellyt))
      (is (pos? @lukon-uusinnat))
      (is (= 1 @vapautukset))
      (is (= "budjetti-taynna" (:tila (last @lokit)))))))

(deftest uusi-ajo-kasittelee-vain-edellisesta-jaljella-olevat-tyot
  (let [valmiit (atom #{})
        loki-id (atom 0)
        aika-ms (atom 0)
        seuraava-aloitus
        (fn [maksimikesto]
          (jatkuva-ajo/muodosta-aloitus
            {:ajotyyppi "siirra_toteumat_analytiikalle"
             :suoritustapa :historiataytto
             :maksimikesto-sekunteina maksimikesto
             :rajaus {:rajain 7}}))
        adapteri {:lukon-tunniste "analytiikan_toteumat_siirto"
                  :lukon-vanhenemisaika-sekunteina 180
                  :nyt-ms-fn #(deref aika-ms)
                  :hae-tyot (fn [_db _rajaus]
                              (remove #(contains? @valmiit (:id %))
                                [{:id 1} {:id 2} {:id 3}]))
                  :kasittele-tyo (fn [_db {:keys [id]}]
                                   (swap! valmiit conj id)
                                   (swap! aika-ms + 60001))}]
    (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/uudista-lukko? (fn [& _] true)
                  lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<!
                  (fn [& _] {:id (swap! loki-id inc)})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
                  (fn [& _])
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty false}])]
      (is (= 1 (:kasitelty-maara
                (jatkuva-ajo/aja! :db (seuraava-aloitus 60) adapteri))))
      (reset! aika-ms 0)
      (is (= {:tila :valmis
              :kasitelty-maara 2
              :laskettavia-yhteensa 2
              :laskettavia-jaljella 0}
             (jatkuva-ajo/aja! :db (seuraava-aloitus 86400) adapteri)))
      (is (= #{1 2 3} @valmiit)))))

(deftest virhe-tallentaa-epaonnistuneen-tyon-ja-todellisen-edistymisen
  (let [lokit (atom [])
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "testi_ajo"
                   :suoritustapa :historiataytto
                   :maksimikesto-sekunteina 60
                   :rajaus {:kohde :urakka :urakka-id 44}})
        adapteri {:lukon-tunniste "testi_ajo"
                  :lukon-vanhenemisaika-sekunteina 180
                  :mittaus? true
                  :hae-tyot (fn [_db _rajaus] [{:jarjestys 1} {:jarjestys 2}])
                  :kuvaa-tyo #(assoc % :urakka-id 44)
                  :kasittele-tyo (fn [_db {:keys [jarjestys]}]
                                   (if (= 2 jarjestys)
                                     (throw (Exception. "PostGIS-virhe"))
                                     {:tarkastuksia 3}))}]
    (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/uudista-lukko? (fn [& _] true)
                  lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<!
                  (fn [& _] {:id 10})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
                  (fn [_db parametrit] (swap! lokit conj parametrit))
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty false}])]
      (is (thrown-with-msg?
            clojure.lang.ExceptionInfo
            #"työyksikkö epäonnistui"
            (jatkuva-ajo/aja! :db aloitus adapteri)))
      (let [virheloki (last @lokit)]
        (is (= "virhe" (:tila virheloki)))
        (is (= 1 (:kasitelty_maara virheloki)))
        (is (= {:jarjestys 2 :urakka-id 44}
               (:tyoyksikko
                (cheshire/parse-string (:virhe_tiedot virheloki) true))))
        (let [mittaus (cheshire/parse-string (:mittaus virheloki) true)]
          (is (= 1 (:kasitellyt-jaksot mittaus)))
          (is (= 3 (:tarkastuksia mittaus)))
          (is (= "Historiatäytön jakso epäonnistui."
                 (get-in mittaus [:viimeisin-virhe :viesti]))))))))

(deftest peitto-kayttaa-geneerista-jatkettavaa-ajoadapteria
  (let [kutsu (atom nil)]
    (with-redefs [lukitus/aja-istuntolukolla (fn [db _ suorita] (suorita db))
                  jatkuva-ajo/aja!
                  (fn [_db aloitus adapteri]
                    (reset! kutsu {:aloitus aloitus
                                   :adapteri adapteri})
                    {:tila :valmis})]
      (is (= {:tila :valmis}
             (tieturvallisuuspeitto/aja-tieturvallisuuspeiton-historiataytto
               :db
               {:kohde :urakka
                :urakka-id 44
                :maksimikesto-sekunteina 600})))
      (is (= tieturvallisuuspeitto/+lukon-tunniste+
             (get-in @kutsu [:adapteri :lukon-tunniste])))
      (is (= :historiataytto
             (get-in @kutsu [:aloitus :suoritustapa])))
      (is (= {:kohde :urakka :urakka-id 44}
             (get-in @kutsu [:aloitus :rajaus]))))))

(deftest lukko-uusitaan-myos-pitkan-tyoyksikon-aikana
  (let [tyo-kaynnissa? (atom false)
        aloitettu (promise)
        uusittu (promise)
        jatka (promise)
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "pitka_testi_ajo"
                   :suoritustapa :historiataytto
                   :maksimikesto-sekunteina 60
                   :rajaus {}})
        adapteri {:lukon-tunniste "pitka_testi_ajo"
                  :lukon-vanhenemisaika-sekunteina 1
                  :hae-tyot (fn [& _] [{:id 1}])
                  :kasittele-tyo (fn [& _]
                                   (reset! tyo-kaynnissa? true)
                                   (deliver aloitettu true)
                                   @jatka)}]
    (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/uudista-lukko? (fn [& _]
                                                 (when @tyo-kaynnissa? (deliver uusittu true))
                                                 true)
                  lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<! (fn [& _] {:id 1})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila! (fn [& _])
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty false}])]
      (let [ajo (future (jatkuva-ajo/aja! :db aloitus adapteri))]
        (try
          (is (= true (deref aloitettu 5000 false)))
          (is (= true (deref uusittu 3000 false)))
          (finally
            (deliver jatka true)
            (deref ajo 5000 nil)))))))

(deftest yli-kolmen-tunnin-ajo-uusii-lukon-tyoyksikkojen-valilla
  (let [aika-ms (atom 0)
        lukon-uusinnat (atom 0)
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "pitka_testi_ajo"
                   :suoritustapa :historiataytto
                   :maksimikesto-sekunteina (* 4 60 60)
                   :rajaus {:kohde :kaikki}})
        adapteri {:lukon-tunniste "pitka_testi_ajo"
                  :lukon-vanhenemisaika-sekunteina
                  (* 3 60 60)
                  :nyt-ms-fn #(deref aika-ms)
                  :hae-tyot (fn [_db _rajaus]
                              [{:id 1} {:id 2}])
                  :kasittele-tyo (fn [_db _tyo]
                                   (swap! aika-ms + (* 1000 60 60 2)))}]
    (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/uudista-lukko?
                  (fn [& _]
                    (swap! lukon-uusinnat inc)
                    true)
                  lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<!
                  (fn [& _] {:id 10})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
                  (fn [& _])
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty false}])]
      (is (= :valmis (:tila (jatkuva-ajo/aja! :db aloitus adapteri))))
      (is (= 2 @lukon-uusinnat)))))

(deftest epaonnistuneesta-tyosta-jatketaan-uudella-ajolla
  (let [valmiit (atom #{})
        epäonnistu? (atom true)
        loki-id (atom 0)
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "toipuva_testi_ajo"
                   :suoritustapa :historiataytto
                   :maksimikesto-sekunteina 600
                   :rajaus {:kohde :kaikki}})
        adapteri {:lukon-tunniste "toipuva_testi_ajo"
                  :lukon-vanhenemisaika-sekunteina 180
                  :hae-tyot
                  (fn [_db _rajaus]
                    (remove #(contains? @valmiit (:id %))
                      [{:id 1} {:id 2}]))
                  :kuvaa-tyo identity
                  :kasittele-tyo
                  (fn [_db {:keys [id]}]
                    (when (and @epäonnistu? (= 2 id))
                      (throw (Exception. "Tilapäinen virhe")))
                    (swap! valmiit conj id))}]
    (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/uudista-lukko? (fn [& _] true)
                  lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<!
                  (fn [& _] {:id (swap! loki-id inc)})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
                  (fn [& _])
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty false}])]
      (is (thrown?
            clojure.lang.ExceptionInfo
            (jatkuva-ajo/aja! :db aloitus adapteri)))
      (reset! epäonnistu? false)
      (is (= :valmis
             (:tila (jatkuva-ajo/aja! :db aloitus adapteri))))
      (is (= #{1 2} @valmiit)))))

(deftest tyolistan-hakuvirhe-lokitetaan-epaonnistuneeksi
  (let [lokit (atom [])
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "testi_ajo"
                   :suoritustapa :historiataytto
                   :maksimikesto-sekunteina 60
                   :rajaus {:kohde :kaikki}})
        adapteri {:lukon-tunniste "testi_ajo"
                  :lukon-vanhenemisaika-sekunteina 180
                  :mittaus? true
                  :hae-tyot
                  (fn [_db _rajaus]
                    (throw (Exception. "Jonoa ei voitu hakea")))
                  :kasittele-tyo (fn [& _])}]
    (with-redefs
      [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
       lukot-kyselyt/uudista-lukko? (fn [& _] true)
       lukot-kyselyt/vapauta-lukko! (fn [& _] true)
       ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<!
       (fn [& _] {:id 10})
       ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
       (fn [_db parametrit] (swap! lokit conj parametrit))
       ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
       (fn [& _] [{:pysaytys_pyydetty false}])]
      (is (thrown-with-msg?
            Exception
            #"Jonoa ei voitu hakea"
            (jatkuva-ajo/aja! :db aloitus adapteri)))
      (is (= "virhe" (:tila (last @lokit))))
      (is (zero? (:kasitelty_maara (last @lokit)))))))
