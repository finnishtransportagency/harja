# Harja API:n RAML -> OAS -migraation suunnitelma

## 1. Tavoite

Siirretään Harja API:n nykyinen RAML 1.0 -kuvaus vaiheittain OpenAPI Specification -muotoon. Migraation lopputuloksena koko API kuvataan OAS-dokumentaationa, jonka ympärille voidaan muodostaa uudelleenkäytettävät skeemat, parametrit, responset ja esimerkit.

Ensimmäinen migraatioalue on ilmoitusten API. Muut endpoint-ryhmät siirretään myöhemmin yksi kokonaisuus kerrallaan.

Tavoite on saada toimiva end-to-end toteutus valitulle rajapintajoukolle.

## 2. Sovitut periaatteet

- Käytetään OpenAPI-versiota `3.2.1`.
- `resources/api/api.raml` säilytetään rinnalla koko migraation ajan.
- RAML:n HTML-generointia ja julkaisuputkea ei rikota tässä vaiheessa.
- HTML-renderöijää, Swagger UI:ta interaktiiviset haut ovat out of scope.
- OAS:n lähdetiedostot pidetään renderöijästä riippumattomina.
- OAS johdetaan runtime-toteutuksesta, RAML-kuvauksesta ja nykyisistä JSON Schema -tiedostoista.
- Vanhoja JSON Schema -tiedostoja ei muokata OAS-migraation vuoksi.
- Uudet OAS-skeemat kirjoitetaan JSON-muotoon.
- Uudet OAS-skeemat perustuvat JSON Schema Draft 2020-12 -yhteensopivaan OAS 3.2.1 Schema Object -dialektiin. 
- OpenAPI-kuvaus ei automaattisesti korvaa Clojuren runtime-validointia.

## 3. Hakemistorakenteen alustava ehdotus

Alla oleva rakenne on yksi mahdollinen tapa järjestää OAS-lähdetiedostot. Hakemistojen nimet, erillisten tiedostojen määrä ja tiedostojen suhde OAS-dokumentin rakenteeseen ovat vielä avoimia.

```text
resources/api-v2/
  OAS-PLAN.md
  openapi.yaml
  parameters/
  responses/
  schemas/
    entities/
  examples/
```

OAS-kuvauksen rakenne on vielä avoin. Uudelleenkäytettävät parametrit, responset, skeemat ja esimerkit voidaan sijoittaa joko samaan dokumenttiin tai erillisiin tiedostoihin, joihin viitataan `$ref`-viittauksilla.


Jos komponenttirekisteriä käytetään, endpointit voivat viitata siihen esimerkiksi näin:

```yaml
parameters:
  - $ref: '#/components/parameters/UrakkaId'
responses:
  '400':
    $ref: '#/components/responses/VirheellinenPyynto'
```

Skeemat voivat viitata toisiinsa suhteellisilla `$ref`-viittauksilla. Myöhemmin dokumentaatio voidaan bundlata yhdeksi tiedostoksi ilman lähdetiedostojen muuttamista, jos valittu työkaluketju tukee tätä.

## 4. Ensimmäinen migraatioslice: ilmoitukset

### Runtime-reitit

OAS:iin sisällytetään nämä toteutuksessa olevat reitit: (TODO: longpoll out of scope toistaiseksi)
- `GET /api/urakat/{id}/ilmoitukset`
- `GET /api/ilmoitukset/{ytunnus}/{alkuaika}`
- `GET /api/ilmoitukset/{ytunnus}/{alkuaika}/{loppuaika}`
- `GET /api/urakat/{id}/ilmoitukset/haku/{alkuaika}`
- `GET /api/urakat/{id}/ilmoitukset/haku/{alkuaika}/{loppuaika}`
- `PUT /api/ilmoitukset/{id}`

OAS:n `servers.url` sisältää nykyisen RAML:n `/api`-prefixin. Reittien poluissa ei siksi toisteta `/api`-osaa.

### Ilmoitusten parametrit

Urakan jatkuvan ilmoituskuuntelun query-parametrit johdetaan runtime-koodista:

- `muuttunutJalkeen`: valinnainen aikaleima
- `odotaUusia`: valinnainen boolean, oletus `false`
- `suljeVastauksenJalkeen`: valinnainen boolean, jonka oletus ja vaikutus tarkistetaan runtime-käyttäytymisen mukaan

RAML:ssa esiintyvä `jatkuva`-parametri ei vastaa nykyisen runtime-toteutuksen käyttämää parametria. Tämä ero dokumentoidaan ja ratkaistaan ennen ilmoitusten slicen lopullista hyväksyntää.

### Skeemat

Ilmoitusten response käyttää seuraavia kokonaisuuksia:

- `ilmoitusten-haku-response.schema.json`
- `henkilo.schema.json`
- `organisaatio.schema.json`
- `sijainti.schema.json`
- `koordinaattisijainti.schema.json`
- `tiesijainti.schema.json`
- `linkkisijainti.schema.json`
- `viivageometriasijainti.schema.json`

Ilmoitustoimenpiteen request kuvataan tiedostossa:

- `ilmoitustoimenpiteen-kirjaaminen-request.schema.json`

## 5. Skeemojen muunnossäännöt

Uudet OAS-skeemat kirjoitetaan JSON-tiedostoihin. OAS 3.2.1 käyttää Schema Object -dialektia, joka perustuu JSON Schema Draft 2020-12 -versioon. Vanhoja Draft-03-skeemoja ei siksi siirretä sellaisenaan, vaan niiden rakenne ja avainsanat muunnetaan ensin uuteen yhteensopivaan muotoon.

Vanhojen Draft-03-skeemojen rakenne muutetaan OAS 3.2.1:n Schema Object -rakenteeksi seuraavasti:

- property-kohtainen `required: true` muunnetaan parent-objektin `required`-listaksi
- Draft-03:n monityyppi, kuten `["string", "null"]`, kuvataan OAS:ssa `type`- ja nullability-käytännön mukaisesti
- epäselvissä monityypeissä käytetään eksplisiittistä `anyOf`-rakennetta
- arrayn `items` muutetaan yhdeksi skeemaobjektiksi; Draft-03:n tuple-rakenteet arvioidaan tapauskohtaisesti
- vanhat `file:`-viittaukset korvataan suhteellisilla `$ref`-viittauksilla
- vanhoja `id: urn:...` -arvoja ei kopioida mekaanisesti
- `additionalProperties`, enumit, minimi- ja maksimirajat säilytetään, jos ne vastaavat edelleen runtime-kontraktia
- aikaleimat kuvataan `type: string` ja `format: date-time` -rakenteella, mutta runtime:n hyväksymät tarkat muodot tarkistetaan erikseen
- OAS-komponenttien nimien tulee olla globaalisti yksikäsitteisiä koko API:ssa

Skeemojen pakollisuutta ei päätetä pelkästään vanhan RAML:n perusteella. Jokainen epäselvä kenttä verrataan runtime-koodiin, olemassa oleviin esimerkkeihin ja todelliseen API-käyttäytymiseen.

## 6. Toteutusjärjestys

### Vaihe 1: Nykyisen ilmoitusslicen tarkennus

- Vahvista kaikki runtime-reitit `ilmoitukset.clj`-tiedostosta.
- Vahvista path-parametrien tyypit ja aikaleimojen hyväksytyt muodot.
- Vahvista statuskoodit sekä onnistumis- ja virhevastausten rakenteet.
- Ratkaise RAML:n `jatkuva`-parametrin ja runtime:n `suljeVastauksenJalkeen`-parametrin ero.
- Tarkista, kuvaako `application/json` myös jatkuvan vastauksen todellisen media typen.

### Vaihe 2: Skeemojen viimeistely

- Tarkista kaikki ilmoitusten entity-riippuvuudet.
- Siirrä puuttuvat uudelleenkäytettävät entityt OAS:n `schemas/entities/`-hakemistoon.
- Vertaile OAS-skeemoja runtime:n tuottamiin avaimiin.
- Lisää tarvittaessa `required`-listat, enumit, rajat ja nullability-säännöt.
- Pidä request- ja response-skeemat erillään.

### Vaihe 3: Parametrien ja responsejen mahdollinen eriyttäminen

- Arvioi, hyötyvätkö parametrit ja responset erillisistä lähdetiedostoista.
- Valitse tiedostojen jako vasta, kun OAS-lähdearkkitehtuuri on päätetty.
- Siirrä tarvittaessa uudelleenkäytettävät parametrit ja responset erillisiin tiedostoihin.
- Rekisteröi uudelleenkäytettävät osat tarvittaessa OpenAPI-dokumentin `components`-rakenteeseen `$ref`-viittauksilla.
- Käytä endpointtien viittauksissa valitun rakenteen mukaisia `$ref`-viittauksia.

### Vaihe 4: Esimerkit

- Siirrä nykyinen ilmoitustoimenpiteen request-esimerkki OAS:n `examples/`-hakemistoon.
- Lisää esimerkki OAS:iin `components/examples`-viittauksella tai suoraan media typen `examples`-osaan.
- Tarkista, että esimerkit vastaavat skeemoja ja runtime:n odottamaa JSON-rakennetta.

### Vaihe 5: Validointi

Validointi otetaan käyttöön ennen seuraavan endpoint-ryhmän migraatiota.

Validoinnissa tarkistetaan vähintään:

- YAML-syntaksi
- OpenAPI-dokumentin rakenne
- kaikki `$ref`-viittaukset
- path-parametrien määrittelyt
- skeemojen rakenteet
- endpointtien request- ja response-sisällöt
- OAS:n ja runtime:n välinen olennainen ristiriita

Validointityökalua ei lukita vielä HTML-renderöijän valinnan yhteydessä. Redocly CLI tai muu vastaava OAS-validatori voidaan lisätä myöhemmin, kun työkalupäätös tehdään.

Pelkkä YAML-parseri ei riitä OpenAPI-validointiin.

### Vaihe 6: Seuraavat endpoint-ryhmät

Kun ilmoitusten slice on tarkistettu ja validoitu, migraatio jatkuu endpoint-ryhmä kerrallaan. Jokaisesta ryhmästä tehdään sama tarkistus:

1. runtime-reitit
2. RAML-kuvaus
3. vanhat Draft-03-skeemat
4. request- ja response-esimerkit
5. OAS-skeemat ja `$ref`-viittaukset
6. validointi
7. tarvittaessa Cypress- tai yksikkötestin päivitys

RAML pysyy lähdepuussa rinnalla siihen asti, että koko API on siirretty ja uusi julkaisuputki on erikseen hyväksytty.

## 7. Hyväksymiskriteerit ilmoitusten slicelle

Ilmoitusten ensimmäinen slice voidaan hyväksyä, kun:

- kaikki kuusi aktiivista runtime-reittiä on kuvattu
- trailing slash -PUT ei ole mukana
- path- ja query-parametrit vastaavat runtimea
- request- ja response-skeemat ovat OAS 3.2.1 -yhteensopivia
- kaikki suhteelliset `$ref`-viittaukset ratkeavat
- ilmoitusten entityt on jaettu uudelleenkäytettäviin tiedostoihin
- request- ja response-esimerkit validoituvat skeemoja vasten
- virhe- ja onnistumisresponset vastaavat runtime-toteutusta
- OAS validoituu valitulla validatorilla
- vanha RAML:n dokumentointi ja generointi toimivat edelleen ennallaan

## 8. Avoimet päätökset

- OAS:n lopullinen lähdearkkitehtuuri ja tiedostojen jako. Nykyinen ehdotus on yksi `openapi.yaml`-entry-dokumentti sekä erilliset `schemas/`, `parameters/`, `responses/` ja `examples/` -hakemistot. Tämä on suunnitelma, ei vielä lopullinen arkkitehtuuripäätös.
- OAS-skeemojen nimeämiskäytäntö: skeemat tallennetaan JSON-tiedostoina ja nimetään muodossa `*.schema.json`.
- Lopullinen OAS-validointi- ja bundlaustyökalu.
- HTML-renderöijä: Swagger UI, Redoc tai muu ratkaisu.
- Julkaistaanko OAS myöhemmin RAML:n rinnalle vai korvaako se RAML:n.
- Käytetäänkö OAS:ia tulevaisuudessa myös runtime-validoinnin tai testidatan lähteenä.
- Miten jatkuvan ilmoituskuuntelun todellinen response-media type kuvataan.
