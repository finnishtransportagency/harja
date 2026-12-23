(ns harja.ui.perus.komponenttisopimus-test
  "Sopimustesti: rekisterin `:asetukset` on komponentin ajettava sopimus.

  Jokaiselle `harja.ui.perus.*`-komponentille tarkistetaan, että komponentti toimii sellaisena kuin
  rekisteri sen kuvaa: ilmoitetut asetukset vaikuttavat, sanastoarvot tuottavat luokan ja
  ilmoittamaton, väärän tyyppinen tai puuttuva asetus hylätään. Testi ei lue komponenttien
  lähdekoodia, vaan kutsuu julkista funktiota rekisterin `:funktio`-viitteestä."
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [clojure.walk :as walk]
            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.ui.perus.sanasto :as sanasto]))

(def ^:private kentta-fn
  (fn [attribuutit] [:input attribuutit]))

(def ^:private callback (fn [& _] nil))

;; Komponenttikohtaiset lähtöarvot silloin, kun pelkät pakolliset asetukset eivät kuvaa mielekästä
;; käyttöä. `:perusta` on aina mukana, `:asetukselle` lisätään vain kyseistä asetusta testattaessa
;; ja `:ilman` korvaa asetuksen puuttumisen, kun asetus ei saa puuttua toisen asetuksen takia.
(def ^:private kiintopisteet
  {:kenttaryhma {:argumentit [kentta-fn]}
   :suodatin {:argumentit [kentta-fn]}
   :puu {:pakolliset {:solmut [{:teksti "Juuri"}]}}
   :kortti {:perusta {:otsikko "Otsikko" :merkki {:teksti "Merkki"}}
            :asetukselle {:avattava? {:auki? false :vaihda-fn callback}
                          :auki? {:avattava? true :vaihda-fn callback}}
            :ilman {:auki? {:auki? false}}}})

(def ^:private vaarat-arvot
  {:merkkijono 42
   :numero "ei-numero"
   :boolean "ei-boolean"
   :keyword "ei-keyword"
   :map "ei-map"
   :vektori "ei-vektori"
   :funktio "ei-funktio"})

(defn- perus-komponentit []
  (filter #(str/starts-with? (:funktio %) "harja.ui.perus.") rekisteri/komponentit))

(defn- esimerkkiarvo
  "Muodostaa kelvollisen esimerkkiarvon asetuksen kuvauksesta. Valitsee mieluiten arvon, joka ei ole
  oletus, jotta arvon vaikutus on havaittavissa. Merkkijono on asetuskohtainen, jotta esimerkiksi
  `:data-cy` poikkeaa `:id`:stä."
  [avain {:keys [tyyppi arvot oletus avaimet alkio sanasto]}]
  (let [vaihtoehdot (or arvot (some-> sanasto sanasto/sanastot :arvot))
        valinta (first (sort-by str (remove #{oletus} vaihtoehdot)))]
    (case tyyppi
      :merkkijono (str "näyte-" (name avain))
      :numero (or valinta 1)
      :boolean (not (boolean oletus))
      :keyword valinta
      :yksi-naista valinta
      :funktio callback
      :hiccup [:span "näyte"]
      :vektori [(esimerkkiarvo avain alkio)]
      :map (into {}
             (for [[avain kuvaus] avaimet
                   :when (:pakollinen? kuvaus)]
               [avain (esimerkkiarvo avain kuvaus)]))
      "näyte")))

(defn- pakolliset-asetukset [{:keys [id asetukset]}]
  (merge (into {}
           (for [[avain kuvaus] asetukset
                 :when (:pakollinen? kuvaus)]
             [avain (esimerkkiarvo avain kuvaus)]))
    (get-in kiintopisteet [id :pakolliset])))

(defn- perusta [kuvaus]
  (merge (pakolliset-asetukset kuvaus)
    (get-in kiintopisteet [(:id kuvaus) :perusta])))

(defn- renderoi
  "Kutsuu komponenttia rekisterin viitteen kautta ja palauttaa hiccupin, jossa funktiot on korvattu
  vakiolla, jotta kaksi renderöintiä voi verrata keskenään."
  [{:keys [id funktio]} asetukset]
  (let [f (requiring-resolve (symbol funktio))
        tulos (apply f asetukset (get-in kiintopisteet [id :argumentit]))]
    (walk/postwalk #(if (fn? %) :funktio %) tulos)))

(defn- hylkaa-asetus? [kuvaus asetukset]
  (try
    (renderoi kuvaus asetukset)
    false
    (catch AssertionError _ true)))

(defn- hylkausviesti [kuvaus asetukset]
  (try
    (renderoi kuvaus asetukset)
    nil
    (catch AssertionError e (ex-message e))))

(deftest rekisterin-perus-komponentit-loytyvat-funktioina
  (is (seq (perus-komponentit)))
  (doseq [{:keys [id funktio]} (perus-komponentit)]
    (is (some? (requiring-resolve (symbol funktio)))
      (str id ": rekisterin :funktio ei osoita funktioon"))))

(deftest pakollisilla-asetuksilla-komponentti-renderoituu
  (doseq [kuvaus (perus-komponentit)]
    (is (vector? (renderoi kuvaus (perusta kuvaus)))
      (str (:id kuvaus) ": renderöinti pakollisilla asetuksilla ei onnistunut"))))

(deftest jokainen-sanastoarvo-renderoituu-ja-tuottaa-luokan
  (doseq [{:keys [id sanastot] :as kuvaus} (perus-komponentit)
          [asetus sanasto-id] sanastot
          :let [arvot (get-in sanasto/sanastot [sanasto-id :arvot])]
          arvo arvot]
    (let [html (pr-str (renderoi kuvaus (assoc (perusta kuvaus) asetus arvo)))
          luokka (str "ui-" (name sanasto-id) "-" (name arvo))]
      (is (str/includes? html luokka)
        (str id ": " asetus " = " arvo " ei tuottanut luokkaa " luokka)))))

(deftest jokainen-rekisterin-sallittu-arvo-renderoituu
  (doseq [{:keys [id asetukset] :as kuvaus} (perus-komponentit)
          [asetus {:keys [arvot]}] asetukset
          :when (set? arvot)
          arvo arvot]
    (is (vector? (renderoi kuvaus (assoc (perusta kuvaus) asetus arvo)))
      (str id ": rekisterin sallima arvo " asetus " = " arvo " ei renderöidy"))))

(deftest jokainen-ilmoitettu-asetus-vaikuttaa-renderointiin
  (doseq [{:keys [id asetukset] :as kuvaus} (perus-komponentit)
          [avain {:keys [pakollinen? tyyppi] :as asetus}] asetukset
          ;; Callbackit eivät näy renderöinnissä, joten niiden vaikutusta ei voi havaita hiccupista.
          :when (and (not pakollinen?) (not= :funktio tyyppi))
          :let [lisat (get-in kiintopisteet [id :asetukselle avain])
                perusta (merge (perusta kuvaus) lisat)]]
    (is (not= (renderoi kuvaus (merge (dissoc perusta avain)
                                 (get-in kiintopisteet [id :ilman avain])))
          (renderoi kuvaus (assoc perusta avain (esimerkkiarvo avain asetus))))
      (str id ": asetus " avain " on ilmoitettu rekisterissä, mutta ei vaikuta renderointiin"))))

(def ^:private nil-sallivat-tyypit
  "Tyypit, joissa nil tarkoittaa kutsujille yleistä \"ei annettu\". Enum-, boolean- ja numeroasetukset
  eivät saa nil-arvoa, koska komponentin oletusarvo ei korvaa eksplisiittistä nil:iä."
  #{:merkkijono :funktio :hiccup :map :vektori :atomi :muu})

(deftest nil-arvo-vastaa-puuttuvaa-valinnaista-asetusta
  (doseq [{:keys [id asetukset] :as kuvaus} (perus-komponentit)
          [avain {:keys [pakollinen? tyyppi]}] asetukset
          :when (and (not pakollinen?) (nil-sallivat-tyypit tyyppi))
          :let [perusta (merge (perusta kuvaus)
                          (get-in kiintopisteet [id :asetukselle avain]))]]
    (is (= (renderoi kuvaus (dissoc perusta avain))
           (renderoi kuvaus (assoc perusta avain nil)))
      (str id ": nil-arvo asetukselle " avain " pitää käyttäytyä kuin asetusta ei olisi annettu"))))

(deftest ilmoittamaton-asetus-hylataan
  (doseq [{:keys [id] :as kuvaus} (perus-komponentit)]
    (let [viesti (hylkausviesti kuvaus (assoc (perusta kuvaus) :ei-ilmoitettu-asetus "x"))]
      (is (some? viesti) (str id ": ilmoittamaton asetus hyväksyttiin"))
      (is (some-> viesti (str/includes? ":ei-ilmoitettu-asetus"))
        (str id ": virheviesti ei nimeä asetusta: " viesti)))))

(deftest vaarantyyppinen-asetus-hylataan
  (doseq [{:keys [id asetukset] :as kuvaus} (perus-komponentit)
          [avain {:keys [tyyppi]}] asetukset
          :let [vaara (get vaarat-arvot tyyppi)]
          :when (some? vaara)]
    (is (hylkaa-asetus? kuvaus (assoc (perusta kuvaus) avain vaara))
      (str id ": asetus " avain " (" tyyppi ") hyväksyi väärän tyypin"))))

(deftest tuntematon-sanastoarvo-hylataan
  (doseq [{:keys [id asetukset] :as kuvaus} (perus-komponentit)
          [avain {:keys [arvot tyyppi]}] asetukset
          :when (seq arvot)
          :let [vaara (if (= :numero tyyppi) 99 :ei-ole-olemassa)]]
    (is (hylkaa-asetus? kuvaus (assoc (perusta kuvaus) avain vaara))
      (str id ": asetus " avain " hyväksyi arvon, jota ei ole sallittujen joukossa"))))

(deftest puuttuva-pakollinen-asetus-hylataan
  (doseq [{:keys [id asetukset] :as kuvaus} (perus-komponentit)
          [avain {:keys [pakollinen?]}] asetukset
          :when pakollinen?]
    (testing (str id " " avain)
      (is (hylkaa-asetus? kuvaus (dissoc (perusta kuvaus) avain))
        (str id ": pakollinen asetus " avain " voi puuttua")))))
