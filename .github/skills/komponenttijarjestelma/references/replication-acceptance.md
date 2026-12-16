# Replication acceptance

Read when a pilot page replicates a production view. Take the same `getBoundingClientRect` and computed-style measurements from production and the pilot, in the same viewport, for stable `data-cy` anchors and the visible input elements of controls. Do not accept a replica merely because it works functionally or does not overflow; a change in control size or row layout is not an "approved normalization" without its own justified approval.

| Compare | Pass criterion |
| --- | --- |
| Controls on one row | Difference of vertical centers at most 4 px. Use a named `:leveys` value (`:leveys :sisalto` for fit-content), never free CSS or pixels |
| Typography | `font-size`, `font-weight`, `line-height` of the main heading, subheading and control label match |
| Group boundaries | One production edge card is one pilot card; five summary blocks are not merged into one surface |
| Status blocks | Border color, background color and the inner block's direct parent match; a missing green/red status border fails |
| Icons | Class and count per context (button, link, info box, header state) match; icon area width alone is not enough |
| Row/stack position | Controls' direct row or stack position matches |

```js
const centerY = element => {
  const rect = element.getBoundingClientRect();
  return rect.y + rect.height / 2;
};
const diff = Math.abs(centerY(firstControl) - centerY(secondControl));
if (diff > 4) throw new Error(`Controls are not on the same row: ${diff}px`);
```
