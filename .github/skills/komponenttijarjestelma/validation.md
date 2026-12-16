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

- Dev app: `http://localhost:3000/`. Authentication comes from `OAM_*` headers, so set them with `page.context().setExtraHTTPHeaders({...})` before navigating (e.g. `OAM_REMOTE_USER: jvh`, `OAM_GROUPS: Jarjestelmavastaava`, `OAM_ORGANIZATION: Liikennevirasto` and the name, email and phone headers). Just opening the page shows "Todennusvirhe".
- Review page: Hallinta → Työkalut tab → "UI-komponenttien tarkastelu". A direct hash URL does not work; click through the tabs (`.tabs-taso1`, `.tabs-taso2`). Inside the page, "Sivusimulaattori" and the example selector (`data-cy=ui-simulaattori-esimerkki`) render the EDN examples.
- CSS is served from `http://localhost:3001/css/application.css`. `npm run build-css` updates it, but the browser may use its cache. Reopen the browser session if styles do not update.
- Measure the gap with numbers, not by eye: `getBoundingClientRect().top - previous.bottom` must equal the token value (`:pieni` 8 px, `:keski` 16 px, `:suuri` 24 px).
- Check the normal, empty, loading, error and narrow states as needed, and long texts.
- `scrollWidth === viewport` proves only the absence of horizontal scrolling, not the position, width or line wrapping of a screenshot replica. When a pilot replicates a production view, take the same `getBoundingClientRect` measurements from production and the pilot for stable `data-cy` anchors and the visible input elements of controls.
- If two controls are on the same row in production, the difference of their vertical centers is at most 4 px in the pilot too. Use a named `:leveys` value; for the fit-content case use `:leveys :sisalto`, not free CSS or a pixel value.
- A change in control size or in the row layout matching production is not an "approved normalization" without its own justified approval. Do not accept a replica merely because it works functionally or does not overflow.
- Also compare the typographic hierarchy: `font-size`, `font-weight` and `line-height` for the main heading, subheading and a control's label.
- Compare group DOM boundaries: one production edge card is one pilot card; five production summary blocks must not be replaced by a single surface.
- Compare the border and background color of highlighted status blocks and the inner block's direct parent. A missing green/red status border is not an approved normalization.
- Count icons by context: button, link, info box and header state. Check both the class and the count against production; icon area width alone is not enough.
- Compare the controls' direct row/stack position; `scrollWidth === viewport` does not prove this.

Smallest reusable control measurement:

```js
const centerY = element => {
  const rect = element.getBoundingClientRect();
  return rect.y + rect.height / 2;
};
const diff = Math.abs(centerY(firstControl) - centerY(secondControl));
if (diff > 4) throw new Error(`Controls are not on the same row: ${diff}px`);
```

- Clean up temporary files and servers at the end.

## Done when (browser measurements)

- The rect and computed-style measurements of the visual reference's header, group and status blocks are recorded.
