(ns harja.ui.perus.asetusvalidointi
  "Komponentin asetussopimuksen ajaminen rekisterin `:asetukset`-datasta.

  Rekisteri on komponentin API:n ainoa kuvaus. Komponentit kutsuvat `varmista!`:a ja simulaattori
  `asetusvirheet`:ia, joten asetuksen tyyppi, sallitut arvot, pakollisuus ja tuntemattomat avaimet
  tarkistetaan kaikkialla samalla tavalla eikä niitä kopioida `:pre`-ehtoihin tai simulaattoriin.

  Asetuksen kuvauksessa (`:asetukset`-kartan arvo) tarkistuksia ohjaavat avaimet:
  - `:tyyppi`: ks. `harja.ui.perus.rekisteri/asetustyypit`. `:hiccup`, `:atomi` ja `:muu` hyväksyvät
    minkä tahansa arvon.
  - `:pakollinen?`: arvo pitää antaa. `:muu`-tyypillä riittää, että avain on olemassa.
  - `:pakollinen-kun`: toisen asetuksen avain. Asetus on pakollinen, kun sen arvo on tosi.
  - `:arvot` tai `:sanasto`: sallittujen arvojen joukko, suoraan tai sanaston kautta.
  - `:ei-tyhja?`: merkkijono ei saa olla tyhjä tai pelkkää tyhjää.
  - `:kuvio`: merkkijonon on vastattava annettua säännöllistä lauseketta.
  - `:kokonaisluku?`, `:minimi` ja `:maksimi`: luvun kokonaisluku- ja suuruusrajaukset.
  - `:avaimet`: `:map`-tyypin sisäiset asetukset samassa muodossa. Muut avaimet hylätään.
  - `:alkio`: `:vektori`-tyypin jokaisen alkion kuvaus.
  - `:vaihtoehdot`: `:yksi-naista`-tyypin vaihtoehtoiset kuvaukset, joista yksi vastaa arvoa.

  Valinnainen asetus, jonka arvo on nil, vastaa annettua mutta puuttuvaa asetusta, kun tyyppi on
  `:merkkijono`, `:funktio`, `:hiccup`, `:map`, `:vektori`, `:atomi` tai `:muu`. Enum-, boolean- ja
  numeroasetuksessa nil hylätään, koska komponentin `:or`-oletus ei korvaa eksplisiittistä nil:iä.

  Rekursiiviset rakenteet (esim. `puu`) eivät sovi tähän kuvaukseen. Ne säilyttävät oman
  tarkistuksensa komponentissa."
  (:require [clojure.string :as str]
            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.ui.perus.sanasto :as sanasto]))

(def ^:private tyyppitarkistukset
  {:merkkijono string?
   :numero number?
   :boolean boolean?
   :keyword keyword?
   :map map?
   :vektori vector?
   :funktio fn?})

(def ^:private nil-sallivat-tyypit
  #{:merkkijono :funktio :hiccup :map :vektori :atomi :muu})

(defn- polku-teksti
  "Asetuksen polku luettavassa muodossa, esim. `:rivit[0].sisennys`."
  [polku]
  (reduce (fn [teksti osa]
            (cond
              (number? osa) (str teksti "[" osa "]")
              (str/blank? teksti) (str osa)
              ;; Mapin avain voi olla myös vektori
              :else (str
                      teksti "."
                      (if (keyword? osa)
                        (name osa)
                        (str osa)))))
    ""
    polku))

(defn- virhe
  "Virhe koneellisessa muodossa: `koodi` kertoo virhetyypin, `polku` asetuskartan polun."
  [koodi polku viesti]
  {:koodi koodi :polku polku :viesti viesti})

(defn- sallitut-arvot [{:keys [arvot] sanasto-id :sanasto}]
  (or arvot (get-in sanasto/sanastot [sanasto-id :arvot])))

(defn- jarjesta [kartta]
  (sort-by (comp str key) kartta))

(declare ^:private asetusten-virheet)

(defn- arvon-virheet [nimi polku {:keys [tyyppi ei-tyhja? avaimet alkio] :as kuvaus} arvo konteksti]
  (let [teksti (polku-teksti polku)
        checkbox-valinnat? (and (= "checkbox-pudotusvalikko" nimi)
                             (= :valinnat (peek polku)))
        tarkista (if (and checkbox-valinnat? (= :vektori tyyppi))
                   sequential?
                   (get (:tyyppitarkistukset konteksti) tyyppi (get tyyppitarkistukset tyyppi)))
        sallitut (sallitut-arvot kuvaus)
        ohita-arvo? (:ohita-arvo? konteksti)]
    (cond
      ;; Tarkista myös nil, jos se on vectorin sisällä
      ;; Esimerkiksi [nil] ei kelpaa gridin riveiksi, koska jokaisen rivin pitää olla map
      (and (nil? arvo) (not (number? (peek polku))) (contains? nil-sallivat-tyypit tyyppi)) []
      (and ohita-arvo? (ohita-arvo? arvo)) []
      (and (= :yksi-naista tyyppi) (nil? arvo))
      [(virhe :vaara-tyyppi polku (str nimi ": asetus " teksti " ei vastaa sallittuja vaihtoehtoja"))]
      (= :yksi-naista tyyppi)
      (let [tulokset (mapv (fn [vaihtoehto]
                             [vaihtoehto (arvon-virheet nimi polku vaihtoehto arvo konteksti)])
                       (:vaihtoehdot kuvaus))]
        (if (some (comp empty? second) tulokset)
          []
          (or (some (fn [[vaihtoehto virheet]]
                      (when-let [pred (get tyyppitarkistukset (:tyyppi vaihtoehto))]
                        (when (pred arvo) virheet)))
                tulokset)
            [(virhe :vaara-tyyppi polku (str nimi ": asetus " teksti " ei vastaa sallittuja vaihtoehtoja"))])))
      (and tarkista (not (tarkista arvo)))
      [(virhe :vaara-tyyppi polku (str nimi ": asetus " teksti " on väärän tyyppinen; odotettiin " tyyppi))]
      (and (:kokonaisluku? kuvaus)
        (not (and (number? arvo) (== arvo #?(:clj (Math/floor (double arvo)) :cljs (js/Math.floor arvo))))))
      [(virhe :vaara-tyyppi polku (str nimi ": asetus " teksti " vaatii kokonaisluvun"))]
      (and (number? arvo) (contains? kuvaus :minimi) (< arvo (:minimi kuvaus)))
      [(virhe :tuntematon-arvo polku (str nimi ": asetus " teksti " on pienempi kuin sallittu minimi " (:minimi kuvaus)))]
      (and (number? arvo) (contains? kuvaus :maksimi) (> arvo (:maksimi kuvaus)))
      [(virhe :tuntematon-arvo polku (str nimi ": asetus " teksti " on suurempi kuin sallittu maksimi " (:maksimi kuvaus)))]
      (and (set? sallitut)
        (not (or (contains? sallitut arvo)
               (and (number? arvo) (some #(and (number? %) (== % arvo)) sallitut)))))
      [(virhe :tuntematon-arvo polku (str nimi ": asetus " teksti " sisältää tuntemattoman arvon " (pr-str arvo)))]
      (and (:kuvio kuvaus) (string? arvo) (not (re-matches (re-pattern (:kuvio kuvaus)) arvo)))
      [(virhe :virheellinen-kuvio polku (str nimi ": asetus " teksti " ei vastaa kuviota " (:kuvio kuvaus)))]
      (and ei-tyhja? (string? arvo) (str/blank? arvo))
      [(virhe :tyhja polku (str nimi ": asetus " teksti " ei saa olla tyhjä"))]
      (and avaimet (map? arvo))
      ;; Dynaamiset avaimet (esim. muokkausgridin rivien sarakeavaimet) validoi kutsuja itse.
      (asetusten-virheet nimi polku avaimet
        (if (:dynaaminen? kuvaus) (select-keys arvo (keys avaimet)) arvo) konteksti)
      (and alkio (or (vector? arvo) (and checkbox-valinnat? (sequential? arvo))))
      (into []
        (mapcat (fn [indeksi alkion-arvo]
                  (arvon-virheet nimi (conj polku indeksi) alkio alkion-arvo konteksti))
          (range)
          arvo))
      :else [])))

(defn- annettu? [{:keys [tyyppi]} kartta avain]
  (if (= :muu tyyppi)
    (contains? kartta avain)
    (some? (get kartta avain))))

(defn- puuttuvan-virhe [nimi polku avain kuvaus kartta]
  (let [teksti (polku-teksti (conj polku avain))
        ehto (:pakollinen-kun kuvaus)]
    (cond
      (annettu? kuvaus kartta avain) nil
      (:pakollinen? kuvaus)
      (virhe :puuttuu (conj polku avain) (str nimi ": pakollinen asetus " teksti " puuttuu"))
      (and ehto (get kartta ehto))
      (virhe :puuttuu (conj polku avain)
        (str nimi ": pakollinen asetus " teksti " puuttuu, kun " (polku-teksti (conj polku ehto)) " on tosi")))))

(defn- asetusten-virheet [nimi polku kuvaukset kartta konteksti]
  (let [ylin? (empty? polku)
        suojatut (when ylin? (:suojatut konteksti))
        ohita-pakollinen? (when ylin?
                            (fn [avain kuvaus]
                              (or (contains? suojatut avain)
                                (when-let [ohita? (:ohita-pakollinen? konteksti)]
                                  (ohita? avain kuvaus)))))
        kartta (or kartta {})]
    (into []
      (concat
        (mapcat (fn [[avain arvo]]
                  (let [kuvaus (get kuvaukset avain)
                        avaimen-polku (conj polku avain)]
                    (cond
                      (contains? suojatut avain)
                      [(virhe :suojattu avaimen-polku (str nimi ": suojattu asetus " (polku-teksti avaimen-polku) " ei ole sallittu"))]
                      (nil? kuvaus)
                      [(virhe :tuntematon-asetus avaimen-polku (str nimi ": tuntematon asetus " (polku-teksti avaimen-polku)))]
                      :else
                      (arvon-virheet nimi avaimen-polku kuvaus arvo konteksti))))
          (jarjesta kartta))
        (keep (fn [[avain kuvaus]]
                (when-not (or (and ohita-pakollinen? (ohita-pakollinen? avain kuvaus))
                            (and (contains? kartta avain)
                              (:ohita-annettu-pakollinen? konteksti)
                              ((:ohita-annettu-pakollinen? konteksti) (get kartta avain))))
                  (puuttuvan-virhe nimi polku avain kuvaus kartta)))
          (jarjesta kuvaukset))))))

(defn asetusvirheet-polulla
  "Asetuskartan virheet koneellisessa muodossa `{:koodi keyword :polku [segmentti ...] :viesti s}`.
  Tyhjä vektori, jos kartta on kelvollinen. Koodi on yksi: `:vaara-tyyppi`, `:tuntematon-arvo`,
  `:tyhja`, `:puuttuu`, `:suojattu`, `:virheellinen-kuvio` tai `:tuntematon-asetus`.

  `kuvaukset` on rekisterin `:asetukset`-muotoinen kartta ja `nimi` virheviestin etuliite. Valinnainen
  `konteksti` mukauttaa tarkistusta, kun asetukset eivät tule suoraan komponentin kutsujalta:
  - `:suojatut`: asetusavaimet, joita syöte ei saa asettaa. Niitä ei myöskään vaadita.
  - `:tyyppitarkistukset`: syötemuodon omat rajaukset, esim. Hiccupin tilalla pelkkä teksti.
  - `:ohita-pakollinen?`: `(fn [avain kuvaus])`, joka palauttaa tosi, kun puuttuvaa ylimmän tason
    asetusta ei vaadita.
  - `:ohita-arvo?`: `(fn [arvo])`, joka palauttaa tosi, kun arvon tarkistus tehdään muualla.
  - `:ohita-annettu-pakollinen?`: `(fn [arvo])`, joka palauttaa tosi, kun annetun arvon
    pakollisuustarkistus tehdään muualla, myös sisäkkäisissä asetuksissa."
  ([nimi kuvaukset asetukset]
   (asetusvirheet-polulla nimi kuvaukset asetukset nil))
  ([nimi kuvaukset asetukset konteksti]
   (cond-> (asetusten-virheet nimi [] kuvaukset asetukset konteksti)
     (and (= nimi "ruudukko")
       (map? (:palstoja asetukset))
       (contains? asetukset :jako)
       (not= :tasainen (:jako asetukset)))
     (conj (virhe :virheellinen-yhdistelma [:jako]
             "ruudukko: :palstoja-kartta sallitaan vain, kun :jako puuttuu tai on :tasainen")))))

(defn asetusvirheet
  "Palauttaa asetuskartan virheet tekstinä, ks. `asetusvirheet-polulla`."
  ([nimi kuvaukset asetukset]
   (asetusvirheet nimi kuvaukset asetukset nil))
  ([nimi kuvaukset asetukset konteksti]
   (mapv :viesti (asetusvirheet-polulla nimi kuvaukset asetukset konteksti))))

(defn virheet
  "Komponentin `id` kutsun asetusten virheet rekisterin `:asetukset`-kuvausta vasten."
  [id asetukset]
  (if-let [kuvaus (rekisteri/hae id)]
    (asetusvirheet (name id) (:asetukset kuvaus) asetukset)
    [(str "Tuntematon komponentti: " id)]))

(defn varmista-aina!
  "Heittää virheen, jos komponentin asetukset rikkovat rekisterin sopimusta, myös ilman assertteja."
  [id asetukset]
  (when-let [virheet (seq (virheet id asetukset))]
    (throw (#?(:clj AssertionError. :cljs js/Error.) (str/join "; " virheet)))))

(defn varmista!
  "Heittää (assert) virheen, jos komponentin `id` asetukset rikkovat rekisterin sopimusta.
  Virheviesti listaa kaikki virheet. Kutsutaan komponentin alussa kaikilla asetuksilla."
  [id asetukset]
  ;; Kun assertit ovat pois käytöstä, komponentti ei tee tätä tarkistusta
  ;; Simulaattori tarkistaa syötteen silti ennen esikatselua
  (assert (empty? (virheet id asetukset))
    (str/join "; " (virheet id asetukset))))
