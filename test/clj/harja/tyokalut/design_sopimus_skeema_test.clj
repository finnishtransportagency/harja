(ns harja.tyokalut.design-sopimus-skeema-test
  "Skeema- ja runtime-validaattorin vastaavuus sekä skannerin pariteetti Jacksoniin.
  Vertailu on vain hyväksytty/hylätty; virheviestejä ei verrata. Runtime-validaattori on
  auktoritatiivinen, ja jokainen semanttinen lisähylkäys on listattu `semanttiset-lisahylkaykset`-
  vakiossa."
  (:require [clojure.edn :as edn]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [harja.tyokalut.design-sopimus :as generaattori]
            [harja.ui.perus.design-sopimus :as ds])
  (:import (com.fasterxml.jackson.core JsonFactory JsonParser$Feature)
           (com.fasterxml.jackson.databind ObjectMapper)
           (com.networknt.schema InputFormat JsonSchema JsonSchemaFactory SpecVersion$VersionFlag)))

(defn- skeema [polku]
  (.getSchema (JsonSchemaFactory/getInstance SpecVersion$VersionFlag/V202012) (slurp (io/file polku))))

(defn- skeema-hyvaksyy? [^JsonSchema skeema teksti]
  (try (empty? (.validate skeema ^String teksti InputFormat/JSON))
       (catch Exception _ false)))

(defn- dokumentti [puu]
  (str "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.1.0\",\"puu\":" puu "}"))

(def matriisi
  "[nimi teksti odotettu-runtime-tulos]. Skeema ja runtime sopivat kaikissa, paitsi
  `semanttiset-lisahylkaykset`-tapauksissa."
  [["A" (dokumentti "[{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":\"keski\",\"data-cy\":\"design-pino\"},\"lapset\":[{\"komponentti\":\"laatikko\",\"asetukset\":{\"sisennys\":\"pieni\",\"savy\":\"neutraali\"},\"lapset\":[]}]}]") true]
   ["B" (dokumentti "[{\"komponentti\":\"pino\",\"lapset\":[{\"komponentti\":\"laatikko\"}]}]") true]
   ["C vapaa mitta" (dokumentti "[{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":\"10rem\"}}]") false]
   ["tuntematon komponentti" (dokumentti "[{\"komponentti\":\"ufo\"}]") false]
   ["tuntematon asetus" (dokumentti "[{\"komponentti\":\"pino\",\"asetukset\":{\"luokka\":\"x\"}}]") false]
   ["savy-arvo rajauksen ulkopuolella" (dokumentti "[{\"komponentti\":\"laatikko\",\"asetukset\":{\"savy\":\"virhe\"}}]") false]
   ["vaara data-cy" (dokumentti "[{\"komponentti\":\"pino\",\"asetukset\":{\"data-cy\":\"Iso\"}}]") false]
   ["tuntematon solmukentta" (dokumentti "[{\"komponentti\":\"pino\",\"tyyli\":\"x\"}]") false]
   ["lapset ei taulukko" (dokumentti "[{\"komponentti\":\"pino\",\"lapset\":{}}]") false]
   ["asetus ei merkkijono" (dokumentti "[{\"komponentti\":\"pino\",\"asetukset\":{\"vali\":[\"x\"]}}]") false]
   ["vaara formaattiversio" "{\"formaattiversio\":\"2.0.0\",\"julkaisuversio\":\"0.1.0\",\"puu\":[]}" false]
   ["vaara julkaisuversio" "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.0.9\",\"puu\":[]}" false]
   ["puuttuva puu" "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.1.0\"}" false]
   ["ylimaarainen juurikentta" "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.1.0\",\"puu\":[],\"x\":1}" false]])

(def semanttiset-lisahylkaykset
  "Runtime hylkää, vaikka skeema hyväksyy. Tyhjä = ei tunnettuja eroja matriisissa."
  #{})

(deftest skeema-ja-runtime-sopivat
  (let [s (skeema generaattori/skeema-polku)]
    (doseq [[nimi teksti odotettu] matriisi
            :let [runtime (empty? (:virheet (ds/tarkista teksti)))
                  skeema? (skeema-hyvaksyy? s teksti)]]
      (testing nimi
        (is (= odotettu runtime) "runtime")
        (if (contains? semanttiset-lisahylkaykset nimi)
          (is (and skeema? (not runtime)) "dokumentoitu lisähylkäys")
          (is (= runtime skeema?) "skeema ja runtime samaa mieltä"))))))

(deftest katalogi-validoituu-katalogin-skeemalla
  (let [s (skeema generaattori/katalogin-skeema-polku)]
    (is (skeema-hyvaksyy? s (slurp generaattori/katalogi-polku)))
    (is (not (skeema-hyvaksyy? s "{\"formaattiversio\":\"1.0.0\"}")))
    (is (not (skeema-hyvaksyy? s (str/replace (slurp generaattori/katalogi-polku)
                                              "\"julkaisuversio\": \"0.1.0\"" "\"julkaisuversio\": \"9\""))))))

(def ^:private jackson-tehdas
  (doto (JsonFactory.) (.enable JsonParser$Feature/STRICT_DUPLICATE_DETECTION)))

(defn- jackson-hylkaa-duplikaatin? [teksti]
  (try (.readTree (ObjectMapper. ^JsonFactory jackson-tehdas) ^String teksti) false
       (catch Exception _ true)))

(defn- skanneri-loytaa-duplikaatin? [teksti]
  (let [dokumentti (str "{\"formaattiversio\":\"1.0.0\",\"julkaisuversio\":\"0.1.0\",\"puu\":[],\"x\":" teksti "}")]
    (boolean (some #(= :duplikaattiavain (:koodi %)) (:virheet (ds/tarkista dokumentti))))))

(deftest skanneri-vastaa-jacksonin-duplikaatintunnistusta
  (doseq [teksti ["{\"a\":1,\"a\":2}"
                  "{\"a\":{\"b\":1,\"b\":2}}"
                  "{\"a\":[{\"b\":1},{\"c\":1,\"c\":1}]}"
                  "{\"a\":1,\"\\u0061\":2}"
                  "{\"a\":{\"x\":1},\"b\":{\"x\":2}}"
                  "[{\"a\":1},{\"a\":2}]"
                  "{\"a\":\"a\",\"b\":\"a\"}"
                  "{\"a\":\"{\\\"a\\\":1,\\\"a\\\":2}\"}"
                  "{\"a\":[1,2,3],\"b\":[1,2,3]}"]]
    (is (= (jackson-hylkaa-duplikaatin? teksti) (skanneri-loytaa-duplikaatin? teksti)) teksti)))

(deftest lukitus-ja-tuotokset
  (testing "repositoryn julkaistu versio täsmää tuotoksiin"
    (let [julkaistut (edn/read-string (slurp generaattori/julkaistut-polku))]
      (is (= [] (vec (generaattori/lukitusvirheet julkaistut (generaattori/json-tuotokset)))))))
  (testing "luonnosversio (ei julkaistut.edn:ssä) ei lukitse"
    (is (empty? (generaattori/lukitusvirheet {} (generaattori/json-tuotokset)))))
  (testing "julkaistu versio epäonnistuu, kun sisältö muuttuu"
    (let [tuotokset (generaattori/json-tuotokset)
          julkaistut {"0.1.0" {:katalogi "vanha" :skeema (generaattori/sha256 (get tuotokset generaattori/skeema-polku))}}]
      (is (seq (generaattori/lukitusvirheet julkaistut tuotokset)))))
  (testing "generointi on toistettava tavutasolla"
    (is (= (generaattori/json-tuotokset) (generaattori/json-tuotokset)))))
