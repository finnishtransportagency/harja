(ns harja.domain.laadunseuranta.sanktion-laskenta
  "Profiilin rakenteisesti määrittämät laskettavat sanktiosummat.
  Palvelin tuntee vain alla olevat laskentatavat. Profiilin ohjetekstiä ei koskaan tulkita kaavana."
  (:require [clojure.spec.alpha :as s]
            [clojure.string :as str])
  #?(:clj (:import (java.math RoundingMode))))

(def laskentatavat #{:tiekm-yksikkohinta
                     :prosenttiosuus-syotteesta
                     :prosentti-urakan-vuosittaisesta-tavoitehinnasta
                     :prosentti-vuosittaisesta-tavoitehinnasta-alkavalta-aikajaksolta
                     :yksikkohinta-alkavalta-aikajaksolta
                     :portaittainen-kertakohtainen-summa})
(def nykyinen-laskentaversio 1)

(def palvelimen-tukema-desimaalimaara 2)

(s/def ::syoteavain (s/and string? (complement str/blank?)))
(s/def ::yksikko (s/and string? (complement str/blank?)))
(s/def ::desimaalit (s/int-in 0 (inc palvelimen-tukema-desimaalimaara)))
(s/def ::minimi number?)
(s/def ::maksimi number?)
(s/def ::yksikkohinta (s/and number? pos?))
(s/def ::prosentti (s/and number? pos? #(<= % 100)))
(s/def ::jakson_pituus (s/and integer? pos?))
(s/def ::laskentaversio (s/and int? pos?))

(s/def ::tiekm-yksikkohinta-parametrit
  (s/keys :req-un [::syoteavain ::yksikko ::desimaalit ::yksikkohinta]
    :opt-un [::minimi ::maksimi]))

(s/def ::prosenttiosuus-syotteesta-parametrit
  (s/keys :req-un [::syoteavain ::yksikko ::desimaalit ::prosentti]
    :opt-un [::minimi ::maksimi]))

(s/def ::prosentti-urakan-vuosittaisesta-tavoitehinnasta-parametrit
  (s/keys :req-un [::prosentti ::maksimi]))

(s/def ::prosentti-vuosittaisesta-tavoitehinnasta-alkavalta-aikajaksolta-parametrit
  (s/keys :req-un [::syoteavain ::yksikko ::desimaalit ::prosentti ::jakson_pituus]
    :opt-un [::minimi ::maksimi]))

(s/def ::yksikkohinta-alkavalta-aikajaksolta-parametrit
  (s/keys :req-un [::syoteavain ::yksikko ::desimaalit ::yksikkohinta ::jakson_pituus]
    :opt-un [::minimi ::maksimi]))

(s/def ::portaittainen-kertakohtainen-summa-parametrit
  (s/and map? empty?))

(def laskentatavan-parametrit-spec
  {:tiekm-yksikkohinta ::tiekm-yksikkohinta-parametrit
   :prosenttiosuus-syotteesta ::prosenttiosuus-syotteesta-parametrit
   :prosentti-urakan-vuosittaisesta-tavoitehinnasta
   ::prosentti-urakan-vuosittaisesta-tavoitehinnasta-parametrit
   :prosentti-vuosittaisesta-tavoitehinnasta-alkavalta-aikajaksolta
   ::prosentti-vuosittaisesta-tavoitehinnasta-alkavalta-aikajaksolta-parametrit
   :yksikkohinta-alkavalta-aikajaksolta ::yksikkohinta-alkavalta-aikajaksolta-parametrit
   :portaittainen-kertakohtainen-summa ::portaittainen-kertakohtainen-summa-parametrit})

(defn laskettu-summamaaritys
  "Palauttaa sanktiotyypin rakenteisen laskettu-määrityksen tai nil. Ohjetekstiä ei tulkita."
  [{:keys [summamaaritykset]}]
  (some #(when (= :laskettu (:maaritystapa %)) %) summamaaritykset))

(defn portaittainen-kertakohtainen-summa?
  [maaritys]
  (= :portaittainen-kertakohtainen-summa (:laskentatapa maaritys)))

(defn prosentti-urakan-vuosittaisesta-tavoitehinnasta?
  [maaritys]
  (= :prosentti-urakan-vuosittaisesta-tavoitehinnasta (:laskentatapa maaritys)))

(defn prosentti-vuosittaisesta-tavoitehinnasta-alkavalta-aikajaksolta?
  [maaritys]
  (= :prosentti-vuosittaisesta-tavoitehinnasta-alkavalta-aikajaksolta (:laskentatapa maaritys)))

(defn vuosittaisesta-tavoitehinnasta-laskettava?
  [maaritys]
  (or (prosentti-urakan-vuosittaisesta-tavoitehinnasta? maaritys)
    (prosentti-vuosittaisesta-tavoitehinnasta-alkavalta-aikajaksolta? maaritys)))

(defn- heita-portaittainen-laskentavirhe!
  [viesti]
  (throw #?(:clj (IllegalArgumentException. viesti)
            :cljs (js/Error. viesti))))

(defn portaittainen-summa
  [{:keys [summaportaat]} sanktionumero]
  (when-not (and (integer? sanktionumero) (pos? sanktionumero))
    (heita-portaittainen-laskentavirhe!
      (str "Portaittaisen sanktion sanktionumeron pitää olla positiivinen kokonaisluku, saatu "
        (pr-str sanktionumero) ".")))
  (let [summa (some->> summaportaat
                (filter #(<= (:sanktionumero %) sanktionumero))
                (sort-by :sanktionumero)
                last
                :summa-euroina)]
    (when-not (number? summa)
      (heita-portaittainen-laskentavirhe!
        (str "Portaittaiselle sanktiolle ei löydy summaa sanktionumerolla "
          sanktionumero ".")))
    summa))

(defn laske-summa
  "Laskee summan validoidusta syötteestä ja profiilin parametreista kahteen desimaaliin (HALF_UP).
  Ei validoi: palvelin validoi syötteen ennen kutsua. Selaimessa tulos on vain esikatselu."
  ([maaritys syote]
   (laske-summa maaritys syote {}))
  ([{:keys [laskentatapa laskentaparametrit]} syote laskentakonteksti]
   (let [{:keys [yksikkohinta prosentti maksimi]} laskentaparametrit
         jakson-pituus (:jakson_pituus laskentaparametrit)
         vuosittainen-tavoitehinta (:vuosittainen-tavoitehinta laskentakonteksti)]
     #?(:clj (let [syote (bigdec (str syote))
                   tulos (case laskentatapa
                           :tiekm-yksikkohinta (.multiply syote (bigdec (str yksikkohinta)))
                           :prosenttiosuus-syotteesta (.movePointLeft (.multiply syote (bigdec (str prosentti))) 2)
                           :prosentti-urakan-vuosittaisesta-tavoitehinnasta
                           (.min (.movePointLeft (.multiply syote (bigdec (str prosentti))) 2)
                             (bigdec (str maksimi)))
                           :prosentti-vuosittaisesta-tavoitehinnasta-alkavalta-aikajaksolta
                           (-> (bigdec (str vuosittainen-tavoitehinta))
                             (.multiply (bigdec (str prosentti)))
                             (.movePointLeft 2)
                             (.multiply (.divide syote (bigdec jakson-pituus) 0 RoundingMode/CEILING)))
                           :yksikkohinta-alkavalta-aikajaksolta
                           (.multiply
                             (.divide syote (bigdec jakson-pituus) 0 RoundingMode/CEILING)
                             (bigdec (str yksikkohinta)))
                           :portaittainen-kertakohtainen-summa
                           (bigdec (str syote)))]
               (.setScale tulos palvelimen-tukema-desimaalimaara RoundingMode/HALF_UP))
        :cljs (let [tulos (case laskentatapa
                            :tiekm-yksikkohinta (* syote yksikkohinta)
                            :prosenttiosuus-syotteesta (/ (* syote prosentti) 100)
                            :prosentti-urakan-vuosittaisesta-tavoitehinnasta
                            (min (/ (* syote prosentti) 100) maksimi)
                            :prosentti-vuosittaisesta-tavoitehinnasta-alkavalta-aikajaksolta
                            (* (/ (* vuosittainen-tavoitehinta prosentti) 100)
                              (js/Math.ceil (/ syote jakson-pituus)))
                            :yksikkohinta-alkavalta-aikajaksolta
                            (* (js/Math.ceil (/ syote jakson-pituus)) yksikkohinta)
                            :portaittainen-kertakohtainen-summa
                            syote)]
                (/ (js/Math.round (* tulos 100)) 100))))))

;; Lomakkeen apufunktiot. Selaimen tulos on vain esikatselu; palvelin laskee tallennettavan summan.

(def ^:private syoteavainten-otsikot {"tiekm" "Tiekm"})

(defn syotteen-otsikko
  "Syötekentän otsikko profiilin laskentaparametreista muodossa 'Nimi (yksikkö)'."
  [{:keys [syoteavain yksikko]}]
  (when (and (string? syoteavain) (not (str/blank? syoteavain)))
    (let [teksti (str/replace syoteavain "_" " ")
        nimi (or (get syoteavainten-otsikot syoteavain)
                 (str (str/upper-case (subs teksti 0 1)) (subs teksti 1)))]
      (str nimi
        (when-not (contains? syoteavainten-otsikot syoteavain)
          (str " (" yksikko ")"))))))

(defn laskettavan-sanktion-otsikot
  "Palauttaa laskettavan sanktion käyttöliittymäotsikot tunnetulle väliaikaiselle erikoistapaukselle."
  [{:keys [syoteavain yksikkohinta] :as laskentaparametrit}]
  (when laskentaparametrit
    (cond
      (= "laskutusrajan_ylitys" syoteavain)
      {:syotteen-otsikko "Ylityksen määrä"
       :tuloksen-otsikko "Sanktion suuruus (20% ylittävästä laskutuksesta)"}
      (= "laskutuskelvottomana_laskutettu_osuus" syoteavain)
      {:syotteen-otsikko "Laskutettu summa"
       :tuloksen-otsikko "Sanktion suuruus (20% summasta, joka ei ole ollut laskutuskelpoinen)"}
      (= "viive_vuorokausina" syoteavain)
      {:syotteen-otsikko "Viive (vuorokautta)"
       :tuloksen-otsikko (if (number? yksikkohinta)
                          (str "Sanktion suuruus (" yksikkohinta " €/alkava viikko)")
                          "Sanktion suuruus")}
      :else
      {:syotteen-otsikko (syotteen-otsikko laskentaparametrit)
       :tuloksen-otsikko "Sanktion suuruus"})))

(defn syotteen-virhe
  "Selaimen esitarkistus, joka peilaa palvelimen syötesääntöjä. Palauttaa virheviestin tai nil.
  Palvelin validoi syötteen aina uudelleen."
  [{:keys [minimi maksimi] :as laskentaparametrit} syote]
  (let [desimaalit (or (:desimaalit laskentaparametrit) 0)
        kerroin (Math/pow 10 desimaalit)]
    (cond
      (not (number? syote)) "Anna arvo"
      (not (and (== syote syote) (< ##-Inf syote ##Inf))) "Anna äärellinen luku"
      (not (pos? syote)) "Arvon pitää olla nollaa suurempi"
      (not (== syote (/ (Math/floor (+ 0.5 (* syote kerroin))) kerroin)))
      (if (zero? desimaalit)
        "Arvon pitää olla kokonaisluku"
        (str "Arvossa saa olla enintään " desimaalit " desimaalia"))
      (and minimi (< syote minimi)) (str "Arvon pitää olla vähintään " minimi)
      (and maksimi (> syote maksimi)) (str "Arvon pitää olla enintään " maksimi))))

(defn laskettava-syote
  "Lomakkeen laskettavan sanktion syöte: käyttäjän muokkaus tai palvelimelta luettu snapshot."
  [sanktio]
  (if (contains? sanktio :laskettava-syote)
    (:laskettava-syote sanktio)
    (get-in sanktio [:laskennan-syote :syote])))

(defn laskettu-tulos
  "Lomakkeella näytettävä laskettu summa. Muokatusta syötteestä esikatselu, muuten palvelimen tallentama summa."
  [{:keys [laskentaparametrit] :as maaritys}
   {:keys [laskennan-syote summa laskettava-sanktionumero laskettu-summa
           vuosittainen-tavoitehinta] :as sanktio}]
  (cond
    (contains? sanktio :laskettava-syote)
    (let [syote (:laskettava-syote sanktio)]
      (when (nil? (syotteen-virhe laskentaparametrit syote))
        (if (prosentti-vuosittaisesta-tavoitehinnasta-alkavalta-aikajaksolta? maaritys)
          (when (number? vuosittainen-tavoitehinta)
            (laske-summa
              maaritys
              syote
              {:vuosittainen-tavoitehinta vuosittainen-tavoitehinta}))
          (laske-summa maaritys syote))))

    (and (portaittainen-kertakohtainen-summa? maaritys)
      laskennan-syote
      (number? summa))
    (if (neg? summa) (- summa) summa)

    (portaittainen-kertakohtainen-summa? maaritys)
    (when (integer? laskettava-sanktionumero)
      (portaittainen-summa maaritys laskettava-sanktionumero))

    (and laskennan-syote (number? summa))
    (if (neg? summa) (- summa) summa)

    (and (prosentti-urakan-vuosittaisesta-tavoitehinnasta? maaritys)
      (number? laskettu-summa))
    laskettu-summa))

(defn manuaalinen-laskettavan-sisartyyppi?
  "Tosi, kun tyypillä ei ole profiilissa summamääritystä, mutta saman sanktiolajin jokin toinen tyyppi on laskettava."
  [sanktiotyyppi lajin-sanktiotyypit]
  (boolean
    (and sanktiotyyppi
      (empty? (:summamaaritykset sanktiotyyppi))
      (some laskettu-summamaaritys lajin-sanktiotyypit))))

#?(:clj
   (do
     (defn- tyyppi-tekstina [arvo]
       (if (nil? arvo) "nil" (.getName (class arvo))))

     (defn- heita-virhe!
       [kentta odotettu saatu]
       (throw (IllegalArgumentException.
                (str "Kenttä " kentta " on virheellinen: odotettu " odotettu
                  ", saatu " (pr-str saatu) " (tyyppi " (tyyppi-tekstina saatu) ")."))))

     (defn- ongelman-kentta [{:keys [in pred]}]
       (or (some-> (first in) name)
         (second (re-find #"contains\? % :([\w-]+)" (pr-str pred)))))

     (defn laskentamaarityksen-virhe
       "Validoi profiilin laskettu-määrityksen muodon. Palauttaa virheviestin tai nil.
       Kutsuja päättää poikkeuksen tyypin: syöte- ja tietokantavirheet eroavat toisistaan.
       Raaka laskentatapa annetaan, kun määrityksen avain on jo normalisoitu, jotta virhe näyttää alkuperäisen arvon."
       ([maaritys] (laskentamaarityksen-virhe maaritys (:laskentatapa maaritys)))
       ([{:keys [laskentatapa laskentaversio laskentaparametrit]} raaka-laskentatapa]
        (cond
          (not (contains? laskentatavat laskentatapa))
          (str "Kenttä laskentatapa on virheellinen: odotettu jokin arvoista " (sort laskentatavat)
            ", saatu " (pr-str raaka-laskentatapa) " (tyyppi " (tyyppi-tekstina raaka-laskentatapa) ").")

          (not (s/valid? ::laskentaversio laskentaversio))
          (str "Kenttä laskentaversio on virheellinen: odotettu positiivinen kokonaisluku, saatu "
            (pr-str laskentaversio) " (tyyppi " (tyyppi-tekstina laskentaversio) ").")

          :else
          (let [spec (laskentatavan-parametrit-spec laskentatapa)]
            (when-not (s/valid? spec laskentaparametrit)
              (let [ongelmat (::s/problems (s/explain-data spec laskentaparametrit))
                    kentat (->> ongelmat (keep ongelman-kentta) distinct sort (str/join ", "))]
                (str "Kenttä laskentaparametrit on virheellinen"
                  (when-not (str/blank? kentat) (str " (" kentat ")"))
                  ": odotettu laskentatavan " (name laskentatapa) " mukainen parametrimap, saatu "
                  (pr-str laskentaparametrit)
                  " (tyyppi " (tyyppi-tekstina laskentaparametrit) ").")))))))

     (defn- vaadi-syote
       "Palauttaa validoidun syötteen BigDecimalina."
       [{:keys [syoteavain desimaalit minimi maksimi]} syote]
       (when-not (and (number? syote) (not (ratio? syote)))
         (heita-virhe! syoteavain "skalaarinen numero" syote))
       (when-not (or (decimal? syote) (integer? syote) (Double/isFinite (double syote)))
         (heita-virhe! syoteavain "äärellinen numero" syote))
       (let [arvo (bigdec (str syote))]
         (when-not (pos? arvo)
           (heita-virhe! syoteavain "nollaa suurempi numero" syote))
         (when (> (.scale (.stripTrailingZeros arvo)) desimaalit)
           (heita-virhe! syoteavain (str "numero, jossa on enintään " desimaalit " desimaalia") syote))
         (when (and minimi (< arvo (bigdec (str minimi))))
           (heita-virhe! syoteavain (str "numero, joka on vähintään " minimi) syote))
         (when (and maksimi (> arvo (bigdec (str maksimi))))
           (heita-virhe! syoteavain (str "numero, joka on enintään " maksimi) syote))
         arvo))

     (defn syote-vastaa-snapshotia?
       "Tosi, jos pyynnössä tullut numero on sama kuin aiemmin tallennettu numero.
       Jos arvo ei ole tavallinen äärellinen yksittäinen numero, epätosi, jolloin arvo tarkistetaan normaalisti."
       [snapshot syote]
       (let [vertailtava? (fn [x] (and (number? x) (not (ratio? x))
                                    (or (decimal? x) (integer? x) (Double/isFinite (double x)))))
             tallennettu (:syote snapshot)]
         (boolean
           (and (vertailtava? syote) (vertailtava? tallennettu)
             (zero? (compare (bigdec (str syote)) (bigdec (str tallennettu))))))))

     (defn snapshot-vastaa-maaritysta?
       "Tosi, kun tallennetun snapshotin laskentatapa, versio ja parametrit täsmäävät profiilin määritykseen."
       [snapshot {:keys [laskentatapa laskentaversio laskentaparametrit summaportaat]}]
       (boolean
         (and (keyword? laskentatapa)
           (s/valid? ::laskentaversio laskentaversio)
           (s/valid? ::laskentaversio (:laskentaversio snapshot))
           (= laskentaversio (:laskentaversio snapshot))
           (= (str/replace (name laskentatapa) "-" "_") (:laskentatapa snapshot))
           (= laskentaparametrit (:laskentaparametrit snapshot))
           (= summaportaat (:summaportaat snapshot)))))

     (defn laske-sanktion-summa
       "Validoi syötteen profiilin laskettu-määritystä vasten ja laskee summan.
       Palauttaa {:summa BigDecimal :laskennan-syote snapshot}. Heittää IllegalArgumentException virheellisestä syötteestä."
       ([maaritys syote]
        (laske-sanktion-summa maaritys syote {}))
       ([{:keys [laskentatapa laskentaversio laskentaparametrit] :as maaritys} syote laskentakonteksti]
        (when-let [virhe (laskentamaarityksen-virhe {:laskentatapa laskentatapa
                                                     :laskentaversio laskentaversio
                                                     :laskentaparametrit laskentaparametrit})]
          (throw (IllegalArgumentException. ^String virhe)))
        (let [tavoitehinta-laskenta? (prosentti-urakan-vuosittaisesta-tavoitehinnasta? maaritys)
              tavoitehinta-aikajakso-prosenttilaskenta? (prosentti-vuosittaisesta-tavoitehinnasta-alkavalta-aikajaksolta? maaritys)
              vuosittainen-tavoitehinta (when tavoitehinta-aikajakso-prosenttilaskenta?
                                          (vaadi-syote {:syoteavain "vuosittainen_tavoitehinta"
                                                        :desimaalit palvelimen-tukema-desimaalimaara
                                                        :minimi nil
                                                        :maksimi nil}
                                            (:vuosittainen-tavoitehinta laskentakonteksti)))
              arvo (cond
                     (= :portaittainen-kertakohtainen-summa laskentatapa)
                     (portaittainen-summa maaritys syote)

                     tavoitehinta-laskenta?
                     (vaadi-syote (assoc laskentaparametrit
                                    :syoteavain "vuosittainen_tavoitehinta"
                                    :desimaalit palvelimen-tukema-desimaalimaara
                                    :maksimi nil)
                                  syote)

                     :else
                     (vaadi-syote laskentaparametrit syote))
              laskentakonteksti (cond-> laskentakonteksti
                                  tavoitehinta-aikajakso-prosenttilaskenta?
                                  (assoc :vuosittainen-tavoitehinta vuosittainen-tavoitehinta))]
          {:summa (if (= :portaittainen-kertakohtainen-summa laskentatapa)
                    arvo
                    (laske-summa
                      {:laskentatapa laskentatapa
                       :laskentaparametrit laskentaparametrit}
                      arvo
                      laskentakonteksti))
           :laskennan-syote (cond-> {:syoteavain (:syoteavain laskentaparametrit)
                                     :syote (if (= :portaittainen-kertakohtainen-summa laskentatapa)
                                              syote
                                              arvo)
                                     :yksikko (:yksikko laskentaparametrit)
                                     :laskentaversio laskentaversio
                                     :laskentatapa (str/replace (name laskentatapa) "-" "_")
                                     :laskentaparametrit laskentaparametrit}
                              tavoitehinta-aikajakso-prosenttilaskenta?
                              (assoc :vuosittainen-tavoitehinta vuosittainen-tavoitehinta)
                              (seq (:summaportaat maaritys))
                              (assoc :summaportaat (:summaportaat maaritys)))})))))
