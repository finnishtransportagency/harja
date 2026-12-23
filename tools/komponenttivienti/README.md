# Komponenttien vienti design-työkaluun

Työnjako: Cypress käy läpi kaikki rekisterin komponentit oikeassa Harjassa ja ajaa selaimessa yleisen DOM-sarjoittimen (ainoa JS-tiedosto), joka tallentaa jokaisen komponentin raakasnapshotin. Clojure (`harja.tyokalut.design.komponenttivienti`) kirjoittaa komponenttilistan rekisteristä, korvaa ikonit, normalisoi, kokoaa tuloksen ja tarkistaa kattavuuden. Tuloksena on **yksi HTML-tiedosto** (`komponentit.html`), jonka design-editori voi tuoda. Vienti **ei tunne yksittäisiä komponentteja**: vietävien joukko on `harja.ui.perus.rekisteri/komponentit`, joten uusi rekisteriin lisätty komponentti tulee mukaan ilman muutoksia, ja puuttuva komponentti pysäyttää ajon.

> Tila: ensimmäinen versio. Jokaisesta komponentista vain oletustila (ei hoveria eikä muita tiloja). Avoimet puutteet: grid/table ei ole tuettu, tooltipin kupla ja varjo eivät säily sovelluksessa, fontit korvautuvat Interillä. Yksittäisen komponentin virhe kirjataan manifestiin; se ei pysäytä vientiä mutta antaa poistumiskoodin 1.

## Ajo (agentille ja ihmiselle sama komento)

Edellytys: Harjan kehitysinstanssi vastaa (oletus `http://localhost:3001`) ja `npm install` on ajettu. Tuloshakemisto on repositorion ulkopuolella, uusi tai aiemman viennin tuottama.

```bash
lein design vie /tmp/harja-komponentit [--url http://localhost:3001]
```

Komento siivoaa edellisen ajon tuotokset, kirjoittaa `komponenttilista.json`, ajaa Cypressin ja kokoaa tuloksen. Stdout on JSON (`html`, `manifesti`, `komponentteja`), diagnostiikka ja Cypressin tuloste menevät stderriin.

| Koodi | Merkitys |
| --- | --- |
| 0 | ok |
| 1 | löydös: Cypress-ajo epäonnistui, komponentti epäonnistui (`manifesti.json`) tai kattavuus ei täsmää (nimetyt id:t) |
| 2 | käyttövirhe: argumentit, tuloshakemisto repositorion sisällä tai vieraalla sisällöllä, instanssi ei vastaa, Cypress puuttuu |

### Vaiheet erikseen (vianetsintään)

```bash
lein design komponenttilista /tmp/harja-komponentit      # rekisteri -> komponenttilista.json
CYPRESS_KOMPONENTTIVIENTI_OUT=/tmp/harja-komponentit \
  node_modules/.bin/cypress run --config baseUrl=http://localhost:3001 \
  --spec cypress/e2e/hallinta/ui_komponenttien_tarkastelu_vienti.cy.js
lein design vie-komponentit /tmp/harja-komponentit        # raaka -> HTML + manifesti + kattavuus
```

Vienti-spec ei ole testi vaan työkalun osa. Se on `cypress/e2e/`-hakemistossa, koska Cypress ajaa sieltä, ja se ohitetaan ilman `CYPRESS_KOMPONENTTIVIENTI_OUT`-muuttujaa. Älä käytä sitä mallina uusille testeille. Vaiheittaisessa ajossa vanhan `raaka/`-hakemiston poisto on omalla vastuulla (`lein design vie` tekee sen itse).

### Yhteinen avain: kerroksen nimi on rekisterin `:id`

- Komponentin ulkokerroksen nimi editorissa (HTML:n `id`) on täsmälleen rekisterin `:id` (esim. `nappi`). Näyttönimi on erillinen otsikkoteksti.
- `manifesti.json`:n `komponentit[].id` on sama merkkijono (`nimi` on näyttönimi). Muotoversio `0.3.0`; manifestissa on myös viennin `commit`.
- Sisäkerrosten nimet (`tagi[data-cy]`, `tagi.luokka1.luokka2`, `esikatselu`) eivät saa olla sama kuin komponentin `:id`; tällainen komponentti kirjataan virheeksi ("törmää").
- Poissulkuja ei ole: kaikki rekisterin komponentit viedään. Poissulku lisätään rekisteriin (avain, syy ja validointi) vasta, kun sille on oikea tarve.

### Rekisterikysely viennin tiedoilla

```bash
lein design komponentit :id nappi --visuaali /tmp/harja-komponentit
```

Liittää jokaiseen komponenttiin `:visuaali {:kerros :leveys :korkeus :varoitukset :arviot}` (`nil`, jos komponenttia ei ole viety). Stderriin tulee varoitus, jos viennin commit poikkeaa nykyisestä ("vienti on vanhentunut") tai komponentilta puuttuu vienti; tulos ei muutu. Ilman lippua komento pysyy nopeana ja selaimettomana.

Agentin työnkulku: `lein design komponentit` → EDN-dokumentti → `lein design validoi` → `lein design vie` → rakenna editorissa instansseina kerroksista, joiden nimi on `:id`.

### Sarjoittimen säännöt (`sarjoitin.js`)

Sarjoitin ajetaan selaimessa. Se viittaa vain elementtityyppeihin ja CSS-ominaisuuksiin, ei komponenttien nimiin, `data-cy`-tunnisteisiin eikä komponentin CSS-luokkiin (testi vahtii).

| Sääntö | Toteutus |
| --- | --- |
| Elementit | Jokainen näkyvä elementti on `div`; alkuperäinen tagi on `data-elementti`-attribuutissa. Editorin kerroksen nimi (`id`) muodostetaan yleisesti: `tagi[data-cy]` tai `tagi.luokka1.luokka2` (enintään 3 luokkaa), pseudoelementeillä `::before`/`::after`. Computed-tyylit kirjoitetaan inline-tyyleiksi ominaisuuslistan mukaan. Perityt ominaisuudet jätetään pois, jos arvo on sama kuin vanhemmalla; oletusarvot jätetään pois paitsi `display`, `box-sizing`, `margin` ja `padding`. |
| Pseudoelementit | `::before` ja `::after` materialisoidaan omaksi solmukseen (`data-pseudo`), kun `content` ei ole `none`/`normal`. Tuettu on yksi merkkijono; `counter()`, `url()`, `open-quote` ym. kirjataan varoituksena. `::marker`, `::placeholder` ja muut jäävät tukematta. |
| Ikonit | Teksti, jonka fontin ensimmäinen perhe on `ikonifontit`-listalla, korvataan glyfeittäin inline-SVG:llä (`komponenttivienti.clj`): sama y-akselin käännös kaikille glyfeille, väri ja koko computed-tyylistä. Tuntematon fontti tai glyfi kirjataan komponentin virheeksi manifestiin. Glyfin sijainti rivilaatikossa on arvio (fontin content area keskitetään). |
| Natiivi `input` radio/checkbox | `appearance` ≠ `none`: ulkoasu muodostetaan tyypin, koon ja `checked`-tilan perusteella (Chromiumin oletusvärit tai `accent-color`). Arvo kirjataan manifestin `arviot`-listaan, koska computed style ei kerro piirrettyä ulkoasua. `indeterminate` ja `disabled` kirjataan varoituksena. |
| Tekstin pystysijainti | Blokkitason laatikossa (`block`, `inline-block`, `flow-root`, `list-item`), jonka sisältö on pelkkää tekstiä, tekstin rivin sijainti mitataan selaimesta (`Range`) ja verrataan paddingin ja rivilaatikon antamaan sijaintiin. Jos ero on yli 0,5 px, se siirretään `padding-top`/`padding-bottom`-arvoihin. Syy: selain keskittää natiivin `button`in sisällön pystysuunnassa, mutta computed style ei kerro sitä, joten editori jättäisi tekstin liian ylös. Korjaus kirjataan `arviot`-listaan (`tyyppi: tekstin-pystysijainti`, `ero`). Flex-säiliöiden keskityksen (`align-items`) editori lukee itse, joten ne jätetään koskematta. |
| Muu `input`/`textarea` | `div`, jossa arvo tai placeholder tekstinä. |
| Inline-`svg` | Kopioidaan sellaisenaan, koko ja `color` kiinnitetään. |
| Juuret | Sijoitetaan `position:absolute` yhteisen rajauslaatikon origoon; juuren `transform` kirjataan varoituksena. |
| Tukematta (varoitus) | `display: grid/table*`, `filter`, `backdrop-filter`, `clip-path`, `mask-image`, `mix-blend-mode`, `writing-mode`, animaatiot. Descendantin `position:absolute` olettaa samaa containing blockia kuin alkuperäisessä DOMissa. |

Fontit (Open Sans) eivät sisälly snapshotiin; editorin fonttikorvaus on editorin rajoitus. `ikoni-paikka`-solmut ovat sarjoittimen sisäinen välivaihe eivätkä päädy tulokseen. Ikonifonttien nimet ovat kahdessa paikassa: Cypress-spec ja `komponenttivienti/ikonifontit`.

### Testit

```bash
lein test :only harja.tyokalut.design.komponenttivienti-test
lein test :only harja.tyokalut.design.vie-test
lein test :only harja.tyokalut.design.komponentit-test
lein test :only harja.tyokalut.design-test
```

Testit kattavat ikonien muunnoksen ja nimetyt virheet, normalisoinnin, kokoamisen, kerrosnimet, kattavuuden, orkestroinnin puhtaat osat ja `--visuaali`-kyselyn. Sarjoittimen selainpuoli ja Cypress-ajo testataan oikealla ajolla (`lein design vie`); CI ei aja niitä, koska ne vaativat kehitysinstanssin.

### Rakenne

- `tools/komponenttivienti/sarjoitin.js`: selaimessa ajettava sarjoitin (Cypress lukee tiedoston ja ajaa sen sovelluksen ikkunassa).
- `cypress/e2e/hallinta/ui_komponenttien_tarkastelu_vienti.cy.js`: käy `komponenttilista.json`:n komponentit läpi ja kirjoittaa raakadatan.
- `src/clj/harja/tyokalut/design/komponenttivienti.clj`: komponenttilista, ikonien korvaus, normalisointi, kokoaminen ja kattavuus.
- `src/clj/harja/tyokalut/design/vie.clj`: yksi ajokomento (`lein design vie`).
- `src/clj/harja/tyokalut/design/komponentit.clj`: rekisterikysely (`--visuaali`).
