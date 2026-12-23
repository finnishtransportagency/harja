---
name: komponenttijarjestelma
description: Develop and correctly use Harja's component system (harja.ui.perus, component registry, UI component review page, Page simulator and example pages). Use whenever you add or change a shared component, a registry entry, an example page (.edn), a component's LESS file, or build a new view from shared components. Covers the spacing rule (gap, no outer margins), the API and DOM contract, the workflow and validation.
---

# Component system

Harja's new UI is built through the component registry (`harja.ui.perus`). The registry is the use site's source of truth: use the registered component's API, even if it is implemented in a legacy namespace. Do not use raw HTML or Bootstrap classes when a matching component exists. Permanent contract and review gate: [README](../../../src/cljc/harja/ui/perus/README.md).

## Hard rules

1. A component sets no outer margin (except `0` or `auto`). The parent owns the space between children with `gap` and a token: `:pieni`, `:keski` or `:suuri`.
2. Visual values are named vocabulary values. Never pass free CSS, pixel values or `:luokka` workarounds.
4. Domain state and backend calls belong to the view.
5. Do not combine component building, Bootstrap porting, CSS modernization and renaming in one change.
6. Do not add doo or PhantomJS tests.

## Workflow

Never start with the implementation. Details: [component-development.md](references/component-development.md).

1. Fetch the contract: `lein design komponentit :id <id>`.
   For the visual rendering as well: `lein design komponentit :id <id> --visuaali <dir>` (needs a prior `lein design vie <dir>`; see [tools/komponenttivienti/README.md](../../../tools/komponenttivienti/README.md)). The editor layer name equals the registry `:id`.
2. Pick the layout and the closest EDN example.
3. Lock the API and DOM contract.
4. Add the registry entry and review card.
5. Write a test that fails without the change.
6. Implement the component and LESS.
7. If the registry, vocabularies or tokens changed, run `lein design generoi` (regenerates `resources/design-sopimus/katalogi.edn` and `tokenit-generoitu.less`; never edit them by hand).
8. Validate with tests and in the browser.

## Read when needed

| When | Read |
| --- | --- |
| building a view or example page | [views.md](references/views.md) |
| adding container or LESS styles | [spacing-rule.md](references/spacing-rule.md) |
| needing a named value | [vocabularies.md](references/vocabularies.md) |
| looking for a file | [locations.md](references/locations.md) |
| validating | [validation.md](references/validation.md) |
| writing a design document | [design-document-validator.md](references/design-document-validator.md) |
| testing this skill | [pressure-tests.md](references/pressure-tests.md) |

## Done when

- API and `data-cy` anchors are in the registry, the review page and tests
- `lein design generoi --tarkista` passes (generated outputs are committed; CI fails on stale ones)
- `valit-test` passes and the browser path works in normal and edge states
- `:bootstrap-tila` is up to date and no Bootstrap use sites were changed

Finish by reporting what was done, what was left undone, and the next 1–3 steps.
