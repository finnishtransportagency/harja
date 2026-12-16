(ns harja.tyokalut.design.edn-katalogi-test
  (:require [cheshire.core :as json]
            [clojure.edn :as edn]
            [clojure.test :refer [deftest is]]
            [harja.tyokalut.design.ero :as ero]
            [harja.tyokalut.design.generoi :as generoi]
            [harja.tyokalut.design.katalogi :as katalogi]
            [harja.ui.perus.design-sopimus :as ds]))

(deftest generoitu-katalogi-on-deterministinen-edn
  (let [polku "resources/design-sopimus/katalogi.edn"
        ensimmainen (get (generoi/tuotokset) polku)
        toinen (get (generoi/tuotokset) polku)]
    (is (string? ensimmainen))
    (is (= ensimmainen toinen))
    (when ensimmainen
      (let [katalogi (edn/read-string ensimmainen)
            luettu (ds/lue-edn ensimmainen)]
        (is (map? katalogi))
        (is (= "1.0.0" (:formaattiversio katalogi)))
        (is (every? keyword? (keys katalogi)))
        (is (= [] (:virheet luettu)))
        (is (= katalogi (:arvo luettu)))
        (is (= (ds/katalogi) (dissoc katalogi :sisaltotunniste)))))))

(deftest edn-katalogien-erot-luokitellaan-kuten-ennen
  (let [vanha {:komponentit [{:id :pino :asetukset {:vali {:tyyppi :sanasto :arvot [:pieni :vanha]}}
                              :sallitutVanhemmat [:sivu :laatikko]}]
               :tokenit {} :sanastot {}}
        uusi (-> vanha
               (assoc-in [:komponentit 0 :asetukset :vali :arvot] [:pieni :suuri])
               (assoc-in [:komponentit 0 :sallitutVanhemmat] [:sivu]))
        erot (set (map (juxt #(get % "tyyppi") #(get % "luokka") #(get % "tunnukset"))
                    (ero/vertaile vanha uusi)))]
    (is (contains? erot ["asetusarvo" "rikkova" [:pino :vali :vanha]]))
    (is (contains? erot ["asetusarvo" "yhteensopiva" [:pino :vali :suuri]]))
    (is (contains? erot ["vanhempi" "rikkova" [:pino :laatikko]]))))

(deftest ero-lukee-edn-dokumentin-ja-edn-vertailukatalogin
  (let [nykyinen {:formaattiversio "1.0.0"
                  :komponentit [{:id :pino :asetukset {:vali {:tyyppi :sanasto :sanasto :vali
                                                              :arvot [:pieni :suuri] :oletus :suuri}}
                                 :sallitutVanhemmat [:sivu]}]
                  :tokenit {:mitta {:tyyppi :mitta :arvo "16"}}
                  :sanastot {:vali {:arvot [:pieni :suuri] :oletus :suuri :sidonnat {:suuri :mitta}}}}
        vanha (assoc-in nykyinen [:tokenit :mitta :arvo] "8")
        tiedosto (.toFile (java.nio.file.Files/createTempFile "vanha-katalogi" ".edn"
                            (make-array java.nio.file.attribute.FileAttribute 0)))]
    (try
      (spit tiedosto (katalogi/edn-teksti vanha))
      (with-redefs [ds/katalogi (constantly nykyinen) ds/tarkista (constantly {:virheet []})]
        (let [vastaus (ero/suorita ["ero" "-" (.getPath tiedosto)]
                        (constantly "{:formaattiversio \"1.0.0\" :puu [{:komponentti :pino}]}"))
              raportti (json/parse-string (:tuloste vastaus) true)]
          (is (= 0 (:koodi vastaus)) (:tuloste vastaus))
          (is (some #(and (= "token" (:tyyppi %)) (= "rikkova" (:luokka %))) (:erot raportti)))
          (is (some #(and (= "tokenimuutos" (:koodi %)) (= "/puu/0" (:polku %))) (:havainnot raportti)))))
      (finally (.delete tiedosto)))))

(deftest edn-vertailukatalogin-turvaportit
  (let [nykyinen {:formaattiversio "1.0.0" :komponentit [] :sanastot {} :tokenit {}}
        tiedosto (.toFile (java.nio.file.Files/createTempFile "katalogi" ".edn"
                            (make-array java.nio.file.attribute.FileAttribute 0)))]
    (try
      (with-redefs [ds/katalogi (constantly nykyinen) ds/tarkista (constantly {:virheet []})]
        (doseq [syote ["{:formaattiversio \"1.0.0\" :formaattiversio \"1.0.0\"}"
                       "#inst \"2020-01-01\""
                       "{:formaattiversio \"1.0.0\" :komponentit [] :tokenit {} :sanastot {}} nil"
                       (str (apply str (repeat 33 "[")) (apply str (repeat 33 "]")))]]
          (spit tiedosto syote)
          (let [vastaus (ero/suorita ["ero" "-" (.getPath tiedosto)]
                          (constantly "{:formaattiversio \"1.0.0\" :puu []}"))
                raportti (json/parse-string (:tuloste vastaus) true)]
            (is (= 2 (:koodi vastaus)) syote)
            (is (= "vaara-formaatti" (:koodi raportti)) syote))))
      (finally (.delete tiedosto)))))

(deftest vanha-json-katalogi-hylataan
  (let [tiedosto (.toFile (java.nio.file.Files/createTempFile "vanha-katalogi" ".json"
                            (make-array java.nio.file.attribute.FileAttribute 0)))]
    (try
      (spit tiedosto "{\"formaattiversio\":\"1.0.0\",\"komponentit\":[],\"tokenit\":{},\"sanastot\":{}}")
      (let [vastaus (ero/suorita ["ero" "-" (.getPath tiedosto)]
                      (constantly "{:formaattiversio \"1.0.0\" :puu []}"))
            raportti (json/parse-string (:tuloste vastaus) true)]
        (is (= 2 (:koodi vastaus)))
        (is (= "vaara-formaatti" (:koodi raportti))))
      (finally (.delete tiedosto)))))
