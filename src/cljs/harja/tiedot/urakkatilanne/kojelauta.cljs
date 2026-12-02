(ns harja.tiedot.urakkatilanne.kojelauta
  (:require [harja.fmt :as fmt]
            [harja.math :as math]
            [harja.pvm :as pvm]
            [cljs.spec.alpha :as s]
            [clojure.string :as str]
            [harja.domain.urakkatilanne :as urakkatilanne]
            [harja.geo :as geo]
            [harja.tiedot.kartta :as kartta-tiedot]
            [harja.ui.viesti :as viesti]
            [harja.ui.protokollat :as protokollat]
            [harja.ui.yleiset :as yleiset]
            [harja.views.kartta.tasot :as karttatasot]
            [reagent.core :refer [atom] :as reagent]
            [harja.tiedot.navigaatio :as nav]
            [tuck.core :as tuck]
            [harja.tyokalut.tuck :as tuck-apurit])
  (:require-macros [cljs.core.async.macros :refer [go]]))

;; vuosi, jota ennen tavoite ja kattohinnan paatokset eivat olleet sidoksissa toisiinsa
(def +kattohintapaatos-kynnysvuosi+ 2021)

(defn tee-urakkahaku [urakat]
  (reify protokollat/Haku
    (hae [_ teksti]
      (go (let [itemit (if (< (count teksti) 1)
                         urakat
                         (filter #(and
                                    (:nimi %)
                                    (not= (.indexOf (.toLowerCase (:nimi %))
                                            (.toLowerCase teksti)) -1))
                           urakat))]
            (vec (sort-by :nimi itemit)))))))

(def tila (atom {:urakat []
                 :tieturvallisuus-erittely-haku? false
                 :tieturvallisuus-diagnostiikka {:tila :suljettu
                                                 :nakyvat-tasot #{}}
                 :valinnat {:urakkatyyppi {:nimi "Hoito" :arvo :hoito}
                            :evkt []
                            :urakat #{}
                            :urakkavuosi (pvm/vuosi (first (pvm/paivamaaran-hoitokausi (pvm/nyt))))}}))

(defn paallystystietojen-yhteenveto [urakat]
  (let [kohteiden-lukumaara (reduce + 0 (map :yllapitokohteiden_lkm urakat))]
    [yleiset/tietoja {:class "body-text"}
     "Kohteita: " (str kohteiden-lukumaara)]))

(defn valmiit-yhteenveto
  [urakat]
  (let [kohteiden-lukumaara (reduce + 0 (map :yllapitokohteiden_lkm urakat))
        valmiit-lkm (reduce + 0 (map :valmis_hyvaksytty urakat))
        valmiit-yhteenveto (when-not (empty? urakat) [:span.valmis_hyvaksytty
                                                      [yleiset/tietoja {:class "body-text"}
                                                       "Valmiit: " (str valmiit-lkm " (" (fmt/prosentti-opt (math/osuus-prosentteina valmiit-lkm kohteiden-lukumaara) 0) ")")]])]
    valmiit-yhteenveto))

(defn lahetetyt-yhteenveto
  [urakat]
  (let [kohteiden-lukumaara (reduce + 0 (map :yllapitokohteiden_lkm urakat))
        lahetetty-lkm (reduce + 0 (map :lahetetty_onnistuneesti urakat))
        lahetetty-yhteenveto (when-not (empty? urakat) [:span.lahetetty_onnistuneesti
                                                        [yleiset/tietoja {:class "body-text"}
                                                         "Lähetetyt: " (str lahetetty-lkm " (" (fmt/prosentti-opt (math/osuus-prosentteina lahetetty-lkm kohteiden-lukumaara) 0) ")")]])]
    lahetetty-yhteenveto))


(defn epaonnistuneet-lahetetyt-yhteenveto
  [urakat]
  (let [kohteiden-lukumaara (reduce + 0 (map :yllapitokohteiden_lkm urakat))
        epaonnistuneet-lkm (reduce + 0 (map :epaonnistuneet_lahetetyt urakat))
        epaonnistuneet-yhteenveto (when-not (empty? urakat) [:span.epaonnistuneet_lahetetyt
                                                             [yleiset/tietoja {:class "body-text"}
                                                              "Epäonnis\u00ADtuneet: " (str epaonnistuneet-lkm " (" (fmt/prosentti-opt (math/osuus-prosentteina epaonnistuneet-lkm kohteiden-lukumaara) 0) ")")]])]
    epaonnistuneet-yhteenveto))

(defn valmiit-ei-lahetetty-yhteenveto
  [urakat]
  (let [kohteiden-lukumaara (reduce + 0 (map :yllapitokohteiden_lkm urakat))
        valmiit-ei-hyvaksytty-lkm (reduce + 0 (map :valmiit_ei_lahetetty urakat))
        valmiit-ei-hyvaksytty-yhteenveto (when-not (empty? urakat) [:span.valmiit_ei_lahetetty
                                                                    [yleiset/tietoja {:class "body-text"}
                                                                     "Ei lähetetty " (str valmiit-ei-hyvaksytty-lkm " (" (fmt/prosentti-opt (math/osuus-prosentteina valmiit-ei-hyvaksytty-lkm kohteiden-lukumaara) 0) ")")]])]
    valmiit-ei-hyvaksytty-yhteenveto))

(defn aloittamatta-yhteenveto
  [urakat]
  (let [kohteiden-lukumaara (reduce + 0 (map :yllapitokohteiden_lkm urakat))
        aloittamatta-lkm (reduce + 0 (map :aloittamatta urakat))
        aloittamatta-yhteenveto (when-not (empty? urakat) [:span.aloittamatta
                                                           [yleiset/tietoja {:class "body-text"}
                                                            "Aloittamatta: " (str aloittamatta-lkm " (" (fmt/prosentti-opt (math/osuus-prosentteina aloittamatta-lkm kohteiden-lukumaara) 0) ")")]])]
    aloittamatta-yhteenveto))

(defn poikkeusten-yhteenveto
  [urakat]
  (let [kaikkien-urakoiden-lkm (count urakat)
        urakat-joissa-avoimia-laatupoikkeamia (count (filter (fn [rivi]
                                                               (pos-int? (:avoimet_laatupoikkeamat rivi)))
                                                       urakat))
        urakat-joissa-avoimia-turvallisuuspoikkeamia (count (filter (fn [rivi]
                                                                      (pos-int? (:avoimet_turvallisuuspoikkeamat rivi)))
                                                              urakat))
        urakat-joissa-ei-poikkeamia (count (filter (fn [rivi]
                                                     (and
                                                       (zero? (:avoimet_laatupoikkeamat rivi))
                                                       (zero? (:avoimet_turvallisuuspoikkeamat rivi)))) urakat))
        poikkeamien-yhteenveto (when-not (empty? urakat)
                                 [:span.valikatselmustiedot
                                  [yleiset/tietoja {:class "body-text"}
                                   "Avoimia laatupoikkeamia:" (str urakat-joissa-avoimia-laatupoikkeamia " (" (fmt/prosentti-opt (math/osuus-prosentteina urakat-joissa-avoimia-laatupoikkeamia kaikkien-urakoiden-lkm) 0) ")")
                                   "Avoimia turvallisuuspoikkeamia:" (str urakat-joissa-avoimia-turvallisuuspoikkeamia " (" (fmt/prosentti-opt (math/osuus-prosentteina urakat-joissa-avoimia-turvallisuuspoikkeamia kaikkien-urakoiden-lkm) 0) ")")
                                   "Ei avoimia poikkeamia: " (str urakat-joissa-ei-poikkeamia " (" (fmt/prosentti-opt (math/osuus-prosentteina urakat-joissa-ei-poikkeamia kaikkien-urakoiden-lkm) 0) ")")]])]
    poikkeamien-yhteenveto))

(defn lupaustietojen-yhteenveto
  [urakat]
  (let [kaikkien-urakoiden-lkm (count urakat)
        urakat-joissa-pisteet-syotetty (count (filter (fn [rivi]
                                                        (and (:toteutuneet_pisteet rivi) (:luvatut_pisteet rivi)))
                                                urakat))
        urakat-joista-tieto-puuttuu (- kaikkien-urakoiden-lkm urakat-joissa-pisteet-syotetty)
        lupauspisteiden-yhteenveto (when-not (empty? urakat)
                                     [:span.lupaustiedot
                                      [yleiset/tietoja {:class "body-text kojelauta-tietoja"}
                                       "Lupaukset puuttuvat" (str urakat-joista-tieto-puuttuu " (" (fmt/prosentti-opt (math/osuus-prosentteina urakat-joista-tieto-puuttuu kaikkien-urakoiden-lkm) 0) ")")
                                       "Lupaukset kirjattu:" (str urakat-joissa-pisteet-syotetty " (" (fmt/prosentti-opt (math/osuus-prosentteina urakat-joissa-pisteet-syotetty kaikkien-urakoiden-lkm) 0) ")")]])]
    lupauspisteiden-yhteenveto))

(defn valikatselmus-tilojen-yhteenveto
  "Palauttaa käyttöliittymän koosteriville välikatselmuksen tilojen yhteenvedon"
  [urakat]
  (let [kaikkien-urakoiden-lkm (count urakat)
        urakat-joissa-tavoitehintapaatos (count (filter (fn [rivi]
                                                          (some? (or (:tavoitehintaalituspaatos rivi) (:tavoitehintaylityspaatos rivi)))) urakat))
        urakat-joissa-jokin-lupauspaatos-tehtyna (count (filter (fn [rivi]
                                                                  (some? (:lupauspaatos rivi))) urakat))
        urakat-joissa-ei-paatoksia (count (filter (fn [rivi]
                                                    (and
                                                      (nil? (:tavoitehintaalituspaatos rivi))
                                                      (nil? (:tavoitehintaylityspaatos rivi))
                                                      (nil? (:kattohintapaatos rivi))
                                                      (nil? (:lupauspaatos rivi)))) urakat))
        valikatselmusten-yhteenveto (when-not (empty? urakat)
                                      [:span.valikatselmustiedot
                                       [yleiset/tietoja {:class "body-text"}
                                        "Ei yhtään päätöstä:" (str urakat-joissa-ei-paatoksia " (" (fmt/prosentti-opt (math/osuus-prosentteina urakat-joissa-ei-paatoksia kaikkien-urakoiden-lkm) 0) ")")
                                        "Tavoite\u00ADhinta\u00ADpäätös:" (str urakat-joissa-tavoitehintapaatos " (" (fmt/prosentti-opt (math/osuus-prosentteina urakat-joissa-tavoitehintapaatos kaikkien-urakoiden-lkm) 0) ")")
                                        "Lupaus\u00ADpäätös:" (str urakat-joissa-jokin-lupauspaatos-tehtyna " (" (fmt/prosentti-opt (math/osuus-prosentteina urakat-joissa-jokin-lupauspaatos-tehtyna kaikkien-urakoiden-lkm) 0) ")")]])]
    valikatselmusten-yhteenveto))

(defn ks-tilojen-yhteenveto
  "Palauttaa käyttöliittymän koosteriville kustannussuunnitelman tilojen yhteenvedon"
  [urakat]
  (let [kaikkien-urakoiden-lkm (count urakat)
        urakat-joissa-ks-aloittamatta (count (filter (fn [rivi]
                                                       (= "aloittamatta" (get-in rivi [:ks_tila :suunnitelman_tila])))
                                               urakat))
        urakat-joissa-ks-aloitettu (count (filter (fn [rivi]
                                                    (= "aloitettu" (get-in rivi [:ks_tila :suunnitelman_tila])))
                                            urakat))
        urakat-joissa-ks-valmiina (count (filter (fn [rivi]
                                                   (= "vahvistettu" (get-in rivi [:ks_tila :suunnitelman_tila])))
                                           urakat))
        ks-tilojen-yhteenveto (when-not (empty? urakat)
                                [:span.kustannussuunnitelmien-tiedot
                                 [yleiset/tietoja {:class "body-text"}
                                  "Aloittamatta:" (str urakat-joissa-ks-aloittamatta " (" (fmt/prosentti-opt (math/osuus-prosentteina urakat-joissa-ks-aloittamatta kaikkien-urakoiden-lkm) 0) ")")
                                  "Kesken:" (str urakat-joissa-ks-aloitettu " (" (fmt/prosentti-opt (math/osuus-prosentteina urakat-joissa-ks-aloitettu kaikkien-urakoiden-lkm) 0) ")")
                                  "Valmiina:" (str urakat-joissa-ks-valmiina " (" (fmt/prosentti-opt (math/osuus-prosentteina urakat-joissa-ks-valmiina kaikkien-urakoiden-lkm) 0) ")")]])]
    ks-tilojen-yhteenveto))

(defrecord AsetaSuodatin [avain valinta])
(defrecord HaeUrakat [])
(defrecord HaeUrakatOnnistui [vastaus])
(defrecord HaeUrakatEpaonnistui [vastaus])
(defrecord LataaTieturvallisuusErittely [urakka-id])
(defrecord LataaTieturvallisuusErittelyOnnistui [vastaus])
(defrecord LataaTieturvallisuusErittelyEpaonnistui [vastaus])
(defrecord AvaaTieturvallisuusDiagnostiikka [urakka-id urakka-nimi])
(defrecord TieturvallisuusDiagnostiikanJaksotOnnistui [vastaus])
(defrecord TieturvallisuusDiagnostiikanJaksotEpaonnistui [vastaus])
(defrecord ValitseTieturvallisuusDiagnostiikanJakso [jakso])
(defrecord HaeTieturvallisuusDiagnostiikka [])
(defrecord TieturvallisuusDiagnostiikkaOnnistui [vastaus])
(defrecord TieturvallisuusDiagnostiikkaEpaonnistui [vastaus])
(defrecord VaihdaTieturvallisuusDiagnostiikanTaso [tunniste])
(defrecord SuljeTieturvallisuusDiagnostiikka [])

(s/def ::tunniste
  #{:vaadittu-verkko :tarkastusreitit :tarkka-peitto
    :toleroitu-peitto :kattamaton-verkko :pois-suljettu-verkko})
(s/def ::geometria (s/nilable :harja.geo/geometria))
(s/def ::pituus (s/nilable number?))
(s/def ::lahde string?)
(s/def ::srid #(= 3067 %))
(s/def ::diagnostiikkataso
  (s/keys :req-un [::tunniste ::geometria ::pituus ::lahde ::srid]))
(s/def ::tasot
  (s/and
    (s/every ::diagnostiikkataso :min-count 6 :max-count 6)
    #(= (count %) (count (into #{} (map :tunniste) %)))))
(s/def ::vaadittu-pituus (s/and number? #(<= 0 %)))
(s/def ::tarkka-pituus ::vaadittu-pituus)
(s/def ::toleroitu-pituus ::vaadittu-pituus)
(s/def ::tarkka-prosentti (s/nilable number?))
(s/def ::toleroitu-prosentti (s/nilable number?))
(s/def ::tarkka-pois-suljettu-pituus ::vaadittu-pituus)
(s/def ::toleroitu-pois-suljettu-pituus ::vaadittu-pituus)
(s/def ::tarkastuksia nat-int?)
(s/def ::api-tarkastuksia nat-int?)
(s/def ::ui-tarkastuksia nat-int?)
(s/def ::puutteellisia-tarkastuksia nat-int?)
(s/def ::verkko-luotu (s/nilable pvm/pvm?))
(s/def ::laskennan-tila string?)
(s/def ::diagnostiikkakooste
  (s/keys :req-un [::vaadittu-pituus ::tarkka-pituus ::toleroitu-pituus
                   ::tarkka-prosentti ::toleroitu-prosentti
                   ::tarkka-pois-suljettu-pituus
                   ::toleroitu-pois-suljettu-pituus
                   ::tarkastuksia ::api-tarkastuksia ::ui-tarkastuksia
                   ::puutteellisia-tarkastuksia ::laskennan-tila
                   ::verkko-luotu]))
(s/def ::urakka-id pos-int?)
(s/def ::jakso-alku pvm/pvm?)
(s/def ::jakso-loppu pvm/pvm?)
(s/def ::urakka-nimi string?)
(s/def ::urakka (s/keys :req-un [::urakka-id ::urakka-nimi]))
(s/def ::jakso (s/keys :req-un [::jakso-alku ::jakso-loppu]))
(s/def ::laskentaversio pos-int?)
(s/def ::tallennettu ::diagnostiikkakooste)
(s/def ::nykyinen ::diagnostiikkakooste)
(s/def ::vanhentunut? boolean?)
(s/def ::diagnostiikkavastaus
  (s/keys :req-un [::urakka ::jakso ::laskentaversio ::tallennettu
                   ::nykyinen ::tasot ::srid ::vanhentunut?]))

(def +diagnostiikkatasot+
  {:vaadittu-verkko {:otsikko "Vaadittu verkko"
                    :vari "#404040"
                    :leveys 2
                    :katkoviiva [10 5]}
   :tarkastusreitit {:otsikko "Raakatarkastusreitit"
                    :vari "#005eb8"
                    :leveys 5}
   :tarkka-peitto {:otsikko "Tarkka peitto"
                  :vari "#007a3d"
                  :leveys 6}
   :toleroitu-peitto {:otsikko "Toleranssipeitto"
                     :vari "#f28e00"
                     :leveys 7
                     :katkoviiva [3 4]}
   :kattamaton-verkko {:otsikko "Kattamaton verkko"
                     :vari "#d8292f"
                     :leveys 4
                     :katkoviiva [8 4]}
   :pois-suljettu-verkko {:otsikko "20 000-sarjan pois suljettu verkko"
                         :vari "#6f2c91"
                         :leveys 4
                         :katkoviiva [2 3]}})

(def +diagnostiikkatasojen-tunnisteet+ (set (keys +diagnostiikkatasot+)))

(defn- diagnostiikka-geometria [taso tarkastustiedot]
  (let [{:keys [tunniste geometria pituus lahde]} taso
        {:keys [otsikko vari leveys katkoviiva]} (+diagnostiikkatasot+ tunniste)
        {:keys [tarkastuksia api-tarkastuksia ui-tarkastuksia]} tarkastustiedot]
    {:type tunniste
     :nimi (str otsikko ". "
             (fmt/pituus-opt pituus) ". Lähde: " lahde
             ". Tarkastuksia " tarkastuksia
             " (API " api-tarkastuksia ", UI " ui-tarkastuksia ").")
     :alue (cond-> (assoc geometria
                     :stroke {:color vari
                              :width leveys})
             katkoviiva (assoc-in [:stroke :dash] katkoviiva))}))

(defn- nayta-diagnostiikkatasot! [vastaus nakyvat-tasot]
  (doseq [tunniste +diagnostiikkatasojen-tunnisteet+]
    (karttatasot/poista-geometria! tunniste))
  (doseq [{:keys [tunniste geometria] :as taso} (:tasot vastaus)
          :when (and geometria (contains? nakyvat-tasot tunniste))]
    (karttatasot/nayta-geometria!
      tunniste
      (diagnostiikka-geometria taso (:nykyinen vastaus))))
  (when-let [geometriat (seq (keep :geometria (:tasot vastaus)))]
    (kartta-tiedot/keskita-kartta-alueeseen!
      (-> (geo/extent-monelle geometriat)
        (geo/laajenna-extent-prosentilla [0.05 0.05 0.05 0.05])))))

(defn- poista-diagnostiikkatasot! []
  (doseq [tunniste +diagnostiikkatasojen-tunnisteet+]
    (karttatasot/poista-geometria! tunniste)))

(defn- palauta-diagnostiikkakartta! [diagnostiikka]
  (poista-diagnostiikkatasot!)
  (swap! karttatasot/nakyman-geometriat merge (:vanhat-geometriat diagnostiikka))
  (when-let [koko (:kartankoko-ennen diagnostiikka)]
    (nav/vaihda-kartan-koko! koko))
  (when-let [extent (:kartan-extent-ennen diagnostiikka)]
    (reset! nav/kartan-extent extent)))

(defn siivoa-diagnostiikkakartta! []
  (palauta-diagnostiikkakartta!
    (:tieturvallisuus-diagnostiikka @tila))
  (swap! tila assoc :tieturvallisuus-diagnostiikka
    {:tila :suljettu
     :nakyvat-tasot #{}}))

(defn- erittelyparametrit
  ([app]
   (erittelyparametrit app nil))
  ([app urakka-id]
  (let [valitut-evkt (get-in app [:valinnat :evkt])]
    {:hoitokauden-alkuvuosi (get-in app [:valinnat :urakkavuosi])
     :urakka-idt (if urakka-id
                   #{urakka-id}
                   (into #{} (map :id (get-in app [:valinnat :urakat]))))
     :evk-idt (if-let [evk-id @nav/valittu-hallintayksikko-id]
                #{evk-id}
                (into #{} (map :id valitut-evkt)))})))

(def +erittely-kentat+
  [["Elinvoimakeskus" :evk-nimi]
   ["Urakka" :urakka-nimi]
   ["Jakso alkaa" :jakso-alku pvm/pvm-opt]
   ["Jakso loppuu" :jakso-loppu pvm/pvm-opt]
   ["Vaadittu pituus m" :vaadittu-pituus]
   ["Tarkka peitto m" :tarkka-pituus]
   ["Tarkka peitto %" :tarkka-prosentti]
   ["Toleranssipeitto m" :toleroitu-pituus]
   ["Toleranssipeitto %" :toleroitu-prosentti]
   ["20 000-sarjan tarkka pituus m" :pois-suljettu-tarkka-pituus]
   ["20 000-sarjan toleroitu pituus m" :pois-suljettu-toleroitu-pituus]
   ["Tarkastuksia" :tarkastuksia]
   ["API-tarkastuksia" :api-tarkastuksia]
   ["UI-tarkastuksia" :ui-tarkastuksia]
   ["Puutteellisia tarkastuksia" :puutteellisia-tarkastuksia]
   ["Laskennan tila" :laskennan-tila]
   ["Laskentaversio" :laskentaversio]
   ["Verkko tuotu" :verkko-luotu pvm/pvm-opt]
   ["Laskettu" :laskettu pvm/pvm-opt]])

(defn- csv-kentta [arvo]
  (str "\""
       (str/replace (if (nil? arvo) "" (str arvo)) "\"" "\"\"")
       "\""))

(defn erittely-csv [rivit]
  (let [muunna (fn [rivi [_ avain muunnos]]
                 (csv-kentta (if muunnos
                               (muunnos (avain rivi))
                               (avain rivi))))
        otsikko (str/join ";" (map (comp csv-kentta first) +erittely-kentat+))
        data (map #(str/join ";" (map (partial muunna %) +erittely-kentat+)) rivit)]
    (str "\ufeff" (str/join "\r\n" (cons otsikko data)))))

(defn lataa-erittely! [rivit]
  (let [linkki (.createElement js/document "a")
        sisalto (erittely-csv rivit)
        url (str "data:text/csv;charset=utf-8,"
                 (.encodeURIComponent js/window sisalto))]
    (.setAttribute linkki "href" url)
    (.setAttribute linkki "download" "harja-tieturvallisuuspeitto.csv")
    (.appendChild (.-body js/document) linkki)
    (.click linkki)
    (.remove linkki)))

(extend-protocol tuck/Event

  AsetaSuodatin
  (process-event [{:keys [avain valinta]} app]
    (assoc-in app [:valinnat avain] valinta))

  HaeUrakat
  (process-event [_ app]
    (tuck-apurit/post! :hae-urakat-kojelautaan
      (assoc (erittelyparametrit app)
        :urakkatyyppi (or (get-in app [:valinnat :urakkatyyppi :arvo]) :hoito))
      {:onnistui ->HaeUrakatOnnistui
       :epaonnistui ->HaeUrakatEpaonnistui})
    (assoc app
      :haku-kaynnissa? true
      :urakat []
      :urakkahaku nil))

  HaeUrakatOnnistui
  (process-event [{:keys [vastaus]} app]
    (assoc app
      :haku-kaynnissa? false
      :urakat vastaus
      :urakkahaku (tee-urakkahaku vastaus)))

  HaeUrakatEpaonnistui
  (process-event [_ app]
    (viesti/nayta-toast! "Virhe urakoiden haussa" :varoitus)
    (assoc app
      :urakat []
      :haku-kaynnissa? false))

  LataaTieturvallisuusErittely
  (process-event [{:keys [urakka-id]} app]
    (tuck-apurit/post! :hae-tieturvallisuuspeiton-erittely
      (erittelyparametrit app urakka-id)
      {:onnistui ->LataaTieturvallisuusErittelyOnnistui
       :epaonnistui ->LataaTieturvallisuusErittelyEpaonnistui})
    (assoc app :tieturvallisuus-erittely-haku? true))

  LataaTieturvallisuusErittelyOnnistui
  (process-event [{:keys [vastaus]} app]
    (if (seq vastaus)
      (do
        (lataa-erittely! vastaus)
        (viesti/nayta-toast! "Tieturvallisuuspeiton CSV ladattu" :onnistunut))
      (viesti/nayta-toast! "Valinnoilla ei ole tieturvallisuuspeiton erittelyä" :varoitus))
    (assoc app :tieturvallisuus-erittely-haku? false))

  LataaTieturvallisuusErittelyEpaonnistui
  (process-event [_ app]
    (viesti/nayta-toast! "Tieturvallisuuspeiton erittelyn haku epäonnistui" :varoitus)
    (assoc app :tieturvallisuus-erittely-haku? false))

  AvaaTieturvallisuusDiagnostiikka
  (process-event [{:keys [urakka-id urakka-nimi]} app]
    (palauta-diagnostiikkakartta!
      (:tieturvallisuus-diagnostiikka app))
    (tuck-apurit/post! :hae-tieturvallisuuspeiton-erittely
      (erittelyparametrit app urakka-id)
      {:onnistui ->TieturvallisuusDiagnostiikanJaksotOnnistui
       :epaonnistui ->TieturvallisuusDiagnostiikanJaksotEpaonnistui})
    (assoc app :tieturvallisuus-diagnostiikka
      {:tila :jaksot-ladataan
       :urakka-id urakka-id
       :urakka-nimi urakka-nimi
       :jaksot []
       :nakyvat-tasot #{}
       :kartankoko-ennen @nav/kartan-koko
       :kartan-extent-ennen @nav/kartan-extent
       :vanhat-geometriat
       (select-keys @karttatasot/nakyman-geometriat
         +diagnostiikkatasojen-tunnisteet+)}))

  TieturvallisuusDiagnostiikanJaksotOnnistui
  (process-event [{:keys [vastaus]} app]
    (let [urakka-id (get-in app [:tieturvallisuus-diagnostiikka :urakka-id])
          jaksot (urakkatilanne/diagnostiikka-jaksot vastaus urakka-id)]
      (assoc-in app [:tieturvallisuus-diagnostiikka]
        (assoc (:tieturvallisuus-diagnostiikka app)
          :tila (if (seq jaksot) :jakso-valittava :tyhja)
          :jaksot jaksot
          :valittu-jakso nil
          :virhe nil))))

  TieturvallisuusDiagnostiikanJaksotEpaonnistui
  (process-event [_ app]
    (viesti/nayta-toast! "Diagnostiikan jaksojen haku epäonnistui" :varoitus)
    (assoc-in app [:tieturvallisuus-diagnostiikka :tila] :virhe))

  ValitseTieturvallisuusDiagnostiikanJakso
  (process-event [{:keys [jakso]} app]
    (assoc-in app [:tieturvallisuus-diagnostiikka :valittu-jakso] jakso))

  HaeTieturvallisuusDiagnostiikka
  (process-event [_ app]
    (let [diagnostiikka (:tieturvallisuus-diagnostiikka app)]
      (if-let [jakso (:valittu-jakso diagnostiikka)]
        (do
          (tuck-apurit/post! :hae-tieturvallisuuspeiton-diagnostiikka
            {:urakka-id (:urakka-id diagnostiikka)
             :jakso-alku (:jakso-alku jakso)}
            {:onnistui ->TieturvallisuusDiagnostiikkaOnnistui
             :epaonnistui ->TieturvallisuusDiagnostiikkaEpaonnistui})
          (poista-diagnostiikkatasot!)
          (-> app
            (assoc-in [:tieturvallisuus-diagnostiikka :tila] :ladataan)
            (assoc-in [:tieturvallisuus-diagnostiikka :vastaus] nil)))
        app)))

  TieturvallisuusDiagnostiikkaOnnistui
  (process-event [{:keys [vastaus]} app]
    (if (s/valid? ::diagnostiikkavastaus vastaus)
      (let [nakyvat-tasot +diagnostiikkatasojen-tunnisteet+]
        (nav/vaihda-kartan-koko! :M)
        (nayta-diagnostiikkatasot! vastaus nakyvat-tasot)
        (assoc-in app [:tieturvallisuus-diagnostiikka]
          (assoc (:tieturvallisuus-diagnostiikka app)
            :tila (if (some :geometria (:tasot vastaus))
                    :valmis
                    :ei-geometriaa)
            :vastaus vastaus
            :nakyvat-tasot nakyvat-tasot
            :virhe nil)))
      (do
        (viesti/nayta-toast! "Diagnostiikkarajapinnan vastaus on virheellinen" :varoitus)
        (assoc-in app [:tieturvallisuus-diagnostiikka :tila] :virhe))))

  TieturvallisuusDiagnostiikkaEpaonnistui
  (process-event [{:keys [vastaus]} app]
    (poista-diagnostiikkatasot!)
    (viesti/nayta-toast! "Tieturvallisuuspeiton diagnostiikan haku epäonnistui" :varoitus)
    (assoc-in app [:tieturvallisuus-diagnostiikka]
      (assoc (:tieturvallisuus-diagnostiikka app)
        :tila :virhe
        :virhe vastaus)))

  VaihdaTieturvallisuusDiagnostiikanTaso
  (process-event [{:keys [tunniste]} app]
    (let [diagnostiikka (:tieturvallisuus-diagnostiikka app)
          nakyvat (if (contains? (:nakyvat-tasot diagnostiikka) tunniste)
                    (disj (:nakyvat-tasot diagnostiikka) tunniste)
                    (conj (:nakyvat-tasot diagnostiikka) tunniste))]
      (nayta-diagnostiikkatasot! (:vastaus diagnostiikka) nakyvat)
      (assoc-in app [:tieturvallisuus-diagnostiikka :nakyvat-tasot] nakyvat)))

  SuljeTieturvallisuusDiagnostiikka
  (process-event [_ app]
    (palauta-diagnostiikkakartta!
      (:tieturvallisuus-diagnostiikka app))
    (assoc app :tieturvallisuus-diagnostiikka
      {:tila :suljettu
       :nakyvat-tasot #{}})))
