(ns harja.tyokalut.design.ero-test
  (:require [cheshire.core :as json]
            [clojure.java.io :as io]
            [clojure.test :refer [deftest is testing]]
            [harja.tyokalut.design.ero :as cli]
            [harja.tyokalut.design.katalogi :as vienti]
            [harja.ui.perus.design-sopimus :as ds]))

(def ^:private pino-indeksi
  "Pinon paikka katalogin komponenttilistassa (katalogi sisältää koko rekisterin)."
  (first (keep-indexed #(when (= "pino" (get %2 "id")) %1) (get (ds/katalogi) "komponentit"))))

(def kelvollinen
  "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.2.0\",\"puu\":[]}")

(defn- valiaikainen-tiedosto [sisalto]
  (let [polku (.toFile (java.nio.file.Files/createTempFile "design-dokumentti" ".json"
                         (make-array java.nio.file.attribute.FileAttribute 0)))]
    (spit polku sisalto)
    polku))

(defn- tunnisteella [katalogi]
  (let [sisalto (dissoc katalogi "sisaltotunniste")]
    (assoc sisalto "sisaltotunniste" (str "sha256:" (vienti/sha256 (vienti/json-teksti sisalto))))))

(deftest eroraportti-toimii-ilman-vertailupohjaa
  (let [teksti "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"vanha\",\"puu\":[{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":\"poistunut\"}}]}"
        vastaus (cli/suorita ["ero" "-"] (constantly teksti))
        raportti (json/parse-string (:tuloste vastaus) true)]
    (is (= 1 (:koodi vastaus)))
    (is (= "puuttuu" (:vertailupohja raportti)))
    (is (= "tuntematon-arvo" (get-in raportti [:havainnot 0 :koodi])))
    (is (= "/puu/0/asetukset/vali" (get-in raportti [:havainnot 0 :polku])))))

(deftest vertailukatalogi-hyvaksyy-skalaariset-oletukset
  (let [katalogi (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku))
        vanha (assoc-in katalogi ["komponentit" pino-indeksi "asetukset" "testinumero"]
                {"tyyppi" "numero" "oletus" 0})
        tiedosto (valiaikainen-tiedosto (vienti/json-teksti vanha))]
    (try
      (let [vastaus (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly kelvollinen))]
        (is (not= 2 (:koodi vastaus)) (:tuloste vastaus)))
      (finally (.delete tiedosto)))))

(deftest vertailukatalogi-hyvaksyy-sanaston-null-oletuksen
  (let [katalogi (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku))
        vanha (assoc-in katalogi ["sanastot" "testisanasto"] {"arvot" ["x"] "oletus" nil})
        tiedosto (valiaikainen-tiedosto (vienti/json-teksti vanha))]
    (try
      (let [vastaus (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly kelvollinen))]
        (is (not= 2 (:koodi vastaus)) (:tuloste vastaus)))
      (finally (.delete tiedosto)))))

(deftest tuotantoasetuksen-sisakkainen-muutos-nakyy-eroraportissa
  (let [nykyinen (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku))
        vanha (assoc-in nykyinen ["komponentit" pino-indeksi "tuotantoAsetukset" "vali" "tyyppi"] "vanha-tyyppi")
        tiedosto (valiaikainen-tiedosto (vienti/json-teksti vanha))]
    (try
      (let [vastaus (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly kelvollinen))
            raportti (json/parse-string (:tuloste vastaus) true)]
        (is (some #(and (= "tuotantoasetus" (:tyyppi %))
                     (= ["pino" "vali" "tyyppi"] (:tunnukset %))
                     (= "vanha-tyyppi" (:vanha %)))
              (:erot raportti))
          (pr-str (:erot raportti))))
      (finally (.delete tiedosto)))))

(deftest puuttuva-vanha-metadata-ei-keksi-slottilisayksia
  (let [nykyinen (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku))
        vanha (update-in nykyinen ["komponentit" pino-indeksi] dissoc "slotit" "designTuki")
        erot (cli/vertaile vanha nykyinen)
        rajoitteet (cli/vertailurajoitteet vanha nykyinen)]
    (is (not-any? #(and (= "pino" (first (get % "tunnukset")))
                     (contains? #{"slotti" "designTuki"} (get % "tyyppi")))
          erot)
      (pr-str erot))
    (is (some #(and (= "metadata-ei-tiedossa" (get % "koodi"))
                 (= ["pino" "slotit"] (get % "tunnukset")))
          rajoitteet)
      (pr-str rajoitteet))))

(deftest sisakkaisen-asetusarvon-poisto-nakyy-tarkalla-polulla
  (let [nykyinen (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku))
        indeksi (first (keep-indexed #(when (= "tietolista" (get %2 "id")) %1) (get nykyinen "komponentit")))
        vanha (update-in nykyinen ["komponentit" indeksi "asetukset" "rivit" "alkio" "avaimet" "sisennys" "arvot"] conj "vanha")
        erot (cli/vertaile vanha nykyinen)]
    (is (some #(and (= "asetusarvo" (get % "tyyppi"))
                 (= "rikkova" (get % "luokka"))
                 (= ["tietolista" "rivit" "alkio" "avaimet" "sisennys" "vanha"] (get % "tunnukset")))
          erot)
      (pr-str erot))))

(deftest pakollisen-design-asetuksen-lisays-on-rikkova
  (let [nykyinen (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku))
        indeksi (first (keep-indexed #(when (= "tietolista" (get %2 "id")) %1) (get nykyinen "komponentit")))
        vanha (update-in nykyinen ["komponentit" indeksi "asetukset"] dissoc "rivit")
        erot (cli/vertaile vanha nykyinen)]
    (is (some #(and (= "asetus" (get % "tyyppi"))
                 (= "rikkova" (get % "luokka"))
                 (= ["tietolista" "rivit"] (get % "tunnukset")))
          erot)
      (pr-str erot))))

(deftest valinnaisen-tuotantoasetuksen-lisays-on-yhteensopiva
  (let [nykyinen (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku))
        vanha (update-in nykyinen ["komponentit" pino-indeksi "tuotantoAsetukset"] dissoc "data-cy")
        erot (cli/vertaile vanha nykyinen)]
    (is (some #(and (= "tuotantoasetus" (get % "tyyppi"))
                 (= ["pino" "data-cy"] (get % "tunnukset"))
                 (= "yhteensopiva" (get % "luokka")))
          erot)
      (pr-str erot))))

(deftest katalogierot-ja-dokumentin-osumat
  (let [nykyinen (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku))
        vanha (-> nykyinen
                (update-in ["komponentit" pino-indeksi "asetukset" "vali" "arvot"] conj "poistunut")
                (assoc-in ["komponentit" pino-indeksi "asetukset" "vali" "oletus"] "pieni")
                (assoc-in ["tokenit" "mitta-16" "arvo"] "2")
                (update-in ["komponentit" pino-indeksi "asetukset"] dissoc "data-cy"))
        tiedosto (valiaikainen-tiedosto (vienti/json-teksti vanha))
        teksti "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"vanha\",\"puu\":[{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":\"poistunut\"}}]}"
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

(deftest tokenimuutos-koskee-myos-kanonista-oletusta
  (let [nykyinen (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku))
        vanha (tunnisteella (assoc-in nykyinen ["tokenit" "mitta-16" "arvo"] "2"))
        tiedosto (valiaikainen-tiedosto (vienti/json-teksti vanha))
        teksti (json/generate-string {"formaattiversio" "1.0.0" "sisaltotunniste" (get vanha "sisaltotunniste")
                                      "puu" [{"komponentti" "pino"}]})
        raportti (-> (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly teksti)) :tuloste (json/parse-string true))]
    (is (= "poikkeaa" (get-in raportti [:sisaltotunniste :tila])))
    (is (some #(and (= "tokenimuutos" (:koodi %)) (= "/puu/0" (:polku %))) (:havainnot raportti)))))

(deftest rivin-tokenimuutos-kohdistuu-vain-arvoa-kayttavaan-riviin
  (let [nykyinen (ds/katalogi)
        vanha (assoc-in nykyinen ["tokenit" "mitta-8" "arvo"] "2")
        dokumentti {"puu" [{"komponentti" "tietolista"
                            "asetukset" {"rivit" [{"otsikko" "A" "arvo" "1" "sisennys" "suuri"}
                                                  {"otsikko" "B" "arvo" "2" "sisennys" "pieni"}]}}]}]
    (is (= ["/puu/0/asetukset/rivit/1/sisennys"]
           (mapv #(get % "polku") (cli/dokumentin-vaikutukset vanha nykyinen dokumentti))))))

(deftest generoitu-katalogi-kelpaa-vertailupohjaksi-ilman-rajoitteita
  (let [sisalto (get (vienti/json-tuotokset) vienti/katalogi-polku)
        tiedosto (valiaikainen-tiedosto sisalto)
        dokumentti (json/generate-string (assoc (json/parse-string kelvollinen)
                                           "sisaltotunniste" (get (json/parse-string sisalto) "sisaltotunniste")))]
    (try
      (let [vastaus (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly dokumentti))
            raportti (json/parse-string (:tuloste vastaus) true)]
        (is (zero? (:koodi vastaus)) (:tuloste vastaus))
        (is (= [] (:erot raportti)))
        (is (= [] (:vertailurajoitteet raportti))))
      (finally (.delete tiedosto)))))

(deftest vaaran-vertailupohjan-tunniste-ei-tuota-historiavaikutuksia
  (let [nykyinen (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku))
        vanha (assoc-in nykyinen ["tokenit" "mitta-16" "arvo"] "2")
        tiedosto (valiaikainen-tiedosto (vienti/json-teksti vanha))
        teksti "{\"formaattiversio\":\"1.0.0\",\"sisaltotunniste\":\"eri\",\"puu\":[{\"komponentti\":\"pino\"}]}"
        raportti (-> (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly teksti)) :tuloste (json/parse-string true))]
    (is (some #(= "vertailupohjan-tunniste-poikkeaa" (:koodi %)) (:vertailurajoitteet raportti)))
    (is (not-any? #(= "tokenimuutos" (:koodi %)) (:havainnot raportti)))))

(deftest muokatun-katalogin-tunnistetta-ei-pideta-todisteena
  (let [nykyinen (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku))
        vanha (assoc-in nykyinen ["tokenit" "mitta-16" "arvo"] "2")
        tiedosto (valiaikainen-tiedosto (vienti/json-teksti vanha))
        teksti (json/generate-string {"formaattiversio" "1.0.0" "sisaltotunniste" (get vanha "sisaltotunniste")
                                      "puu" [{"komponentti" "pino"}]})
        raportti (-> (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly teksti)) :tuloste (json/parse-string true))]
    (is (some #(= "vertailupohjan-sisalto-poikkeaa" (:koodi %)) (:vertailurajoitteet raportti)))
    (is (some #(= "token" (:tyyppi %)) (:erot raportti)))
    (is (not-any? #(= "tokenimuutos" (:koodi %)) (:havainnot raportti)))))

(deftest puuttuva-vanha-oletus-ei-ole-null-eika-arvattu-muutos
  (let [nykyinen (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku))
        vanha (update-in nykyinen ["komponentit" pino-indeksi "asetukset" "vali"] dissoc "oletus")
        tiedosto (valiaikainen-tiedosto (vienti/json-teksti vanha))
        raportti (-> (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly kelvollinen)) :tuloste (json/parse-string true))]
    (is (seq (:vertailurajoitteet raportti)))
    (is (not-any? #(and (= "oletus" (:tyyppi %)) (= ["pino" "vali" "oletus"] (:tunnukset %))) (:erot raportti)))))

(deftest turvaportit-pysayttavat-eropolun-sisaltohavainnot
  (doseq [[teksti koodi] [["{\"formaattiversio\":\"9\",\"puu\":[]}" "tuntematon-formaattiversio"]
                          ["{\"formaattiversio\":\"1.0.0\",\"puu\":[],\"puu\":[]}" "duplikaattiavain"]
                          [(str (apply str (repeat 33 "[")) (apply str (repeat 33 "]"))) "liian-syva"]]]
    (let [vastaus (cli/suorita ["ero" "-"] (constantly teksti))
          raportti (json/parse-string (:tuloste vastaus) true)]
      (is (= 1 (:koodi vastaus)))
      (is (= koodi (get-in raportti [:havainnot 0 :koodi])))
      (is (nil? (:sisaltotunniste raportti))))))

(deftest tuntematonta-formaattia-ei-korjata-pelkalla-version-vaihdolla
  (let [teksti "{\"formaattiversio\":\"9\",\"puu\":[]}"
        raportti (-> (cli/suorita ["ero" "-"] (constantly teksti)) :tuloste (json/parse-string true))]
    (is (re-find #"Älä.*versionumeroa" (get-in raportti [:havainnot 0 :korjaus])))))

(deftest liian-suuri-eropolun-syote-hylataan-json-raporttina
  (let [vastaus (cli/suorita ["ero" "-"] (constantly (apply str (repeat (inc (:tavut ds/rajat)) "a"))))
        raportti (json/parse-string (:tuloste vastaus) true)]
    (is (= 1 (:koodi vastaus)))
    (is (= "liian-suuri" (get-in raportti [:havainnot 0 :koodi])))))

(deftest json-pointer-koodaa-asetuksen-erikoismerkit
  (let [teksti "{\"formaattiversio\":\"1.0.0\",\"puu\":[{\"komponentti\":\"pino\",\"asetukset\":{\"x~/y\":\"a\"}}]}"
        raportti (-> (cli/suorita ["ero" "-"] (constantly teksti)) :tuloste (json/parse-string true))]
    (is (= "/puu/0/asetukset/x~0~1y" (get-in raportti [:havainnot 0 :polku])))))

(deftest vertailukatalogin-turvaportit
  (doseq [sisalto ["{\"formaattiversio\":\"1.0.0\",\"formaattiversio\":\"1.0.0\"}"
                   (str (apply str (repeat 33 "[")) (apply str (repeat 33 "]")))
                   "{\"formaattiversio\":\"9\",\"komponentit\":[],\"tokenit\":{},\"sanastot\":{}}"
                   "{\"formaattiversio\":\"1.0.0\",\"komponentit\":[],\"tokenit\":{},\"sanastot\":{\"x\":{\"arvot\":\"virhe\",\"oletus\":\"x\"}}}"]]
    (let [tiedosto (valiaikainen-tiedosto sisalto)
          vastaus (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly kelvollinen))]
      (is (= 2 (:koodi vastaus)))
      (is (some? (:virhe (json/parse-string (:tuloste vastaus) true)))))))

(deftest sama-tunniste-ei-ohita-sisaltovalidointia
  (let [tunniste (get (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku)) "sisaltotunniste")
        teksti (str "{\"formaattiversio\":\"1.0.0\",\"sisaltotunniste\":\"" tunniste "\",\"puu\":[{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":\"poistunut\"}}]}")
        vastaus (cli/suorita ["ero" "-"] (constantly teksti))
        raportti (json/parse-string (:tuloste vastaus) true)]
    (is (= 1 (:koodi vastaus)))
    (is (= "sama" (get-in raportti [:sisaltotunniste :tila])))
    (is (= "tuntematon-arvo" (get-in raportti [:havainnot 0 :koodi])))))

(deftest arvon-lisays-ja-vanhempisuhteen-muutos-luokitellaan
  (let [nykyinen (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku))
        vanha (-> nykyinen
                (update-in ["komponentit" pino-indeksi "asetukset" "vali" "arvot"] #(vec (remove #{"suuri"} %)))
                (update-in ["komponentit" pino-indeksi "sallitutVanhemmat"] #(vec (remove #{"laatikko"} %))))
        tiedosto (valiaikainen-tiedosto (vienti/json-teksti vanha))
        raportti (-> (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly kelvollinen)) :tuloste (json/parse-string true))
        erot (set (map (juxt :tyyppi :luokka :tunnukset) (:erot raportti)))]
    (is (contains? erot ["asetusarvo" "yhteensopiva" ["pino" "vali" "suuri"]]))
    (is (contains? erot ["vanhempi" "yhteensopiva" ["pino" "laatikko"]]))
    (is (some #(and (= "rikkova" (get % "luokka"))
                    (= ["pino" "laatikko"] (get % "tunnukset")))
              (cli/vertaile nykyinen vanha)))))

(deftest poistetut-tunnukset-eivat-arvaa-korvaajia
  (let [nykyinen (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku))
        vanha (-> nykyinen
                (update "komponentit" conj {"id" "vanha" "asetukset" {} "sallitutVanhemmat" ["sivu"]})
                (assoc-in ["komponentit" pino-indeksi "asetukset" "vanha-asetus"] {"tyyppi" "merkkijono" "oletus" nil}))
        tiedosto (valiaikainen-tiedosto (vienti/json-teksti vanha))
        teksti "{\"formaattiversio\":\"1.0.0\",\"puu\":[{\"komponentti\":\"vanha\"},{\"komponentti\":\"pino\",\"asetukset\":{\"vanha-asetus\":\"a\"}}]}"
        raportti (-> (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly teksti)) :tuloste (json/parse-string true))
        erot (set (map (juxt :tyyppi :luokka :tunnukset) (:erot raportti)))
        havainnot (set (map (juxt :koodi :polku) (:havainnot raportti)))]
    (is (contains? erot ["komponentti" "rikkova" ["vanha"]]))
    (is (contains? erot ["asetus" "rikkova" ["pino" "vanha-asetus"]]))
    (is (contains? havainnot ["tuntematon-komponentti" "/puu/0/komponentti"]))
    (is (contains? havainnot ["tuntematon-asetus" "/puu/1/asetukset/vanha-asetus"]))
    (is (not-any? #(contains? % :korvaaja) (:erot raportti)))))

(deftest puuttuva-katalogitiedosto-ei-peita-nykyisia-virheita
  (let [teksti "{\"formaattiversio\":\"1.0.0\",\"puu\":[{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":\"poistunut\"}}]}"
        vastaus (cli/suorita ["ero" "-" "/ei/olevaa/katalogia.json"] (constantly teksti))
        raportti (json/parse-string (:tuloste vastaus) true)]
    (is (= 1 (:koodi vastaus)))
    (is (= "puuttuu" (:vertailupohja raportti)))
    (is (= "vertailupohja-puuttuu" (get-in raportti [:vertailurajoitteet 0 :koodi])))
    (is (= "/puu/0/asetukset/vali" (get-in raportti [:havainnot 0 :polku])))))

(deftest slottimuutos-on-rakenteellinen-ero
  (let [vanha (update (ds/katalogi) "komponentit"
                (fn [ks] (mapv #(if (= "pino" (get % "id")) (assoc % "slotit" ["a"]) %) ks)))
        nykyinen (update (ds/katalogi) "komponentit"
                   (fn [ks] (mapv #(if (= "pino" (get % "id")) (assoc % "slotit" ["b"]) %) ks)))
        erot (cli/vertaile vanha nykyinen)]
    (is (some #(and (= "slotti" (get % "tyyppi")) (= "rikkova" (get % "luokka"))
                 (= ["pino" "slotit" "a"] (get % "tunnukset"))) erot)
      "poistunut slotti on rikkova")
    (is (some #(and (= "slotti" (get % "tyyppi")) (= "yhteensopiva" (get % "luokka"))
                 (= ["pino" "slotit" "b"] (get % "tunnukset"))) erot)
      "lisätty slotti on yhteensopiva")))

(deftest design-tuen-muutos-on-rakenteellinen-ero
  (let [vanha (ds/katalogi)
        nykyinen (update vanha "komponentit"
                   (fn [ks] (mapv #(if (= "pino" (get % "id")) (assoc % "designTuki" false) %) ks)))
        erot (cli/vertaile vanha nykyinen)]
    (is (some #(and (= "designTuki" (get-in % ["tunnukset" 1])) (= "rikkova" (get % "luokka"))) erot)
      "designTuki poistuu → rikkova")))

(deftest uuden-design-tuen-pakolliset-asetukset-eivat-riko-vanhoja-dokumentteja
  (let [vanha {"komponentit" [{"id" "esimerkki" "designTuki" false "asetukset" {}}]}
        uusi {"komponentit" [{"id" "esimerkki" "designTuki" true
                              "asetukset" {"teksti" {"tyyppi" "merkkijono" "pakollinen" true}}}]}]
    (is (= ["yhteensopiva"] (mapv #(get % "luokka") (cli/vertaile vanha uusi))))))
