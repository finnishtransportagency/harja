(ns harja.ui.perus.design-esimerkkisivut-test
  (:require [clojure.test :refer [deftest is testing]]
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

(def ^:private tunnetut-rajoitukset
  {:asettelut #{[:tuntematon-asetus "/puu/0/lapset/0/lapset/1/asetukset/palstoja"]}
   :lomake-perus #{[:tuntematon-asetus "/puu/0/asetukset/otsikko"]}
   :pilotti-tilannekuva #{[:tuntematon-asetus "/puu/1/lapset/0/lapset/0/asetukset/palstoja"]}
   :pilotti-paallystysilmoitus
   (into #{[:tuntematon-asetus "/puu/0/lapset/0/lapset/2/asetukset/palstoja"]
           [:tuntematon-asetus "/puu/0/lapset/0/lapset/3/lapset/0/asetukset/sarakkeet/7/solu"]
           [:tuntematon-asetus "/puu/0/lapset/0/lapset/3/lapset/0/asetukset/sivuta"]
           [:tuntematon-asetus "/puu/0/lapset/0/lapset/3/lapset/0/asetukset/tunniste"]}
     (concat (for [i (range 4) kentta ["aet" "aosa" "let-val" "losa" "tie"]]
               [:vaara-tyyppi (str "/puu/0/lapset/0/lapset/3/lapset/0/asetukset/rivit/" i "/" kentta)])
       (for [i (range 3)] [:tuntematon-asetus (str "/puu/0/lapset/0/lapset/3/lapset/1/asetukset/sarakkeet/" i "/leveys")])))
   :pilotti-tyomaapaivakirja
   (into #{[:tuntematon-asetus "/puu/0/lapset/0/lapset/1/lapset/0/asetukset/sarakkeet/1/solu"]
           [:tuntematon-asetus "/puu/0/lapset/0/lapset/1/lapset/0/asetukset/sarakkeet/4/solu"]
           [:tuntematon-asetus "/puu/0/lapset/0/lapset/1/lapset/0/asetukset/sivuta"]
           [:tuntematon-asetus "/puu/0/lapset/0/lapset/1/lapset/0/asetukset/tunniste"]}
     (for [i (range 6)] [:vaara-tyyppi (str "/puu/0/lapset/0/lapset/1/lapset/0/asetukset/rivit/" i "/havaintoja")]))
   :pilotti-urakoiden-tilanne
   #{[:vaara-tyyppi "/puu/0/lapset/0/lapset/2/asetukset/rivit/3/id"]
     [:tuntematon-arvo "/puu/0/lapset/0/lapset/2/asetukset/rivit/3/rivityyppi"]
     [:tuntematon-asetus "/puu/0/lapset/0/lapset/2/asetukset/sarakkeet/0/solu"]
     [:tuntematon-asetus "/puu/0/lapset/0/lapset/2/asetukset/sarakkeet/2/solu"]
     [:tuntematon-asetus "/puu/0/lapset/0/lapset/2/asetukset/sivuta"]
     [:tuntematon-asetus "/puu/0/lapset/0/lapset/2/asetukset/tunniste"]}
   :pilotti-valikatselmus
   #{[:tuntematon-asetus "/puu/0/lapset/0/asetukset/jako"]
     [:tuntematon-asetus "/puu/0/lapset/0/lapset/0/lapset/0/asetukset/jako"]
     [:tuntematon-asetus "/puu/0/lapset/0/lapset/1/lapset/0/asetukset/jako"]
     [:tuntematon-asetus "/puu/0/lapset/0/lapset/0/lapset/2/lapset/0/lapset/1/lapset/0/asetukset/ikoni"]
     [:tuntematon-asetus "/puu/0/lapset/0/lapset/0/lapset/2/lapset/0/lapset/3/lapset/0/asetukset/ikoni"]
     [:tuntematon-asetus "/puu/0/lapset/0/lapset/0/lapset/2/lapset/1/lapset/2/lapset/0/asetukset/ikoni"]
     [:tuntematon-asetus "/puu/0/lapset/0/lapset/0/lapset/2/lapset/2/lapset/4/lapset/0/asetukset/ikoni"]
     [:tuntematon-asetus "/puu/0/lapset/0/lapset/0/lapset/2/lapset/5/lapset/2/lapset/0/asetukset/ikoni"]
     [:tuntematon-asetus "/puu/0/lapset/0/lapset/1/lapset/0/lapset/1/lapset/0/asetukset/ikoni"]}
   :pilotti-ilmoitukset #{[:tuntematon-asetus "/puu/0/lapset/0/lapset/3/lapset/0/asetukset/sarakkeet/3/solu"]
                          [:tuntematon-asetus "/puu/0/lapset/0/lapset/3/lapset/0/asetukset/tunniste"]}
   :pilotti-kustannussuunnitelma #{[:vaara-tyyppi "/puu/0/lapset/0/lapset/1/lapset/0/asetukset/rivit/3/id"]
                                   [:tuntematon-arvo "/puu/0/lapset/0/lapset/1/lapset/0/asetukset/rivit/3/rivityyppi"]
                                   [:tuntematon-asetus "/puu/0/lapset/0/lapset/1/lapset/0/asetukset/tunniste"]
                                   [:tuntematon-asetus "/puu/0/lapset/0/lapset/1/lapset/1/asetukset/sarakkeet/0/leveys"]
                                   [:tuntematon-asetus "/puu/0/lapset/0/lapset/1/lapset/1/asetukset/sarakkeet/1/leveys"]
                                   [:tuntematon-asetus "/puu/0/lapset/0/lapset/2/lapset/1/asetukset/sarakkeet/2/solu"]
                                   [:tuntematon-asetus "/puu/0/lapset/0/lapset/2/lapset/1/asetukset/tunniste"]}
   :pilotti-lupaukset #{[:tuntematon-asetus "/puu/0/lapset/0/lapset/0/asetukset/palstoja"]
                        [:puuttuu "/puu/0/lapset/0/lapset/1/lapset/0/asetukset/rivit/0/id"]
                        [:tuntematon-arvo "/puu/0/lapset/0/lapset/1/lapset/0/asetukset/rivit/0/rivityyppi"]
                        [:tuntematon-arvo "/puu/0/lapset/0/lapset/1/lapset/0/asetukset/rivit/0/teksti"]
                        [:puuttuu "/puu/0/lapset/0/lapset/1/lapset/0/asetukset/rivit/3/id"]
                        [:tuntematon-arvo "/puu/0/lapset/0/lapset/1/lapset/0/asetukset/rivit/3/rivityyppi"]
                        [:tuntematon-arvo "/puu/0/lapset/0/lapset/1/lapset/0/asetukset/rivit/3/teksti"]
                        [:tuntematon-asetus "/puu/0/lapset/0/lapset/1/lapset/0/asetukset/sarakkeet/2/solu"]
                        [:tuntematon-asetus "/puu/0/lapset/0/lapset/1/lapset/0/asetukset/tunniste"]}})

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
