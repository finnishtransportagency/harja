(ns harja.ui.perus.esimerkkisivut
  "Sivusimulaattorin esimerkeissä on keksittyä dataa.

  Jokainen esimerkki on oma EDN-tiedosto hakemistossa `src/cljc/harja/ui/perus/esimerkkisivut/`:

    {:id :listaussivu            ; yksilöllinen avain
     :nimi \"Listaussivu\"         ; näkyy simulaattorin valinnassa
     :kuvaus \"...\"               ; mitä esimerkki näyttää
     :puu [{:komponentti ...}]}  ; simulaattorin deklaratiivinen komponenttipuu

  Tiedostot luetaan käännösaikaisella makrolla, joten ne päätyvät sekä JVM:ään (testit) että
  selaimeen (simulaattorin valinta). Tiedoston muutos ei laukaise Figwheelin uudelleenlatausta:
  tee tähän tiedostoon sisältömuutos tai käynnistä build uudelleen. JVM-testi validoi jokaisen puun
  simulaattorin säännöillä ja varmistaa renderöijien esimerkkikattavuuden
  (`lein test harja.ui.perus.esikatselu-test harja.ui.perus.esimerkkisivut-test`).

  `asettelut.edn` näyttää layout-komponenttien yhteiskäytön, ja
  `renderoijien_kattavuus.edn` kattaa myös legacy-renderöijät kuten `panel`
  sekä sävy- ja kenttäleveyssanastojen EDN-käytön."
  #?(:clj (:require [clojure.edn :as edn]
                    [clojure.java.io :as io]
                    [clojure.string :as str])
     :cljs (:require-macros [harja.ui.perus.esimerkkisivut :refer [lataa-esimerkkisivut]])))

#?(:clj
   (def ^:private hakemisto "src/cljc/harja/ui/perus/esimerkkisivut"))

#?(:clj
   (defn- lue-esimerkkisivut []
     (->> (.listFiles (io/file hakemisto))
          (filter #(str/ends-with? (.getName %) ".edn"))
          (sort-by #(.getName %))
          (mapv #(edn/read-string (slurp %))))))

#?(:clj
   (defmacro lataa-esimerkkisivut
     "Lukee esimerkkisivut käännösaikaan datana ilman koodin evaluointia.
      Loaderin version on muutettava käännösaikaisen EDN-datan uudelleenlukemiseksi."
     []
     (list 'quote (lue-esimerkkisivut))))

(def esimerkkisivut
  "Esimerkkisivut tiedostonimen mukaisessa järjestyksessä."
  (lataa-esimerkkisivut))

(defn ryhmittele
  "Ryhmittelee esimerkkisivut simulaattorin navigaatiota varten.
  Tuotantosivun `:pilottisivu`-metadata erottaa pilottisivut perusesimerkeistä."
  []
  (let [{pilottisivut true
         perusesimerkit false} (group-by (comp boolean :pilottisivu) esimerkkisivut)]
    [{:id :perusesimerkit
      :nimi "Perusesimerkit"
      :komponentit (vec perusesimerkit)}
     {:id :pilottisivut
      :nimi "Pilottisivut"
      :komponentit (vec pilottisivut)}]))

(defn hae
  "Esimerkkisivu id:llä tai nil."
  [id]
  (first (filter #(= id (:id %)) esimerkkisivut)))
