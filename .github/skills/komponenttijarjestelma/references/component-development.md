# Component development

Read when adding a new shared component or changing its API.

The order is mandatory. Do not start with the implementation.

1. **Identify the use site.** Which view, what is the data's canonical source, what are the normal, loading, empty and error states, what accessibility requirements apply. Find current usage (`grep`) and check the registry (`lein design komponentit :ryhma lomakkeet`). Do not make a component just for abstraction or before a second real use site proves the need.
2. **Lock the API and DOM contract.** Arguments and defaults, callbacks, roles, focus, `data-cy` anchors, allowed exceptions. Keep the API small and unchanged if the component is already in use. Do not bind the use site to the component's inner DOM structure or CSS classes.
3. **Add the registry entry** (`rekisteri.cljc`): `:id`, `:ryhma`, `:nimi`, `:kuvaus`, `:funktio`, `:asetukset`, `:slotit`, `:tilat`, `:sallitut-vanhemmat`, `:sanastot`, `:suositus`, `:korvaa`, `:bootstrap-tila`. When a layout component gets a new typical child, add the layout component's id to the child's `:sallitut-vanhemmat` set. Add `:sanastot` when the public API uses a shared value vocabulary.
4. **Add a preview to the review page** in the group's file: `(register! :id {:esikatselu ... :renderoi ...})`. Each id appears in a `register!` call exactly once. The card must show the purpose, public API, normal state and edge states, implementation status, and root and child anchors.
5. **Write a narrow regression test before wide use** (`perus_test.cljc`): rendering, normal and edge states, callbacks, accessibility anchors, stable `data-cy`, invalid tokens (`asetusvalidointi/varmista!` throws). Verify that the test fails without the change.
6. **Implement** the component and LESS. Call `(asetusvalidointi/varmista! :id asetukset)` at the start of the component; do not write your own `:pre` checks for settings, describe the rules in the registry's `:asetukset` description (`:tyyppi`, `:pakollinen?`, `:pakollinen-kun`, `:ei-tyhja?`, `:sanasto`). Styles come from Väylä tokens (`colors.less`, `typography.less`, `@ui-vali-*`) in rem units.
7. **Validate** ([validation.md](validation.md)).

## Naming and API contract

- Finnish, hyphen-based and flat naming (`ui-kortti-otsikko`). No BEM naming (`__`, `--`).
- Settings of a new entry (`:suositus :uuteen-ui`): `:luokka` (not `:class`), `:disabled` (not `:disabled?`), `:vaihda-fn` (not `:valitse-fn`/`:valinta-fn`). A setting ending in `-fn` has type `:funktio` and one ending in `?` has type `:boolean`.
- The use site gives the component a stable `:id` when the component's API includes one. The component does not generate ids during rendering but derives the needed DOM connections from it.
- In a new component that has an `:id`, `:data-cy` defaults to `:id`. A component without `:id` gets `:data-cy` as a separate setting when needed. `:luokka` is added to the root element.
- A selection is passed to the callback exactly in the form the option was given.
- Tokens are named (`:pieni`, `:keski`, `:suuri`). Free CSS or pixel values are not passed as settings.
- Simulator EDN contains no hiccup or functions. `:ikoni` is given as a value of `sanasto.cljc`'s `:ikoni` vocabulary, and the renderer resolves the identifier to the existing `harja.ui.ikonit` component.
- The same `:ikoni` vocabulary applies to the button, link, `ikoni-ja-teksti` component and info box; the use site does not choose a CSS class or a string referring to a font icon.
- `merkki` uses a pill by default. A compact rectangular status mark is chosen with `:muoto :tunniste`. `kortti` places the mark at the right edge of the header by default, or with opt-in `:merkki-sijainti :otsikon-jalkeen`.
