(ns harja.ui.perus.design-sopimus
  "JSON-design-dokumentin deterministinen validointi ja JSON <-> EDN -whitelist-muunnos.

  Katalogi (julkaisu) johdetaan kanonisesta datasta: tokenit.cljc, sanasto.cljc ja rekisterin
  `:design-sopimus`-merkinnät. Tämä nimiavaruus on auktoritatiivinen runtime-validaattori.
  Se tarkistaa myös syöterajat, duplikaattiavaimet, vanhempi–lapsi-suhteet ja simulaattorin säännöt.

  Validointivaiheet (kaskadi; vaihe ajetaan vain, jos edellinen on virheetön):
  koko -> syvyys -> JSON-syntaksi -> versio -> duplikaattiavaimet ja solmumäärä -> rakenne
  -> semantiikka. Versio tarkistetaan vasta parsinnan jälkeen, koska se luetaan dokumentista;
  parsintaa suojaavat koko- ja syvyysraja ajetaan sitä ennen."
  (:require [clojure.set :as set]
            [clojure.string :as str]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]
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

;; ---------------------------------------------------------------------------
;; Katalogi


(defn- avain-nimeksi [x] (if (keyword? x) (name x) (str x)))

(defn- vietavat-komponentit []
  (filter :design-sopimus rekisteri/komponentit))

(defn- kuvauksen-sanastot
  "Kuvauksen ja sen sisäkkäisten :avaimet- ja :alkio-kuvausten :sanasto-viittaukset."
  [kuvaus]
  (when (map? kuvaus)
    (concat (when-let [sanasto-id (:sanasto kuvaus)] [sanasto-id])
            (mapcat kuvauksen-sanastot (vals (:avaimet kuvaus)))
            (kuvauksen-sanastot (:alkio kuvaus)))))

(defn sanastojen-kayttosidonnat
  "Kaikki sanastot, joita komponentit käyttävät: :sanastot-kartan arvot ja asetusten sekä niiden
  sisäkkäisten :avaimet/:alkio-kuvausten :sanasto-viittaukset. Ei rajaudu design-tuettuihin komponentteihin."
  ([] (sanastojen-kayttosidonnat rekisteri/komponentit))
  ([komponentit]
   (set (for [komponentti komponentit
              sanasto-id (concat (vals (:sanastot komponentti))
                                 (mapcat kuvauksen-sanastot (vals (:asetukset komponentti))))]
          sanasto-id))))

(defn- sanasto-arvot
  "Sanaston sallitut arvot, rajattuna design-merkinnän `:arvot`-joukolla."
  [sanasto-id rajaus]
  (let [sanaston-arvot (get-in sanasto/sanastot [sanasto-id :arvot])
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

(defn sanastojen-kuvaus
  "Viety sanastokuvaus id-järjestyksessä. Sanaston arvot ovat järjestyksessä, oletus voi olla nil.
  `sidonnatPuuttuvat` listaa arvot, joille sidontaa ei ole; `tuntemattomatTokenit` listaa sidontojen
  tokenit, joita tokenikartassa ei ole. Raportti on johdettu datasta eikä käsin ylläpidetty lista."
  [sanastot tokenit ids]
  (into (sorted-map)
    (for [id ids
          :let [{:keys [arvot jarjestys oletus sidonnat omistaja]} (get sanastot id)
                jarjestetyt (vec (or jarjestys (sort-by name arvot)))
                sidonnat (or sidonnat {})
                sidotut (fn [sidonta] (if (map? sidonta) (vals sidonta) [sidonta]))]]
      [(name id)
       (cond-> {"omistaja" (some-> omistaja name)
                "arvot" (mapv name jarjestetyt)
                "oletus" (some-> oletus name)
                "sidonnatPuuttuvat" (vec (for [arvo jarjestetyt :when (not (contains? sidonnat arvo))]
                                           (name arvo)))
                "tuntemattomatTokenit" (vec (sort (distinct
                                                    (for [[_ sidonta] sidonnat
                                                          token (sidotut sidonta)
                                                          :when (not (contains? tokenit token))]
                                                      (name token)))))}
         (seq sidonnat)
         (assoc "sidonnat"
                (into (sorted-map)
                  (for [[arvo sidonta] sidonnat]
                    [(name arvo)
                     (if (map? sidonta)
                       (into (sorted-map) (for [[osa token] sidonta] [(name osa) (name token)]))
                       (name sidonta))]))))])))

(defn- sanastot-katalogiin []
  (sanastojen-kuvaus sanasto/sanastot
                     (merge tokenit/primitiivit tokenit/semanttiset)
                     (sort (sanastojen-kayttosidonnat))))

(defn json-kuvaus
  "Rekisterikuvauksen arvo JSON-yhteensopivaksi. Avainsanat muuttuvat merkkijonoiksi, joukot ja
  vektorit listoiksi (joukot järjestetään), kartat avaimineen merkkijonoiksi. Funktiot, atomit ja
  muut ei-JSON-arvot hylätään, jotta exportiin ei voi vuotaa suoritettavaa sisältöä."
  [arvo]
  (cond
    (keyword? arvo) (name arvo)
    (or (nil? arvo) (string? arvo) (number? arvo) (boolean? arvo)) arvo
    (map? arvo) (into (sorted-map)
                  (for [[k v] arvo]
                    [(if (keyword? k) (name k) (str k)) (json-kuvaus v)]))
    (set? arvo) (mapv json-kuvaus (sort-by str arvo))
    (sequential? arvo) (mapv json-kuvaus arvo)
    :else (throw (ex-info "Ei-JSON-arvo rekisterikuvauksessa" {:tyyppi (type arvo)}))))

(defn- kuvaus-jsonina [arvo] (json-kuvaus arvo))

(defn- komponentin-metadata [{:keys [id nimi ryhma luonne rooli suositus korvaa slotit tilat
                                     bootstrap-tila design-sopimus asetukset simulaattori-asetukset
                                     simulaattori-slotit sallitut-vanhemmat sanastot] :as komponentti}]
  (let [paatos (rekisteri/legacy-paatos komponentti)]
    (cond-> {"id" (name id)
             "nimi" nimi
             "ryhma" (kuvaus-jsonina ryhma)
             "luonne" (kuvaus-jsonina luonne)
             "rooli" (kuvaus-jsonina rooli)
             "suositus" (kuvaus-jsonina suositus)
             "legacyPaatos" (kuvaus-jsonina paatos)
             "bootstrapTila" (kuvaus-jsonina bootstrap-tila)
             "korvaa" (kuvaus-jsonina (vec korvaa))
             "slotit" (kuvaus-jsonina (or slotit #{}))
             "tilat" (kuvaus-jsonina (or tilat #{}))
             "tuotantoSallitutVanhemmat" (kuvaus-jsonina sallitut-vanhemmat)
             "sanastot" (kuvaus-jsonina (or sanastot {}))
             "tuotantoAsetukset" (kuvaus-jsonina (or asetukset {}))
             "simulaattoriAsetukset" (kuvaus-jsonina (or simulaattori-asetukset {}))
             "simulaattoriSlotit" (kuvaus-jsonina (or simulaattori-slotit {}))
             "designTuki" (boolean design-sopimus)}
      (not design-sopimus) (assoc "designRajaus" "design-sopimus-puuttuu"))))

(defn- katalogimaarays
  "Katalogin määritys rekisterin asetus- tai alkiokuvauksesta. Tyyppi, oletus ja pakollisuus tulevat
  rekisteristä. `sanasto-id` on sanaston tunnus (komponentin `:sanastot` tai kentän `:sanasto`).
  `design` on design-merkinnän kuvaus: `:arvot` rajaa sanaston arvoja, `:alkio` ja `:avaimet`
  valitsevat vektorin alkion sallitut kentät ja `:tyyppi :merkkijono` rajaa hiccup- ja muun
  tyypin JSON-merkkijonoksi. Design ei saa laajentaa rekisterin tyyppiä."
  [{:keys [tyyppi pakollinen? oletus] :as kuvaus} sanasto-id design avain]
  (let [rajaus (:tyyppi design)]
    (when (and rajaus (not (contains? #{:hiccup :muu} tyyppi)))
      (throw (ex-info "Design-tyyppirajaus sallitaan vain hiccup- ja muille asetuksille"
                      {:avain avain :tyyppi tyyppi})))
    (cond-> (cond
              (some? sanasto-id)
              {"tyyppi" "sanasto"
               "sanasto" (name sanasto-id)
               "oletus" (some-> (get-in sanasto/sanastot [sanasto-id :oletus]) name)
               "arvot" (sanasto-arvot sanasto-id (:arvot design))}
              (= :merkkijono rajaus) (cond-> {"tyyppi" "merkkijono" "oletus" oletus}
                                       (:nullable? design) (assoc "nullable" true))
              (= :vektori tyyppi)
              {"tyyppi" "vektori"
               "alkio" (katalogimaarays (or (:alkio kuvaus) (get-in design [:alkio :kuvaus])) nil (:alkio design) :alkio)}
              (= :keyword tyyppi)
              (cond-> {"tyyppi" "avain"}
                (:arvot kuvaus) (assoc "arvot" (vec (sort (map name (:arvot kuvaus))))))
              (= :map tyyppi)
              (cond-> {"tyyppi" "olio"
                       "avaimet" (into (sorted-map)
                                   (for [[avain-kentta kentan-design] (:avaimet design)
                                         :let [kentan-kuvaus (get-in kuvaus [:avaimet avain-kentta])]]
                                     [(name avain-kentta)
                                      (katalogimaarays kentan-kuvaus (:sanasto kentan-kuvaus)
                                                       kentan-design avain-kentta)]))}
                (:dynaamiset-avaimet design)
                (assoc "dynaamisetAvaimet"
                       {"sarakeAsetus" (get-in design [:dynaamiset-avaimet :sarakkeet])
                        "oletusTyyppi" (some-> (get-in design [:dynaamiset-avaimet :oletus-tyyppi]) name)
                        "tyypit" (into (sorted-map)
                           (for [[sarake-tyyppi json-tyyppi] (get-in design [:dynaamiset-avaimet :tyypit])]
                             [(name sarake-tyyppi) json-tyyppi]))}))
              (= :boolean tyyppi) {"tyyppi" "totuusarvo" "oletus" oletus}
              (= :numero tyyppi) {"tyyppi" "numero" "oletus" oletus}
              (= :data-cy avain) {"tyyppi" "merkkijono" "kuvio" data-cy-kuvio "oletus" oletus}
              :else {"tyyppi" "merkkijono" "oletus" oletus})
      pakollinen? (assoc "pakollinen" true))))

(defn- komponentit-katalogiin []
  (let [viedyt (map :id (vietavat-komponentit))]
    (vec
      (for [{:keys [id sanastot design-sopimus] :as komponentti} (sort-by :id rekisteri/komponentit)]
        (merge
          (komponentin-metadata komponentti)
          (if design-sopimus
            {"sallitutVanhemmat" (viedyt-vanhemmat komponentti viedyt)
             "asetukset"
             (into (sorted-map)
               (for [avain (keys (:asetukset design-sopimus))]
                 [(name avain) (katalogimaarays (get-in komponentti [:asetukset avain])
                                                (get-in komponentti [:sanastot avain])
                                                (get-in design-sopimus [:asetukset avain])
                                                avain)]))}
            {"sallitutVanhemmat" []
             "asetukset" {}}))))))

(def ^:private ei-serialisoitavat-tyypit
  {:funktio "funktio ei ole serialisoitavissa JSON-sopimukseen"
   :hiccup "Hiccup on renderöijän sisäinen esitys eikä kuulu JSON-sopimukseen"
   :atomi "atomi on renderöijän tila eikä kuulu JSON-sopimukseen"
   :muu "tyyppi :muu ei ole koneellisesti rajattavissa JSON-sopimukseen"})

(defn poissuljetut-asetukset
  "Rekisterikomponentin asetukset, joita design-sopimus ei voi viedä, koneellisine syineen.
  Syy johdetaan rekisterin :tyyppi-arvosta, ei erillisestä listasta. Palauttaa [avain syy] -parit."
  [komponentti]
  (for [[avain {:keys [tyyppi]}] (sort-by key (:asetukset komponentti))
        :let [syy (get ei-serialisoitavat-tyypit tyyppi)]
        :when syy]
    [avain syy]))

(defn katalogi
  "Julkaisun sisältö JSON-yhteensopivana datana (avaimet merkkijonoja, avainjärjestys vakaa)."
  []
  (sorted-map
    "formaattiversio" tokenit/formaattiversio
    "tokenit" (tokenit-katalogiin)
    "sanastot" (sanastot-katalogiin)
    "komponentit" (komponentit-katalogiin)))

(defn- komponentti-ja-asetukset
  "{komponentin-id {asetuksen-nimi asetuskuvaus}} katalogista."
  [katalogi]
  (into {} (for [k (get katalogi "komponentit")
                 :when (or (not (contains? k "designTuki"))
                         (true? (get k "designTuki")))]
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

(def ^:private json-tyypit
  "Katalogin asetustyyppi -> JSON-arvon tyyppitarkistus. Sanasto on JSON-merkkijono, joka
  muunnetaan keywordiksi vasta EDN-vaiheessa."
  {"merkkijono" string?
   "sanasto" string?
   "avain" string?
   "numero" number?
   "totuusarvo" boolean?
   "vektori" vector?
   "olio" map?})

(def ^:private yhteinen-tyyppi
  "Katalogin asetustyyppi -> yhteisen asetusvalidoinnin tyyppi."
  {"merkkijono" :merkkijono
   "sanasto" :merkkijono
   "avain" :merkkijono
   "numero" :numero
   "totuusarvo" :boolean
   "vektori" :vektori
   "olio" :map})

(defn- odotettu-tyyppi [maaritys]
  (case (get maaritys "tyyppi")
    "numero" "luku"
    "totuusarvo" "totuusarvo"
    "vektori" "taulukko"
    "olio" "olio"
    "merkkijono"))

(defn- kelpaa-tyyppi?
  "Arvo on katalogin asetustyypin mukainen. `null` kelpaa vain, jos asetus on `nullable`."
  [maaritys arvo]
  (if (nil? arvo)
    (true? (get maaritys "nullable"))
    (let [tarkistus (get json-tyypit (get maaritys "tyyppi"))]
      (boolean (and tarkistus (tarkistus arvo))))))

(defn- asetuksen-kuvaus
  "Katalogin asetusmäärityksestä yhteisen asetusvalidoinnin kuvaus. Katalogin kentät:
  `tyyppi` (merkkijono, sanasto, numero, totuusarvo, vektori, olio), `arvot` (sanasto),
  `alkio` (vektori), `avaimet` (olio), `pakollinen` (true), `pakollinenKun` (toisen
  totuusarvoasetuksen avain) ja `nullable` (true). Vektori ja olio kuvataan rekursiivisesti."
  [maaritys]
  (cond-> {:tyyppi (get yhteinen-tyyppi (get maaritys "tyyppi"))}
    (= "sanasto" (get maaritys "tyyppi")) (assoc :arvot (set (get maaritys "arvot")))
    (and (= "avain" (get maaritys "tyyppi")) (get maaritys "arvot"))
    (assoc :arvot (set (get maaritys "arvot")))
    (= "vektori" (get maaritys "tyyppi")) (assoc :alkio (asetuksen-kuvaus (get maaritys "alkio")))
    (= "olio" (get maaritys "tyyppi"))
    (assoc :avaimet (into {} (for [[avain kentta] (get maaritys "avaimet")]
                               [avain (asetuksen-kuvaus kentta)])))
    (and (= "olio" (get maaritys "tyyppi")) (get maaritys "dynaamisetAvaimet"))
    (assoc :dynaaminen? true)
    (true? (get maaritys "pakollinen")) (assoc :pakollinen? true)
    (get maaritys "pakollinenKun") (assoc :pakollinen-kun (get maaritys "pakollinenKun"))))

(defn- design-virhe
  "Yhteisen validoinnin virhe muutettuna design-dokumentin virheeksi. Vapaa mitta saa oman koodinsa,
  koska se on yleisin väärinkäyttö sanaston sijaan."
  [polku arvo {:keys [koodi viesti]}]
  (if (and (= :tuntematon-arvo koodi) (string? arvo) (re-matches vapaa-mitta-kuvio arvo))
    (virhe :vapaa-mitta polku
           (str "vapaa mitta " (pr-str arvo) " ei ole sallittu; käytä nimettyä arvoa")
           "Valitse nimetty arvo sanastosta. Uutta arvoa ehdotetaan muutosehdotuksella, ei dokumentissa.")
    (virhe koodi polku
           (str/replace viesti #"^[^:]+: " "")
           "Korjaa asetuksen arvo katalogin sallituksi.")))

(declare ^:private arvon-nullit)

(defn- sisaltyvat-nullit
  "Null-arvot vektorin alkioissa ja olion kentissä. Ylätason null on jo rakenteellinen virhe."
  [maaritys polku arvo]
  (cond
    (and (= "vektori" (get maaritys "tyyppi")) (sequential? arvo))
    (mapcat (fn [indeksi alkio] (arvon-nullit (get maaritys "alkio") (conj polku indeksi) alkio))
      (range) arvo)

    (and (= "olio" (get maaritys "tyyppi")) (map? arvo))
    (mapcat (fn [[avain kentan-arvo]]
              (when-let [kentan-maaritys (get-in maaritys ["avaimet" avain])]
                (arvon-nullit kentan-maaritys (conj polku avain) kentan-arvo)))
      arvo)

    :else []))

(defn- arvon-nullit [maaritys polku arvo]
  (if (and (nil? arvo) (not (true? (get maaritys "nullable"))))
    [(virhe :vaara-tyyppi polku
            (str "arvo pitää olla " (odotettu-tyyppi maaritys) ", saatiin null")
            "Anna arvo katalogin tyypin mukaisena JSON-arvona.")]
    (sisaltyvat-nullit maaritys polku arvo)))

(defn- nullin-kentta?
  "Sisäkkäisen kentän arvo on null-arvo (kenttä on annettu, arvo on null). Virheen raportoi
  `arvon-nullit`, joten yhteisen validoinnin puuttuu-virhe jää pois."
  [asetukset polku]
  (and (> (count polku) 1)
       (let [ylempi (get-in asetukset (butlast polku))
             avain (last polku)]
         (and (coll? ylempi)
              (contains? ylempi avain)
              (nil? (get ylempi avain))))))

(defn- dynaamisten-avainten-virheet
  "Olion dynaamisten avainten (esim. muokkausgridin rivin sarakeavaimet) arvot. Avaimen on oltava
  sisaruksen `sarakkeet`-vektorin sarakkeen nimi, ja arvon on vastattava sarakkeen tyyppiä."
  [sallitut polku asetukset]
  (let [dyn (get-in sallitut ["rivit" "alkio" "dynaamisetAvaimet"])
        rivit (get asetukset "rivit")
        sarakkeet (get asetukset (get dyn "sarakeAsetus"))
        kiinteat (get-in sallitut ["rivit" "alkio" "avaimet"])]
    (when (and dyn (sequential? rivit) (sequential? sarakkeet))
      (for [[i rivi] (map-indexed vector rivit)
            :when (map? rivi)
            [avain arvo] (sort-by (comp str key) rivi)
            :when (not (contains? kiinteat avain))
            :let [p (into (conj polku "rivit" i) [avain])
                  sarake (first (filter #(= avain (get % "nimi")) sarakkeet))
                  json-tyyppi (get (get dyn "tyypit") (or (get sarake "tyyppi") (get dyn "oletusTyyppi")))]
            v (cond
                (nil? sarake)
                [(virhe :tuntematon-arvo p
                        (str "rivin sarake " avain " ei ole sarakkeissa")
                        "Käytä vain sarakkeiden nimiä rivin avaimina.")]

                (nil? json-tyyppi)
                [(virhe :tuntematon-arvo p
                        (str "sarakkeen " avain " tyyppi ei ole sallittu")
                        "Käytä sarakkeen tyyppinä string, numero tai euro.")]

                (not (kelpaa-tyyppi? {"tyyppi" json-tyyppi} arvo))
                [(virhe :vaara-tyyppi p
                        (str "rivin " avain " arvo pitää olla " json-tyyppi ", saatiin " (tyyppinimi arvo))
                        "Anna arvo sarakkeen tyypin mukaisena JSON-arvona.")]

                :else nil)]
        v))))

(defn- asetuksen-virheet [katalogin-komponentti polku asetukset]
  (if-not (map? asetukset)
    [(virhe :vaara-tyyppi polku
            (str "asetukset pitää olla olio, saatiin " (tyyppinimi asetukset))
            "Anna asetukset JSON-oliona.")]
    (let [sallitut (get katalogin-komponentti "asetukset")
          ;; Rakenteelliset virheet (tuntematon avain, väärä JSON-tyyppi) raportoi design itse.
          rakenteelliset (for [[avain arvo] asetukset
                               :let [p (conj polku avain)
                                     maaritys (get sallitut avain)]
                               v (cond
                                   (nil? maaritys)
                                   [(virhe :tuntematon-asetus p
                                           (str "asetus " avain " ei ole sallittu komponentilla "
                                                (get katalogin-komponentti "id"))
                                           (str "Käytä vain: " (str/join ", " (keys sallitut))))]

                                   (not (kelpaa-tyyppi? maaritys arvo))
                                   [(virhe :vaara-tyyppi p
                                           (str "asetuksen " avain " arvo pitää olla " (odotettu-tyyppi maaritys)
                                                ", saatiin " (tyyppinimi arvo))
                                           "Anna arvo katalogin tyypin mukaisena JSON-arvona.")]

                                   :else nil)]
                           v)
          ;; Yhteiseen validointiin menevät vain kelvolliset arvot. Puuttumista tarkistetaan
          ;; kaikille katalogin asetuksille, mutta asetus, joka on syötteessä (vaikka väärä), ei
          ;; tuota puuttuu-virhettä: sen virhe on jo rakenteellinen.
          kartta (into {} (for [[avain arvo] asetukset
                                :let [maaritys (get sallitut avain)]
                                :when (and maaritys
                                           (not (nil? arvo))
                                           (kelpaa-tyyppi? maaritys arvo))]
                            [avain arvo]))
          kuvaukset (into {} (for [[avain maaritys] sallitut]
                               [avain (asetuksen-kuvaus maaritys)]))
          yhteiset (asetusvalidointi/asetusvirheet-polulla
                     "design" kuvaukset kartta
                     {:ohita-pakollinen? (fn [avain _] (contains? asetukset avain))})
          yhteiset-avaimet (set (map (comp first :polku) yhteiset))
          kuviovirheet (for [[avain maaritys] sallitut
                             :let [kuvio (get maaritys "kuvio")
                                   arvo (get asetukset avain)]
                             :when (and kuvio
                                        (string? arvo)
                                        (not (contains? yhteiset-avaimet avain))
                                        (not (re-matches (re-pattern kuvio) arvo)))]
                         (virhe :virheellinen-data-cy (conj polku avain)
                                (str "data-cy " (pr-str arvo) " ei vastaa kuviota " kuvio)
                                "Käytä pieniä kirjaimia, numeroita ja väliviivoja; alku on kirjain."))]
      (concat
        rakenteelliset
        (mapcat (fn [[avain arvo]]
                  (when-let [maaritys (get sallitut avain)]
                    (when (some? arvo)
                      (sisaltyvat-nullit maaritys (conj polku avain) arvo))))
          asetukset)
        (for [err yhteiset
              :when (not (nullin-kentta? asetukset (:polku err)))]
          (design-virhe (into (vec polku) (:polku err)) (get-in asetukset (:polku err)) err))
        (dynaamisten-avainten-virheet sallitut polku asetukset)
        kuviovirheet))))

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
        (cond
          kuvaus (asetuksen-virheet kuvaus (conj polku "asetukset") (get solmu "asetukset" {}))
          (contains? solmu "asetukset")
          (when-not (map? (get solmu "asetukset"))
            [(virhe :vaara-tyyppi (conj polku "asetukset") "asetukset pitää olla olio"
                    "Anna asetukset JSON-oliona.")]))
        (when (contains? solmu "lapset")
          (if (sequential? lapset)
            (mapcat (fn [i lapsi] (solmun-rakennevirheet komponentit lapsi (conj polku "lapset" i)))
                    (range) lapset)
            [(virhe :vaara-tyyppi (conj polku "lapset")
                    (str "lapset pitää olla taulukko, saatiin " (tyyppinimi lapset))
                    "Anna lapset taulukkona.")]))))))

(defn- rakennevirheet [komponentit dokumentti]
  (let [tuntemattomat (remove #{"formaattiversio" "julkaisuversio" "sisaltotunniste" "puu"} (keys dokumentti))
        puu (get dokumentti "puu")]
    (concat
      (for [avain (sort tuntemattomat)]
        (virhe :tuntematon-kentta [avain] (str "kenttä " avain " ei ole sallittu")
               "Sallitut kentät: formaattiversio, sisaltotunniste, julkaisuversio, puu."))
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

(defn- arvo-edn
  "JSON-arvo katalogimääritykseen nojaten EDN-arvoksi: sanastot keywordeiksi, vektorin alkiot ja
  olion avaimet rekursiivisesti (avaimet keywordeiksi)."
  [maaritys arvo]
  (cond
    (nil? maaritys) arvo
    (contains? #{"sanasto" "avain"} (get maaritys "tyyppi")) (keyword arvo)
    (and (= "vektori" (get maaritys "tyyppi")) (vector? arvo))
    (mapv #(arvo-edn (get maaritys "alkio") %) arvo)
    (and (= "olio" (get maaritys "tyyppi")) (map? arvo))
    (into {} (for [[avain kentan-arvo] arvo]
               [(keyword avain) (arvo-edn (get-in maaritys ["avaimet" avain]) kentan-arvo)]))
    :else arvo))

(defn- sanastoarvot-avaimeksi [kuvaukset asetukset]
  (into {}
        (for [[avain arvo] asetukset]
          [(keyword avain) (arvo-edn (get kuvaukset avain) arvo)])))

(defn- arvo-json
  "EDN-arvo JSON-dataksi: keywordit merkkijonoiksi, kartat ja vektorit rekursiivisesti."
  [arvo]
  (cond
    (keyword? arvo) (name arvo)
    (map? arvo) (into (sorted-map) (for [[avain kentan-arvo] arvo]
                                     [(avain-nimeksi avain) (arvo-json kentan-arvo)]))
    (vector? arvo) (mapv arvo-json arvo)
    :else arvo))

(defn json->edn
  "Whitelist-muunnos validoidusta JSON-datasta (merkkijonoavaimet) EDN-puuksi. Keywordeiksi
  muunnetaan vain katalogin sanastoasetusten arvot; muut arvot, mm. `data-cy`, pysyvät merkkijonoina.
  Lasten järjestys säilyy. Ilman katalogia käytetään julkaistua katalogia."
  ([puu] (json->edn (katalogi) puu))
  ([katalogi puu]
   (let [komponentit (komponentti-ja-asetukset katalogi)]
     (mapv (fn kay [solmu]
             (cond-> {:komponentti (keyword (get solmu "komponentti"))}
               (contains? solmu "asetukset")
               (assoc :asetukset (sanastoarvot-avaimeksi
                                  (get-in komponentit [(get solmu "komponentti") "asetukset"])
                                  (get solmu "asetukset")))
               (contains? solmu "lapset") (assoc :lapset (mapv kay (get solmu "lapset")))))
           puu))))

(defn edn->json
  "EDN-puu JSON-dataksi (käänteinen whitelist). Joukkoja ei tuoteta; asetusavaimet järjestetään."
  [puu]
  (mapv (fn kay [{:keys [komponentti asetukset lapset] :as solmu}]
          (cond-> (sorted-map "komponentti" (name komponentti))
            (contains? solmu :asetukset)
            (assoc "asetukset" (into (sorted-map)
                                     (for [[avain arvo] asetukset]
                                       [(name avain) (arvo-json arvo)])))
            (contains? solmu :lapset) (assoc "lapset" (mapv kay lapset))))
        puu))

(defn- simulaattorivirheet [edn]
  (for [{:keys [koodi polku viesti]} (simulaattori/koneelliset-virheet edn)]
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
                     (when (not= (get katalogi "formaattiversio") (get dokumentti "formaattiversio"))
                       [(virhe :tuntematon-formaattiversio ["formaattiversio"]
                               (str "formaattiversio " (pr-str (get dokumentti "formaattiversio"))
                                    " ei ole tuettu")
                               (str "Käytä versiota " (get katalogi "formaattiversio") "."))])]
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
                           (let [edn (json->edn katalogi puu)
                                 simu (simulaattorivirheet edn)]
                             (if (seq simu)
                               (tulos (viimeistele simu))
                               {:virheet [] :puu edn :json puu}))))))))))))))))
