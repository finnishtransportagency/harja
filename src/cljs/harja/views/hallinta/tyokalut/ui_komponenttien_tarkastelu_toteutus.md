# Tarkastelusivun ja simulaattorin sopimus

Tämä dokumentti kuvaa pysyvän teknisen vastuunjaon. Älä ylläpidä täällä
komponenttien tai rendererien täydellistä luetteloa; niitä luetaan rekisteristä.

## Vastuut

| Osa | Vastuu |
| --- | --- |
| `src/cljc/harja/ui/perus/rekisteri.cljc` | komponentin data ja eheystarkistus |
| `src/cljc/harja/ui/perus/simulaattori.cljc` | EDN-puun validointi ja renderöinti |
| `src/cljc/harja/ui/perus/esimerkkisivut/` | kelvolliset kopioitavat käyttömallit |
| `src/cljs/harja/views/hallinta/tyokalut/ui_komponenttien_tarkastelu/` | tarkastelukortit ja käyttöliittymä |

Rekisterimerkinnän `:sallitut-vanhemmat` on kanoninen lapsisopimus.
`sallitut-lapset`-näkymä johdetaan siitä eikä sitä ylläpidetä erikseen.
Public API:n tuotantoasetus on `:asetukset`; simulaattorin dataraja kuvataan
`:simulaattori-asetukset`- ja `:simulaattori-slotit`-avaimilla.

## Uusi komponentti

1. Lisää rekisterimerkintä ja kaikki public API:n sallitut asetusarvot.
2. Lukitse DOM- ja saavutettavuussopimus sekä vakaat ankkurit.
3. Lisää tarkastelukortti ryhmän tiedostoon `register!`-kutsulla.
4. Lisää ensiksi suppea sopimustesti public API:n kautta.
5. Toteuta komponentti ja tyylit. Tyylit käyttävät jaettuja tokeneita.
6. Lisää esimerkki vasta, kun rekisteri ja komponentti ovat vihreitä.

Sanastoa käyttävä kortti kääritään `kehys/sanastovariaatiot`-apuriin. Arvoja ei
toisteta komponentti- tai ryhmäkohtaisessa koodissa.

## Simulaattorin dataraja

EDN sisältää vain komponentteja, dataa ja rekisteröityjä asetuksia. Se ei saa
sisältää funktioita, atomeja, symboleja, Hiccupia, vapaata CSS:ää tai
ikoniluokkia. Funktiot, tila ja ikonien ratkaisu kuuluvat rendererille.

Esimerkki on kelvollinen vain, jos se:

- sisältää yksilöllisen `:id`-, `:nimi`- ja `:kuvaus`-tiedon
- käyttää komponentteja, joilla on simulaattorin renderer
- noudattaa komponenttien vanhempisuhteita
- testaa olennaisen normaali- tai rajatilan.

## Tarkastelusivun koodi

Tarkastelusivun kontrollit käyttävät shared-komponenttia aina, kun public API
riittää. Jos raaka `button`, `select` tai `textarea` on välttämätön, perustelu
kirjataan käytön viereen lähdekoodissa, ei erilliseen poikkeusluetteloon.
Poikkeus vaatii testin käyttäjän toiminnasta.

Layoutin valinta tehdään käyttötarkoituksen perusteella: `pino` yksittäiselle
sisältövirralle, `vaaka` samalle riville kuuluvalle sisällölle ja `ruudukko`
samankaltaisten kohteiden sarakkeille. `osio` omistaa otsikollisen alueen
lasten välin; `sailio` rajaa sivun leveyden.

## Validointi

Rekisterin ja simulaattorin rakennetestejä ei tule korvata ainoastaan
selaintestillä. DOM-, fokus-, näppäimistö-, layout- ja visuaalinen käyttäytyminen
vaatii selainpassin. Replikaation hyväksymiskriteeri perustuu mitattuihin
elementtirajoihin ja computed styleihin, ei pelkkään sivun ylivuotarkistukseen.
