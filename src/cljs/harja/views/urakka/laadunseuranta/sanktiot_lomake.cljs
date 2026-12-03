(ns harja.views.urakka.laadunseuranta.sanktiot-lomake
  "Sanktiolomake"
  (:require
   [harja.domain.laadunseuranta.sanktio :as sanktio-domain]
   [harja.domain.laadunseuranta.sanktion-lomake :as sanktion-lomake-domain]
   [harja.domain.laadunseuranta.sanktion-laskenta :as sanktion-laskenta]
   [harja.domain.laadunseuranta.sanktiotyyppi :as sanktiotyyppi-domain]
   [harja.domain.oikeudet :as oikeudet]
   [harja.domain.yllapitokohde :as yllapitokohde-domain]
   [harja.fmt :as fmt]
   [harja.pvm :as pvm]
   [harja.tiedot.navigaatio :as nav]
   [harja.tiedot.urakka :as tiedot-urakka]
   [harja.tiedot.urakka.laadunseuranta :as laadunseuranta]
   [harja.tiedot.urakka.laadunseuranta.sanktiot :as tiedot]
   [harja.ui.ikonit :as ikonit]
   [harja.ui.liitteet :as liitteet]
   [harja.ui.lomake :as lomake]
   [harja.ui.napit :as napit]
   [harja.ui.varmista-kayttajalta :as varmista-kayttajalta]
   [harja.ui.yleiset :refer [ajax-loader] :as yleiset]
   [reagent.core :as r]))

(defn- toimenpide-valikon-nimi
  "Sanktion tyyppi vaikuttaa siihen näytetäänkö Kulun kohdistus alasvetovalikkoa ja siihen miten se nimetään, kun se näytetään.
  Muistutukselle ei näytetä Kulun kohdistus -valikkoa, jos muistutuksen tyyppinä on jotain Talvihoitoon liittyvää. Mutta
  jos muistutuksen tyyppinä on 'Muut hoitourakan tehtäväkokonaisuudet' tai 'Hallinnolliset laiminlyönnit',
  niin Kulun kohdistus valikko, joka on pohjimmiltaan toimenpideinstanssivalikko
  pitää näyttää. Muistukselle ei toki kulua tule, mutta se pitää kohdistaa johonkin toimenpiteeseen."
  [sanktion-tyyppi]
  (case sanktion-tyyppi
    "Muut hoitourakan tehtäväkokonaisuudet" "Toimenpide"
    "Hallinnolliset laiminlyönnit" "Toimenpide"
    "Kulun kohdistus"))


(defn- lukutilan-kenttakuvaus
  [kenttakuvaus]
  (assoc kenttakuvaus
    :tyyppi :string
    :muokattava? (constantly false)))

(defn- sanktion-laji-ja-tyyppikentat
  [{:keys [sanktio lomake lukutila? sanktiolajit tyyppi-valinnat
           urakan-alkuvuosi urakkatyyppi toimenpideinstanssit kulun-kohdistukset]}]
  [(when (sanktion-lomake-domain/nayta-sanktiolaji? sanktiolajit)
     {:otsikko "Sanktion laji" :tyyppi :valinta :pakollinen? true
      ::lomake/col-luokka "col-xs-12"
      :uusi-rivi? true :nimi :laji
      :hae (comp keyword :laji)
      :aseta (fn [rivi arvo]
               (sanktion-lomake-domain/vaihda-sanktiolajia
                 rivi
                 arvo
                 (tiedot/valitun-urakan-sanktiotyypit arvo)
                 toimenpideinstanssit
                 urakan-alkuvuosi
                 urakkatyyppi
                 kulun-kohdistukset))
      :valinnat (vec sanktiolajit)
      :valinta-nayta #(or (tiedot/valitun-urakan-sanktiolajin-nimi %) "- valitse laji -")
      :validoi [[:ei-tyhja "Valitse laji"]]})

   ;; Näytetään mahdollisesti Talvisuolan kokonaiskäytön ylitys sanktiosta tuleva ilmoitus
   (when (and (not lukutila?) (:nayta-talvisuola-ilmoitus? lomake))
     {:otsikko ""
      :nimi :talvisuolan-kokonaiskayton-ylitys
      ::lomake/col-luokka "col-xs-12"
      :tyyppi :komponentti
      :komponentti (fn [_rivi]
                     [yleiset/info-laatikko :neutraali
                      [:span "Talvisuolan kokonaiskäytön ylitys -sanktio käsitellään urakan päätteeksi vastaanottotarkastuksessa ja sen voi kirjata Harjaan vasta viimeisenä hoitovuonna."]])})

   (when (:nayta-tyyppi? lomake)
     (let [tyyppikentta {:otsikko "Tyyppi" :tyyppi :valinta
                         :pakollinen? true
                         :uusi-rivi? true
                         ::lomake/col-luokka "col-xs-12"
                         :nimi :tyyppi
                         :data-cy "sanktion-tyyppi"
                         :hae (fn [rivi]
                                (or (sanktion-lomake-domain/aktiivinen-sanktiotyyppi
                                      tyyppi-valinnat (get-in rivi [:tyyppi :id]))
                                  (:tyyppi rivi)))
                         :aseta (fn [sanktio tyyppi]
                                  (sanktion-lomake-domain/vaihda-sanktiotyyppia
                                    sanktio
                                    tyyppi
                                    urakan-alkuvuosi
                                    urakkatyyppi
                                    toimenpideinstanssit
                                    (sanktion-lomake-domain/mahdolliset-kulun-kohdistukset
                                      toimenpideinstanssit
                                      urakan-alkuvuosi
                                      urakkatyyppi
                                      (:nimi tyyppi))))
                         :valinta-arvo identity
                         :aseta-vaikka-sama? true
                         :valinnat tyyppi-valinnat
                         :valinta-nayta (fn [arvo]
                                          (if (or (nil? arvo) (nil? (:nimi arvo)))
                                            "Valitse sanktiotyyppi"
                                            (sanktiotyyppi-domain/sanktiotyypin-nimi
                                              (tiedot/valitun-urakan-sanktiolajin-nimi (:laji sanktio))
                                              arvo)))
                         :validoi [[:ei-tyhja "Valitse sanktiotyyppi"]]}
           lukutilan-tyyppikentta (assoc (lukutilan-kenttakuvaus tyyppikentta)
                                    :fmt (fn [tyyppi]
                                           (sanktiotyyppi-domain/sanktiotyypin-nimi
                                             (tiedot/valitun-urakan-sanktiolajin-nimi (:laji sanktio))
                                             tyyppi)))]
       (if lukutila? lukutilan-tyyppikentta tyyppikentta)))])

(defn- yllapitokohde-kentta
  [yllapitokohdeurakka? yllapitokohteet voi-muokata?]
  (when yllapitokohdeurakka?
    {:otsikko "Kohde" :tyyppi :valinta :nimi :yllapitokohde
     :pakollinen? false :muokattava? (constantly voi-muokata?)
     :uusi-rivi? true
     ::lomake/col-luokka "col-xs-12"
     :valinnat yllapitokohteet :jos-tyhja "Ei valittavia kohteita"
     :valinta-nayta (fn [arvo voi-muokata?]
                      (if (:id arvo)
                        (yllapitokohde-domain/yllapitokohde-tekstina
                          arvo
                          {:osoite {:tr-numero (:tr-numero arvo)
                                    :tr-alkuosa (:tr-alkuosa arvo)
                                    :tr-alkuetaisyys (:tr-alkuetaisyys arvo)
                                    :tr-loppuosa (:tr-loppuosa arvo)
                                    :tr-loppuetaisyys (:tr-loppuetaisyys arvo)}})
                        (if (and voi-muokata? (not arvo))
                          "- Valitse kohde -"
                          (if (and voi-muokata? (nil? (:id arvo)))
                            "Ei liity kohteeseen"
                            ""))))}))

(defn- tapahtumapaikka-kentta
  [{:keys [lomake voi-muokata?]}]
  (when (:nayta-tapahtumapaikka? lomake)
    {:otsikko "Tapahtumapaikka/kuvaus" :tyyppi :string :nimi :kohde
     :uusi-rivi? true
     :hae (comp :kohde :laatupoikkeama)
     ::lomake/col-luokka "col-xs-12"
     :aseta (fn [rivi arvo] (assoc-in rivi [:laatupoikkeama :kohde] arvo))
     :pakollinen? true
     :muokattava? (constantly voi-muokata?)
     :validoi [[:ei-tyhja "Anna sanktion tapahtumapaikka/kuvaus"]]}))

(defn- puute-tai-laiminlyonti-kentta
  [{:keys [lomake]}]
  (when (:nayta-puute-tai-laiminlyonti? lomake)
    {:otsikko "Puute tai laiminlyönti"
     :uusi-rivi? true
     :nimi :vakiofraasi
     :tyyppi :valinta
     :pitka-teksti? true
     ::lomake/col-luokka "col-xs-12"
     :valinta-arvo first
     :valinta-nayta second
     :valinnat sanktio-domain/+yllapidon-sanktiofraasit+}))

(defn- perustelu-kentta
  [{:keys [lomake voi-muokata?]}]
  (when (:nayta-perustelu? lomake)
    {:otsikko "Perustelu"
     :uusi-rivi? true
     :nimi :perustelu
     :pakollinen? true
     ::lomake/col-luokka "col-xs-12"
     :muokattava? (constantly voi-muokata?)
     :hae (comp :perustelu :paatos :laatupoikkeama)
     :aseta (fn [rivi arvo] (assoc-in rivi [:laatupoikkeama :paatos :perustelu] arvo))
     :tyyppi :text :koko [80 3]
     :validoi [[:ei-tyhja "Anna perustelu"]]}))

(defn- omailmoitus-kentta
  [{:keys [summa]}]
  (when (:omailmoitus-sallittu? summa)
    {:otsikko ""
     :nimi :omailmoitettu
     :tyyppi :checkbox
     :uusi-rivi? true
     :pieni-teksti? true
     ::lomake/col-luokka "col-xs-12"
     :hae :omailmoitettu
     :data-cy "sanktion-omailmoitus"
     :aseta sanktion-lomake-domain/aseta-omailmoitus
     :aseta-vaikka-sama? true
     :teksti "Kyseessä on urakoitsijan itse ilmoittama laadunalitus tai tehtävän laiminlyönti, joka alentaa sanktiota 50 %"}))

(defn- summan-maarityksen-kentat
  [{:keys [sanktio lomake summa lukutila? indeksi-kaytossa? urakan-indeksi tyyppi-valinnat alkuperainen-laji
           alkuperainen-sanktiotyyppi-id]}]
  (let [{:keys [laskettu-maaritys laskettu-summa vuosittainen-tavoitehinta
                laskettava-sanktionumero c-ryhman-maaritys
                kiintea-profiilisumma? kiintea-summamalli]} summa
        laskentaparametrit (:laskentaparametrit laskettu-maaritys)
        syotekentta-kaytossa? (some? (:syoteavain laskentaparametrit))
        valittu-tyyppi-id (get-in sanktio [:tyyppi :id])
        valittu-tyyppi (or (some #(when (= valittu-tyyppi-id (:id %)) %)
                             tyyppi-valinnat)
                         (when (= 1 (count tyyppi-valinnat))
                           (first tyyppi-valinnat)))
        kirjausrajoitus (:kirjausrajoitus valittu-tyyppi)
        kirjausten-maara (sanktion-lomake-domain/kirjausten-maara sanktio kirjausrajoitus)
        sanktiotyyppi-muuttui? (and (or (:nayta-tyyppi? lomake)
                                      (some? alkuperainen-sanktiotyyppi-id))
                                 (not= alkuperainen-sanktiotyyppi-id (:id valittu-tyyppi)))
        kirjausrajoitus-taynna? (and (or (nil? (:id sanktio))
                                       (not= alkuperainen-laji (:laji sanktio))
                                       sanktiotyyppi-muuttui?)
                                  (some? (:maksimi kirjausrajoitus))
                                  (>= (:kaytetty kirjausrajoitus)
                                    (:maksimi kirjausrajoitus)))
        otsikot (sanktion-laskenta/laskettavan-sanktion-otsikot laskentaparametrit)]
    (apply lomake/ryhma {:rivi? (not laskettu-maaritys)}
      (keep identity [(when syotekentta-kaytossa?
                        {:otsikko (if (= "viive_vuorokausina" (:syoteavain laskentaparametrit))
                                    "Myöhästyminen (vrk)"
                                    (:syotteen-otsikko otsikot))
                         :nimi :laskettava-syote
                         :tyyppi (if (= "€" (:yksikko laskentaparametrit))
                                   :euro
                                   :positiivinen-numero)
                         :max-desimaalit (:desimaalit laskentaparametrit)
                         :data-cy "sanktio-laskettava-syote"
                         ::lomake/col-luokka "col-xs-3"
                         :hae sanktion-laskenta/laskettava-syote
                         :aseta (fn [rivi arvo] (assoc rivi :laskettava-syote arvo))
                         :pakollinen? true :uusi-rivi? true
                         :validoi [(fn [arvo _rivi _taulukko]
                                     (sanktion-laskenta/syotteen-virhe laskentaparametrit arvo))]})
                      (when kirjausten-maara
                        {:otsikko "Sanktio määrätty"
                         :nimi :kirjausten_maara
                         :tyyppi :string
                         :muokattava? (constantly false)
                         :uusi-rivi? false
                         ::lomake/col-luokka "col-xs-4"
                         :hae (constantly (str kirjausten-maara ". kerta"))})
                      (when laskettu-maaritys
                        {:otsikko (:tuloksen-otsikko otsikot)
                         :nimi :laskettu-sanktion-maara
                         :tyyppi :euro
                         :kentan-arvon-luokka "fontti-14"
                         :muokattava? (constantly false)
                         :uusi-rivi? (if (or kirjausten-maara syotekentta-kaytossa?) false true)
                         ::lomake/col-luokka "col-xs-4"
                         :hae #(sanktion-laskenta/laskettu-tulos
                                 laskettu-maaritys
                                 (assoc %
                                   :laskettava-sanktionumero laskettava-sanktionumero
                                   :laskettu-summa laskettu-summa
                                   :vuosittainen-tavoitehinta vuosittainen-tavoitehinta))})
                      (when (and (:nayta-manuaalinen-summa? lomake)
                              (not laskettu-maaritys))
                        {:otsikko "Sanktion suuruus"
                         :nimi :summa :tyyppi :euro
                         :muokattava? (constantly (not kiintea-profiilisumma?))
                         :data-cy (when kiintea-profiilisumma? "sanktion-summa")
                         :vaadi-positiivinen-numero? true
                         ::lomake/col-luokka "col-xs-4"
                         :hae #(if kiintea-profiilisumma?
                                 (when-let [summa (:summa kiintea-summamalli)]
                                   (Math/abs summa))
                                 (when (:summa %)
                                   (Math/abs (:summa %))))
                         :vihje (when c-ryhman-maaritys
                                  (str "-" (fmt/euro-opt false (:summa-euroina c-ryhman-maaritys))
                                    " " (:ohjeteksti c-ryhman-maaritys)))
                         :vihje-ilman-ikonia? true
                         :vihje-rivittamaton? true
                         :pakollinen? true :uusi-rivi? true
                         :validoi [[:ei-tyhja "Anna summa"]
                                   [:rajattu-numero 0 999999999 "Anna arvo väliltä 0 - 999 999 999"]]})
                      (when (:nayta-indeksi? lomake)
                        {:otsikko (str "Indeksi") :nimi :indeksi
                         :tyyppi :valinta
                         ::lomake/col-luokka "col-xs-4"
                         :muokattava? (constantly (not lukutila?))
                         :hae (if indeksi-kaytossa? :indeksi (constantly nil))
                         :disabled? (not indeksi-kaytossa?)
                         :valinnat (if (and indeksi-kaytossa? (not (nil? urakan-indeksi)))
                                     [urakan-indeksi nil]
                                     [nil])
                         :valinta-nayta #(or % "Ei indeksiä")})]))))

(defn- kulun-kohdistus-kentta
  [{:keys [sanktio lomake aikakausi lukutila? kulun-kohdistukset
           hoidonjohtopalkkio-tr toimenpideinstanssit kohdistusratkaisu]}]
  ;; Kulunkohdistusvalikkoa ei näytetä muistutuksille, jos niiden tyyppinä on jotain Talvihoitoon liittyvää.
  (when (and (not (:vesivaylaurakka? lomake))
          (sanktion-lomake-domain/kulun-kohdistus-nakyvissa? sanktio))
    (let [kohdistusvirhe (when (:maaraystapa? aikakausi) (:virhe kohdistusratkaisu))
          kulun-kohdistus {:otsikko (toimenpide-valikon-nimi (get-in sanktio [:tyyppi :nimi])) ; "Kulun kohdistus"
                           :pakollinen? true
                           :disabled? (or (empty? toimenpideinstanssit)
                                        (and (:maaraystapa? aikakausi)
                                          (<= (count kulun-kohdistukset) 1)))
                           ::lomake/col-luokka "col-xs-12"
                           :nimi :toimenpideinstanssi
                           :tyyppi :valinta
                           :valinta-arvo :tpi_id
                           :valinta-nayta #(if % (:tpi_nimi %) " - valitse toimenpide -")
                           :valinnat kulun-kohdistukset
                           :validoi (when-not (:maaraystapa? aikakausi)
                                      [[:ei-tyhja "Valitse toimenpide, johon sanktio liittyy"]])
                           :virheteksti kohdistusvirhe}
          lukutilan-kulun-kohdistus (assoc (lukutilan-kenttakuvaus kulun-kohdistus)
                                      :hae (if (:maaraystapa? aikakausi)
                                             #(:tehtavaryhma_nimi hoidonjohtopalkkio-tr)
                                             #(some (fn [tpi]
                                                      (when (= (:tpi_id tpi) (:toimenpideinstanssi %))
                                                        (:tpi_nimi tpi)))
                                                toimenpideinstanssit)))]
      (if (and (not (:maaraystapa? aikakausi)) (not lukutila?))
        kulun-kohdistus
        lukutilan-kulun-kohdistus))))

(defn- laskutuskuukausi-muokkauskuvaus
  [{:keys [laskutuskuukausi-id laskutuskuukaudet lomake urakan-alkupvm lukitustiedot]}]
  {:otsikko "Laskutuskuukausi"
   :label-for-id laskutuskuukausi-id
   :nimi :perintapvm
   :pakollinen? true
   :tyyppi :komponentti
   ::lomake/col-luokka "col-xs-6"
   :huomauta [[:urakan-aikana-ja-hoitokaudella]]
   :validoi [(fn [paivamaara _rivi _taulukko]
               (sanktion-lomake-domain/lukitusvirhe urakan-alkupvm lukitustiedot paivamaara))]
   :komponentti (fn [{:keys [muokkaa-lomaketta data]}]
                  (let [perintapvm (get-in data [:perintapvm])]
                    [:<>
                     [yleiset/livi-pudotusvalikko
                      {:data-cy "koontilaskun-kk-dropdown"
                       :vayla-tyyli? true
                       :skrollattava? true
                       :elementin-id laskutuskuukausi-id
                       :pakollinen? true
                       :valinta (or
                                  ;; Näytetään valintana joko valittua laskutuskuukautta, tai
                                  (-> data :laskutuskuukausi-komp-tiedot)
                                  ;; jos käyttäjä ei tehnyt/muuttanut valintaa, käytetään tietokannasta haettua arvoa
                                  (when perintapvm
                                    (some #(when (and
                                                   (= (pvm/vuosi perintapvm)
                                                      (:vuosi %))
                                                   (= (pvm/kuukausi perintapvm)
                                                      (:kuukausi %))) %)
                                      laskutuskuukaudet)))
                       :valitse-fn #(muokkaa-lomaketta
                                      (assoc data
                                        ;; Tallennetaan tieto koko laskutuskuukauden valinnasta erikseen, jotta
                                        ;; sitä voi hyödyntää muualla lomakkeessa.
                                        :laskutuskuukausi-komp-tiedot %
                                        ;; Varsinainen perintapvm poimitaan valitun laskutuskuukauden pvm-kentästä.
                                        :perintapvm (:pvm %)))
                       :format-fn (fn [{:keys [teksti pvm]}]
                                    [:span {:style {:display "inline-flex"
                                                    :align-items "center"
                                                    :gap "0.5rem"}}
                                     teksti
                                     (when (sanktion-lomake-domain/hoitovuosi-lukittu? lukitustiedot pvm)
                                       [ikonit/locked-svg 14])])}
                      laskutuskuukaudet]
                     ;; Piilotetaan teksti ylläpitourakoilta, koska niillä ei ole laskutusyhteenvetoa
                     (when (:nayta-laskutuskuukausi-teksti? lomake)
                       [:div.small-caption.padding-vertical-4 "Näkyy laskutusyhteenvedolla"])]))})

(defn- laskutuskuukausi-lukutilakuvaus
  [muokkauskuvaus laskutuskuukaudet]
  (-> (lukutilan-kenttakuvaus muokkauskuvaus)
    (dissoc :label-for-id :huomauta :komponentti)
    (assoc :fmt (fn [pvm]
                  ;; Lukutilassa haetaan näytettävä laskutuskuukausi suoraan lomakkeen avaimesta
                  (when pvm
                    (some #(when (and
                                   (= (pvm/vuosi pvm) (pvm/vuosi (:pvm %)))
                                   (= (pvm/kuukausi pvm) (pvm/kuukausi (:pvm %)))) (:teksti %))
                      laskutuskuukaudet))))))

(defn- paivamaarat-ja-perinta-kentat
  [{:keys [lomake aikakausi voi-muokata? lukutila? laskutuskuukaudet urakan-alkuvuosi urakan-alkupvm lukitustiedot] :as konteksti}]
  (let [hoitovuodet (:hoitovuodet aikakausi)
        lukitus-validointi-fn (fn [paivamaara _rivi _taulukko]
                                (sanktion-lomake-domain/lukitusvirhe urakan-alkupvm lukitustiedot paivamaara))
        talvisuolan-validointi-fn (fn [arvo _sanktio]
                                    ((:talvisuolan-validointi lomake) arvo))]
    (lomake/ryhma {:rivi? true}
      (when (:nayta-havaittu? lomake)
        {:otsikko "Havaittu" :nimi :laatupoikkeamaaika
         :pakollinen? true
         ::lomake/col-luokka "col-xs-3"
         :hae (comp :aika :laatupoikkeama)
         :aseta (fn [rivi arvo] (assoc-in rivi [:laatupoikkeama :aika] arvo))
         :fmt pvm/pvm-opt :tyyppi :pvm
         :validoi [[:ei-tyhja "Valitse päivämäärä"]]})

    ;; MHU25 urakoilla ei ole käsittelyaikaa enää, vaan sen korvaa Määrätty pvm
      (if (not (:maaraystapa? aikakausi))
        {:otsikko "Käsitelty" :nimi :kasittelyaika
         :pakollinen? true
         :muokattava? (constantly voi-muokata?) ;; Laatupoikkeaman kautta käsittelyaika on aina sama, kuin laatupoikkeamalla.
         ::lomake/col-luokka "col-xs-3"
         :hae (comp :kasittelyaika :paatos :laatupoikkeama)
         :aseta (fn [rivi arvo]
                  (sanktion-lomake-domain/aseta-kasittely-tai-maarattypvm
                    rivi arvo :kasittelyaika))
         :fmt pvm/pvm-opt :tyyppi :pvm
         :validoi [[:ei-tyhja "Valitse päivämäärä"]
                   talvisuolan-validointi-fn
                   lukitus-validointi-fn]}

        {:otsikko "Määrätty" :nimi :maarattypvm
         :data-cy "sanktion-maarattypvm"
         :pakollinen? true
         ::lomake/col-luokka "col-xs-3"
         :aseta (fn [rivi arvo]
                  (sanktion-lomake-domain/aseta-kasittely-tai-maarattypvm
                    rivi arvo :maarattypvm))
         :fmt pvm/pvm-opt :tyyppi :pvm
         :validoi [[:ei-tyhja "Valitse päivämäärä"]
                   talvisuolan-validointi-fn
                   lukitus-validointi-fn]})

    ;; MHU25 urakoille ei näytetä laskutuskuukautta
      (if (= :laskutuskuukausi (:perinta-tapa aikakausi))
        (let [muokkauskuvaus (laskutuskuukausi-muokkauskuvaus konteksti)]
          (if (and voi-muokata? (not lukutila?))
            muokkauskuvaus
            (laskutuskuukausi-lukutilakuvaus muokkauskuvaus laskutuskuukaudet)))
      ;; MHU25 urakoille näytetään perintäpäivä hoitokautena
        {:otsikko "Kohdistuu hoitovuodelle"
         :nimi :perintapvm
         :pakollinen? true
         :tyyppi :valinta
         :valinnat hoitovuodet
         :hae #(sanktion-lomake-domain/perintapvm-hoitovuodeksi hoitovuodet (:perintapvm %))
         :aseta (fn [rivi hoitovuosi]
                  (assoc rivi :perintapvm
                    (when hoitovuosi
                      (pvm/hoitokauden-alkupvm hoitovuosi))))
         :valinta-nayta #(or (sanktion-lomake-domain/hoitovuosi-tekstina urakan-alkuvuosi %)
                           " - valitse hoitovuosi -")
         ::lomake/col-luokka "col-xs-6"}))))

(defn- kasittely-kentat
  [{:keys [aikakausi lukutila? voi-muokata? sanktio]}]
  [(when (:maaraystapa? aikakausi)
     (let [muokkauskuvaus {:otsikko "Määräystapa"
                           :radio-luokka "maaraystapa-ei-marginia"
                           :nimi :maaraystapa
                           :tyyppi :radio-group
                           :pakollinen? true
                           :uusi-rivi? true
                           :nayta-rivina? true
                           ::lomake/col-luokka "col-xs-12"
                           :vaihtoehdot [:tyomaakokous :valikatselmus]
                           :vaihtoehto-nayta {:tyomaakokous "Työmaakokous"
                                              :valikatselmus "Välikatselmus"}}
           lukutilan-kuvaus (assoc (lukutilan-kenttakuvaus muokkauskuvaus)
                              :fmt (fn [arvo]
                                     (case arvo
                                       :tyomaakokous "Työmaakokous"
                                       :valikatselmus "Välikatselmus"
                                       arvo)))]
       (if lukutila? lukutilan-kuvaus muokkauskuvaus)))

   {:otsikko "Käsittelytapa"
    :nimi :kasittelytapa
    :tyyppi :valinta
    :muokattava? (if (not (:maaraystapa? aikakausi)) (constantly voi-muokata?) (constantly false))
    :pakollinen? true
    ::lomake/col-luokka "col-xs-12"
    :valinnat (:kasittelytavat aikakausi)
    :valinta-nayta #(or (sanktio-domain/kasittelytapa->teksti %) "- valitse käsittelytapa -")}

   (when (= :muu (:kasittelytapa sanktio))
     {:otsikko "Muu käsittelytapa" :nimi :muukasittelytapa :pakollinen? true
      ::lomake/col-luokka "col-xs-12"
      :hae (comp :muukasittelytapa :paatos :laatupoikkeama)
      :aseta (fn [rivi arvo] (assoc-in rivi [:laatupoikkeama :paatos :muukasittelytapa] arvo))
      :tyyppi :string
      :validoi [[:ei-tyhja "Anna lyhyt kuvaus käsittelytavasta."]]})])

(defn- liitteet-muokkaustilassa-kentta
  [lukutila? urakka-id liitteet-id muokattu]
  (when (and (not lukutila?) (:suorasanktio @muokattu))
    {:otsikko "Liitteet" :nimi :liitteet :kaariva-luokka "sanktioliite"
     :tyyppi :komponentti
     :label-for-id liitteet-id
     ::lomake/col-luokka "col-xs-12"
     :komponentti (fn [_]
                    [liitteet/liitteet-ja-lisays urakka-id (get-in @muokattu [:laatupoikkeama :liitteet])
                     {:uusi-liite-atom (r/wrap (first (get-in @tiedot/valittu-sanktio [:laatupoikkeama :uudet-liitteet]))
                                         #(swap! tiedot/valittu-sanktio
                                            (fn [_] (assoc-in @muokattu [:laatupoikkeama :uudet-liitteet] [%]))))
                      :uusi-liite-teksti "Lisää liite"
                      :elementin-id liitteet-id
                      :nayta-koko? true
                      :salli-poistaa-lisatty-liite? true
                      :poista-lisatty-liite-fn #(swap! tiedot/valittu-sanktio
                                                  (fn [_] (assoc-in @muokattu [:laatupoikkeama :uudet-liitteet] nil)))
                      :salli-poistaa-tallennettu-liite? true
                      :poista-tallennettu-liite-fn
                      (fn [liite-id]
                        (liitteet/poista-liite-kannasta
                          {:urakka-id urakka-id
                           :domain :laatupoikkeama
                           :domain-id (get-in @tiedot/valittu-sanktio [:laatupoikkeama :id])
                           :liite-id liite-id
                           :poistettu-fn (fn []
                                           (let [liitteet (get-in @muokattu [:laatupoikkeama :liitteet])]
                                             (swap! tiedot/valittu-sanktio assoc-in [:laatupoikkeama :liitteet]
                                               (filter (fn [liite]
                                                         (not= (:id liite) liite-id))
                                                 liitteet))))}))}])}))

(defn- liitteet-lukutilassa-kentta
  [lukutila? suorasanktio? muokattu]
  (when lukutila?
    {:otsikko "Liitteet" :nimi :liitteet :kaariva-luokka "sanktioliite"
     :tyyppi :komponentti
     :uusi-rivi? true
     ::lomake/col-luokka "col-xs-12"
     :muokattava? (constantly false)
     :komponentti (fn [_]
                    (if (seq (get-in @muokattu [:laatupoikkeama :liitteet]))
                      (doall
                        (for [l (get-in @muokattu [:laatupoikkeama :liitteet])]
                          ^{:key l}
                          [liitteet/liitetiedosto l {:salli-poisto? false
                                                     :nayta-koko? true}]))
                      (str "Ei liitettä" (when (not suorasanktio?) " (käytä laatupoikkeaman liitteitä)"))))}))

(defn- kirjaaja-kentta
  [lukutila?]
  (when lukutila?
    {:otsikko "Kirjaaja" :nimi :tekijanimi
     :uusi-rivi? true
     :hae (comp :tekijanimi :laatupoikkeama)
     :aseta (fn [rivi arvo] (assoc-in rivi [:laatupoikkeama :tekijanimi] arvo))
     :tyyppi :string
     ::lomake/col-luokka "col-xs-12"
     :muokattava? (constantly false)}))

(defn- lue-nakymakonteksti
  "Lukee lomakkeen tarvitsemat atomit ja kokoaa niistä kenttäkuvausten yhteisen kontekstin.
  Atomien luku tehdään vain täällä; päätöslogiikka on domainin `kokoa-nakymakonteksti`ssa."
  [muokattu laskutuskuukausi-id lukutila-parametri voi-muokata? lukitustiedot]
  (let [urakka @nav/valittu-urakka]
    (sanktion-lomake-domain/kokoa-nakymakonteksti
      {:sanktio @muokattu
       :urakka urakka
       :hoitokauden-alkuvuosi (pvm/vuosi (first @tiedot-urakka/valittu-hoitokausi))
       :yllapitourakka? @tiedot-urakka/yllapitourakka?
       :yllapitokohdeurakka? @tiedot-urakka/yllapitokohdeurakka?
       :vesivaylaurakka? @tiedot-urakka/vesivaylaurakka?
       :sanktiolajit @tiedot/valitun-urakan-sanktiolajit
       :sanktiotyypit (tiedot/valitun-urakan-sanktiotyypit (:laji @muokattu))
       :toimenpideinstanssit @tiedot-urakka/urakan-toimenpideinstanssit
       ;; mhu -24 alkaviin urakoihin asti sanktio kohdistuu toimenpideinstanssiin,
       ;; mhu -25 alkaen tehtäväryhmään "G - Hoidonjohtopalkkio".
       :kulun-kohdistukset (tiedot/mahdolliset-kulun-kohdistukset
                             (:suorasanktio @muokattu) (pvm/vuosi (:alkupvm urakka)) (:tyyppi urakka) muokattu)
       :tehtavaryhmat @tiedot/valitun-urakan-tehtavaryhmat
       :laskutuskuukaudet (tiedot/pyorayta-laskutuskuukausi-valinnat)
       :laskutuskuukausi-id laskutuskuukausi-id
       :lukitustiedot lukitustiedot
       :indeksi-kaytossa? (tiedot-urakka/indeksi-kaytossa-sakoissa?)
       :lukutila? lukutila-parametri
       :voi-muokata? voi-muokata?})))

(defn- tallennustoiminto
  "Palauttaa tallennusfunktion ja sitä vastaavan napin komponentin."
  [{:keys [tallenna-fn muokattu summa urakka-id sivupaneeli-auki?-atom kohdistusratkaisu]}]
  (let [tallennettava-sanktio #(sanktion-lomake-domain/sanktion-tallennusmuoto
                                 @muokattu summa
                                 (lomake/ilman-lomaketietoja @muokattu)
                                 kohdistusratkaisu)]
    (if tallenna-fn
      ;; Laatupoikkeaman näkymässä sanktio tallennetaan paikallisesti atomiin, ei kantaan.
      {:tallenna! (fn []
                    (tallenna-fn (tallennettava-sanktio))
                    (reset! sivupaneeli-auki?-atom false)
                    (reset! tiedot/valittu-sanktio nil))
       :nappi napit/yleinen-ensisijainen}
      ;; Suorasanktio tallennetaan suoraan kantaan.
      {:tallenna! (fn []
                    (tiedot/tallenna-sanktio
                      (tallennettava-sanktio)
                      urakka-id
                      #(reset! sivupaneeli-auki?-atom false)))
       :nappi napit/palvelinkutsu-nappi})))

(defn sanktio-lomake
  [_sivupaneeli-auki?-atom _lukutila? _voi-muokata? & [_asetukset]]
  (let [laskutuskuukausi-id (str "laskutuskuukausi-dropdown-" (gensym))
        liitteet-id (str "liiteet-element-id-" (gensym))
        alkuperainen-laji (:laji @tiedot/valittu-sanktio)
        alkuperainen-sanktiotyyppi-id (get-in @tiedot/valittu-sanktio [:tyyppi :id])]
    (fn [sivupaneeli-auki?-atom lukutila-parametri voi-muokata? & [{:keys [tallenna-fn lukitustiedot]}]]
      (let [muokattu tiedot/valittu-sanktio
            urakka-id (:id @nav/valittu-urakka)
            suorasanktio? (:suorasanktio @muokattu)
            peruskonteksti (lue-nakymakonteksti muokattu laskutuskuukausi-id lukutila-parametri voi-muokata?
                              lukitustiedot)
            kohdistusratkaisu (when (and (:maaraystapa? (:aikakausi peruskonteksti))
                                      (sanktion-lomake-domain/kulun-kohdistus-nakyvissa? @muokattu))
                                (sanktion-lomake-domain/kohdistusratkaisu
                                  (:kulun-kohdistukset peruskonteksti)))
            konteksti (assoc peruskonteksti
                        :kohdistusratkaisu kohdistusratkaisu
                        :alkuperainen-laji alkuperainen-laji
                        :alkuperainen-sanktiotyyppi-id alkuperainen-sanktiotyyppi-id)
            {:keys [lukutila? sanktiolajit]} konteksti
            ;; Laatupoikkeaman kautta tehdyn (ei-suora)sanktion poisto vaatii erillisen "poisto"-oikeuden.
            ;; Suorasanktion poisto riittää kirjoitusoikeudella (voi-muokata?), joten sille tämä on aina tosi.
            saa-poistaa? (or suorasanktio?
                           (oikeudet/on-muu-oikeus? "poisto" oikeudet/urakat-laadunseuranta-sanktiot
                             urakka-id))
            muokataan-vanhaa? (or (some? (:id @muokattu)) (some? (:paikallinen-avain @muokattu)))
            sanktio-konfiguraation-tila @tiedot/valitun-urakan-sanktio-konfiguraation-tila
            {:keys [tallenna! nappi]} (tallennustoiminto {:tallenna-fn tallenna-fn
                                                          :muokattu muokattu
                                                          :summa (:summa konteksti)
                                                          :urakka-id urakka-id
                                                          :sivupaneeli-auki?-atom sivupaneeli-auki?-atom
                                                          :kohdistusratkaisu kohdistusratkaisu})]

        ;; Vaadi tarvittavat tiedot ennen rendausta
        (if (seq sanktiolajit)

          [:div
           [lomake/lomake
            {:otsikko "SANKTION TIEDOT"
             :otsikko-elementti :h4
             :ei-borderia? true
             :vayla-tyyli? true
             :luokka "padding-16 taustavari-taso3"
             :muokkaa! #(reset! tiedot/valittu-sanktio %)
             :validoi-alussa? false
             :voi-muokata? (and voi-muokata? (not lukutila?))
             :tarkkaile-ulkopuolisia-muutoksia? true
             :footer-fn (fn [sanktio]
                          [:span.nappiwrappi.flex-row
                           (when-not lukutila?
                             [nappi
                              (str "Tallenna" (when muokataan-vanhaa? " muutokset"))
                              tallenna!
                              (cond-> {:ikoni (ikonit/tallenna)
                                       :disabled (or (not voi-muokata?)
                                                   (some? (:virhe kohdistusratkaisu))
                                                   (not (lomake/voi-tallentaa? sanktio)))}
                                (not tallenna-fn)
                                (assoc :luokka "nappi-ensisijainen"))])
                           (when (and voi-muokata? saa-poistaa? (or (:id @muokattu) (:lukutila? @muokattu)) (not lukutila?))
                             [:button.nappi-kielteinen.oikealle
                              {:on-click
                               (fn [e]
                                 (.preventDefault e)
                                 (varmista-kayttajalta/varmista-kayttajalta
                                   {:otsikko "Sanktion poistaminen"
                                    :sisalto "Haluatko varmasti poistaa sanktion? Toimintoa ei voi perua."
                                    :modal-luokka "varmistus-modal"
                                    :hyvaksy "Poista"
                                    :toiminto-fn (fn []
                                                   (tiedot/poista-suorasanktio
                                                     (:id @muokattu)
                                                     urakka-id
                                                     #(reset! sivupaneeli-auki?-atom false)))}))}
                              (ikonit/livicon-trash) " Poista"])
                           [napit/peruuta (if lukutila?
                                            "Sulje"
                                            "Peruuta")
                            #(do
                               (reset! sivupaneeli-auki?-atom false)
                               (reset! tiedot/valittu-sanktio nil))]])}
            (into []
              (concat
                (sanktion-laji-ja-tyyppikentat konteksti)
                (mapcat #(if (vector? %) % [%])
                  [(yllapitokohde-kentta @tiedot-urakka/yllapitokohdeurakka?
                                       (conj @laadunseuranta/urakan-yllapitokohteet-lomakkeelle {:id nil})
                                       voi-muokata?)
                   (tapahtumapaikka-kentta konteksti)
                   (puute-tai-laiminlyonti-kentta konteksti)
                   (perustelu-kentta konteksti)
                   (omailmoitus-kentta konteksti)
                   (summan-maarityksen-kentat konteksti)
                   (kulun-kohdistus-kentta konteksti)
                   (paivamaarat-ja-perinta-kentat konteksti)
                   (kasittely-kentat konteksti)
                   (liitteet-muokkaustilassa-kentta lukutila? urakka-id liitteet-id muokattu)
                   (liitteet-lukutilassa-kentta lukutila? suorasanktio? muokattu)
                   (kirjaaja-kentta lukutila?)])))
            @muokattu]]
          (case sanktio-konfiguraation-tila
            :haku-kaynnissa [ajax-loader "Ladataan..."]
            :haku-epaonnistui [:div
                               [:p "Sanktioita ei voitu ladata juuri nyt."]
                               [:p "Yritä hetken kuluttua uudelleen. Jos ongelma jatkuu, ota yhteyttä Harja-tukeen."]]
            :ei-konfiguraatiota [:div
                                 [:p "Sanktioita ei ole määritelty tälle urakalle valitulla hoitokaudella."]
                                 [:p "Ota yhteyttä Harja-tukeen jotta asia saadaan korjattua."]]
            [ajax-loader "Ladataan..."]))))))
