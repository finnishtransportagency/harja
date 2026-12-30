(ns harja.tyokalut.lukot-test
  (:require
    [clojure.test :refer [deftest is use-fixtures]]
    [harja.testi :refer :all]
    [harja.palvelin.tyokalut.lukot :as lukot]
    [harja.kyselyt.lukot :as qk]))

(def +testilukko+ "TESTI")
(def +testilukko2+ "testilukko2")
(def +testilukko3+ "testilukko3")
(def +testilukko4+ "testilukko4")

(defn tarkista-lukon-avaus [tunniste]
  (let [lukko (first (q (str "SELECT tunniste, lukko, lukittu FROM lukko WHERE tunniste = '" tunniste "'")))]
    (is (= tunniste (first lukko)))
    (is (some? (nth lukko 2)) "Lukkoa ei avata, vaan jätetään voimaan aikaleimalla")))

(deftest tarkista-lukon-kanssa-ajaminen
  (let [db (luo-testitietokanta)
        muuttuja (atom nil)
        toiminto-fn (fn [] (reset! muuttuja true))]
    (is (lukot/yrita-ajaa-lukon-kanssa db +testilukko+ toiminto-fn 1) "Lukko saatiin asetettua oikein")
    (is @muuttuja "Toiminto ajettiin oikein")
    (tarkista-lukon-avaus +testilukko+)))

(deftest tarkista-lukittu-ajo
  (let [db (luo-testitietokanta)
        muuttuja (atom nil)
        toiminto-fn (fn [] (reset! muuttuja true))]
    (is (qk/aseta-lukko? db +testilukko2+ nil) "Lukon asettaminen onnistui")
    (is (false? (lukot/yrita-ajaa-lukon-kanssa db +testilukko2+ toiminto-fn)) "Lukkoa ei saatu asetettua")
    (is (nil? @muuttuja) "Toimintoa ei ajettu")
    (is (qk/avaa-lukko? db +testilukko2+) "Lukon avaaminen onnistui")))

(deftest tarkista-aikapohjaisen-lukon-ajo
  (let [db (luo-testitietokanta)
        muuttuja (atom nil)
        toiminto-fn (fn [] (reset! muuttuja true))]
    (is (qk/aseta-lukko? db +testilukko3+ nil) "Lukon asettaminen onnistui")

    (Thread/sleep 1000)

    (is (lukot/aja-lukon-kanssa db +testilukko3+ toiminto-fn 1) "Lukkoa saatiin asetettua")
    (is @muuttuja "Toiminto ajettiin oikein")
    (tarkista-lukon-avaus +testilukko3+)
    (qk/avaa-lukko? db +testilukko3+)))


(deftest tarkista-poikkeusten-kasittely
  (let [db (luo-testitietokanta)
        toiminto-fn (fn [] (throw (Exception. "Poikkeus")))]
    (is (thrown? Exception (lukot/aja-lukon-kanssa db +testilukko4+ toiminto-fn 1)) "Poikkeus heitettiin ulos")
    (tarkista-lukon-avaus +testilukko4+)))

(deftest tarkista-lukon-odotus
  (let [db (luo-testitietokanta)
        muuttuja (atom [])
        toiminto-fn (fn [tunnus] (swap! muuttuja conj tunnus))
        ensimmainen (future (lukot/aja-lukon-kanssa db "odotus-testi" (fn [] (Thread/sleep 1) (toiminto-fn "A")) 1 1))
        _ (Thread/sleep 2000)
        toinen (future (lukot/aja-lukon-kanssa db "odotus-testi" (fn [] (toiminto-fn "B")) 1 1))
        odotettu-tulos ["A" "B"]]
    (is (= ["A"] @ensimmainen))
    (is (= ["A" "B"] @toinen))
    (is (= odotettu-tulos @muuttuja))))

(deftest tarkista-lukon-odotus-poikkeuksen-kanssa
  (let [db (luo-testitietokanta)]
    (is (thrown? RuntimeException (lukot/aja-lukon-kanssa db "odotus-testi" (fn [] (throw (RuntimeException. ""))) 1 1)))
    (is (nil? (first (first (q "select lukko from lukko where tunniste = 'sampo-sisaanluku'")))))))

(defn- uusi-tunniste []
  (str "lease-" (.substring (str (java.util.UUID/randomUUID)) 0 8)))

(defn- aseta-lukittu-menneisyyteen [tunniste sekuntia]
  (q (str "UPDATE lukko SET lukittu = now() - INTERVAL '" sekuntia " seconds' WHERE tunniste = '" tunniste "' RETURNING tunniste")))

(defn- lukituksen-ika-sekunteina [tunniste]
  (-> (q (str "SELECT EXTRACT(EPOCH FROM (now() - lukittu)) FROM lukko WHERE tunniste = '" tunniste "'"))
    ffirst
    double))

(defmacro ^:private siivoa-lukko-lopuksi
  "Vapauttaa testin lukon myös silloin, kun testin body epäonnistuu."
  [db tunniste & body]
  `(try
     ~@body
     (finally
       (qk/avaa-lukko? ~db ~tunniste))))

(deftest voimassaoleva-lukko-estaa-toisen-lukituksen
  (let [db ds
        tunniste (uusi-tunniste)]
    (siivoa-lukko-lopuksi db tunniste
      (is (some? (qk/varaa-lukko! db tunniste 60)) "Lukon asettaminen onnistui")
      (is (false? (qk/aseta-lukko? db tunniste 60)) "Toinen omistaja ei saa lukkoa ennen vanhenemista"))))

(deftest vaara-omistaja-ei-uusi-lukkoa
  (let [db ds
        tunniste (uusi-tunniste)
        omistaja (qk/varaa-lukko! db tunniste 60)]
    (siivoa-lukko-lopuksi db tunniste
      (aseta-lukittu-menneisyyteen tunniste 30)
      (is (false? (qk/uudista-lukko? db tunniste (str (java.util.UUID/randomUUID))))
        "Väärä omistaja ei voi uudistaa lukkoa")
      (is (< 25 (lukituksen-ika-sekunteina tunniste)) "Väärän omistajan uudistus ei päivitä lukittu-aikaleimaa")
      (is (qk/uudista-lukko? db tunniste omistaja) "Oikea omistaja uudistaa lukon"))))

(deftest vapautettu-lukko-saadaan-heti-uudelleen
  (let [db ds
        tunniste (uusi-tunniste)
        omistaja (qk/varaa-lukko! db tunniste 60)]
    (siivoa-lukko-lopuksi db tunniste
      (is (qk/vapauta-lukko! db tunniste omistaja) "Lukon vapauttaminen onnistui")
      (is (qk/aseta-lukko? db tunniste 60) "Vapautettu lukko saadaan heti uudelleen"))))

(deftest vanhentunut-lukko-siirtyy-uudelle-omistajalle
  (let [db ds
        tunniste (uusi-tunniste)
        vanha-omistaja (qk/varaa-lukko! db tunniste 60)]
    (siivoa-lukko-lopuksi db tunniste
      (aseta-lukittu-menneisyyteen tunniste 61)
      (is (some? (qk/varaa-lukko! db tunniste 60)) "Vanhentunut lukko saadaan uudelle omistajalle")
      (is (false? (qk/uudista-lukko? db tunniste vanha-omistaja)) "Vanha omistaja menetti lukon"))))

(deftest uusinta-pitaa-ajon-lukon-voimassa-alkuperaisen-vanhenemisajan-jalkeen
  (let [db ds
        tunniste (uusi-tunniste)
        aikaraja 3
        omistaja (qk/varaa-lukko! db tunniste aikaraja)]
    (siivoa-lukko-lopuksi db tunniste
      (aseta-lukittu-menneisyyteen tunniste 10)
      (lukot/aja-lukkoa-uusien db tunniste omistaja aikaraja
        (fn []
          (odota #(< (lukituksen-ika-sekunteina tunniste) aikaraja)
            "Lukko uusittiin ajon aikana" 5000)
          (is (false? (qk/aseta-lukko? db tunniste aikaraja))
            "Toinen työntekijä ei saa lukkoa uusitun ajon aikana"))))))



