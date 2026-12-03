(ns harja.palvelin.palvelut.laadunseuranta.sanktio-konfiguraatio
  (:require [clojure.string :as str]
            [harja.pvm :as pvm]
            [harja.domain.laadunseuranta.sanktio :as sanktio-domain]
            [harja.domain.laadunseuranta.sanktion-laskenta :as sanktion-laskenta]
            [harja.domain.oikeudet :as oikeudet]
            [harja.kyselyt.budjettisuunnittelu :as budjettisuunnittelu-q]
            [harja.kyselyt.sanktio-konfiguraatio :as q]
            [harja.kyselyt.urakat :as urakat-q]
            [slingshot.slingshot :refer [throw+]]))

(def ^:private sallitut-soveltuvuuskontekstit
  #{:urakka :laatupoikkeama})

(def ^:private sanktio-kirjausvirhe-tyyppi :sanktio-kirjausvirhe)

(defn- heita-sanktio-kirjausvirhe!
  [koodi viesti lisatiedot]
  (throw+ {:type sanktio-kirjausvirhe-tyyppi
           :virheet [{:koodi koodi
                      :viesti viesti}]
           :sanktio-kirjausvirhe (merge {:koodi koodi} lisatiedot)}))

(defn- laji->rivin-tyyppi
  [laji]
  (sanktio-domain/rivin-tyyppi {:laji laji
                                :bonus? (boolean (sanktio-domain/bonuslaji->teksti laji))}))

(defn- muodosta-sanktiotyyppi-dto
  [{:keys [sanktiotyyppi profiilirivi] :as rivi}]
  (assoc sanktiotyyppi
    :laskettu-summa (:laskettu-summa rivi)
    :vuosittainen-tavoitehinta (:vuosittainen-tavoitehinta rivi)
    :voi-puolittaa-omailmoituksella (boolean (:voi-puolittaa-omailmoituksella profiilirivi))
    :summamaaritykset (vec (:summamaaritykset profiilirivi))
    :lukitut-summat (vec (:lukitut-summat profiilirivi))
    :kirjausrajoitus (:kirjausrajoitus profiilirivi)))

(defn- sanktio-lajin-nayttonimi
  [rivit]
  (let [nimi (get-in (first rivit) [:laji :esitystiedot :nimi])]
    (when-not (str/blank? nimi)
      nimi)))

(defn- sanktio-lajin-tehokas-nimi
  [rivit]
  (or (sanktio-lajin-nayttonimi rivit)
    (get-in (first rivit) [:laji :nimi])))

(defn- sanktio-lajin-uudelleennimeamis-tiedot
  [rivit]
  (let [masterdatan-nimi (get-in (first rivit) [:laji :nimi])
        tehokas-nimi (sanktio-lajin-tehokas-nimi rivit)
        uudelleennimetty? (not= masterdatan-nimi tehokas-nimi)]
    {:masterdatan-nimi masterdatan-nimi
     :uudelleennimetty uudelleennimetty?
     :uudelleennimeaminen (when uudelleennimetty?
                            (str masterdatan-nimi " -> " tehokas-nimi))}))

(defn- muodosta-sanktio-laji
  [rivit]
  (let [eka-rivi (first rivit)
        laji (get-in eka-rivi [:laji :koodi])]
    {:id (get-in eka-rivi [:laji :id])
     :laji laji
     :nimi (sanktio-lajin-tehokas-nimi rivit)
     :jarjestys (get-in eka-rivi [:laji :jarjestys])
     :rivin-tyyppi (laji->rivin-tyyppi laji)
     :sanktiotyypit (mapv muodosta-sanktiotyyppi-dto rivit)}))

(defn- muodosta-sanktio-lajit
  [rivit]
  (->> rivit
    (group-by #(get-in % [:laji :koodi]))
    vals
    (map muodosta-sanktio-laji)
    (sort-by :jarjestys)
    vec))

(defn- muodosta-profiilirivit
  [rivit]
  (->> rivit
    (sort-by (juxt #(get-in % [:profiilirivi :jarjestys])
               #(get-in % [:profiilirivi :id])))
    (mapv (fn [{:keys [soveltuvuuskonteksti] :as rivi}]
            {:id (get-in rivi [:profiilirivi :id])
             :jarjestys (get-in rivi [:profiilirivi :jarjestys])
             :voi-puolittaa-omailmoituksella (boolean (get-in rivi [:profiilirivi :voi-puolittaa-omailmoituksella]))
             :summamaaritykset (vec (get-in rivi [:profiilirivi :summamaaritykset]))
             :lukitut-summat (vec (get-in rivi [:profiilirivi :lukitut-summat]))
             :kirjausten-maksimimaara-hoitovuodessa (get-in rivi [:profiilirivi :kirjausten-maksimimaara-hoitovuodessa])
             :kirjausten_maksimimaara_hoitovuodessa_virhe (get-in rivi [:profiilirivi :kirjausten_maksimimaara_hoitovuodessa_virhe])
             :soveltuvuuskonteksti soveltuvuuskonteksti
             :sanktiotyyppi (muodosta-sanktiotyyppi-dto rivi)}))))

(defn- muodosta-sanktio-laji-admin
  [rivit]
  (let [eka-rivi (first rivit)
        laji (get-in eka-rivi [:laji :koodi])
        {:keys [masterdatan-nimi uudelleennimetty uudelleennimeaminen]} (sanktio-lajin-uudelleennimeamis-tiedot rivit)]
    {:id (get-in eka-rivi [:laji :id])
     :laji laji
     :nimi (sanktio-lajin-tehokas-nimi rivit)
     :masterdatan-nimi masterdatan-nimi
     :uudelleennimetty uudelleennimetty
     :uudelleennimeaminen uudelleennimeaminen
     :jarjestys (get-in eka-rivi [:laji :jarjestys])
     :rivin-tyyppi (laji->rivin-tyyppi laji)
     :rivit (muodosta-profiilirivit rivit)}))

(defn- muodosta-sanktio-lajit-admin
  [rivit]
  (->> rivit
    (filter #(get-in % [:laji :id]))
    (group-by #(get-in % [:laji :koodi]))
    vals
    (map muodosta-sanktio-laji-admin)
    (sort-by :jarjestys)
    vec))

(defn- muodosta-sisalto-admin
  [rivit]
  (->> rivit
    (group-by :soveltuvuuskonteksti)
    (sort-by key)
    (mapv (fn [[soveltuvuuskonteksti kontekstin-rivit]]
            {:soveltuvuuskonteksti soveltuvuuskonteksti
             :lajit (muodosta-sanktio-lajit-admin kontekstin-rivit)}))))

(defn- muotoile-hoitovuosivali
  [{:keys [hoitovuosi-alku hoitovuosi-loppu]}]
  (str hoitovuosi-alku "-" hoitovuosi-loppu))

(defn- muotoile-paivavali
  [{:keys [alkupvm loppupvm]}]
  (str alkupvm
    (when loppupvm
      (str " - " loppupvm))))

(defn- muodosta-profiilin-yhteenveto
  [{:keys [lajimaara rivimaara soveltuvuuskontekstit] :as profiili}]
  (let [kontekstimaara (count soveltuvuuskontekstit)]
    (str/join ", "
      [(str (muotoile-hoitovuosivali profiili) " hoitovuotta")
       (str lajimaara " lajia")
       (str rivimaara " riviä")
       (str kontekstimaara " kontekstia")
       (muotoile-paivavali profiili)])))

(defn- taydenna-profiilin-yhteenveto
  [profiili]
  (assoc profiili :yhteenveto (muodosta-profiilin-yhteenveto profiili)))

(defn- hae-sanktio-profiili-admin-tiedot
  [db sanktio-profiili-id]
  (or (first (q/hae-sanktio-profiili-admin db {:sanktio_profiili_id sanktio-profiili-id}))
    (throw (IllegalArgumentException.
             (str "Sanktio-profiilia id:llä " sanktio-profiili-id " ei löytynyt.")))))

(defn- vaadi-kelvollinen-soveltuvuuskonteksti
  [soveltuvuuskonteksti]
  (when-not (contains? sallitut-soveltuvuuskontekstit soveltuvuuskonteksti)
    (throw (IllegalArgumentException.
             (str "Virheellinen soveltuvuuskonteksti " soveltuvuuskonteksti
               ". Sallittuja ovat :urakka ja :laatupoikkeama."))))

  soveltuvuuskonteksti)

(defn- vaadi-yksiselitteinen-sanktio-profiili
  [profiilit {:keys [urakka-id hoitovuosi soveltuvuuskonteksti]}]
  (let [osumien-maara (count profiilit)]
    (cond
      (zero? osumien-maara)
      (throw (IllegalArgumentException.
               (str "Sanktio-profiilia ei loytynyt urakalle " urakka-id
                 ", hoitovuodelle " hoitovuosi
                 " ja soveltuvuuskontekstiin " soveltuvuuskonteksti ".")))

      (= 1 osumien-maara)
      (first profiilit)

      :else
      (throw (IllegalArgumentException.
               (str "Useita aktiivisia sanktio-profiileja loytyi urakalle " urakka-id
                 ", hoitovuodelle " hoitovuosi
                 " ja soveltuvuuskontekstiin " soveltuvuuskonteksti "."))))))

(defn- vaadi-profiililla-rivit
  [profiili soveltuvuuskonteksti rivit]
  (when-not (seq rivit)
    (throw (IllegalArgumentException.
             (str "Sanktio-profiililta " (:nimi profiili)
               " puuttuu rivit soveltuvuuskontekstiin " soveltuvuuskonteksti "."))))

  rivit)

(defn- muunna-hoitovuosi
  [db urakka-id hoitovuosi]
  (+ (urakat-q/hae-urakan-alkuvuosi db urakka-id)
    (dec hoitovuosi)))

(defn- taydenna-kirjausrajoitukset
  [db urakka-id hoitovuosi rivit]
  (mapv
    (fn [rivi]
      (let [maksimi (get-in rivi [:profiilirivi :kirjausten-maksimimaara-hoitovuodessa])
            maaritykset (get-in rivi [:profiilirivi :summamaaritykset])
            portaittainen? (some sanktion-laskenta/portaittainen-kertakohtainen-summa? maaritykset)]
        (if (or maksimi portaittainen?)
          (let [hoitokauden-alkuvuosi (muunna-hoitovuosi db urakka-id hoitovuosi)
                kaytetty (:maara
                           (first
                             (case (get-in rivi [:profiilirivi :laskenta_aika_akseli])
                               "urakka"
                               (q/laske-sanktio-kirjaukset-urakassa
                                 db
                                 {:urakka_id urakka-id
                                  :sanktio_profiili_rivi_id (get-in rivi [:profiilirivi :id])
                                  :sanktio_id nil})

                               "hoitovuosi"
                               (q/laske-sanktio-kirjaukset-hoitovuodessa
                                 db
                                 {:urakka_id urakka-id
                                  :hoitokauden-alkupvm (pvm/hoitokauden-alkupvm hoitokauden-alkuvuosi)
                                  :hoitokauden-loppupvm (pvm/hoitokauden-loppupvm (inc hoitokauden-alkuvuosi))
                                  :sanktio_profiili_rivi_id (get-in rivi [:profiilirivi :id])
                                  :sanktio_id nil}))))]
            (assoc-in rivi [:profiilirivi :kirjausrajoitus]
              (cond-> {:kaytetty kaytetty}
                maksimi
                (assoc :maksimi maksimi)
                (get-in rivi [:profiilirivi :kirjausten_maksimimaara_hoitovuodessa_virhe])
                (assoc :kirjausten_maksimimaara_hoitovuodessa_virhe
                  (get-in rivi [:profiilirivi :kirjausten_maksimimaara_hoitovuodessa_virhe])))))
          rivi)))
    rivit))

(defn- taydenna-lasketut-summat
  [tavoitehinta rivit]
  (mapv
    (fn [rivi]
      (let [maaritys (sanktion-laskenta/laskettu-summamaaritys (:profiilirivi rivi))
            tavoitehinta-aikajakso-prosenttilaskenta? (sanktion-laskenta/prosentti-vuosittaisesta-tavoitehinnasta-alkavalta-aikajaksolta? maaritys)]
        (if (and (number? tavoitehinta)
              (sanktion-laskenta/vuosittaisesta-tavoitehinnasta-laskettava? maaritys))
          (if tavoitehinta-aikajakso-prosenttilaskenta?
            (assoc rivi :vuosittainen-tavoitehinta tavoitehinta)
            (assoc rivi :laskettu-summa
              (:summa (sanktion-laskenta/laske-sanktion-summa maaritys tavoitehinta))))
          rivi)))
    rivit))

(defn seuraava-sanktionumero
  [db {:keys [urakka-id paivamaara profiilirivi sanktio-id]}]
  (let [kaytetty (:maara
                   (first
                     (case (:laskenta_aika_akseli profiilirivi)
                       "urakka"
                       (q/laske-sanktio-kirjaukset-urakassa
                         db
                         {:urakka_id urakka-id
                          :sanktio_profiili_rivi_id (:id profiilirivi)
                          :sanktio_id sanktio-id})

                       "hoitovuosi"
                       (let [hoitokauden-alkuvuosi (pvm/hoitokauden-alkuvuosi paivamaara)]
                         (q/laske-sanktio-kirjaukset-hoitovuodessa
                           db
                           {:urakka_id urakka-id
                            :hoitokauden-alkupvm (pvm/hoitokauden-alkupvm hoitokauden-alkuvuosi)
                            :hoitokauden-loppupvm (pvm/hoitokauden-loppupvm (inc hoitokauden-alkuvuosi))
                            :sanktio_profiili_rivi_id (:id profiilirivi)
                            :sanktio_id sanktio-id}))

                       (throw (IllegalStateException.
                                (str "Sanktioprofiilin laskenta-aika-akseli on virheellinen: "
                                  (pr-str (:laskenta_aika_akseli profiilirivi))))))))]
    (inc kaytetty)))

(defn- hae-sanktio-profiilin-rivit-kontekstissa
  [db {:keys [urakka-id hoitovuosi soveltuvuuskonteksti]}]
  (let [soveltuvuuskonteksti (vaadi-kelvollinen-soveltuvuuskonteksti soveltuvuuskonteksti)
        profiili (vaadi-yksiselitteinen-sanktio-profiili
                   (q/hae-urakan-sanktio-profiilit
                     db
                     {:urakka_id urakka-id
                      :hoitovuosi hoitovuosi})
                   {:urakka-id urakka-id
                    :hoitovuosi hoitovuosi
                    :soveltuvuuskonteksti soveltuvuuskonteksti})
        rivit (->> (q/hae-sanktio-profiilin-rivit
                     db
                     {:sanktio_profiili_id (:id profiili)
                      :soveltuvuuskonteksti (name soveltuvuuskonteksti)})
                (vaadi-profiililla-rivit profiili soveltuvuuskonteksti)
                (taydenna-kirjausrajoitukset db urakka-id hoitovuosi))]
    {:profiili profiili
     :soveltuvuuskonteksti soveltuvuuskonteksti
     :rivit rivit}))

(defn vaadi-sallittu-sanktiokonfiguraatiorivi
  [db {:keys [urakka-id hoitovuosi soveltuvuuskonteksti laji sanktiotyyppi-id sanktio-id poistettu]}]
  (let [{:keys [rivit]} (hae-sanktio-profiilin-rivit-kontekstissa
                          db
                          {:urakka-id urakka-id
                           :hoitovuosi hoitovuosi
                           :soveltuvuuskonteksti soveltuvuuskonteksti})
        lajin-rivit (filterv #(= laji (get-in % [:laji :koodi])) rivit)
        sentinel-rivi (first (filter #(= 0 (get-in % [:sanktiotyyppi :koodi])) lajin-rivit))]
    (let [rivi (cond
                 (empty? lajin-rivit)
                 (heita-sanktio-kirjausvirhe!
                   :sanktiolaji-ei-sallittu
                   (str "Sanktiolaji " (name laji) " ei ole sallittu urakan sanktio-konfiguraatiossa.")
                   {:urakka-id urakka-id
                    :hoitovuosi hoitovuosi
                    :soveltuvuuskonteksti soveltuvuuskonteksti
                    :laji laji
                    :sanktiotyyppi-id sanktiotyyppi-id})

                 (nil? sanktiotyyppi-id)
                 (if (and sentinel-rivi (= 1 (count lajin-rivit)))
                   sentinel-rivi
                   (heita-sanktio-kirjausvirhe!
                     :sanktiotyyppi-puuttuu
                     (str "Sanktiotyyppi puuttuu lajille " (name laji) ".")
                     {:urakka-id urakka-id
                      :hoitovuosi hoitovuosi
                      :soveltuvuuskonteksti soveltuvuuskonteksti
                      :laji laji}))

                 :else
                 (or (some #(when (= sanktiotyyppi-id (get-in % [:sanktiotyyppi :id])) %) lajin-rivit)
                   (heita-sanktio-kirjausvirhe!
                     :sanktiotyyppi-ei-sallittu
                     (str "Sanktiolaji: " (name laji)
                       " ei mahdollinen sanktiotyypille id: " sanktiotyyppi-id)
                     {:urakka-id urakka-id
                      :hoitovuosi hoitovuosi
                      :soveltuvuuskonteksti soveltuvuuskonteksti
                      :laji laji
                      :sanktiotyyppi-id sanktiotyyppi-id})))]
      (when-let [maksimi (when-not poistettu
                           (get-in rivi [:profiilirivi :kirjausten-maksimimaara-hoitovuodessa]))]
        (let [hoitokauden-alkuvuosi (muunna-hoitovuosi db urakka-id hoitovuosi)
              kaytetty (:maara
                         (first
                           (q/laske-sanktio-kirjaukset-hoitovuodessa
                             db
                             {:urakka_id urakka-id
                              :hoitokauden-alkupvm (pvm/hoitokauden-alkupvm hoitokauden-alkuvuosi)
                              :hoitokauden-loppupvm (pvm/hoitokauden-loppupvm (inc hoitokauden-alkuvuosi))
                              :sanktio_profiili_rivi_id (get-in rivi [:profiilirivi :id])
                              :sanktio_id sanktio-id})))]
          (when (>= kaytetty maksimi)
            (heita-sanktio-kirjausvirhe!
              :kirjausraja-taynna
              (str "Sanktio voidaan kirjata enintään " maksimi " kertaa hoitovuodessa.")
              {:laji laji
               :sanktiotyyppi-id sanktiotyyppi-id
               :maksimi maksimi
               :kaytetty kaytetty}))))
      rivi)))

(defn hae-urakan-sanktio-konfiguraatio
  [db user {:keys [urakka-id hoitovuosi soveltuvuuskonteksti]}]
  (oikeudet/vaadi-lukuoikeus oikeudet/urakat-laadunseuranta-sanktiot user urakka-id)
  (let [{:keys [profiili rivit soveltuvuuskonteksti]} (hae-sanktio-profiilin-rivit-kontekstissa
                                                        db
                                                        {:urakka-id urakka-id
                                                         :hoitovuosi hoitovuosi
                                                         :soveltuvuuskonteksti soveltuvuuskonteksti})
        hoitokauden-alkuvuosi (muunna-hoitovuosi db urakka-id hoitovuosi)
        ;; Joillakin sanktioilla sanktion summa perustuu prosentteihin urakan tavoitehinnasta. Lasketaan se täällä valmiiksi.
        tavoitehinta-laskenta? (boolean
                                 (some (fn [rivi]
                                         (sanktion-laskenta/vuosittaisesta-tavoitehinnasta-laskettava?
                                           (sanktion-laskenta/laskettu-summamaaritys (:profiilirivi rivi))))
                                   rivit))
        tavoitehinta-aikajakso-prosenttilaskenta? (boolean
                                                    (some (fn [rivi]
                                                            (let [maaritys (sanktion-laskenta/laskettu-summamaaritys (:profiilirivi rivi))]
                                                              (sanktion-laskenta/prosentti-vuosittaisesta-tavoitehinnasta-alkavalta-aikajaksolta? maaritys)))
                                                      rivit))
        tavoitehinta (when (or tavoitehinta-aikajakso-prosenttilaskenta? tavoitehinta-laskenta?)
                       (some-> (budjettisuunnittelu-q/budjettitavoite-vuodelle
                                 db urakka-id hoitokauden-alkuvuosi)
                         :tarjous-tavoitehinta))]
    {:profiili profiili
     :soveltuvuuskonteksti soveltuvuuskonteksti
     :sanktio-lajit (->> rivit
                      (taydenna-lasketut-summat tavoitehinta)
                      muodosta-sanktio-lajit)}))

(defn hae-sanktio-profiilit-admin
  [db user]
  (oikeudet/vaadi-lukuoikeus oikeudet/hallinta-laadunseuranta-profiilit user)
  (->> (q/hae-sanktio-profiilit-admin db)
    (mapv taydenna-profiilin-yhteenveto)))

(defn hae-sanktio-profiilin-detalji-admin
  [db user {:keys [sanktio-profiili-id]}]
  (oikeudet/vaadi-lukuoikeus oikeudet/hallinta-laadunseuranta-profiilit user)
  (let [profiili (-> (hae-sanktio-profiili-admin-tiedot db sanktio-profiili-id)
                   taydenna-profiilin-yhteenveto)
        rivit (q/hae-sanktio-profiilin-rivit-admin db {:sanktio_profiili_id sanktio-profiili-id})]
    {:profiili profiili
     :sisalto (muodosta-sisalto-admin rivit)}))
