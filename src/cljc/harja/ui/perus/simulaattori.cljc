(ns harja.ui.perus.simulaattori
  "Deklaratiivisen komponenttipuun pieni ja turvallinen validointikerros.

  Simulaattori hyväksyy vain rekisteröityjä komponentteja ja niiden dokumentoituja
  vanhempi-slot-suhteita. Se ei suorita agentin tuottamaa koodia."
  (:require [clojure.string :as str]
            [harja.ui.perus :as ui]
            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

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
  "Renderer antaa nämä avaimet itse, paitsi komponentin sopimuksen salliman legacy-luokan."
  ;; Esikatselu päättää itse esimerkiksi CSS-luokat ja sen, mitä valinnan vaihdosta seuraa.
  ;; Julkisessa design-sopimuksessa säilytetty :luokka tai :classes poistetaan suojauksesta kohdekomponentille.
  #{:id :arvo :vaihda-fn :luokka :classes :class :style})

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

(defn- ohita-pakollinen?
  "Ohittaa pakolliset asetukset, jotka simulaattori lisää itse.
  Esimerkiksi paneelin sisältö tulee sen alta löytyvistä komponenteista."
  [avain {:keys [tyyppi]}]
  (or (contains? #{:funktio :atomi} tyyppi)
    (= :tyyppi avain)
    (and (= :sisalto avain) (= :hiccup tyyppi))))

(defn- sallitut-suojatut-asetukset [kuvaus]
  (apply disj suojatut-asetukset
    (filter (set (keys (get-in kuvaus [:design-sopimus :asetukset])))
      [:luokka :classes])))

(defn- asetusvirheet
  "Asetusten tyyppi-, arvo- ja pakollisuussäännöt tulevat rekisteristä jaetun sopimuksen kautta.
  Simulaattori lisää vain EDN-syötteen oman rajauksen: funktiot, symbolit ja tagatut literaalit
  eivät ole sallittuja missään asetusarvon sisällä."
  [id kuvaus asetukset]
  (let [nimi (name id)]
    (concat
      (asetusvalidointi/asetusvirheet-polulla nimi
        (rekisteri/simulaattori-asetukset kuvaus)
        asetukset
        {:suojatut (into (sallitut-suojatut-asetukset kuvaus) (:simulaattori-asettaa kuvaus))
         :ohita-pakollinen? ohita-pakollinen?
         :ohita-arvo? kielletty-tyyppi
         ;; Otsikko ja alatunniste luetaan tekstinä, vaikka tuotannossa niihin voi antaa Hiccupia
         :tyyppitarkistukset (cond-> {:hiccup string? :atomi (constantly false)}
                               ;; Tietolistan rivin arvo voi esikatselussa olla vain teksti tai numero
                               (= id :tietolista) (assoc :muu #(or (string? %) (number? %))))})
      (for [[avain arvo] (sort-by (comp str key) asetukset)
            osa (tree-seq coll? seq arvo)
            :let [tyyppi (kielletty-tyyppi osa)]
            :when tyyppi]
        {:koodi :ei-sallittu
         :polku [avain]
         :viesti (str nimi ": asetus " avain " on " tyyppi ", ei sallittu")}))))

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
    (for [sarake (when (vector? (:sarakkeet asetukset)) (:sarakkeet asetukset))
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
                         (contains? rekisteri/saraketyypit (:tyyppi sarake))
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
    (for [suodatin (when (vector? (:suodattimet asetukset)) (:suodattimet asetukset))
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
      (when (vector? (:rivit asetukset)) (:rivit asetukset)))))

(defn- sivutusvirheet [id asetukset]
  (let [sivuta (:sivuta asetukset)]
    (when (and (some? sivuta)
            (not (kielletty-tyyppi sivuta))
            (or (not (number? sivuta))
              (not #?(:clj (Double/isFinite (double sivuta)) :cljs (js/Number.isFinite sivuta)))
              (not (== sivuta #?(:clj (Math/floor (double sivuta)) :cljs (js/Math.floor sivuta))))
              (not (pos? sivuta))))
      [(str (name id) ": :sivuta pitää olla positiivinen kokonaisluku")])))

(defn- muokkausgridin-sarakevirheet [sarakkeet]
  (when (sequential? sarakkeet)
    (:virheet
     (reduce (fn [{:keys [nimet] :as tulos} [indeksi sarake]]
               (let [nimi (:nimi sarake)]
                 (if (and (some? nimi) (contains? nimet nimi))
                   (update tulos :virheet conj
                     (cond-> {:koodi :paallekkainen-sarake
                              :polku [:sarakkeet indeksi :nimi]
                              :viesti (str "muokkausgrid: sarakkeen nimi " (pr-str nimi) " esiintyy useammin kuin kerran")}
                       (= (dissoc (get nimet nimi) :otsikko) (dissoc sarake :otsikko))
                       (assoc :design-varoitus-koodi :paallekkainen-sarake)))
                   (assoc-in tulos [:nimet nimi] sarake))))
       {:nimet {} :virheet []}
       (map-indexed vector sarakkeet)))))

(defn- muokkausgridin-tunnistesarakkeen-virheet [sarakkeet rivit]
  (when (and (sequential? sarakkeet) (sequential? rivit))
    (for [[indeksi {:keys [nimi tyyppi]}] (map-indexed vector sarakkeet)
          :when (and (= :id nimi)
                  (some (fn [rivi]
                          (let [id (:id rivi)]
                            (and (some? id)
                              (case tyyppi
                                :string (not (string? id))
                                (:numero :euro) (not (number? id))
                                false))))
                    rivit))]
      {:koodi :vaara-tyyppi
       :design-varoitus-koodi :tunnisteen-tyyppiristiriita
       :polku [:sarakkeet indeksi :tyyppi]
       :viesti "muokkausgrid: tunnistesarakkeen tyyppi ei vastaa rivien tunnisteita"})))

(defn- muokkausgridin-tunnistevirheet [rivit]
  (when (sequential? rivit)
    (:virheet
     (reduce (fn [{:keys [tunnisteet] :as tulos} [indeksi rivi]]
               (let [tunniste (:id rivi)
                     vertailuarvo (if (number? tunniste)
                                    (if (zero? tunniste) 0.0 (double tunniste))
                                    tunniste)]
                 (if (and (some? tunniste) (contains? tunnisteet vertailuarvo))
                   (update tulos :virheet conj
                     {:koodi :paallekkainen-tunniste
                      :polku [:rivit indeksi :id]
                      :viesti (str "muokkausgrid: rivin tunniste " (pr-str tunniste) " esiintyy useammin kuin kerran")})
                   (update tulos :tunnisteet conj vertailuarvo))))
       {:tunnisteet #{} :virheet []}
       (map-indexed vector rivit)))))

(defn- solmun-omat-virheet [solmu vanhempi]
  (if-not (map? solmu)
    [(str "Solmun pitää olla map: " (pr-str solmu))]
    (let [{:keys [komponentti asetukset lapset]} solmu
          kuvaus (komponentin-kuvaus komponentti)
          sallitut (or (:sallitut-vanhemmat kuvaus) #{})
          asetukset-kunnossa? (or (nil? asetukset) (map? asetukset))
          lapset-kunnossa? (or (nil? lapset) (sequential? lapset))]
      (concat
        ;; Ilmoita myös ylimääräiset avaimet, jotka esikatselu muuten ohittaisi
        (for [avain (remove #{:komponentti :asetukset :lapset} (keys solmu))]
          (str komponentti ": tuntematon kenttä " (pr-str avain)))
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
        ;; Esimerkiksi osion otsikko on pakollinen, vaikka koko :asetukset puuttuisi
        (when (and kuvaus asetukset-kunnossa?)
          (asetusvirheet komponentti kuvaus asetukset))
        (when (and (= :perusgrid komponentti) (map? asetukset))
          (concat (solutyyppivirheet komponentti asetukset)
            (vetolaatikkovirheet komponentti asetukset)
            (perusgrid-suodatinvirheet komponentti asetukset)
            (rivityyppivirheet komponentti asetukset)
            (sivutusvirheet komponentti asetukset)))
        (when (and (= :muokkausgrid komponentti) (map? asetukset))
          (concat (muokkausgridin-sarakevirheet (:sarakkeet asetukset))
            (muokkausgridin-tunnistesarakkeen-virheet (:sarakkeet asetukset) (:rivit asetukset))
            (muokkausgridin-tunnistevirheet (:rivit asetukset))))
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
  (let [omat (for [virhe (solmun-omat-virheet solmu vanhempi)]
               (if (map? virhe)
                 (cond-> {:koodi (:koodi virhe)
                          :polku (into (conj polku "asetukset")
                                   (map #(if (keyword? %) (name %) %))
                                   (:polku virhe))
                          :viesti (:viesti virhe)}
                   (:design-varoitus-koodi virhe) (assoc :design-varoitus-koodi (:design-varoitus-koodi virhe)))
                 {:koodi (virheen-koodi virhe)
                  :polku polku
                  :viesti virhe}))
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
