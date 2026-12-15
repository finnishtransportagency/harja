(ns harja.ui.perus.simulaattori
  "Deklaratiivisen komponenttipuun pieni ja turvallinen validointikerros.

  Simulaattori hyväksyy vain rekisteröityjä komponentteja ja niiden dokumentoituja
  vanhempi-slot-suhteita. Se ei suorita agentin tuottamaa koodia."
  (:require [clojure.string :as str]
            [harja.ui.perus :as ui]
            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.ui.perus.sopimus :as sopimus]))

(def sivutilat
  "Simulaattorin yhteiset sivutilat ja niiden esitys viestinä."
  [{:id :normaali
    :nimi "Normaali"}
   {:id :lataus
    :nimi "Lataus"
    :tilaviesti {:tila :lataus :viesti "Ladataan sivua..."}
    :rooli (get ui/tilaviestin-roolit :lataus)}
   {:id :tyhja
    :nimi "Tyhjä"
    :tilaviesti {:tila :onnistui :viesti "Sivulla ei ole tuloksia."}
    :rooli (get ui/tilaviestin-roolit :onnistui)}
   {:id :virhe
    :nimi "Virhe"
    :tilaviesti {:tila :virhe :viesti "Sivun lataus epäonnistui."}
    :rooli (get ui/tilaviestin-roolit :virhe)}
   {:id :ei-oikeutta
    :nimi "Ei oikeutta"
    :tilaviesti {:tila :virhe :viesti "Ei käyttöoikeutta."}
    :rooli (get ui/tilaviestin-roolit :virhe)}])

(defn sivutila [id]
  (some #(when (= id (:id %)) %) sivutilat))

(def ^:private suojatut-asetukset
  "Renderer antaa nämä avaimet itse, joten syöte ei saa asettaa niitä."
  #{:id :arvo :vaihda-fn})

(defn komponentin-kuvaus [id]
  (rekisteri/hae id))

(defn- tagattu? [x]
  #?(:clj (instance? clojure.lang.TaggedLiteral x)
     :cljs false))

(defn- kielletty-tyyppi [x]
  (cond
    (fn? x) "funktio"
    (symbol? x) "symboli"
    (tagattu? x) "tagattu literaali"))

(def ^:private simulaattorin-omistamat-asetustyypit
  #{:funktio :atomi :hiccup})

(def ^:private tarkistettavat-ilman-asetuksia
  "Komponentit, joiden pakolliset asetukset tarkistetaan myös silloin, kun solmulla ei ole :asetukset-avainta.
  Muilla komponenteilla puuttuva :asetukset sallii rakennetestien kevyen, asetuksettoman solmun."
  #{:kenttaryhma :kortti :merkki :tietolista})

(defn- ohita-pakollinen?
  "Simulaattori rakentaa funktiot, atomit ja hiccupin itse. Ehdollinen pakollisuus
  (`:pakollinen-kun`) koskee silti syötettä, esim. avattavan kortin otsikkoa."
  [avain {:keys [tyyppi pakollinen-kun]}]
  (or (= :tyyppi avain)
      (and (nil? pakollinen-kun)
           (contains? simulaattorin-omistamat-asetustyypit tyyppi))))

(defn- asetusvirheet
  "Asetusten tyyppi-, arvo- ja pakollisuussäännöt tulevat rekisteristä jaetun sopimuksen kautta.
  Simulaattori lisää vain EDN-syötteen oman rajauksen: funktiot, symbolit ja tagatut literaalit
  eivät ole sallittuja missään asetusarvon sisällä."
  [id kuvaus asetukset]
  (let [nimi (name id)]
    (concat
      (sopimus/asetusvirheet nimi
                             (rekisteri/simulaattori-asetukset kuvaus)
                             asetukset
                             {:suojatut suojatut-asetukset
                              :ohita-pakollinen? ohita-pakollinen?
                              :ohita-arvo? kielletty-tyyppi
                              :ohita-tyypit #{:funktio}})
      (for [[avain arvo] (sort-by (comp str key) asetukset)
            osa (tree-seq coll? seq arvo)
            :let [tyyppi (kielletty-tyyppi osa)]
            :when tyyppi]
        (str nimi ": asetus " avain " on " tyyppi ", ei sallittu")))))

(defn- slottivirheet [id kuvaus lapset]
  (let [lapsimaara (count lapset)]
    (for [[slotti {:keys [min max]}] (:simulaattori-slotit kuvaus)
          :when (or (and (some? min) (< lapsimaara min))
                    (and (some? max) (> lapsimaara max)))]
      (if (and (= 1 min) (= 1 max))
        (if (= slotti :kentta)
          (str (name id) ": vaatii täsmälleen yhden kenttäkomponentin")
          (str (name id) ": vaatii täsmälleen yhden " (name slotti) " komponentin"))
        (str (name id) ": slotin " slotti " lapsimäärä " lapsimaara " on virheellinen")))))

(def ^:private solutyypit
  "Perusgridin sarakkeen :solu-arvot, joita renderöijä osaa piirtää."
  #{:tila-indikaattori :linkki})

(defn- solutyyppivirheet [id asetukset]
  (let [nimi (name id)]
    (for [sarake (get asetukset :sarakkeet)
          :when (map? sarake)
          :let [solu (:solu sarake)]
          :when (and (some? solu)
                     (not (kielletty-tyyppi solu))
                     (not (contains? solutyypit solu)))]
      (str nimi ": tuntematon solutyyppi " (pr-str solu)))))

(def ^:private vetolaatikkotyypit
  "Perusgridin keyword-muotoiset :vetolaatikko-arvot, joita renderöijä osaa piirtää."
  #{:rivin-tiedot})

(def ^:private muokkausvetolaatikko-avaimet
  #{:tyyppi :rivit-avain :otsikko :tyhja :voi-muokata? :voi-lisata? :sarakkeet})

(def ^:private muokkausvetolaatikko-saraketyypit
  #{:string :numero :euro})

(defn- muokkausvetolaatikkovirheet [asetukset vetolaatikko]
  (let [rivit-avain (:rivit-avain vetolaatikko)
        sarakkeet (:sarakkeet vetolaatikko)
        rivit (get asetukset :rivit)]
    (concat
      (when-let [tuntematon (first (remove muokkausvetolaatikko-avaimet (keys vetolaatikko)))]
        [(str "perusgrid: :vetolaatikko sisältää tuntemattoman asetuksen " (pr-str tuntematon))])
      (when (not= :muokkausgrid (:tyyppi vetolaatikko))
        [(str "perusgrid: :vetolaatikko :tyyppi pitää olla :muokkausgrid")])
      (when-not (keyword? rivit-avain)
        ["perusgrid: :vetolaatikko :rivit-avain pitää olla keyword"])
      (when (or (not (vector? sarakkeet))
                (empty? sarakkeet))
        ["perusgrid: :vetolaatikko :sarakkeet pitää olla ei-tyhjä vektori"])
      (for [sarake (when (vector? sarakkeet) sarakkeet)
            :when (not (and (map? sarake)
                            (keyword? (:nimi sarake))
                            (contains? muokkausvetolaatikko-saraketyypit (:tyyppi sarake))
                            (or (not (contains? sarake :muokattava?))
                                (boolean? (:muokattava? sarake)))))]
        "perusgrid: :vetolaatikko-sarakkeella pitää olla :nimi, tuettu :tyyppi ja boolean :muokattava?")
      (for [avain [:otsikko :tyhja]
            :when (and (contains? vetolaatikko avain)
                       (not (string? (get vetolaatikko avain))))]
        (str "perusgrid: :vetolaatikko " avain " pitää olla merkkijono"))
      (for [avain [:voi-muokata? :voi-lisata?]
            :when (and (contains? vetolaatikko avain)
                       (not (boolean? (get vetolaatikko avain))))]
        (str "perusgrid: :vetolaatikko " avain " pitää olla boolean"))
      (when (and (keyword? rivit-avain)
                 (vector? rivit))
        (for [rivi (remove :rivityyppi rivit)
              :when (not (vector? (get rivi rivit-avain)))]
          (str "perusgrid: riviltä puuttuu vektorimuotoinen " (pr-str rivit-avain) " -vetolaatikkodata"))))))

(defn- vetolaatikkovirheet [id asetukset]
  (let [vetolaatikko (:vetolaatikko asetukset)]
    (cond
      (nil? vetolaatikko) nil
      (map? vetolaatikko) (muokkausvetolaatikkovirheet asetukset vetolaatikko)
      (and (keyword? vetolaatikko)
           (contains? vetolaatikkotyypit vetolaatikko)) nil
      (kielletty-tyyppi vetolaatikko) nil
      :else [(str (name id) ": tuntematon vetolaatikko " (pr-str vetolaatikko))])))

(def ^:private perusgrid-suodatintyypit
  #{:sisaltaa-teksti :totuus})

(defn- perusgrid-suodatinvirheet [id asetukset]
  (let [nimi (name id)]
    (for [suodatin (:suodattimet asetukset)
          :let [tyyppi (:tyyppi suodatin)]
          :when (not (and (map? suodatin)
                          (contains? perusgrid-suodatintyypit tyyppi)
                          (keyword? (:tila-avain suodatin))
                          (keyword? (:rivi-avain suodatin))))]
      (str nimi ": suodattimella pitää olla tuettu :tyyppi, :tila-avain ja :rivi-avain"))))

(def ^:private rivityypit
  "Perusgridin datarivien :rivityyppi-arvot, joita renderöijä osaa piirtää."
  #{:otsikko :yhteenveto})

(defn- rivityyppivirheet [id asetukset]
  (let [nimi (name id)]
    (mapcat (fn [rivi]
              (when (map? rivi)
                (let [rivityyppi (:rivityyppi rivi)]
                  (cond
                    (and (some? rivityyppi)
                         (not (kielletty-tyyppi rivityyppi))
                         (not (contains? rivityypit rivityyppi)))
                    [(str nimi ": tuntematon rivityyppi " (pr-str rivityyppi))]

                    (and (= :otsikko rivityyppi)
                         (or (not (string? (:teksti rivi)))
                             (str/blank? (:teksti rivi))))
                    [(str nimi ": :otsikko-riviltä puuttuu :teksti")]))))
            (get asetukset :rivit))))

(defn- sivutusvirheet [id asetukset]
  (let [sivuta (:sivuta asetukset)]
    (when (and (some? sivuta)
               (not (kielletty-tyyppi sivuta))
               (or (not (integer? sivuta))
                   (not (pos? sivuta))))
      [(str (name id) ": :sivuta pitää olla positiivinen kokonaisluku")])))

(defn- solmun-omat-virheet [solmu vanhempi]
  (if-not (map? solmu)
    [(str "Solmun pitää olla map: " (pr-str solmu))]
    (let [{:keys [komponentti asetukset lapset]} solmu
          kuvaus (komponentin-kuvaus komponentti)
          sallitut (or (:sallitut-vanhemmat kuvaus) #{})
          asetukset-kunnossa? (or (nil? asetukset) (map? asetukset))
          lapset-kunnossa? (or (nil? lapset) (sequential? lapset))]
      (concat
        (when-not kuvaus
          [(str "Tuntematon komponentti: " komponentti)])
        (when (and kuvaus (not (contains? sallitut vanhempi)))
          [(str komponentti ": vanhempi=" (pr-str vanhempi) " ei ole sallittu")])
        (when-not asetukset-kunnossa?
          [(str komponentti ": asetukset ei ole map")])
        (when-not lapset-kunnossa?
          [(str komponentti ": lapset ei ole lista")])
        (when (and kuvaus lapset-kunnossa?)
          (slottivirheet komponentti kuvaus lapset))
        (when (and kuvaus
                   asetukset-kunnossa?
                   (or (some? asetukset)
                       (contains? tarkistettavat-ilman-asetuksia komponentti)))
          (asetusvirheet komponentti kuvaus asetukset))
        (when (and (= :perusgrid komponentti) (map? asetukset))
          (concat (solutyyppivirheet komponentti asetukset)
                  (vetolaatikkovirheet komponentti asetukset)
                  (perusgrid-suodatinvirheet komponentti asetukset)
                  (rivityyppivirheet komponentti asetukset)
                  (sivutusvirheet komponentti asetukset)))
        (when (and (= :puu komponentti) (map? asetukset) (contains? asetukset :solmut))
          (ui/puun-virheet (:solmut asetukset)))))))

(defn- virheen-koodi [viesti]
  (cond
    (str/starts-with? viesti "Tuntematon komponentti") :tuntematon-komponentti
    (str/includes? viesti " ei ole sallittu") :ei-sallittu
    (str/includes? viesti "puuttuu") :puuttuu
    :else :semantiikka))

(defn- tarkista-solmu
  "Palauttaa solmun ja sen lasten virheet koneellisessa muodossa."
  [solmu vanhempi polku]
  (let [omat (for [viesti (solmun-omat-virheet solmu vanhempi)]
               {:koodi (virheen-koodi viesti)
                :polku polku
                :viesti viesti})
        lapset (when (map? solmu) (:lapset solmu))
        lapsivirheet (when (sequential? lapset)
                       (mapcat (fn [i lapsi]
                                 (tarkista-solmu lapsi (:komponentti solmu) (conj polku "lapset" i)))
                               (range) lapset))]
    (concat omat lapsivirheet)))

(defn koneelliset-virheet
  "Palauttaa deklaratiivisen sivupuun virheet muodossa
  {:koodi keyword :polku [segmentti ...] :viesti merkkijono}. Polun indeksit ovat lukuja."
  [puu]
  (vec (mapcat (fn [i solmu] (tarkista-solmu solmu :sivu [i]))
               (range) puu)))

(defn virheet
  "Palauttaa deklaratiivisen sivupuun virheet tekstinä. Johdettu koneellisesta muodosta."
  [puu]
  (mapv :viesti (koneelliset-virheet puu)))

(defn kelvollinen?
  "Kertoo, voiko deklaratiivisen puun antaa rendererille."
  [puu]
  (empty? (virheet puu)))
