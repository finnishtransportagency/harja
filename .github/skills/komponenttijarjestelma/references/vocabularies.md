# Vocabularies and adding values

Read when a component needs a named visual value or when a vocabulary test fails. Vocabulary error messages point to the section "Add a value or vocabulary".

## Vocabularies and component exceptions

Shared visual values are defined once in CLJC and once in LESS. The use site gives a named value to the component's public API; it does not choose the vocabulary's CSS class or custom property itself.

The only source is [`sanasto.cljc`](../../../../src/cljc/harja/ui/perus/sanasto.cljc) (values, defaults, `:kuvaus`, `:omistaja`, `:less`, `:kanavat`). `:kanavat` holds as a set the custom properties written by the vocabulary's CSS classes; for renderer and legacy vocabularies the set is empty. Vocabulary use sites are visible in the Sanastot view and in the registry (`:sanastot`). Do not copy value lists into this document.

The owner tells where the vocabulary's meaning is decided: `:jaettu` is a general vocabulary that several components may use, whereas a vocabulary owned by a component id belongs only to that component's public API. `:legacy` is kept only for compatibility and gets no new use sites. Choose the component's own owner when the meaning of the values is not transferable to another component; use the shared owner only when the same meaning holds regardless of the component.

The use site passes the vocabulary to the public API, for example `(sanasto/luokat {:savy :savy} asetukset)` or `(sanasto/luokat {:leveys :leveys} asetukset)`.

- The class of a vocabulary with a default is also set by the default value. If `:oletus` is explicitly `nil`, a missing setting produces no class.
- The automatic guard against class name collisions does not prove the origin of dynamic LESS `mixin`, `each` and `:extend` constructs. Check such changes that affect vocabulary classes separately in review, including imports, call chains and named legacy exceptions; a green test result does not show complete coverage.
- A `:where(.ui-<component>)` rule is added to the component root in `kanavaeristys.less`; it sets all `:kanavat` of each bound vocabulary to `initial`. Zero specificity ensures that the own token class wins regardless of order. Inner wrappers are not reset: they inherit the component's own values. Also consider the component's inner channels and vocabularies used on inner elements. The current inheritance of the vocabulary-less `koodi` and `puu` components is preserved through other components too. For example `tietolista` does not reset the `--ui-vali` channel: its `:sisennys` sets the token directly on the row's `dt` and `dd` elements, from which their descendants inherit it. A new vocabulary binding requires a corresponding reset and test. For valueless use, define a CSS fallback when needed; the current default classes are preserved.
- Add `:sanastot` to the registry entry, for example `{:savy :savy}` or `{:leveys :leveys}`. The registry setting's `:arvot` and `:oletus` match the `sanasto.cljc` definition.
- The use site does not set classes such as `:luokka "ui-savy-info"`, `:luokka "ui-leveys-pieni"` or `:tyyli [:savy-info]`. `:luokka` is an extra class for the use site's other identity, not a workaround for vocabularies.
- If a component needs a recurring visual exception or a new named value, add it to the vocabulary before the use site. Steps: [Add a value or vocabulary](#add-a-value-or-vocabulary).
- Do not turn a single use site's exception into free CSS, a pixel value, a utility class or a component-specific map-shaped `:tyyli` list. An approved exception must be named, validated and shareable by all components that use it.

## Add a value or vocabulary

This is the only place that describes the steps for adding a new value or vocabulary. Vocabulary error messages point here.

First check [Vocabularies and component exceptions](#vocabularies-and-component-exceptions). A value is not added for a single use site; see [When not to add a value](#when-not-to-add-a-value).

### New value in an existing vocabulary

Example: the value `:muistutus` is added to the `:tekstityyli` vocabulary.

1. Add the value to the `:arvot` set in `src/cljc/harja/ui/perus/sanasto.cljc`. The value must be an ASCII keyword.

```clojure
:tekstityyli {:kuvaus "Tekstin tyyli: perus, alaotsikko tai muistutus."
              :omistaja :jaettu
              :less "sanasto.less"
              :kanavat #{"--ui-teksti-koko" "--ui-teksti-paino" "--ui-teksti-rivikorkeus"}
              :arvot #{:perus :alaotsikko :muistutus}
              :oletus :perus}
```

2. Add the corresponding LESS class to `dev-resources/less/komponentit/sanasto.less`. The class name is `.ui-<vocabulary>-<value>`. Use colors only as variables from `dev-resources/less/vayla/colors.less`.

```less
.ui-tekstityyli-muistutus {
  --ui-teksti-koko: 0.875rem;
  --ui-teksti-paino: 400;
  --ui-teksti-rivikorkeus: 1.25rem;
}
```

3. The registry is not changed. A registry entry refers to the vocabulary, not to individual values.

4. If a registry setting description lists vocabulary values, it must contain all of the vocabulary's values in `:arvo` form. Otherwise the description must not list values. The registry integrity test enforces this, so run it after adding a value.

5. Run `lein test :only harja.ui.perus.sanasto-less-test`. The test is red until the value and the LESS class match.

### New vocabulary

Example: a new vocabulary `:varjo` with the values `:ei`, `:kevyt` and `:syva`.

1. Add the vocabulary to the `sanastot` map in `src/cljc/harja/ui/perus/sanasto.cljc`. A component's own vocabulary name starts with the owner's component id and a hyphen, for example `:merkki-muoto`. A shared vocabulary's name describes the general meaning. Set `:oletus` and at least one value. For scales (small → large) give a `:jarjestys` vector and wrap the definition in the `asteikko` function, in which case `:arvot` is derived from it and the review page shows the values in the right order. Meaning and alignment vocabularies are derived from shared sets (`savyt`, `tasaukset`).

```clojure
:varjo {:kuvaus "Varjon syvyys kortilla."
        :omistaja :jaettu
        :less "sanasto.less"
        :kanavat #{"--ui-varjo"}
        :arvot #{:ei :kevyt :syva}
        :oletus :ei}
```

2. The LESS class prefix is derived from the name (`ui-<vocabulary>`), so it is not added separately. The exception is a legacy vocabulary, which has an `:etuliite` key.

3. Add a LESS class for each value to `dev-resources/less/komponentit/sanasto.less`. The class sets the custom property the component reads.

```less
.ui-varjo-ei {
  --ui-varjo: none;
}

.ui-varjo-kevyt {
  --ui-varjo: 0 1px 2px @gray150;
}

.ui-varjo-syva {
  --ui-varjo: 0 4px 8px @gray100;
}
```

4. Add `:sanastot {:varjo :varjo}` to the registry entry and use `(sanasto/luokat {:varjo :varjo} asetukset)` in the component.

5. Run `lein test :only harja.ui.perus.sanasto-less-test` and `lein test :only harja.ui.perus.sanasto-kaytto-test`. The review view's vocabulary cards are created from the same `sanastot` map, so the new vocabulary appears there without a separate change.

### When not to add a value

If a value is needed in only one use site, do not add it to the vocabulary. Apply the rule in [Vocabularies and component exceptions](#vocabularies-and-component-exceptions): an exception is named, validated and shareable by all components that use it.
