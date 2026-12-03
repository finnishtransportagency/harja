;; DEPRECATED: Tämä tiedosto on deprecated. Älä enää käytä uusissa ominaisuuksissa.
;; Käytä sanktio_profiili- ja bonus_profiili-tauluja suoraan.

(ns harja.domain.laadunseuranta.sanktio
  (:require [clojure.string :as str]
            [harja.pvm :as pvm]
            [harja.domain.urakka :as urakka-domain]))

;; -> Ehtolauseilla hallitaan mitä subsettejä lajeista näytetään missäkin näkymässä mhu XXXX- #{:A :B :C ...}
;; Ehtolauseilla voidaan myös hallita miten mikäkin sanktiotyyppi asettuu tietyn lajin alle eri urakkatyyppeillä/vuosikerroilla
;; mikäli on tarve.
;; NOTE: Sanktiotyyppi-taulun tila 2022-09-21 (koodi, nimi):
;; 0,Ei tarvita sanktiotyyppiä
;; 1,Muu tuote
;; 2,Talvihoito
;; 3,Ylläpidon sakko
;; 4,Ylläpidon bonus
;; 5,Ylläpidon muistutus
;; 6,Vesiväylän sakko
;; 7,Suolasakko
;; 8,Määräpäivän ylitys
;; 9,Työn tekemättä jättäminen
;; 10,Hallinnolliset laiminlyönnit
;; 11,Muu sopimuksen vastainen toiminta
;; 12,Asiakirjamerkintöjen paikkansa pitämättömyys
;; 13,"Talvihoito, päätiet"
;; 14,"Talvihoito, muut tiet"
;; 15,Liikenneympäristön hoito
;; 16,Sorateiden hoito ja ylläpito
;; 17,Muut hoitourakan tehtäväkokonaisuudet
(defn sanktiolaji->sanktiotyyppi-koodi
  [sanktiolaji-kw urakan-alkupvm]

  (let [laji->koodi {:muistutus
                     (vec (concat
                            [;; Muu tuote, poistettu kaikilta urakoilta. Tietokannassa merkitty poistetuksi.
                             #_1
                             ;; Talvihoito, poistettu kaikilta urakoilta. Tietokannassa merkitty poistetuksi.
                             #_2
                             13 14]
                            ;; Figma: Sanktiolajien, -tyyppien ja toimenpiteiden valinnat (Poistetaan urakoista 2021)
                            ;; 15, "Liikenneympäristön hoito" ja 16, "Sorateiden hoito ja ylläpito" mukana urakoissa, joiden alkuvuosi on 2020 tai pienempi.
                            (when (< (pvm/vuosi urakan-alkupvm) 2021)
                              [15 16])

                            ;; Figma: Sanktiolajien, -tyyppien ja toimenpiteiden valinnat (Uusi, lisätään urakoille 2021)
                            ;; 17, "Muut hoitourakan tehtäväkokonaisuudet" mukana urakoissa, joiden alkuvuosi on 2021 tai suurempi
                            (when (>= (pvm/vuosi urakan-alkupvm) 2021)
                              [17])
                            ;; Muistutuksille lisätään vielä Hallinnolliset laiminlyönnit
                            [10]))
                     :A (vec (concat
                               [;; Muu tuote, poistettu kaikilta urakoilta. Tietokannassa merkitty poistetuksi.
                                #_1
                                ;; Talvihoito, poistettu kaikilta urakoilta. Tietokannassa merkitty poistetuksi.
                                #_2

                                13 14]
                               ;; Figma: Sanktiolajien, -tyyppien ja toimenpiteiden valinnat (Poistetaan urakoista 2021)
                               ;; 15, "Liikenneympäristön hoito" ja 16, "Sorateiden hoito ja ylläpito" mukana urakoissa, joiden alkuvuosi on 2020 tai pienempi.
                               (when (< (pvm/vuosi urakan-alkupvm) 2021)
                                 [15 16])

                               ;; Figma: Sanktiolajien, -tyyppien ja toimenpiteiden valinnat (Uusi, lisätään urakoille 2021)
                               ;; 17, "Muut hoitourakan tehtäväkokonaisuudet" mukana urakoissa, joiden alkuvuosi on 2020 tai suurempi
                               (when (>= (pvm/vuosi urakan-alkupvm) 2021)
                                 [17])))
                     :B (vec (concat
                               [;; Muu tuote, poistettu kaikilta urakoilta. Tietokannassa merkitty poistetuksi.
                                #_1
                                ;; Talvihoito, poistettu kaikilta urakoilta. Tietokannassa merkitty poistetuksi.
                                #_2

                                13 14]
                               ;; Figma: Sanktiolajien, -tyyppien ja toimenpiteiden valinnat (Poistetaan urakoista 2020)
                               ;; 15, "Liikenneympäristön hoito" ja 16, "Sorateiden hoito ja ylläpito" mukana urakoissa, joiden alkuvuosi on 2019 tai pienempi.
                               (when (< (pvm/vuosi urakan-alkupvm) 2021)
                                 [15 16])

                               ;; Figma: Sanktiolajien, -tyyppien ja toimenpiteiden valinnat (Uusi, lisätään urakoille 2020)
                               ;; 17, "Muut hoitourakan tehtäväkokonaisuudet" mukana urakoissa, joiden alkuvuosi on 2020 tai suurempi
                               (when (>= (pvm/vuosi urakan-alkupvm) 2021)
                                 [17])))

                     :C [8 9 10 11 12]

                     :pohjavesisuolan_ylitys [7]
                     :talvisuolan_ylitys [7]

                     :yllapidon_sakko [3]
                     :yllapidon_bonus [4]
                     :yllapidon_muistutus [5]

                     :vesivayla_sakko [6]
                     :kirjallinen_muistutus [24]
                     ;; Näitä ei ollut sanktiotyyppi-tietokantataulussa tuotannossa käytössä, joten disabloituna tässä
                     #_#_:vesivayla_bonus []
                     #_#_:vesivayla_muistutus []

                     :lupaussanktio [0]
                     :tenttikeskiarvo-sanktio [0]
                     :testikeskiarvo-sanktio [0]
                     :vaihtosanktio [0]
                     :arvonvahennyssanktio [0]}]
    (laji->koodi sanktiolaji-kw)))

(defn sanktiolaji->sanktiotyypit
  "Suodattaa kaikki-sanktiotyypit sekvenssistä lajin ja lajiin kuuluvien sanktiotyyppien koodien avulla
  koodia vastaavat mapit. 'Kaikki-sanktiotyypit' sisältää sanktiotyyppien kaikki tiedot mappeina.

  Laji -> tyyppi hierarkia on siis määritelty esim. näin: {:A [1 8 12]}, jossa numerot ovat sanktiotyyppien uniikkeja koodeja.
  Tietokannassa on sanktiotyyppien koodeilla löytyvät tiedot esim. {:nimi ... :id ... :toimenpidekoodi ... :koodi ...}

  Käyttöliittymän valikkoja varten tämä funktio huolehtii myös siitä, että funktio paluuarvona
  palautetaan sanktiotyypit vastaavassa järjestyksessä, kuin \"sanktiolaji->sanktiotyyppi-koodi\" mapissa on määritelty.

  Parametrit:
    laji (keyword) Sanktiolaji
    kaikki-sanktiotyypit (seq) Sekvenssi sanktiotyyppien dataa sisältäviä mappeja. Esim. [{:nimi ... :id ... :toimenpidekoodi ... :koodi ...}]"
  [laji-kw kaikki-sanktiotyypit urakan-alkupvm]
  (let [lajin-sanktiotyyppien-koodit (sanktiolaji->sanktiotyyppi-koodi laji-kw urakan-alkupvm)]
    (->>
      (filter
        #(some #{(:koodi %)}
           lajin-sanktiotyyppien-koodit)
        kaikki-sanktiotyypit)
      ;; Varmistetaan, että lopputulos on samassa järjestyksessä kuin alkuperäinen lajin-sanktiotyyppien-koodit
      (sort-by #(.indexOf (vec lajin-sanktiotyyppien-koodit) (:koodi %))))))

(defn mhu25-urakka?
  "Tosi, jos kyseessä on MHU25-urakka tai uudempi, eli teiden-hoito-tyyppinen urakka, jonka alkuvuosi on 2025 tai suurempi."
  [{:keys [tyyppi alkupvm]}]
  (and (= :teiden-hoito tyyppi)
    (some? alkupvm)
    (>= (pvm/vuosi alkupvm) 2025)))

(defn urakan-sanktiolajit
  "Palauttaa urakalle kuuluvat sanktiolajit urakka-tyypin mukaisesti.

   :arvonvahennyssanktio lisätään teiden-hoito-tyyppisen urakan lajeihin heti :C-sanktion jälkeen, mikäli:
   - MHU24-urakka -> aina siihen asti, että kuluvan hoitokauden alkuvuosi on 2026 (eli väliaikaisesti).

   Parametrit:
     urakka                              Urakan tiedot (mm. :tyyppi ja :alkupvm)
     kuluvan-hoitokauden-alkuvuosi       Kuluvan hoitokauden alkuvuosi (int)"
  [{:keys [tyyppi] :as urakka} kuluvan-hoitokauden-alkuvuosi]
  (let [;; Arvonvähennyssanktio näytetään tässä "vanhassa" listassa jos on mhu25+ urakka tai jos hoitovuosi on 2026 alkaen.
        nayta-arvonvahennyssanktio? (cond
                                      (mhu25-urakka? urakka) false ;; MHU25 (tai uudempi) - ei näytetä
                                      (>= kuluvan-hoitokauden-alkuvuosi 2026) false ;; Alkanut hoitovuosi 2026 - ei näytetä
                                      :else true)] ;; Kaikissa muissa tapauksissa näytetään
    (cond
      ;; MH- tai Alueurakka?
      (or (= :teiden-hoito tyyppi) (= :hoito tyyppi))
      (vec (concat
             [:muistutus :A :B :C]
             (when nayta-arvonvahennyssanktio?
               [:arvonvahennyssanktio])
             [:pohjavesisuolan_ylitys :talvisuolan_ylitys
              :tenttikeskiarvo-sanktio :testikeskiarvo-sanktio :vaihtosanktio]))

      ;; Yllapidon urakka?
      (urakka-domain/yllapitourakka? tyyppi)
      [:yllapidon_sakko :yllapidon_muistutus]

      :else [])))

(defn laatupoikkeaman-sanktiolajit
  [{:keys [tyyppi alkupvm] :as urakka}]
  (cond
    ;; Yllapidon urakka?
    (urakka-domain/yllapitourakka? tyyppi)
    [:yllapidon_sakko :yllapidon_muistutus]

    ;; MHU ja muut
    :else [:muistutus :A :B :C :arvonvahennyssanktio]))

(defn sanktio-konfiguraation-lajin-tiedot
  [sanktio-konfiguraatio laji]
  (some #(when (= laji (:laji %)) %) (:sanktio-lajit sanktio-konfiguraatio)))

(defn sanktio-konfiguraation-lajit
  [sanktio-konfiguraatio]
  (mapv :laji (:sanktio-lajit sanktio-konfiguraatio)))

(defn sanktio-konfiguraation-lajin-nimi
  [sanktio-konfiguraatio laji]
  (:nimi (sanktio-konfiguraation-lajin-tiedot sanktio-konfiguraatio laji)))

(defn sanktio-konfiguraation-sanktiotyypit
  [sanktio-konfiguraatio laji]
  (vec (:sanktiotyypit (sanktio-konfiguraation-lajin-tiedot sanktio-konfiguraatio laji))))




(def kasittelytavat [:tyomaakokous :valikatselmus :puhelin :kommentit :muu])
(def kasittelytavat-mhu25 [:valikatselmus])

(defn muu-kuin-muistutus? [sanktio]
  (and (not= :muistutus (:laji sanktio))
    (not= :yllapidon_muistutus (:laji sanktio))
    (not= :vesivayla_muistutus (:laji sanktio))))

(defn sakkoryhmasta-sakko? [sanktio]
  (and (not= :muistutus (:sakkoryhma sanktio))
    (not= :yllapidon_muistutus (:sakkoryhma sanktio))))

(defn paatos-on-sanktio? [sanktio]
  (= :sanktio (get-in sanktio [:paatos :paatos])))

(def +yllapidon-sanktiofraasit+
  (sort-by
    second
    ;; ao. lista perustuu ylläpidon sopimusasiakirjoihin vuodelta 2016.
    [[:valitavoitteen-viivastyminen "Välitavoitteen viivästyminen"]
     [:laatusuunnitelman-vastainen-toiminta "Laatusuunnitelman vastainen toiminta työmaalla"]
     [:toistuva-laatusuunnitelman-vastainen-toiminta "Toistuva laatusuunnitelman vastainen toiminta työmaalla"]
     [:laadunvalvontaan-liittyvien-mittausten-ym-toimien-laiminlyonnit "Laadunvalvontaan liittyvien mittausten ym. toimien laiminlyönnit"]
     [:ymparistoasioihin-liittyvat-laiminlyonnit "Ympäristöasioihin liittyvät laiminlyönnit"]
     [:tilaajan-pistokoe-alitus-jota-ei-urakoitsijan-laatupoikkeamaraportissa "Tilaajan pistokokeella havaittu laadunalitukset, jota ei urakoitsijan laatupoikkeamaraportissa"]
     [:ei-poikkeamaraporttia-heti-poikkeaman-havaitsemisen-jalkeen "Laatupoikkeamasta ei tehty poikkeamaraporttia  havaitsemisen jälkeen, laatupoikkeama jäi seuraavassa työvaiheessa piiloon"]
     [:tyoskentelyaikaan-tai-kohteiden-yhtajaksoiseen-valmistumiseen-liittyvat-puutteet-tai-laiminlyonnit "Työskentelyaikaan tai kohteiden yhtäjaksoiseen valmistumiseen liittyvät puutteet tai laiminlyönnit"]
     [:urakoitsija-ei-ole-toimittanut-tyovaihekohtaista-laatusuunnitelmaa-ennen-tyon-aloittamista "Urakoitsija ei toimittanut työvaihekohtaista laatusuunnitelmaa ennen työn aloittamista"]
     [:tuotevaatimusten-vastainen-toiminta-joka-vaikuttaa-lopputuotteen-toimivuuteen "Tuotevaatimusten vastainen toiminta, joka vaikuttaa lopputuotteen toimivuuteen"]
     [:urakoitsijan-laatujarjestelman-mukaisessa-asiakirjassa-todennettavasti-tosiasioita-vastaamattomia-tietoja "Urakoitsijan laatujärjestelmän mukaisessa asiakirjassa todennettavasti on kirjattu tosiasioita vastaamattomia tietoja"]
     [:liikenteenhoitoon-tyonaikaisista-liikennejarjestelyista-tiedottamiseen-tai-tyoturvallisuuteen-liittyvat-puutteet-tai-laiminlyonnit "Liikenteenhoitoon, työnaikaisista liikennejärjestelyistä tiedottamiseen tai työturvallisuuteen liittyvät puutteet tai laiminlyönnit"]
     [nil "Ei kuvausta"]]))

(defn sanktiofraasi-avaimella
  [fraasin-avain]
  (first (filter #(= (first %) (keyword fraasin-avain))
           +yllapidon-sanktiofraasit+)))

(defn yllapidon-sanktiofraasin-nimi
  [fraasin-avain]
  (second
    (sanktiofraasi-avaimella fraasin-avain)))

(defn sanktiolaji->teksti
  [laji]
  (case laji
    :A "A-ryhmä (tehtäväkohtainen sanktio)"
    :B "B-ryhmä (vakava laiminlyönti)"
    :C "C-ryhmä (määräpäivän ylitys, hallinnollinen laiminlyönti jne.)"
    :muistutus "Muistutus"
    :vaihtosanktio "Vastuuhenkilön vaihto"
    :testikeskiarvo-sanktio "Vastuuhenkilön testipistemäärän alentuminen"
    :tenttikeskiarvo-sanktio "Vastuuhenkilön tenttipistemäärän alentuminen"
    :arvonvahennyssanktio "Arvonvähennys"
    :pohjavesisuolan_ylitys "Pohjavesialueen suolankäytön ylitys"
    :talvisuolan_ylitys "Talvisuolan kokonaiskäytön ylitys"

    ;; MHU2026-uudet sanktiolajit - varmistetaan raporttien toimivuus
    :tyon_tekematta_jattaminen "Työn tekemättä jättäminen"
    :asiakirjamerkintojen_paikkansa_pitamattomyys "Asiakirjamerkintöjen paikkansa pitämättömyys"
    :muu_sopimuksen_vastainen_toiminta "Muu sopimuksen vastainen toiminta"
    :talvisuolan_kokonaiskayton_ylitys "Talvisuolan kokonaiskäytön ylitys"
    :laskutus_yli_laskutusrajan "Laskutus yli laskutusrajan"
    :laskutus_ilman_laskutuskelpoisuutta "Laskutus ilman laskutuskelpoisuutta"
    :vastuuhenkilon_tenttipistemaara_alentuminen "Vastuuhenkilön tenttipistemäärän alentuminen"
    :vastuuhenkilon_vaihto "Vastuuhenkilön vaihto"

    :kirjallinen_muistutus "Kirjallinen muistutus"
    :sopimuksen_vastainen_toiminta "Sopimuksen vastainen toiminta"
    :kilpailuttamisvelvoitteen_laiminlyonti "Kilpailuttamisvelvoitteen laiminlyönti"
    :ymparistoasioiden_laiminlyonnit "Ympäristöasioihin liittyvät laiminlyönnit"
    :pistokokeessa_havaittu_laadunalitus "Tilaajan pistokokeessa havaittu laadunalitus, jota urakoitsija ei ole osoittanut ennen koetta"
    :raportin_tosiasioita_vastaamattomat_tiedot "Raporteissa tosiasioita vastaamattomat tiedot"
    :koontiraportin_toimittamisen_viivastyminen "Koontiraportin (14 vrk:n aikana tehdyistä töistä) toimittamisen viivästyminen"
    :tyoturvallisuus_sanktio_6 "Työturvallisuuteen liittyvät vakavat puutteet, laiminlyönnit tai riskinotot (Sanktio 6)"
    :tyoturvallisuus_sanktio_7 "Työturvallisuuteen liittyvät muut puutteet, laiminlyönnit tai riskinotot (Sanktio 7)"
    :liikenteenhoitoon_liittyva_vakava_puute "Liikenteenhoitoon, liikennejärjestelyihin tai niistä tiedottamiseen liittyvä vakava puute tai laiminlyönti"
    :laatuaineistojen_puutteet "Laatuaineistojen puutteet: tilaaja joutuu tarkastamaan yli kaksi kertaa"
    :toimenpiteiden_kirjausten_puutteet "Toimenpiteiden ja komponenttien kirjauksissa on puutteita ja virheellisyyksiä, joista on tilaajan puolelta jouduttu huomauttamaan enemmän kuin kerran"
    :kauppamerenkulun_turvalaitteen_vasteajan_ylitys "Kauppamerenkulun turvalaitevian vasteajan ylitys"
    :muun_vaylan_turvalaitteen_vasteajan_ylitys "Muun väylän turvalaitevian vasteajan ylitys"
    :vuositarkastuksen_viivastyminen "Vuositarkastusten viivästyminen"
    :nouto_ylittaa_vasteajan "Irronneen viitan nouto ylittää vasteajan"
    :laskutuksen_virheellisyys "Laskutuksen virheellisyys, jonka takia laskua ei ole voitu hyväksyä"
    :vastuuhenkilon_vaihto_tai_patevyys "Vastuuhenkilöön vaihtamiseen tai koulutus- ja kokemustasoon liittyvä sanktio"

    :lupaussanktio "Lupaussanktio"
    :yllapidon_muistutus "Muistutus"
    :yllapidon_sakko "Sakko"
    :yllapidon_bonus "Bonus"
    :vesivayla_muistutus "Muistutus"
    :vesivayla_sakko "Sakko"
    :vesivayla_bonus "Bonus"

    :lupausbonus "Lupausbonus"
    :alihankintabonus "Bonus alihankintasopimusten maksuehdoista"
    :asiakastyytyvaisyysbonus "Bonus tienkäyttäjien hyvästä palvelusta ja urakoitsijan innovatiivisuudesta"
    :liikennevahinkojen_aiheuttajien_selvitysbonus "Bonus liikennevahinkojen aiheuttajien selvittämisestä"
    :biohajoavan_oljyn_kayttobonus "Bonus biohajoavan hydrauliöljyn käytöstä viittatöiden nostokalustossa"
    :korjausaikabonus "Bonus turvalaitevikojen korjausajasta"
    :muu-bonus "Muu bonus (vahingonkorvaus, liikennevahingot jne.)"
    nil))

(defn bonuslaji->teksti
  "Erilliskustannustyypin (ja 'yllapidon_bonus' sanktion) teksti avainsanaa vastaan"
  [avainsana]
  (case avainsana
    :asiakastyytyvaisyysbonus "Bonus tienkäyttäjien hyvästä palvelusta ja urakoitsijan innovatiivisuudesta"
    :liikennevahinkojen_aiheuttajien_selvitysbonus "Bonus liikennevahinkojen aiheuttajien selvittämisestä"
    :muu-bonus "Muu bonus (vahingonkorvaus, liikennevahingot jne.)"
    :alihankintabonus "Bonus alihankintasopimusten maksuehdoista"
    :alihankkijatyytyvaisyyskyselybonus "Bonus alihankkijatyytyväisyyden kyselytutkimuksen tuloksesta"
    :maaraaikaan_tehtavien_toiden_aiempi_toteutusbonus "Bonus määräaikaan tehtävien töiden aiemmasta toteutuksesta"
    :biohajoavan_oljyn_kayttobonus "Bonus biohajoavan hydrauliöljyn käytöstä viittatöiden nostokalustossa"
    :korjausaikabonus "Bonus turvalaitevikojen korjausajasta"
    :tavoitepalkkio "Tavoitepalkkio"
    :lupausbonus "Lupausbonus"
    ;; Hox: Ylläpitourakoilla on aina vain yksi "bonustyyppi" vaihtoehtona, joka on poikkeuksellisesti sanktio.
    ;; Eli, tämä tyyppi ei ole yksi erilliskustannustyypeistä, vaan yksi sanktiolajeista.
    :yllapidon_bonus "Ylläpidon bonus"
    nil))

(defn kasittelytapa->teksti
  [avain]
  (case avain
    :tyomaakokous "Työmaakokous"
    :valikatselmus "Välikatselmus"
    :puhelin "Puhelimitse"
    :kommentit "Harja-kommenttien perusteella"
    :muu "Muu tapa"
    :ei-tiedossa "Ei tiedossa"
    nil))

(defn luo-kustannustyypit [urakkatyyppi kayttaja toimenpideinstanssi]
  ;; Ei sallita urakoitsijan antaa itselleen bonuksia
  ;; Eikä sallita teiden-hoito tyyppisille urakoille kaikkia bonustyyppejä valita miten halutaan vaan hallinnollisille
  ;; toimenpiteille on omat bonukset, MHU Ylläpito toimenpideinstanssille on omansa ja muille toimenpideinstansseille on vain "muu" erilliskustannus
  (filter #(if (= "urakoitsija" (get-in kayttaja [:organisaatio :tyyppi]))
             (= :muu-bonus %)
             true)
    (cond
      (urakka-domain/alueurakka? urakkatyyppi)
      [:asiakastyytyvaisyysbonus :muu-bonus]
      ;; Hoidon johto
      (and (urakka-domain/mh-urakka? urakkatyyppi) (= "23150" (:t2_koodi toimenpideinstanssi)))
      [:asiakastyytyvaisyysbonus :alihankintabonus :muu-bonus] ;; :tavoitepalkkio :lupausbonus (25.11.2020 piilossa kunnes prosessi selvänä.)
      ;; MHU Ylläpito
      (and (urakka-domain/mh-urakka? urakkatyyppi) (= "20190" (:t2_koodi toimenpideinstanssi)))
      [:asiakastyytyvaisyysbonus :alihankintabonus :muu-bonus]
      (and (urakka-domain/mh-urakka? urakkatyyppi) (not= "23150" (:t2_koodi toimenpideinstanssi)))
      [:muu-bonus]

      ;; Hox: Ylläpitourakoilla on aina vain yksi "bonustyyppi" vaihtoehtona, joka on poikkeuksellisesti sanktiolaji.
      ;;      Tätä ei tallenneta erilliskustannus-tauluun, vaan sanktio-tauluun.
      (urakka-domain/yllapitourakka? urakkatyyppi)
      [:yllapidon_bonus]

      :else
      [:asiakastyytyvaisyysbonus :muu-bonus])))

(defn- bonus? [rivi]
  (boolean (:bonus? rivi)))

(defn- sanktio? [rivi]
  (not (:bonus? rivi)))

(defn- arvonvahennys? [rivi]
  (= :arvonvahennyssanktio (:laji rivi)))

(defn muistutus? [rivi]
  (or
    (= :vesivayla_muistutus (:laji rivi))
    (= :muistutus (:laji rivi))
    (= :kirjallinen_muistutus (:laji rivi))
    (= :yllapidon_muistutus (:laji rivi))))

(defn rivin-tyyppi [rivi]
  (cond
    (muistutus? rivi) :muistutukset
    (bonus? rivi) :bonukset
    (arvonvahennys? rivi) :arvonvahennykset
    (sanktio? rivi) :sanktiot))

(defn arvonvahennykset-vaikuttaa-tavoitehintaan?
  "MHU25 urakoille tai kun kuluva hoitovuosi on 2026 tai myöhempi -> true. Urakan tyyppi on avainsana."
  [valittu-urakka kuluva-hoitokausi]
  (let [kuluva-alkanut-hoitovuosi (pvm/vuosi (first kuluva-hoitokausi))]
    (boolean (or (mhu25-urakka? valittu-urakka)
               (>= kuluva-alkanut-hoitovuosi 2026)))))
