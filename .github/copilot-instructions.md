# Harja project instructions

## Language and scope

- Write new code identifiers, comments, and docstrings in Finnish. Keep established technical terms and names from libraries and external APIs.
- Follow the user's language in conversation. Keep summaries short and mention any relevant verification gaps.
- Look for a working example near the code you are changing. Reuse shared functions and components, and keep unrelated cleanup out of the change.

## Local development

- Use the setup instructions in [README.md](../README.md) and prefer commands that work on macOS and Linux.
- Leiningen owns Clojure dependencies and aliases in `project.clj` and `profiles.clj`. Figwheel Main builds ClojureScript using the configurations in `figwheel_conf/`. npm manages JavaScript dependencies and runs the Less build with `npm run build-css`. GitHub Actions workflows show the CI commands.
- Check the relevant script before running it if the task limits network or database access. Some setup scripts fetch dependencies or initialize a database.

## Clojure and ClojureScript

- Put standard-library and external namespaces first in `:require`, then leave a blank line before the Harja namespaces. Within a group, roughly order namespace names from shorter to longer. Related imports can form a separate group with a blank line and, when helpful, a short Finnish comment.
- Keep functions focused. Flatten deep nesting of `let`, conditionals, and callbacks. Keep related bindings together and put independent work at the same level. Extract a helper when it names a meaningful piece of work.
- Use destructuring and threading when they make the data flow easier to follow. Use names that explain the role of intermediate values.
- Give long Hiccup elements room to read. Break long attributes and option lists across lines, and use blank lines between distinct UI sections. Pull a substantial control or panel into a named component when it makes the view easier to scan.
- Follow nearby Tuck state and event patterns in views. Keep backend authorization checks in the service and follow the adjacent service's permission conventions.

## Debugging and tests

- Reproduce a bug when practical. Use the relevant logs, code, and data to trace the cause. Verify the affected behavior with the smallest suitable check within the requested scope.
- Prefer extending the existing test namespace. Use the existing `harja.testi` fixtures and seeded data when testing service and database behavior. Where a test system is needed, follow the nearby `jarjestelma-fixture` and `use-fixtures` pattern for component startup and cleanup.
- Keep `with-redefs` narrow when a dependency genuinely needs replacing. Prefer asserting returned results or persisted changes to maintaining test-only counters and atoms. Make sure database fixtures point to the local test database because some recreate it.
- Put Cypress tests under `cypress/e2e/`. Use stable `data-cy` selectors and wait for observable UI states or aliased network requests instead of adding fixed sleeps.

## UI and styles

- Use shared components and existing styles for common controls. Keep reusable styles in Less and avoid adding inline Hiccup styles for recurring layout or visual rules.
- Use the shared [color variables](../dev-resources/less/vayla/colors.less) and [typography](../dev-resources/less/vayla/typography.less). Prefer relative units for new text and spacing rules where they suit the surrounding layout.
- Preserve accessible labels, keyboard interaction, and visible focus when changing a control.

## Database

- Harja uses PostgreSQL with PostGIS and Flyway migrations under `tietokanta/src/main/resources/db/migration/`. Follow the [migration guide](../tietokanta/README.md) for numbering and repeatable migrations. Keep merged versioned migrations intact.
- Use Finnish SQL identifiers and match the conventions of related queries and tables. Preserve the relevant audit fields and use the actor and timestamps appropriate to the write path.

## Harja component system

When modifying or using shared components, read the [component system guide](skills/komponenttijarjestelma/SKILL.md).
The parent element determines the spacing between its children. 

Select the spacing value from the defined set so that the same component remains functional in other layouts as well.
