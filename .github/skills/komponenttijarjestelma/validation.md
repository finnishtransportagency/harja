# Validation and browser validation

Read before declaring a change done.

Run the smallest sufficient set:

```
lein design komponentit :id <id>        # registry contents
lein test :only harja.ui.perus.valit-test
lein test harja.ui.perus-test harja.ui.perus.rekisteri-test harja.ui.perus.asetusvalidointi-test harja.ui.perus.komponenttisopimus-test harja.ui.perus.simulaattori-test harja.ui.perus.esimerkkisivut-test harja.ui.perus.bootstrap-luokat-test
npm run build-css                          # when LESS changed
lein compile-dev                           # when CLJS changed
```

Structure tests cover only the hiccup on the cljc side. CLJS previews and CSS behavior are validated in the browser with Playwright (`playwright-cli`).

## Browser validation

- Dev app: `http://localhost:3000/`. Authentication comes from `OAM_*` headers: set them with `page.context().setExtraHTTPHeaders({...})` before navigating (e.g. `OAM_REMOTE_USER: jvh`, `OAM_GROUPS: Jarjestelmavastaava`, `OAM_ORGANIZATION: Liikennevirasto` plus the name, email and phone headers). Without them the page shows "Todennusvirhe".
- Review page: Hallinta → Työkalut → "UI-komponenttien tarkastelu". Click through the tabs (`.tabs-taso1`, `.tabs-taso2`); a direct hash URL does not work. "Sivusimulaattori" and its example selector (`data-cy=ui-simulaattori-esimerkki`) render the EDN examples.
- CSS comes from `http://localhost:3001/css/application.css`. If styles do not update after `npm run build-css`, reopen the browser session (cache).
- Measure with numbers, not by eye: `getBoundingClientRect().top - previous.bottom` must equal the token (`:pieni` 8 px, `:keski` 16 px, `:suuri` 24 px).
- Check the normal, empty, loading, error and narrow states as relevant, and long texts. `scrollWidth === viewport` only proves there is no horizontal scrolling.
- Clean up temporary files and servers at the end.

When a pilot replicates a production view, also follow [replication-acceptance.md](replication-acceptance.md).

## Done when (browser measurements)

- The rect and computed-style measurements of the visual reference's header, group and status blocks are recorded.
