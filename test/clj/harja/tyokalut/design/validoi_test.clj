(ns harja.tyokalut.design.validoi-test
  (:require [clojure.test :refer [deftest is]]
            [harja.tyokalut.design.validoi :as cli]
            [harja.ui.perus.design-sopimus :as ds]))

(def kelvollinen
  "{:formaattiversio \"1.0.0\" :julkaisuversio \"0.2.0\" :puu []}")

(defn- valiaikainen-tiedosto [sisalto]
  (let [polku (.toFile (java.nio.file.Files/createTempFile "design-dokumentti" ".edn"
                         (make-array java.nio.file.attribute.FileAttribute 0)))]
    (.deleteOnExit polku)
    (spit polku sisalto)
    polku))

(deftest esimerkkisivu-validoidaan-vain-erillisella-lipulla
  (let [sivu {:id :testi :nimi "Testi" :kuvaus "Esimerkki" :puu []}
        aja (fn [argumentit sisalto] (cli/suorita argumentit (constantly (pr-str sisalto))))
        normaali (aja ["-"] sivu)]
    (is (= 0 (:koodi (aja ["--esimerkki" "-"] sivu))))
    (is (= 0 (:koodi (aja ["--esimerkki" "-"]
                       (assoc sivu :pilottisivu {:tyyppi :lomake :lahde "polku" :less "polku"})))))
    (is (= 2 (:koodi (aja ["--esimerkki" "-"] (assoc sivu :ylimaarainen true)))))
    (is (= 2 (:koodi (aja ["--esimerkki" "-"] (assoc sivu :formaattiversio "1.0.0")))))
    (is (= 1 (:koodi normaali)))
    (is (= :tuntematon-formaattiversio (:koodi (first (:virheet normaali)))))
    (is (re-find #"--esimerkki" (:tuloste normaali)))
    (is (re-find #"--esimerkki" (:tuloste (aja ["-"] (dissoc sivu :kuvaus)))))
    (is (not (re-find #"--esimerkki" (:tuloste (aja ["-"] {:puu []})))))
    (is (= 1 (:koodi (aja ["--esimerkki" "-"] (assoc sivu :puu [{:komponentti :tuntematon}])))))
    (let [duplikaatti (cli/suorita ["--esimerkki" "-"]
                        (constantly "{:id :x :nimi \"X\" :kuvaus \"X\" :puu [] :puu []}"))]
      (is (= 1 (:koodi duplikaatti)))
      (is (= :duplikaattiavain (:koodi (first (:virheet duplikaatti))))))))

(deftest vanha-lomake-ja-kenttaryhma-ilman-data-cy-validioituvat-cli:ssa
  (let [teksti (pr-str {:formaattiversio "1.0.0"
                        :puu [{:komponentti :lomake
                               :asetukset {:otsikko "Vanha lomake"}
                               :lapset [{:komponentti :kenttaryhma
                                         :asetukset {:otsikko "Nimi"}
                                         :lapset [{:komponentti :tekstikentta}]}]}
                              {:komponentti :ruudukko
                               :asetukset {:luokka "vanha-ruudukko"}}]})
        vastaus (cli/suorita ["-"] (constantly teksti))]
    (is (= 0 (:koodi vastaus)) (:tuloste vastaus))
    (is (empty? (:virheet vastaus)) (:tuloste vastaus))))

(deftest validointi-kutsuu-samaa-validaattoria
  (let [polku (valiaikainen-tiedosto kelvollinen)
        vastaus (cli/suorita [(.getPath polku)] (constantly nil))]
    (is (= 0 (:koodi vastaus)))
    (is (= (:virheet (ds/tarkista kelvollinen)) (:virheet vastaus)))))

(deftest varoitus-tulostuu-ilman-virhekoodia
  (let [teksti (pr-str {:formaattiversio "1.0.0"
                        :puu [{:komponentti :perusgrid
                               :asetukset {:sarakkeet [{:nimi :nimi :otsikko "Nimi"}]
                                           :rivit [{:id 1 :nimi "A"} {:id 1 :nimi "B"}]}}]})
        vastaus (cli/suorita ["-"] (constantly teksti))]
    (is (= 0 (:koodi vastaus)))
    (is (re-find #"toistuva-tunniste /puu/0/asetukset/rivit/1/id" (:tuloste vastaus)))
    (is (= 1 (count (:varoitukset vastaus))))))

(deftest virheet-tulostuvat-vakaassa-muodossa
  (let [teksti "{:formaattiversio \"1.0.0\" :julkaisuversio \"0.2.0\" :puu [{:komponentti :pino :asetukset {:vali \"10rem\"}}]}"
        polku (valiaikainen-tiedosto teksti)
        vastaus (cli/suorita [(.getPath polku)] (constantly nil))]
    (is (= 1 (:koodi vastaus)))
    (is (= (mapv (juxt :koodi :polku) (:virheet vastaus))
           (mapv (juxt :koodi :polku) (:virheet (ds/tarkista teksti)))))
    (is (re-find #"vapaa-mitta /puu/0/asetukset/vali" (:tuloste vastaus)))
    (is (re-find #"Korjaus:" (:tuloste vastaus)))))

(deftest validaattorin-virhekoodit-sailyvat-cli:ssa
  (doseq [teksti ["{:formaattiversio \"9.0.0\" :puu []}"
                  "{:formaattiversio \"1.0.0\" :puu [{:komponentti :pino :komponentti :pino}]}"
                  "{\"formaattiversio\":\"1.0.0\",\"puu\":[]}"]]
    (let [vastaus (cli/suorita ["-"] (constantly teksti))]
      (is (= 1 (:koodi vastaus)))
      (is (= (mapv (juxt :koodi :polku) (:virheet (ds/tarkista teksti)))
             (mapv (juxt :koodi :polku) (:virheet vastaus)))))))

(deftest kaytto-ja-tiedostovirheet-erotellaan
  (let [puuttuva (cli/suorita ["/ei/olevaa/design.edn"] (constantly nil))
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

(deftest vakiosyotetta-ei-lueta-loppuun-kokorajan-ylityttya
  (let [virta (java.io.ByteArrayInputStream. (byte-array (+ (:tavut ds/rajat) 2)))
        vastaus (cli/suorita ["-"] (constantly virta))]
    (is (= :liian-suuri (get-in vastaus [:virheet 0 :koodi])))
    (is (= 1 (.available virta)))))
