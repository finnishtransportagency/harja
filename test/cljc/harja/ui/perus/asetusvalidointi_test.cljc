(ns harja.ui.perus.asetusvalidointi-test
  (:require [clojure.test :refer [deftest is testing]]
            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.simulaattori :as simulaattori]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

(defn- poikkeus [f]
  (try (f) nil
    (catch #?(:clj AssertionError :cljs js/Error) e e)))

(deftest kelvolliset-asetukset-eivat-anna-virheita
  (is (empty? (asetusvalidointi/virheet :osio {:id "osio" :otsikko "Otsikko"})))
  (is (empty? (asetusvalidointi/virheet :kortti {:id "kortti"}))))

(deftest vaihtoehdoista-riittaa-yksi-kokonaan-kelvollinen
  (let [kuvaus {:arvo {:tyyppi :yksi-naista
                       :vaihtoehdot [{:tyyppi :keyword :arvot #{:ensimmainen}}
                                     {:tyyppi :yksi-naista
                                      :vaihtoehdot [{:tyyppi :keyword :arvot #{:toinen}}
                                                    {:tyyppi :numero}]}]}}
        virheet #(asetusvalidointi/asetusvirheet-polulla "testi" kuvaus {:arvo %})]
    (is (empty? (virheet :toinen)))
    (is (empty? (virheet 42)))
    (is (seq (virheet :tuntematon)))
    (is (seq (virheet "väärä tyyppi")))))

(deftest tuntematon-komponentti-ilmoitetaan
  (is (= ["Tuntematon komponentti: :ei-ole"] (asetusvalidointi/virheet :ei-ole {}))))

(deftest tuntematon-asetus-ja-vaara-tyyppi-nimetaan-viestissa
  (is (= ["osio: tuntematon asetus :ei-ole"]
         (asetusvalidointi/virheet :osio {:id "o" :otsikko "O" :ei-ole 1})))
  (is (= ["osio: asetus :id on väärän tyyppinen; odotettiin :merkkijono"]
         (asetusvalidointi/virheet :osio {:id 42 :otsikko "O"}))))

(deftest sanastoarvo-tarkistetaan-rekisterin-sanastosta
  (is (= ["osio: asetus :vali sisältää tuntemattoman arvon :iso"]
         (asetusvalidointi/virheet :osio {:id "o" :otsikko "O" :vali :iso})))
  (is (= ["osio: asetus :otsikkotaso sisältää tuntemattoman arvon 7"]
         (asetusvalidointi/virheet :osio {:id "o" :otsikko "O" :otsikkotaso 7}))))

(deftest tyhja-merkkijono-hylataan-kun-kuvaus-vaatii-ei-tyhjan
  (is (= ["osio: asetus :id ei saa olla tyhjä"]
         (asetusvalidointi/virheet :osio {:id " " :otsikko "O"}))))

(deftest pakollinen-asetus-puuttuu
  (is (= ["osio: pakollinen asetus :id puuttuu"]
         (asetusvalidointi/virheet :osio {:otsikko "O"}))))

(deftest ehdollinen-pakollisuus-seuraa-toista-asetusta
  (is (empty? (asetusvalidointi/virheet :kortti {:id "k" :avattava? false})))
  (is (= ["kortti: pakollinen asetus :auki? puuttuu, kun :avattava? on tosi"
          "kortti: pakollinen asetus :otsikko puuttuu, kun :avattava? on tosi"
          "kortti: pakollinen asetus :vaihda-fn puuttuu, kun :avattava? on tosi"]
         (asetusvalidointi/virheet :kortti {:id "k" :avattava? true}))))

(deftest sisakkaiset-asetukset-tarkistetaan-polulla
  (is (= ["kortti: tuntematon asetus :merkki.variantti"]
         (asetusvalidointi/virheet :kortti {:id "k" :merkki {:teksti "T" :variantti :x}})))
  (is (= ["kortti: pakollinen asetus :merkki.teksti puuttuu"]
         (asetusvalidointi/virheet :kortti {:id "k" :merkki {}})))
  (is (= ["tietolista: asetus :rivit[1].sisennys sisältää tuntemattoman arvon :iso"]
         (asetusvalidointi/virheet :tietolista {:rivit [{:otsikko "A" :arvo 1}
                                                        {:otsikko "B" :arvo 2 :sisennys :iso}]}))))

(deftest valinnainen-nil-vastaa-puuttuvaa-vain-sallituille-tyypeille
  (is (empty? (asetusvalidointi/virheet :osio {:id "o" :otsikko "O" :luokka nil})))
  (is (seq (asetusvalidointi/virheet :osio {:id "o" :otsikko "O" :vali nil})))
  (is (seq (asetusvalidointi/virheet :osio {:id "o" :otsikko "O" :otsikkotaso nil}))))

(deftest varmista-heittaa-assert-virheen-viestilla
  (is (nil? (poikkeus #(asetusvalidointi/varmista! :osio {:id "o" :otsikko "O"}))))
  (let [virhe (poikkeus #(asetusvalidointi/varmista! :osio {:otsikko "O" :ei-ole 1}))]
    (is (some? virhe))
    (is (re-find #"tuntematon asetus :ei-ole" (str virhe)))
    (is (re-find #"pakollinen asetus :id puuttuu" (str virhe)))))

(deftest konteksti-mukauttaa-suojauksen-ja-pakollisuuden
  (let [kuvaukset {:id {:tyyppi :merkkijono :pakollinen? true}
                   :teksti {:tyyppi :merkkijono :pakollinen? true}}
        konteksti {:suojatut #{:id}}]
    (is (= ["x: suojattu asetus :id ei ole sallittu"]
           (asetusvalidointi/asetusvirheet "x" kuvaukset {:id "a" :teksti "t"} konteksti)))
    (is (= ["x: pakollinen asetus :teksti puuttuu"]
           (asetusvalidointi/asetusvirheet "x" kuvaukset {} konteksti)))
    (is (empty? (asetusvalidointi/asetusvirheet "x" kuvaukset {:teksti "t"}
                  (assoc konteksti :ohita-pakollinen? (constantly true)))))))

(deftest simulaattori-hyvaksyy-jokaisen-sanastoarvon
  (testing "sanastoon sidotun asetuksen arvot johdetaan sanastosta, joten simulaattori ei voi ajautua erilleen"
    (doseq [{:keys [id asetukset]} rekisteri/komponentit
            [avain {sanasto-id :sanasto}] asetukset
            :when sanasto-id
            arvo (get-in sanasto/sanastot [sanasto-id :arvot])
            :let [komponentin-virheet
                  (asetusvalidointi/virheet id (assoc {} avain arvo))]]
      (is (not-any? #(re-find (re-pattern (str "asetus " avain " sisältää tuntemattoman")) %)
            komponentin-virheet)
        (str id " " avain " " arvo))
      (is (not-any? #(re-find (re-pattern (str "asetus " avain " sisältää tuntemattoman")) %)
            (simulaattori/virheet [{:komponentti id :asetukset {avain arvo}}]))
        (str "simulaattori " id " " avain " " arvo)))))
