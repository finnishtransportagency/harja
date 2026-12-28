(ns harja.domain.kayttoliittyma-inventaario
  (:require [harja.domain.kayttoliittyma-inventaario-komponentit :as komponentit]))


(def ^:private nakymat-sijainneittain
  [["paa" "Päävalikko"
    [["urakat" "Urakat" "Urakan valinta ja kartta"]
     ["raportit" "Raportit" "Raportin valinta, asetukset ja tulos"]
     ["tienpidon-luvat" "Tienpidon luvat"]
     ["urakoiden-tilanne-hoito" "Urakoiden tilanne" "Hoitourakoiden taulukko"]
     ["urakoiden-tilanne-paallystys" "Urakoiden tilanne" "Päällystysurakoiden taulukko"]
     ["info" "Info"]]]
   ["muut" "Suora osoite"
    [["about" "Tietoja Harjasta" "#about"]
     ["tr" "Tierekisteri" "#tr"]]]
   ["tilannekuva" "Tilannekuva"
    [["nykytilanne" "Nykytilanne"]
     ["historiakuva" "Historiakuva"]
     ["tienakyma" "Tienäkymä" "Tilaajan näkymä"]]]
   ["ilmoitukset" "Ilmoitukset"
    [["tieliikenne" "Tieliikenne"]
     ["tietyo" "Tietyö"]]]
   ["hallinta-urakat" "Hallinta / Urakkatiedot"
    [["indeksit" "Indeksit"]
     ["tehtavat" "Tehtävät"]
     ["valtakunnalliset-valitavoitteet" "Välitavoitteet"]
     ["lyhytnimet" "Urakkanimet"]
     ["lampotilat" "Lämpötilat"]
     ["tehtavatjatehtavaryhmat" "MHU Tehtäväryhmät ja tehtävät"]
     ["vesivayla-tehtavaryhmatjatehtavat" "VHU tehtäväryhmät ja tehtävät"]
     ["mhu-tarjoushinnat" "MHU tarjoushinnat"]
     ["lupaukset" "Lupaukset"]
     ["paallystysilmoitukset" "Päällystysilmoitukset"]
     ["rahavaraukset" "Rahavaraukset"]
     ["rahavarausten-tehtavat" "Rahavarausten tehtävät"]
     ["toimenkuvat" "Toimenkuvat"]
     ["urakkahenkilot" "Urakoiden henkilöt"]
     ["urakkaparametrit" "Urakan parametrit"]
     ["sanktio-profiilit" "Sanktio- ja bonusprofiilit"]]]
   ["vesivayla-hallinta" "Hallinta / Urakkatiedot / Vesiväyläurakat"
    [["vesivaylasopimuksien-luonti" "Sopimuksien luonti"]
     ["vesivaylaurakoitsijoiden-luonti" "Urakoitsijoiden luonti"]
     ["vesivaylaurakoiden-luonti" "Urakoiden luonti"]
     ["kanavaurakoiden-kohteiden-luonti" "Kohteiden luonti"]
     ["vesivaylasopimuksien-liikenne-ketjutus" "Liikennetapahtumien ketjutus"]]]
   ["hallinta-seuranta" "Hallinta / Seuranta"
    [["raporttitiedot" "Raporttitiedot"]]]
   ["integraatiotilanne" "Hallinta / Seuranta / Integraatiotilanne"
    [["integraatioloki" "Integraatioloki"]
     ["jms-jonot" "JMS-jonot"]]]
   ["hallinta-jarjestelma" "Hallinta / Järjestelmän hallinta"
    [["api-jarjestelmatunnukset" "API-järjestelmätunnukset"]
     ["jarjestelma-asetukset" "Järjestelmäasetukset"]
     ["koulutusvideot" "Koulutusvideot"]
     ["palauteluokitukset" "Palauteluokitukset"]]]
   ["hallinta-tyokalut" "Hallinta / Työkalut"
    [["yhteydenpito" "Yhteydenpito"]
     ["hairioilmoitukset" "Häiriöilmoitukset"]
     ["toteumatyokalu" "Toteumatyökalu"]
     ["ilmoitustyokalu" "Ilmoitustyökalu"]
     ["tyomaapaivakirjatyokalu" "Työmaapäiväkirjatyökalu"]
     ["talvihoitoreittityokalu" "Talvihoitoreittityökalu"]
     ["tieosoitteet" "Tieosoitteet"]
     ["ajastukset" "Ajastukset" "Näkyy tuotannossa"]
     ["ajojen-kasinkaynnistys" "Testiympäristön ajot" "Vain lokaali kehitysympäristö"]
     ["raportittityokalut" "Raporttityökalut"]
     ["sanktiotyokalu" "Sanktiotyökalu"]
     ["viestitestaus" "Viestitestaus"]
     ["kayttoliittymainventaario" "UI-inventaario" "Järjestelmävastaava"]]]
   ["urakat" "Urakka"
    [["yleiset" "Yleiset"]
     ["mhu-muutokset" "Muutokset" "Teiden hoito, 2025 alkaen"]
     ["mhu-muutokset-vanha" "Muutokset" "Teiden hoito, 2021–2024, kehitysympäristö"]
     ["tyomaapaivakirja" "Työmaapäiväkirja" "Hoito ja teiden hoito"]
     ["liikenne" "Liikenne" "Kanavaurakat"]
     ["vv-materiaalit" "Materiaalit" "Vesiväyläurakat"]
     ["aikataulu" "Aikataulu" "Päällystys ja tiemerkintä"]
     ["kustannusten-yhteenveto" "Kustannusten yhteenveto" "Tiemerkintä"]
     ["turvallisuuspoikkeamat" "Turvallisuus"]
     ["laskutus-vesivaylat" "Laskutus" "Vesiväyläurakat"]
     ["valikatselmus" "Välikatselmus" "Teiden hoito"]]]
   ["suunnittelu" "Urakka / Suunnittelu"
    [["tarjous" "Tarjouksen tiedot" "Teiden hoito ja kehitysympäristössä vesiväylähoito (2023 alkaen)"]
     ["uusi-kustannussuunnitelma" "Hoitovuoden alun tavoitehinta" "Teiden hoito, 2025 alkaen tai aiemmin tietyillä sopimusehdoilla"]
     ["kustannussuunnitelma" "Kustannussuunnitelma" "Teiden hoito, ennen vuotta 2025"]
     ["tehtavat" "Tehtävät ja määrät" "Teiden hoito, ennen vuotta 2025"]
     ["tehtavat-maarat" "Tehtävä- ja määräluettelo" "Teiden hoito, 2025 alkaen"]
     ["kokonaishintaiset" "Kokonaishintaiset työt"]
     ["yksikkohintaiset" "Yksikköhintaiset työt"]
     ["muut" "Muutos- ja lisätyöt"]
     ["suola" "Suolarajoitukset" "Hoito ja teiden hoito"]
     ["materiaalit" "Materiaalit"]
     ["kiintiot" "Kiintiöt" "Vesiväylähoito"]
     ["kalustoresurssit" "Kalustoresurssit" "Teiden hoito, 2026 alkaen"]]]
   ["laskutus" "Urakka / Kulut tai Laskutus"
    [["kohdistetut-kulut" "Kulujen kohdistus" "Teiden hoito ja kehitysympäristössä vesiväylähoito"]
     ["laskutusyhteenveto" "Laskutusyhteenveto"]
     ["maksuerat" "Maksuerät"]
     ["kustannusten-seuranta" "Kustannusten seuranta" "Teiden hoito"]]]
   ["toteumat" "Urakka / Toteumat"
    [["kokonaishintaiset-tyot" "Kokonaishintaiset työt"]
     ["yksikkohintaiset-tyot" "Yksikköhintaiset työt"]
     ["maarien-toteumat" "Tehtävät" "Teiden hoito"]
     ["muut-tyot" "Muutos- ja lisätyöt"]
     ["talvisuola" "Talvisuola" "Hoito ja teiden hoito"]
     ["pohjavesialueiden-suola" "Rajoitusalueiden suola" "Hoito ja teiden hoito"]
     ["muut-materiaalit" "Muut materiaalit"]
     ["erilliskustannukset" "Erilliskustannukset" "Teiden hoidossa vain ennen vuotta 2019 alkaneet HJ-urakat"]
     ["varusteet-ulkoiset" "Varusteet" "Hoito ja teiden hoito"]
     ["varusteet" "Vanhat varustekirjaukset (Tierekisteri)" "Hoito ja teiden hoito"]]]
   ["toimenpiteet" "Urakka / Toimenpiteet"
    [["kokonaishintaiset-toimenpiteet" "Kokonaishintaiset" "Vesiväylähoito"]
     ["yksikkohintaiset-toimenpiteet" "Yksikköhintaiset" "Vesiväylähoito"]
     ["kanavien-kokonaishintaiset" "Kokonaishintaiset" "Kanavaurakat"]
     ["kanavien-lisatyot" "Muutos- ja lisätyöt" "Vesiväyläurakat, kanavien ulkopuolella"]
     ["erilliskustannukset" "Erilliskustannukset" "Vesiväyläurakat, kanavien ulkopuolella"]]]
   ["kohdeluettelo-paallystys" "Urakka / Päällystykset"
    [["paallystyskohteet" "Päällystyskohteet"]
     ["paallystysilmoitukset" "Päällystysilmoitukset"]
     ["maksuerat" "Maksuerät"]]]
   ["kohdeluettelo-paikkaukset" "Urakka / Paikkaukset"
    [["paikkauskohteet" "Paikkauskohteet" "Päällystys"]
     ["toteumat" "Kohteiden toteumat" "Päällystys tai hoitourakan tilaaja"]
     ["paikkausten-paallystysilmoitukset" "Päällystysilmoitukset" "Päällystys"]
     ["paikkaukset-mpu" "Kohteettomat paikkaukset" "Päällystys, MPU tai kokonaisurakka"]
     ["kustannukset" "Kustannusten yhteenveto" "Päällystys, MPU tai kokonaisurakka"]
     ["paallystysurakoiden-paikkauskohteet-hoito" "Päällystysurakoiden paikkaukset" "Hoito ja teiden hoito, aluekohtainen näkymä"]
     ["paallystysurakoiden-paikkauskohteet-tiemerkinta" "Päällystysurakoiden paikkaukset" "Tiemerkintä"]]]
   ["laadunseuranta" "Urakka / Laadunseuranta"
    [["tarkastukset" "Tarkastukset"]
     ["laatupoikkeamat" "Laatupoikkeamat"]
     ["sanktiot" "Sanktiot ja bonukset / Sakot ja bonukset"]
     ["siltatarkastukset" "Siltatarkastukset"]
     ["hairiotilanteet" "Häiriötilanteet"]
     ["talvihoitoreititys" "Talvihoitoreititys"]]]
   ["kustannusten-kirjaus" "Urakka / Kustannusten kirjaus"
    [["tiemerkintojen-korjaus" "Tiemerkintöjen korjaus"]
     ["uusien-pallysteiden-merkinnat" "Uusien päällysteiden merkinnät"]
     ["sakot-ja-bonukset" "Sakot ja bonukset"]
     ["muut-kustannukset" "Muut kustannukset"]]]
   ["valitavoitteet" "Urakka / Lupaukset ja tavoitteet tai Välitavoitteet"
    [["lupaukset" "Lupaukset"]
     ["valitavoitteet-nakyma" "Välitavoitteet"]]]])


(def kohteet
  (into
    (vec
      (for [[osio sijainti nakymat] nakymat-sijainneittain
            [id nimi tarkenne] nakymat]
        {:id (str "nakyma/" osio "/" id)
         :nimi nimi
         :sijainti (str sijainti (when tarkenne (str " · " tarkenne)))
         :ryhma :nakymat}))
    komponentit/kohteet))
