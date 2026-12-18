(ns harja.tyokalut.design.ero
  "Design-katalogien vertailu tunnuksittain."
  (:require [cheshire.core :as json]
            [clojure.java.io :as io]
            [clojure.set :as set]
            [clojure.string :as str]
            [harja.tyokalut.design.katalogi :as vienti]
            [harja.tyokalut.design.validoi :as validoi]
            [harja.ui.perus.design-sopimus :as ds]))

(defn- komponentit-tunnuksittain [katalogi]
  (into {} (map (juxt :id identity)) (:komponentit katalogi)))

(defn- ratkaise-token [katalogi id nahdyt]
  (when (and (keyword? id) (not (contains? nahdyt id)))
    (when-let [token (get-in katalogi [:tokenit id])]
      (if-let [viittaus (:viittaus token)]
        (recur katalogi viittaus (conj nahdyt id))
        token))))

(defn- sidonnan-arvo [katalogi sanasto arvo]
  (let [sidonta (get-in katalogi [:sanastot sanasto :sidonnat arvo])]
    (cond
      (keyword? sidonta) (ratkaise-token katalogi sidonta #{})
      (map? sidonta) (into (sorted-map) (map (fn [[osa id]] [osa (ratkaise-token katalogi id #{})]) sidonta))
      :else nil)))

(defn- arvon-vaikutukset
  [[vanha-katalogi uusi-katalogi] vanha-asetus uusi-asetus arvo annettu? polku]
  (let [vanha-arvo (if annettu? arvo (:oletus vanha-asetus))
        uusi-arvo (if annettu? arvo (:oletus uusi-asetus))
        vanha-token (sidonnan-arvo vanha-katalogi (:sanasto vanha-asetus) vanha-arvo)
        uusi-token (sidonnan-arvo uusi-katalogi (:sanasto uusi-asetus) uusi-arvo)]
    (cond-> []
      (and (not annettu?)
        (contains? vanha-asetus :oletus)
        (contains? uusi-asetus :oletus)
        (not= vanha-arvo uusi-arvo))
      (conj {"koodi" "oletusmuutos"
             "polku" (ds/json-pointer polku)
             "vanha" vanha-arvo
             "nykyinen" uusi-arvo
             "odotus" uusi-arvo
             "korjaus" "Tarkista vastaako uusi oletus designin tarkoitusta."})

      (and vanha-token uusi-token (not= vanha-token uusi-token))
      (conj {"koodi" "tokenimuutos"
             "polku" (ds/json-pointer polku)
             "vanha" vanha-token
             "nykyinen" uusi-token
             "odotus" uusi-token
             "korjaus" "Tarkista visuaalinen vaikutus; älä korvaa arvoa automaattisesti."}))))

(declare ^:private asetusten-vaikutukset)

(defn- asetuksen-vaikutukset
  [katalogit vanha-asetus uusi-asetus arvo annettu? polku]
  (let [vanha-item (:alkio vanha-asetus)
        uusi-item (:alkio uusi-asetus)
        vanhat-avaimet (:avaimet vanha-asetus)
        uudet-avaimet (:avaimet uusi-asetus)]
    (cond
      (and (sequential? arvo) vanha-item uusi-item)
      (mapcat (fn [[indeksi item]]
                (asetuksen-vaikutukset katalogit vanha-item uusi-item
                  item true (conj polku indeksi)))
        (map-indexed vector arvo))

      (and (map? arvo) vanhat-avaimet uudet-avaimet)
      (asetusten-vaikutukset katalogit vanhat-avaimet uudet-avaimet arvo polku polku)

      :else
      (arvon-vaikutukset katalogit vanha-asetus uusi-asetus arvo annettu? polku))))

(defn- asetusten-vaikutukset
  [katalogit vanhat-asetukset uudet-asetukset arvot asetusten-polku oletusten-polku]
  (let [vanhat-avaimet (set (keys vanhat-asetukset))
        uudet-avaimet (set (keys uudet-asetukset))
        yhteiset-avaimet (sort (set/intersection vanhat-avaimet uudet-avaimet))]
    (mapcat (fn [avain]
              (let [annettu? (and (map? arvot) (contains? arvot avain))
                    ;; Jos asetusta ei ole annettu, näytetään sen sijaan komponentin tai rivin polku
                    polku (if annettu? (conj asetusten-polku avain) oletusten-polku)]
                (asetuksen-vaikutukset katalogit
                  (get vanhat-asetukset avain)
                  (get uudet-asetukset avain)
                  (get arvot avain)
                  annettu?
                  polku)))
      yhteiset-avaimet)))

(defn- komponentit-poluittain [komponentit polku]
  (when (sequential? komponentit)
    (mapcat (fn [[indeksi komponentti]]
              (when (map? komponentti)
                (let [komponentin-polku (conj polku indeksi)
                      lasten-polku (conj komponentin-polku :lapset)]
                  (cons [komponentin-polku komponentti]
                    (komponentit-poluittain (:lapset komponentti) lasten-polku)))))
      (map-indexed vector komponentit))))

(defn dokumentin-vaikutukset
  "Kertoo, muuttuuko dokumentissa käytetty token tai oletusarvo katalogin vaihtuessa"
  [vanha nykyinen dokumentti]
  (let [vanhat-komponentit (komponentit-tunnuksittain vanha)
        uudet-komponentit (komponentit-tunnuksittain nykyinen)
        komponentit (komponentit-poluittain (:puu dokumentti) [:puu])]
    (into []
      (mapcat (fn [[polku komponentti]]
                (let [id (:komponentti komponentti)
                      vanhat-asetukset (get-in vanhat-komponentit [id :asetukset])
                      uudet-asetukset (get-in uudet-komponentit [id :asetukset])]
                  (asetusten-vaikutukset [vanha nykyinen]
                    vanhat-asetukset
                    uudet-asetukset
                    (:asetukset komponentti)
                    (conj polku :asetukset)
                    polku))))
      komponentit)))

(defn- ero [tyyppi luokka tunnukset vanha nykyinen]
  {"tyyppi" tyyppi "luokka" luokka "tunnukset" tunnukset
   "vanha" vanha "nykyinen" nykyinen})

(defn- avaimet [a b]
  (sort (set/union (set (keys a)) (set (keys b)))))

(defn- puuttuvat-oletukset [tunnukset vanha nykyinen]
  (letfn [(puuttuvat [polku a b]
            (concat
              (when (and (map? a) (map? b)
                      (or (not (contains? a :oletus))
                        (not (contains? b :oletus))))
                [{"koodi" "oletus-ei-tiedossa"
                  "tunnukset" polku
                  "ohje" "Katalogi ei sisällä molempia oletuksia; muutosta ei voi päätellä."}])
              (when (and (map? (:alkio a)) (map? (:alkio b)))
                (puuttuvat (conj polku :alkio) (:alkio a) (:alkio b)))
              (when (and (map? (:avaimet a)) (map? (:avaimet b)))
                (let [yhteiset (sort (set/intersection (set (keys (:avaimet a)))
                                       (set (keys (:avaimet b)))))]
                  (mapcat (fn [avain]
                            (puuttuvat (conj polku :avaimet avain)
                              (get-in a [:avaimet avain])
                              (get-in b [:avaimet avain])))
                    yhteiset)))
              (when (and (sequential? (:vaihtoehdot a)) (sequential? (:vaihtoehdot b)))
                (mapcat (fn [[indeksi [vanha-vaihtoehto uusi-vaihtoehto]]]
                          (puuttuvat (conj polku :vaihtoehdot indeksi)
                            vanha-vaihtoehto uusi-vaihtoehto))
                  (map-indexed vector (map vector (:vaihtoehdot a) (:vaihtoehdot b)))))))]
    (puuttuvat tunnukset vanha nykyinen)))

(defn- karttaerot [tyyppi tunnukset vanha nykyinen]
  (for [id (avaimet vanha nykyinen)
        :let [a (get vanha id) b (get nykyinen id)]
        :when (not= a b)]
    (ero tyyppi (if (contains? vanha id) "rikkova" "yhteensopiva")
      (conj tunnukset id) a b)))

(defn- joukkoerot [tyyppi tunnukset vanha nykyinen]
  (let [a (set vanha) b (set nykyinen)]
    (concat
      (for [id (sort (set/difference a b))] (ero tyyppi "rikkova" (conj tunnukset id) id nil))
      (for [id (sort (set/difference b a))] (ero tyyppi "yhteensopiva" (conj tunnukset id) nil id)))))

(defn- asetus-erot [id vanha nykyinen]
  (letfn [(maaritys-erot [tunnukset a b]
            (concat
              (joukkoerot "asetusarvo" tunnukset (:arvot a) (:arvot b))
              (when (and (map? (:alkio a)) (map? (:alkio b)))
                (maaritys-erot (conj tunnukset :alkio) (:alkio a) (:alkio b)))
              (when (and (map? (:avaimet a)) (map? (:avaimet b)))
                (asetuskartta-erot (conj tunnukset :avaimet) (:avaimet a) (:avaimet b)))
              (mapcat (fn [kentta]
                        (when (and (not (and (contains? #{:alkio :avaimet} kentta)
                                          (map? (get a kentta)) (map? (get b kentta))))
                                (not= (get a kentta) (get b kentta))
                                (or (not= kentta :oletus)
                                  (and (contains? a kentta) (contains? b kentta))))
                          (if (and (= kentta :vaihtoehdot)
                                (sequential? (get a kentta))
                                (sequential? (get b kentta)))
                            (let [vanhat (get a kentta)
                                  uudet (get b kentta)
                                  yhteinen (min (count vanhat) (count uudet))]
                              (concat
                                (mapcat (fn [indeksi]
                                          (let [vanha-vaihtoehto (get vanhat indeksi)
                                                uusi-vaihtoehto (get uudet indeksi)]
                                            (if (and (map? vanha-vaihtoehto)
                                                  (map? uusi-vaihtoehto))
                                              (maaritys-erot (conj tunnukset kentta indeksi)
                                                vanha-vaihtoehto uusi-vaihtoehto)
                                              [(ero "asetusmaaritys" "rikkova"
                                                 (conj tunnukset kentta indeksi)
                                                 vanha-vaihtoehto uusi-vaihtoehto)])))
                                  (range yhteinen))
                                (for [indeksi (range yhteinen (max (count vanhat) (count uudet)))]
                                  (ero "asetusmaaritys" "rikkova"
                                    (conj tunnukset kentta indeksi)
                                    (get vanhat indeksi) (get uudet indeksi)))))
                            [(ero (if (= kentta :oletus) "oletus" "asetusmaaritys")
                               (if (= kentta :kuvaus) "yhteensopiva" "rikkova")
                               (conj tunnukset kentta) (get a kentta) (get b kentta))])))
                (avaimet (dissoc a :arvot) (dissoc b :arvot)))))
          (asetuskartta-erot [polku vanhat uudet]
            (mapcat (fn [asetus]
                      (let [a (get vanhat asetus) b (get uudet asetus) tunnukset (conj polku asetus)]
                        (if (and a b)
                          (maaritys-erot tunnukset a b)
                          [(ero "asetus" (if (or a (true? (:pakollinen b))) "rikkova" "yhteensopiva") tunnukset a b)])))
              (avaimet vanhat uudet)))]
    (asetuskartta-erot [id] vanha nykyinen)))

(defn- metadata-erot
  "Komponentin metadatan erot: design-tuki ja slotit."
  [id x y]
  (concat
    (let [a (:designTuki x) b (:designTuki y)]
      (when (and (contains? x :designTuki) (contains? y :designTuki) (not= a b))
        [(ero "designTuki" (if (and a (not b)) "rikkova" "yhteensopiva") [id :designTuki] a b)]))
    (when (and (contains? x :slotit) (contains? y :slotit))
      (joukkoerot "slotti" [id :slotit] (:slotit x) (:slotit y)))))

(defn vertailurajoitteet [vanha nykyinen]
  (let [uudet (komponentit-tunnuksittain nykyinen)]
    (vec (concat
           (mapcat (fn [komponentti]
                     (let [id (:id komponentti)
                           uusi-komponentti (get uudet id)]
                       (mapcat (fn [asetus]
                                 (when-let [uusi-asetus (get-in uusi-komponentti [:asetukset asetus])]
                                   (puuttuvat-oletukset [id asetus]
                                     (get-in komponentti [:asetukset asetus])
                                     uusi-asetus)))
                         (sort (keys (:asetukset komponentti))))))
             (sort-by :id (:komponentit vanha)))
           (for [komponentti (sort-by :id (:komponentit vanha))
                 :let [id (:id komponentti) uusi (get uudet id)]
                 :when uusi
                 kentta [:designTuki :slotit]
                 :when (not= (contains? komponentti kentta) (contains? uusi kentta))]
             {"koodi" "metadata-ei-tiedossa" "tunnukset" [id kentta]
              "ohje" "Katalogi ei sisällä molempia metatietoja; muutosta ei voi päätellä."})))))

(defn- komponenttierot [id x y]
  (if (and x y)
    (concat
      (metadata-erot id x y)
      ;; Jos komponentti saa vasta nyt design-tuen, sen asetukset eivät vaikuta vanhoihin tiedostoihin
      (when-not (or (false? (:designTuki x)) (false? (:designTuki y)))
        (concat
          (asetus-erot id (:asetukset x) (:asetukset y))
          (let [vanhat (set (:sallitutVanhemmat x))
                uudet (set (:sallitutVanhemmat y))]
            (concat
              (for [vanhempi (sort (set/difference vanhat uudet))]
                (ero "vanhempi" "rikkova" [id vanhempi] vanhempi nil))
              (for [vanhempi (sort (set/difference uudet vanhat))]
                (ero "vanhempi" "rikkova" [id vanhempi] nil vanhempi)))))))
    [(ero "komponentti" (if x "rikkova" "yhteensopiva") [id] x y)]))

(defn vertaile
  "Palauttaa vakaan listan katalogien eroista. Molemmat katalogit on tarkistettava ennen kutsua."
  [vanha nykyinen]
  (let [a (komponentit-tunnuksittain vanha)
        b (komponentit-tunnuksittain nykyinen)]
    (vec
      (concat
        (mapcat #(komponenttierot % (get a %) (get b %)) (avaimet a b))
        (karttaerot "token" [] (:tokenit vanha) (:tokenit nykyinen))
        (mapcat (fn [id]
                  (let [x (get-in vanha [:sanastot id]) y (get-in nykyinen [:sanastot id])]
                    (if (and x y)
                      (concat (joukkoerot "sanastoarvo" [id] (:arvot x) (:arvot y))
                        (when (not= (:oletus x) (:oletus y))
                          [(ero "sanastooletus" "rikkova" [id] (:oletus x) (:oletus y))])
                        (karttaerot "sidonta" [id] (:sidonnat x) (:sidonnat y)))
                      [(ero "sanasto" (if x "rikkova" "yhteensopiva") [id] x y)])))
          (avaimet (:sanastot vanha) (:sanastot nykyinen)))))))

(defn- lue-edn [teksti]
  (let [{:keys [arvo virheet]} (ds/lue-edn teksti)]
    (if-let [virhe (first virheet)]
      (throw (ex-info (or (:viesti virhe) "EDN-syötettä ei voi lukea.") virhe))
      arvo)))

(defn- tunnuslista? [x]
  (and (vector? x) (every? keyword? x) (= (count x) (count (set x)))))

(defn- asetus? [x]
  (and (map? x) (keyword? (:tyyppi x))
    (or (not (contains? x :arvot))
      (let [arvot (:arvot x)]
        (if (= :numero (:tyyppi x))
          (and (vector? arvot) (every? number? arvot)
            (= (count arvot) (count (set (map #(if (zero? %) 0.0 (double %)) arvot)))))
          (tunnuslista? arvot))))
    (or (not (contains? x :alkio)) (asetus? (:alkio x)))
    (or (not (contains? x :avaimet))
      (and (map? (:avaimet x)) (every? asetus? (vals (:avaimet x)))))
    (or (not (contains? x :vaihtoehdot))
      (and (vector? (:vaihtoehdot x)) (every? asetus? (:vaihtoehdot x))))
    (or (not (contains? x :sanasto)) (keyword? (:sanasto x)))
    (or (not (contains? x :oletus)) (nil? (:oletus x))
      (keyword? (:oletus x)) (string? (:oletus x))
      (number? (:oletus x)) (boolean? (:oletus x)))))

(defn- sanasto? [x]
  (and (map? x) (tunnuslista? (:arvot x))
    (contains? x :oletus)
    (or (nil? (:oletus x)) (keyword? (:oletus x)))
    (or (not (contains? x :sidonnat))
      (and (map? (:sidonnat x))
        (every? #(or (keyword? %) (and (map? %) (every? keyword? (vals %))))
          (vals (:sidonnat x)))))))

(defn- turvallinen-katalogi [teksti katalogiversio]
  (let [k (try (lue-edn teksti)
            (catch Exception e
              (throw (ex-info "Vertailukatalogi ei ole kelvollista EDN:ää."
                       {:koodi :vaara-formaatti} e))))
        komponentit (:komponentit k)]
    (when (and (map? k) (contains? k :sisaltotunniste))
      (throw (ex-info "Tallennetun tunnisteen sisältävä vanha katalogi ei ole vertailukelpoinen; käytä tunnisteetonta design-katalogia."
               {:koodi :vaara-formaatti})))
    (when (and (sequential? komponentit)
            (some (fn [komponentti]
                    (and (map? komponentti)
                      (some #(and (keyword? %) (str/starts-with? (name %) "tuotanto"))
                        (keys komponentti)))) komponentit))
      (throw (ex-info "Täysi tuotantometadataa sisältävä katalogi ei ole vertailukelpoinen; käytä kavennettua design-katalogia."
               {:koodi :vaara-formaatti})))
    (when-not (and (map? k)
                (ds/formaattiversio-yhteensopiva? (:formaattiversio k) katalogiversio)
                (map? (:tokenit k)) (map? (:sanastot k))
                (vector? komponentit)
                (every? #(and (map? %) (keyword? (:id %))
                           (map? (:asetukset %))
                           (every? asetus? (vals (:asetukset %)))
                           (tunnuslista? (:sallitutVanhemmat %))) komponentit)
                (= (count komponentit) (count (set (map #(:id %) komponentit))))
                (every? #(and (map? %) (keyword? (:tyyppi %))
                           (or (string? (:arvo %)) (keyword? (:viittaus %))))
                  (vals (:tokenit k)))
                (every? sanasto? (vals (:sanastot k))))
      (throw (ex-info "Vertailukatalogi ei ole tuetun EDN-muotoinen." {:koodi :vaara-formaatti})))
    k))

(defn- validointihavainto [{:keys [koodi korjaus] :as virhe}]
  (let [havainto (assoc virhe :odotus korjaus)]
    (if (= koodi :tuntematon-formaattiversio)
      (assoc havainto :korjaus
        "Älä vaihda vain versionumeroa; selvitä formaatin muunnos ennen validointia.")
      havainto)))

(defn- json-tuloste [x]
  (str (json/generate-string x) "\n"))

(defn- eroraportti [argumentit stdin]
  (let [[_ polku vanha-polku] argumentit
        teksti (validoi/lue-syote polku stdin)
        virheet (:virheet (ds/tarkista teksti))
        nykyinen (turvallinen-katalogi (get (vienti/edn-tuotokset) vienti/katalogi-polku)
                   (:formaattiversio (ds/katalogi)))
        vanha (when (and vanha-polku (.isFile (io/file vanha-polku)))
                (turvallinen-katalogi (validoi/lue-tiedosto vanha-polku) (:formaattiversio nykyinen)))
        este? (some #{:liian-iso :liian-syva :json-syntaksi :edn-syntaksi :syntaksi :vaara-formaatti
                      :duplikaattiavain :liian-monta-solmua :tuntematon-formaattiversio} (map :koodi virheet))
        dokumentti (when-not este? (try (lue-edn teksti) (catch Exception _ nil)))
        tunniste (:sisaltotunniste dokumentti)
        nykyinen-tunniste (vienti/sisaltotunniste nykyinen)
        vanha-tunniste (when vanha (vienti/sisaltotunniste vanha))
        vaaran-dokumentin-tunniste? (and (string? tunniste) vanha-tunniste
                                      (not= tunniste vanha-tunniste))
        raportti {"vertailupohja" (if vanha "annettu" "puuttuu")
                  "sisaltotunniste" (when dokumentti
                                      {"tila" (cond (nil? tunniste) "puuttuu"
                                                (not (string? tunniste)) "virheellinen"
                                                (= tunniste nykyinen-tunniste) "sama"
                                                :else "poikkeaa")
                                       "vanha" (when (string? tunniste) tunniste)
                                       "nykyinen" nykyinen-tunniste})
                  "erot" (if vanha (vertaile vanha nykyinen) [])
                  "vertailurajoitteet" (cond-> (if vanha (vertailurajoitteet vanha nykyinen) [])
                                         (and vanha-polku (not vanha))
                                         (conj {"koodi" "vertailupohja-puuttuu"
                                                "ohje" "Tarkista vanhan katalogin tiedostopolku."})
                                         vaaran-dokumentin-tunniste?
                                         (conj {"koodi" "vertailupohjan-tunniste-poikkeaa"
                                                "ohje" "Vertailupohja ei vastaa dokumentin tunnistetta."})
                                         (and vanha dokumentti (not (string? tunniste)))
                                         (conj {"koodi" "vertailupohjan-yhteys-varmistamaton"
                                                "ohje" "Varmista, että katalogi kuuluu dokumenttiin."}))
                  "havainnot" (into (mapv validointihavainto virheet)
                                (when (and vanha
                                        dokumentti
                                        (or (nil? tunniste) (string? tunniste))
                                        (not vaaran-dokumentin-tunniste?))
                                  (dokumentin-vaikutukset vanha nykyinen dokumentti)))}]
    {:koodi (if (seq virheet) 1 0) :tuloste (json-tuloste raportti)}))

(defn suorita
  "Muodostaa eroraportin komentoriviargumenteista."
  [argumentit stdin]
  (try
    (eroraportti argumentit stdin)
    (catch clojure.lang.ExceptionInfo e
      (if (= :liian-suuri (:koodi (ex-data e)))
        {:koodi 1
         :tuloste (json-tuloste {"havainnot" [{"koodi" "liian-suuri" "polku" ""
                                               "odotus" (str "Enintään " (:tavut ds/rajat) " tavua")
                                               "korjaus" "Pienennä syötettä."}]})}
        {:koodi 2
         :tuloste (json-tuloste {"virhe" (ex-message e)
                                 "koodi" (some-> e ex-data :koodi name)
                                 "ohje" "Tarkista tiedostot ja vertailukatalogin formaatti."})}))
    (catch Exception e
      {:koodi 2
       :tuloste (json-tuloste {"virhe" "Syötettä tai vertailukatalogia ei voitu lukea."
                               "ohje" "Tarkista tiedostot, EDN ja vertailukatalogin formaatti."})})))
