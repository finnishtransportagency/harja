# Spacing rule (mandatory)

Read when adding or changing a container or layout component or a LESS file.

Components do not own their outer edges. The parent owns the space between its children with the `gap` property and a named token (`:pieni`, `:keski`, `:suuri`; LESS: `@ui-vali-*`). The same principle applies to MUI `Stack`, Chakra `VStack` and Every Layout's `Stack`.

- A component's root element sets no `margin-top`, `margin-bottom` or `margin` other than `0` or `auto`. Horizontal centering (`margin-inline: auto`) is allowed.
- A container that places children owns the space between them. The inner content wrapper too (`.ui-osio-sisalto`, `.ui-kortti-sisalto`) is `display: flex; flex-direction: column` and has a `gap`.
- If children touch each other, fix the parent's gap. Do not add a margin to the child, spacer CSS, a `* + *` selector or a `:margin` setting to the API.
- Space at the top and bottom of a page is the parent's padding, not margin.
- Do not wrap optional content in an empty wrapper. A gap also creates space around an empty child.
- Legacy components and raw `<p>` elements bring their own global margins on top of the gap. Do not fix them at this stage. Use `div` elements or components in previews and examples and report the legacy margin to the user.
- Enforcement: `lein test :only harja.ui.perus.valit-test`. A new container component is not done until the gap between siblings has been measured in the browser (`getBoundingClientRect`: gap = token).
