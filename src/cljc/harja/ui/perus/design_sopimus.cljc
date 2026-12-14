(ns harja.ui.perus.design-sopimus
  "JSON-design-dokumentin deterministinen validointi ja JSON <-> EDN -whitelist-muunnos.

  Katalogi (julkaisu) johdetaan kanonisesta datasta: tokenit.cljc, sanasto.cljc ja rekisterin
  `:design-sopimus`-merkinnät. Tämä nimiavaruus on auktoritatiivinen runtime-validaattori;
  generoitu JSON Schema on ulkoisten työkalujen sopimus, ja sen kattamattomat ehdot on lueteltu
  `skeeman-kattamattomat-ehdot`-vakiossa.

  Validointivaiheet (kaskadi; vaihe ajetaan vain, jos edellinen on virheetön):
  koko -> syvyys -> JSON-syntaksi -> versio -> duplikaattiavaimet ja solmumäärä -> rakenne
  -> semantiikka. Versio tarkistetaan vasta parsinnan jälkeen, koska se luetaan dokumentista;
  parsintaa suojaavat koko- ja syvyysraja ajetaan sitä ennen."
  (:require [clojure.set :as set]
            [clojure.string :as str]
            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.simulaattori :as simulaattori]
            [harja.ui.perus.tokenit :as tokenit]
            #?(:clj [cheshire.core :as json])))

(def rajat
  "Syöterajat. Syvyys on JSON-rakenteen sisäkkäisyys (yksi solmu kuluttaa kolme tasoa:
  olio, `lapset`-taulukko, olio), ei solmujen määrä."
  {:tavut (* 256 1024)
   :solmut 500
   :syvyys 32})

(def data-cy-kuvio "^[a-z][a-z0-9-]{0,63}$")

(def skeeman-kattamattomat-ehdot
  "Ehdot, jotka vain runtime-validaattori tarkistaa."
  [:duplikaattiavaimet "JSON Schema ei tunnista toistuvia avaimia."
   :syotteen-koko "Tavukoko ja solmumäärä rajataan ennen parsintaa/rekursiota."
   :vanhempi-lapsi-suhde "Sallitut vanhemmat tarkistetaan puun kontekstissa."
   :simulaattorin-saannot "Simulaattorin säännöt (esim. slotit) ajetaan muunnetulle EDN-puulle."])

;; ---------------------------------------------------------------------------
;; Katalogi

(def ^:private viennin-sanastot
  "Sanastot, joiden sidonta on viety. Arvot rajataan komponenttikohtaisesti."
  [:vali :sisennys :savy])

(defn- avain-nimeksi [x] (if (keyword? x) (name x) (str x)))

(defn- vietavat-komponentit []
  (filter :design-sopimus rekisteri/komponentit))

(defn- asetuksen-arvot
  "Asetuksen sallitut arvot: sanaston arvot, rajattuna rekisterimerkinnän `:arvot`-joukolla."
  [komponentti avain]
  (let [sanasto-id (get-in komponentti [:sanastot avain])
        sanaston-arvot (get-in sanasto/sanastot [sanasto-id :arvot])
        rajaus (get-in komponentti [:design-sopimus :asetukset avain :arvot])
        arvot (if rajaus (set/intersection sanaston-arvot rajaus) sanaston-arvot)
        jarjestys (get-in sanasto/sanastot [sanasto-id :jarjestys])]
    (mapv name (if jarjestys
                 (filter arvot jarjestys)
                 (sort-by name arvot)))))

(defn- viedyt-vanhemmat [komponentti viedyt]
  (vec (sort (map name (filter (into #{:sivu} viedyt) (:sallitut-vanhemmat komponentti))))))

(defn- tokenit-katalogiin []
  (merge
    (into (sorted-map)
          (for [[id {:keys [tyyppi arvo yksikko]}] tokenit/primitiivit]
            [(name id) (cond-> {"tyyppi" (name tyyppi) "arvo" arvo}
                         yksikko (assoc "yksikko" (name yksikko)))]))
    (into (sorted-map)
          (for [[id {:keys [tyyppi viittaus]}] tokenit/semanttiset]
            [(name id) {"tyyppi" (name tyyppi) "viittaus" (name viittaus)}]))))

(defn- sanastot-katalogiin []
  (into (sorted-map)
        (for [id viennin-sanastot
              :let [{:keys [arvot jarjestys oletus sidonnat]} (get sanasto/sanastot id)]]
          [(name id)
           (cond-> {"arvot" (mapv name (or jarjestys (sort-by name arvot)))
                    "oletus" (name oletus)}
             (seq sidonnat)
             (assoc "sidonnat"
                    (into (sorted-map)
                          (for [[arvo sidonta] sidonnat]
                            [(name arvo)
                             (if (map? sidonta)
                               (into (sorted-map) (for [[osa token] sidonta] [(name osa) (name token)]))
                               (name sidonta))]))))])))

(defn- komponentit-katalogiin []
  (let [viedyt (map :id (vietavat-komponentit))]
    (vec
      (for [{:keys [id sanastot design-sopimus] :as komponentti} (sort-by :id (vietavat-komponentit))]
        {"id" (name id)
         "sallitutVanhemmat" (viedyt-vanhemmat komponentti viedyt)
         "asetukset"
         (into (sorted-map)
               (for [avain (keys (:asetukset design-sopimus))]
                 [(name avain)
                  (if (contains? sanastot avain)
                    {"tyyppi" "sanasto"
                     "sanasto" (name (get sanastot avain))
                     "arvot" (asetuksen-arvot komponentti avain)}
                    {"tyyppi" "merkkijono" "kuvio" data-cy-kuvio})]))}))))

(defn katalogi
  "Julkaisun sisältö JSON-yhteensopivana datana (avaimet merkkijonoja, avainjärjestys vakaa)."
  []
  (sorted-map
    "formaattiversio" tokenit/formaattiversio
    "julkaisuversio" tokenit/julkaisuversio
    "tokenit" (tokenit-katalogiin)
    "sanastot" (sanastot-katalogiin)
    "komponentit" (komponentit-katalogiin)))

(defn- komponentti-ja-asetukset
  "{komponentin-id {asetuksen-nimi asetuskuvaus}} katalogista."
  [katalogi]
  (into {} (for [k (get katalogi "komponentit")]
             [(get k "id") k])))

;; ---------------------------------------------------------------------------
;; Syötteen rajat ja skanneri

(defn- tavumaara [teksti]
  #?(:clj (alength (.getBytes ^String teksti "UTF-8"))
     :cljs (.-length (.encode (js/TextEncoder.) teksti))))

(defn- pointer-segmentti [s]
  (-> (str s) (str/replace "~" "~0") (str/replace "/" "~1")))

(defn json-pointer [segmentit]
  (apply str (map #(str "/" (pointer-segmentti %)) segmentit)))

(defn- pura-escape
  "Purkaa JSON-merkkijonon escape-sekvenssit niin, että \\u0061 ja a ovat sama avain."
  [raaka]
  (if-not (str/includes? raaka "\\")
    raaka
    (str/replace raaka #"\\(u[0-9a-fA-F]{4}|.)"
                 (fn [[_ k]]
                   (case (first k)
                     \u (let [koodi (#?(:clj Integer/parseInt :cljs js/parseInt) (subs k 1) 16)]
                          (str (#?(:clj char :cljs js/String.fromCharCode) koodi)))
                     \b "\b" \f "\f" \n "\n" \r "\r" \t "\t"
                     k)))))

(defn- skannaa
  "Yksi läpikäynti: suurin syvyys ja duplikaattiavaimet. Ei validoi syntaksia; rikkinäinen
  syöte ei kaada skanneria, vaan parseri raportoi sen. Palauttaa
  {:syvyys n :duplikaatit [segmentit ...]}."
  [teksti]
  (let [n (count teksti)]
    (loop [i 0
           pino []
           syvyys 0
           duplikaatit []]
      (if (>= i n)
        {:syvyys syvyys :duplikaatit duplikaatit}
        (let [c (nth teksti i)]
          (case c
            \" (let [loppu (loop [j (inc i)]
                             (cond (>= j n) n
                                   (= \\ (nth teksti j)) (recur (+ j 2))
                                   (= \" (nth teksti j)) j
                                   :else (recur (inc j))))
                     teksti-sisalto (subs teksti (inc i) (min loppu n))
                     kehys (peek pino)
                     avain? (and kehys (= :olio (:tyyppi kehys)) (:odota-avain? kehys))]
                 (if avain?
                   (let [avain (pura-escape teksti-sisalto)
                         duplikaatti? (contains? (:avaimet kehys) avain)
                         kehys' (-> kehys
                                    (update :avaimet conj avain)
                                    (assoc :odota-avain? false :nykyinen avain))]
                     (recur (inc loppu) (conj (pop pino) kehys') syvyys
                            (if duplikaatti?
                              (conj duplikaatit (vec (map :segmentti (rest pino))))
                              duplikaatit)))
                   (recur (inc loppu) pino syvyys duplikaatit)))
            \{ (let [vanhempi (peek pino)
                     segmentti (when vanhempi (if (= :olio (:tyyppi vanhempi)) (:nykyinen vanhempi) (:indeksi vanhempi)))
                     pino' (conj pino {:tyyppi :olio :avaimet #{} :odota-avain? true :segmentti segmentti})]
                 (recur (inc i) pino' (max syvyys (count pino')) duplikaatit))
            \[ (let [vanhempi (peek pino)
                     segmentti (when vanhempi (if (= :olio (:tyyppi vanhempi)) (:nykyinen vanhempi) (:indeksi vanhempi)))
                     pino' (conj pino {:tyyppi :taulukko :indeksi 0 :segmentti segmentti})]
                 (recur (inc i) pino' (max syvyys (count pino')) duplikaatit))
            (\} \]) (recur (inc i) (if (seq pino) (pop pino) pino) syvyys duplikaatit)
            \, (let [kehys (peek pino)]
                 (recur (inc i)
                        (cond
                          (nil? kehys) pino
                          (= :olio (:tyyppi kehys)) (conj (pop pino) (assoc kehys :odota-avain? true))
                          :else (conj (pop pino) (update kehys :indeksi inc)))
                        syvyys duplikaatit))
            (recur (inc i) pino syvyys duplikaatit)))))))

;; ---------------------------------------------------------------------------
;; Virheet

(defn- virhe
  ([koodi segmentit viesti korjaus]
   {:koodi koodi :segmentit (vec segmentit) :viesti viesti :korjaus korjaus :vakavuus :virhe}))

(defn- vertaa-segmentteja [a b]
  (cond
    (and (number? a) (number? b)) (compare a b)
    (number? a) -1
    (number? b) 1
    :else (compare (str a) (str b))))

(defn- vertaa-polkuja [a b]
  (loop [a a b b]
    (cond
      (and (empty? a) (empty? b)) 0
      (empty? a) -1
      (empty? b) 1
      :else (let [c (vertaa-segmentteja (first a) (first b))]
              (if (zero? c) (recur (rest a) (rest b)) c)))))

(defn- viimeistele
  "Järjestää virheet (polku segmenteittäin, sitten koodi), poistaa täsmälleen samat (koodi, polku)
  ja lisää JSON Pointer -polun."
  [virheet]
  (->> virheet
       (sort (fn [a b]
               (let [c (vertaa-polkuja (:segmentit a) (:segmentit b))]
                 (if (zero? c) (compare (name (:koodi a)) (name (:koodi b))) c))))
       (reduce (fn [{:keys [nahdyt tulos]} v]
                 (let [avain [(:koodi v) (:segmentit v)]]
                   (if (contains? nahdyt avain)
                     {:nahdyt nahdyt :tulos tulos}
                     {:nahdyt (conj nahdyt avain) :tulos (conj tulos v)})))
               {:nahdyt #{} :tulos []})
       :tulos
       (mapv (fn [v] (-> v
                         (assoc :polku (json-pointer (:segmentit v)))
                         (dissoc :segmentit))))))

;; ---------------------------------------------------------------------------
;; Rakenne ja semantiikka

(defn- parsi [teksti]
  ;; parse-string lukee vain ensimmäisen arvon; parsed-seq paljastaa perässä olevan sisällön,
  ;; jolloin JVM hylkää saman syötteen kuin selaimen JSON.parse.
  #?(:clj (let [arvot (doall (json/parsed-seq (java.io.StringReader. teksti) false))]
            (if (= 1 (count arvot))
              (first arvot)
              (throw (ex-info "JSON-syöte ei ole yksi arvo" {}))))
     :cljs (js->clj (js/JSON.parse teksti))))

(defn- solmumaara
  "Laskee puun solmut iteratiivisesti. Syvyys on jo rajattu, mutta leveyttä ei rekursoida."
  [puu]
  (loop [jono (if (sequential? puu) (vec puu) [])
         n 0]
    (if (empty? jono)
      n
      (let [solmu (peek jono)
            jono (pop jono)]
        (if (map? solmu)
          (recur (let [lapset (get solmu "lapset")]
                   (if (sequential? lapset) (into jono lapset) jono))
                 (inc n))
          (recur jono (inc n)))))))

(def ^:private vapaa-mitta-kuvio #"^\s*-?\d+(\.\d+)?\s*(rem|px|em|%|pt|vh|vw)?\s*$")

(defn- tyyppinimi [x]
  (cond (map? x) "olio" (sequential? x) "taulukko" (string? x) "merkkijono"
        (nil? x) "null" (boolean? x) "totuusarvo" (number? x) "luku" :else "tuntematon"))

(defn- asetuksen-virheet [katalogin-komponentti polku asetukset]
  (if-not (map? asetukset)
    [(virhe :vaara-tyyppi polku
            (str "asetukset pitää olla olio, saatiin " (tyyppinimi asetukset))
            "Anna asetukset JSON-oliona.")]
    (let [sallitut (get katalogin-komponentti "asetukset")]
      (for [[avain arvo] asetukset
            :let [p (conj polku avain)
                  maaritys (get sallitut avain)]
            v (cond
                (nil? maaritys)
                [(virhe :tuntematon-asetus p
                        (str "asetus " avain " ei ole sallittu komponentilla "
                             (get katalogin-komponentti "id"))
                        (str "Käytä vain: " (str/join ", " (keys sallitut))))]

                (not (string? arvo))
                [(virhe :vaara-tyyppi p
                        (str "asetuksen " avain " arvo pitää olla merkkijono, saatiin " (tyyppinimi arvo))
                        "Anna arvo merkkijonona.")]

                (= "sanasto" (get maaritys "tyyppi"))
                (when-not (some #{arvo} (get maaritys "arvot"))
                  [(if (re-matches vapaa-mitta-kuvio arvo)
                     (virhe :vapaa-mitta p
                            (str "vapaa mitta " (pr-str arvo) " ei ole sallittu; käytä nimettyä arvoa")
                            (str "Valitse yksi: " (str/join ", " (get maaritys "arvot"))
                                 ". Uutta arvoa ehdotetaan muutosehdotuksella, ei dokumentissa."))
                     (virhe :tuntematon-arvo p
                            (str "asetuksen " avain " arvo " (pr-str arvo) " ei ole sallittu")
                            (str "Valitse yksi: " (str/join ", " (get maaritys "arvot")))))])

                :else
                (when-not (re-matches (re-pattern data-cy-kuvio) arvo)
                  [(virhe :virheellinen-data-cy p
                          (str "data-cy " (pr-str arvo) " ei vastaa kuviota " data-cy-kuvio)
                          "Käytä pieniä kirjaimia, numeroita ja väliviivoja; alku on kirjain.")]))]
        v))))

(defn- solmun-rakennevirheet
  "Rakennevirheet yhdelle solmulle ja sen lapsille. Tuottaa myös listan (polku komponentti)
  semantiikkavaihetta varten."
  [komponentit solmu polku]
  (cond
    (not (map? solmu))
    [(virhe :vaara-tyyppi polku (str "solmun pitää olla olio, saatiin " (tyyppinimi solmu))
            "Anna solmu oliona, jossa on komponentti.")]
    :else
    (let [tuntemattomat (remove #{"komponentti" "asetukset" "lapset"} (keys solmu))
          id (get solmu "komponentti")
          kuvaus (get komponentit id)
          lapset (get solmu "lapset")]
      (concat
        (for [avain (sort tuntemattomat)]
          (virhe :tuntematon-kentta (conj polku avain)
                 (str "solmun kenttä " avain " ei ole sallittu")
                 "Sallitut kentät: komponentti, asetukset, lapset."))
        (cond
          (not (contains? solmu "komponentti"))
          [(virhe :puuttuva-kentta (conj polku "komponentti") "solmulta puuttuu komponentti"
                  "Lisää kenttä komponentti.")]
          (not (string? id))
          [(virhe :vaara-tyyppi (conj polku "komponentti") "komponentin pitää olla merkkijono"
                  "Anna komponentin tunnus merkkijonona.")]
          (nil? kuvaus)
          [(virhe :tuntematon-komponentti (conj polku "komponentti")
                  (str "komponentti " (pr-str id) " ei ole viety")
                  (str "Käytä vain: " (str/join ", " (sort (keys komponentit)))))])
        (when (contains? solmu "asetukset")
          (if kuvaus
            (asetuksen-virheet kuvaus (conj polku "asetukset") (get solmu "asetukset"))
            (when-not (map? (get solmu "asetukset"))
              [(virhe :vaara-tyyppi (conj polku "asetukset") "asetukset pitää olla olio"
                      "Anna asetukset JSON-oliona.")])))
        (when (contains? solmu "lapset")
          (if (sequential? lapset)
            (mapcat (fn [i lapsi] (solmun-rakennevirheet komponentit lapsi (conj polku "lapset" i)))
                    (range) lapset)
            [(virhe :vaara-tyyppi (conj polku "lapset")
                    (str "lapset pitää olla taulukko, saatiin " (tyyppinimi lapset))
                    "Anna lapset taulukkona.")]))))))

(defn- rakennevirheet [komponentit dokumentti]
  (let [tuntemattomat (remove #{"formaattiversio" "julkaisuversio" "puu"} (keys dokumentti))
        puu (get dokumentti "puu")]
    (concat
      (for [avain (sort tuntemattomat)]
        (virhe :tuntematon-kentta [avain] (str "kenttä " avain " ei ole sallittu")
               "Sallitut kentät: formaattiversio, julkaisuversio, puu."))
      (cond
        (not (contains? dokumentti "puu"))
        [(virhe :puuttuva-kentta ["puu"] "dokumentilta puuttuu puu" "Lisää kenttä puu.")]
        (not (sequential? puu))
        [(virhe :vaara-tyyppi ["puu"] "puu pitää olla taulukko" "Anna puu taulukkona solmuja.")]
        :else
        (mapcat (fn [i solmu] (solmun-rakennevirheet komponentit solmu ["puu" i]))
                (range) puu)))))

(defn- semantiikkavirheet
  "Vanhempi-lapsi-suhteet katalogin viedyistä vanhemmista."
  [komponentit puu]
  (letfn [(kay [solmu vanhempi polku]
            (when (map? solmu)
              (let [id (get solmu "komponentti")
                    kuvaus (get komponentit id)
                    sallitut (set (get kuvaus "sallitutVanhemmat"))]
                (concat
                  (when (and kuvaus (not (contains? sallitut vanhempi)))
                    [(virhe :vanhempi-ei-sallittu (conj polku "komponentti")
                            (str id ": vanhempi " vanhempi " ei ole sallittu")
                            (str "Sallitut vanhemmat: " (str/join ", " (sort sallitut))))])
                  (when (sequential? (get solmu "lapset"))
                    (mapcat (fn [i lapsi] (kay lapsi id (conj polku "lapset" i)))
                            (range) (get solmu "lapset")))))))]
    (mapcat (fn [i solmu] (kay solmu "sivu" ["puu" i])) (range) puu)))

;; ---------------------------------------------------------------------------
;; JSON <-> EDN

(defn- sanastoarvot-avaimeksi [asetukset]
  (into {}
        (for [[avain arvo] asetukset]
          [(keyword avain) (if (contains? #{"vali" "sisennys" "savy"} avain) (keyword arvo) arvo)])))

(defn json->edn
  "Whitelist-muunnos validoidusta JSON-datasta (merkkijonoavaimet) EDN-puuksi. Vain tunnetut
  kentät ja sanastoarvot muunnetaan keywordeiksi; `data-cy` pysyy merkkijonona. Lasten järjestys säilyy."
  [puu]
  (mapv (fn kay [solmu]
          (cond-> {:komponentti (keyword (get solmu "komponentti"))}
            (contains? solmu "asetukset") (assoc :asetukset (sanastoarvot-avaimeksi (get solmu "asetukset")))
            (contains? solmu "lapset") (assoc :lapset (mapv kay (get solmu "lapset")))))
        puu))

(defn edn->json
  "EDN-puu JSON-dataksi (käänteinen whitelist). Joukkoja ei tuoteta; asetusavaimet järjestetään."
  [puu]
  (mapv (fn kay [{:keys [komponentti asetukset lapset] :as solmu}]
          (cond-> (sorted-map "komponentti" (name komponentti))
            (contains? solmu :asetukset)
            (assoc "asetukset" (into (sorted-map)
                                     (for [[avain arvo] asetukset]
                                       [(name avain) (if (keyword? arvo) (name arvo) arvo)])))
            (contains? solmu :lapset) (assoc "lapset" (mapv kay lapset))))
        puu))

(defn- simulaattorivirheet [puu]
  (for [{:keys [koodi polku viesti]} (simulaattori/koneelliset-virheet (json->edn puu))]
    {:koodi :simulaattori-saanto
     :simulaattorin-koodi koodi
     :segmentit (into ["puu"] polku)
     :viesti viesti
     :korjaus "Korjaa dokumentti simulaattorin säännön mukaiseksi."
     :vakavuus :virhe}))

;; ---------------------------------------------------------------------------
;; Julkinen validointi

(defn- yksi-virhe [koodi viesti korjaus]
  (viimeistele [(virhe koodi [] viesti korjaus)]))

(defn tarkista
  "Validoi JSON-tekstin. Palauttaa {:virheet [...]} tai {:virheet [] :puu <EDN-puu> :json <data>}.
  Virhe: {:koodi :polku (JSON Pointer) :vakavuus :viesti :korjaus}."
  ([teksti] (tarkista (katalogi) teksti))
  ([katalogi teksti]
   (let [komponentit (komponentti-ja-asetukset katalogi)
         tulos (fn [virheet] {:virheet virheet})]
     (cond
       (not (string? teksti))
       (tulos (yksi-virhe :json-syntaksi "syötteen pitää olla teksti" "Anna JSON-teksti."))

       (> (tavumaara teksti) (:tavut rajat))
       (tulos (yksi-virhe :liian-iso
                          (str "syöte ylittää rajan " (:tavut rajat) " tavua")
                          "Pienennä dokumenttia."))

       :else
       (let [{:keys [syvyys duplikaatit]} (skannaa teksti)]
         (if (> syvyys (:syvyys rajat))
           (tulos (yksi-virhe :liian-syva
                              (str "JSON-rakenne ylittää syvyysrajan " (:syvyys rajat))
                              "Litistä rakennetta."))
           (let [parsittu (try {:ok (parsi teksti)}
                               (catch #?(:clj Exception :cljs :default) _ {:virhe true}))]
             (cond
               (:virhe parsittu)
               (tulos (yksi-virhe :json-syntaksi "JSON-syntaksi on virheellinen" "Korjaa JSON-syntaksi."))

               (not (map? (:ok parsittu)))
               (tulos (yksi-virhe :vaara-tyyppi "dokumentin juuren pitää olla olio"
                                  "Anna dokumentti JSON-oliona."))

               :else
               (let [dokumentti (:ok parsittu)
                     versiovirheet
                     (concat
                       (when (not= (get katalogi "formaattiversio") (get dokumentti "formaattiversio"))
                         [(virhe :tuntematon-formaattiversio ["formaattiversio"]
                                 (str "formaattiversio " (pr-str (get dokumentti "formaattiversio"))
                                      " ei ole tuettu")
                                 (str "Käytä versiota " (get katalogi "formaattiversio") ".")) ])
                       (when (not= (get katalogi "julkaisuversio") (get dokumentti "julkaisuversio"))
                         [(virhe :tuntematon-julkaisuversio ["julkaisuversio"]
                                 (str "julkaisuversio " (pr-str (get dokumentti "julkaisuversio"))
                                      " ei ole tuettu")
                                 (str "Käytä versiota " (get katalogi "julkaisuversio") ".")) ]))]
                 (cond
                   (seq versiovirheet) (tulos (viimeistele versiovirheet))

                   (or (seq duplikaatit) (> (solmumaara (get dokumentti "puu")) (:solmut rajat)))
                   (tulos (viimeistele
                            (concat
                              (for [segmentit duplikaatit]
                                (virhe :duplikaattiavain segmentit
                                       "olio sisältää saman avaimen useasti" "Poista toistuva avain."))
                              (when (> (solmumaara (get dokumentti "puu")) (:solmut rajat))
                                [(virhe :liian-monta-solmua ["puu"]
                                        (str "puu ylittää solmurajan " (:solmut rajat))
                                        "Pienennä puuta.")]))))

                   :else
                   (let [rakenne (viimeistele (rakennevirheet komponentit dokumentti))]
                     (if (seq rakenne)
                       (tulos rakenne)
                       (let [puu (get dokumentti "puu")
                             semantiikka (semantiikkavirheet komponentit puu)]
                         (if (seq semantiikka)
                           (tulos (viimeistele semantiikka))
                           (let [edn (json->edn puu)
                                 simu (simulaattorivirheet puu)]
                             (if (seq simu)
                               (tulos (viimeistele simu))
                               {:virheet [] :puu edn :json puu}))))))))))))))))

;; ---------------------------------------------------------------------------
;; Julkaisun lukitus (R4)

(defn lukituksen-virheet
  "Jos julkaisuversio on julkaistujen listassa, tuotosten tiivisteiden pitää täsmätä.
  Julkaisemattomat versiot ovat luonnoksia. `julkaistut`: {versio {:katalogi sha :skeema sha}}."
  [julkaistut julkaisuversio tiivisteet]
  (when-let [lukittu (get julkaistut julkaisuversio)]
    (when (not= lukittu (select-keys tiivisteet [:katalogi :skeema]))
      [(str "julkaistua versiota on muutettu: nosta julkaisuversio (" julkaisuversio ")")])))
