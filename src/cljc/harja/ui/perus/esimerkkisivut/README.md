# Esimerkkisivut ja simulaattorin dataraja

Esimerkkisivut ovat valmiita, kelvollisia simulaattoripuita. Käyttäjä valitsee
ne simulaattorin esimerkkivalitsimesta. Kehittäjä tai agentti käyttää niitä
rakenteen mallina, mutta ei kopioi EDN:ää sellaisenaan tuotantokoodiksi.
Tuotantonäkymän Hiccup-muoto ja komponenttijärjestelmän yleiskuva ovat
[README:ssä](../README.md).

## Tiedosto

- Yksi tiedosto per esimerkki, nimi snake_case (`listaussivu.edn`). Esimerkit
  näytetään tiedostonimen mukaisessa järjestyksessä.
- Muoto: `{:id :listaussivu :nimi "Näytettävä nimi" :kuvaus "Mitä esimerkki näyttää" :puu [...]}`.
  Pilottisivuilla on lisäksi valinnainen `:pilottisivu`-metadata. `:puu` on sama
  deklaratiivinen rakenne kuin simulaattorin EDN-lähde.
- Tiedostot luetaan käännösaikaan makrolla (`lataa-esimerkkisivut`), jotta JVM-testit
  ja selainbundle käyttävät samaa dataa. EDN-muutos ei siksi laukaise Figwheel-reloadia:
  kosketa `esimerkkisivut.cljc`-tiedostoa tai käännä uudelleen.
- Lähtökohdaksi sopii lähin olemassa oleva esimerkki. Säilytä sen `:data-cy`-ankkureiden malli.

## Esimerkkisivu design-dokumenttina

Validoi esimerkkisivu sellaisenaan komennolla `lein design validoi --esimerkki <sivu.edn>`. Komento käärii esimerkin `:puu`-arvon design-dokumentiksi käyttäen katalogin formaattiversiota; esimerkin `:id`, `:nimi` ja `:kuvaus` eivät kuulu dokumenttikääreeseen. Tavallinen validointi ei lisää puuttuvaa formaattiversiota. Pelkkä renderer-tuki ei takaa design-tukea: selvitä mahdolliset koneelliset validointivirheet. Katalogin `:eiTyhja true` tarkoittaa, ettei merkkijono saa olla tyhjä tai pelkkää tyhjää. Perusgridin sopimuksessa `:kielletytArvot` luettelee kielletyt sarakenimet, ja `:rivit`-vektorin `:yksilollinenAvain` nimeää kentän, jonka annettujen arvojen tulee olla yksilöllisiä. Validaattori tarkistaa nämä rajaukset perusgridille.

## Simulaattorin dataraja

EDN sisältää vain komponentteja, dataa ja rekisteröityjä asetuksia. Se ei saa
sisältää funktioita, atomeja, symboleja, Hiccupia, vapaata CSS:ää tai
ikoniluokkia. Funktiot, tila ja ikonien ratkaisu kuuluvat rendererille.
Tuotantonäkymässä komponentti kutsutaan Hiccup-vektorilla, esimerkiksi
`[ui/kortti {:id "..."} ...]`; simulaattorin solmu
`{:komponentti :kortti :asetukset {...} :lapset [...]}` on tästä eri tietorakenne.

- Rendererin asetuskäsittely on whitelist: se välittää vain dokumentoidut,
  datana annettavat arvot. Vapaata `:luokka`-, `:class`-, `:style`- tai
  Hiccup-asetusta ei välitetä, ja alkuarvoa ei voi antaa `:arvo`-asetuksella.
- Kun komponentilla on `:simulaattori-asetukset`, käytä sitä EDN-muodossa;
  `:asetukset` kuvaa tuotanto-API:a.
- `:sallitut-vanhemmat` on kanoninen lapsisopimus. Simulaattori hylkää kaikki
  muut yhdistelmät.
- `:ikoni` annetaan `sanasto.cljc`:n `:ikoni`-sanaston arvona. Renderer ratkaisee tunnuksen olemassa olevaan ikonikomponenttiin.
- Taulukko- ja otsikko-arvo-komponentit saavat datan `:rivit`-asetuksella. Perusgridin design-sopimuksessa `:tunniste` on tarvittaessa `:id` ja datarivien numeeriset `:id`-arvot ovat yksilöllisiä. `:sivuta` kuuluu design-sopimukseen positiivisena kokonaislukuna väliltä 1–9000. Sarakenimenä ei voi käyttää gridin varattuja riviavaimia: `:rivityyppi`, `:colspan`, `:oikealle?`, `:yhteenveto`, `:yhteenveto-vayla`, `:korosta`, `:korosta-hennosti`, `:korosta-harmaa`, `:himmennetty`, `:valkoinen`, `:lihavoi`, `:rivin-luokka`, `:isanta-rivin-id`, `:poistettu` ja `:koskematon`. Tyypittömän sarakkeen arvo on merkkijono tai numero; tyyppiä vastaamattomat arvot ja Hiccup hylätään. `:solu` voi olla `:linkki` tai `:tila-indikaattori`.
- Perusgridin otsikkorivi annetaan muodossa `{:rivityyppi :otsikko :teksti "Otsikko"}`. Yhteenvetorivillä on `:rivityyppi :yhteenveto`, numeerinen tai keyword-tyyppinen `:id` ja sarakkeita vastaavat arvot. Kaikkien annettujen rivitunnisteiden on oltava yksilöllisiä; otsikkorivien tunnisteet muodostetaan esikatselussa.
- Sanastoarvot (`:savy`, `:vali`, `:leveys` jne.) ovat EDN:ssä vain `sanasto.cljc`:n `:arvot`-listan arvoja. Muu arvo ei ole kelvollinen esimerkki.
- `:ruudukko`-komponentin `:palstoja` voi olla numero 1–6 tai kartta `{:oletus 3 :kapea 2}`. Molemmat kartan arvot ovat pakollisia ja väliltä 1–6; karttaa käytettäessä `:jako` jätetään pois tai asetetaan arvoon `:tasainen`. Kartan `:kapea` vaikuttaa selainikkunan leveyden ollessa enintään 48 rem. Numeroarvolla kapeassa näkymässä säilyy yksi palsta. Katso [asettelut-esimerkki](asettelut.edn).

Esimerkki on kelvollinen vain, jos se:

- sisältää yksilöllisen `:id`-, `:nimi`- ja `:kuvaus`-tiedon
- käyttää komponentteja, joilla on simulaattorin renderer (`:renderoi`)
- noudattaa komponenttien vanhempisuhteita
- testaa olennaisen normaali- tai rajatilan.

`harja.ui.perus.esimerkkisivut-test` valvoo näitä. Sivusimulaattori käyttää myös design-dokumentin validaattoria: renderer ei yksin riitä, vaan jokaisen komponentin ja sen asetusten on oltava design-tuettuja. Julkinen validaattori hylkää tukemattoman komponentin virheellä eikä esikatselua renderöidä. Sivusimulaattori kutsuu validaattoria valinnalla `{:tukematon :varoitus}`: rekisterin komponentti ilman design-tukea tuottaa varoituksen `:ei-design-tukea` ja renderöityy, mutta legacy-komponentti (`legacy-paatos` `:legacy`) ei anna havaintoa, ja rekisterin ulkopuolinen tunnus on edelleen virhe. `harja.ui.perus.design-esimerkkisivut-test` tarkistaa esimerkit myös tästä näkökulmasta.

Komponentti, jolle design-tukea ei ole tarkoitus lisätä, merkitään rekisterissä legacyksi (`:legacy-paatos :legacy`, esimerkiksi `:suositus :vanha`). Se ei tuota varoitusta. Muu komponentti ilman design-tukea tuottaa varoituksen, ja tuen lisääminen poistaa sen. Asetus, jota design-sopimus ei tunne, on aina virhe, eikä esikatselua renderöidä.

Esimerkki [renderoijien_kattavuus](renderoijien_kattavuus.edn) sisältää tarkoituksella myös legacy-komponentteja. Se validoituu Sivusimulaattorissa ilman virheitä ja varoituksia, mutta tiukka `lein design validoi` hylkää legacy-komponentit.

Design-validointi tarkistaa rakenteen, mutta ei takaa tuotantokomponenttien toimivuutta tai lukujen oikeellisuutta. Esikatselu on tarkoitettu suunnitteluun esimerkkidatalla. Numerokentän näyttämä arvo voi poiketa syötetystä arvosta; sivutettu grid voi puolestaan virhetilanteessa kaatua datan muuttuessa. Esikatselu nollaa sivun, kun suodatettujen rivien määrä tai sivukoko muuttuu, mutta tämä ei korjaa tuotantogridiä. Simulaattori näyttää riskivaroituksen, kun dokumentti sisältää kyseisen komponentin tai sivutusasetuksen.

## Sivutilat

Simulaattorin yhteiset sivutilat ovat `:normaali`, `:lataus`, `:tyhja`, `:virhe`
ja `:ei-oikeutta`. Tilanvalinta ei muuta EDN-lähdettä: epänormaali tila korvaa
vain renderöidyn esikatselun sisällön. Lataus ja tyhjä käyttävät
`status`-roolia, virhe ja ei-oikeutta `alert`-roolia.

## Tuotantonäkymän replikointi

Vertaa esimerkkiä ja tuotantonäkymää samalla näytön leveydellä.
Tarkista kenttien rivitys ja välit myös kapealla näytöllä.
Katso [selainvalidointi](../../../../../../.github/skills/komponenttijarjestelma/references/validation.md).

## Tarkastelusivun omat kontrollit

Tarkastelusivun ja simulaattorin omat kontrollit käyttävät shared-komponenttia
aina, kun public API riittää. Jos raaka `[:button]`, `[:select]` tai
`[:textarea]` on välttämätön, perustelu kirjataan kommenttina käytön viereen,
ei erilliseen poikkeusluetteloon. Poikkeus vaatii testin käyttäjän toiminnasta.
Komponenttiesikatseluissa legacy-komponentteja käytetään tarkoituksella
näyttämään nykyistä tuotantokäyttöä; ne eivät ole poikkeus.
