(ns harja.tyokalut.design-sopimusero
  "Design-katalogien vertailu tunnuksittain."
  (:require [clojure.set :as set]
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
  (mapcat
    (fn [asetus]
      (let [a (get vanha asetus) b (get nykyinen asetus) tunnukset [id asetus]]
        (if (and a b)
          (concat
            (joukkoerot "asetusarvo" tunnukset (get a "arvot") (get b "arvot"))
            (for [kentta (avaimet (dissoc a "arvot") (dissoc b "arvot"))
                  :when (and (not= (get a kentta) (get b kentta))
                          (or (not= kentta "oletus")
                            (and (contains? a kentta) (contains? b kentta))))]
              (ero (if (= kentta "oletus") "oletus" "asetusmaaritys") "rikkova"
                (conj tunnukset kentta) (get a kentta) (get b kentta))))
          [(ero "asetus" (if a "rikkova" "yhteensopiva") tunnukset a b)])))
    (avaimet vanha nykyinen)))

(defn vertailurajoitteet [vanha nykyinen]
  (let [uudet (into {} (map (juxt #(get % "id") identity) (get nykyinen "komponentit")))]
    (vec (for [komponentti (sort-by #(get % "id") (get vanha "komponentit"))
               :let [id (get komponentti "id")]
               asetus (sort (keys (get komponentti "asetukset")))
               :let [vanha-asetus (get-in komponentti ["asetukset" asetus])
                     uusi-asetus (get-in uudet [id "asetukset" asetus])]
               :when (and uusi-asetus (or (not (contains? vanha-asetus "oletus"))
                                        (not (contains? uusi-asetus "oletus"))))]
           {"koodi" "oletus-ei-tiedossa" "tunnukset" [id asetus]
            "ohje" "Katalogi ei sisällä molempia oletuksia; muutosta ei voi päätellä."}))))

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
