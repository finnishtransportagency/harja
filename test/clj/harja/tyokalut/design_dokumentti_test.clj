(ns harja.tyokalut.design-dokumentti-test
  (:require [cheshire.core :as json]
            [clojure.java.io :as io]
            [clojure.test :refer [deftest is testing]]
            [harja.tyokalut.design-dokumentti :as cli]
            [harja.tyokalut.design-sopimus :as vienti]
            [harja.ui.perus.design-sopimus :as ds]))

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

(deftest katalogierot-ja-dokumentin-osumat
  (let [nykyinen (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku))
        vanha (-> nykyinen
                (update-in ["komponentit" 1 "asetukset" "vali" "arvot"] conj "poistunut")
                (assoc-in ["komponentit" 1 "asetukset" "vali" "oletus"] "pieni")
                (assoc-in ["tokenit" "mitta-16" "arvo"] "2")
                (update-in ["komponentit" 1 "asetukset"] dissoc "data-cy"))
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
        vanha (update-in nykyinen ["komponentit" 1 "asetukset" "vali"] dissoc "oletus")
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
                (update-in ["komponentit" 1 "asetukset" "vali" "arvot"] #(vec (remove #{"suuri"} %)))
                (update-in ["komponentit" 1 "sallitutVanhemmat"] #(vec (remove #{"laatikko"} %))))
        tiedosto (valiaikainen-tiedosto (vienti/json-teksti vanha))
        raportti (-> (cli/suorita ["ero" "-" (.getPath tiedosto)] (constantly kelvollinen)) :tuloste (json/parse-string true))
        erot (set (map (juxt :tyyppi :luokka :tunnukset) (:erot raportti)))]
    (is (contains? erot ["asetusarvo" "yhteensopiva" ["pino" "vali" "suuri"]]))
    (is (contains? erot ["vanhempi" "rikkova" ["pino" "laatikko"]]))))

(deftest poistetut-tunnukset-eivat-arvaa-korvaajia
  (let [nykyinen (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku))
        vanha (-> nykyinen
                (update "komponentit" conj {"id" "vanha" "asetukset" {} "sallitutVanhemmat" ["sivu"]})
                (assoc-in ["komponentit" 1 "asetukset" "vanha-asetus"] {"tyyppi" "merkkijono" "oletus" nil}))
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

(deftest validointi-kutsuu-samaa-validaattoria
  (let [polku (valiaikainen-tiedosto kelvollinen)
        vastaus (cli/suorita [(.getPath polku)] (constantly nil))]
    (is (= 0 (:koodi vastaus)))
    (is (= (:virheet (ds/tarkista kelvollinen)) (:virheet vastaus)))))

(deftest virheet-tulostuvat-vakaassa-muodossa
  (let [teksti (str "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.2.0\",\"puu\":[{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":\"10rem\"}}]}")
        polku (valiaikainen-tiedosto teksti)
        vastaus (cli/suorita [(.getPath polku)] (constantly nil))]
    (is (= 1 (:koodi vastaus)))
    (is (= (mapv (juxt :koodi :polku) (:virheet vastaus))
           (mapv (juxt :koodi :polku) (:virheet (ds/tarkista teksti)))))
    (is (re-find #"vapaa-mitta /puu/0/asetukset/vali" (:tuloste vastaus)))
    (is (re-find #"Korjaus:" (:tuloste vastaus)))))

(deftest validaattorin-virhekoodit-sailyvat-cli:ssa
  (doseq [teksti ["{\"formaattiversio\":\"9.0.0\",\"puu\":[]}"
                  "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.2.0\",\"puu\":[{\"komponentti\":\"pino\",\"komponentti\":\"pino\"}]}"]]
    (let [vastaus (cli/suorita ["-"] (constantly teksti))]
      (is (= 1 (:koodi vastaus)))
      (is (= (mapv (juxt :koodi :polku) (:virheet (ds/tarkista teksti)))
             (mapv (juxt :koodi :polku) (:virheet vastaus)))))))

(deftest kaytto-ja-tiedostovirheet-erotellaan
  (let [puuttuva (cli/suorita ["/ei/olevaa/design.json"] (constantly nil))
        tyhja (cli/suorita ["-"] (constantly ""))
        liikaa (cli/suorita ["a" "b"] (constantly nil))]
    (is (= 2 (:koodi puuttuva)))
    (is (= 1 (:koodi tyhja)))
    (is (= 2 (:koodi liikaa)))))

(deftest syote-ei-kirjoita-tiedostoja
  (let [polku (valiaikainen-tiedosto kelvollinen)
        ennen (.lastModified polku)]
    (cli/suorita [(.getPath polku)] (constantly nil))
    (is (= ennen (.lastModified polku)))))

(deftest liian-suuri-tiedosto-hylataan-ennen-validaattoria
  (let [teksti (apply str (repeat (inc (:tavut ds/rajat)) "a"))
        polku (valiaikainen-tiedosto teksti)
        vastaus (cli/suorita [(.getPath polku)] (constantly nil))]
    (is (= 1 (:koodi vastaus)))
    (is (= :liian-suuri (:koodi (first (:virheet vastaus)))))))
