(ns harja.tiedot.urakka.kulut.mhu-kulut
  (:require
    [tuck.core :as tuck]
    [clojure.string :as str]

    [harja.pvm :as pvm]
    [harja.ui.viesti :as viesti]
    [harja.domain.kulut :as kulut]
    [harja.asiakas.kommunikaatio :as k]
    [harja.tiedot.istunto :as istunto]
    [harja.tyokalut.tuck :as tuck-apurit]
    [harja.tiedot.urakka :as urakka-tila]
    [harja.tiedot.urakka.urakka :as tila]
    [harja.tiedot.navigaatio :as navigaatio])
  (:require-macros [harja.tyokalut.tuck :refer [varmista-kasittelyjen-jarjestys]]))

(defrecord AsetaNykyhetki [nykyhetki])
(defrecord LisaaKohdistus [lomake])
(defrecord PoistaKohdistus [indeksi])
(defrecord KohdistusTyyppi [tyyppi nro])
(defrecord ValitseTehtavaryhmaKohdistukselle [tehtavaryhma nro])
(defrecord TavoitehintaanKuuluminen [tavoitehinta nro])
(defrecord ValitseRahavarausKohdistukselle [rahavaraus nro])
(defrecord ValitseToimenpideKohdistukselle [toimenpide nro])
(defrecord ValitseMuutostyoKohdistukselle [muutostyo nro])
(defrecord ValitseTehtavaKohdistukselle [tehtava nro])
(defrecord KohdistuksenLisatieto [lisatieto nro])
(defrecord KohdistuksenLisatyonumero [lisatyonumero nro])
(defrecord KohdistuksenSumma [summa nro])
(defrecord KohdistuksenMaara [maara nro])
(defrecord KoontilaskunKuukausi [arvo])
(defrecord ValitseErapaiva [erapaiva])
(defrecord KoontilaskunNumero [koontilaskunnumero])
(defrecord KulunLisatieto [lisatieto])
(defrecord ValitseHoitokausi [vuosi])
(defrecord HaeLaskutusraja [vuosi])
(defrecord HaeLaskutusrajaOnnistui [vastaus])
(defrecord HaeLaskutusrajaEpaonnistui [vastaus])
(defrecord HaeHoitokaudenKulujenSumma [alkupvm loppupvm])
(defrecord HaeHoitokaudenKulujenSummaOnnistui [vastaus])
(defrecord HaeHoitokaudenKulujenSummaEpaonnistui [vastaus])
(defrecord HaeKulutYhteensaHakukuukauteenAsti [alkupvm loppupvm])
(defrecord HaeKulutYhteensaHakukuukauteenAstiOnnistui [vastaus])
(defrecord HaeKulutYhteensaHakukuukauteenAstiEpaonnistui [vastaus])
(defrecord HaeUrakanTavoitehintojenTilat [])
(defrecord TavoitehintojenTilatVastaanotettu [vastaus])
(defrecord TavoitehintojenTilojenHakuEpaonnistui [vastaus])

(defrecord KulujenSyotto [auki?])
(defrecord TallennaKulu [])
(defrecord AvaaKulu [kulu])
(defrecord NakymastaPoistuttiin [])
(defrecord PoistaKulu [id])
(defrecord PoistoOnnistui [tulos])
(defrecord AsetaHakukuukausi [kuukausi])
(defrecord AsetaHakuPaivamaara [alkupvm loppupvm])
(defrecord AsetaHakuAlkuPvm [pvm])
(defrecord AsetaHakuLoppuPvm [pvm])

(defrecord KuluHaettuLomakkeelle [kulu])

(defrecord LiiteLisatty [liite])
(defrecord LiitteenPoistoOnnistui [tulos parametrit])

(defrecord HaeTehtavatKaikilleKohdistuksille [lomake])
(defrecord HaeUrakanToimenpiteetJaTehtavaryhmat [urakka])
(defrecord HaeUrakanTehtavaryhmanTehtavat [urakka tehtavaryhma nro])
(defrecord GeneroiVhuYksikkohinnat [])
(defrecord GeneroiVhuYksikkohinnatOnnistui [vastaus])
(defrecord GeneroiVhuYksikkohinnatEpaonnistui [vastaus])
(defrecord HaeUrakanKulut [hakuparametrit])
(defrecord HaeUrakanToimenpiteet [hakuparametrit])
(defrecord OnkoLaskunNumeroKaytossa [laskun-numero])
(defrecord HaeUrakanMuutostyot [hakuparametrit])

(defrecord KutsuEpaonnistui [tulos parametrit])

(defrecord TarkistusOnnistui [tulos parametrit])
(defrecord TallennusOnnistui [tulos parametrit])
(defrecord ToimenpidehakuOnnistui [tulos])
(defrecord HaeUrakanTehtavaryhmanTehtavatOnnistui [tulos parametrit])
(defrecord KuluhakuOnnistui [tulos])
(defrecord HaeUrakanMuutostyotOnnistui [tulos])

(defrecord LataaLiite [id])
(defrecord PoistaLiite [id])

;; Haetaan välikatselmukset, eli päätökset, koska kulua ei voi syöttää/päivittää niille hoitokausille, joille välikatselmus on jo tehty
(defrecord HaeUrakanHintapaatokset [])
(defrecord HaeUrakanHintapaatoksetOnnistui [vastaus])
(defrecord HaeUrakanHintapaatoksetEpaonnistui [vastaus])

;; Haetaan urakan rahavaraukset
(defrecord HaeUrakanRahavaraukset [])
(defrecord HaeUrakanRahavarauksetOnnistui [vastaus])
(defrecord HaeUrakanRahavarauksetEpaonnistui [vastaus])

(defrecord HaeKaikkiTehtavaryhmat [hakuparametrit])
(defrecord HaeKaikkiTehtavaryhmatOnnistui [vastaus])
(defrecord PaivitaKohdistustenYksikkohinnat [erapaiva])
(defrecord PaivitaKohdistuksenYksikkohintaOnnistui [tulos parametrit])
(defrecord PaivitaKohdistuksenYksikkohintaEpaonnistui [tulos parametrit])

(defonce kuukaudet [:lokakuu :marraskuu :joulukuu :tammikuu :helmikuu :maaliskuu :huhtikuu :toukokuu :kesakuu :heinakuu :elokuu :syyskuu])

(defn erapaivan-hoitokausi
  "Palauttaa urakan hoitokauden [alku loppu], johon eräpäivä kuuluu."
  [erapaiva]
  (when erapaiva
    (some (fn [[alku loppu :as hk]]
            (when (pvm/valissa? erapaiva alku loppu) hk))
      @urakka-tila/valitun-urakan-hoitokaudet)))

(defn- aseta-erapaiva
  [app erapaiva]
  (let [vanha-erapaiva (get-in app [:lomake :erapaiva])]
    (when (and (= :vesivayla-hoito (-> @tila/yleiset :urakka :tyyppi))
            (not= (erapaivan-hoitokausi vanha-erapaiva)
              (erapaivan-hoitokausi erapaiva)))
      ((tuck/current-send-function) (->PaivitaKohdistustenYksikkohinnat erapaiva)))
    (assoc-in app [:lomake :erapaiva] erapaiva)))

(def muu-tehtava
  {:id -1
   :nimi "Muu tehtävä (ei määrämitattava)"
   :jarjestys 99999
   :emo nil
   :maaramitattava? true})

(def vuoden-paatoksen-kulun-tyypit
  {:tavoitepalkkio "Tavoitepalkkio"
   :tavoitehinnan-ylitys "Urakoitsija maksaa tavoitehinnan ylityksestä"
   :kattohinnan-ylitys "Urakoitsija maksaa tavoite- ja kattohinnan ylityksestä"
   :hoidonjohtopalkkion-muutos "Hoidonjohtopalkkion muutos"})

(def vuoden-paatoksen-tehtavaryhmien-nimet
  {:tavoitepalkkio "Hoitovuoden päättäminen / Tavoitepalkkio"
   :tavoitehinnan-ylitys "Hoitovuoden päättäminen / Urakoitsija maksaa tavoitehinnan ylityksestä"
   :kattohinnan-ylitys "Hoitovuoden päättäminen / Urakoitsija maksaa kattohinnan ylityksestä"
   :hoidonjohtopalkkion-muutos "G - Hoidonjohtopalkkio"})

(defn avain->tehtavaryhma [tehtavaryhmat avain]
  (first (filter #(= (:tehtavaryhma %) (get vuoden-paatoksen-tehtavaryhmien-nimet avain)) tehtavaryhmat)))

(defn parsi-summa [summa]
  (cond
    (not (string? summa)) summa
    (re-matches #"-?\d+(?:\.?,?\d+)?" (str summa))
    (-> summa
      str
      (str/replace "," ".")
      js/parseFloat)
    (not (or (str/blank? summa)
           (nil? summa))) summa
    :else 0))

(defn- merkitse-kentta-kosketuksi
  [{:keys [validoitava?]} args acc [polku arvo]]
  (let [paivitetty-lomake
        (apply
          (cond (and
                  (vector? polku)
                  (fn? arvo)) update-in
            (vector? polku) assoc-in
            (fn? arvo) update
            :else assoc)
          (into [acc polku arvo] (when (fn? arvo) args)))]
    (if (true? validoitava?)
      (vary-meta paivitetty-lomake (fn [lomake-meta]
                                     (update-in
                                       lomake-meta
                                       (conj [:validius]
                                         (if (keyword? polku)
                                           (vector polku)
                                           polku))
                                       (fn [meta-kentta]
                                         (assoc meta-kentta :tarkistettu? false
                                           :koskettu? true)))))
      paivitetty-lomake)))

(defn- vuoden-paatoksen-kulu? [{:keys [tehtavaryhmat]} kulu]
  (let [vuoden-paatoksen-tehtavaryhmat-set
        (into #{}
          (map :id (filter #(str/includes? (:tehtavaryhma %) "Hoitovuoden päättäminen") tehtavaryhmat)))]
    (-> kulu
      :kohdistukset
      first
      :tehtavaryhma
      vuoden-paatoksen-tehtavaryhmat-set
      boolean)))

(defn kulu->lomake [app kulu]
  (let [{suorittaja :suorittaja} kulu
        kl
        (-> kulu
          (dissoc :suorittaja)
          (assoc :vuoden-paatos-valittu? (vuoden-paatoksen-kulu? app kulu))
          (update :kohdistukset (fn [kohdistukset]
                                  (mapv (fn [kohdistus]
                                          (let [kohdistus-muutostyo-id (:muutos-id kohdistus)
                                                muutostyot (:urakan-muutostyot app)
                                                valittu-muutostyo (filter #(= (:id %) kohdistus-muutostyo-id) muutostyot)
                                                valittu-muutostyo (first valittu-muutostyo)
                                                toimenpide (some #(when (= (:toimenpideinstanssi kohdistus) (:toimenpideinstanssi %))
                                                                    %) (:toimenpiteet app))
                                                tehtavaryhma (some #(when (= (:tehtavaryhma kohdistus) (:id %))
                                                                      %) (:tehtavaryhmat app))

                                                ;; Hoitovuoden päätöksen tyyppi pitää päätellä kohdistukselle
                                                ;; Ja tässä vaiheessa se tehdään päättelemällä tehtäväryhmästä, että onko se hoitovuoden päätös.
                                                ;; Jos joskus energiaa jää, niin tämä pitää ehdottomasti muuttaa niin, että kohdistuksella on oikeasti tyyppi, joka on hoitovuoden päätös, ja sille voi valita
                                                ;; ne tehtäväryhmät, jotka ovat sille tyypille mahdollisia.
                                                hoitovuoden-paatostyyppi (when tehtavaryhma
                                                                           (first (keep #(when (= (val %) (:tehtavaryhma tehtavaryhma))
                                                                                           (key %)) vuoden-paatoksen-tehtavaryhmien-nimet)))
                                                kohdistustyyppi (keyword (:tyyppi kohdistus))
                                                tehtava (if (and (nil? (:tehtava kohdistus))
                                                              (:muu-tehtava-kaytossa kohdistus))
                                                          muu-tehtava
                                                          (:tehtava kohdistus))
                                                tehtava (cond-> tehtava
                                                          (and (map? tehtava)
                                                            (some? (:yksikkohinta kohdistus)))
                                                          (assoc :yksikkohinta (:yksikkohinta kohdistus)))]
                                            (-> kohdistus
                                              (assoc :lisatyo? (if (= "lisatyo" (:maksueratyyppi kohdistus)) true false))
                                              (assoc :tyyppi kohdistustyyppi)
                                              (assoc :toimenpide toimenpide)
                                              (assoc :tehtavaryhma tehtavaryhma)
                                              (assoc :valittu-muutostyo valittu-muutostyo)
                                              (assoc :hoitovuoden-paatostyyppi hoitovuoden-paatostyyppi)
                                              (assoc :tehtava tehtava))))
                                    kohdistukset))))
        kl (with-meta kl (tila/kulun-validointi-meta kl))]
    kl))

(defn palauta-hk-valitusta-kk [s]
  ;; "joulukuu/2-hoitovuosi" -> 2
  (when-let [[_ hoitovuosi-str] (re-find #"/(\d+)-hoitovuosi" s)]
    (js/parseInt hoitovuosi-str)))

(defn hoitovuosi-vuodeksi [alkuvuosi hoitovuosi]
  (+ alkuvuosi (dec hoitovuosi)))

(defn paatos-tehty-rivin-vuodelle? [app s]
  ;; Onko päätös tehty vuodelle eg. "joulukuu/2-hoitovuosi" 
  (let [hoitovuosi (palauta-hk-valitusta-kk s)
        alkuvuosi (pvm/vuosi (:alkupvm @navigaatio/valittu-urakka))
        rivin-vuosi (hoitovuosi-vuodeksi alkuvuosi hoitovuosi)]
    (some #(and (= rivin-vuosi (:vuosi %)) (:paatos-tehty? %))
      (:vuosittaiset-valikatselmukset app))))

(defn palauta-urakan-mahdolliset-koontilaskun-kuukaudet [app urakka-tila]
  (let [{:keys [alkupvm loppupvm]} urakka-tila
        alkuvuosi (pvm/vuosi alkupvm)
        loppuvuosi (pvm/vuosi loppupvm)
        hoitokauden-nro-vuodesta (fn [vuosi urakan-alkuvuosi urakan-loppuvuosi]
                                   (when (and (<= urakan-alkuvuosi vuosi) (>= urakan-loppuvuosi vuosi))
                                     (inc (- vuosi urakan-alkuvuosi))))
        hoitokaudet-ilman-valikatselmusta (keep #(hoitokauden-nro-vuodesta (:vuosi %) alkuvuosi loppuvuosi)
                                            (:vuosittaiset-valikatselmukset app))
        koontilaskun-kuukaudet (for [hv hoitokaudet-ilman-valikatselmusta
                                     kk kuukaudet]
                                 (str (name kk) "/" hv "-hoitovuosi"))]
    koontilaskun-kuukaudet))

(defn alusta-lomake [app]
  (let [urakan-alkupvm (:alkupvm @navigaatio/valittu-urakka)
        urakan-loppupvm (:loppupvm @navigaatio/valittu-urakka)
        nykyhetki (or (:nykyhetki app) (pvm/nyt))
        hk-loppu-pvm (pvm/hoitokauden-loppupvm (pvm/vuosi urakan-loppupvm))
        kuluva-hoitovuoden-nro (pvm/paivamaara->mhu-hoitovuosi-nro urakan-alkupvm (pvm/nyt))
        ;; Kuluva kuukausi ei voi olla pienempi, kuin urakan alkupvm:n kuukausi
        pienin-nyt-hetki (if (pvm/sama-tai-jalkeen? (pvm/nyt) urakan-alkupvm)
                           (pvm/nyt)
                           urakan-alkupvm)
        erapaiva (cond
                   ;; Nyt menee yli urakan loppupvm
                   (pvm/jalkeen? (pvm/nyt) hk-loppu-pvm)
                   hk-loppu-pvm

                   (and
                     (= (pvm/iso8601 (get-in app [:lomake :erapaiva])) (pvm/iso8601 (pvm/nyt)))
                     (pvm/sama-tai-jalkeen? (pvm/nyt) urakan-alkupvm))
                   (get-in app [:lomake :erapaiva])

                   ;; Jos eräpäpivä on ennen urakan alkua, niin siirretään eräpäivä urakan ensimmäiselle päivälle
                   :else
                   urakan-alkupvm)

        kuluva-kuukausi (pvm/kuukauden-nimi (pvm/kuukausi pienin-nyt-hetki))
        nyky-hoitokausi-lukittu? (some #(and
                                          (= (pvm/hoitokauden-alkuvuosi-nykyhetkesta (pvm/nyt)) (:vuosi %))
                                          (:paatos-tehty? %))
                                   (:vuosittaiset-valikatselmukset app))
        perus-koontilaskun-kuukausi (when (and
                                            (not nyky-hoitokausi-lukittu?)
                                            kuluva-hoitovuoden-nro
                                            (not= "kk ei välillä 1-12" kuluva-kuukausi))
                                      (str kuluva-kuukausi "/" kuluva-hoitovuoden-nro "-hoitovuosi"))

        koontilaskun-kuukaudet (palauta-urakan-mahdolliset-koontilaskun-kuukaudet app (-> @tila/tila :yleiset :urakka))

        ;; Jos nykyinen kk ei ole voimassa urakassa, aseta defaultti urakan viimeiseksi kuukaudeksi
        nykyinen-hk-voimassa? (some #(= % perus-koontilaskun-kuukausi) koontilaskun-kuukaudet)
        perus-koontilaskun-kuukausi (if nykyinen-hk-voimassa?
                                      perus-koontilaskun-kuukausi
                                      (last koontilaskun-kuukaudet))

        lomake tila/kulut-lomake-default
        lomake (-> lomake
                 (assoc :erapaiva erapaiva)
                 (assoc :koontilaskun-kuukausi perus-koontilaskun-kuukausi)
                 (with-meta (tila/kulun-validointi-meta lomake)))]
    lomake))

(defn- resetoi-kulunakyma []
  tila/kulut-default)

(defn palauta-tilapainen-erapaiva
  [{:keys [erapaiva-tilapainen] :as lomake}]
  (-> lomake
    (assoc :erapaiva erapaiva-tilapainen
      :koontilaskun-kuukausi (kulut/pvm->koontilaskun-kuukausi erapaiva-tilapainen (-> @tila/tila :yleiset :urakka :alkupvm)))
    (dissoc :erapaiva-tilapainen)))

(defn talleta-tilapainen-erapaiva
  [{:keys [erapaiva tarkistukset] :as lomake}]
  (let [numerolla-tarkistettu-pvm (-> tarkistukset :numerolla-tarkistettu-pvm :erapaiva)]
    (-> lomake
      (assoc :erapaiva-tilapainen erapaiva
        :koontilaskun-kuukausi (kulut/pvm->koontilaskun-kuukausi numerolla-tarkistettu-pvm (-> @tila/tila :yleiset :urakka :alkupvm)))
      (assoc :erapaiva numerolla-tarkistettu-pvm))))

(defn paivita-erapaivat-tarvittaessa
  [{:keys [tarkistukset erapaiva-tilapainen] :as lomake}]
  (let [numerolla-tarkistettu-pvm (-> tarkistukset :numerolla-tarkistettu-pvm)
        ei-konfliktia-ja-erapaiva-tallessa? (and
                                              (some? erapaiva-tilapainen)
                                              (false? numerolla-tarkistettu-pvm))
        konflikti-laskun-numerossa? (and (some? numerolla-tarkistettu-pvm)
                                      (not (false? numerolla-tarkistettu-pvm)))]
    (cond-> lomake
      ei-konfliktia-ja-erapaiva-tallessa?
      palauta-tilapainen-erapaiva

      konflikti-laskun-numerossa?
      talleta-tilapainen-erapaiva)))

(defn drop-nth
  "Droppaa collektionista indexillä n olevan alkio."
  [coll n]
  (keep-indexed #(when (not= %1 n) %2) coll))

(defn- paivita-kulu-nakyma [{:keys [valittu-hoitokausi haun-kuukausi viimeisin-haku] :as app}]
  (let [vuosi (when valittu-hoitokausi
                (some-> valittu-hoitokausi first pvm/vuosi))]
    ;; Korjaus että näkymän listaus päivittyy oikein, kun kulun päivittää
    (tuck/fx
      ;; Efektille annetaan muunnettu app-tila
      (-> app
        (assoc :syottomoodi false)
        (assoc :lomake (alusta-lomake app)))
      {:tuck.effect/type :laukaise-event
       :event (if haun-kuukausi
                ;; Jos kk valittu, hae pelkästään sen kuukauden kulut
                #(->HaeUrakanKulut viimeisin-haku)
                ;; Koko hoitokausi valittu, hae valitun hoitokauden kulut 
                #(->ValitseHoitokausi vuosi))}
      {:tuck.effect/type :laukaise-event
       :event ->HaeUrakanHintapaatokset})))

(defn- paivita-tehtavien-yksikkohinnat [app generoitu-tehtavat]
  (let [yksikkohinnat (into {} (map (juxt :tehtava :yksikkohinta) generoitu-tehtavat))
        paivita-tehtava (fn [tehtava]
                          (if (contains? yksikkohinnat (:id tehtava))
                            (assoc tehtava :yksikkohinta (get yksikkohinnat (:id tehtava)))
                            tehtava))]
    (update-in app [:lomake :kohdistukset]
      (fn [kohdistukset]
        (when kohdistukset
          (mapv (fn [kohdistus]
                  (let [kohdistus (-> kohdistus
                                    (update :tehtavaryhman-tehtavat
                                      (fn [tehtavat]
                                        (when tehtavat (mapv paivita-tehtava tehtavat))))
                                    (update :tehtava
                                      (fn [tehtava]
                                        (when tehtava (paivita-tehtava tehtava)))))
                        maara (:maara kohdistus)
                        yksikkohinta (get-in kohdistus [:tehtava :yksikkohinta])]
                    (if (and (number? maara) (number? yksikkohinta))
                      (assoc kohdistus :summa (* maara yksikkohinta))
                      kohdistus)))
            kohdistukset))))))

(defn- aseta-haku-menossa
  "Asettaa :tehtava-haku-menossa -lipun kaikille kohdistuksille, joilla on annettu tehtäväryhmä.
   Jos tehtavaryhma-id on nil, lippu asetetaan kaikille kohdistuksille."
  [app tehtavaryhma-id arvo]
  (update-in app [:lomake :kohdistukset]
    (fn [kohdistukset]
      (mapv (fn [kohdistus]
              (if (or (nil? tehtavaryhma-id)
                    (= tehtavaryhma-id (get-in kohdistus [:tehtavaryhma :id])))
                (assoc kohdistus :tehtava-haku-menossa arvo)
                kohdistus))
        kohdistukset))))

(extend-protocol tuck/Event

  AsetaNykyhetki
  (process-event [{nykyhetki :nykyhetki} app]
    (let [app (assoc app :nykyhetki nykyhetki)]
      ;; Aseta pvm-funktioiden käyttämä testipäivämäärä
      (if nykyhetki
        (pvm/aseta-kehitys-nykyhetki! nykyhetki)
        (pvm/poista-kehitys-nykyhetki!))
      app))

  LisaaKohdistus
  (process-event [{lomake :lomake} app]
    (let [kohdistukset (into [] (:kohdistukset lomake))
          default tila/kulut-kohdistus-default
          default (assoc default :rivi (count kohdistukset))
          kohdistukset (into [] (conj (get-in app [:lomake :kohdistukset]) default))
          kohdistukset (into [] (sort-by :rivi < kohdistukset))
          app (assoc-in app [:lomake :kohdistukset] kohdistukset)]
      app))

  PoistaKohdistus
  (process-event [{indeksi :indeksi} app]
    (let [kohdistukset (into [] (get-in app [:lomake :kohdistukset]))
          poistettava (nth kohdistukset indeksi)
          muokatut-kohdistukset (into [] (sort-by :rivi < (drop-nth kohdistukset indeksi)))
          ;; Määritellään jäljelle jääneiden kohdistusten :rivi avaimen numerot uusiksi
          muokatut-kohdistukset (into [] (map-indexed (fn [i kohdistus]
                                                        (assoc kohdistus :rivi i))
                                           muokatut-kohdistukset))
          app (-> app
                (assoc-in [:lomake :kohdistukset] muokatut-kohdistukset)
                (update-in [:lomake :poistetut-kohdistukset] conj poistettava))
          lomake (:lomake app)
          lomake (-> lomake
                   (with-meta (tila/kulun-validointi-meta lomake)))
          app (assoc app :lomake lomake)]
      app))

  KohdistusTyyppi
  (process-event [{tyyppi :tyyppi nro :nro} app]
    (let [;; Vaihdetaan kohdistuksen tyyppi ja nollataan kaikki mahdolliset aiemmat valinnat
          lisatyo? (cond
                     (= :lisatyo tyyppi) true
                     :else false)
          app (-> app
                (assoc-in [:lomake :kohdistukset nro :tyyppi] tyyppi)
                (assoc-in [:lomake :kohdistukset nro :lisatyo?] lisatyo?)
                (assoc-in [:lomake :kohdistukset nro :lisatyon-lisatieto] nil)
                (assoc-in [:lomake :kohdistukset nro :lisatyonumero] nil)
                (assoc-in [:lomake :kohdistukset nro :tehtavaryhma] nil)
                (assoc-in [:lomake :kohdistukset nro :tehtava] nil)
                (assoc-in [:lomake :kohdistukset nro :tehtavaryhman-tehtavat] nil)
                (assoc-in [:lomake :kohdistukset nro :tehtava-haku-menossa] false)
                (assoc-in [:lomake :kohdistukset nro :muu-tehtava-kaytossa] nil)
                (assoc-in [:lomake :kohdistukset nro :rahavaraus] nil)
                (assoc-in [:lomake :kohdistukset nro :toimenpide] nil)
                (assoc-in [:lomake :kohdistukset nro :tavoitehintainen] :true)
                (assoc-in [:lomake :kohdistukset nro :toimenpideinstanssi] nil))
          vhu-urakka? (= :vesivayla-hoito (-> @tila/yleiset :urakka :tyyppi))
          app (cond-> app
                vhu-urakka? (assoc-in [:lomake :kohdistukset nro :maara] nil)
                vhu-urakka? (assoc-in [:lomake :kohdistukset nro :summa] nil))
          app (if (and vhu-urakka? (#{:lisatyo :muukulu} tyyppi))
                (assoc-in app [:lomake :kohdistukset nro :toimenpideinstanssi]
                  (:toimenpideinstanssi (first (:toimenpiteet app))))
                app)
          lomake (:lomake app)
          lomake (-> lomake
                   (with-meta (tila/kulun-validointi-meta lomake)))
          app (assoc app :lomake lomake)]
      app))

  ValitseTehtavaryhmaKohdistukselle
  (process-event [{:keys [nro tehtavaryhma]} app]
    (let [urakka (-> @tila/yleiset :urakka)
          vhu-urakka? (= :vesivayla-hoito (:tyyppi urakka))
          ;; Toimenpideinstanssi on saatavilla tehtäväryhmän tiedoista, joten asetetaan se samalla
          app (-> app
                (assoc-in [:lomake :kohdistukset nro :toimenpideinstanssi] (:toimenpideinstanssi tehtavaryhma))
                (assoc-in [:lomake :kohdistukset nro :tehtavaryhma] tehtavaryhma)
                (assoc-in [:lomake :kohdistukset nro :tehtava] nil)
                (assoc-in [:lomake :kohdistukset nro :tehtavaryhman-tehtavat] nil)
                (assoc-in [:lomake :kohdistukset nro :tehtava-haku-menossa] true))
          app (cond-> app
                vhu-urakka? (assoc-in [:lomake :kohdistukset nro :maara] nil)
                vhu-urakka? (assoc-in [:lomake :kohdistukset nro :summa] nil))]
      ;; Haetaan tehtävät kun tehtäväryhmä valitaan
      (when (and tehtavaryhma (:id tehtavaryhma))
        ((tuck/current-send-function)
         (->HaeUrakanTehtavaryhmanTehtavat urakka tehtavaryhma nro)))
      app))

  TavoitehintaanKuuluminen
  (process-event [{tavoitehinta :tavoitehinta nro :nro} app]
    (let [vhu-urakka? (= :vesivayla-hoito (-> @tila/yleiset :urakka :tyyppi))
          app (-> app
                (assoc-in [:lomake :kohdistukset nro :tavoitehintainen] tavoitehinta)
                (assoc-in [:lomake :kohdistukset nro :tehtavaryhma] nil)
                (assoc-in [:lomake :kohdistukset nro :tehtava] nil)
                (assoc-in [:lomake :kohdistukset nro :tehtavaryhman-tehtavat] nil)
                (assoc-in [:lomake :kohdistukset nro :toimenpideinstanssi] nil)
                (assoc-in [:lomake :kohdistukset nro :toimenpide] nil)
                (assoc-in [:lomake :kohdistukset nro :maara] nil)
                (assoc-in [:lomake :kohdistukset nro :summa] nil))
          ;; VHU:lla toimenpidettä ei valita, joten toimenpideinstanssi asetetaan automaattisesti
          app (if vhu-urakka?
                (assoc-in app [:lomake :kohdistukset nro :toimenpideinstanssi]
                  (:toimenpideinstanssi (first (:toimenpiteet app))))
                app)
          lomake (:lomake app)
          lomake (-> lomake
                   (with-meta (tila/kulun-validointi-meta lomake)))
          app (assoc app :lomake lomake)]
      app))

  ValitseRahavarausKohdistukselle
  (process-event [{rahavaraus :rahavaraus nro :nro} app]
    (-> app
      ;; Poista mahdollinen tehtäväryhmä
      (assoc-in [:lomake :kohdistukset nro :tehtavaryhma] nil)
      ;; Aseta rahavaraus
      (assoc-in [:lomake :kohdistukset nro :rahavaraus] rahavaraus)))

  ValitseToimenpideKohdistukselle
  (process-event [{toimenpide :toimenpide nro :nro} app]
    (let [;; Toimenpideinstanssi on pakko antaa ja se on saatavilla toimenpiteen tiedoista, joten asetetaan se samalla
          app (-> app
                (assoc-in [:lomake :kohdistukset nro :toimenpide] toimenpide)
                (assoc-in [:lomake :kohdistukset nro :toimenpideinstanssi] (:toimenpideinstanssi toimenpide)))]
      app))

  ValitseMuutostyoKohdistukselle
  (process-event [{:keys [muutostyo nro]} app]
    (assoc-in app [:lomake :kohdistukset nro :valittu-muutostyo] muutostyo))

  ValitseTehtavaKohdistukselle
  (process-event [{tehtava :tehtava nro :nro} app]
    (let [muu-tehtava-kaytossa? (= (:id tehtava) -1)
          vhu-urakka? (= :vesivayla-hoito (-> @tila/yleiset :urakka :tyyppi))
          app (-> app
                (assoc-in [:lomake :kohdistukset nro :muu-tehtava-kaytossa] muu-tehtava-kaytossa?)
                (assoc-in [:lomake :kohdistukset nro :tehtava] tehtava))]
      (cond-> app
        vhu-urakka? (assoc-in [:lomake :kohdistukset nro :maara] nil)
        vhu-urakka? (assoc-in [:lomake :kohdistukset nro :summa] nil))))

  KohdistuksenLisatieto
  (process-event [{lisatieto :lisatieto nro :nro} app]
    (assoc-in app [:lomake :kohdistukset nro :lisatyon-lisatieto] lisatieto))

  KohdistuksenLisatyonumero
  (process-event [{lisatyonumero :lisatyonumero nro :nro} app]
    (assoc-in app [:lomake :kohdistukset nro :lisatyonumero]
      (cond
        (integer? lisatyonumero) lisatyonumero
        (and (string? lisatyonumero) (re-matches #"\d+" lisatyonumero)) (js/parseInt lisatyonumero 10)
        :else nil)))

  KohdistuksenSumma
  (process-event [{summa :summa nro :nro} app]
    (assoc-in app [:lomake :kohdistukset nro :summa] summa))

  KohdistuksenMaara
  (process-event [{maara :maara nro :nro} app]
    (let [yksikkohinta (or (get-in app [:lomake :kohdistukset nro :tehtava :indeksikorjattu_yksikkohinta])
                         (get-in app [:lomake :kohdistukset nro :tehtava :yksikkohinta]))
          maara (when-not (or (nil? maara) (and (string? maara) (str/blank? maara)))
                  (parsi-summa maara))
          summa (when (and (number? maara) (number? yksikkohinta))
                  (* maara yksikkohinta))]
      (-> app
        (assoc-in [:lomake :kohdistukset nro :maara] maara)
        (assoc-in [:lomake :kohdistukset nro :summa] summa))))

  KoontilaskunKuukausi
  (process-event [{arvo :arvo} app]
    (let [paatos-tehty? (paatos-tehty-rivin-vuodelle? app arvo)
          erapaiva (kulut/koontilaskun-kuukausi->pvm
                     arvo
                     (-> @tila/yleiset :urakka :alkupvm)
                     (-> @tila/yleiset :urakka :loppupvm))]
      (-> app
        (assoc-in [:lomake :koontilaskun-kuukausi] arvo)
        (assoc-in [:lomake :paatos-tehty?] paatos-tehty?)
        ;; Eräpäivän pitää olla aina saman koontilaskun kuukauden sisällä.
        (aseta-erapaiva erapaiva))))

  ValitseErapaiva
  (process-event [{erapaiva :erapaiva} app]
    (aseta-erapaiva app erapaiva))

  KoontilaskunNumero
  (process-event [{koontilaskunnumero :koontilaskunnumero} app]
    (let [app (assoc-in app [:lomake :laskun-numero] koontilaskunnumero)]
      app))

  KulunLisatieto
  (process-event [{lisatieto :lisatieto} app]
    (let [app (assoc-in app [:lomake :lisatieto] lisatieto)]
      app))

  ValitseHoitokausi
  (process-event [{vuosi :vuosi} app]
    (let [alkupvm (pvm/hoitokauden-alkupvm vuosi)
          loppupvm (pvm/paivan-lopussa (pvm/hoitokauden-loppupvm (inc vuosi)))]

      ;; Haetaan koko hoitovuoden kulut
      (tuck/action!
        (fn [e!]
          (when (istunto/ominaisuus-kaytossa? :mhu-muutokset)
            (e! (->HaeUrakanMuutostyot {:alkupvm alkupvm
                                        :loppupvm loppupvm})))
          (e! (->HaeUrakanKulut {:id (-> @tila/tila :yleiset :urakka :id)
                                 :alkupvm alkupvm
                                 :loppupvm loppupvm}))))

      (-> app
        (assoc :valittu-hoitokausi [alkupvm loppupvm])
        (assoc :hoitokauden-alkuvuosi vuosi)
        (assoc-in [:parametrit :haku-menossa] true)
        (assoc-in [:parametrit :haun-kuukausi] nil)
        (assoc-in [:parametrit :haun-alkupvm] nil)
        (assoc-in [:parametrit :haun-loppupvm] nil))))

  HaeLaskutusraja
  (process-event [{vuosi :vuosi} app]
    (tuck-apurit/post! :hae-urakan-laskutusraja
      {:urakka-id (-> @tila/tila :yleiset :urakka :id) :hoitovuosi vuosi}
      {:onnistui ->HaeLaskutusrajaOnnistui
       :epaonnistui ->HaeLaskutusrajaEpaonnistui})
    (-> app
      (assoc :haku-kaynnissa? (boolean vuosi))))

  HaeLaskutusrajaOnnistui
  (process-event [{:keys [vastaus]} app]
    (-> app
      (assoc :haku-kaynnissa? false)
      (assoc :laskutusraja-kaytossa? (:laskutusraja-kaytossa vastaus))
      (assoc :laskutusraja (:laskutusraja vastaus))))

  HaeLaskutusrajaEpaonnistui
  (process-event [{:keys [vastaus]} app]
    (viesti/nayta-toast! (str "Tietojen haku epäonnistui: " (pr-str vastaus)) :varoitus viesti/viestin-nayttoaika-pitka)
    (assoc app :haku-kaynnissa? false))

  HaeHoitokaudenKulujenSumma
  (process-event [{:keys [alkupvm loppupvm]} app]
    (tuck-apurit/post! :hae-hoitokauden-kulujen-summa
      {:urakka-id (-> @tila/tila :yleiset :urakka :id)
       :alkupvm alkupvm
       :loppupvm loppupvm}
      {:onnistui ->HaeHoitokaudenKulujenSummaOnnistui
       :epaonnistui ->HaeHoitokaudenKulujenSummaEpaonnistui})
    (-> app
      (assoc :hoitokauden-kulujen-summa-haku-kaynnissa? true)))

  HaeHoitokaudenKulujenSummaOnnistui
  (process-event [{:keys [vastaus]} app]
    (-> app
      (assoc :hoitokauden-kulujen-summa-haku-kaynnissa? false)
      (assoc :hoitokauden-kulujen-summa vastaus)))

  HaeHoitokaudenKulujenSummaEpaonnistui
  (process-event [{:keys [vastaus]} app]
    (viesti/nayta-toast! (str "Hoitokauden kulujen summan haku epäonnistui: " (pr-str vastaus)) :varoitus viesti/viestin-nayttoaika-pitka)
    (assoc app :hoitokauden-kulujen-summa-haku-kaynnissa? false))

  HaeKulutYhteensaHakukuukauteenAsti
  (process-event [{:keys [alkupvm loppupvm]} app]
    (tuck-apurit/post! :hae-hoitokauden-kulujen-summa
      {:urakka-id (-> @tila/tila :yleiset :urakka :id)
       :alkupvm alkupvm
       :loppupvm loppupvm}
      {:onnistui ->HaeKulutYhteensaHakukuukauteenAstiOnnistui
       :epaonnistui ->HaeKulutYhteensaHakukuukauteenAstiEpaonnistui})
    (-> app
      (assoc :kulut-yhteensa-hakukuukauteen-asti-haku-kaynnissa? true)))

  HaeKulutYhteensaHakukuukauteenAstiOnnistui
  (process-event [{:keys [vastaus]} app]
    (-> app
      (assoc :kulut-yhteensa-hakukuukauteen-asti-haku-kaynnissa? false)
      (assoc :kulut-yhteensa-hakukuukauteen-asti vastaus)))

  HaeKulutYhteensaHakukuukauteenAstiEpaonnistui
  (process-event [{:keys [vastaus]} app]
    (viesti/nayta-toast! (str "Kumulatiivisten kulujen haku epäonnistui: " (pr-str vastaus)) :varoitus viesti/viestin-nayttoaika-pitka)
    (assoc app :kulut-yhteensa-hakukuukauteen-asti-haku-kaynnissa? false))

  HaeUrakanTavoitehintojenTilat
  (process-event [_ app]
    (tuck-apurit/post! :hae-urakan-tavoitehintojen-tilat
      {:urakka-id (-> @tila/tila :yleiset :urakka :id)}
      {:onnistui ->TavoitehintojenTilatVastaanotettu
       :epaonnistui ->TavoitehintojenTilojenHakuEpaonnistui})
    (-> app
      (assoc :tavoitehintojen-tilojen-haku-kaynnissa? true)))

  TavoitehintojenTilatVastaanotettu
  (process-event [{:keys [vastaus]} app]
    (-> app
      (assoc :tavoitehintojen-tilojen-haku-kaynnissa? false)
      (assoc :urakan-tavoitehintojen-tilat vastaus)))

  TavoitehintojenTilojenHakuEpaonnistui
  (process-event [{:keys [vastaus]} app]
    (viesti/nayta-toast! (str "Tavoitehintojen haku epäonnistui: " (pr-str vastaus)) :varoitus viesti/viestin-nayttoaika-pitka)
    (assoc app :tavoitehintojen-tilojen-haku-kaynnissa? false))

  NakymastaPoistuttiin
  (process-event [_ _app]
    (resetoi-kulunakyma))

  LiitteenPoistoOnnistui
  (process-event [{_tulos :tulos {id :liite-id} :parametrit} app]
    (-> app
      (update-in
        [:lomake :liitteet]
        (fn [liitteet]
          (filter #(not (= id (:liite-id %))) liitteet)))
      (update-in [:parametrit :haetaan] dec)))

  PoistaLiite
  (process-event [{id :id} {:keys [lomake] :as app}]
    (if (nil? (:id lomake))
      (update-in app
        [:lomake :liitteet]
        (fn [liitteet]
          (filter #(not (= id (:liite-id %))) liitteet)))
      (do
        (tuck-apurit/post! :poista-kulun-liite
          {:urakka-id (-> @tila/tila :yleiset :urakka :id)
           :kulu-id (:id lomake)
           :liite-id id}
          {:onnistui ->LiitteenPoistoOnnistui
           :onnistui-parametrit [{:liite-id id}]
           :epaonnistui ->KutsuEpaonnistui
           :paasta-virhe-lapi? true})
        (update-in app [:parametrit :haetaan] inc))))

  LataaLiite
  (process-event [_ app]
    app)

  LiiteLisatty
  (process-event [{{:keys [nimi id tyyppi koko]} :liite} app]
    (update-in app
      [:lomake :liitteet]
      conj
      {:liite-id id
       :liite-nimi nimi
       :liite-tyyppi tyyppi
       :liite-koko koko}))

  TarkistusOnnistui
  (process-event [{tulos :tulos {:keys [ei-async-laskuria]} :parametrit} app]
    (->
      app
      (update-in [:parametrit :haetaan] (if ei-async-laskuria identity dec))
      (assoc-in [:lomake :tarkistukset :numerolla-tarkistettu-pvm] tulos)
      (update :lomake paivita-erapaivat-tarvittaessa)))

  TallennusOnnistui
  (process-event [_ app]
    (paivita-kulu-nakyma app))

  KuluhakuOnnistui
  (process-event [{tulos :tulos} app]
    (-> app
      (assoc :kulut tulos)
      (assoc-in [:parametrit :haku-menossa] false)
      (update-in [:parametrit :haetaan] dec)))

  ToimenpidehakuOnnistui
  (process-event [{tulos :tulos} app]
    (let [kasitelty (set
                      (flatten
                        (mapv
                          (fn [{:keys [tehtavaryhma-id tehtavaryhma-nimi toimenpide jarjestys toimenpide-id toimenpideinstanssi]}]
                            (vector
                              {:toimenpideinstanssi toimenpideinstanssi :toimenpide-id toimenpide-id :toimenpide toimenpide :jarjestys jarjestys}
                              {:tehtavaryhma tehtavaryhma-nimi :id tehtavaryhma-id :toimenpide toimenpide-id :toimenpideinstanssi toimenpideinstanssi :jarjestys jarjestys}))
                          tulos)))
          {:keys [tehtavaryhmat toimenpiteet]} (reduce
                                                 (fn [k asia]
                                                   (let [toimenpide-rivi? (nil? (:tehtavaryhma asia))
                                                         toimenpide-rivi-olemassa? (when toimenpide-rivi?
                                                                                     (some #(and (= (:toimenpideinstanssi %)
                                                                                                   (:toimenpideinstanssi asia))
                                                                                              (= (:toimenpide-id %)
                                                                                                (:toimenpide-id asia)))
                                                                                       (:toimenpiteet k)))]
                                                     (apply update k
                                                       (if toimenpide-rivi?
                                                         :toimenpiteet
                                                         :tehtavaryhmat)
                                                       (if (and toimenpide-rivi-olemassa?
                                                             toimenpide-rivi?)
                                                         [identity]
                                                         [conj asia]))))
                                                 {:tehtavaryhmat []
                                                  :toimenpiteet []}
                                                 (sort-by :jarjestys kasitelty))]
      (-> app
        (update-in [:parametrit :haetaan] dec)
        (assoc :toimenpiteet toimenpiteet)
        (assoc :tehtavaryhmat tehtavaryhmat))))

  KutsuEpaonnistui
  (process-event [{{:keys [ei-async-laskuria viesti]} :parametrit :as tulos} app]
    (cond
      ;; Jos backend heitti throw+, näytä käyttäjille selkeästi mikä virhe tapahtui
      (some? (get-in tulos [:tulos :response :virhe]))
      ;; Voi olla pitkä viesti, anna käyttäjälle aikaa lukea 
      (viesti/nayta-toast! (str (get-in tulos [:tulos :response :virhe])) :varoitus viesti/viestin-nayttoaika-aareton)

      viesti
      (viesti/nayta! viesti :danger))

    (-> app
      (assoc-in [:parametrit :haku-menossa] false)
      (update-in [:parametrit :haetaan] (if ei-async-laskuria identity dec))))

  HaeUrakanToimenpiteet
  (process-event [{:keys [hakuparametrit]} app]
    (varmista-kasittelyjen-jarjestys
      (tuck-apurit/post! :tehtavaryhmat-ja-toimenpiteet
        {:urakka-id (:id hakuparametrit)
         :muutokset-kaytossa? (istunto/ominaisuus-kaytossa? :mhu-muutokset)}
        {:onnistui ->ToimenpidehakuOnnistui
         :epaonnistui ->KutsuEpaonnistui
         :epaonnistui-parametrit [{:viesti "Urakan tehtäväryhmien ja toimenpiteiden haku epäonnistui"}]
         :paasta-virhe-lapi? true}))
    (update-in app [:parametrit :haetaan] inc))

  HaeUrakanMuutostyot
  (process-event [{:keys [hakuparametrit]} app]
    (varmista-kasittelyjen-jarjestys
      (tuck-apurit/post! :hae-urakan-muutostyot
        {:valittu-hoitokausi [(:alkupvm hakuparametrit) (:loppupvm hakuparametrit)]
         :urakka-id @navigaatio/valittu-urakka-id}
        {:onnistui ->HaeUrakanMuutostyotOnnistui
         :epaonnistui ->KutsuEpaonnistui
         :epaonnistui-parametrit [{:viesti "Urakan muutostöiden haku epäonnistui"}]
         :paasta-virhe-lapi? true}))
    (update-in app [:parametrit :haetaan] inc))

  HaeUrakanMuutostyotOnnistui
  (process-event [{tulos :tulos} app]
    (-> app
      (update-in [:parametrit :haetaan] dec)
      (assoc :urakan-muutostyot tulos)))

  HaeUrakanKulut
  (process-event [{{:keys [id alkupvm loppupvm kuukausi] :as viimeisin-haku} :hakuparametrit} app]
    (let [alkupvm (or alkupvm (first kuukausi))
          loppupvm (or loppupvm (second kuukausi))]
      (tuck-apurit/post! :kulut-kohdistuksineen
        {:urakka-id id
         :alkupvm alkupvm
         :loppupvm loppupvm}
        {:onnistui ->KuluhakuOnnistui
         :epaonnistui ->KutsuEpaonnistui
         :epaonnistui-parametrit [{:viesti "Urakan kulujen haku epäonnistui"}]
         :paasta-virhe-lapi? true}))
    (-> app
      (assoc-in [:parametrit :viimeisin-haku] viimeisin-haku)
      (assoc-in [:parametrit :haku-menossa] true)
      (update-in [:parametrit :haetaan] inc)))

  HaeUrakanToimenpiteetJaTehtavaryhmat
  (process-event
    [{:keys [urakka]} app]
    (tuck-apurit/post! :tehtavaryhmat-ja-toimenpiteet
      {:urakka-id urakka}
      {:onnistui ->ToimenpidehakuOnnistui
       :epaonnistui ->KutsuEpaonnistui
       :epaonnistui-parametrit [{:viesti "Urakan toimenpiteiden ja tehtäväryhmien haku epäonnistui"}]
       :paasta-virhe-lapi? true})
    (update-in app [:parametrit :haetaan] inc))

  ;; Kutsu tätä myös silloin, kun tehtäväryhmä on null, jos tietorakenteen elementit tarvitaan.
  ;; Esim. kulukohdistusten esittäminen vaatii, että tietorakenne on kokonainen.
  ;; Tehtävien haku tehdään vain, kun tehtäväryhmä-id on olemassa.
  HaeUrakanTehtavaryhmanTehtavat
  (process-event
    [{:keys [urakka tehtavaryhma nro]} app]
    (when (and tehtavaryhma (:id tehtavaryhma)) (tuck-apurit/post! :hae-tehtavaryhman-tehtavat-urakalle
                                                  {:urakka-id (:id urakka)
                                                   :tehtavaryhma-id (:id tehtavaryhma)
                                                   :valittu-hoitokausi (or (erapaivan-hoitokausi (get-in app [:lomake :erapaiva]))
                                                                         @urakka-tila/valittu-hoitokausi)}
                                                  {:onnistui ->HaeUrakanTehtavaryhmanTehtavatOnnistui
                                                   :onnistui-parametrit [{:nro nro}]
                                                   :epaonnistui ->KutsuEpaonnistui
                                                   :epaonnistui-parametrit [{:viesti "Tehtävien haku epäonnistui"}]
                                                   :paasta-virhe-lapi? true}))
    (-> app (assoc-in [:lomake :kohdistukset nro :tehtavaryhman-tehtavat] nil)
      (assoc-in [:lomake :kohdistukset nro :tehtava] nil)
      (assoc-in [:lomake :kohdistukset nro :tehtava-haku-menossa] true)))


  HaeUrakanTehtavaryhmanTehtavatOnnistui
  (process-event [{tulos :tulos {:keys [nro]} :parametrit} app]
    (let [lomake (-> (:lomake app)
                   (assoc-in [:kohdistukset nro :tehtavaryhman-tehtavat] tulos)
                   (assoc-in [:kohdistukset nro :tehtava-haku-menossa] false))
          ;; Aseta ainoa tehtävä valinnaksi
          lomake (if (= 1 (count tulos))
                   (assoc-in lomake [:kohdistukset nro :tehtava] (first tulos))
                   lomake)
          lomake (with-meta lomake (tila/kulun-validointi-meta lomake))]
      (assoc app :lomake lomake)))

  GeneroiVhuYksikkohinnat
  (process-event [_ app]
    (let [urakka (:urakka @tila/yleiset)
          valittu-hoitokausi @urakka-tila/valittu-hoitokausi]
      (tuck-apurit/post! :generoi-vhu-yksikkohinnat
        {:urakka-id (:id urakka)
         :valittu-hoitokausi valittu-hoitokausi}
        {:onnistui ->GeneroiVhuYksikkohinnatOnnistui
         :epaonnistui ->GeneroiVhuYksikkohinnatEpaonnistui
         :paasta-virhe-lapi? true})
      (assoc-in app [:parametrit :vhu-yksikkohintojen-generointi-kaynnissa?] true)))

  GeneroiVhuYksikkohinnatOnnistui
  (process-event [{vastaus :vastaus} app]
    (let [tehtavat (:tehtavat vastaus)
          app (-> app
                (paivita-tehtavien-yksikkohinnat tehtavat)
                (assoc-in [:parametrit :vhu-yksikkohintojen-generointi-kaynnissa?] false))]
      (viesti/nayta-toast! (str "Yksikköhintoja generoitiin " (count tehtavat) " tehtävälle.") :onnistui)
      app))

  GeneroiVhuYksikkohinnatEpaonnistui
  (process-event [{vastaus :vastaus} app]
    (js/console.error "VHU-yksikköhintojen generointi epäonnistui." (pr-str vastaus))
    (viesti/nayta-toast! "VHU-yksikköhintojen generointi epäonnistui." :varoitus)
    (assoc-in app [:parametrit :vhu-yksikkohintojen-generointi-kaynnissa?] false))

  HaeKaikkiTehtavaryhmat
  (process-event [{:keys [hakuparametrit]} app]
    (varmista-kasittelyjen-jarjestys
      (tuck-apurit/post! :hae-kaikkien-tehtavaryhmien-nimet
        {:urakka-id (:id hakuparametrit)}
        {:onnistui ->HaeKaikkiTehtavaryhmatOnnistui
         :epaonnistui ->KutsuEpaonnistui
         :epaonnistui-parametrit [{:viesti "Tehtäväryhmien haku epäonnistui"}]
         :paasta-virhe-lapi? true}))
    (update-in app [:parametrit :haetaan] inc))

  HaeKaikkiTehtavaryhmatOnnistui
  (process-event [{:keys [vastaus]} app]
    (-> app
      (update-in [:parametrit :haetaan] dec)
      (assoc :kaikkien_tehtavaryhmien_nimet vastaus)))

  HaeTehtavatKaikilleKohdistuksille
  (process-event [{lomake :lomake} app]
    (let [urakka (-> @tila/yleiset :urakka)]
      (doseq [idx (range (count (:kohdistukset lomake)))]
        (let [kohdistus (get-in lomake [:kohdistukset idx])
              tehtavaryhma (:tehtavaryhma kohdistus)]
          ((tuck/current-send-function)
           ;; Ei rajata tässä kohtaa tehtävähakua, vaikka tehtäväryhmää ei kohdistuksessa olisikaan.
           ;; Käsittelijä rakentaa kohdistusten esittämisessä tarvittavan tietorakenteen.
           (->HaeUrakanTehtavaryhmanTehtavat urakka tehtavaryhma idx))))
      app))

  KuluHaettuLomakkeelle
  (process-event [{kulu :kulu} app]
    (let [lomake (kulu->lomake app kulu)
          app (-> app
                (assoc-in [:parametrit :haku-menossa] false)
                (update-in [:parametrit :haetaan] dec)
                (assoc :syottomoodi true :lomake lomake))]
      ((tuck/current-send-function) (->HaeTehtavatKaikilleKohdistuksille lomake))
      app))

  AvaaKulu
  (process-event [{kulu :kulu} app]
    (-> app
      (tuck-apurit/post! :hae-kulu
        {:urakka-id (-> @tila/yleiset :urakka :id)
         :id kulu}
        {:onnistui ->KuluHaettuLomakkeelle
         :epaonnistui ->KutsuEpaonnistui})
      (update-in [:parametrit :haetaan] inc)
      (assoc-in [:parametrit :haku-menossa] true)))

  OnkoLaskunNumeroKaytossa
  (process-event [{laskun-numero :laskun-numero} app]
    (tuck-apurit/post! :tarkista-laskun-numeron-paivamaara
      {:laskun-numero (when (seq laskun-numero) laskun-numero)
       :urakka (-> @tila/yleiset :urakka :id)}
      {:onnistui ->TarkistusOnnistui
       :onnistui-parametrit [{:ei-async-laskuria true}]
       :epaonnistui ->KutsuEpaonnistui
       :epaonnistui-parametrit [{:ei-async-laskuria true}]
       :paasta-virhe-lapi? true})
    app)

  TallennaKulu
  (process-event
    [_ {{:keys [kohdistukset koontilaskun-kuukausi liitteet
                laskun-numero lisatieto erapaiva id] :as lomake} :lomake
        _ :parametrit :as app}]
    (let [urakka (-> @tila/yleiset :urakka :id)
          kokonaissumma (reduce #(+ %1 (if (true? (:poistettu %2))
                                         0
                                         (parsi-summa (:summa %2))))
                          0
                          kohdistukset)
          {validoi-fn :validoi} (meta lomake)
          validoitu-lomake (validoi-fn lomake)
          {validi? :validi?} (meta validoitu-lomake)
          tyyppi (or "laskutettava" "kiinteasti-hinnoiteltu")

          ;; Muuta tehtäväryhmä mäpit id:ksi
          kohdistukset (mapv
                         (fn [kohdistus]
                           (let [tehtavaryhmaid (get-in kohdistus [:tehtavaryhma :id])]
                             (assoc kohdistus :tehtavaryhma tehtavaryhmaid)))
                         kohdistukset)]
      (if (true? validi?)
        (tuck-apurit/post! :tallenna-kulu
          {:urakka-id urakka
           :kulu-kohdistuksineen
           {:kohdistukset kohdistukset
            :erapaiva erapaiva
            :id (when-not (nil? id) id)
            :urakka urakka
            :kokonaissumma kokonaissumma
            :laskun-numero (when (seq laskun-numero) laskun-numero)
            :lisatieto lisatieto
            :tyyppi tyyppi
            :liitteet liitteet
            :koontilaskun-kuukausi koontilaskun-kuukausi}}
          {:onnistui ->TallennusOnnistui
           :epaonnistui ->KutsuEpaonnistui
           :paasta-virhe-lapi? true})
        (js/console.error "Lomaketta ei tallennettu, koska lomake ei ole validi." (pr-str validi?)))

      (cond-> app
        true
        (assoc :lomake (assoc validoitu-lomake :paivita (inc (:paivita validoitu-lomake))))

        (true? validi?)
        (->
          (update-in [:parametrit :haetaan] inc)
          (assoc-in [:parametrit :haku-menossa] true)))))

  PoistoOnnistui
  (process-event
    [_ app]
    (paivita-kulu-nakyma app))

  PoistaKulu
  (process-event
    [{:keys [id]} app]
    (tuck-apurit/post! :poista-kulu
      {:urakka-id (-> @tila/yleiset :urakka :id)
       :id id}
      {:onnistui ->PoistoOnnistui
       :epaonnistui ->KutsuEpaonnistui
       :epaonnistui-parametrit [{:viesti "Poisto epäonistui"}]})
    (-> app
      (assoc-in [:parametrit :haku-menossa] true)
      (update-in [:parametrit :haetaan] inc)))

  AsetaHakukuukausi
  (process-event [{:keys [kuukausi]} app]
    (-> app
      (assoc-in [:parametrit :haun-alkupvm] nil)
      (assoc-in [:parametrit :haun-loppupvm] nil)
      (assoc-in [:parametrit :haun-kuukausi] kuukausi)))

  AsetaHakuPaivamaara
  (process-event
    [{:keys [alkupvm loppupvm]} app]
    (-> app
      (assoc-in [:parametrit :haun-kuukausi] nil)
      (assoc-in [:parametrit :haun-alkupvm] (or alkupvm (-> @tila/yleiset :urakka :alkupvm)))
      (assoc-in [:parametrit :haun-loppupvm] (or loppupvm (-> @tila/yleiset :urakka :loppupvm)))))

  AsetaHakuAlkuPvm
  (process-event
    [{:keys [pvm]} app]
    (-> app
      (assoc-in [:parametrit :haun-kuukausi] nil)
      (assoc-in [:parametrit :haun-alkupvm] pvm)))

  AsetaHakuLoppuPvm
  (process-event
    [{:keys [pvm]} app]
    (-> app
      (assoc-in [:parametrit :haun-kuukausi] nil)
      (assoc-in [:parametrit :haun-loppupvm] pvm)))

  HaeUrakanHintapaatokset
  (process-event [_ app]
    (tuck-apurit/post! :hae-urakan-hintapaatokset
      {:urakka-id @navigaatio/valittu-urakka-id}
      {:onnistui ->HaeUrakanHintapaatoksetOnnistui
       :epaonnistui ->HaeUrakanHintapaatoksetEpaonnistui})
    app)

  HaeUrakanHintapaatoksetOnnistui
  (process-event [{vastaus :vastaus} app]
    (assoc app :vuosittaiset-valikatselmukset vastaus))

  HaeUrakanHintapaatoksetEpaonnistui
  (process-event [{vastaus :vastaus} app]
    (assoc app :vuosittaiset-valikatselmukset nil))

  HaeUrakanRahavaraukset
  (process-event [_ app]
    (tuck-apurit/post! :hae-urakan-rahavaraukset
      {:urakka-id (-> @tila/yleiset :urakka :id)}
      {:onnistui ->HaeUrakanRahavarauksetOnnistui
       :epaonnistui ->HaeUrakanRahavarauksetEpaonnistui})
    app)

  HaeUrakanRahavarauksetOnnistui
  (process-event [{vastaus :vastaus} app]
    (assoc app :rahavaraukset vastaus))

  HaeUrakanRahavarauksetEpaonnistui
  (process-event [{vastaus :vastaus} app]
    (assoc app :rahavaraukset nil))

  KulujenSyotto
  (process-event
    [{:keys [auki?]} app]
    (-> app
      (assoc :lomake (alusta-lomake app))
      (assoc :syottomoodi auki?)))

  PaivitaKohdistustenYksikkohinnat
  (process-event [{erapaiva :erapaiva} app]
    (let [urakka-id (-> @tila/yleiset :urakka :id)
          hoitokausi (erapaivan-hoitokausi erapaiva)
          tehtavaryhma-idt (when hoitokausi
                             (into #{} (keep #(get-in % [:tehtavaryhma :id]))
                               (get-in app [:lomake :kohdistukset])))]
      (doseq [tehtavaryhma-id tehtavaryhma-idt]
        (tuck-apurit/post! :hae-tehtavaryhman-tehtavat-urakalle
          {:urakka-id urakka-id
           :tehtavaryhma-id tehtavaryhma-id
           :valittu-hoitokausi hoitokausi}
          {:onnistui ->PaivitaKohdistuksenYksikkohintaOnnistui
           :onnistui-parametrit [{:tehtavaryhma-id tehtavaryhma-id :hoitokausi hoitokausi}]
           :epaonnistui ->PaivitaKohdistuksenYksikkohintaEpaonnistui
           :epaonnistui-parametrit [{:tehtavaryhma-id tehtavaryhma-id :hoitokausi hoitokausi}]
           :paasta-virhe-lapi? true}))
      (if hoitokausi
        ;; Estää tallennuksen ja tehtävän vaihdon, kunnes uudet hinnat on haettu
        (reduce #(aseta-haku-menossa %1 %2 true) app tehtavaryhma-idt)
        ;; Eräpäivä ei kuulu mihinkään hoitokauteen: mikään haku ei enää päivitä lippuja, joten nollataan ne (tilanne 2)
        (aseta-haku-menossa app nil false))))

PaivitaKohdistuksenYksikkohintaOnnistui
(process-event [{tulos :tulos {:keys [tehtavaryhma-id hoitokausi]} :parametrit} app]
  ;; Ohitetaan vanhentunut vastaus, jos eräpäivä on ehtinyt vaihtua uudelleen
  (if (not= hoitokausi (erapaivan-hoitokausi (get-in app [:lomake :erapaiva])))
    app
    (update-in app [:lomake :kohdistukset]
      (fn [kohdistukset]
        (mapv (fn [kohdistus]
                (if (= tehtavaryhma-id (get-in kohdistus [:tehtavaryhma :id]))
                  (let [uusi-tehtava (some #(when (= (:id %) (get-in kohdistus [:tehtava :id])) %) tulos)
                        maara (:maara kohdistus)
                        yksikkohinta (:indeksikorjattu_yksikkohinta uusi-tehtava)]
                    (cond-> (assoc kohdistus
                              :tehtavaryhman-tehtavat tulos
                              :tehtava-haku-menossa false)
                      uusi-tehtava (assoc :tehtava uusi-tehtava
                                     :summa (when (and (number? maara) (number? yksikkohinta))
                                              (* maara yksikkohinta)))))
                  kohdistus))
          kohdistukset)))))

PaivitaKohdistuksenYksikkohintaEpaonnistui
(process-event [{{:keys [tehtavaryhma-id hoitokausi]} :parametrit} app]
  (viesti/nayta-toast! "Yksikköhintojen päivitys epäonnistui. Tarkista hinnat ennen tallennusta."
    :varoitus viesti/viestin-nayttoaika-pitka)
  ;; Vanhentuneen haun virhe ohitetaan, koska uudempi haku nollaa lipun itse
  (if (not= hoitokausi (erapaivan-hoitokausi (get-in app [:lomake :erapaiva])))
    app
    (aseta-haku-menossa app tehtavaryhma-id false))))

(defn kasittele-tehtavaryhmat
  "Lisättäessä tai muokatessa kuluja tehtäväryhmä alasvetovalikosta poistetaan muutamia tehtäväryhmiä, joita ei enää saa valita. (Näin MH-urakoilla)
   Jos niitä on saatu kululle jotain muuta kautta, niin ne kuitenkin näytetään.
   Näitä on:
   Hoitovuoden päättäminen / Tavoitepalkkio, yksilöllinen tunniste: '55c920e7-5656-4bb0-8437-1999add714a3'
   Hoitovuoden päättäminen / Urakoitsija maksaa tavoitehinnan ylityksestä, yksilöllinen tunniste: '19907c24-dd26-460f-9cb4-2ed974b891aa'
   Hoitovuoden päättäminen / Urakoitsija maksaa kattohinnan ylityksestä, yksilöllinen tunniste: 'be34116b-2264-43e0-8ac8-3762b27a9557'

   Anna tälle funktiolle tehtäväryhmälistaus, josta 'kielletyt' tehtäväryhmät poistetaan sekä potentiaalisesti jo valittu
   tehtavaryhma-id, joka näytetään, jos sellainen on kululle saatu lisättyä, esim automaattisen kulun lisäyksen kautta."
  [tehtavaryhmat tehtavaryhma-id]
  (let [kielletty-tr (some
                       (fn [rivi]
                         (when (and (= tehtavaryhma-id (:id rivi))
                                 (or
                                   (= "Hoitovuoden päättäminen / Tavoitepalkkio" (:tehtavaryhma rivi))
                                   (= "Hoitovuoden päättäminen / Urakoitsija maksaa tavoitehinnan ylityksestä" (:tehtavaryhma rivi))
                                   (= "Hoitovuoden päättäminen / Urakoitsija maksaa kattohinnan ylityksestä" (:tehtavaryhma rivi))))
                           rivi))
                       tehtavaryhmat)
        tehtavaryhmat (if kielletty-tr
                        tehtavaryhmat
                        (filter
                          (fn [rivi]
                            (when-not (or
                                        (= "Hoitovuoden päättäminen / Tavoitepalkkio" (:tehtavaryhma rivi))
                                        (= "Hoitovuoden päättäminen / Urakoitsija maksaa tavoitehinnan ylityksestä" (:tehtavaryhma rivi))
                                        (= "Hoitovuoden päättäminen / Urakoitsija maksaa kattohinnan ylityksestä" (:tehtavaryhma rivi))) rivi))
                          tehtavaryhmat))]
    tehtavaryhmat))

(defn koontilaskun-kk-formatter
  ([a] (koontilaskun-kk-formatter a nil))
  ([a urakan-tyyppi]
   (if (nil? a)
     "Ei valittu"
     (let [[kk hv] (str/split a #"/")
           vuosi-nro (re-find #"\d+" hv)]
       (str (pvm/kuukauden-nimi (pvm/kuukauden-numero kk) true) " - "
         (if (= :vesivayla-hoito urakan-tyyppi)
           (str vuosi-nro ". urakkavuosi")
           (get kulut/hoitovuodet-strs (keyword hv))))))))

(defn validoi-lomake [lomake]
  (let [lomake (with-meta lomake (tila/kulun-validointi-meta lomake))
        {validoi-fn :validoi} (meta lomake)
        validoitu-lomake (validoi-fn lomake)
        {validi? :validi?} (meta validoitu-lomake)]
    validi?))

(defn kuluva-hoitovuosi [paivamaara]
  (let [vuosi (pvm/vuosi paivamaara)
        kuukausi (pvm/kuukausi paivamaara)
        kuluva-hoitokausivuosi (if (< kuukausi 10)
                                 (dec vuosi)
                                 vuosi)]
    kuluva-hoitokausivuosi))
