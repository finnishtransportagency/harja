(ns harja.kyselyt.sanktio-konfiguraatio
  (:require [clojure.string :as str]
            [harja.domain.laadunseuranta.sanktion-laskenta :as sanktion-laskenta]
            [harja.kyselyt.konversio :as konv]
            [jeesql.core :refer [defqueries]]))

(declare hae-urakan-sanktio-profiilit hae-sanktio-profiilit-admin hae-sanktio-profiili-admin
  hae-sanktio-profiilin-rivit hae-sanktio-profiilin-rivit-admin laske-sanktio-kirjaukset-hoitovuodessa
  laske-sanktio-kirjaukset-urakassa)

(defn- muunna-urakkatyyppi
  [rivi avainpolku]
  (if (get-in rivi avainpolku)
    (update-in rivi avainpolku keyword)
    rivi))

(defn- muunna-soveltuvuuskontekstit
  [rivi]
  (cond-> rivi
    (:soveltuvuuskontekstit rivi)
    (->
      (konv/array->vec :soveltuvuuskontekstit)
      (update :soveltuvuuskontekstit #(mapv keyword %)))))

(defn- normalisoi-vektoriksi
  [arvo]
  (cond
    (nil? arvo) []
    (vector? arvo) arvo
    (instance? java.sql.Array arvo) (vec (.getArray ^java.sql.Array arvo))
    :else [arvo]))

(defn- normalisoi-euromaara
  [arvo]
  (cond
    (nil? arvo) nil
    (instance? java.math.BigDecimal arvo) arvo
    (number? arvo) (bigdec (str arvo))
    :else arvo))

(defn- normalisoi-maaritystapa
  [arvo]
  (when arvo
    (-> arvo
      name
      (str/replace "_" "-")
      keyword)))

(defn- laskentatapa-avaimeksi
  [arvo]
  (when (string? arvo)
    (normalisoi-maaritystapa arvo)))

(defn- normalisoi-summamaaritys
  [{:keys [laskentaversio laskentaparametrit] :as summamaaritys}]
  (let [maaritystapa (normalisoi-maaritystapa (:maaritystapa summamaaritys))
        summaportaat (mapv (fn [porras]
                             {:sanktionumero (:sanktionumero porras)
                              :summa-euroina (normalisoi-euromaara (:summa_euroina porras))})
                       (:summaportaat summamaaritys))
        perusrivi (cond-> {:maaritystapa maaritystapa
                           :summa-euroina (normalisoi-euromaara (:summa_euroina summamaaritys))
                           :ohjeteksti (:ohjeteksti summamaaritys)
                           :jarjestys (:jarjestys summamaaritys)}
                    (seq summaportaat)
                    (assoc :summaportaat summaportaat))]
    (if (= :laskettu maaritystapa)
      (let [laskentatapa (laskentatapa-avaimeksi (:laskentatapa summamaaritys))
            laskettu {:laskentatapa laskentatapa
                      :laskentaversio laskentaversio
                      :laskentaparametrit laskentaparametrit}]
        ;; Tietokannan virheellinen määritys on palvelimen tila, ei käyttäjän syöte.
        (when-let [virhe (sanktion-laskenta/laskentamaarityksen-virhe laskettu (:laskentatapa summamaaritys))]
          (throw (IllegalStateException. ^String virhe)))
        (merge perusrivi laskettu))
      perusrivi)))

(defn- normalisoi-summamaaritykset
  [summamaaritykset]
  (some->> summamaaritykset
    konv/jsonb->clojuremap
    (mapv normalisoi-summamaaritys)))

(defn- lukitut-summat-summamaarityksista
  [summamaaritykset]
  (->> summamaaritykset
    (keep (fn [{:keys [maaritystapa summa-euroina]}]
            (when (= :automaattinen maaritystapa)
              summa-euroina)))
    vec))

;; Kaytossa jeesql:ssa row-fn-muuntimina.
(defn muunna-sanktio-profiili
  [{:as rivi}]
  (let [rivi (konv/alaviiva->rakenne rivi)]
    (muunna-urakkatyyppi rivi [:urakkatyyppi])))

(defn muunna-sanktio-profiili-admin-listarivi
  [{:as rivi}]
  (-> rivi
    konv/alaviiva->rakenne
    (muunna-urakkatyyppi [:urakkatyyppi])
    muunna-soveltuvuuskontekstit))

(defn- normalisoi-profiilirivin-metatiedot
  [rivi]
  (let [voi-puolittaa-omailmoituksella (or (get-in rivi [:profiilirivi :voi-puolittaa-omailmoituksella])
                                         (get-in rivi [:profiilirivi :voi :puolittaa :omailmoituksella]))
        kirjausten-maksimimaara-hoitovuodessa
        (or (get-in rivi [:profiilirivi :kirjausten-maksimimaara-hoitovuodessa])
          (get-in rivi [:profiilirivi :kirjausten :maksimimaara :hoitovuodessa]))
        kirjausten-maksimimaara-hoitovuodessa-virhe (get-in rivi [:profiilirivi :kirjausten_maksimimaara_hoitovuodessa_virhe])
        laskenta-aika-akseli (or (get-in rivi [:profiilirivi :laskenta_aika_akseli])
                                (get-in rivi [:profiilirivi :laskenta :aika :akseli]))
        summamaaritykset (normalisoi-summamaaritykset (get-in rivi [:profiilirivi :summamaaritykset]))
        lukitut-summat (or (get-in rivi [:profiilirivi :lukitut-summat])
                         (get-in rivi [:profiilirivi :lukitut :summat])
                         (when (seq summamaaritykset)
                           (lukitut-summat-summamaarityksista summamaaritykset)))]
    (cond-> rivi
      (some? voi-puolittaa-omailmoituksella)
      (assoc-in [:profiilirivi :voi-puolittaa-omailmoituksella] voi-puolittaa-omailmoituksella)

      (some? kirjausten-maksimimaara-hoitovuodessa)
      (assoc-in [:profiilirivi :kirjausten-maksimimaara-hoitovuodessa]
        kirjausten-maksimimaara-hoitovuodessa)

      (some? kirjausten-maksimimaara-hoitovuodessa-virhe)
      (assoc-in [:profiilirivi :kirjausten_maksimimaara_hoitovuodessa_virhe]
        kirjausten-maksimimaara-hoitovuodessa-virhe)

      (some? laskenta-aika-akseli)
      (assoc-in [:profiilirivi :laskenta_aika_akseli] laskenta-aika-akseli)

      (some? summamaaritykset)
      (assoc-in [:profiilirivi :summamaaritykset] summamaaritykset)

      (some? lukitut-summat)
      (assoc-in [:profiilirivi :lukitut-summat] lukitut-summat)

      (get-in rivi [:profiilirivi :voi])
      (update :profiilirivi dissoc :voi)

      (get-in rivi [:profiilirivi :lukitut])
      (update :profiilirivi dissoc :lukitut)

      (get-in rivi [:profiilirivi :kirjausten])
      (update :profiilirivi dissoc :kirjausten)

      (get-in rivi [:profiilirivi :laskenta])
      (update :profiilirivi dissoc :laskenta))))

(defn muunna-sanktio-konfiguraatiorivi
  [{:as rivi}]
  (let [rivi (-> rivi
               konv/alaviiva->rakenne
               normalisoi-profiilirivin-metatiedot)]
    (cond-> rivi
      (get-in rivi [:profiilirivi :summamaaritykset])
      (update-in [:profiilirivi :summamaaritykset]
        (comp vec (partial sort-by :jarjestys)))

      (get-in rivi [:profiilirivi :lukitut-summat])
      (update-in [:profiilirivi :lukitut-summat] normalisoi-vektoriksi)

      (get-in rivi [:profiili :urakkatyyppi])
      (muunna-urakkatyyppi [:profiili :urakkatyyppi])

      (:soveltuvuuskonteksti rivi)
      (update :soveltuvuuskonteksti keyword)

      (get-in rivi [:laji :koodi])
      (update-in [:laji :koodi] keyword))))

(defqueries "harja/kyselyt/sanktio_konfiguraatio.sql")
