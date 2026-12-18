(ns harja.views.urakka.pot2.paallystekerros
  "POT2-lomakkeen päällystekerros"
  (:require
   [reagent.core :refer [atom] :as r]
   [harja.domain.paallystysilmoitus :as pot]
   [harja.domain.pot2 :as pot2-domain]
   [harja.domain.tierekisteri :as tr]
   [harja.domain.yllapitokohde :as yllapitokohteet-domain]
   [harja.ui.grid.protokollat :as grid-protokollat]
   [harja.ui.grid :as grid]
   [harja.ui.ikonit :as ikonit]
   [harja.ui.napit :as napit]
   [harja.ui.yleiset :refer [ajax-loader] :as yleiset]
   [harja.tiedot.urakka.paallystys :as paallystys]
   [harja.views.urakka.pot2.paallyste-ja-alusta-yhteiset :as pot2-yhteiset]
   [harja.views.urakka.pot2.tieosuushaku :as tieosuushaku]
   [harja.tiedot.urakka.pot2.pot2-tiedot :as pot2-tiedot]
   [harja.tiedot.urakka.pot2.materiaalikirjasto :as mk-tiedot]
   [harja.tiedot.urakka.pot2.validoinnit :as pot2-validoinnit]
   [harja.validointi :as v]
   [harja.fmt :as fmt]
   [harja.domain.paikkaus :as paikkaus]))

(def maksimimaara-validoitaville-riveille 50)

(defn validoi-paallystekerros
  [rivi taulukko]
  (let [{:keys [perustiedot tr-osien-tiedot]} (:paallystysilmoitus-lomakedata @paallystys/tila)
        paakohde (select-keys perustiedot tr/paaluvali-avaimet)
        vuosi 2021 ;; riittää pot2:lle aina
        ;; Kohteiden päällekkyys keskenään validoidaan taulukko tasolla, jotta rivin päivittäminen oikeaksi korjaa
        ;; myös toisilla riveillä olevat validoinnit.
        validoitu (if (= (:tr-numero paakohde) (:tr-numero rivi))
                    (yllapitokohteet-domain/validoi-alikohde paakohde rivi [] (get tr-osien-tiedot (:tr-numero rivi)) vuosi)
                    (yllapitokohteet-domain/validoi-muukohde paakohde rivi [] (get tr-osien-tiedot (:tr-numero rivi)) vuosi))]
    (yllapitokohteet-domain/validoitu-kohde-tekstit (dissoc validoitu :alikohde-paallekkyys :muukohde-paallekkyys) false {:pot2? true})))


(defn kohde-toisten-kanssa-paallekkain-validointi
  [alikohde? _ rivi taulukko]
  (let [toiset-alikohteet (keep (fn [[indeksi kohdeosa]]
                                  (when (and (:tr-alkuosa kohdeosa) (:tr-alkuetaisyys kohdeosa)
                                          (:tr-loppuosa kohdeosa) (:tr-loppuetaisyys kohdeosa)
                                          (not= kohdeosa rivi))
                                    ;; Lisää muihin alikohteisiin taulukon riviin viittava indeksiluku, jotta siihen
                                    ;; voidaan viitata validoinnin virheviestissä.
                                    (assoc kohdeosa
                                      :rivi-indeksi indeksi)))
                            taulukko)
        paallekkyydet (filter #(yllapitokohteet-domain/tr-valit-paallekkain? rivi %)
                        toiset-alikohteet)]
    (yllapitokohteet-domain/validoitu-kohde-tekstit {:alikohde-paallekkyys
                                                     paallekkyydet}
      (not alikohde?) {:pot2? true})))

(defn paallystekerros-rc-prosentti [{:keys [toimenpide massamenekki] :as rivi} massat]
  (let [rem-tai-remo-toimenpide? (#{pot2-domain/+rem-toimenpide+ pot2-domain/+remo-toimenpide+} toimenpide)
        karhinta-toimenpide? (= pot2-domain/+kulutuskerros-toimenpide-karhinta+ toimenpide)
        massa (first (filter #(= (:materiaali rivi) (::pot2-domain/massa-id %)) massat))
        asfalttirouheen-osuus (pot2-tiedot/asfalttirouheen-osuus-massassa massa)
        rc-pros (pot2-tiedot/koko-toimenpiteen-rc-pros massamenekki massa)]
    (cond
      ;; rem-toimenpiteissä rc%, eli asfalttirouheen osuus on se massa, mitä EI tuoda uutena vaan mnurskataan olemassa olevasta asfaltista.
      ;; Oletus on, että vanhan asfaltin ja uuden sekoitus on aina 100kg/m2. Toimenpide rem+ ei käytä tätä laskukaavaa, vaan sille palautetaan
      ;; asfalttirouheen osuus massasta.
      rem-tai-remo-toimenpide?
      rc-pros

      ;; Karhinnassa on RC% aina 100
      karhinta-toimenpide?
      100

      :else
      asfalttirouheen-osuus)))

(defn paallystekerros
  "Alikohteiden päällystekerroksen rivien muokkaus"
  [e! {:keys [kirjoitusoikeus? perustiedot tr-osien-pituudet ohjauskahvat kulutuskerros-muokattu? tieosuushaku] :as app}
   {:keys [massat murskeet materiaalikoodistot validointi virheet-atom varoitukset-atom]} kohdeosat-atom]
  (let [hyppyjen-maara (get-in @kohdeosat-atom [1 :hyppyjen-maara])
        alkup-jarjestys (atom @kohdeosat-atom)
        hyppy-teksti (str (cond
                            (> hyppyjen-maara 1)
                            (str "Kulutuskerros ei ole yhtenäinen (" hyppyjen-maara " hyppyä)")
                            (= hyppyjen-maara 0)
                            "Kulutuskerros on yhtenäinen (ei hyppyjä)"
                            (nil? hyppyjen-maara)
                            ""
                            :else
                            (str "Kulutuskerros ei ole yhtenäinen (" hyppyjen-maara " hyppy)")))
        voi-muokata? (not= :lukittu (:tila perustiedot))
        custom-yla-panel
        (when (or tieosuushaku (some? hyppyjen-maara))
          [:div.pot2-kulutuskerros-paneeli
           [tieosuushaku/tieosuushaku e! {:tieosuushaku tieosuushaku} kohdeosat-atom
            (and kirjoitusoikeus? voi-muokata?)]
           (when-not kulutuskerros-muokattu?
             (if (> hyppyjen-maara 0)
               [:div.kulutus-hyppy-info.vahvistamaton
                [:div.kulutus-hyppy-ikoni-alert (ikonit/alert-svg)]
                [:div hyppy-teksti]]

               (when (some? hyppyjen-maara)
                 [:div.kulutus-hyppy-info
                  [:div.kulutus-hyppy-ikoni-ok (ikonit/harja-icon-status-completed)]
                  [:div hyppy-teksti]])))])
        ohjauskahva (:paallystekerros ohjauskahvat)
        kokpituus (reduce
                    (fn [acc data]
                      (when-let
                        [pituus (tr/laske-ilmoituksen-tien-pituus (into {}
                                                                   (map (juxt key (comp :pituus val)))
                                                                   (get tr-osien-pituudet (:tr-numero (second data))))
                                  (second data) (:tila perustiedot))]
                        (+ acc pituus)))
                    0
                    @kohdeosat-atom)
        rivien-maara (count @kohdeosat-atom)
        uniikki-id (fn [rivi]
                     (str
                       (:kohdeosa-id rivi) "-"
                       (:rahavaraus-id rivi) "-"
                       (:toimenpide rivi) "-"
                       (gensym)))]
    [:div
     [grid/muokkaus-grid
      {:otsikko "Kulutuskerros" :tunniste :kohdeosa-id :rivinumerot? true
        :data-cy "pot2-kulutuskerros"
       :luokat ["pot2-kulutuskerros-grid"]
       :voi-muokata? voi-muokata? :voi-lisata? false
       :piilota-toiminnot? true
       :voi-kumota? false
       :custom-yla-panel custom-yla-panel
       :custom-yla-panel-otsikon-alla? true
       :muutos (fn [g]
                 ;; Koska tätä kutsutaan myös sorttauksen yhteydessä, täytyy tarkistaa erillisellä funktiolla onko rivjeä muokattu
                 (let [uusi-jarjestys (grid-protokollat/hae-muokkaustila g)
                       riveja-muokattu? (fn [i data]
                                          ;; Onko käyttäjä muokannut lomaketta, käy läpi vanhan järjestyksen rivit, vertaa niitä uusiin riveihin
                                          ;; Kutsutaan kun sortataan rivejä, ei kutsuta enää sen jälkeen jos käyttäjä muokannut lomaketta
                                          (let [rivi (-> data (nth i nil) (nth 1 nil))
                                                fn-data? (fn [rivi data i]
                                                           (and
                                                             (some? rivi)
                                                             (> (count data) (dec i))))
                                                fn-etsi-vanha (fn [i data etsi fn-data?]
                                                                (let [rivi (-> data (nth i nil) (nth 1 nil))]
                                                                  (if (and rivi etsi
                                                                        (= (:kohdeosa-id rivi) (:kohdeosa-id etsi)))
                                                                    rivi
                                                                    (if (fn-data? rivi data i)
                                                                      (recur (inc i) data etsi fn-data?)
                                                                      nil))))
                                                vanha-rivi (fn-etsi-vanha 0 (vec uusi-jarjestys) rivi fn-data?)
                                                fn-vertaa-arvo (fn [vanha uusi avain]
                                                                 (and vanha uusi
                                                                   (= (avain vanha) (avain uusi))))]
                                            (when (fn-data? rivi data i)
                                              ;; Verrataan relevantteja tietoja mitä käyttäjä voi muokata 
                                              (if (and
                                                    (fn-vertaa-arvo vanha-rivi rivi :toimenpide)
                                                    (fn-vertaa-arvo vanha-rivi rivi :tr-kaista)
                                                    (fn-vertaa-arvo vanha-rivi rivi :tr-ajorata)
                                                    (fn-vertaa-arvo vanha-rivi rivi :tr-loppuosa)
                                                    (fn-vertaa-arvo vanha-rivi rivi :tr-alkuosa)
                                                    (fn-vertaa-arvo vanha-rivi rivi :tr-loppuetaisyys)
                                                    (fn-vertaa-arvo vanha-rivi rivi :materiaali)
                                                    (fn-vertaa-arvo vanha-rivi rivi :tr-alkuetaisyys)
                                                    (fn-vertaa-arvo vanha-rivi rivi :tr-numero))
                                                (recur (inc i) data)
                                                true))))]
                   (when-not kulutuskerros-muokattu?
                     (when (riveja-muokattu? 0 (vec @alkup-jarjestys))
                       (e! (pot2-tiedot/->KulutuskerrosMuokattu true)))))

                 (reset! alkup-jarjestys @kohdeosat-atom)
                 (e! (pot2-tiedot/->Pot2Muokattu)))
       ;; TODO: Digiroad-kaistojen haku disabloitu, kunnes Digiroad-rajapinnan käyttö ja kaista-aineiston hyödyntäminen
       ;;       on suunniteltu kuntoon validointia ajatellen
       ;;on-rivi-blur (fn [rivi]
       ;;                 (let [{:keys [tr-ajorata]} rivi]
       ;;                   (e! (paallystys/->HaeKaistat
       ;;                         (select-keys rivi tr/paaluvali-avaimet)
       ;;                         tr-ajorata)))
       #_#_:on-rivi-blur on-rivi-blur
       :paneelikomponentit [(fn []
                              [napit/nappi
                               "Hae tieosuus"
                               #(e! (pot2-tiedot/->AvaaTieosuushaku))
                               {:ikoni (ikonit/livicon-search)
                                :luokka "nappi-toissijainen"
                                :data-cy "pot2-avaa-tieosuushaku"}])
                            (fn []
                              [napit/nappi
                               "Lisää toimenpide"
                               #(e! (pot2-tiedot/->LisaaPaallysterivi kohdeosat-atom))
                               {:ikoni (ikonit/livicon-plus)
                                :luokka "nappi-toissijainen"}])]
       :ohjaus ohjauskahva :validoi-alussa? true
       :virheet virheet-atom
       :varoitukset varoitukset-atom
       :jarjesta-avaimen-mukaan identity
       :virheet-ylos? false
       ;; Varoitetaan validointivirheistä, mutta ei estetä tallentamista.
       ;; Backendin puolella suoritetaan validointi, kun lomake merkitetään tarkastettavaksi ja tallennetaan.
       ;; Validointia rajoitettu maksimimaara-validoitaville-riveille huonon suorituskyvyn vuoksi. 
       :rivi-varoitus (when (<= rivien-maara maksimimaara-validoitaville-riveille)
                        (:rivi validointi))
       :taulukko-varoitus (:taulukko validointi)
       :tyhja (if (nil? @kohdeosat-atom)
                [ajax-loader "Haetaan kohdeosia..."]
                [yleiset/vihje "Aloita painamalla Lisää toimenpide -painiketta."])}

      [{:otsikko "Toimen\u00ADpide"
        :elementin-id #(uniikki-id %)
        :nimi :toimenpide
        :tayta-alas? pot2-tiedot/tayta-alas?-fn
        :tyyppi :valinta
        :valinnat (or (:paallystekerros-toimenpiteet materiaalikoodistot) [])
        :valinta-arvo ::pot2-domain/koodi
        :valinta-nayta ::pot2-domain/lyhenne
        :validoi [[:ei-tyhja "Anna arvo"]]
        :leveys 2
        :sarake-sort {:fn (fn []
                            (reset! pot2-tiedot/valittu-paallystekerros-sort :toimenpide)
                            (pot2-tiedot/jarjesta-ja-indeksoi-atomin-rivit
                              kohdeosat-atom
                              (fn [rivi]
                                (pot2-tiedot/jarjesta-valitulla-sort-funktiolla @pot2-tiedot/valittu-paallystekerros-sort
                                  {:massat massat
                                   :murskeet murskeet
                                   :materiaalikoodistot materiaalikoodistot}
                                  rivi)))
                            (when ohjauskahva
                              (grid/validoi-grid ohjauskahva)))
                      :luokka (when (= @pot2-tiedot/valittu-paallystekerros-sort :toimenpide) "valittu-sort")}}

       {:otsikko "Tie"
        :elementin-id #(uniikki-id %)
        :tyyppi :positiivinen-numero
        :tasaa :oikea
        :kokonaisluku? true
        :leveys (:perusleveys pot2-yhteiset/gridin-leveydet)
        :nimi :tr-numero
        :validointi-otsikko-fn pot2-yhteiset/tieosoitevirheen-otsikko
        :validoi (:tr-numero validointi)
        :sarake-sort {:fn (fn []
                            (reset! pot2-tiedot/valittu-paallystekerros-sort :tieosoite)
                            (pot2-tiedot/jarjesta-ja-indeksoi-atomin-rivit
                              kohdeosat-atom
                              (fn [rivi]
                                (pot2-tiedot/jarjesta-valitulla-sort-funktiolla @pot2-tiedot/valittu-paallystekerros-sort
                                  {:massat massat
                                   :murskeet murskeet
                                   :materiaalikoodistot materiaalikoodistot}
                                  rivi)))
                            (when ohjauskahva
                              (grid/validoi-grid ohjauskahva)))
                      :luokka (when (= @pot2-tiedot/valittu-paallystekerros-sort :tieosoite) "valittu-sort")}}

       {:otsikko "Ajor."
        :elementin-id #(uniikki-id %)
        :nimi :tr-ajorata
        :validointi-otsikko-fn pot2-yhteiset/tieosoitevirheen-otsikko
        :tyyppi :valinta
        :leveys (:perusleveys pot2-yhteiset/gridin-leveydet)
        :alasveto-luokka "kavenna-jos-kapea"
        :valinnat pot/+ajoradat-numerona+
        :valinta-arvo :koodi
        :valinta-nayta (fn [rivi] (if rivi (:nimi rivi) "- Valitse Ajorata -"))
        :kokonaisluku? true
        :validoi [[:ei-tyhja "Anna arvo"]]}

       {:otsikko "Kaista"
        :elementin-id #(uniikki-id %)
        :nimi :tr-kaista
        :validointi-otsikko-fn pot2-yhteiset/tieosoitevirheen-otsikko
        :tyyppi :valinta
        :leveys (:perusleveys pot2-yhteiset/gridin-leveydet)
        :alasveto-luokka "kavenna-jos-kapea"
        :valinnat pot/+kaistat+
        :valinta-arvo :koodi
        :valinta-nayta (fn [rivi]
                         (if rivi
                           (:nimi rivi)
                           "- Valitse kaista -"))
        :sarake-sort {:fn (fn []
                            (reset! pot2-tiedot/valittu-paallystekerros-sort :kaista)
                            (pot2-tiedot/jarjesta-ja-indeksoi-atomin-rivit
                              kohdeosat-atom
                              (fn [rivi]
                                (pot2-tiedot/jarjesta-valitulla-sort-funktiolla @pot2-tiedot/valittu-paallystekerros-sort
                                  {:massat massat
                                   :murskeet murskeet
                                   :materiaalikoodistot materiaalikoodistot}
                                  rivi)))
                            (when ohjauskahva
                              (grid/validoi-grid ohjauskahva)))
                      :luokka (when (= @pot2-tiedot/valittu-paallystekerros-sort :kaista) "valittu-sort")}
        :kokonaisluku? true
        :validoi [[:ei-tyhja "Anna arvo"]]}

       {:otsikko "Aosa"
        :elementin-id #(uniikki-id %)
        :tyyppi :positiivinen-numero
        :tasaa :oikea
        :kokonaisluku? true
        :leveys (:perusleveys pot2-yhteiset/gridin-leveydet)
        :nimi :tr-alkuosa
        :validointi-otsikko-fn pot2-yhteiset/tieosoitevirheen-otsikko
        :validoi (:tr-alkuosa validointi)}

       {:otsikko "Aet"
        :elementin-id #(uniikki-id %)
        :tyyppi :positiivinen-numero
        :tasaa :oikea
        :kokonaisluku? true
        :leveys (:perusleveys pot2-yhteiset/gridin-leveydet)
        :nimi :tr-alkuetaisyys
        :validointi-otsikko-fn pot2-yhteiset/tieosoitevirheen-otsikko
        :validoi (:tr-alkuetaisyys validointi)
        :solun-luokka-fn #(when (and (not kulutuskerros-muokattu?) (:aet-hyppy? %)) "korostettu-sarake")}

       {:otsikko "Losa"
        :elementin-id #(uniikki-id %)
        :tyyppi :positiivinen-numero
        :tasaa :oikea
        :kokonaisluku? true
        :leveys (:perusleveys pot2-yhteiset/gridin-leveydet)
        :nimi :tr-loppuosa
        :validointi-otsikko-fn pot2-yhteiset/tieosoitevirheen-otsikko
        :validoi (:tr-loppuosa validointi)}

       {:otsikko "Let"
        :elementin-id #(uniikki-id %)
        :tyyppi :positiivinen-numero
        :tasaa :oikea
        :kokonaisluku? true
        :leveys (:perusleveys pot2-yhteiset/gridin-leveydet)
        :nimi :tr-loppuetaisyys
        :validointi-otsikko-fn pot2-yhteiset/tieosoitevirheen-otsikko
        :validoi (:tr-loppuetaisyys validointi)
        :solun-luokka-fn #(when (and (not kulutuskerros-muokattu?) (:let-hyppy? %)) "korostettu-sarake")}

       {:otsikko "Pituus"
        :elementin-id #(uniikki-id %)
        :nimi :pituus
        :leveys (:perusleveys pot2-yhteiset/gridin-leveydet)
        :tyyppi :positiivinen-numero
        :tasaa :oikea
        :muokattava? (constantly false)
        :hae (fn [rivi]
               (tr/laske-ilmoituksen-tien-pituus (into {}
                                                  (map (juxt key (comp :pituus val)))
                                                  (get tr-osien-pituudet (:tr-numero rivi)))
                 rivi (:tila perustiedot)))}

       {:otsikko "Pääl\u00ADlyste"
        :elementin-id #(uniikki-id %)
        :nimi :materiaali
        :leveys 4
        :tayta-alas? pot2-tiedot/tayta-alas?-fn
        :tyyppi :valinta
        :valinnat-fn (fn [rivi]
                       (let [karhinta-toimenpide? (= pot2-domain/+kulutuskerros-toimenpide-karhinta+ (:toimenpide rivi))
                             massa-valinnainen? karhinta-toimenpide?
                             massat (or massat [])]
                         (if massa-valinnainen?
                           (cons {::pot2-domain/massa-id nil :tyhja "ei päällystettä"}
                             massat)
                           massat)))
        :valinta-arvo ::pot2-domain/massa-id
        :linkki-fn (fn [arvo]
                     (e! (pot2-tiedot/->NaytaMateriaalilomake {::pot2-domain/massa-id arvo} true)))
        :linkki-icon (ikonit/livicon-external)
        :valinta-nayta (fn [rivi]
                         (if (empty? massat)
                           [:div.neutraali-tausta "Lisää massa"]
                           (if-let [tyhja (:tyhja rivi)]
                             [:span tyhja]
                             [:div.pot2-paallyste
                              [mk-tiedot/materiaalin-rikastettu-nimi {:tyypit (:massatyypit materiaalikoodistot)
                                                                      :materiaali (pot2-tiedot/rivi->massa-tai-murske rivi {:massat massat})
                                                                      :fmt :komponentti}]])))
        :validoi [[:ei-tyhja-jos-toinen-avain-ei-joukossa :toimenpide [pot2-domain/+kulutuskerros-toimenpide-karhinta+] "Anna arvo"]]}

       {:otsikko "Leveys (m)"
        :elementin-id #(uniikki-id %)
        :nimi :leveys
        :tyyppi :positiivinen-numero
        :tasaa :oikea
        :tayta-alas? pot2-tiedot/tayta-alas?-fn
        :desimaalien-maara 2
        :leveys (:perusleveys pot2-yhteiset/gridin-leveydet)
        :varoita [pot2-validoinnit/varoita-rem-massamenekista]
        :info-laatikko [yleiset/info-laatikko :vahva-ilmoitus
                        "Massamenekki saa olla maksimissaan 50 kg/m2"
                        [:<> [:div "Massamenekki lasketaan tien pituuden, leveyden ja kokonaismassan perusteella. Tien pituus lasketaan tieosoitteen perusteella."]
                         [:div "Muuta jotenkin yllä mainituista arvoista, jotta massamenekin summaksi tulee maksimissaan 50 kg/m2."]]
                        nil {:ikoni-fn #(ikonit/harja-icon-status-alert)
                             :reunan-voimakkuus :vahva}]
        :validoi [[:ei-tyhja "Anna arvo"]]
        :validoi-kentta-fn (fn [numero] (v/validoi-numero numero 0 20 2))}

       {:otsikko "Kok.m. (t)"
        :elementin-id #(uniikki-id %)
        :nimi :kokonaismassamaara
        :tyyppi :positiivinen-numero
        :tasaa :oikea
        :leveys (:perusleveys pot2-yhteiset/gridin-leveydet) :validoi [[:ei-tyhja "Anna arvo"]]
        :varoita [pot2-validoinnit/varoita-rem-massamenekista]
        :info-laatikko [yleiset/info-laatikko :vahva-ilmoitus
                        "Massamenekki saa olla maksimissaan 50 kg/m2"
                        [:<> [:div "Massamenekki lasketaan tien pituuden, leveyden ja kokonaismassan perusteella. Tien pituus lasketaan tieosoitteen perusteella."]
                         [:div "Muuta jotenkin yllä mainituista arvoista, jotta massamenekin summaksi tulee maksimissaan 50 kg/m2."]]
                        nil {:ikoni-fn #(ikonit/harja-icon-status-alert)
                             :reunan-voimakkuus :vahva}]
        :validoi-kentta-fn (fn [numero] (v/validoi-numero numero 0 1000000 1))}

       {:otsikko "Pinta-ala (m²)"
        :elementin-id #(uniikki-id %)
        :nimi :pinta_ala
        :tyyppi :positiivinen-numero
        :tasaa :oikea
        :muokattava? (constantly false)
        :fmt #(fmt/desimaaliluku-opt % 1)
        :hae (fn [rivi]
               (when-let [pituus (tr/laske-ilmoituksen-tien-pituus (into {}
                                                                    (map (juxt key (comp :pituus val)))
                                                                    (get tr-osien-pituudet (:tr-numero rivi)))
                                   rivi (:tila perustiedot))]
                 (when (:leveys rivi)
                   (* (:leveys rivi) pituus))))
        :leveys (:perusleveys pot2-yhteiset/gridin-leveydet)}


       {:otsikko "Massa\u00ADmenekki (kg/m\u00B2)"
        :elementin-id #(uniikki-id %)
        :nimi :massamenekki
        :tyyppi :positiivinen-numero
        :tasaa :oikea
        :fmt #(fmt/desimaaliluku-opt % 1) :muokattava? (constantly false)
        :hae (fn [rivi]
               (paikkaus/massamaara-ja-pinta-ala->massamenekki
                 (:kokonaismassamaara rivi)
                 (:pinta_ala rivi)))
        :tayta-alas? pot2-tiedot/tayta-alas?-fn
        :solun-luokka-fn (fn [rivi]
                           (when (pot2-validoinnit/varoita-rem-massamenekista
                                   (paikkaus/massamaara-ja-pinta-ala->massamenekki
                                     (:kokonaismassamaara rivi)
                                     (:pinta_ala rivi))
                                   rivi
                                   nil)
                             "massamenekki-varoitus"))
        :leveys (:perusleveys pot2-yhteiset/gridin-leveydet)}

       {:otsikko "RC%"
        :elementin-id #(uniikki-id %)
        :nimi :rc-prosentti
        :tyyppi :positiivinen-numero
        :kokonaisluku? true
        :tasaa :oikea
        :hae (fn [rivi]
               (paallystekerros-rc-prosentti rivi massat))
        :muokattava? (constantly false) :leveys (:perusleveys pot2-yhteiset/gridin-leveydet)}

       {:otsikko ""
        :elementin-id #(uniikki-id %)
        :nimi :kulutuspaallyste-toiminnot
        :tyyppi :reagent-komponentti
        :leveys (:toiminnot pot2-yhteiset/gridin-leveydet)
        :tasaa :keskita
        :komponentti-args [e! app kirjoitusoikeus? kohdeosat-atom :paallystekerros voi-muokata? ohjauskahva]
        :komponentti pot2-yhteiset/rivin-toiminnot-sarake}]
      kohdeosat-atom]
     [:div.kulutus-pituus-yhteensa (str "Pituus yhteensä: " kokpituus " m")]]))
