# Komponenttijärjestelmä (`harja.ui.perus`)

Harjan uusi UI rakennetaan shared-komponenteista. Tämä dokumentti on
järjestelmän pysyvä sopimus ja review-portti. Se ei sisällä toteutusohjetta,
komponenttien luetteloa eikä branch- tai viipalekohtaista tilaa.

Komponentit, rekisteri ja simulaattori ovat tässä hakemistossa. Tarkastelusivu
löytyy sovelluksesta: Hallinta → Työkalut → "UI-komponenttien tarkastelu".

## Mistä tieto löytyy

| Kysymys | Lähde |
| --- | --- |
| Mikä komponentti valitaan ja miten sivu rakennetaan? | [Skillin](../../../../../.github/skills/komponenttijarjestelma/SKILL.md) "Aloita tästä" -taulukko |
| Komponentin public API, tila, suositus, Bootstrap-riippuvuus, vanhempisuhteet | `rekisteri.cljc` tai `lein komponenttirekisteri :id <id>` |
| Rekisterimerkinnän kenttien säännöt | `rekisteri.cljc`:n ns-docstring; `rekisteri-test` valvoo niitä |
| Kopioitava käyttömalli ja simulaattorin dataraja | [`esimerkkisivut/`](./esimerkkisivut/README.md) |
| Komponentin toiminta selaimessa | Tarkastelusivu |
| Komponentin kehittäminen ja validointi | [Skill](../../../../../.github/skills/komponenttijarjestelma/SKILL.md) |
| Tunnistetut tuotantokorjaukset | [tuotantokorjaukset.md](./tuotantokorjaukset.md) |
| Livi-pudotusvalikon tavoitesopimus (poistetaan porttauksen jälkeen) | [livi_pudotusvalikko_tavoite.md](./livi_pudotusvalikko_tavoite.md) |

Yksittäinen vanha toteutus ei ole uusi käyttöliittymäsopimus. Älä kopioi
rekisterin kenttiä, komponenttiluetteloa tai toteutuksen hetkellisiä rajoituksia
Markdowniin: ne vanhenevat, kun rekisteri muuttuu.

## Pysyvät vastuut

- Näkymä omistaa domain-datan, tilan, haut, oikeudet, validoinnin ja
  callback-päätökset.
- Shared-komponentti omistaa renderöinnin, DOM-rakenteen, saavutettavuuden,
  vuorovaikutuksen ja vakaat ankkurit.
- Domain-tilaa, Tuck-tapahtumia tai backend-kutsuja ei siirretä
  shared-komponenttiin.
- Uusi UI ei lisää suoraa Bootstrap-markupia, näkymäkohtaista yleis-CSS:ää,
  vapaata pikseliarvoa tai komponentin ulkomarginaaleja.
- Vanhempi omistaa lasten välin nimetyn `gap`-tokenin avulla.
- `:data-cy` on oletuksena `:id`. Käyttöpaikka antaa vakaan `:id`:n.

## Nimiavaruudet

Shared-komponentit ovat nimiavaruuksia `harja.ui.perus.<ryhma>.<komponentti>`,
ja `harja.ui.perus` on niiden yhteinen facade. Älä sekoita sitä
`harja.ui.komponentti`-nimiavaruuteen (komponentin elinkaari, `komp/luo`), jota
käyttää yli 160 tiedostoa ja joka ei muutu tässä.

## v1:n takuu

v1 takaa rekisteröidyn API:n, DOM-ankkurit, tarkastelukortin ja validointipolun
uusille käyttöpaikoille. Se ei takaa kaikkien legacy-komponenttien porttausta,
Bootstrapin poistoa tuotannosta tai kaikkien vanhojen komponenttien
saavutettavuussopimusta.

## Review-portti

Muutos hyväksytään, kun:

- muutos käsittelee yhden komponenttisopimuksen tai yhden tuotantokäyttöpaikan
- public API ja vastuunjako näkyvät rekisterissä ja tarkastelusivulla
- domain-tila pysyy näkymässä
- normaali- ja olennaiset rajatilat sekä saavutettavuusankkurit on validoitu
- rakennetestit, editoridiagnostiikka ja tarvittava selainpassi ovat vihreitä
- uusi käyttöpaikka ei lisää suoraa Bootstrap-markupia.

## Rajauksen ulkopuolella

Olemassa olevien Bootstrap-käyttöpaikkojen yleinen porttaus, laaja
nimeämisremontti, tuotantokäyttöpaikan erillinen korjaus sekä
domain-kytkeytyvän komponentin arkkitehtuurimuutos vaativat oman muutoksensa.
Tuotantokomponentteja (`src/cljs/harja/ui/`, `src/cljs/harja/views/`) ei
muokata komponenttijärjestelmän muutoksen yhteydessä.
