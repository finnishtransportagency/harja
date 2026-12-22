(ns harja.palvelin.tyokalut.jatkuva-ajo-test
  (:require [cheshire.core :as cheshire]
            [clojure.test :refer :all]
            [harja.palvelin.ajastetut-tehtavat.tieturvallisuuspeitto :as tieturvallisuuspeitto]
            [harja.kyselyt.ajastetut-tehtavat-kyselyt :as ajastetut-tehtavat-kyselyt]
            [harja.kyselyt.lukot :as lukot-kyselyt]
            [harja.palvelin.tyokalut.jatkuva-ajo :as jatkuva-ajo]
            [harja.palvelin.tyokalut.lukot :as lukitus]))

(defn- testimittaus [kuvaa-tyo]
  {:aloita (fn [_] {:kasitellyt-jaksot 0
                    :jaljella-olevat-jaksot nil
                    :tarkastuksia 0
                    :kesto-ms 0
                    :viimeisin-jakso nil
                    :viimeisin-virhe nil})
   :onnistui (fn [mittaus {:keys [tyoyksikko tulos kasitelty-maara yhteensa kesto-ms]}]
               (when-not (nat-int? (:tarkastuksia tulos))
                 (throw (ex-info "Mittaustulos ei vastaa tehtävän sopimusta" {})))
               (merge mittaus
                 {:kasitellyt-jaksot kasitelty-maara
                  :jaljella-olevat-jaksot (- yhteensa kasitelty-maara)
                  :tarkastuksia (+ (:tarkastuksia mittaus) (:tarkastuksia tulos))
                  :kesto-ms kesto-ms
                  :viimeisin-jakso (merge (kuvaa-tyo tyoyksikko)
                                     {:tila "valmis"
                                      :tarkastuksia (:tarkastuksia tulos)
                                      :kesto-ms kesto-ms})}))
   :virhe (fn [mittaus {:keys [tyoyksikko kesto-ms]}]
            (assoc mittaus :kesto-ms kesto-ms
              :viimeisin-virhe (merge (kuvaa-tyo tyoyksikko)
                                 {:viesti "Historiatäytön jakso epäonnistui."})))})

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

(deftest tehtavakohtainen-mittaus-ei-vaadi-tarkastuksia
  (let [lokit (atom [])
        mittaus-tapahtumat (atom [])
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "riippumaton_ajo"
                   :suoritustapa :yoajo
                   :maksimikesto-sekunteina 60
                   :rajaus {}})
        adapteri {:lukon-tunniste "riippumaton_ajo"
                  :lukon-vanhenemisaika-sekunteina 180
                  :hae-tyot (fn [_db _rajaus] [{:id 1}])
                  :kasittele-tyo (fn [_db _tyo] {:tila :valmis :oma-tulos 42})
                  :mittaus {:aloita (fn [_yhteensa] {:kasitelty 0})
                            :onnistui (fn [mittaus tapahtuma]
                                        (swap! mittaus-tapahtumat conj tapahtuma)
                                        (update mittaus :kasitelty inc))}}]
    (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/uudista-lukko? (fn [& _] true)
                  lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<! (fn [& _] {:id 10})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
                  (fn [_db parametrit] (swap! lokit conj parametrit))
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty false}])]
      (jatkuva-ajo/aja! :db aloitus adapteri)
      (is (= {:oma-tulos 42}
             (select-keys (:tulos (first @mittaus-tapahtumat)) [:oma-tulos])))
      (is (= 1 (:kasitelty (cheshire/parse-string (:mittaus (last @lokit)) true)))))))

(deftest aloitusmittaus-ja-tyhja-jono-kirjautuvat-sopimuksen-mukaan
  (let [lokit (atom [])
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "tyhja_ajo"
                   :suoritustapa :yoajo
                   :maksimikesto-sekunteina 60
                   :rajaus {}})
        validointikutsut (atom [])
        mittaus (fn [mittaus]
                  (swap! validointikutsut conj mittaus)
                  (when-not (map? mittaus)
                    (throw (ex-info "virheellinen mittaus" {}))))
        adapteri {:lukon-tunniste "tyhja_ajo"
                  :lukon-vanhenemisaika-sekunteina 180
                  :hae-tyot (fn [_db _rajaus] [])
                  :kasittele-tyo (fn [_db _tyo] nil)
                  :nyt-ms-fn (constantly 0)
                  :mittaus {:aloita (fn [_] {:kasitelty 0 :jaljella nil :kesto-ms 0})
                            :tyot-haettu (fn [m yhteensa] (assoc m :jaljella yhteensa))
                            :onnistui identity
                            :paata (fn [m {:keys [kesto-ms]}]
                                     (assoc m :kesto-ms kesto-ms))
                            :varmista-mittaus! mittaus}}]
    (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/uudista-lukko? (fn [& _] true)
                  lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<! (fn [& _] {:id 10})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
                  (fn [_db parametrit] (swap! lokit conj parametrit))
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty false}])]
      (jatkuva-ajo/aja! :db aloitus adapteri)
      (is (nil? (:jaljella (cheshire/parse-string (:mittaus (first @lokit)) true))))
      (is (= 0 (:jaljella (cheshire/parse-string (:mittaus (last @lokit)) true))))
      (is (nat-int? (:kesto-ms (cheshire/parse-string (:mittaus (last @lokit)) true))))
      (is (pos? (count @validointikutsut))))))

(deftest virheellinen-mittaus-ei-paase-json-tallennukseen
  (let [lokit (atom [])
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "virheellinen_mittaus"
                   :suoritustapa :yoajo
                   :maksimikesto-sekunteina 60
                   :rajaus {}})
        adapteri {:lukon-tunniste "virheellinen_mittaus"
                  :lukon-vanhenemisaika-sekunteina 180
                  :hae-tyot (fn [_db _rajaus] [])
                  :kasittele-tyo (fn [_db _tyo] nil)
                  :mittaus {:aloita (fn [_] {:invalid true})
                            :onnistui identity
                            :varmista-mittaus! (fn [mittaus]
                                                 (when-not (contains? mittaus :kasitelty)
                                                   (throw (ex-info "virheellinen mittaus" {}))))}}
        ajon-tilan-paivitykset (atom [])]
    (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<! (fn [& _] {:id 10})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
                  (fn [_db parametrit] (swap! ajon-tilan-paivitykset conj parametrit))
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty false}])]
      (is (thrown-with-msg? clojure.lang.ExceptionInfo
            #"virheellinen mittaus"
            (jatkuva-ajo/aja! :db aloitus adapteri)))
      (is (= 1 (count @ajon-tilan-paivitykset)))
      (is (= "virhe" (:tila (first @ajon-tilan-paivitykset))))
      (is (false? (:onnistunut (first @ajon-tilan-paivitykset))))
      (is (nil? (:mittaus (first @ajon-tilan-paivitykset)))))))

(defn- aja-testivirheellinen-mittaus [mittaus]
  (let [lokit (atom [])
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "poikkeus_ajo"
                   :suoritustapa :yoajo
                   :maksimikesto-sekunteina 60
                   :rajaus {}})
        adapteri {:lukon-tunniste "poikkeus_ajo"
                  :lukon-vanhenemisaika-sekunteina 180
                  :hae-tyot (fn [_ _] [])
                  :kasittele-tyo (fn [_ _] nil)
                  :mittaus mittaus}]
    (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<! (fn [& _] {:id 10})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
                  (fn [_ parametrit] (swap! lokit conj parametrit))
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty false}])]
      (try
        (jatkuva-ajo/aja! :db aloitus adapteri)
        (catch Exception e
          {:virhe e :lokit @lokit})))))

(deftest aloitusmittauksen-poikkeama-kirjaa-virheen-ja-sailyttaa-alkuperaisen
  (let [{:keys [virhe lokit]}
        (aja-testivirheellinen-mittaus
          {:aloita (fn [_] (throw (ex-info "alkumittaus epäonnistui" {})))
           :onnistui identity})]
    (is (= "alkumittaus epäonnistui" (.getMessage virhe)))
    (is (= 1 (count lokit)))
    (is (= "virhe" (:tila (first lokit))))
    (is (nil? (:mittaus (first lokit))))))

(deftest mittauksen-validointipoikkeama-kirjaa-virheen-ja-ei-tallenna-jsonia
  (let [{:keys [virhe lokit]}
        (aja-testivirheellinen-mittaus
          {:aloita (fn [_] {:väärä true})
           :onnistui identity
           :varmista-mittaus! (fn [_]
                                (throw (ex-info "mittauksen validointi epäonnistui" {})))})]
    (is (= "mittauksen validointi epäonnistui" (.getMessage virhe)))
    (is (= 1 (count lokit)))
    (is (= "virhe" (:tila (first lokit))))
    (is (nil? (:mittaus (first lokit))))))

(deftest virhe-callbackin-poikkeama-sailyttaa-alkuperaisen-ja-lokittaa-virheen
  (let [lokit (atom [])
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "callback_ajo"
                   :suoritustapa :yoajo
                   :maksimikesto-sekunteina 60
                   :rajaus {}})
        alkuperainen (Exception. "alkuperäinen työvirhe")
        adapteri {:lukon-tunniste "callback_ajo"
                  :lukon-vanhenemisaika-sekunteina 180
                  :hae-tyot (fn [_ _] [{:id 1}])
                  :kasittele-tyo (fn [_ _] (throw alkuperainen))
                  :mittaus {:aloita (fn [_] {})
                            :onnistui identity
                            :virhe (fn [_ _]
                                     (throw (ex-info "virhe-callback epäonnistui" {})))}}]
    (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/uudista-lukko? (fn [& _] true)
                  lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<! (fn [& _] {:id 10})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
                  (fn [_ parametrit] (swap! lokit conj parametrit))
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty false}])]
      (let [virhe (try
                    (jatkuva-ajo/aja! :db aloitus adapteri)
                    nil
                    (catch Exception e e))]
        (is (= "Jatkuvan ajon työyksikkö epäonnistui"
               (.getMessage virhe)))
        (is (= "alkuperäinen työvirhe"
               (.getMessage (.getCause virhe))))
        (is (pos? (count (.getSuppressed virhe)))))
      (is (= "virhe" (:tila (last @lokit))))
      (is (nil? (:mittaus (last @lokit)))))))

(deftest virheellinen-tarkastusmaara-ei-muunnu-nollaksi
  (let [lokit (atom [])
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "tieturvallisuuspeiton_historiataytto"
                   :suoritustapa :historiataytto
                   :maksimikesto-sekunteina 60
                   :rajaus {:kohde :urakka :urakka-id 44}})
        adapteri {:lukon-tunniste "tieturvallisuuspeiton_laskenta"
                  :lukon-vanhenemisaika-sekunteina 180
                  :mittaus (testimittaus identity)
                  :hae-tyot (fn [_db _rajaus] [{:urakka-id 44
                                                :jakso-alku "2026-01-01"
                                                :jakso-loppu "2026-01-14"}])
                  :kasittele-tyo (fn [_db _tyo]
                                   (throw (ex-info "Mittaustulos ei vastaa tehtävän sopimusta" {})))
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
                  :mittaus (testimittaus identity)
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

(deftest jatkuvan-ajon-aikabudjetti-validoidaan-aloituksessa
  (let [aloitus {:ajotyyppi "testi_ajo" :suoritustapa :historiataytto :rajaus {}}]
    (doseq [aika [60 86400]]
      (is (= aika (:maksimikesto-sekunteina
                   (jatkuva-ajo/muodosta-aloitus (assoc aloitus :maksimikesto-sekunteina aika))))))
    (doseq [aika [59 86401 nil "600"]]
      (is (thrown-with-msg? clojure.lang.ExceptionInfo
            #"Jatkuvan ajon aloitus ei vastaa sopimusta"
            (jatkuva-ajo/muodosta-aloitus (assoc aloitus :maksimikesto-sekunteina aika)))))))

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

(deftest lokirajauksen-virheellinen-paluu-hylataan-ennen-jdbc-kutsua
  (let [jdbc-kutsut (atom 0)
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "rajaus_ajo"
                   :suoritustapa :yoajo
                   :maksimikesto-sekunteina 60
                   :rajaus {:urakka-id 44}})]
    (doseq [rajaus (list {:urakka_id "44"
                          :evk_id nil
                          :hoitokauden_alkuvuosi nil}
                     [:ei-map])]
      (let [adapteri {:lukon-tunniste "rajaus_ajo"
                      :lukon-vanhenemisaika-sekunteina 180
                      :hae-tyot (fn [_ _] [])
                      :kasittele-tyo (fn [_ _] nil)
                      :muunna-lokin-rajaus (fn [_] rajaus)
                      :varmista-lokin-rajaus!
                      (fn [rajaus]
                        (when-not (and (map? rajaus)
                                    (contains? rajaus :urakka_id)
                                    (contains? rajaus :evk_id)
                                    (contains? rajaus :hoitokauden_alkuvuosi)
                                    (or (nil? (:urakka_id rajaus))
                                      (pos-int? (:urakka_id rajaus))))
                          (throw (ex-info "lokirajaus ei vastaa sopimusta" {}))))}]
        (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                      lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                      ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<!
                      (fn [& _] (swap! jdbc-kutsut inc) {:id 10})]
          (is (thrown-with-msg? clojure.lang.ExceptionInfo
                #"lokirajaus ei vastaa sopimusta"
                (jatkuva-ajo/aja! :db aloitus adapteri))))))
    (is (zero? @jdbc-kutsut))))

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

(deftest pysaytys-sailyttaa-alkuperaisen-mittauksen-keston
  (let [lokit (atom [])
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "pysaytys_mittaus"
                   :suoritustapa :yoajo
                   :maksimikesto-sekunteina 60
                   :rajaus {}})
        adapteri {:lukon-tunniste "pysaytys_mittaus"
                  :lukon-vanhenemisaika-sekunteina 180
                  :hae-tyot (fn [_ _] [{:id 1}])
                  :kasittele-tyo (fn [_ _] nil)
                  :mittaus {:aloita (fn [_] {:kesto-ms 23})
                            :onnistui (fn [m _] m)
                            :paata (fn [m _] (assoc m :kesto-ms 999))}}]
    (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<! (fn [& _] {:id 10})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
                  (fn [_ p] (swap! lokit conj p))
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty true}])]
      (is (= {:tila :pysaytetty
              :kasitelty-maara 0
              :tyoyksikoita-yhteensa 1
              :tyoyksikoita-jaljella 1}
             (jatkuva-ajo/aja! :db aloitus adapteri)))
      (is (= 23 (:kesto-ms (cheshire/parse-string (:mittaus (last @lokit)) true)))))))

(deftest aikabudjetti-sailyttaa-alkuperaisen-mittauksen-keston
  (let [lokit (atom [])
        aika (atom 0)
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "budjetti_mittaus"
                   :suoritustapa :yoajo
                   :maksimikesto-sekunteina 60
                   :rajaus {}})
        adapteri {:lukon-tunniste "budjetti_mittaus"
                  :lukon-vanhenemisaika-sekunteina 180
                  :nyt-ms-fn #(deref aika)
                  :hae-tyot (fn [_ _] [{:id 1} {:id 2}])
                  :kasittele-tyo (fn [_ _] (reset! aika 60001))
                  :mittaus {:aloita (fn [_] {:kesto-ms 31})
                            :onnistui (fn [m _] m)
                            :paata (fn [m _] (assoc m :kesto-ms 999))}}]
    (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/uudista-lukko? (fn [& _] true)
                  lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<! (fn [& _] {:id 10})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
                  (fn [_ p] (swap! lokit conj p))
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty false}])]
      (is (= :budjetti-taynna (:tila (jatkuva-ajo/aja! :db aloitus adapteri))))
      (is (= 31 (:kesto-ms (cheshire/parse-string (:mittaus (last @lokit)) true)))))))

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
              :tyoyksikoita-yhteensa 7
              :tyoyksikoita-jaljella 6}
             (jatkuva-ajo/aja! :db aloitus adapteri)))
      (is (= [1] @kasitellyt))
      (is (pos? @lukon-uusinnat))
      (is (= 1 @vapautukset))
      (is (= "budjetti-taynna" (:tila (last @lokit)))))))

(deftest tauko-pidetaan-tyoyksikoiden-valissa-mutta-ei-viimeisen-jalkeen
  (let [aika-ms (atom 0)
        odotukset (atom [])
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "testi_ajo"
                   :suoritustapa :historiataytto
                   :maksimikesto-sekunteina 3600
                   :rajaus {:kohde :kaikki}})
        adapteri {:lukon-tunniste "testi_ajo"
                  :lukon-vanhenemisaika-sekunteina 180
                  :nyt-ms-fn #(deref aika-ms)
                  :tauko-ms-fn #(* 2 %)
                  :odota-fn #(swap! odotukset conj %)
                  :hae-tyot (fn [_db _rajaus] [{:id 1} {:id 2} {:id 3}])
                  :kasittele-tyo (fn [_db _tyo] (swap! aika-ms + 500))}]
    (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/uudista-lukko? (fn [& _] true)
                  lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<!
                  (fn [& _] {:id 10})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
                  (fn [& _] nil)
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty false}])]
      (is (= :valmis (:tila (jatkuva-ajo/aja! :db aloitus adapteri))))
      (is (= [1000 1000] @odotukset)))))

(deftest virheellinen-tauko-keskeyttaa-ajon-ennen-odotusta
  (let [odotukset (atom [])
        aloitus (jatkuva-ajo/muodosta-aloitus
                  {:ajotyyppi "testi_ajo"
                   :suoritustapa :historiataytto
                   :maksimikesto-sekunteina 3600
                   :rajaus {:kohde :kaikki}})
        adapteri {:lukon-tunniste "testi_ajo"
                  :lukon-vanhenemisaika-sekunteina 180
                  :tauko-ms-fn (constantly {:ms 5})
                  :odota-fn #(swap! odotukset conj %)
                  :hae-tyot (fn [_db _rajaus] [{:id 1} {:id 2}])
                  :kasittele-tyo (fn [_db _tyo] nil)}]
    (with-redefs [lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/uudista-lukko? (fn [& _] true)
                  lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<!
                  (fn [& _] {:id 10})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
                  (fn [& _] nil)
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty false}])]
      (is (thrown-with-msg? clojure.lang.ExceptionInfo #"tauko ei vastaa sopimusta"
            (jatkuva-ajo/aja! :db aloitus adapteri)))
      (is (empty? @odotukset)))))

(deftest historiatayton-tauko-on-suhteessa-jakson-kestoon-ja-rajattu
  (is (= 0 (tieturvallisuuspeitto/historiatayton-tauko-ms 1 0)))
  (is (= 0 (tieturvallisuuspeitto/historiatayton-tauko-ms 1 -5)))
  (is (= 1500 (tieturvallisuuspeitto/historiatayton-tauko-ms 1 1500)))
  (is (= 3000 (tieturvallisuuspeitto/historiatayton-tauko-ms 2 1500)))
  (is (= 750 (tieturvallisuuspeitto/historiatayton-tauko-ms 0.5 1500)))
  (is (= 0 (tieturvallisuuspeitto/historiatayton-tauko-ms 0 1500)))
  (is (= tieturvallisuuspeitto/+historiatayton-maksimitauko-ms+
         (tieturvallisuuspeitto/historiatayton-tauko-ms 5 10000000))))

(deftest historiatayton-taukokerroin-validoidaan-rajauksessa
  (let [rajaus {:kohde :kaikki :maksimikesto-sekunteina 600}]
    (is (= 2 (get-in (tieturvallisuuspeitto/muodosta-historiatayton-aloitus
                       (assoc rajaus :taukokerroin 2))
               [:rajaus :taukokerroin])))
    (is (some? (tieturvallisuuspeitto/muodosta-historiatayton-aloitus
                 (assoc rajaus :taukokerroin 0))))
    (doseq [virheellinen [-1 6 "1" nil]]
      (is (thrown? clojure.lang.ExceptionInfo
            (tieturvallisuuspeitto/muodosta-historiatayton-aloitus
              (assoc rajaus :taukokerroin virheellinen)))))))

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
              :tyoyksikoita-yhteensa 2
              :tyoyksikoita-jaljella 0}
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
                  :mittaus (testimittaus identity)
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

(deftest oikea-historiataytto-ja-ajomoottori-kirjaavat-kaikki-mittausvaiheet
  (let [lokit (atom [])
        kasittelyt (atom 0)]
    (with-redefs [lukitus/aja-istuntolukolla (fn [db _ suorita] (suorita db))
                  lukot-kyselyt/varaa-lukko! (fn [& _] "omistaja")
                  lukot-kyselyt/uudista-lukko? (fn [& _] true)
                  lukot-kyselyt/vapauta-lukko! (fn [& _] true)
                  ajastetut-tehtavat-kyselyt/aloita-jatkuva-ajo<! (fn [& _] {:id 10})
                  ajastetut-tehtavat-kyselyt/paivita-jatkuvan-ajon-tila!
                  (fn [_ parametrit] (swap! lokit conj parametrit))
                  ajastetut-tehtavat-kyselyt/jatkuvan-ajon-pysaytys-pyydetty
                  (fn [& _] [{:pysaytys_pyydetty false}])
                  tieturvallisuuspeitto/hae-integraatiokayttajan-id (fn [_] 7)
                  tieturvallisuuspeitto/hae-laskettavat-jaksot
                  (fn [_ _ _] [{:urakka-id 44 :jakso-alku (java.util.Date.)
                                :jakso-loppu (java.util.Date.)}])
                  tieturvallisuuspeitto/kasittele-jakso!
                  (fn [_ _ _]
                    (if (= 1 (swap! kasittelyt inc))
                      {:tarkastuksia 5}
                      (throw (Exception. "historiatäytön virhe"))))]
      (is (= {:tila :valmis
              :kasitelty-maara 1
              :laskettavia-yhteensa 1
              :laskettavia-jaljella 0}
             (tieturvallisuuspeitto/aja-tieturvallisuuspeiton-historiataytto
               :db {:kohde :urakka :urakka-id 44
                    :maksimikesto-sekunteina 600})))
      (let [mittaukset (keep :mittaus @lokit)]
        (is (>= (count mittaukset) 3))
        (is (= 0 (:kasitellyt-jaksot (cheshire/parse-string (first mittaukset) true))))
        (is (= 5 (:tarkastuksia
                  (cheshire/parse-string (last mittaukset) true)))))
      (reset! lokit [])
      (reset! kasittelyt 1)
      (is (thrown? Exception
            (tieturvallisuuspeitto/aja-tieturvallisuuspeiton-historiataytto
              :db {:kohde :urakka :urakka-id 44
                   :maksimikesto-sekunteina 600})))
      (let [virhe (last @lokit)
            mittaus (cheshire/parse-string (:mittaus virhe) true)]
        (is (= "virhe" (:tila virhe)))
        (is (= 0 (:tarkastuksia mittaus)))
        (is (= "Historiatäytön jakso epäonnistui."
               (get-in mittaus [:viimeisin-virhe :viesti])))))))

(deftest peitto-kayttaa-geneerista-jatkettavaa-ajoadapteria
  (let [kutsu (atom nil)]
    (with-redefs [lukitus/aja-istuntolukolla (fn [db _ suorita] (suorita db))
                  jatkuva-ajo/aja!
                  (fn [_db aloitus adapteri]
                    (reset! kutsu {:aloitus aloitus
                                   :adapteri adapteri})
                    {:tila :valmis
                     :kasitelty-maara 2
                     :tyoyksikoita-yhteensa 3
                     :tyoyksikoita-jaljella 1})]
      (is (= {:tila :valmis
              :kasitelty-maara 2
              :laskettavia-yhteensa 3
              :laskettavia-jaljella 1}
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
                  :mittaus (testimittaus identity)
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
