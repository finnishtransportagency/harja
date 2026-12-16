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
  `:puu` on sama deklaratiivinen rakenne kuin simulaattorin EDN-lähde.
- Tiedostot luetaan käännösaikaan makrolla (`lataa-esimerkkisivut`), jotta JVM-testit
  ja selainbundle käyttävät samaa dataa. EDN-muutos ei siksi laukaise Figwheel-reloadia:
  kosketa `esimerkkisivut.cljc`-tiedostoa tai käännä uudelleen.
- Lähtökohdaksi sopii lähin olemassa oleva esimerkki. Säilytä sen `:data-cy`-ankkureiden malli.

## Esimerkkisivu design-dokumenttina

Esimerkin `:puu` kääritään design-dokumentiksi muodossa `{:formaattiversio "1.0.0" :puu [...]}`. Esimerkin `:id`, `:nimi` ja `:kuvaus` eivät kuulu dokumenttikääreeseen. Pelkkä renderer-tuki ei takaa design-tukea: validoi dokumentti erikseen ja selvitä mahdolliset koneelliset virheet.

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
- Taulukko- ja otsikko-arvo-komponentit saavat datan `:rivit`-asetuksella.
- Sanastoarvot (`:savy`, `:vali`, `:leveys` jne.) ovat EDN:ssä vain `sanasto.cljc`:n `:arvot`-listan arvoja. Muu arvo ei ole kelvollinen esimerkki.

Esimerkki on kelvollinen vain, jos se:

- sisältää yksilöllisen `:id`-, `:nimi`- ja `:kuvaus`-tiedon
- käyttää komponentteja, joilla on simulaattorin renderer (`:renderoi`)
- noudattaa komponenttien vanhempisuhteita
- testaa olennaisen normaali- tai rajatilan.

`harja.ui.perus.esimerkkisivut-test` valvoo näitä. Sivusimulaattori käyttää myös design-dokumentin validaattoria: renderer ei yksin riitä, vaan jokaisen komponentin ja sen asetusten on oltava design-tuettuja. Tukematon komponentti tuottaa koneellisen virheen eikä esikatselua renderöidä. `harja.ui.perus.design-esimerkkisivut-test` tarkistaa esimerkit myös tästä näkökulmasta.

Nykyisistä 17 esimerkkisivusta jokainen sisältää vähintään yhden komponentin, jolla ei vielä ole design-tukea. Ne eivät siksi toistaiseksi renderöidy Sivusimulaattorissa. Esimerkkien toiminta palautuu, kun niiden tarvitsemat komponentit ja asetukset saavat design-tuen.

## Sivutilat

Simulaattorin yhteiset sivutilat ovat `:normaali`, `:lataus`, `:tyhja`, `:virhe`
ja `:ei-oikeutta`. Tilanvalinta ei muuta EDN-lähdettä: epänormaali tila korvaa
vain renderöidyn esikatselun sisällön. Lataus ja tyhjä käyttävät
`status`-roolia, virhe ja ei-oikeutta `alert`-roolia.

## Tuotantonäkymän replikointi

Kun esimerkki toistaa tuotantonäkymää, mittaa tuotanto ja pilotti samassa viewportissa. Vertaa vakaiden `data-cy`-ankkureiden
`getBoundingClientRect`-mittoja ja kontrollien näkyviä syöte-elementtejä; yksin
`scrollWidth === viewport` ei hyväksy leveyttä tai rivitystä. Samalla rivillä
olleiden kontrollien pystysuuntaisten keskipisteiden ero saa olla korkeintaan
4 px. Tarkempi mittausohje on skillin [selainvalidoinnissa](../../../../../../.github/skills/komponenttijarjestelma/references/validation.md).

## Tarkastelusivun omat kontrollit

Tarkastelusivun ja simulaattorin omat kontrollit käyttävät shared-komponenttia
aina, kun public API riittää. Jos raaka `[:button]`, `[:select]` tai
`[:textarea]` on välttämätön, perustelu kirjataan kommenttina käytön viereen,
ei erilliseen poikkeusluetteloon. Poikkeus vaatii testin käyttäjän toiminnasta.
Komponenttiesikatseluissa legacy-komponentteja käytetään tarkoituksella
näyttämään nykyistä tuotantokäyttöä; ne eivät ole poikkeus.
