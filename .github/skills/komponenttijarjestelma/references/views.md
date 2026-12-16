# Views, layout and example pages

Read when building a view or an example page from shared components.

## Start here

| Use case | Start with this structure |
| --- | --- |
| Page | `sailio` → `osio` → `pino`, `vaaka`, `ruudukko` or `kortti` |
| Form | `lomake` → `kenttaryhma` → registered input → `toimintoryhma` |
| Filtering and listing | `suodatinrivi` → inputs → `perusgrid` |
| Data content | `kortti` + `tietolista` |
| Feedback | `tilaviesti`; implement flash notifications through the `viesti` API |

1. Fetch the contract: `lein design komponentit :id <id>` or `:ryhma <group>`. A filtered query returns only matching components; the full component and example catalog is fetched without filters. Read at least `:suositus`, `:asetukset`, `:slotit`, `:sallitut-vanhemmat`, `:tilat`, `:sanastot` and `:bootstrap-tila`. Do not infer the API from a component's styles or an old use site.
2. `:uuteen-ui` is an allowed starting point. `:kaytossa` requires a known use case, `:ei-suositusta` requires a justified exception, and `:vanha` is not the default for a new view.
3. Pick the closest EDN example from `src/cljc/harja/ui/perus/esimerkkisivut/` and keep its structure, parent relations and `data-cy` anchor pattern. EDN is the simulator's data structure, not production view source: translate it into `[ui/component settings children]` calls following the registry API. If a component or combination is missing, add the contract to the registry first. Do not replace missing structure with view-specific CSS.

## Choosing a layout

Choose the layout by purpose first; add structure only when needed.

- `pino`: children stacked vertically. The default for a single content flow.
- `vaaka`: content that belongs on one row, for example buttons and short facts.
- `ruudukko`: similar items in columns, for example cards. For permanently single-column content use `pino`. Supports 7/5, 5/7, 2/1 and 1/4 splits; 1/4 is a narrow sidebar plus content, 2/1 is a small controlled asymmetry for a title and action row, not a free column width.
- `osio`: a titled area that owns the gap between its children. Do not add a `pino` under it just for spacing; `pino` is needed only to delimit an independent subgroup.
- `sailio`: no gaps and no title, only limits width and inner edge (corresponds to a common UI framework's `Container`). The name `sivu` is not used because `:sivu` is the simulator component tree's technical root parent.

Common combinations: page body `sailio` → `osio`; several sections `sailio` → `pino` → `osio` components; action row `vaaka`; card group `ruudukko` → `kortti`. The review page's Layout playground asks for the purpose and produces a copyable structure.

## Using components (views and example pages)

- Do not add direct Bootstrap markup to new view code: `.row`, `.col-*`, `.form-group`, `.panel`, `.dropdown`, `.dropdown-menu`. Also no view-specific CSS to control a component's inner structure and no margins to create space between children.
- If no suitable component exists, first make a small shared component and its review card. The new component's inner implementation may temporarily use the old implementation if the API and DOM contract stay intact.
- Page structure: see "Choosing a layout". `kortti` sets no outer margin, so the gap comes from the surrounding `osio` or `pino`.
- Add a new example page as an EDN file (`esimerkkisivut/<snake_case>.edn`): `{:id ... :nimi ... :kuvaus ... :puu [...]}`. No functions, symbols or hiccup. Use only components that have the simulator's `:renderoi`. The closest existing example is a good starting point; keep its `:data-cy` anchor pattern.
- Examples are loaded by a compile-time macro. An EDN change does not trigger a Figwheel reload: touch `esimerkkisivut.cljc` or recompile.
