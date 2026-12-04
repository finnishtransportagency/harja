# Uuden käyttöliittymän toteutus

Tämä on lyhyt työohje uuteen näkymään. Yhteinen komponenttisopimus on
[rajausdokumentissa](./ui_komponenttien_tarkastelu_rajaukset.md), eikä tätä
ohjetta pidetä vaihtoehtoisena totuuden lähteenä komponentin API:lle.

## 1. Hae sopimus

```bash
lein komponenttirekisteri :id <id>
lein komponenttirekisteri :ryhma <ryhma>
```

Lue rekisteristä vähintään `:suositus`, `:asetukset`, `:slotit`,
`:sallitut-vanhemmat`, `:tilat`, `:sanastot` ja `:bootstrap-tila`. Älä päättele
API:a komponentin tyyleistä tai vanhasta käyttöpaikasta.

## 2. Valitse lähiesimerkki

Aloita hakemiston
`src/cljc/harja/ui/perus/esimerkkisivut/` lähimmästä valmiista EDN-esimerkistä.
Pidä sen rakenne, komponenttien vanhempisuhteet ja `data-cy`-ankkureiden malli.
Jos tarvittava komponentti tai yhdistelmä puuttuu, lisää ensin sen sopimus
rekisteriin. Älä korvaa puuttuvaa rakennetta näkymäkohtaisella CSS:llä.

## 3. Pidä vastuut erillään

Näkymä omistaa:

- domain-datan, atomin ja validoinnin
- haut, oikeudet ja latauksen tilasiirtymät
- tallennuksen sekä callbackien päätökset.

Komponentti omistaa:

- DOM:n, label- ja ARIA-suhteet
- fokuksen ja näppäimistövuorovaikutuksen
- tyylit, saavutettavat tilat ja vakaat ankkurit.

Älä lähetä vapaata CSS:ää, Hiccupia, symboleja tai funktioita simulaattorin
EDN-lähteessä. Edelleen käytettävät legacy-API:t eivät laajenna uuden
käyttöliittymän sopimusta.

## 4. Toteuta ja validoi

Kirjoita sopimustesti ennen komponentin ensimmäistä tuotantokäyttöä. Testaa
public API:n kautta renderöinti, rajatila, callback ja saavutettavuusankkuri.
Aja pienin asiaankuuluva testi ensin.

Kun komponentti, rekisteri, simulaattori tai esimerkki muuttuu:

```bash
lein test harja.ui.perus-test harja.ui.perus.rekisteri-test harja.ui.perus.simulaattori-test harja.ui.perus.esimerkkisivut-test harja.ui.perus.bootstrap-luokat-test harja.ui.perus.valit-test
```

Aja lisäksi:

- `npm run build-css`, kun LESS muuttuu
- `lein compile-dev`, kun ClojureScript muuttuu
- Playwright-passsi, kun DOM-, fokus-, layout- tai visuaalinen käyttäytyminen
  muuttuu.

EDN-esimerkit ladataan käännösaikaan. Esimerkki ei päivity Figwheelissa ilman
uudelleenkäännöstä tai `esimerkkisivut.cljc`-tiedoston kosketusta.
