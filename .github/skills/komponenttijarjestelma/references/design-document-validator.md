# Design document validator guide

A design document is an EDN file that describes a view as a component tree. The validator checks it
against the component catalog, and the Page simulator previews it.

## Designer handover package

The source is the Harja repository. You need a JDK, Leiningen and Harja's dependencies
(the first run may download them). Validation takes about five seconds on a warm machine.

- Export the current catalog: `lein design katalogi <path.edn>`.
- List components: `lein design komponentit`. Renderer support alone does not guarantee design support; check support and allowed settings from the catalog.
- Example pages: [example pages README](../../../../src/cljc/harja/ui/perus/esimerkkisivut/README.md). Validate with `lein design validoi --esimerkki <page.edn>`.
- Design section: [component system README](../../../../src/cljc/harja/ui/perus/README.md).
- Appearance to the editor: `lein design vie <directory>` (needs a development instance and Cypress). See [komponenttivienti](../../../../tools/komponenttivienti/README.md).

If a component or setting is missing from the catalog, record the gap as follow-up work. Do not work
around the validator with free CSS values. The document has no responsive breakpoints; components handle them themselves.

### Generated files

`resources/design-sopimus/katalogi.edn` and `dev-resources/less/muuttujat/tokenit-generoitu.less`
are produced by `lein design generoi`. Re-run it after a relevant change or merge conflict
instead of editing the output by hand. `lein design generoi --tarkista` checks that the outputs are
up to date, and CI runs the same check in the test `repon-tuotokset-ovat-ajantasalla`. The catalog EDN
does not pass cljfmt, so do not format it.

### Known production risks

Design validation does not fix defects in production components:

- Perusgrid: paging can throw `Index out of bounds` when data or page size changes.
- Perusgrid: euro formatting is missing unless every column has a numeric `:leveys`.
- Perusgrid: certain reserved row keys and a page size over 9,000 produce a warning.
- Muokkausgrid: a repeated row `id` can drop rows from the preview.
- Numerokentta: the input regex and formatting of large or precise numbers can deviate.
- The accessible name of the hoitokausi filter button does not include the filter title.
- The narrow simulator view of the listing page can overflow horizontally.

## Document format

The document is UTF-8 EDN with `:formaattiversio` and `:puu`. The version is `"1.0.0"`.
Write the catalog's `formaattiversio` in it; an older version is also accepted when the major version matches.
Vocabulary values are keywords and texts are strings. Integers must be within
-9007199254740991–9007199254740991 and decimals must be finite.

```edn
{:formaattiversio "1.0.0"
 :puu [{:komponentti :pino
        :asetukset {:vali :keski}
        :lapset [{:komponentti :laatikko
                  :asetukset {:data-cy "esimerkki"}}]}]}
```

Rules:

- Use only catalog components and their settings and named values. A component's production settings alone do not permit using a setting.
- Use the tokens in the catalog's `:tokenit` section and vocabulary values instead of hard-coded CSS values. Semantic color bindings, font size tokens and padding tokens are still missing; that is follow-up work.
- Whether `data-cy` is mandatory, and its pattern, come from the component's catalog description.
- A numeric setting is limited by the description's `:arvot`, `:kokonaisluku`, `:minimi` and `:maksimi`. `:pakollinenKun` names a boolean setting; when it is true, the setting is mandatory.
- Input values and callbacks belong to the renderer, not the document. `:checkbox`'s `:tila-avain` is a key in the simulator's shared state. The date field and text area support `:placeholder` and `:disabled?`.
- A dropdown's `:valinnat` is a vector of strings or maps `{:arvo :tunnus :nimi "Name"}`. `:valinta` has the same form, but the validator does not check that it belongs to the vector. Only `:data-cy` is allowed in the `:optiot` map.
- Perusgrid does not support `:vali`; the parent, for example `:pino`, sets the spacing between children. A column cannot have its own format or conditional color. A `:euro` column shows the euro format when every column has a numeric `:leveys`. The catalog's `:anatomia` is a drawing aid, not a complete recipe.
- A muokkausgrid row `id` is a mandatory number. A repeated id, overlapping columns and an id column type conflict give a warning; conflicting columns and invalid values are errors.

The catalog and the document are EDN; the CLI's error report is JSON. `lein design katalogi` prints the catalog
to stdout and `lein design katalogi <path>` writes it to a file. The catalog contains only design-supported
components, their settings, vocabularies and tokens. Production metadata is in the registry.

The document's `sisaltotunniste` is an optional hint computed from the catalog contents. The current value is in the
`lein design ero` report field `sisaltotunniste.nykyinen`. The old `julkaisuversio` is informative only
and does not block validation.

## Validation

```bash
lein design validoi path/design.edn
cat path/design.edn | lein design validoi -
```

- Valid document: `OK` to stderr and exit code `0`.
- Invalid document: exit code `1` and one line per error in the form `code path message Korjaus: instruction`. Locate the error by the code and path (e.g. `/puu/0/asetukset/vali`), fix it and run again.
- Missing file or incorrect usage: exit code `2`.
- The JSON result has separate `virheet` and `varoitukset` lists. An error blocks use of the document. A warning does not block the preview but reports a possible appearance or runtime deviation.
- A free CSS class is not accepted. Old JSON documents and catalogs are rejected.
- The command does not write the input file or run the generator. `lein design generoi --tarkista` checks only the generated files.

### Lenient validation in the Page simulator

The CLI is strict: a document that uses a component without design support is rejected. The Page simulator
calls the validator with `{:tukematon :varoitus}`:

- A registry component without design support gives the warning `ei-design-tukea`.
- A legacy component (`:legacy-paatos :legacy`) gives no finding. Mark a component legacy when design support will not be added.
- A component outside the registry and an unknown setting are always errors.

## Updating an old design

By default update the design to the latest contract. Preserve the purpose, texts, child order and
`data-cy` anchors. Justify structural changes and report unresolved items.

1. Obtain the old catalog export of the document separately, e.g. `git show <ref>:<catalog-path>`. Export the current catalog with `lein design katalogi current.edn`.
2. Run `lein design ero design.edn old-catalog.edn`. The report's `erot` describes the whole catalog and `havainnot` the document's paths. A full old catalog and a catalog containing a stored content identifier are rejected with the error `vaara-formaatti`; use the slimmed catalog. A compatible addition does not require changing the document.
3. Without an old catalog, `lein design ero design.edn` gives only current findings, not history. If a replacement is ambiguous, ask for a decision; do not silently remove content or pick the nearest token. Do not treat an unknown format as current merely by changing the version.
4. Fix the document, record the justifications and open items, validate with the CLI and check in the Page simulator.

## Preview and approval

1. In Harja, open **Hallinta → Työkalut → UI-komponenttien tarkastelu → Sivusimulaattori**.
2. Paste the EDN that the CLI found valid into the input field.
3. Check from the validation panel that there are no errors, and check the preview.
4. Save the command output, exit code and preview state to the approval path.

Before a change to component support or anything affecting classification, repeat the original input with the command and
record the validator's `koodi` and `polku`. If the original input is missing, do not make the change; obtain a reproducible input first.
