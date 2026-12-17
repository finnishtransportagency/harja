# Design document validator guide

## Material

Start from the generated EDN catalog `resources/design-sopimus/katalogi.edn` and the ticket's brief.
The catalog contains only design-supported components and their design settings,
vocabularies and tokens. Production metadata is in the registry, not in the catalog.

Kirjoita dokumenttiin katalogin `formaattiversio`. Myös vanhempi dokumentin tai
vertailukatalogin versio hyväksytään, kun major-versio on sama ja versio on muotoa
`major.minor.patch` numeerisin osin.

The document's `sisaltotunniste` is an optional hint computed from the catalog contents
and is not included in the catalog file.
The current identifier is available in the `lein design ero` report field
`sisaltotunniste.nykyinen`. The old `julkaisuversio` is an optional informative
field, not a validation gate.

The design document and the catalog are in EDN format (format version 1.0.0); the CLI's
error report is JSON. `lein design katalogi` prints the catalog to stdout and
`lein design katalogi <path>` writes it to a file. `lein design generoi`
updates the catalog at `resources/design-sopimus/katalogi.edn`.

## Document

Write a UTF-8 encoded EDN file with `:formaattiversio` and `:puu`. The version is `"1.0.0"`; vocabulary values are keywords and texts are strings. Integers must be in the range -9007199254740991–9007199254740991 so that they stay the same in JavaScript too. A decimal number must be finite; its precision is determined by the floating-point representation:

```edn
{:formaattiversio "1.0.0"
 :puu [{:komponentti :pino
        :asetukset {:vali :keski}
        :lapset [{:komponentti :laatikko
                  :asetukset {:data-cy "esimerkki"}}]}]}
```

Use the registered settings and named values of components; do not give
free CSS measurements. Whether a `data-cy` anchor is mandatory is determined by the component's catalog description,
and the given identifier must follow the catalog's pattern. A numeric setting's `:arvot`,
`:kokonaisluku`, `:minimi` and `:maksimi` limit the allowed values when the fields are present in the description.
`:pakollinenKun` names a boolean setting; when it is true, the setting in question is mandatory.
Use the components exported to the catalog and values that follow their design setting descriptions.
The registry's production settings do not by themselves grant permission to use
settings in a design document. A missing token binding does not automatically forbid a vocabulary value.
The contract diff does not classify changes to production settings; they are checked from the registry
diff and the registry's contract test.

Syötekenttien arvot ja callbackit ovat renderöijän vastuulla, eivät design-dokumentin
asetuksia. `:checkbox`-komponentin `:tila-avain` on simulaattorin yhteisen tilan
avainsana, ei ulkoasusanaston arvo. Päivämääräkenttä ja tekstialue voivat käyttää
`:placeholder`- ja `:disabled?`-asetuksia.

Perusgridin `:euro`-sarake esittää numeroarvon euromuodossa, kun jokaisella
sarakkeella on numeerinen `:leveys`. Jos leveyksiä puuttuu, tuotantogridin
nykyinen skeeman käsittely voi näyttää arvon ilman euromuotoilua; kyse on
kirjatusta tuotantoriskistä. Design-dokumentissa sarakkeelle ei voi antaa omaa
formaattia tai ehdollista värikorostusta:

```edn
{:formaattiversio "1.0.0"
 :puu [{:komponentti :perusgrid
        :asetukset {:data-cy "kulut-grid"
                    :sarakkeet [{:nimi :summa :otsikko "Summa" :tyyppi :euro :leveys 1}]
                    :rivit [{:id 1 :summa 12.5}]}}]}
```

Katalogin perusgridin valinnainen `:anatomia` kuvaa otsikkorivin, datarivin ja
solun sekä viittaa sarakeasetuksiin ja katalogin tokeneihin. Käytä kuvausta
piirtämisen apuna, kun työkalu ei tunne perusgridiä. Anatomia on rajattu kuvaus,
ei täydellinen resepti kaikille gridin tiloille; tarkista ulkoasu esikatselusta.

Perusgrid ei tue `:vali`-asetusta; lasten välistyksen määrittää vanhempi,
esimerkiksi `:pino`. Perusgrid ja livi-pudotusvalikko ovat edelleen riippuvaisia
Bootstrapista.

Käytä katalogin `:tokenit`-osassa olevia nimettyjä tokeneita ja komponenttien
sanastoarvoja kovakoodattujen CSS-arvojen sijaan. Kattavuudesta puuttuvat vielä
useimpien värien semanttiset sidonnat, fonttikokoja kuvaavat tokenit sekä erilliset
padding-tokenit; nykyistä väliasteikkoa käytetään nimetyille sisennyksille. Nämä
puutteet kuuluvat tokenikattavuuden jatkotyöhön, eivät vapaisiin CSS-arvoihin.

Muokkausgridin rivin `id` on pakollinen numero. Toistuvasta tunnisteesta, samanlaisista
päällekkäisistä sarakkeista ja tunnistesarakkeen tyyppiristiriidasta annetaan varoitus.
Toistuvan tunnisteen vuoksi rivi voi jäädä pois muokkausgridin esikatselusta.
Ristiriitaiset sarakkeet ja muiden kenttien virheelliset arvot ovat virheitä.

A dropdown's `:valinnat` is a vector whose items are strings or maps
`{:arvo :tunnus :nimi "Nimi"}`. The map's `:arvo` can also be a string or a number.
`:valinta` has the same form as an item of the selection vector; the validator does not check that it
belongs to the vector. Only `:data-cy` is allowed in the `:optiot` map; state and callbacks are the renderer's
responsibility. The catalog type `:yksi-naista` lists the alternative item types in the `:vaihtoehdot` vector.

## Validation and fixing errors

Run for a file:

```bash
lein design validoi path/design.edn
```

You can also pass the EDN text via stdin:

```bash
cat path/design.edn | lein design validoi -
```

Kelvollinen dokumentti tulostaa stderr-virtaan `OK`-kuittauksen ja palauttaa poistumiskoodin `0`.
JSON-tulos sisältää erilliset `virheet`- ja `varoitukset`-listat. Varoitus ei estä
esikatselua tai vientiä, mutta se kertoo mahdollisesta ulkoasu- tai ajonaikaisesta
poikkeamasta; tarkista varoituksen viesti ja polku. Virhe estää dokumentin käytön.
Esimerkiksi yli 9 000:n sivukoko, toistuva rivitunniste ja turvallinen varattu
perusgridin sarakenimi aiheuttavat varoituksen. Vapaata CSS-luokkaa ei hyväksytä.
An invalid document returns exit code `1`. The output has one line per error:
`code path message Korjaus: instruction`. Use the code and the document path (e.g. `/puu/0/asetukset/vali`)
to locate the error, fix it as instructed and run the command again. An EDN syntax error and a forbidden value are reported with a machine-readable error code; the exact code is determined by the implementation.
A missing file or incorrect usage returns exit code `2`.

The old `julkaisuversio` no longer causes the `tuntematon-julkaisuversio` error,
and changing the field or the content identifier does not fix content errors. Compare
the old export to the current contract with the diff command described below, fix the errors
reported by the validator and run validation again.

Old JSON documents or catalogs are not supported; they are rejected with a clear error. The CLI's machine-readable error report stays JSON. Validation is done with a runtime validator; JSON Schema is not in use.
The command does not write the input file or call the design contract generator.
`lein design generoi --tarkista` checks only the generator's outputs, not this document.

## Updating an old design

By default update the design to the latest contract; do not ask for maintenance of an old runtime version. Preserve the purpose, texts, child order and `data-cy` anchors;
justify structural changes and also report unresolved decisions.

1. Obtain the old export that belongs to the document separately, for example
   `git show <ref>:<EDN-catalog-path>`. The diff command does not
   use Git itself. Export the current contract with `lein design katalogi`
   or into a file with `lein design katalogi current-catalog.edn`.
2. Run `lein design ero design.edn old-catalog.edn`. `erot`
   describes the whole catalog, `havainnot` the document's paths and effects. Check
   the comparison constraints and the identifier link before interpreting historical effects. An old full EDN catalog and a catalog containing a stored content identifier
   are rejected with the error `vaara-formaatti`; use the slimmed catalog.
   A compatible addition does not require changing the document.
3. If the snapshot is missing, run `lein design ero design.edn`: you get the
   current diagnostics, not the history. If a replacement is ambiguous, ask for
   a decision; do not remove content silently or choose the nearest token. An unknown
   format must not be interpreted as current merely by changing the version: obtain a
   description of the format and the required conversion before continuing.
4. Fix the document, record the justifications and unresolved items, validate
   with the normal CLI and check the same EDN document in a fresh Page simulator.

## Preview and approval

1. In Harja, open **Hallinta → Työkalut → UI-komponenttien tarkastelu → Sivusimulaattori**.
2. Paste the same EDN document, found valid by the CLI, into the Page simulator's input field.
3. Verify from the validation panel that there are no errors, and check the rendered preview.
4. Save the command output, exit code and preview state to the approval path.

Before making changes to component support or other changes that affect classification,
repeat the original input with the command and record the runtime validator's `koodi` and `polku`.
If the original input is missing, the change is not made; first obtain a reproducible input.
