(ns harja.tyokalut.design.ero
  "Design-katalogien vertailu tunnuksittain."
  (:require [cheshire.core :as json]
            [clojure.java.io :as io]
            [clojure.set :as set]
            [harja.tyokalut.design.katalogi :as vienti]
            [harja.tyokalut.design.validoi :as validoi]
            [harja.ui.perus.design-sopimus :as ds]))

(defn- ratkaise-token [katalogi id nahdyt]
  (when (and (string? id) (not (contains? nahdyt id)))
    (when-let [token (get-in katalogi ["tokenit" id])]
      (if-let [viittaus (get token "viittaus")]
        (ratkaise-token katalogi viittaus (conj nahdyt id))
        token))))

(defn- sidonnan-arvo [katalogi sanasto arvo]
  (let [sidonta (get-in katalogi ["sanastot" sanasto "sidonnat" arvo])]
    (cond
      (string? sidonta) (ratkaise-token katalogi sidonta #{})
      (map? sidonta) (into (sorted-map) (map (fn [[osa id]] [osa (ratkaise-token katalogi id #{})]) sidonta))
      :else nil)))

(defn dokumentin-vaikutukset
  "Tunnistaa käytettyjen arvojen ja pois jätettyjen kanonisten oletusten visuaaliset muutokset."
  [vanha nykyinen dokumentti]
  (let [komponentit #(into {} (map (juxt (fn [x] (get x "id")) identity) (get % "komponentit")))
        a (komponentit vanha) b (komponentit nykyinen)]
    (letfn [(kay [solmu polku]
              (when (map? solmu)
                (let [id (get solmu "komponentti")
                      asetukset (get solmu "asetukset")
                      vanhat (get-in a [id "asetukset"])
                      uudet (get-in b [id "asetukset"])]
                  (concat
                    (mapcat
                      (fn [asetus]
                        (let [x (get vanhat asetus) y (get uudet asetus)
                              annettu? (and (map? asetukset) (contains? asetukset asetus))
                              arvo-a (if annettu? (get asetukset asetus) (get x "oletus"))
                              arvo-b (if annettu? (get asetukset asetus) (get y "oletus"))
                              polku' (if annettu? (conj polku "asetukset" asetus) polku)
                              vanha-arvo (sidonnan-arvo vanha (get x "sanasto") arvo-a)
                              uusi-arvo (sidonnan-arvo nykyinen (get y "sanasto") arvo-b)]
                          (concat
                            (when (and (not annettu?) (contains? x "oletus") (contains? y "oletus") (not= arvo-a arvo-b))
                              [{"koodi" "oletusmuutos" "polku" (ds/json-pointer polku')
                                "vanha" arvo-a "nykyinen" arvo-b "odotus" (get y "oletus")
                                "korjaus" "Tarkista vastaako uusi oletus designin tarkoitusta."}])
                            (when (and vanha-arvo uusi-arvo (not= vanha-arvo uusi-arvo))
                              [{"koodi" "tokenimuutos" "polku" (ds/json-pointer polku')
                                "vanha" vanha-arvo "nykyinen" uusi-arvo "odotus" uusi-arvo
                                "korjaus" "Tarkista visuaalinen vaikutus; älä korvaa arvoa automaattisesti."}]))))
                      (sort (set/intersection (set (keys vanhat)) (set (keys uudet)))))
                    (when (sequential? (get solmu "lapset"))
                      (mapcat (fn [i lapsi] (kay lapsi (conj polku "lapset" i)))
                        (range) (get solmu "lapset")))))))]
      (vec (when (sequential? (get dokumentti "puu"))
             (mapcat (fn [i solmu] (kay solmu ["puu" i])) (range) (get dokumentti "puu")))))))

(defn- ero [tyyppi luokka tunnukset vanha nykyinen]
  {"tyyppi" tyyppi "luokka" luokka "tunnukset" tunnukset
   "vanha" vanha "nykyinen" nykyinen})

(defn- avaimet [a b]
  (sort (set/union (set (keys a)) (set (keys b)))))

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
              (joukkoerot "asetusarvo" tunnukset (get a "arvot") (get b "arvot"))
              (when (and (map? (get a "alkio")) (map? (get b "alkio")))
                (maaritys-erot (conj tunnukset "alkio") (get a "alkio") (get b "alkio")))
              (when (and (map? (get a "avaimet")) (map? (get b "avaimet")))
                (asetuskartta-erot (conj tunnukset "avaimet") (get a "avaimet") (get b "avaimet")))
              (for [kentta (avaimet (dissoc a "arvot") (dissoc b "arvot"))
                    :when (and (not (and (contains? #{"alkio" "avaimet"} kentta)
                                      (map? (get a kentta)) (map? (get b kentta))))
                            (not= (get a kentta) (get b kentta))
                            (or (not= kentta "oletus")
                              (and (contains? a kentta) (contains? b kentta))))]
                (ero (if (= kentta "oletus") "oletus" "asetusmaaritys") "rikkova"
                  (conj tunnukset kentta) (get a kentta) (get b kentta)))))
          (asetuskartta-erot [polku vanhat uudet]
            (mapcat (fn [asetus]
                      (let [a (get vanhat asetus) b (get uudet asetus) tunnukset (conj polku asetus)]
                        (if (and a b)
                          (maaritys-erot tunnukset a b)
                          [(ero "asetus" (if (or a (true? (get b "pakollinen"))) "rikkova" "yhteensopiva") tunnukset a b)])))
              (avaimet vanhat uudet)))]
    (asetuskartta-erot [id] vanha nykyinen)))

(defn- sisakkaiset-erot [tyyppi tunnukset vanha nykyinen]
  (if (and (map? vanha) (map? nykyinen))
    (mapcat (fn [avain]
              (let [a (get vanha avain)
                    b (get nykyinen avain)
                    polku (conj tunnukset avain)]
                (if (and (contains? vanha avain) (contains? nykyinen avain))
                  (sisakkaiset-erot tyyppi polku a b)
                  [(ero tyyppi
                     (if (and (not (contains? vanha avain)) (map? b) (false? (get b "pakollinen?")))
                       "yhteensopiva" "rikkova")
                     polku a b)])))
      (avaimet vanha nykyinen))
    (when (not= vanha nykyinen)
      [(ero tyyppi "rikkova" tunnukset vanha nykyinen)])))

(defn- metadata-erot
  "Komponentin laajennetun metadatan erot: design-tuki, slotit ja tuotantoasetukset."
  [id x y]
  (concat
    (let [a (get x "designTuki") b (get y "designTuki")]
      (when (and (contains? x "designTuki") (contains? y "designTuki") (not= a b))
        [(ero "designTuki" (if (and a (not b)) "rikkova" "yhteensopiva") [id "designTuki"] a b)]))
    (when (and (contains? x "slotit") (contains? y "slotit"))
      (joukkoerot "slotti" [id "slotit"] (get x "slotit") (get y "slotit")))
    (when (and (contains? x "tuotantoAsetukset") (contains? y "tuotantoAsetukset"))
      (sisakkaiset-erot "tuotantoasetus" [id] (get x "tuotantoAsetukset") (get y "tuotantoAsetukset")))))

(defn vertailurajoitteet [vanha nykyinen]
  (let [uudet (into {} (map (juxt #(get % "id") identity) (get nykyinen "komponentit")))]
    (vec (concat
           (for [komponentti (sort-by #(get % "id") (get vanha "komponentit"))
                 :let [id (get komponentti "id")]
                 asetus (sort (keys (get komponentti "asetukset")))
                 :let [vanha-asetus (get-in komponentti ["asetukset" asetus])
                       uusi-asetus (get-in uudet [id "asetukset" asetus])]
                 :when (and uusi-asetus (or (not (contains? vanha-asetus "oletus"))
                                          (not (contains? uusi-asetus "oletus"))))]
             {"koodi" "oletus-ei-tiedossa" "tunnukset" [id asetus]
              "ohje" "Katalogi ei sisällä molempia oletuksia; muutosta ei voi päätellä."})
           (for [komponentti (sort-by #(get % "id") (get vanha "komponentit"))
                 :let [id (get komponentti "id") uusi (get uudet id)]
                 :when uusi
                 kentta ["designTuki" "slotit" "tuotantoAsetukset"]
                 :when (not= (contains? komponentti kentta) (contains? uusi kentta))]
             {"koodi" "metadata-ei-tiedossa" "tunnukset" [id kentta]
              "ohje" "Katalogi ei sisällä molempia metatietoja; muutosta ei voi päätellä."})))))

(defn vertaile
  "Palauttaa vakaan listan katalogien eroista. Molemmat katalogit on tarkistettava ennen kutsua."
  [vanha nykyinen]
  (let [komponentit #(into {} (map (juxt (fn [x] (get x "id")) identity) (get % "komponentit")))
        a (komponentit vanha) b (komponentit nykyinen)]
    (vec
      (concat
        (mapcat (fn [id]
                  (let [x (get a id) y (get b id)]
                    (if (and x y)
                      (concat (asetus-erot id (get x "asetukset") (get y "asetukset"))
                        (metadata-erot id x y)
                        (map #(assoc % "luokka" "rikkova")
                          (joukkoerot "vanhempi" [id] (get x "sallitutVanhemmat") (get y "sallitutVanhemmat"))))
                      [(ero "komponentti" (if x "rikkova" "yhteensopiva") [id] x y)])))
          (avaimet a b))
        (karttaerot "token" [] (get vanha "tokenit") (get nykyinen "tokenit"))
        (mapcat (fn [id]
                  (let [x (get-in vanha ["sanastot" id]) y (get-in nykyinen ["sanastot" id])]
                    (if (and x y)
                      (concat (joukkoerot "sanastoarvo" [id] (get x "arvot") (get y "arvot"))
                        (when (not= (get x "oletus") (get y "oletus"))
                          [(ero "sanastooletus" "rikkova" [id] (get x "oletus") (get y "oletus"))])
                        (karttaerot "sidonta" [id] (get x "sidonnat") (get y "sidonnat")))
                      [(ero "sanasto" (if x "rikkova" "yhteensopiva") [id] x y)])))
          (avaimet (get vanha "sanastot") (get nykyinen "sanastot")))))))

(defn- tunnuslista? [x]
  (and (vector? x) (every? string? x) (= (count x) (count (set x)))))

(defn- asetus? [x]
  (and (map? x) (string? (get x "tyyppi"))
    (or (not (contains? x "arvot")) (tunnuslista? (get x "arvot")))
    (or (not (contains? x "sanasto")) (string? (get x "sanasto")))
    (or (not (contains? x "oletus")) (nil? (get x "oletus"))
      (string? (get x "oletus")) (number? (get x "oletus")) (boolean? (get x "oletus")))))

(defn- sanasto? [x]
  (and (map? x) (tunnuslista? (get x "arvot"))
    (contains? x "oletus")
    (or (nil? (get x "oletus")) (string? (get x "oletus")))
    (or (not (contains? x "sidonnat"))
      (and (map? (get x "sidonnat"))
        (every? #(or (string? %) (and (map? %) (every? string? (vals %))))
          (vals (get x "sidonnat")))))))

(defn- turvallinen-katalogi [teksti]
  (let [tehdas (doto (com.fasterxml.jackson.core.JsonFactory.)
                 (.enable com.fasterxml.jackson.core.JsonParser$Feature/STRICT_DUPLICATE_DETECTION))]
    (with-open [parseri (.createParser tehdas ^String teksti)]
      (loop [syvyys 0]
        (when-let [token (.nextToken parseri)]
          (let [uusi (+ syvyys (cond (.isStructStart token) 1 (.isStructEnd token) -1 :else 0))]
            (when (> uusi (:syvyys ds/rajat))
              (throw (ex-info "Katalogi ylittää syvyysrajan." {})))
            (recur uusi)))))
    (let [arvot (doall (json/parsed-seq (java.io.StringReader. teksti) false))
          k (first arvot)
          komponentit (get k "komponentit")]
      (when-not (and (= 1 (count arvot)) (map? k)
                  (= (get (ds/katalogi) "formaattiversio") (get k "formaattiversio"))
                  (map? (get k "tokenit")) (map? (get k "sanastot"))
                  (vector? komponentit)
                  (every? #(and (map? %) (string? (get % "id"))
                             (map? (get % "asetukset"))
                             (every? asetus? (vals (get % "asetukset")))
                             (tunnuslista? (get % "sallitutVanhemmat"))) komponentit)
                  (= (count komponentit) (count (set (map #(get % "id") komponentit))))
                  (every? #(and (map? %) (string? (get % "tyyppi"))
                             (or (string? (get % "arvo")) (string? (get % "viittaus"))))
                    (vals (get k "tokenit")))
                  (every? sanasto? (vals (get k "sanastot"))))
        (throw (ex-info "Vertailukatalogi ei ole tuetun muotoinen." {})))
      k)))

(defn- json-yhteensopiva [x]
  (cond
    (keyword? x) (name x)
    (map? x) (into {} (map (fn [[k v]] [(name k) (json-yhteensopiva v)]) x))
    (sequential? x) (mapv json-yhteensopiva x)
    :else x))

(defn- eroraportti [argumentit stdin]
  (let [[_ polku vanha-polku] argumentit
        teksti (validoi/lue-syote polku stdin)
        virheet (:virheet (ds/tarkista teksti))
        nykyinen (json/parse-string (get (vienti/json-tuotokset) vienti/katalogi-polku))
        vanha (when (and vanha-polku (.isFile (io/file vanha-polku)))
                (turvallinen-katalogi (validoi/lue-tiedosto vanha-polku)))
        este? (some #{:liian-iso :liian-syva :json-syntaksi :duplikaattiavain
                      :liian-monta-solmua :tuntematon-formaattiversio} (map :koodi virheet))
        dokumentti (when-not este? (json/parse-string teksti))
        tunniste (get dokumentti "sisaltotunniste")
        vanha-tunniste (get vanha "sisaltotunniste")
        laskettu (when vanha-tunniste
                   (str "sha256:" (vienti/sha256 (vienti/json-teksti (dissoc vanha "sisaltotunniste")))))
        vaaran-katalogin-tunniste? (and vanha-tunniste (not= vanha-tunniste laskettu))
        vaaran-dokumentin-tunniste? (and (string? tunniste) (string? vanha-tunniste)
                                      (not= tunniste vanha-tunniste))
        raportti {"vertailupohja" (if vanha "annettu" "puuttuu")
                  "sisaltotunniste" (when dokumentti
                                      {"tila" (cond (nil? tunniste) "puuttuu"
                                                (not (string? tunniste)) "virheellinen"
                                                (= tunniste (get nykyinen "sisaltotunniste")) "sama"
                                                :else "poikkeaa")
                                       "vanha" (when (string? tunniste) tunniste)
                                       "nykyinen" (get nykyinen "sisaltotunniste")})
                  "erot" (if vanha (vertaile vanha nykyinen) [])
                  "vertailurajoitteet" (cond-> (if vanha (vertailurajoitteet vanha nykyinen) [])
                                         (and vanha-polku (not vanha))
                                         (conj {"koodi" "vertailupohja-puuttuu"
                                                "ohje" "Tarkista vanhan katalogin tiedostopolku."})
                                         vaaran-katalogin-tunniste?
                                         (conj {"koodi" "vertailupohjan-sisalto-poikkeaa"
                                                "ohje" "Vertailupohjan tunniste ei vastaa sen sisältöä."})
                                         vaaran-dokumentin-tunniste?
                                         (conj {"koodi" "vertailupohjan-tunniste-poikkeaa"
                                                "ohje" "Vertailupohja ei vastaa dokumentin tunnistetta."})
                                         (and vanha dokumentti (or (nil? tunniste) (nil? vanha-tunniste)))
                                         (conj {"koodi" "vertailupohjan-yhteys-varmistamaton"
                                                "ohje" "Varmista, että katalogi kuuluu dokumenttiin."}))
                  "havainnot" (into (mapv (fn [v]
                                            (cond-> (assoc (json-yhteensopiva v) "odotus" (:korjaus v))
                                              (= :tuntematon-formaattiversio (:koodi v))
                                              (assoc "korjaus" "Älä vaihda vain versionumeroa; selvitä formaatin muunnos ennen validointia.")))
                                      virheet)
                                (if (and vanha dokumentti (not vaaran-katalogin-tunniste?)
                                      (not vaaran-dokumentin-tunniste?))
                                  (dokumentin-vaikutukset vanha nykyinen dokumentti) []))}]
    {:koodi (if (seq virheet) 1 0) :json? true :tuloste (vienti/json-teksti raportti)}))

(defn suorita
  "Muodostaa eroraportin komentoriviargumenteista."
  [argumentit stdin]
  (try
    (eroraportti argumentit stdin)
    (catch clojure.lang.ExceptionInfo e
      (if (= :liian-suuri (:koodi (ex-data e)))
        {:koodi 1 :json? true
         :tuloste (vienti/json-teksti {"havainnot" [{"koodi" "liian-suuri" "polku" ""
                                                     "odotus" (str "Enintään " (:tavut ds/rajat) " tavua")
                                                     "korjaus" "Pienennä syötettä."}]})}
        {:koodi 2 :json? true
         :tuloste (vienti/json-teksti {"virhe" (ex-message e)
                                       "ohje" "Tarkista tiedostot ja vertailukatalogin formaatti."})}))
    (catch Exception e
      {:koodi 2 :json? true
       :tuloste (vienti/json-teksti {"virhe" "Syötettä tai vertailukatalogia ei voitu lukea."
                                     "ohje" "Tarkista tiedostot, JSON ja vertailukatalogin formaatti."})})))
