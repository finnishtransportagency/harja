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

## EDN ja JSON

Simulaattorin esimerkit ovat EDN-muodossa. JSONiin saa viedä vain katalogin
`designTuki`-merkinnällä tuettuja komponentteja ja niiden sallittuja asetuksia.
Kokeile muunnosta esimerkillä **Lomake: valinta ja tallennus**.

Muodon vaihto tarkistaa, että uusi lähde tuottaa saman komponenttipuun.
Jos tämä ei onnistu, alkuperäinen teksti ja esikatselu säilyvät. Kun vaihdat
takaisin muokkaamatta tekstiä, saat takaisin myös kommentit tai JSONin metatiedot.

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

`harja.ui.perus.esimerkkisivut-test` valvoo näitä. Komponentti, jolla ei ole
rendereriä, näyttää selaimessa virheen, joten tarkista uusi esimerkki
Sivusimulaattorissa.

## Sivutilat

Simulaattorin yhteiset sivutilat ovat `:normaali`, `:lataus`, `:tyhja`, `:virhe`
ja `:ei-oikeutta`. Tilanvalinta ei muuta EDN-lähdettä: epänormaali tila korvaa
vain renderöidyn esikatselun sisällön. Lataus ja tyhjä käyttävät
`status`-roolia, virhe ja ei-oikeutta `alert`-roolia.

## Tuotantonäkymän replikointi

Vertaa esimerkkiä ja tuotantonäkymää samalla näytön leveydellä.
Tarkista kenttien rivitys ja välit myös kapealla näytöllä.
Katso [selainvalidointi](../../../../../../.github/skills/komponenttijarjestelma/SKILL.md#selainvalidointi).

## Tarkastelusivun omat kontrollit

Tarkastelusivun ja simulaattorin omat kontrollit käyttävät shared-komponenttia
aina, kun public API riittää. Jos raaka `[:button]`, `[:select]` tai
`[:textarea]` on välttämätön, perustelu kirjataan kommenttina käytön viereen,
ei erilliseen poikkeusluetteloon. Poikkeus vaatii testin käyttäjän toiminnasta.
Komponenttiesikatseluissa legacy-komponentteja käytetään tarkoituksella
näyttämään nykyistä tuotantokäyttöä; ne eivät ole poikkeus.
