(ns harja.ui.perus.design-sopimus
  "EDN-design-dokumentin deterministinen validointi ja katalogin muodostus.

  Katalogi johdetaan tokeneista, sanastoista ja rekisterin `:design-sopimus`-merkinnöistä.
  Validointivaiheet: koko -> syvyys -> turvallinen EDN-luku -> versio -> duplikaatit ja
  solmumäärä -> rakenne -> semantiikka -> simulaattorin säännöt."
  (:require [clojure.set :as set]
            [clojure.string :as str]
            [clojure.walk :as walk]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]
            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.simulaattori :as simulaattori]
            [harja.ui.perus.tokenit :as tokenit]
            #?(:clj [clojure.edn :as edn] :cljs [cljs.reader :as edn])))

(def rajat
  "Syöterajat. Syvyys on EDN-kokoelmien sisäkkäisyys, ei solmujen määrä."
  {:tavut (* 256 1024)
   :solmut 500
   :syvyys 32})

(def data-cy-kuvio "^[a-z][a-z0-9-]{0,63}$")

;; ---------------------------------------------------------------------------
;; Katalogi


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
    (vec (if jarjestys
           (filter arvot jarjestys)
           (sort-by name arvot)))))

(defn- viedyt-vanhemmat [komponentti viedyt]
  (vec (sort (filter (into #{:sivu} viedyt) (:sallitut-vanhemmat komponentti)))))

(defn- tokenit-katalogiin []
  (merge
    (into (sorted-map)
      (for [[id {:keys [tyyppi arvo yksikko]}] tokenit/primitiivit]
        [id (cond-> {:tyyppi tyyppi :arvo arvo}
              yksikko (assoc :yksikko yksikko))]))
    (into (sorted-map)
      (for [[id {:keys [tyyppi viittaus]}] tokenit/semanttiset]
        [id {:tyyppi tyyppi :viittaus viittaus}]))))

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
      [id
       (cond-> {:omistaja omistaja
                :arvot jarjestetyt
                :oletus oletus
                :sidonnatPuuttuvat (vec (for [arvo jarjestetyt :when (not (contains? sidonnat arvo))] arvo))
                :tuntemattomatTokenit (vec (sort (distinct
                                                   (for [[_ sidonta] sidonnat
                                                         token (sidotut sidonta)
                                                         :when (not (contains? tokenit token))]
                                                     token))))}
         (seq sidonnat)
         (assoc :sidonnat
           (into (sorted-map)
             (for [[arvo sidonta] sidonnat]
               [arvo (if (map? sidonta) (into (sorted-map) sidonta) sidonta)]))))])))

(defn- sanastot-katalogiin []
  (sanastojen-kuvaus sanasto/sanastot
    (merge tokenit/primitiivit tokenit/semanttiset)
    (sort (sanastojen-kayttosidonnat))))

(defn edn-kuvaus
  "Säilyttää rekisterikuvauksen EDN-tyypit ja muuttaa joukot järjestetyiksi vektoreiksi.
  Hylkää suoritettavat ja muut sopimuksen ulkopuoliset arvot."
  [arvo]
  (cond
    (or (keyword? arvo) (nil? arvo) (string? arvo) (number? arvo) (boolean? arvo)) arvo
    (map? arvo) (into (sorted-map) (for [[k v] arvo] [k (edn-kuvaus v)]))
    (set? arvo) (mapv edn-kuvaus (sort-by pr-str arvo))
    (vector? arvo) (mapv edn-kuvaus arvo)
    :else (throw (ex-info "Kielletty arvo rekisterikuvauksessa" {:tyyppi (type arvo)}))))

(defn- komponentin-metadata [{:keys [id nimi ryhma luonne rooli suositus korvaa slotit tilat
                                     bootstrap-tila design-sopimus asetukset simulaattori-asetukset
                                     simulaattori-slotit sallitut-vanhemmat sanastot] :as komponentti}]
  (let [paatos (rekisteri/legacy-paatos komponentti)]
    (cond-> {:id id
             :nimi nimi
             :ryhma (edn-kuvaus ryhma)
             :luonne (edn-kuvaus luonne)
             :rooli (edn-kuvaus rooli)
             :suositus (edn-kuvaus suositus)
             :legacyPaatos (edn-kuvaus paatos)
             :bootstrapTila (edn-kuvaus bootstrap-tila)
             :korvaa (edn-kuvaus (or korvaa []))
             :slotit (edn-kuvaus (or slotit #{}))
             :tilat (edn-kuvaus (or tilat #{}))
             :tuotantoSallitutVanhemmat (edn-kuvaus sallitut-vanhemmat)
             :sanastot (edn-kuvaus (or sanastot {}))
             :tuotantoAsetukset (edn-kuvaus (or asetukset {}))
             :simulaattoriAsetukset (edn-kuvaus (or simulaattori-asetukset {}))
             :simulaattoriSlotit (edn-kuvaus (or simulaattori-slotit {}))
             :designTuki (boolean design-sopimus)}
      (not design-sopimus) (assoc :designRajaus :design-sopimus-puuttuu))))

(defn- katalogimaarays
  "Katalogin määritys rekisterin asetus- tai alkiokuvauksesta. Tyyppi, oletus ja pakollisuus tulevat
  rekisteristä. `sanasto-id` on sanaston tunnus (komponentin `:sanastot` tai kentän `:sanasto`).
  `design` on design-merkinnän kuvaus: `:arvot` rajaa sanaston arvoja, `:alkio` ja `:avaimet`
  valitsevat vektorin alkion sallitut kentät ja `:tyyppi :merkkijono` rajaa hiccup- ja muun
  tyypin EDN-merkkijonoksi. Design ei saa laajentaa rekisterin tyyppiä."
  [{:keys [tyyppi pakollinen? oletus] :as kuvaus} sanasto-id design avain]
  (let [rajaus (:tyyppi design)]
    (when (and (:vaihtoehdot design) (not= :muu tyyppi))
      (throw (ex-info "Vaihtoehdot sallitaan vain rajaamattomalle tyypille" {:avain avain :tyyppi tyyppi})))
    (when (and rajaus (not (contains? #{:hiccup :muu} tyyppi)))
      (throw (ex-info "Design-tyyppirajaus sallitaan vain hiccup- ja muille asetuksille"
               {:avain avain :tyyppi tyyppi})))
    (cond-> (cond
              (:vaihtoehdot design)
              {:tyyppi :yksi-naista
               :vaihtoehdot (mapv (fn [vaihtoehto]
                                    (katalogimaarays (:kuvaus vaihtoehto) nil vaihtoehto avain))
                              (:vaihtoehdot design))}
              (some? sanasto-id)
              {:tyyppi :sanasto
               :sanasto sanasto-id
               :oletus (get-in sanasto/sanastot [sanasto-id :oletus])
               :arvot (sanasto-arvot sanasto-id (:arvot design))}
              (= :merkkijono rajaus) (cond-> {:tyyppi :merkkijono :oletus oletus}
                                       (:nullable? design) (assoc :nullable true))
              (= :vektori tyyppi)
              {:tyyppi :vektori
               :alkio (katalogimaarays (or (:alkio kuvaus) (get-in design [:alkio :kuvaus])) nil (:alkio design) :alkio)}
              (= :keyword tyyppi)
              (cond-> {:tyyppi :avain}
                (:arvot kuvaus) (assoc :arvot (vec (sort (:arvot kuvaus)))))
              (= :map tyyppi)
              (cond-> {:tyyppi :olio
                       :avaimet (into (sorted-map)
                                  (for [[avain-kentta kentan-design] (:avaimet design)
                                        :let [kentan-kuvaus (or (get-in kuvaus [:avaimet avain-kentta]) (:kuvaus kentan-design))]]
                                    [avain-kentta
                                     (katalogimaarays kentan-kuvaus (:sanasto kentan-kuvaus)
                                       kentan-design avain-kentta)]))}
                (:dynaamiset-avaimet design)
                (assoc :dynaamisetAvaimet
                  {:sarakeAsetus (some-> (get-in design [:dynaamiset-avaimet :sarakkeet]) keyword)
                   :oletusTyyppi (get-in design [:dynaamiset-avaimet :oletus-tyyppi])
                   :tyypit (into (sorted-map)
                             (for [[sarake-tyyppi tyyppi] (get-in design [:dynaamiset-avaimet :tyypit])]
                               [sarake-tyyppi (if (string? tyyppi) (keyword tyyppi) tyyppi)]))}))
              (= :boolean tyyppi) {:tyyppi :totuusarvo :oletus oletus}
              (= :numero tyyppi) {:tyyppi :numero :oletus oletus}
              (= :data-cy avain) {:tyyppi :merkkijono :kuvio data-cy-kuvio :oletus oletus}
              :else {:tyyppi :merkkijono :oletus oletus})
      pakollinen? (assoc :pakollinen true))))

(defn- komponentit-katalogiin []
  (let [viedyt (map :id (vietavat-komponentit))]
    (vec
      (for [{:keys [id sanastot design-sopimus] :as komponentti} (sort-by :id rekisteri/komponentit)]
        (merge
          (komponentin-metadata komponentti)
          (if design-sopimus
            {:sallitutVanhemmat (viedyt-vanhemmat komponentti viedyt)
             :asetukset
             (into (sorted-map)
               (for [[avain rajaus] (:asetukset design-sopimus)]
                 [avain (katalogimaarays (if (:simulaattori-asetus? rajaus)
                                           (get-in komponentti [:simulaattori-asetukset avain])
                                           (or (get-in komponentti [:asetukset avain])
                                             (get-in komponentti [:simulaattori-asetukset avain])))
                          (get-in komponentti [:sanastot avain])
                          rajaus
                          avain)]))}
            {:sallitutVanhemmat []
             :asetukset {}}))))))

(def ^:private ei-serialisoitavat-tyypit
  {:funktio "funktio ei ole serialisoitavissa EDN-sopimukseen"
   :hiccup "Hiccup on renderöijän sisäinen esitys eikä kuulu EDN-sopimukseen"
   :atomi "atomi on renderöijän tila eikä kuulu EDN-sopimukseen"
   :muu "tyyppi :muu ei ole koneellisesti rajattavissa EDN-sopimukseen"})

(defn poissuljetut-asetukset
  "Rekisterikomponentin asetukset, joita ei viedä design-sopimukseen, koneellisine syineen."
  [komponentti]
  (for [[avain {:keys [tyyppi] :as maaritys}] (sort-by key (:asetukset komponentti))
        :let [syy (get ei-serialisoitavat-tyypit tyyppi)
              design (get-in komponentti [:design-sopimus :asetukset])]
        :when (and syy
                (not (and (contains? design avain)
                       (rekisteri/design-sopimuksen-asetus-sallittu?
                         maaritys (get-in komponentti [:sanastot avain]) (get design avain)))))]
    [avain syy]))

(defn katalogi
  "Julkaisun EDN-data: avaimet ja tunnukset ovat avainsanoja, joukot järjestettyjä vektoreita.
  Data voidaan tulostaa EDN:nä ja lukea turvallisesti `lue-edn`-funktiolla."
  []
  (sorted-map
    :formaattiversio tokenit/formaattiversio
    :tokenit (tokenit-katalogiin)
    :sanastot (sanastot-katalogiin)
    :komponentit (komponentit-katalogiin)))

(defn- komponentti-ja-asetukset
  "{komponentin-id {asetuksen-nimi asetuskuvaus}} katalogista."
  [katalogi]
  (into {} (for [k (:komponentit katalogi)
                 :when (or (not (contains? k :designTuki))
                         (true? (:designTuki k)))]
             [(:id k) k])))

;; ---------------------------------------------------------------------------
;; Syötteen rajat ja skanneri

(defn- tavumaara [teksti]
  #?(:clj (alength (.getBytes ^String teksti "UTF-8"))
     :cljs (.-length (.encode (js/TextEncoder.) teksti))))

(defn- pointer-segmentti [s]
  (-> (if (keyword? s) (name s) (str s)) (str/replace "~" "~0") (str/replace "/" "~1")))

(defn json-pointer [segmentit]
  (apply str (map #(str "/" (pointer-segmentti %)) segmentit)))

(defn- valimerkki? [c]
  (and c (or (= c \,)
           #?(:clj (Character/isWhitespace ^char c)
              :cljs (boolean (re-matches #"\s" c))))))

(defn- edn-syvyys
  "Rajoittaa myös hylättävien EDN-kokoelmien syvyyden ennen lukijaa. #_-muodon sisältökin
  lasketaan, koska lukija joutuu lukemaan poisheitettävän muodon."
  [teksti]
  (let [n (count teksti)]
    (loop [i 0 syvyys 0 suurin 0 tila :normaali]
      (if (or (>= i n) (> suurin (:syvyys rajat)))
        suurin
        (let [c (nth teksti i)]
          (case tila
            :kommentti (recur (inc i) syvyys suurin (if (#{\newline \return} c) :normaali :kommentti))
            :merkkijono (cond
                          (= c \\) (recur (+ i 2) syvyys suurin :merkkijono)
                          (= c \") (recur (inc i) syvyys suurin :normaali)
                          :else (recur (inc i) syvyys suurin :merkkijono))
            (cond
              (= c \;) (recur (inc i) syvyys suurin :kommentti)
              (= c \") (recur (inc i) syvyys suurin :merkkijono)
              ;; Merkkiliteraalin ensimmäinen merkki voi itse olla erotin, esim. \[.
              (= c \\) (let [j (min n (+ i 2))
                             loppu (loop [j j]
                                     (if (and (< j n)
                                           (not (valimerkki? (nth teksti j)))
                                           (not (#{\[ \] \{ \} \( \) \; \"} (nth teksti j))))
                                       (recur (inc j))
                                       j))]
                         (recur loppu syvyys suurin :normaali))
              (#{\[ \{ \(} c) (let [s (inc syvyys)] (recur (inc i) s (max suurin s) :normaali))
              (#{\] \} \)} c) (recur (inc i) (max 0 (dec syvyys)) suurin :normaali)
              :else (recur (inc i) syvyys suurin :normaali))))))))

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

(def ^:private suurin-turvallinen-kokonaisluku 9007199254740991)

(defn- parsi [teksti]
  ;; Kokoelmat luetaan itse, jotta duplikaattien ja kiellettyjen arvojen polku säilyy.
  ;; EDN-lukijalle annetaan vain yksittäisiä skalaareja; #-literaalit eivät pääse sille.
  (let [n (count teksti) i (volatile! 0) duplikaatit (volatile! [])
        lopeta (fn [koodi polku] (throw (ex-info "Virheellinen EDN" {:koodi koodi :segmentit polku})))
        erotin? (fn [c] (or (nil? c) (valimerkki? c) (contains? #{\[ \] \{ \} \( \) \; \"} c)))
        merkki (fn [] (when (< @i n) (nth teksti @i)))
        ohita (fn []
                (loop []
                  (when-let [c (merkki)]
                    (cond
                      (valimerkki? c) (do (vswap! i inc) (recur))
                      (= c \;) (do (while (and (merkki) (not (#{\newline \return} (merkki)))) (vswap! i inc)) (recur))))))]
    (letfn [(lue [polku]
              (loop [pois 0 hylatty? false]
                (ohita)
                (cond
                  (and hylatty? (zero? pois) (or (nil? (merkki)) (#{\] \}} (merkki)))) ::loppu
                  (and (= \# (merkki)) (< (inc @i) n) (= \_ (nth teksti (inc @i))))
                  (do (vswap! i + 2) (recur (inc pois) hylatty?))
                  :else (let [v (muoto polku)]
                          (if (pos? pois) (recur (dec pois) true) v)))))
            (muoto [polku]
              (let [c (merkki)]
                (cond
                  (nil? c) (lopeta :syntaksi polku)
                  (or (= c \#) (= c \() (= c \\)) (lopeta :kielletty-arvo polku)
                  (= c \[) (do (vswap! i inc)
                             (loop [v []]
                               (ohita)
                               (cond (= \] (merkki)) (do (vswap! i inc) v)
                                 (nil? (merkki)) (lopeta :syntaksi polku)
                                 :else (let [alkio (lue (conj polku (count v)))]
                                         (recur (if (= ::loppu alkio) v (conj v alkio)))))))
                  (= c \{) (do (vswap! i inc)
                             (loop [m {} avaimet #{}]
                               (ohita)
                               (cond (= \} (merkki)) (do (vswap! i inc) m)
                                 (nil? (merkki)) (lopeta :syntaksi polku)
                                 :else (let [k (lue polku)]
                                         (if (= ::loppu k)
                                           (recur m avaimet)
                                           (do
                                             (ohita)
                                             (when (or (nil? (merkki)) (= \} (merkki))) (lopeta :syntaksi polku))
                                             (let [v (lue (conj polku k))
                                                   ;; JVM:n ja JavaScriptin numeeristen avainten yhtäsuuruus eroaa.
                                                   avain (walk/postwalk #(if (number? %) (if (zero? %) 0.0 (double %)) %) k)]
                                               (when (= ::loppu v) (lopeta :syntaksi polku))
                                               (when (contains? avaimet avain) (vswap! duplikaatit conj polku))
                                               (recur (assoc m k v) (conj avaimet avain)))))))))
                  (= c \") (let [alku @i]
                             (vswap! i inc)
                             (loop []
                               (let [x (merkki)]
                                 (cond (nil? x) (lopeta :syntaksi polku)
                                   (= x \\) (do (vswap! i + 2) (recur))
                                   (= x \") (vswap! i inc)
                                   :else (do (vswap! i inc) (recur)))))
                             (try (edn/read-string (subs teksti alku @i))
                               (catch #?(:clj Exception :cljs :default) _ (lopeta :syntaksi polku))))
                  (erotin? c) (lopeta :syntaksi polku)
                  :else (let [alku @i]
                          (while (not (erotin? (merkki))) (vswap! i inc))
                          (let [token (subs teksti alku @i)
                                sallittu? (or (contains? #{"nil" "true" "false"} token)
                                            (re-matches #"[+-]?[0-9]+(?:\.[0-9]*)?(?:[eE][+-]?[0-9]+)?" token)
                                            (re-matches #"[+-]?0[xX][0-9a-fA-F]+" token)
                                            (re-matches #"[+-]?[0-9]+[rR][0-9a-zA-Z]+" token)
                                            (re-matches #":[^#@^~'`\\]+" token))
                                _ (when-not sallittu? (lopeta :kielletty-arvo polku))
                                _ (when-let [[_ kanta numerot] (re-matches #"[+-]?([0-9]+)[rR]([0-9a-zA-Z]+)" token)]
                                    (let [kanta (try (edn/read-string kanta)
                                                  (catch #?(:clj Exception :cljs :default) _ (lopeta :syntaksi polku)))]
                                      (when-not (and (integer? kanta) (<= 2 kanta 36)
                                                  (every? #(< (str/index-of "0123456789abcdefghijklmnopqrstuvwxyz" (str/lower-case (str %))) kanta)
                                                    numerot))
                                        (lopeta :syntaksi polku))))
                                v (try (edn/read-string token)
                                    (catch #?(:clj Exception :cljs :default) _ (lopeta :syntaksi polku)))]
                            (when-not (or (nil? v) (boolean? v) (string? v)
                                        (and (keyword? v) (nil? (namespace v)))
                                        (and (number? v)
                                          #?(:clj (and (or (integer? v) (instance? Double v))
                                                    (not (instance? clojure.lang.BigInt v))
                                                    (Double/isFinite (double v)))
                                             :cljs (js/isFinite v))
                                          ;; CLJS:n integer? ei erota kokonaisluvuiksi pyöristyneitä desimaaleja.
                                          (or (re-matches #"[+-]?[0-9]+(?:\.[0-9]*(?:[eE][+-]?[0-9]+)?|[eE][+-]?[0-9]+)" token)
                                            (<= (- suurin-turvallinen-kokonaisluku) v suurin-turvallinen-kokonaisluku))))
                              (lopeta :kielletty-arvo polku))
                            v)))))]
      (let [v (lue [])]
        (ohita)
        (when (or (= ::loppu v) (< @i n)) (lopeta :syntaksi []))
        {:arvo v :duplikaatit @duplikaatit}))))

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
          (recur (let [lapset (:lapset solmu)]
                   (if (sequential? lapset) (into jono lapset) jono))
            (inc n))
          (recur jono (inc n)))))))

(def ^:private vapaa-mitta-kuvio #"^\s*-?\d+(\.\d+)?\s*(rem|px|em|%|pt|vh|vw)?\s*$")

(defn- tyyppinimi [x]
  (cond (map? x) "olio" (sequential? x) "taulukko" (string? x) "merkkijono"
    (nil? x) "null" (boolean? x) "totuusarvo" (number? x) "luku" :else "tuntematon"))

(def ^:private yhteinen-tyyppi
  {:merkkijono :merkkijono :sanasto :keyword :avain :keyword
   :numero :numero :totuusarvo :boolean :vektori :vektori :olio :map})

(defn- asetuksen-kuvaus
  "Muodostaa yhteisen validoinnin kuvauksen katalogin design-rajauksesta."
  [maaritys]
  (cond-> {:tyyppi (if (= :yksi-naista (:tyyppi maaritys)) :yksi-naista (get yhteinen-tyyppi (:tyyppi maaritys)))}
    (= :yksi-naista (:tyyppi maaritys)) (assoc :vaihtoehdot (mapv asetuksen-kuvaus (:vaihtoehdot maaritys)))
    (and (#{:sanasto :avain} (:tyyppi maaritys)) (:arvot maaritys))
    (assoc :arvot (set (:arvot maaritys)))
    (= :vektori (:tyyppi maaritys)) (assoc :alkio (asetuksen-kuvaus (:alkio maaritys)))
    (= :olio (:tyyppi maaritys))
    (assoc :avaimet (into {} (for [[avain kentta] (:avaimet maaritys)]
                               [avain (asetuksen-kuvaus kentta)])))
    (and (= :olio (:tyyppi maaritys)) (:dynaamisetAvaimet maaritys))
    (assoc :dynaaminen? true)
    (true? (:pakollinen maaritys)) (assoc :pakollinen? true)
    (:pakollinenKun maaritys) (assoc :pakollinen-kun (:pakollinenKun maaritys))))

(defn- design-virhe
  "Yhteisen validoinnin virhe muutettuna design-dokumentin virheeksi. Vapaa mitta saa oman koodinsa,
  koska se on yleisin väärinkäyttö sanaston sijaan."
  [polku arvo {:keys [koodi viesti]}]
  (if (and (or (= :tuntematon-arvo koodi)
             (and (= :vaara-tyyppi koodi) (str/includes? viesti ":keyword")))
        (string? arvo) (re-matches vapaa-mitta-kuvio arvo))
    (virhe :vapaa-mitta polku
      (str "vapaa mitta " (pr-str arvo) " ei ole sallittu; käytä nimettyä arvoa")
      "Valitse nimetty arvo sanastosta. Uutta arvoa ehdotetaan muutosehdotuksella, ei dokumentissa.")
    (virhe koodi polku
      (str/replace viesti #"^[^:]+: " "")
      (if (and (= :vaara-tyyppi koodi) (str/includes? viesti ":keyword"))
        "Anna avainsana, esimerkiksi :keski, merkkijonon sijaan."
        "Korjaa asetuksen arvo katalogin sallituksi."))))

(declare ^:private arvon-nullit)

(defn- sisaltyvat-nullit
  "Null-arvot vektorin alkioissa ja olion kentissä. Ylätason null on jo rakenteellinen virhe."
  [maaritys polku arvo]
  (cond
    (= :yksi-naista (:tyyppi maaritys))
    (when-let [vaihtoehto (first (filter #(or (and (= :olio (:tyyppi %)) (map? arvo))
                                            (and (= :vektori (:tyyppi %)) (vector? arvo)))
                                   (:vaihtoehdot maaritys)))]
      (sisaltyvat-nullit vaihtoehto polku arvo))

    (and (= :vektori (:tyyppi maaritys)) (sequential? arvo))
    (mapcat (fn [indeksi alkio] (arvon-nullit (:alkio maaritys) (conj polku indeksi) alkio))
      (range) arvo)

    (and (= :olio (:tyyppi maaritys)) (map? arvo))
    (mapcat (fn [[avain kentan-arvo]]
              (when-let [kentan-maaritys (when (keyword? avain) (get-in maaritys [:avaimet avain]))]
                (arvon-nullit kentan-maaritys (conj polku avain) kentan-arvo)))
      arvo)

    :else []))

(defn- arvon-nullit [maaritys polku arvo]
  (if (and (nil? arvo) (not (true? (:nullable maaritys))))
    [(virhe :vaara-tyyppi polku
       (str "nil ei ole sallittu tyypille " (:tyyppi maaritys))
       "Anna arvo katalogin tyypin mukaisena EDN-arvona.")]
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
  (let [dyn (get-in sallitut [:rivit :alkio :dynaamisetAvaimet])
        rivit (get asetukset :rivit)
        sarakkeet (get asetukset (:sarakeAsetus dyn))
        kiinteat (get-in sallitut [:rivit :alkio :avaimet])]
    (when (and dyn (sequential? rivit) (sequential? sarakkeet))
      (for [[i rivi] (map-indexed vector rivit)
            :when (map? rivi)
            [avain arvo] (sort-by (comp str key) rivi)
            :when (not (and (keyword? avain) (contains? kiinteat avain)))
            :let [p (into (conj polku :rivit i) [avain])
                  sarake (first (filter #(= avain (:nimi %)) sarakkeet))
                  tyyppi (get (:tyypit dyn) (or (:tyyppi sarake) (:oletusTyyppi dyn)))]
            v (cond
                (nil? sarake)
                [(virhe :tuntematon-arvo p
                   (str "rivin sarake " avain " ei ole sarakkeissa")
                   "Käytä vain sarakkeiden nimiä rivin avaimina.")]

                (nil? tyyppi)
                [(virhe :tuntematon-arvo p
                   (str "sarakkeen " avain " tyyppi ei ole sallittu")
                   "Käytä sarakkeen tyyppinä string, numero tai euro.")]

                (or (nil? arvo)
                  (seq (asetusvalidointi/asetusvirheet-polulla "design" {:arvo (asetuksen-kuvaus {:tyyppi tyyppi})} {:arvo arvo})))
                [(virhe :vaara-tyyppi p
                   (str "rivin " avain " arvo pitää olla " tyyppi ", saatiin " (tyyppinimi arvo))
                   "Anna arvo sarakkeen tyypin mukaisena EDN-arvona.")]

                :else nil)]
        v))))

(defn- asetuksen-virheet [katalogin-komponentti polku asetukset]
  (if-not (map? asetukset)
    [(virhe :vaara-tyyppi polku "asetukset pitää olla map" "Anna asetukset EDN-mappina.")]
    (let [sallitut (:asetukset katalogin-komponentti)
          kuvaukset (into {} (for [[avain maaritys] sallitut]
                               [avain (asetuksen-kuvaus maaritys)]))
          ;; Nil ei ole sama asia kuin puuttuva asetus, ellei design salli niliä.
          nullit (mapcat (fn [[avain arvo]]
                           (when-let [maaritys (when (keyword? avain) (get sallitut avain))]
                             (arvon-nullit maaritys (conj polku avain) arvo)))
                   asetukset)
          yhteiset (asetusvalidointi/asetusvirheet-polulla
                     "design" kuvaukset asetukset
                     {:ohita-pakollinen? (fn [avain kuvaus]
                                           (or (contains? asetukset avain)
                                             (and (:pakollinen-kun kuvaus)
                                               (not (true? (get asetukset (:pakollinen-kun kuvaus)))))))
                      :ohita-arvo? nil?})
          yhteiset (remove #(and (not= :tuntematon-asetus (:koodi %))
                              (or (nullin-kentta? asetukset (:polku %))
                                (and (= 1 (count (:polku %)))
                                  (contains? asetukset (first (:polku %)))
                                  (nil? (get-in asetukset (:polku %)))))) yhteiset)
          yhteiset-avaimet (set (map (comp first :polku) yhteiset))
          kuviovirheet (for [[avain maaritys] sallitut
                             :let [kuvio (:kuvio maaritys)
                                   arvo (get asetukset avain)]
                             :when (and kuvio (string? arvo)
                                     (not (contains? yhteiset-avaimet avain))
                                     (not (re-matches (re-pattern kuvio) arvo)))]
                         (virhe :virheellinen-data-cy (conj polku avain)
                           (str "data-cy " (pr-str arvo) " ei vastaa kuviota " kuvio)
                           "Käytä pieniä kirjaimia, numeroita ja väliviivoja; alku on kirjain."))]
      (concat nullit
        (for [err yhteiset]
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
    (let [tuntemattomat (remove #{:komponentti :asetukset :lapset} (keys solmu))
          id (get solmu :komponentti)
          kuvaus (when (keyword? id) (get komponentit id))
          lapset (get solmu :lapset)]
      (concat
        (for [avain (sort-by str tuntemattomat)]
          (virhe :tuntematon-kentta (conj polku avain)
            (str "solmun kenttä " avain " ei ole sallittu")
            "Sallitut kentät: komponentti, asetukset, lapset."))
        (cond
          (not (contains? solmu :komponentti))
          [(virhe :puuttuva-kentta (conj polku :komponentti) "solmulta puuttuu komponentti"
             "Lisää kenttä komponentti.")]
          (not (keyword? id))
          [(virhe :vaara-tyyppi (conj polku :komponentti) "komponentin pitää olla avainsana"
             "Anna komponentin tunnus avainsanana, esimerkiksi :pino.")]
          (nil? kuvaus)
          [(virhe :tuntematon-komponentti (conj polku :komponentti)
             (str "komponentti " (pr-str id) " ei ole viety")
             (str "Käytä vain: " (str/join ", " (sort (keys komponentit)))))])
        (cond
          kuvaus (asetuksen-virheet kuvaus (conj polku :asetukset) (get solmu :asetukset {}))
          (contains? solmu :asetukset)
          (when-not (map? (get solmu :asetukset))
            [(virhe :vaara-tyyppi (conj polku :asetukset) "asetukset pitää olla olio"
               "Anna asetukset EDN-mappina.")]))
        (when (contains? solmu :lapset)
          (if (sequential? lapset)
            (mapcat (fn [i lapsi] (solmun-rakennevirheet komponentit lapsi (conj polku :lapset i)))
              (range) lapset)
            [(virhe :vaara-tyyppi (conj polku :lapset)
               (str "lapset pitää olla taulukko, saatiin " (tyyppinimi lapset))
               "Anna lapset taulukkona.")]))))))

(defn- rakennevirheet [komponentit dokumentti]
  (let [tuntemattomat (remove #{:formaattiversio :julkaisuversio :sisaltotunniste :puu} (keys dokumentti))
        puu (get dokumentti :puu)]
    (concat
      (for [avain (sort-by str tuntemattomat)]
        (virhe :tuntematon-kentta [avain] (str "kenttä " avain " ei ole sallittu")
          "Sallitut kentät: formaattiversio, sisaltotunniste, julkaisuversio, puu."))
      (cond
        (not (contains? dokumentti :puu))
        [(virhe :puuttuva-kentta [:puu] "dokumentilta puuttuu puu" "Lisää kenttä puu.")]
        (not (sequential? puu))
        [(virhe :vaara-tyyppi [:puu] "puu pitää olla taulukko" "Anna puu taulukkona solmuja.")]
        :else
        (mapcat (fn [i solmu] (solmun-rakennevirheet komponentit solmu [:puu i]))
          (range) puu)))))

(defn- semantiikkavirheet
  "Vanhempi-lapsi-suhteet katalogin viedyistä vanhemmista."
  [komponentit puu]
  (letfn [(kay [solmu vanhempi polku]
            (when (map? solmu)
              (let [id (get solmu :komponentti)
                    kuvaus (when (keyword? id) (get komponentit id))
                    sallitut (set (:sallitutVanhemmat kuvaus))]
                (concat
                  (when (and kuvaus (not (contains? sallitut vanhempi)))
                    [(virhe :vanhempi-ei-sallittu (conj polku :komponentti)
                       (str id ": vanhempi " vanhempi " ei ole sallittu")
                       (str "Sallitut vanhemmat: " (str/join ", " (sort sallitut))))])
                  (when (sequential? (get solmu :lapset))
                    (mapcat (fn [i lapsi] (kay lapsi id (conj polku :lapset i)))
                      (range) (get solmu :lapset)))))))]
    (mapcat (fn [i solmu] (kay solmu :sivu [:puu i])) (range) puu)))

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

(defn- avainvirheet [arvo polku]
  (cond
    (map? arvo) (mapcat (fn [[k v]]
                          (if (or (keyword? k) (string? k))
                            (avainvirheet v (conj polku k))
                            [(virhe :vaara-tyyppi (conj polku (pr-str k))
                               "Mapin avaimen pitää olla avainsana tai merkkijono."
                               "Korjaa avain.")]))
                  (sort-by (comp pr-str key) arvo))
    (vector? arvo) (mapcat (fn [i v] (avainvirheet v (conj polku i))) (range) arvo)
    :else []))

(defn- merkkijonojuuri? [teksti]
  ;; Vain dokumentin juuren virhemuotoiluun, ei yleiseen EDN-lukijaan.
  ;; Iteratiivinen: pitkän avaimen regex voi kaataa JVM-pinon.
  (let [n (count teksti)
        merkki (fn [i] (when (< i n) (nth teksti i)))
        ohita (fn [i] (loop [i i] (if (valimerkki? (merkki i)) (recur (inc i)) i)))
        alku (ohita 0)]
    (when (= \{ (merkki alku))
      (let [alku (ohita (inc alku))]
        (when (= \" (merkki alku))
          (let [loppu (loop [i (inc alku)]
                        (case (merkki i)
                          nil nil
                          \\ (recur (+ i 2))
                          \" (inc i)
                          (recur (inc i))))]
            (when loppu
              (let [erotin (ohita loppu)]
                (= \: (merkki erotin))))))))))

(defn- lue-edn-tulos [teksti]
  (cond
    (not (string? teksti)) {:virheet (yksi-virhe :syntaksi "Syötteen pitää olla teksti." "Anna EDN-teksti.")}
    (or (> (count teksti) (:tavut rajat)) (> (tavumaara teksti) (:tavut rajat)))
    {:virheet (yksi-virhe :liian-iso "Syöte ylittää kokorajan." "Pienennä syötettä.")}
    (> (edn-syvyys teksti) (:syvyys rajat))
    {:virheet (yksi-virhe :liian-syva "Syöte ylittää syvyysrajan." "Litistä rakennetta.")}
    :else
    (try
      (assoc (parsi teksti) :virheet [])
      (catch #?(:clj Exception :cljs :default) e
        (let [{:keys [koodi segmentit]} (ex-data e)]
          {:virheet (viimeistele [(virhe (or koodi :syntaksi) (or segmentit [])
                                    "EDN-syötettä ei voi lukea." "Korjaa EDN-syöte.")])})))))

(defn- duplikaattivirheet [polut]
  (for [polku polut]
    (virhe :duplikaattiavain polku "Map sisältää saman avaimen useasti." "Poista toistuva avain.")))

(defn lue-edn
  "Lukee yhden rajatun EDN-arvon. Palauttaa {:arvo arvo :virheet []} tai
  {:virheet [virhe ...]}; virheet sisältävät :koodi ja dokumenttipolun :polku.
  Hylkää tagged-literalit ja muut kuin sopimuksen sallitut tietotyypit. Ei tulkitse
  JSONia erikseen: dokumentin tai katalogin kutsuja tarkistaa juurirakenteen."
  [teksti]
  (let [{:keys [arvo virheet duplikaatit]} (lue-edn-tulos teksti)]
    (cond (seq virheet) {:virheet virheet}
      (seq duplikaatit) {:virheet (viimeistele (duplikaattivirheet duplikaatit))}
      :else {:arvo arvo :virheet []})))

(defn tarkista
  "Validoi EDN-dokumenttitekstin. Juuren avaimet ovat avainsanoja; vanha JSON
  hylätään :vaara-formaatti-koodilla. Palauttaa {:virheet [] :puu puu}, tai
  {:virheet [virhe ...]}. Virhe sisältää :koodi, :polku, :viesti ja :korjaus."
  ([teksti] (tarkista nil teksti))
  ([annettu-katalogi teksti]
   (let [{:keys [arvo virheet duplikaatit]} (lue-edn-tulos teksti)]
     (cond
       (and (seq virheet) (#{:syntaksi :kielletty-arvo} (:koodi (first virheet))) (merkkijonojuuri? teksti))
       {:virheet (yksi-virhe :vaara-formaatti "Dokumentin juuren avainten on oltava avainsanoja." "Anna EDN-dokumentti.")}
       (seq virheet) {:virheet virheet}
       (and (map? arvo) (some string? (keys arvo)))
       {:virheet (yksi-virhe :vaara-formaatti "Dokumentin juuren avainten on oltava avainsanoja." "Anna EDN-dokumentti.")}
       (not (map? arvo)) {:virheet (yksi-virhe :vaara-tyyppi "Dokumentin juuren pitää olla map." "Anna EDN-map.")}
       :else
       (let [katalogi (or annettu-katalogi (katalogi))]
         (cond
           (not= (:formaattiversio katalogi) (:formaattiversio arvo))
           {:virheet (viimeistele [(virhe :tuntematon-formaattiversio [:formaattiversio]
                                     "Formaattiversio ei ole tuettu." "Käytä versiota 1.0.0.")])}
           (or (seq duplikaatit) (> (solmumaara (:puu arvo)) (:solmut rajat)))
           {:virheet (viimeistele (concat (duplikaattivirheet duplikaatit)
                                    (when (> (solmumaara (:puu arvo)) (:solmut rajat))
                                      [(virhe :liian-monta-solmua [:puu] "Puu ylittää solmurajan." "Pienennä puuta.")])))}
           :else
           (let [komponentit (komponentti-ja-asetukset katalogi)
                 avaimet (viimeistele (avainvirheet arvo []))
                 rakenne (if (seq avaimet) avaimet (viimeistele (rakennevirheet komponentit arvo)))
                 puu (:puu arvo)]
             (if (seq rakenne)
               {:virheet rakenne}
               (let [semantiikka (viimeistele (semantiikkavirheet komponentit puu))]
                 (if (seq semantiikka)
                   {:virheet semantiikka}
                   (let [simu (viimeistele (simulaattorivirheet puu))]
                     (if (seq simu) {:virheet simu} {:virheet [] :puu puu}))))))))))))
