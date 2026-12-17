# Design-dokumentin validaattorin käyttöohje

## Aineisto

Aloita [generoidusta katalogista](../../../resources/json/design-sopimus/katalogi.json).
Komento `lein design katalogi` tulostaa nykyisen katalogin suoraan lähdekoodista.
Päivitä projektin generoitu katalogi komennolla `lein design generoi`. Älä muokkaa sitä käsin.

## Dokumentti

Tallenna UTF-8-koodattu JSON-olio. Kopioi `formaattiversio` katalogista ja lisää
komponentit `puu`-taulukkoon lapsineen.

- Käytä vain komponentteja, joilla `designTuki` on `true`. Tarkista sallitut vanhemmat
  ja asetukset kentistä `sallitutVanhemmat` ja `asetukset`. `tuotantoAsetukset` kuvaa
  varsinaisen sovelluksen API:a ja voi sisältää JSONissa kiellettyjä asetuksia.
- Tarkista myös sisäkkäiset asetukset ja ehdollisesti pakolliset kentät.
  `data-cy`-tunnisteen tarve ja sijainti riippuvat komponentista.
- Käytä nimettyjä tyylejä. `sidonnatPuuttuvat` kertoo, miltä sanastoarvoilta puuttuu
  tokenisidonta. Tarkista sallitut arvot aina kyseisen asetuksen kuvauksesta.
- Anna muokkausgridin riveille yksilölliset numeeriset tunnisteet. Sarakkeiden nimien
  pitää olla yksilöllisiä ja rivien kenttien vastata sarakkeiden nimiä ja tyyppejä.

## Validointi ja virheen korjaus

Aja `lein design validoi design.json` tai lue vakiosyötteestä komennolla
`lein design validoi - < design.json`. Komento käyttää samaa
[JSON-validaattoria](../../../src/cljc/harja/ui/perus/design_sopimus.cljc) kuin Sivusimulaattori.

| Paluuarvo | Tulkinta |
| --- | --- |
| `0` | Dokumentti kelpaa. JSON-raportin `virheet` on tyhjä. |
| `1` | Korjaa sisältövirhe tai pienennä liian suurta syötettä. |
| `2` | Tarkista komento, tiedostopolku ja lukuoikeudet. |

JSON-raportti tulee stdoutiin ja ihmiselle tarkoitettu viesti stderriin.
Paikanna virhe kenttien `koodi` ja `polku` avulla. Esimerkiksi `/puu/0/asetukset/vali`
viittaa ensimmäisen komponentin `vali`-asetukseen. Korjaa syöte ja aja validointi uudelleen.
Komento `lein design generoi --tarkista` tarkistaa vain projektin generoidut tiedostot.

## Vanhan designin päivitys

Jos sinulla on dokumentin tekohetken katalogi, aja
`lein design ero design.json vanha-katalogi.json`. `erot` kuvaa koko katalogin muutoksia
ja `havainnot` niiden vaikutuksia dokumentissa sekä nykyisiä virheitä. Tarkista
`vertailurajoitteet` ennen päätelmiä. Ilman vanhaa katalogia `lein design ero design.json`
näyttää nykyiset virheet, mutta ei voi kertoa muutosten historiaa.

Säilytä tekstit, lapsijärjestys ja tunnisteet. Pelkkä yhteensopiva lisäys ei vaadi muutosta.
`sisaltotunniste` ja vanha `julkaisuversio` ovat lisätietoja. Niiden vaihtaminen ei korjaa
dokumenttia. Jos formaatti on tuntematon, selvitä tarvittava rakennemuutos ennen version vaihtoa.

## Esikatselu ja hyväksyntä

Avaa [UI-komponenttien tarkastelu](http://localhost:3000/#hallinta/hallinta-tyokalut/ui-komponenttien-tarkastelu?)
ja valitse **Sivusimulaattori**. Avaa esimerkki **Lomake: valinta ja tallennus**, vaihda
syötteeksi **JSON** ja liitä validoitu dokumentti. Tarkista sekä validointitulos että esikatselu.

Kaikkea kelvollista EDN:ää ei voi esittää design-JSONina. Jos muunnos muuttaisi sisältöä,
simulaattori säilyttää alkuperäisen lähteen ja näyttää syyn. Voit jatkaa EDN:n muokkausta.
Kopioi oma syöte talteen ennen toisen esimerkin valitsemista, sillä valinta vaihtaa editorin sisällön.
