(ns harja.ui.perus.design-esimerkkisivut-test
  (:require #?(:clj [clojure.edn :as edn])
            #?(:clj [clojure.java.io :as io])
            [clojure.test :refer [deftest is testing]]
            [harja.ui.perus.design-sopimus :as design-sopimus]
            [harja.ui.perus.esimerkkisivut :as esimerkkisivut]
            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.ui.perus.tokenit :as tokenit]))

(deftest validi-korjattu-dokumentti-palauttaa-saman-puun
  (let [puu [{:komponentti :pino :lapset [{:komponentti :nappi :asetukset {:teksti "Tallenna"}}]}]
        dokumentti {:formaattiversio tokenit/formaattiversio :puu puu}
        validi (pr-str dokumentti)
        virheellinen (pr-str (assoc-in dokumentti [:puu 0 :asetukset :vali] :tuntematon))
        tulokset (mapv design-sopimus/tarkista [validi virheellinen validi])]
    (is (= puu (:puu (first tulokset))))
    (is (seq (:virheet (second tulokset))))
    (is (= puu (:puu (last tulokset))))))

#?(:clj
   (deftest muutetut-esimerkkitiedostot-sisaltavat-yhden-edn-dokumentin
     (doseq [nimi ["asettelut.edn" "pilotti_valikatselmus.edn"]]
       (testing nimi
         (with-open [lukija (java.io.PushbackReader.
                              (io/reader (str "src/cljc/harja/ui/perus/esimerkkisivut/" nimi)))]
           (is (map? (edn/read lukija)))
           (is (= ::loppu (edn/read {:eof ::loppu} lukija))))))))

(deftest hyvaksytyt-valit-valittyvat-esimerkkien-design-dokumentteihin
  (doseq [[sivu ankkuri vali] [[:asettelut "asettelut-osio" :keskipieni]
                               [:pilotti-valikatselmus "pilotti-valikatselmus-palstat" :erittain-suuri]]]
    (testing (str sivu)
      (let [puu (:puu (esimerkkisivut/hae sivu))
            tulos (design-sopimus/tarkista (pr-str {:formaattiversio tokenit/formaattiversio :puu puu}))
            solmu (->> (:puu tulos)
                    (mapcat #(tree-seq (comp seq :lapset) :lapset %))
                    (filter #(= ankkuri (get-in % [:asetukset :data-cy])))
                    first)]
        (is (empty? (:virheet tulos)))
        (is (= vali (get-in solmu [:asetukset :vali])))))))

(def ^:private tunnetut-rajoitukset
  {:pilotti-paallystysilmoitus
   (set (for [i (range 3)] [:tuntematon-asetus (str "/puu/0/lapset/0/lapset/3/lapset/1/asetukset/sarakkeet/" i "/leveys")]))
   :pilotti-kustannussuunnitelma #{[:tuntematon-asetus "/puu/0/lapset/0/lapset/1/lapset/1/asetukset/sarakkeet/0/leveys"]
                                   [:tuntematon-asetus "/puu/0/lapset/0/lapset/1/lapset/1/asetukset/sarakkeet/1/leveys"]}
   :pilotti-tarjoushinnat
   (into #{[:tuntematon-asetus "/puu/0/lapset/0/lapset/2/lapset/0/lapset/0/asetukset/tila-avain"]
           [:puuttuu "/puu/0/lapset/0/lapset/3/asetukset/sarakkeet/0/otsikko"]
           [:tuntematon-arvo "/puu/0/lapset/0/lapset/3/asetukset/sarakkeet/0/tyyppi"]
           [:tuntematon-asetus "/puu/0/lapset/0/lapset/3/asetukset/suodattimet"]
           [:tuntematon-arvo "/puu/0/lapset/0/lapset/3/asetukset/tunniste"]
           [:tuntematon-asetus "/puu/0/lapset/0/lapset/3/asetukset/vetolaatikko"]}
     (for [i (concat (range 14) (range 15 19))
           kentta ["puutteellisia?" "tarjoushinnat" "urakka"]]
       [:tuntematon-arvo (str "/puu/0/lapset/0/lapset/3/asetukset/rivit/" i "/" kentta)]))})

(deftest esimerkkisivut-design-dokumentteina
  (let [tuetut (set (map :id (filter :design-sopimus rekisteri/komponentit)))]
    (doseq [{:keys [id puu]} esimerkkisivut/esimerkkisivut]
      (testing (str id)
        (let [solmut (mapcat #(tree-seq (comp seq :lapset) :lapset %) puu)
              puuttuvat (remove tuetut (map :komponentti solmut))
              tulos (design-sopimus/tarkista (pr-str {:formaattiversio tokenit/formaattiversio :puu puu}))]
          (if (seq puuttuvat)
            (is (some #(and (= :tuntematon-komponentti (:koodi %))
                         (seq (:polku %)))
                  (:virheet tulos))
              (str "Puuttuva design-tuki vaatii koneellisen perustelun: " (pr-str puuttuvat)
                "; virheet: " (pr-str (:virheet tulos))))
            (is (= (get tunnetut-rajoitukset id #{})
                   (set (map (juxt :koodi :polku) (:virheet tulos))))
              (pr-str (:virheet tulos)))))))))
