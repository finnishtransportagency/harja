(ns harja.ui.perus
  "Harjan shared-komponentit, joita käyttöpaikat voivat käyttää ilman omaa Bootstrap-markupia.

  Komponentti omistaa DOM-rakenteen, id-yhteydet (label, ohje, virhe) ja saavutettavuusroolit.
  Käyttöpaikka omistaa datan, arvon, muutosten käsittelyn ja domain-päätökset.

  Yhteinen sopimus:
  - `:id` on käyttöpaikan antama vakaa id. Komponentti johtaa siitä labelin `for`-arvon sekä
    ohjeen ja virheen id:t. Id:tä ei generoida renderöinnissä.
  - `:data-cy` on valinnainen. Oletuksena käytetään `:id`:tä.
  - `:luokka` lisää käyttöpaikan luokan juurielementille.
  - Välisääntö: komponentti ei aseta ulkomarginaaleja. Lasten välin omistaa vanhempi `gap`illa ja
    tokenilla (`:pieni`, `:keski`, `:suuri`), myös säiliön sisältö-wrapper (`osio`, `kortti`).
    Kiinni olevat lapset korjataan vanhemman gapilla, ei marginaalilla.

  Komponenttien tarkastelusivu ja rekisteri: harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu-nakyma"
  (:require [clojure.string :as str]
            [harja.ui.perus.sanasto :as sanasto]))

(def tilaviestin-roolit
  "Tilaviestin tila -> ARIA-rooli. Vain virhe keskeyttää ruudunlukijan (alert)."
  {:lataus "status"
   :onnistui "status"
   :virhe "alert"})

(defn- luokat [& luokat]
  (str/join " " (remove str/blank? luokat)))

(defn- kentan-attribuutit
  "Attribuutit, jotka komponentti antaa kentälle: id ja kuvaus-/virhe-yhteydet."
  [{:keys [id ohje virhe pakollinen? disabled?]}]
  (let [kuvaukset (cond-> []
                    ohje (conj (str id "-ohje"))
                    virhe (conj (str id "-virhe")))]
    (cond-> {:id id}
      (seq kuvaukset) (assoc :aria-describedby (str/join " " kuvaukset))
      virhe (assoc :aria-invalid true)
      pakollinen? (assoc :aria-required true)
      disabled? (assoc :disabled? true))))

(defn- kentan-sisalto
  "Kenttä voi olla valmis hiccup tai funktio, joka saa komponentin johtamat attribuutit."
  [kentta attribuutit]
  (if (fn? kentta)
    (kentta attribuutit)
    kentta))

(defn- otsikko-ja-pakollisuus [otsikko pakollinen?]
  [:<>
   otsikko
   (when pakollinen?
     [:span.ui-pakollinen {:aria-hidden true} " *"])])

(def ^:private tekstiroolin-elementit {:kappale :p :rivi :span})

(defn tekstirooli
  "Turvallinen merkkijonona annettu teksti ilman ulkomarginaalia."
  [{:keys [teksti elementti data-cy luokka]
    :or {elementti :kappale}
    :as asetukset}]
  {:pre [(string? teksti)
         (contains? tekstiroolin-elementit elementti)]}
  [(get tekstiroolin-elementit elementti)
   {:class (luokat "ui-tekstirooli"
              (sanasto/luokat {:tyyli :tekstityyli} asetukset)
              luokka)
    :data-cy data-cy}
   teksti])

(defn koodi
  "Esilaskettu koodi- tai rakennetekstilohko. Teksti näytetään sellaisenaan, eikä HTML:ää tulkita.
  Pitkä rivi rullautuu lohkon sisällä, ja lohko omistaa vain sisäänsä."
  [{:keys [teksti data-cy luokka]}]
  {:pre [(string? teksti)]}
  [:pre {:class (luokat "ui-koodi" luokka)
         :data-cy data-cy}
   [:code teksti]])

(defn- solmuvirheet [polku solmu]
  (cond
    (not (map? solmu))
    [(str "puu: solmu " polku " ei ole map")]

    (or (not (string? (:teksti solmu)))
        (str/blank? (:teksti solmu)))
    [(str "puu: solmu " polku " tarvitsee ei-tyhjän :teksti-merkkijonon")]

    (not (or (nil? (:lapset solmu)) (sequential? (:lapset solmu))))
    [(str "puu: solmun " polku " :lapset pitää olla lista")]

    :else
    (mapcat (fn [indeksi lapsi] (solmuvirheet (str polku "." indeksi) lapsi))
            (range)
            (:lapset solmu))))

(defn puun-virheet
  "Palauttaa virheilmoitukset puun solmuille. Tyhjä vektori tarkoittaa kelvollista puuta.
  Tarkistus on rekursiivinen, joten sisäkkäinen virheellinen solmu havaitaan."
  [solmut]
  (if-not (sequential? solmut)
    ["puu: :solmut pitää olla lista"]
    (vec (mapcat (fn [indeksi solmu] (solmuvirheet (str indeksi) solmu))
                 (range)
                 solmut))))

(defn- puun-lista [solmut {:keys [data-cy luokka]}]
  [:ul {:class (luokat "ui-puu" luokka)
        :data-cy data-cy}
   (for [[indeksi solmu] (map-indexed vector solmut)]
     ^{:key indeksi}
     [:li {:class "ui-puu-solmu"}
      [:span {:class "ui-puu-teksti"} (:teksti solmu)]
      (when (seq (:lapset solmu))
        (puun-lista (:lapset solmu) {}))])])

(defn puu
  "Sisäkkäinen luettelo solmuista. Solmu on {:teksti \"...\" :lapset [...]}, jossa :teksti on
  ei-tyhjä merkkijono ja :lapset on valinnainen lista samassa muodossa. Hierarkia näytetään
  sisennyksellä. Komponentti ei aseta ulkomarginaalia."
  [{:keys [solmut] :as asetukset}]
  {:pre [(empty? (puun-virheet solmut))]}
  (puun-lista solmut asetukset))

(defn laatikko
  "Yleinen sisältölaatiko, jonka pinta, reuna, sisennys ja leveys ovat nimettyjä arvoja."
  [{:keys [data-cy luokka reuna] :or {reuna :ei} :as asetukset} & sisalto]
  (into [:div {:class (luokat "ui-laatikko"
                         (sanasto/luokat {:savy :savy
                                          :sisennys :vali
                                          :leveys :kenttaleveys}
                           asetukset)
                         (sanasto/luokat "ui-laatikko-reuna" :savy reuna)
                         luokka)
               :data-cy data-cy}]
    sisalto))

(defn pino
  "Pystysuuntainen asettelu, joka omistaa lasten väliset välit.

  Väli on nimetty tokeni `:pieni`, `:keski` tai `:suuri`."
  [{:keys [data-cy luokka vali]
    :or {vali :keski}} & lapset]
  (into [:div {:class (luokat "ui-pino" (sanasto/luokat :vali vali) luokka)
               :data-cy data-cy}]
    lapset))

(defn lomake
  "Kokoaa rekisteröidyt lomakelapset lomakkeeksi ja delegoi submitin käyttöpaikalle."
  [{:keys [id otsikko submit-fn data-cy luokka vali]
    :or {vali :keski}} & lapset]
  {:pre [(and (string? id) (not (str/blank? id)))
         (fn? submit-fn)]}
  (let [otsikko-id (when otsikko (str id "-otsikko"))
        alku [:form {:id id
                     :class (luokat "ui-lomake" (sanasto/luokat :vali vali) luokka)
                     :data-cy (or data-cy id)
                     :aria-labelledby otsikko-id
                     :on-submit (fn [tapahtuma]
                                  #?(:clj ((:preventDefault tapahtuma))
                                     :cljs (.preventDefault tapahtuma))
                                  (submit-fn))}]]
    (into (cond-> alku
            otsikko (conj [:h2 {:id otsikko-id
                                :class "ui-lomake-otsikko"}
                           otsikko]))
      lapset)))

(def ^:private tietolista-otsikkoleveydet #{:pieni :keski :suuri})
(def ^:private tietolista-sisennykset #{:ei :pieni :keski :suuri})
(def ^:private kortti-koot #{:oletus :pieni})
(def ^:private kortti-merkki-avaimet #{:teksti :savy :muoto})
(def ^:private kortti-merkki-sijainnit #{:oikealle :otsikon-jalkeen})
(def ^:private vaaka-tasaukset #{:alku :keskelle :loppu :valiin})
(def ^:private vaaka-ristitasaukset #{:alku :keskelle :loppu :venyta})

(defn vaaka
  "Vaakasuuntainen asettelu, joka omistaa lasten välit, rivityksen ja tasaukset.

  Väli on nimetty tokeni `:pieni`, `:keski` tai `:suuri`."
  [{:keys [data-cy luokka vali rivita? tasaus ristitasaus]
    :or {vali :keski rivita? false tasaus :alku ristitasaus :keskelle}} & lapset]
  {:pre [(boolean? rivita?)
         (vaaka-tasaukset tasaus)
         (vaaka-ristitasaukset ristitasaus)]}
  (into [:div {:class (luokat "ui-vaaka"
                         (sanasto/luokat :vali vali)
                         (when rivita? "ui-vaaka-rivita")
                         (str "ui-vaaka-tasaus-" (name tasaus))
                         (str "ui-vaaka-ristitasaus-" (name ristitasaus))
                         luokka)
               :data-cy data-cy}]
    lapset))

(defn sailio
  "Rajaa sivusisällön leveyden ja vaakasuuntaisen sisäreunan nimettyjen tokenien avulla.

  Kun `keskita?` on tosi, säiliö keskitetään vaakasuunnassa. Oletuksena se ei aseta marginaaleja."
  [{:keys [data-cy luokka leveys sisareuna keskita?]
    :or {leveys :suuri sisareuna :keski keskita? false}} & sisalto]
  {:pre [(boolean? keskita?)]}
  (into [:div {:class (luokat "ui-sailio"
                         (sanasto/luokat "ui-sailio-leveys" :sivuleveys leveys)
                         (sanasto/luokat "ui-sailio-sisareuna" :vali sisareuna)
                         (when keskita? "ui-sailio-keskita")
                         luokka)
               :data-cy data-cy}]
    sisalto))

(defn osio
  "Otsikollinen, semanttinen sisältöalue. Käyttöpaikka antaa vakaan id:n."
  [{:keys [id otsikko otsikkotaso vali data-cy luokka]
    :or {otsikkotaso 2 vali :keski}} & sisalto]
  {:pre [(and (string? id) (not (str/blank? id)))
         (some? otsikko)
         (and (integer? otsikkotaso) (<= 1 otsikkotaso 6))]}
  (let [otsikko-id (str id "-otsikko")
        otsikkotagi (keyword (str "h" otsikkotaso))]
    [:section {:id id
               :class (luokat "ui-osio" (sanasto/luokat :vali vali) luokka)
               :aria-labelledby otsikko-id
               :data-cy (or data-cy id)}
     [otsikkotagi {:id otsikko-id :class "ui-osio-otsikko"} otsikko]
     (when (seq sisalto)
       (into [:div {:class "ui-osio-sisalto"}] sisalto))]))

(defn ruudukko
  "Responsiivinen 1–6-palstainen grid, joka tukee nimettyjä epäsymmetrisiä jakoja."
  [{:keys [data-cy luokka palstoja vali]
    :or {palstoja 2 vali :keski}
    :as asetukset} & lapset]
  {:pre [(and (integer? palstoja) (<= 1 palstoja 6))]}
  (into [:div {:class (luokat "ui-ruudukko"
                         (str "ui-ruudukko-palstoja-" palstoja)
                         (sanasto/luokat {:jako :ruudukkojako} asetukset)
                         (sanasto/luokat :vali vali)
                         luokka)
               :data-cy data-cy}]
    lapset))

(defn merkki
  "Tekstimuotoinen tila- tai päätösmerkki jaetulla pintasävyllä."
  [{:keys [id teksti data-cy luokka] :as asetukset}]
  {:pre [(and (string? id) (not (str/blank? id)))
         (and (string? teksti) (not (str/blank? teksti)))]}
  [:span {:id id
          :class (luokat "ui-merkki"
                    (sanasto/luokat {:savy :savy :muoto :merkkimuoto} asetukset)
                    luokka)
          :data-cy (or data-cy id)}
   teksti])

(defn kortti
  "Kokoava sisältöalue otsakkeelle, sisällölle, valinnaiselle toiminnolle ja alatunnisteelle.

  Avattava kortti on kontrolloitu: käyttöpaikka omistaa `:auki?`-tilan ja saa uuden arvon
  `:vaihda-fn`-callbackilta."
  [{:keys [id otsikko otsikkotaso kuvaus toiminto alatunniste data-cy luokka koko
           avattava? auki? vaihda-fn reuna merkki-sijainti]
    merkki-asetukset :merkki
    :or {koko :oletus
         otsikkotaso 3
         avattava? false
         reuna :ei
         merkki-sijainti :oikealle} :as asetukset} & sisalto]
  {:pre [(and (string? id) (not (str/blank? id)))
         (and (integer? otsikkotaso) (<= 1 otsikkotaso 6))
         (kortti-koot koko)
         (boolean? avattava?)
         (kortti-merkki-sijainnit merkki-sijainti)
         (or (nil? merkki-asetukset)
             (and (map? merkki-asetukset)
                  (every? kortti-merkki-avaimet (keys merkki-asetukset))
                  (string? (:teksti merkki-asetukset))))
         (or (not avattava?)
             (and (some? otsikko)
                  (boolean? auki?)
                  (fn? vaihda-fn)))]}
  (let [otsikko-id (when otsikko (str id "-otsikko"))
        otsikkotagi (keyword (str "h" otsikkotaso))
        avauspainike-id (when avattava? (str id "-avauspainike"))
        sisalto-id (str id "-sisalto")
        data-cy-avaus (when avattava? (str (or data-cy id) "-avauspainike"))
        merkki-otsikon-jalkeen? (and merkki-asetukset
                                     otsikko
                                     (= :otsikon-jalkeen merkki-sijainti))
        merkki-elementti (when merkki-asetukset
                           [merkki (merge {:id (str id "-merkki")
                                           :data-cy (str (or data-cy id) "-merkki")}
                                     merkki-asetukset)])
        otsikko-elementti (when otsikko
                            [otsikkotagi {:id otsikko-id :class "ui-kortti-otsikko"}
                             (if avattava?
                               [:button {:id avauspainike-id
                                         :type "button"
                                         :class "ui-kortti-avauspainike"
                                         :aria-expanded auki?
                                         :aria-controls sisalto-id
                                         :data-cy data-cy-avaus
                                         :on-click (fn [_] (vaihda-fn (not auki?)))}
                                [:span {:class "ui-kortti-avausikoni"
                                        :aria-hidden true}
                                 [:img {:class "ui-kortti-avausikoni-kuva"
                                        :src (str "images/harja-icons/navigation/"
                                               (if auki? "up" "down")
                                               ".svg")
                                        :alt ""
                                        :aria-hidden true}]]
                                otsikko]
                               otsikko)])]
    [:article {:id id
               :class (luokat "ui-kortti"
                         (sanasto/luokat {:savy :savy} asetukset)
                         (sanasto/luokat "ui-kortti-reuna" :savy reuna)
                         (when (= :pieni koko) "ui-kortti-pieni")
                         (when avattava? "ui-kortti-avattava")
                         (when avattava? (if auki? "ui-kortti-auki" "ui-kortti-kiinni"))
                         (when merkki-otsikon-jalkeen? "ui-kortti-merkki-otsikon-jalkeen")
                         luokka)
               :aria-labelledby otsikko-id
               :data-cy (or data-cy id)}
     (when (or otsikko kuvaus toiminto merkki-asetukset)
       [:header {:class "ui-kortti-otsake"}
        [:div {:class "ui-kortti-otsake-sisalto"}
         (if merkki-otsikon-jalkeen?
           [:div {:class "ui-kortti-otsikkorivi"}
            otsikko-elementti
            merkki-elementti]
           otsikko-elementti)
         (when kuvaus
           [:p {:class "ui-kortti-kuvaus"} kuvaus])]
        (when (or toiminto (and merkki-asetukset (not merkki-otsikon-jalkeen?)))
          [:div {:class "ui-kortti-toiminto"}
           (when-not merkki-otsikon-jalkeen?
             merkki-elementti)
           toiminto])])
     (into [:div {:id sisalto-id
                  :class "ui-kortti-sisalto"
                  :hidden (and avattava? (not auki?))}]
       sisalto)
     (when alatunniste
       [:footer {:class "ui-kortti-alatunniste"} alatunniste])]))

(defn tietolista
  "Semanttinen otsikko-arvo-lista. Vain nil-arvoiset rivit jätetään pois."
  [{:keys [rivit data-cy luokka otsikkoleveys tiivis? viivat?]
    :or {otsikkoleveys :keski tiivis? false viivat? true}
    :as asetukset}]
  {:pre [(vector? rivit)
         (every? #(and (map? %)
                       (contains? % :otsikko)
                       (some? (:otsikko %))
                       (contains? % :arvo)
                       (tietolista-sisennykset (:sisennys % :ei))
                       (boolean? (:korostettu? % false)))
           rivit)
         (tietolista-otsikkoleveydet otsikkoleveys)
         (boolean? tiivis?)
         (boolean? viivat?)]}
  (into [:dl {:class (luokat "ui-tietolista"
                       (str "ui-tietolista-otsikkoleveys-" (name otsikkoleveys))
                       (sanasto/luokat {:arvojen-tasaus :tekstintasaus} asetukset)
                       (when tiivis? "ui-tietolista-tiivis")
                       (when-not viivat? "ui-tietolista-ilman-viivoja")
                       luokka)
              :data-cy data-cy}]
    (mapcat
      (fn [indeksi {:keys [otsikko arvo sisennys korostettu?]
                    :or {sisennys :ei korostettu? false}}]
        (when (some? arvo)
          (let [riviluokat (luokat
                             (when (not= :ei sisennys)
                               (str "ui-tietolista-rivi-sisennys-" (name sisennys)))
                             (when korostettu? "ui-tietolista-rivi-korostettu"))]
            [^{:key (str "otsikko-" indeksi)}
             [:dt {:class (luokat "ui-tietolista-otsikko" riviluokat)} otsikko]
             ^{:key (str "arvo-" indeksi)}
             [:dd {:class (luokat "ui-tietolista-arvo" riviluokat)} arvo]])))
      (range)
      rivit)))

(defn suodatinrivi
  "Rivittyvä rivi suodattimille."
  [{:keys [data-cy luokka]} & suodattimet]
  (into [:div {:class (luokat "ui-suodatinrivi" luokka)
               :data-cy data-cy}]
    suodattimet))

(defn suodatin
  "Suodattimen label ja kenttä. Otsikko on valinnainen, esim. checkboxilla label on kentän oma.

  Kenttä on hiccup tai funktio, joka saa `{:id ...}`."
  [{:keys [otsikko id data-cy luokka] :as asetukset} kentta]
  [:div {:class (luokat "ui-suodatin"
                  (sanasto/luokat {:leveys :kenttaleveys} asetukset)
                  (when-not otsikko "ui-suodatin-ilman-otsikkoa")
                  luokka)
         :data-cy (or data-cy id)}
   (when otsikko
     [:label {:for id} otsikko])
   (kentan-sisalto kentta {:id id})])

(defn kenttaryhma
  "Ryhmittelee labelin, kentän sekä valinnaisen ohjeen ja virheen.

  Kenttä on hiccup tai funktio, joka saa attribuutit `:id`, `:aria-describedby`, `:aria-invalid`,
  `:aria-required` ja `:disabled?`. Kentän pitää käyttää annettua id:tä, jotta label ja ohje
  yhdistyvät siihen. Arvo ei kuulu callback-sopimukseen: kenttä käyttää käyttöpaikan omaa arvoa
  tai callbackia."
  [{:keys [otsikko id ohje virhe pakollinen? data-cy luokka] :as asetukset} kentta]
  [:div {:class (luokat "ui-kenttaryhma"
                  (sanasto/luokat {:leveys :kenttaleveys} asetukset)
                  luokka)
         :data-cy (or data-cy id)}
   [:label {:for id} (otsikko-ja-pakollisuus otsikko pakollinen?)]
   (kentan-sisalto kentta (kentan-attribuutit asetukset))
   (when ohje
     [:p.ui-ohje {:id (str id "-ohje")} ohje])
   (when virhe
     [:p.ui-virhe {:id (str id "-virhe") :role "alert"} virhe])])

(defn toimintoryhma
  "Ryhmittelee käyttöpaikan toimintopainikkeet."
  [{:keys [data-cy luokka]} & toiminnot]
  (into [:div {:class (luokat "ui-toimintoryhma" luokka)
               :data-cy data-cy}]
    toiminnot))

(defn tilaviesti
  "Lataus-, onnistumis- tai virhetila käyttöpaikan antamalla viestillä.

  Säiliö renderöidään aina, jotta ruudunlukija huomaa viestin muuttumisen. Tyhjä viesti ei näy."
  [{:keys [tila viesti data-cy luokka]}]
  {:pre [(contains? tilaviestin-roolit tila)]}
  [:p {:class (luokat "ui-tilaviesti" (str "ui-tilaviesti-" (name tila)) luokka)
       :role (tilaviestin-roolit tila)
       :data-cy data-cy}
   viesti])
