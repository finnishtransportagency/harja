(ns harja.ui.perus.simulaattori
  "Deklaratiivisen komponenttipuun pieni ja turvallinen validointikerros.

  Simulaattori hyväksyy vain rekisteröityjä komponentteja ja niiden dokumentoituja
  vanhempi-slot-suhteita. Se ei suorita agentin tuottamaa koodia."
  (:require [clojure.string :as str]
            [harja.ui.perus :as ui]
            [harja.ui.perus.rekisteri :as rekisteri]))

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

(def ^:private asetustyyppitarkistukset
  {:merkkijono string?
   :numero number?
   :boolean boolean?
   :keyword keyword?
   :map map?
   :vektori vector?})

(defn- asetusarvon-virhe [nimi avain arvo asetustieto]
  (let [{:keys [tyyppi arvot]} asetustieto
        tarkista (get asetustyyppitarkistukset tyyppi)]
    (cond
      (kielletty-tyyppi arvo) nil

      (and tarkista (not (tarkista arvo)))
      (str nimi ": asetus " avain " on väärän tyyppinen; odotettiin " tyyppi)

      (and (set? arvot)
           (or (nil? tarkista) (tarkista arvo))
           (not (contains? arvot arvo)))
      (str nimi ": asetus " avain " sisältää tuntemattoman arvon " (pr-str arvo)))))

(defn- asetusvirheet [id kuvaus asetukset]
  (let [nimi (name id)
        asetustiedot (rekisteri/simulaattori-asetukset kuvaus)]
    (for [[avain arvo] asetukset
          virhe (concat
                  (cond
                    (contains? suojatut-asetukset avain)
                    [(str nimi ": suojattu asetus " avain " ei ole sallittu")]

                    (not (contains? asetustiedot avain))
                    [(str nimi ": tuntematon asetus " avain)])
                  (when-let [asetustieto (get asetustiedot avain)]
                    (when-let [virhe (asetusarvon-virhe nimi avain arvo asetustieto)]
                      [virhe]))
                  (for [osa (tree-seq coll? seq arvo)
                        :let [tyyppi (kielletty-tyyppi osa)]
                        :when tyyppi]
                    (str nimi ": asetus " avain " on " tyyppi ", ei sallittu")))]
      virhe)))

(def ^:private simulaattorin-omistamat-asetustyypit
  #{:funktio :atomi :hiccup})

(defn- pakolliset-asetusvirheet [id kuvaus asetukset]
  (when (and (map? asetukset)
             (empty? (asetusvirheet id kuvaus asetukset)))
    (for [[avain asetustieto] (rekisteri/simulaattori-asetukset kuvaus)
          :when (:pakollinen? asetustieto)
          :when (not (contains? suojatut-asetukset avain))
          :when (not= :tyyppi avain)
          :when (not (contains? simulaattorin-omistamat-asetustyypit (:tyyppi asetustieto)))
          :when (not (contains? asetukset avain))]
      (str (name id) ": pakollinen asetus " avain " puuttuu"))))

(defn- tietolistarivivirheet [id asetukset]
  (mapcat
    (fn [[indeksi rivi]]
      (let [rivi-kunnossa? (and (map? rivi)
                                (contains? rivi :otsikko)
                                (some? (:otsikko rivi))
                                (contains? rivi :arvo))]
        (if-not rivi-kunnossa?
          [(str (name id) ": rivi " (inc indeksi)
                " ei ole {:otsikko ... :arvo ...}-kartta")]
          (let [sisennys (:sisennys rivi)]
            (cond-> []
              (and sisennys
                   (not (contains? #{:ei :pieni :keski :suuri} sisennys)))
              (conj (str (name id) ": rivi " (inc indeksi)
                         " :sisennys sisältää tuntemattoman arvon " (pr-str sisennys)))

              (and (contains? rivi :korostettu?)
                   (not (boolean? (:korostettu? rivi))))
              (conj (str (name id) ": rivi " (inc indeksi)
                         " :korostettu? pitää olla boolean")))))))
    (map-indexed vector (get asetukset :rivit))))

(defn- korttivirheet [id asetukset]
  (let [otsikkotaso (:otsikkotaso asetukset 3)
        data-cy (:data-cy asetukset)
        avattava? (:avattava? asetukset false)
        merkki-asetukset (:merkki asetukset)
        {:keys [teksti savy muoto]} merkki-asetukset]
    (concat
      (when (and (map? asetukset)
                 (contains? asetukset :data-cy)
                 (or (not (string? data-cy))
                     (str/blank? data-cy)))
        [(str (name id) ": :data-cy pitää olla ei-tyhjä merkkijono")])
      (when (or (not (integer? otsikkotaso))
                (not (<= 1 otsikkotaso 6)))
        [(str (name id) ": :otsikkotaso pitää olla kokonaisluku 1–6")])
      (when (and avattava? (nil? (:otsikko asetukset)))
        [(str (name id) ": avattavalla kortilla pitää olla :otsikko")])
      (when (and avattava? (not (contains? asetukset :auki?)))
        [(str (name id) ": avattavalla kortilla pitää olla :auki?")])
      (when (and merkki-asetukset (not (string? teksti)))
        [(str (name id) ": :merkki-tekstin pitää olla merkkijono")])
      (when-let [tuntematon (first (remove #{:teksti :savy :muoto}
                                     (keys merkki-asetukset)))]
        [(str (name id) ": :merkki sisältää tuntemattoman asetuksen "
              (pr-str tuntematon))])
      (when (and savy (not (contains? (set [:ei :neutraali :info :varoitus :onnistui :virhe]) savy)))
        [(str (name id) ": :merkki-savy sisältää tuntemattoman arvon " (pr-str savy))])
      (when (and muoto (not (contains? #{:pilleri :tunniste} muoto)))
        [(str (name id) ": :merkki-muoto sisältää tuntemattoman arvon " (pr-str muoto))]))))

(defn- tietolistavirheet [id asetukset]
  (when (vector? (:rivit asetukset))
    (tietolistarivivirheet id asetukset)))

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
        (when (and (= :kenttaryhma komponentti)
                   asetukset-kunnossa?
                   (str/blank? (:data-cy asetukset)))
          ["kenttaryhma: simulaattorissa vaaditaan :data-cy elementti-id:n muodostamiseen"])
        (when (and (= :kortti komponentti) (nil? asetukset))
          ["kortti: pakollinen asetus :data-cy puuttuu"])
        (when (and (= :merkki komponentti)
                   (or (nil? asetukset)
                       (str/blank? (:data-cy asetukset))))
          ["merkki: pakollinen asetus :data-cy puuttuu"])
        (when (and (= :tietolista komponentti) (nil? asetukset))
          ["tietolista: pakollinen asetus :rivit puuttuu"])
        (when (and (= :kortti komponentti) (map? asetukset))
          (korttivirheet komponentti asetukset))
        (when (and kuvaus asetukset-kunnossa?)
          (concat (asetusvirheet komponentti kuvaus asetukset)
                  (pakolliset-asetusvirheet komponentti kuvaus asetukset)))
        (when (and (= :perusgrid komponentti) (map? asetukset))
          (concat (solutyyppivirheet komponentti asetukset)
                  (vetolaatikkovirheet komponentti asetukset)
                  (perusgrid-suodatinvirheet komponentti asetukset)
                  (rivityyppivirheet komponentti asetukset)
                  (sivutusvirheet komponentti asetukset)))
        (when (and (= :tietolista komponentti) (map? asetukset))
          (tietolistavirheet komponentti asetukset))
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
