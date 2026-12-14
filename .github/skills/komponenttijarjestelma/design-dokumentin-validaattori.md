# Design-dokumentin validaattorin käyttöohje

## Aineisto

Aloita katalogista `resources/json/design-sopimus/katalogi.json` ja tiketin briefistä.
Katalogi kertoo käytettävät komponentit, asetukset, nimetyt arvot ja sallitut vanhemmat.
Kirjoita dokumentti katalogin `formaattiversio`- ja `julkaisuversio`-arvoilla.

Tämä ohje ei vaadi JSON Schema -tiedostoa tai skeemaan perustuvaa työvaihetta.
Design-dokumentin auktoritatiivinen tarkistus tehdään Harjan runtime-validaattorilla.

## Dokumentti

Kirjoita UTF-8-koodattu JSON-tiedosto, jossa ovat `formaattiversio`, `julkaisuversio`
ja `puu`. Käytä komponenttien rekisteröityjä asetuksia ja nimettyjä arvoja; älä anna
vapaita CSS-mittoja. `data-cy`-ankkurit ovat vapaaehtoisia, mutta niiden pitää noudattaa
katalogin muotoa.

## Validointi ja virheen korjaus

Aja tiedostolle:

```bash
lein design-dokumentti polku/design.json
```

Voit antaa JSON-tekstin myös stdinistä:

```bash
cat polku/design.json | lein design-dokumentti -
```

Kelvollinen dokumentti tulostaa `OK`-kuittauksen ja palauttaa exit-koodin `0`.
Virheellinen dokumentti palauttaa exit-koodin `1`. Tulosteessa on yksi rivi virhettä
kohti: `koodi polku viesti Korjaus: ohje`. Käytä koodia ja JSON Pointer -polkua
virhekohdan paikantamiseen, korjaa ohjeen mukaisesti ja aja komento uudelleen.
Puuttuva tiedosto tai väärä käyttö palauttaa exit-koodin `2`.

Komento ei kirjoita syötetiedostoa eikä kutsu design-sopimuksen generaattoria.
`lein design-sopimus tarkista` tarkistaa vain generaattorin tuotokset, ei tätä dokumenttia.

## Esikatselu ja hyväksyntä

1. Avaa Harjassa **Hallinta → Työkalut → UI-komponenttien tarkastelu → Sivusimulaattori**.
2. Liitä sama, CLI:llä kelvolliseksi todettu JSON Sivusimulaattorin JSON-kenttään.
3. Varmista validointipaneelista, että virheitä ei ole, ja tarkista renderöity esikatselu.
4. Tallenna hyväksyntäpolulle komennon tuloste, exit-koodi ja esikatselun tila.

Ennen komponenttitukien tai muiden luokitteluun vaikuttavien muutosten tekemistä
toista alkuperäinen syöte komennolla ja kirjaa runtime-validaattorin `koodi` ja `polku`.
Jos alkuperäinen syöte puuttuu, muutosta ei tehdä; hanki ensin toistettava syöte.
