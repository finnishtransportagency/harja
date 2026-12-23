(ns harja.tyokalut.design.ero-test
  (:require [cheshire.core :as json]
            [clojure.edn :as edn]
            [clojure.java.io :as io]
            [clojure.test :refer [deftest is testing]]
            [harja.tyokalut.design.ero :as cli]
            [harja.tyokalut.design.katalogi :as vienti]
            [harja.ui.perus.design-sopimus :as ds]))

(def ^:private pino-indeksi
  "Pinon paikka viedyn katalogin komponenttilistassa."
  (first (keep-indexed #(when (= :pino (get %2 :id)) %1)
           (:komponentit (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))))))

(def kelvollinen
  "{:formaattiversio \"1.0.0\" :julkaisuversio \"0.2.0\" :puu []}")

(defn- valiaikainen-tiedosto [sisalto]
  (let [polku (.toFile (java.nio.file.Files/createTempFile "design-dokumentti" ".edn"
                         (make-array java.nio.file.attribute.FileAttribute 0)))]
    (spit polku sisalto)
    polku))

(deftest tunniste-lasketaan-viedysta-sisallosta
  (let [katalogi (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        odotettu (str "sha256:" (vienti/sha256 (vienti/edn-teksti katalogi)))
        raportti (fn [tunniste]
                   (let [dokumentti (cond-> {:formaattiversio "1.0.0" :puu []}
                                      (some? tunniste) (assoc :sisaltotunniste tunniste))]
                     (-> (cli/suorita ["ero" "-"] (constantly (pr-str dokumentti)))
                       :tuloste (json/parse-string true))))]
    (is (not (contains? katalogi :sisaltotunniste)))
    (is (= odotettu (get-in (raportti odotettu) [:sisaltotunniste :nykyinen])))
    (is (= "sama" (get-in (raportti odotettu) [:sisaltotunniste :tila])))
    (is (= "poikkeaa" (get-in (raportti "eri") [:sisaltotunniste :tila])))
    (is (= "puuttuu" (get-in (raportti nil) [:sisaltotunniste :tila])))
    (is (= "virheellinen" (get-in (raportti 42) [:sisaltotunniste :tila])))))

(deftest eroraportti-toimii-ilman-vertailupohjaa
  (let [teksti "{:formaattiversio \"1.0.0\" :julkaisuversio \"vanha\" :puu [{:komponentti :pino :asetukset {:vali :poistunut}}]}"
        vastaus (cli/suorita ["ero" "-"] (constantly teksti))
        raportti (json/parse-string (:tuloste vastaus) true)]
    (is (= 1 (:koodi vastaus)))
    (is (= "puuttuu" (:vertailupohja raportti)))
    (is (= "tuntematon-arvo" (get-in raportti [:havainnot 0 :koodi])))
    (is (= "/puu/0/asetukset/vali" (get-in raportti [:havainnot 0 :polku])))))

(deftest vertailukatalogin-formaattiversion-yhteensopivuus
  (let [tuotokset (vienti/edn-tuotokset)
        alkuperainen (edn/read-string (get tuotokset vienti/katalogi-polku))
        nykyinen (assoc alkuperainen :formaattiversio "1.1.0")
        tuotokset (assoc tuotokset vienti/katalogi-polku (vienti/edn-teksti nykyinen))]
    (with-redefs [vienti/edn-tuotokset (constantly tuotokset)
                  ds/katalogi (constantly nykyinen)]
      (doseq [[versio hyvaksytty?] [["1.0.0" true] ["1.1.0" true] ["1.2.0" false]
                                    ["2.0.0" false] ["1.0" false] [nil false]]]
        (let [tiedosto (valiaikainen-tiedosto (vienti/edn-teksti (assoc alkuperainen :formaattiversio versio)))]
          (try
            (let [vastaus (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly kelvollinen))]
              (is (= hyvaksytty? (not= 2 (:koodi vastaus))) (str versio " " (:tuloste vastaus))))
            (finally (.delete tiedosto))))))))

(deftest vertailukatalogi-hyvaksyy-numeeriset-asetusarvot
  (let [vastaus (cli/suorita ["ero" "-"] (constantly kelvollinen))]
    (is (= 0 (:koodi vastaus)) (:tuloste vastaus))
    (is (= "puuttuu" (:vertailupohja (json/parse-string (:tuloste vastaus) true))))))

(deftest vertailukatalogi-hylkaa-virheelliset-numeeriset-arvolistat
  (let [katalogi (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))]
    (doseq [arvot [[1 :a] [1 1.0] [1 nil] "virhe"]]
      (let [vanha (assoc-in katalogi [:komponentit pino-indeksi :asetukset :testinumero]
                    {:tyyppi :numero :arvot arvot})
            tiedosto (valiaikainen-tiedosto (vienti/edn-teksti vanha))]
        (try
          (is (= 2 (:koodi (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly kelvollinen))))
            (pr-str arvot))
          (finally (.delete tiedosto)))))))

(deftest vertailukatalogi-hyvaksyy-skalaariset-oletukset
  (let [katalogi (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        vanha (assoc-in katalogi [:komponentit pino-indeksi :asetukset :testinumero]
                {:tyyppi :numero :oletus 0})
        tiedosto (valiaikainen-tiedosto (vienti/edn-teksti vanha))]
    (try
      (let [vastaus (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly kelvollinen))]
        (is (not= 2 (:koodi vastaus)) (:tuloste vastaus)))
      (finally (.delete tiedosto)))))

(deftest vertailukatalogi-hylkaa-virheellisen-sisaisen-vaihtoehdon-arvot
  (let [katalogi (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        vanha (assoc-in katalogi [:komponentit pino-indeksi :asetukset :vaihtoehto]
                {:tyyppi :yksi-naista
                 :vaihtoehdot [{:tyyppi :numero :arvot 17}]})
        tiedosto (valiaikainen-tiedosto (vienti/edn-teksti vanha))]
    (try
      (let [vastaus (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly kelvollinen))
            raportti (json/parse-string (:tuloste vastaus) true)]
        (is (= 2 (:koodi vastaus)) (:tuloste vastaus))
        (is (= "vaara-formaatti" (:koodi raportti)) (:tuloste vastaus)))
      (finally (.delete tiedosto)))))

(deftest vertailukatalogi-hyvaksyy-sanaston-null-oletuksen
  (let [katalogi (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        vanha (assoc-in katalogi [:sanastot :testisanasto] {:arvot [:x] :oletus nil})
        tiedosto (valiaikainen-tiedosto (vienti/edn-teksti vanha))]
    (try
      (let [vastaus (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly kelvollinen))]
        (is (not= 2 (:koodi vastaus)) (:tuloste vastaus)))
      (finally (.delete tiedosto)))))

(deftest tuotantoasetuksia-ei-vertailla
  (let [vanha (ds/katalogi)
        nykyinen (update vanha :komponentit
                   #(mapv (fn [k] (if (= :pino (:id k))
                                    (assoc-in k [:tuotantoAsetukset :testi] {:tyyppi :uusi}) k)) %))]
    (is (not-any? #(= "tuotantoasetus" (get % "tyyppi")) (cli/vertaile vanha nykyinen)))
    (is (not-any? #(= :tuotantoAsetukset (second (get % "tunnukset")))
          (cli/vertailurajoitteet vanha nykyinen)))))

(deftest puuttuva-vanha-metadata-ei-keksi-slottilisayksia
  (let [nykyinen (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        vanha (update-in nykyinen [:komponentit pino-indeksi] dissoc :slotit :designTuki)
        erot (cli/vertaile vanha nykyinen)
        rajoitteet (cli/vertailurajoitteet vanha nykyinen)]
    (is (not-any? #(and (= :pino (first (get % "tunnukset")))
                     (contains? #{"slotti" "designTuki"} (get % "tyyppi")))
          erot)
      (pr-str erot))
    (is (some #(and (= "metadata-ei-tiedossa" (get % "koodi"))
                 (= [:pino :slotit] (get % "tunnukset")))
          rajoitteet)
      (pr-str rajoitteet))))

(deftest valinnaisen-anatomian-lisays-ei-ole-rikkova
  (let [nykyinen (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        vanha (update nykyinen :komponentit
                #(mapv (fn [komponentti] (dissoc komponentti :anatomia)) %))]
    (is (some :anatomia (:komponentit nykyinen)))
    (is (not-any? #(= "rikkova" (get % "luokka")) (cli/vertaile vanha nykyinen)))))

(deftest asetuskuvauksen-lisays-ei-ole-rikkova
  (let [vanha (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        nykyinen (assoc-in vanha [:komponentit pino-indeksi :asetukset :vali :kuvaus] "Käyttöohje")
        erot (cli/vertaile vanha nykyinen)]
    (is (some #(and (= "yhteensopiva" (get % "luokka"))
                 (= [:pino :vali :kuvaus] (get % "tunnukset"))) erot))
    (is (not-any? #(= "rikkova" (get % "luokka")) erot))))

(deftest sisakkaisen-asetusarvon-poisto-nakyy-tarkalla-polulla
  (let [nykyinen (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        indeksi (first (keep-indexed #(when (= :tietolista (get %2 :id)) %1) (get nykyinen :komponentit)))
        vanha (update-in nykyinen [:komponentit indeksi :asetukset :rivit :alkio :avaimet :sisennys :arvot] conj :vanha)
        erot (cli/vertaile vanha nykyinen)]
    (is (some #(and (= "asetusarvo" (get % "tyyppi"))
                 (= "rikkova" (get % "luokka"))
                 (= [:tietolista :rivit :alkio :avaimet :sisennys :vanha] (get % "tunnukset")))
          erot)
      (pr-str erot))))

(deftest pakollisen-design-asetuksen-lisays-on-rikkova
  (let [nykyinen (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        indeksi (first (keep-indexed #(when (= :tietolista (get %2 :id)) %1) (get nykyinen :komponentit)))
        vanha (update-in nykyinen [:komponentit indeksi :asetukset] dissoc :rivit)
        erot (cli/vertaile vanha nykyinen)]
    (is (some #(and (= "asetus" (get % "tyyppi"))
                 (= "rikkova" (get % "luokka"))
                 (= [:tietolista :rivit] (get % "tunnukset")))
          erot)
      (pr-str erot))))

(deftest design-tuetun-komponentin-poisto-on-rikkova
  (let [vanha (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        nykyinen (update vanha :komponentit #(vec (remove (fn [k] (= :pino (:id k))) %)))]
    (is (some #(and (= "komponentti" (get % "tyyppi"))
                 (= [:pino] (get % "tunnukset"))
                 (= "rikkova" (get % "luokka")))
          (cli/vertaile vanha nykyinen)))))

(deftest katalogierot-ja-dokumentin-osumat
  (let [nykyinen (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        vanha (-> nykyinen
                (update-in [:komponentit pino-indeksi :asetukset :vali :arvot] conj :poistunut)
                (assoc-in [:komponentit pino-indeksi :asetukset :vali :oletus] :pieni)
                (assoc-in [:tokenit :mitta-16 :arvo] "2")
                (update-in [:komponentit pino-indeksi :asetukset] dissoc :data-cy))
        tiedosto (valiaikainen-tiedosto (vienti/edn-teksti vanha))
        teksti "{:formaattiversio \"1.0.0\" :julkaisuversio \"vanha\" :puu [{:komponentti :pino :asetukset {:vali :poistunut}}]}"
        vastaus (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly teksti))
        raportti (json/parse-string (:tuloste vastaus) true)
        erot (set (map (juxt :tyyppi :luokka) (:erot raportti)))]
    (is (= 1 (:koodi vastaus)))
    (is (contains? erot ["asetusarvo" "rikkova"]))
    (is (contains? erot ["oletus" "rikkova"]))
    (is (contains? erot ["token" "rikkova"]))
    (is (contains? erot ["asetus" "yhteensopiva"]))
    (is (= "/puu/0/asetukset/vali" (get-in raportti [:havainnot 0 :polku])))
    (is (= (:tuloste vastaus) (:tuloste (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly teksti)))))))

(deftest sanastoarvon-poisto-on-rikkova-viedyissa-katalogeissa
  (let [nykyinen (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        sanasto (first (keys (:sanastot nykyinen)))
        vanha (update-in nykyinen [:sanastot sanasto :arvot] conj :vanha-arvo)
        tiedosto (valiaikainen-tiedosto (vienti/edn-teksti vanha))]
    (try
      (let [raportti (-> (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly kelvollinen))
                       :tuloste (json/parse-string true))]
        (is (some #(and (= "sanastoarvo" (:tyyppi %)) (= "rikkova" (:luokka %))
                     (= [(name sanasto) "vanha-arvo"] (:tunnukset %))) (:erot raportti))))
      (finally (.delete tiedosto)))))

(deftest tokenimuutos-koskee-myos-kanonista-oletusta
  (let [nykyinen (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        vanha (assoc-in nykyinen [:tokenit :mitta-16 :arvo] "2")
        tiedosto (valiaikainen-tiedosto (vienti/edn-teksti vanha))
        teksti (pr-str {:formaattiversio "1.0.0" :sisaltotunniste (vienti/sisaltotunniste vanha)
                        :puu [{:komponentti :pino}]})
        raportti (-> (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly teksti)) :tuloste (json/parse-string true))]
    (is (= "poikkeaa" (get-in raportti [:sisaltotunniste :tila])))
    (is (some #(and (= "tokenimuutos" (:koodi %)) (= "/puu/0" (:polku %))) (:havainnot raportti)))))

(deftest rivin-tokenimuutos-kohdistuu-vain-arvoa-kayttavaan-riviin
  (let [nykyinen (ds/katalogi)
        vanha (assoc-in nykyinen [:tokenit :mitta-8 :arvo] "2")
        dokumentti {:puu [{:komponentti :tietolista
                           :asetukset {:rivit [{:otsikko "A" :arvo "1" :sisennys :suuri}
                                               {:otsikko "B" :arvo "2" :sisennys :pieni}]}}]}]
    (is (= ["/puu/0/asetukset/rivit/1/sisennys"]
           (mapv #(get % "polku") (cli/dokumentin-vaikutukset vanha nykyinen dokumentti))))))

(deftest generoitu-katalogi-kelpaa-vertailupohjaksi-ja-sailyttaa-puuttuvat-oletukset-rajoitteina
  (let [sisalto (get (vienti/edn-tuotokset) vienti/katalogi-polku)
        tiedosto (valiaikainen-tiedosto sisalto)
        dokumentti (pr-str (assoc (edn/read-string kelvollinen)
                             :sisaltotunniste (vienti/sisaltotunniste (edn/read-string sisalto))))]
    (try
      (let [vastaus (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly dokumentti))
            raportti (json/parse-string (:tuloste vastaus) true)]
        (is (zero? (:koodi vastaus)) (:tuloste vastaus))
        (is (= [] (:erot raportti)))
        (is (some #(= "oletus-ei-tiedossa" (:koodi %))
              (:vertailurajoitteet raportti))))
      (finally (.delete tiedosto)))))

(deftest puuttuva-tai-virheellinen-tunniste-ei-varmista-yhteytta
  (let [katalogi (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        tiedosto (valiaikainen-tiedosto (vienti/edn-teksti katalogi))]
    (try
      (doseq [tunniste [nil 42]]
        (let [dokumentti (cond-> {:formaattiversio "1.0.0" :puu []}
                           (some? tunniste) (assoc :sisaltotunniste tunniste))
              raportti (-> (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly (pr-str dokumentti)))
                         :tuloste (json/parse-string true))]
          (is (some #(= "vertailupohjan-yhteys-varmistamaton" (:koodi %)) (:vertailurajoitteet raportti)))))
      (finally (.delete tiedosto)))))

(deftest vaaran-vertailupohjan-tunniste-ei-tuota-historiavaikutuksia
  (let [nykyinen (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        vanha (assoc-in nykyinen [:tokenit :mitta-16 :arvo] "2")
        tiedosto (valiaikainen-tiedosto (vienti/edn-teksti vanha))
        teksti "{:formaattiversio \"1.0.0\" :sisaltotunniste \"eri\" :puu [{:komponentti :pino}]}"
        raportti (-> (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly teksti)) :tuloste (json/parse-string true))]
    (is (some #(= "vertailupohjan-tunniste-poikkeaa" (:koodi %)) (:vertailurajoitteet raportti)))
    (is (not-any? #(= "tokenimuutos" (:koodi %)) (:havainnot raportti)))))

(deftest muokatun-katalogin-tunnistetta-ei-pideta-todisteena
  (let [nykyinen (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        vanha (assoc-in nykyinen [:tokenit :mitta-16 :arvo] "2")
        tiedosto (valiaikainen-tiedosto (vienti/edn-teksti vanha))
        teksti (pr-str {:formaattiversio "1.0.0" :sisaltotunniste (vienti/sisaltotunniste nykyinen)
                        :puu [{:komponentti :pino}]})
        raportti (-> (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly teksti)) :tuloste (json/parse-string true))]
    (is (some #(= "vertailupohjan-tunniste-poikkeaa" (:koodi %)) (:vertailurajoitteet raportti)))
    (is (some #(= "token" (:tyyppi %)) (:erot raportti)))
    (is (not-any? #(= "tokenimuutos" (:koodi %)) (:havainnot raportti)))))

(deftest puuttuva-vanha-oletus-ei-ole-null-eika-arvattu-muutos
  (let [nykyinen (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        vanha (update-in nykyinen [:komponentit pino-indeksi :asetukset :vali] dissoc :oletus)
        tiedosto (valiaikainen-tiedosto (vienti/edn-teksti vanha))
        raportti (-> (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly kelvollinen)) :tuloste (json/parse-string true))]
    (is (seq (:vertailurajoitteet raportti)))
    (is (not-any? #(and (= "oletus" (:tyyppi %)) (= ["pino" "vali" "oletus"] (:tunnukset %))) (:erot raportti)))))

(deftest sisakkaisen-oletuksen-puuttuminen-raportoidaan-vakaalla-polulla
  (let [katalogi (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        asetus {:tyyppi :vektori
                :alkio {:tyyppi :map
                        :avaimet {:koodi {:tyyppi :merkkijono}}}}
        oletus (assoc-in asetus [:alkio :avaimet :koodi :oletus] "")]
    (doseq [[vanha-asetus nykyinen-asetus] [[asetus asetus]
                                            [asetus oletus]
                                            [oletus asetus]]]
      (let [vanha (assoc-in katalogi [:komponentit pino-indeksi :asetukset :sisakkainen] vanha-asetus)
            nykyinen (assoc-in katalogi [:komponentit pino-indeksi :asetukset :sisakkainen] nykyinen-asetus)
            rajoitteet (cli/vertailurajoitteet vanha nykyinen)]
        (is (some #(and (= "oletus-ei-tiedossa" (get % "koodi"))
                     (= [:pino :sisakkainen :alkio :avaimet :koodi] (get % "tunnukset")))
              rajoitteet)
          (pr-str rajoitteet))))))

(deftest vaihtoehdon-puuttuva-oletus-raportoidaan-vakaalla-polulla
  (let [katalogi (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        asetus {:tyyppi :yksi-naista
                :vaihtoehdot [{:tyyppi :merkkijono}]}
        oletus (assoc-in asetus [:vaihtoehdot 0 :oletus] "")
        vanha (assoc-in katalogi [:komponentit pino-indeksi :asetukset :vaihtoehto] asetus)
        nykyinen (assoc-in katalogi [:komponentit pino-indeksi :asetukset :vaihtoehto] oletus)
        rajoitteet (cli/vertailurajoitteet vanha nykyinen)]
    (is (some #(and (= "oletus-ei-tiedossa" (get % "koodi"))
                 (= [:pino :vaihtoehto :vaihtoehdot 0] (get % "tunnukset")))
          rajoitteet)
      (pr-str rajoitteet))))

(deftest vaihtoehdon-puuttuva-oletus-ei-ole-varma-rikkova-muutos
  (let [katalogi (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        asetus {:tyyppi :yksi-naista
                :vaihtoehdot [{:tyyppi :merkkijono}]}
        oletus (assoc-in asetus [:vaihtoehdot 0 :oletus] "")
        vanha (assoc-in katalogi [:komponentit pino-indeksi :asetukset :vaihtoehto] asetus)
        nykyinen (assoc-in katalogi [:komponentit pino-indeksi :asetukset :vaihtoehto] oletus)
        erot (cli/vertaile vanha nykyinen)]
    (is (not-any? #(and (= "rikkova" (get % "luokka"))
                     (= [:pino :vaihtoehto :vaihtoehdot] (get % "tunnukset")))
          erot))))

(deftest vaihtoehdon-puuttuva-oletus-cli-on-rajoite
  (let [katalogi (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        asetus {:tyyppi :yksi-naista
                :vaihtoehdot [{:tyyppi :merkkijono}]}
        oletus (assoc-in asetus [:vaihtoehdot 0 :oletus] "")
        vanha (assoc-in katalogi [:komponentit pino-indeksi :asetukset :vaihtoehto] asetus)
        nykyinen (assoc-in katalogi [:komponentit pino-indeksi :asetukset :vaihtoehto] oletus)
        tuotokset (assoc (vienti/edn-tuotokset)
                    vienti/katalogi-polku (vienti/edn-teksti nykyinen))
        tiedosto (valiaikainen-tiedosto (vienti/edn-teksti vanha))]
    (try
      (with-redefs [vienti/edn-tuotokset (constantly tuotokset)
                    ds/katalogi (constantly nykyinen)]
        (let [vastaus (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly kelvollinen))
              raportti (json/parse-string (:tuloste vastaus) true)]
          (is (= 0 (:koodi vastaus)) (:tuloste vastaus))
          (is (some #(and (= "oletus-ei-tiedossa" (:koodi %))
                       (= ["pino" "vaihtoehto" "vaihtoehdot" 0] (:tunnukset %)))
                (:vertailurajoitteet raportti))
            (:tuloste vastaus))
          (is (not-any? #(and (= "rikkova" (:luokka %))
                           (= ["pino" "vaihtoehto" "vaihtoehdot"] (:tunnukset %)))
                (:erot raportti)))))
      (finally (.delete tiedosto)))))

(deftest livi-vaihtoehdon-tyyppimuutos-sailyy-puuttuvan-oletuksen-rinnalla
  (let [katalogi (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        polku [:komponentit
               (first (keep-indexed #(when (= :livi-pudotusvalikko (get %2 :id)) %1)
                        (:komponentit katalogi)))
               :asetukset :valinnat :alkio :vaihtoehdot 1 :avaimet :arvo :vaihtoehdot 2]
        vanha (-> katalogi
                (update-in polku dissoc :oletus)
                (assoc-in (conj polku :tyyppi) :numero))
        nykyinen (assoc-in katalogi (conj polku :tyyppi) :merkkijono)
        tuotokset (assoc (vienti/edn-tuotokset)
                    vienti/katalogi-polku (vienti/edn-teksti nykyinen))
        tiedosto (valiaikainen-tiedosto (vienti/edn-teksti vanha))]
    (try
      (is (= :numero (get-in vanha (conj polku :tyyppi))))
      (is (= :merkkijono (get-in nykyinen (conj polku :tyyppi))))
      (with-redefs [vienti/edn-tuotokset (constantly tuotokset)
                    ds/katalogi (constantly nykyinen)]
        (let [vastaus (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly kelvollinen))
              raportti (json/parse-string (:tuloste vastaus) true)]
          (is (= 0 (:koodi vastaus)) (:tuloste vastaus))
          (is (some #(and (= "asetusmaaritys" (:tyyppi %))
                       (= "rikkova" (:luokka %))
                       (= ["livi-pudotusvalikko" "valinnat" "alkio" "vaihtoehdot"
                           1 "avaimet" "arvo" "vaihtoehdot" 2 "tyyppi"] (:tunnukset %))
                       (= "numero" (:vanha %))
                       (= "merkkijono" (:nykyinen %)))
                (:erot raportti))
            (:tuloste vastaus))
          (is (some #(and (= "oletus-ei-tiedossa" (:koodi %))
                       (= ["livi-pudotusvalikko" "valinnat" "alkio" "vaihtoehdot"
                           1 "avaimet" "arvo" "vaihtoehdot" 2] (:tunnukset %)))
                (:vertailurajoitteet raportti))
            (:tuloste vastaus))))
      (finally (.delete tiedosto)))))

(deftest turvaportit-pysayttavat-eropolun-sisaltohavainnot
  (doseq [[teksti koodi] [["{:formaattiversio \"9\" :puu []}" "tuntematon-formaattiversio"]
                          ["{:formaattiversio \"1.0.0\" :puu [] :puu []}" "duplikaattiavain"]
                          [(str (apply str (repeat 33 "[")) (apply str (repeat 33 "]"))) "liian-syva"]]]
    (let [vastaus (cli/suorita ["ero" "-"] (constantly teksti))
          raportti (json/parse-string (:tuloste vastaus) true)]
      (is (= 1 (:koodi vastaus)))
      (is (= koodi (get-in raportti [:havainnot 0 :koodi])))
      (is (nil? (:sisaltotunniste raportti))))))

(deftest tuntematonta-formaattia-ei-korjata-pelkalla-version-vaihdolla
  (let [teksti "{:formaattiversio \"9\" :puu []}"
        raportti (-> (cli/suorita ["ero" "-"] (constantly teksti)) :tuloste (json/parse-string true))]
    (is (re-find #"Älä.*versionumeroa" (get-in raportti [:havainnot 0 :korjaus])))))

(deftest liian-suuri-eropolun-syote-hylataan-json-raporttina
  (let [vastaus (cli/suorita ["ero" "-"] (constantly (apply str (repeat (inc (:tavut ds/rajat)) "a"))))
        raportti (json/parse-string (:tuloste vastaus) true)]
    (is (= 1 (:koodi vastaus)))
    (is (= "liian-suuri" (get-in raportti [:havainnot 0 :koodi])))))

(deftest json-pointer-koodaa-asetuksen-erikoismerkit
  (let [teksti "{:formaattiversio \"1.0.0\" :puu [{:komponentti :pino :asetukset {\"x~/y\" \"a\"}}]}"
        raportti (-> (cli/suorita ["ero" "-"] (constantly teksti)) :tuloste (json/parse-string true))]
    (is (= "/puu/0/asetukset/x~0~1y" (get-in raportti [:havainnot 0 :polku])))))

(deftest vertailukatalogin-turvaportit
  (doseq [sisalto ["{:formaattiversio \"1.0.0\" :formaattiversio \"1.0.0\"}"
                   (str (apply str (repeat 33 "[")) (apply str (repeat 33 "]")))
                   "{:formaattiversio \"9\" :komponentit [] :tokenit {} :sanastot {}}"
                   "{:formaattiversio \"1.0.0\" :komponentit [] :tokenit {} :sanastot {:x {:arvot \"virhe\" :oletus :x}}}"]]
    (let [tiedosto (valiaikainen-tiedosto sisalto)
          vastaus (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly kelvollinen))]
      (is (= 2 (:koodi vastaus)))
      (is (some? (:virhe (json/parse-string (:tuloste vastaus) true)))))))

(deftest sama-tunniste-ei-ohita-sisaltovalidointia
  (let [tunniste (vienti/sisaltotunniste (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku)))
        teksti (pr-str {:formaattiversio "1.0.0" :sisaltotunniste tunniste :puu [{:komponentti :pino :asetukset {:vali :poistunut}}]})
        vastaus (cli/suorita ["ero" "-"] (constantly teksti))
        raportti (json/parse-string (:tuloste vastaus) true)]
    (is (= 1 (:koodi vastaus)))
    (is (= "sama" (get-in raportti [:sisaltotunniste :tila])))
    (is (= "tuntematon-arvo" (get-in raportti [:havainnot 0 :koodi])))))

(deftest arvon-lisays-ja-vanhempisuhteen-muutos-luokitellaan
  (let [nykyinen (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        vanha (-> nykyinen
                (update-in [:komponentit pino-indeksi :asetukset :vali :arvot] #(vec (remove #{:suuri} %)))
                (update-in [:komponentit pino-indeksi :sallitutVanhemmat] #(vec (remove #{:laatikko} %))))
        tiedosto (valiaikainen-tiedosto (vienti/edn-teksti vanha))
        raportti (-> (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly kelvollinen)) :tuloste (json/parse-string true))
        erot (set (map (juxt :tyyppi :luokka :tunnukset) (:erot raportti)))]
    (is (contains? erot ["asetusarvo" "yhteensopiva" ["pino" "vali" "suuri"]]))
    (is (contains? erot ["vanhempi" "rikkova" ["pino" "laatikko"]]))
    (is (some #(and (= "rikkova" (get % "luokka"))
                 (= [:pino :laatikko] (get % "tunnukset")))
          (cli/vertaile nykyinen vanha)))))

(deftest poistetut-tunnukset-eivat-arvaa-korvaajia
  (let [nykyinen (edn/read-string (get (vienti/edn-tuotokset) vienti/katalogi-polku))
        vanha (-> nykyinen
                (update :komponentit conj {:id :vanha :asetukset {} :sallitutVanhemmat [:sivu]})
                (assoc-in [:komponentit pino-indeksi :asetukset :vanha-asetus] {:tyyppi :merkkijono :oletus nil}))
        tiedosto (valiaikainen-tiedosto (vienti/edn-teksti vanha))
        teksti "{:formaattiversio \"1.0.0\" :puu [{:komponentti :vanha} {:komponentti :pino :asetukset {:vanha-asetus \"a\"}}]}"
        raportti (-> (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly teksti)) :tuloste (json/parse-string true))
        erot (set (map (juxt :tyyppi :luokka :tunnukset) (:erot raportti)))
        havainnot (set (map (juxt :koodi :polku) (:havainnot raportti)))]
    (is (contains? erot ["komponentti" "rikkova" ["vanha"]]))
    (is (contains? erot ["asetus" "rikkova" ["pino" "vanha-asetus"]]))
    (is (contains? havainnot ["tuntematon-komponentti" "/puu/0/komponentti"]))
    (is (contains? havainnot ["tuntematon-asetus" "/puu/1/asetukset/vanha-asetus"]))
    (is (not-any? #(contains? % :korvaaja) (:erot raportti)))))

(deftest puuttuva-katalogitiedosto-ei-peita-nykyisia-virheita
  (let [teksti "{:formaattiversio \"1.0.0\" :puu [{:komponentti :pino :asetukset {:vali :poistunut}}]}"
        vastaus (cli/suorita ["ero" "-" "/ei/olevaa/katalogia.edn"] (constantly teksti))
        raportti (json/parse-string (:tuloste vastaus) true)]
    (is (= 1 (:koodi vastaus)))
    (is (= "puuttuu" (:vertailupohja raportti)))
    (is (= "vertailupohja-puuttuu" (get-in raportti [:vertailurajoitteet 0 :koodi])))
    (is (= "/puu/0/asetukset/vali" (get-in raportti [:havainnot 0 :polku])))))

(deftest slottimuutos-on-rakenteellinen-ero
  (let [vanha (update (ds/katalogi) :komponentit
                (fn [ks] (mapv #(if (= :pino (get % :id)) (assoc % :slotit [:a]) %) ks)))
        nykyinen (update (ds/katalogi) :komponentit
                   (fn [ks] (mapv #(if (= :pino (get % :id)) (assoc % :slotit [:b]) %) ks)))
        erot (cli/vertaile vanha nykyinen)]
    (is (some #(and (= "slotti" (get % "tyyppi")) (= "rikkova" (get % "luokka"))
                 (= [:pino :slotit :a] (get % "tunnukset"))) erot)
      "poistunut slotti on rikkova")
    (is (some #(and (= "slotti" (get % "tyyppi")) (= "yhteensopiva" (get % "luokka"))
                 (= [:pino :slotit :b] (get % "tunnukset"))) erot)
      "lisätty slotti on yhteensopiva")))

(deftest design-tuen-muutos-on-rakenteellinen-ero
  (let [vanha (ds/katalogi)
        nykyinen (update vanha :komponentit
                   (fn [ks] (mapv #(if (= :pino (get % :id)) (assoc % :designTuki false) %) ks)))
        erot (cli/vertaile vanha nykyinen)]
    (is (some #(and (= :designTuki (get-in % ["tunnukset" 1])) (= "rikkova" (get % "luokka"))) erot)
      "designTuki poistuu → rikkova")))

(deftest uuden-design-tuen-pakolliset-asetukset-eivat-riko-vanhoja-dokumentteja
  (let [vanha {:komponentit [{:id :esimerkki :designTuki false :asetukset {}}]}
        uusi {:komponentit [{:id :esimerkki :designTuki true
                             :asetukset {:teksti {:tyyppi :merkkijono :pakollinen true}}}]}]
    (is (= ["yhteensopiva"] (mapv #(get % "luokka") (cli/vertaile vanha uusi))))))
