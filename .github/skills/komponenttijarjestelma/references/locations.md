# Locations

Read when looking for component system files.

| Part | Location |
| --- | --- |
| Shared components | `src/cljc/harja/ui/perus/<group>/<component>.cljc`; facade `src/cljc/harja/ui/perus.cljc` |
| Shared setting-value vocabulary | `src/cljc/harja/ui/perus/sanasto.cljc`, `dev-resources/less/komponentit/sanasto.less` |
| Registry (data, integrity check, field rules in the ns docstring) | `src/cljc/harja/ui/perus/rekisteri.cljc`; print with `lein design komponentit` |
| Settings validation engine (derived from the registry; components and simulator) | `src/cljc/harja/ui/perus/asetusvalidointi.cljc` |
| Simulator (EDN tree validation) | `src/cljc/harja/ui/perus/simulaattori.cljc` |
| Example pages (EDN) and their guide | `src/cljc/harja/ui/perus/esimerkkisivut/*.edn`, `esimerkkisivut/README.md` |
| Contract and review gate | `src/cljc/harja/ui/perus/README.md` |
| Review page and previews | `src/cljs/harja/views/hallinta/tyokalut/ui_komponenttien_tarkastelu/*.cljs` |
| Styles | `dev-resources/less/komponentit/` |
| Tests | `test/cljc/harja/ui/perus_test.cljc`, `test/cljc/harja/ui/perus/*_test.cljc`, `test/clj/harja/ui/perus/*_test.clj` |
