# UI-komponenttien tarkastelun rajaus

Tämä dokumentti on komponenttijärjestelmän pysyvä review- ja käyttöportti.
Käyttöliittymän toteutusohje, arkitehtuuri ja komponenttikohtaiset suunnitelmat
eivät kuulu tähän tiedostoon. Ne pidetään erillisissä, linkitetyissä
dokumenteissa.

## Kanoninen totuuden lähde

1. Komponentin public API, tila, suositus, Bootstrap-riippuvuus ja
   vanhempisuhteet: `harja.ui.perus.rekisteri`.
2. Käyttöpaikat, simulaattorin tuki ja testattava käynnistysmalli:
   `src/cljc/harja/ui/perus/esimerkkisivut/`.
3. Kehitystyön kulku ja yhteiset sopimukset:
   `.github/skills/komponenttijarjestelma/SKILL.md`.
4. Yksittäinen vanha toteutus ei ole uusi käyttöliittymäsopimus.

Älä kopioi rekisterin kenttiä, tuettujen komponenttien luetteloa tai
toteutuksen hetkellisiä rajoituksia Markdown-dokumenttiin.

## Aloita tästä

| Käyttötapaus | Aloita rakenteesta |
| --- | --- |
| Sivu | `sailio` → `osio` → `pino`, `vaaka`, `ruudukko` tai `kortti` |
| Lomake | `lomake` → `kenttaryhma` → rekisteröity syöte → `toimintoryhma` |
| Suodatus ja listaus | `suodatinrivi` → syötteet → `perusgrid` |
| Tietosisältö | `kortti` + `tietolista` |
| Palaute | `tilaviesti`; toteuta flash-ilmoitus `viesti`-API:n kautta |

Tarkista ensin rekisterin `:suositus` komennolla
`lein komponenttirekisteri :id <id>`. `:uuteen-ui` on sallittu lähtökohta.
`:kaytossa` edellyttää tunnettua käyttötapausta, `:ei-suositusta` poikkeuksen
perustelua ja `:vanha` ei ole uuden näkymän oletus.

## Pysyvät vastuut

- Näkymä omistaa domain-datan, tilan, haut, oikeudet, validoinnin ja
  callback-päätökset.
- Shared-komponentti omistaa renderöinnin, DOM-rakenteen, saavutettavuuden,
  vuorovaikutuksen ja vakaat ankkurit.
- Domain-tilaa, Tuck-tapahtumia tai backend-kutsuja ei siirretä
  shared-komponenttiin.
- Uusi UI ei lisää suoraa Bootstrap-markupia, näkymäkohtaista
  yleis-CSS:ää, vapaata pikseliarvoa tai komponentin ulkomarginaaleja.
- Vanhempi omistaa lasten välin nimetyn `gap`-tokenin avulla.
- `:data-cy` on oletuksena `:id`. Käyttöpaikka antaa vakaan `:id`:n.

## v1:n takuu

v1 takaa rekisteröidyn API:n, DOM-ankkurit, tarkastelukortin ja
validointipolun uusille käyttöpaikoille. Se ei takaa kaikkien
legacy-komponenttien porttausta, Bootstrapin poistoa tuotannosta tai kaikkien
vanhojen komponenttien saavutettavuussopimuksen.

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

## Erilliset asiakirjat

- [Uuden käyttöliittymän toteutus](./ui_komponenttien_tarkastelu_kaytto.md)
- [Tarkastelusivun ja simulaattorin sopimus](./ui_komponenttien_tarkastelu_toteutus.md)
- [Livi-pudotusvalikon sopimus](./livi_pudotusvalikko_sopimus.md)
