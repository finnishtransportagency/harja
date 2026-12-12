# Harja API:n RAML -> OAS -migraation suunnitelma V2

## 1. Tavoite

Siirretään Harja API:n nykyinen RAML 1.0 -kuvaus vaiheittain OpenAPI Specification -muotoon. Lopullisena tavoitteena koko API kuvataan OAS-dokumentaationa, mutta työ tehdään endpoint-ryhmä kerrallaan.

Ensimmäinen migraatioalue on ilmoitusten API. V2:n ensimmäisen tavoitteen muodostaa toimiva end-to-end OAS-kuvaus ilmoitusten API:n valituille rajapinnoille, tarvittavien skeemojen muuntaminen JSON Schema Draft 2020-12 -yhteensopivaan muotoon sekä lokaalisti toimiva Swagger UI -näkymä.

Swagger UI:n ensimmäinen käyttötarkoitus on OAS-dokumentaation HTML-renderöinti. Interaktiiviset API-kutsut toteutetaan myöhemmässä vaiheessa.

## 2. Sovitut periaatteet

- Käytetään OpenAPI-versiota `3.2.1`.
- `resources/api/api.raml` säilytetään rinnalla koko migraation ajan.
- RAML:n nykyistä HTML-generointia ja julkaisuputkea ei rikota tässä vaiheessa.
- HTML-renderöijänä käytetään Swagger UI:ta, jolla luodaan lokaalisti toimiva HTML-näkymä.
- Swagger UI:n interaktiiviset API-kutsut ja `Try it out` rajataan tämän version ulkopuolelle.
- OAS:n lähdetiedostot pidetään renderöijästä riippumattomina.
- OAS johdetaan runtime-toteutuksesta, RAML-kuvauksesta, RAML:n käyttämistä `resources/api/`-hakemiston JSON Schema -tiedostoista ja esimerkeistä.
- `resources/api/`-hakemiston RAML:n käyttämät JSON Schema -tiedostot säilytetään muuttumattomina OAS-migraation ajan.
- V2:ssa ei luoda uusia abstrakteja skeematiedostoja, vaan ainoastaan muunnetaan ilmoitusten API:n tarvitsemat olemassa olevat `resources/api/`-skeemat.
- Jokaisella V2:n erilliseen skeematiedostoon nostettavalla skeemalla tulee olla vastaava olemassa oleva skeema `resources/api/`-hakemistossa; uusia yhdistelmä- tai apuskeemoja ei luoda.
- Muunnetut skeemat kirjoitetaan JSON-muotoon ja nimetään `*.schema.json`-käytännöllä.
- Muunnetut skeemat perustuvat JSON Schema Draft 2020-12 -yhteensopivaan OAS 3.2.1 Schema Object -dialektiin.
- OpenAPI-kuvaus ei automaattisesti korvaa Clojuren runtime-validointia.
- Kaikki uudelleenkäytettävät parametrit, responset, skeemat, entityt ja esimerkit sijoitetaan erillisiin tiedostoihin ja niihin viitataan `$ref`-viittauksilla; skeematiedostoja erotellaan vain, jos niillä on vastaava lähde `resources/api/`-hakemistossa.

## 3. V2:n lähdehakemistorakenne

V2:n uuden OAS-kuvauksen kanoniseksi lähdehakemistoksi valitaan `resources/api-v2/`:

```text
resources/api-v2/
  OAS-PLAN-V2.md
  openapi.yaml
  parameters/
  responses/
  schemas/
    entities/
  examples/
```

`openapi.yaml` toimii V2:n entry-dokumenttina. Uudelleenkäytettävät määrittelyt sijoitetaan omiin tiedostoihinsa:

- `parameters/` sisältää uudelleenkäytettävät parametrit.
- `responses/` sisältää uudelleenkäytettävät responset.
- `schemas/` sisältää endpointtien request- ja response-skeemat.
- `schemas/entities/` sisältää uudelleenkäytettävät entity-skeemat.
- `examples/` sisältää request- ja response-esimerkit.

Entry-dokumentti viittaa näihin tiedostoihin suhteellisilla `$ref`-viittauksilla. Sama rakenne pidetään riippumattomana Swagger UI:n toteutustavasta.

## 4. Ensimmäinen migraatioslice: ilmoitukset

### Runtime-reitit

V2:n ilmoitusten ensimmäiseen sliceen kuuluvat nämä aktiiviset runtime-reitit:

- `GET /api/urakat/{id}/ilmoitukset`
- `GET /api/ilmoitukset/{ytunnus}/{alkuaika}`
- `GET /api/ilmoitukset/{ytunnus}/{alkuaika}/{loppuaika}`
- `GET /api/urakat/{id}/ilmoitukset/haku/{alkuaika}`
- `GET /api/urakat/{id}/ilmoitukset/haku/{alkuaika}/{loppuaika}`
- `PUT /api/ilmoitukset/{id}`

Trailing slash -muotoa `PUT /api/ilmoitukset/{id}/` ei sisällytetä OAS-kuvaukseen, vaikka runtime tukee sitä yhteensopivuussyistä.

OAS:n `servers.url` sisältää nykyisen `/api`-prefixin. Reittien poluissa ei siksi toisteta `/api`-osaa.

### Parametrit

Parametrit vahvistetaan runtime-toteutuksesta, RAML-kuvauksesta ja esimerkeistä. Erityisesti tarkistetaan:

- `id`
- `ytunnus`
- `alkuaika`
- `loppuaika`
- `muuttunutJalkeen`
- `odotaUusia`
- `suljeVastauksenJalkeen`

RAML:ssa esiintyvä `jatkuva`-parametri eroaa runtime-toteutuksen käyttämästä parametrikokonaisuudesta. Ero dokumentoidaan ennen ilmoitusten slicen hyväksymistä.

Long poll- ja streaming-käyttäytymisen toiminnallinen testaus rajataan V2:n ulkopuolelle. Dokumentaatiossa kuitenkin arvioidaan, kuvaako `application/json` riittävästi runtime:n vastauskäyttäytymistä.

### Skeemat ja esimerkit

Ilmoitusten request- ja response-skeemat sekä niiden käyttämät entityt muunnetaan JSON-muotoon ja nimetään `*.schema.json`-käytännöllä. Kaikki uudelleenkäytettävät skeemat erotetaan omiin tiedostoihinsa `schemas/`- ja `schemas/entities/`-hakemistoihin.

Ilmoitusten sliceen kuuluvat vähintään:

- ilmoitusten hakuvastaus
- ilmoitustoimenpiteen kirjaamisen request
- henkilö
- organisaatio
- sijainti ja sen alityypit
- otsikko
- toimenpidekuittaus
- ilmoitusten haku- ja kirjaamisoperaatioiden request- ja response-esimerkit

V2:n esimerkit validoidaan vastaavia skeemoja vasten ennen hyväksymistä.

## 5. Skeemojen muunnossäännöt

RAML:n käyttämät `resources/api/`-hakemiston skeemat ovat edelleen runtime-validoinnin käytössä, eikä niitä muuteta tässä migraatiossa. V2:ta varten tarvittavat skeemat muunnetaan Draft-03-muodosta JSON Schema Draft 2020-12 -yhteensopivaan OAS 3.2.1 Schema Object -rakenteeseen.

Muunnoksessa tarkistetaan vähintään:

- property-kohtainen `required: true` muunnetaan parent-objektin `required`-listaksi
- vanhojen monityyppien ja nullabilityn tarkoitus säilytetään uudessa muodossa
- epäselvissä monityypeissä käytetään eksplisiittistä `anyOf`-rakennetta
- arrayn `items` ja mahdolliset tuple-rakenteet muunnetaan OAS:n tukemaan muotoon
- vanhat `file:`-viittaukset korvataan suhteellisilla `$ref`-viittauksilla
- vanhojen `id`-arvojen merkitys arvioidaan; niitä ei kopioida mekaanisesti
- `$id`-arvoja käytetään vain, jos valittu validatorin ja bundlaajan työkaluketju tarvitsee niitä
- `additionalProperties`, enumit, minimi- ja maksimirajat säilytetään, jos ne vastaavat edelleen runtime-kontraktia
- aikaleimojen formaatit verrataan runtime:n hyväksymiin muotoihin
- OAS-komponenttien ja skeemojen nimet ovat yksikäsitteisiä koko V2-kuvauksessa

Skeemojen `required`-listoja, nullabilityä ja muita rajoitteita ei päätetä pelkästään vanhan RAML:n perusteella. Ne verrataan runtime-koodiin, vanhoihin skeemoihin, esimerkkeihin ja toteutuneeseen API-käyttäytymiseen.

## 6. Toteutusjärjestys

### Vaihe 1: V2-rakenne ja entry-dokumentti

- Luo `resources/api-v2/`-hakemisto ja sen V2:n lähdetiedostot.
- Luo `openapi.yaml` entry-dokumentiksi.
- Vahvista ilmoitusten kuusi aktiivista runtime-reittiä.
- Pidä RAML ja sen käyttämät `resources/api/`-skeemat koskemattomina.

### Vaihe 2: Skeemojen ja viittausten migraatio

- Muunna ilmoitusten tarvitsemat Draft-03-skeemat JSON Schema Draft 2020-12 -yhteensopivaan muotoon.
- Tallenna skeemat JSON-tiedostoihin nimeämiskäytännöllä `*.schema.json`.
- Erottele kaikki uudelleenkäytettävät entityt omiin tiedostoihinsa.
- Erottele tarvittavat parametrit, responset ja esimerkit omiin tiedostoihinsa.
- Lisää kaikki viittaukset suhteellisina `$ref`-viittauksina.
- Varmista, ettei entry-dokumenttiin jää uudelleenkäytettäviä inline-määrittelyjä ilman perustelua.

### Vaihe 3: Runtime- ja esimerkkivastaavuus

- Vertaa OAS-reittejä ilmoitusten runtime-toteutukseen.
- Vertaa skeemojen kenttiä vanhoihin skeemoihin ja runtime:n tuottamiin rakenteisiin.
- Validoi request- ja response-esimerkit skeemoja vasten.
- Dokumentoi ratkaisemattomat erot, erityisesti parametrien, trailing slash -reitin ja long poll -käyttäytymisen osalta.

### Vaihe 4: OAS-validointi ja bundlaus

- Valitse OAS 3.2.1 -tukea tarjoava validatori ja bundlaaja.
- Suositeltu ensimmäinen vaihtoehto on Redocly CLI.
- Validoi YAML- ja JSON-syntaksin lisäksi OpenAPI-rakenne, path-parametrit, security-määritykset ja kaikki `$ref`-viittaukset.
- Bundlaa OAS väliaikaiseen tiedostoon.
- Validoi bundlattu dokumentti uudelleen.
- Älä vaihda OpenAPI-versiota hiljaisesti, jos työkaluketjun OAS 3.2.1 -tuki osoittautuu puutteelliseksi.

### Vaihe 5: Lokaali Swagger UI

- Lisää Swagger UI:n vaatima lokaalinen käynnistystapa.
- Tarjoile OAS-dokumentti ja kaikki sen ulkoiset `$ref`-tiedostot HTTP:n yli.
- Tarkista, että Swagger UI renderöi dokumentin ilman parseri- tai unresolved reference -virheitä.
- Tarkista reitit, parametrit, Basic Auth, request- ja response-skeemat sekä esimerkit.
- Rajaa Swagger UI:n V2-käyttö dokumentin renderöintiin.
- Älä kohdista `Try it out` -toimintoa testi- tai tuotantoympäristöön.

### Vaihe 6: Nykyisen dokumentaatiopolun regressiotarkistus

- Varmista, että RAML:n nykyinen HTML-generointi toimii ennallaan.
- Varmista, että vanhoja runtime-validoinnin skeemoja ei ole muutettu.
- Tarkista, ettei V2:n uusi Swagger UI -polku muuta vanhaa julkaisuprosessia.

## 7. Validointi ja hyväksymiskriteerit

V2:n ilmoitusten slice voidaan hyväksyä, kun:

- `resources/api-v2/openapi.yaml` on kelvollinen OpenAPI 3.2.1 -dokumentti
- kaikki ulkoiset `$ref`-viittaukset ratkeavat
- kaikki uudet skeemat ovat kelvollista JSONia ja noudattavat `*.schema.json`-nimeämiskäytäntöä
- skeemat ovat JSON Schema Draft 2020-12 -yhteensopivia OAS 3.2.1:n Schema Object -dialektin mukaisesti
- kaikki kuusi ilmoitusten runtime-reittiä on kuvattu
- trailing slash -PUT ei ole mukana OAS-kuvauksessa
- path- ja query-parametrit vastaavat hyväksyttyä runtime-käyttäytymistä
- request- ja response-esimerkit validoituvat skeemoja vasten
- Swagger UI näyttää dokumentin lokaalisti ilman parseri- tai unresolved reference -virheitä
- Swagger UI ei tee V2:ssa API-kutsuja testi- tai tuotantoympäristöön
- RAML:n nykyinen HTML-generointi ja julkaisuputki toimivat ennallaan
- vanhat runtime-validoinnin JSON Schema -tiedostot ovat muuttumattomia

## 8. Avoimet päätökset ja riskit

- Redocly CLI:n tai muun validatorin ja bundlaajan lopullinen versio sekä sen OAS 3.2.1 -tuki.
- Swagger UI:n OAS 3.2.1 -tuki ja mahdolliset työkalukohtaiset rajoitteet.
- `id`- ja `$id`-arvojen käyttö uusissa skeemoissa.
- Long poll- ja streaming-vastausten lopullinen OAS-kuvaus.
- API:n paikalliseen backend-palvelimeen kohdistuvan `Try it out` -testauksen toteutustapa myöhemmässä vaiheessa.
- OAS-kuvauksen mahdollinen myöhempi käyttö runtime-validoinnin tai testidatan lähteenä.

## 9. Rajaukset

- Muita endpoint-ryhmiä kuin ilmoitusten API:a ei tässä versiossa siirretä.
- RAML:n käyttämiin `resources/api/`-hakemiston skeemoihin ei tehdä muutoksia.
- Swagger UI:n interaktiivisia API-kutsuja ei toteuteta.
- Long poll- ja streaming-käyttäytymisen toiminnallista testausta ei toteuteta.
- RAML:n korvaamista OAS:lla ei tehdä tässä versiossa.
