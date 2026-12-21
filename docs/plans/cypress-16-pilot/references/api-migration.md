# Removed API replacements for the pilot

Snapshot: 2026-11-16; Harja task contract revalidated 2026-12-17.

Sources: S1, S2, S8 in [source register](README.md#source-register). Migrate selected specs and their loaded helpers first; do not introduce a suite-wide compatibility shim.

## `cy.exec()` to named `cy.task()`

Execution moves from browser-side command declarations into the Node configuration process registered by `setupNodeEvents`. Existing Harja registration delegates to `cypress/plugins/index.js`; extend that path instead of creating competing plugin wiring.

| Concern | Required contract |
| --- | --- |
| Task names | Finnish, purpose-specific names following repository conventions; identify operations rather than accepting arbitrary terminal commands. |
| Arguments | Serializable structured data. Validate the expected input shape and allowed database target before executing anything. |
| Database access | Both tasks use the same explicitly confirmed host `psql` endpoint on `localhost:5432`, user/database `harja`. No Docker discovery or automatic fallback. Current source has no `tietokantaKontti` routing; do not recreate it. Require fresh target/write permission before either operation. |
| Process invocation | Use `execFileSync` or equivalent argument-array invocation, not shell concatenation. Invoking a process in a task still requires its executable inside that process's environment. |
| SQL | Argument arrays solve shell quoting, not SQL injection. Keep SQL fixed where possible; validate/parameterize dynamic data using the existing database approach. For `psql`, fail on SQL errors with `ON_ERROR_STOP=1`. |
| Return | Return the needed serializable data or `null`; `undefined` fails. Return/await a Promise if asynchronous. |
| Errors | Reject/throw on failure with actionable, non-sensitive context. Do not suppress errors or return success-shaped empty data. |
| Result migration | The task contract below replaces pilot process results with `null` after complete success. Remove discovery's `stdout`/`code` consumer from pilot paths; do not rename it to `exitCode`. Uncalled legacy helpers remain deferred, with their existing consumers intact. |
| Timing | Default `taskTimeout` is 60 seconds. A timeout does not prove a database operation was cancelled: inspect state before retrying a mutating task. |
| Type declarations | Update `cypress/support/index.d.ts` if custom command signatures change; preserve chainability and return types. |

Harja's existing `terminaaliKomento` probes `/usr/local/bin/docker`, inspects `harjadb`, and otherwise selects direct `psql`; the runner rejects `/usr/local/bin/docker`. Replace the pilot helpers' dependence on shell prefixes with purpose-specific tasks. Current setup and sanctions cleanup share this discovery helper.

Tasks are one-shot operations, not retrying queries. Do not rely on `.should()` to rerun database mutations. Complete setup before navigation and verify the resulting application state.

## Pilot task contract

This specifies future implementation, not tasks already registered. Tasks accept structured operation arguments, never SQL or shell commands supplied by specs; no database target is published to the browser. Preserve current attachment setup, upload assertions, cleanup order, and unit-price cleanup when migrating.

| Browser helper → Node task | Structured input | Completion/result |
| --- | --- | --- |
| `alustaKanta(urakkaNimi)` → `alustaKanta` | `{ urakkaNimi }`: non-empty validated name limited to the agreed pilot contracts | Execute all 16 current SQL steps in original order, including unit-price cleanup. Resolve `null` only after all succeed. Throw/reject on the first failure; do not report partial completion as success. |
| `siivoaSanktiotKannasta(kohde, perustelu = null)` → `siivoaSanktiotKannasta` | `{ kohde, perustelu }`: validate the effective non-empty selector; preserve existing preference for `kohde`, otherwise `perustelu` | Execute three deletions in order: matching direct sanctions, matching `laatupoikkeama_liite` links, then matching `laatupoikkeama` rows. Resolve `null` only after all succeed; throw/reject on failure. |

Helpers return the `cy.task(...)` chain; current callers only need completion and continue their existing navigation/assertions. No caller receives a fake `{ stdout, code }` result. Existing `alustaKanta` callbacks merely log process results; replace them with Node-side operation/step diagnostics that do not disclose SQL values or credentials. Non-pilot YHA-number readers in `commands.js` still require a separately defined data-result contract in phase 4, not a generic executor now.

Use the same fixed, user-confirmed target for setup and cleanup. Validate effective configuration before a write; a non-empty legacy `CYPRESS_tietokantaKontti` must stop the pilot with an explanation, since current baseline code ignores it: `tietokantaKontti` is not a safety guard. Require the agreed base URL and endpoint before baseline. An alternate base URL, database, or instance/container routing requires a separate target decision, not a new pilot feature; do not infer database identity from the application's port alone.

Argument-array process calls must propagate missing-client, connection, and SQL errors. `ON_ERROR_STOP=1` is required. The operations are not assumed atomic: earlier SQL steps may have committed when a later step fails. Record the failed step and request user inspection/reset before another run; do not silently retry.

## `Cypress.env()` decision tree

1. Identify the key's source, readers, writes, lifetime, and sensitivity.
2. For secrets, keep configuration in `env` or Node-side secret sources and request only needed keys with asynchronous `cy.env([...])` inside a test/hook.
3. For public browser-safe configuration, use top-level `expose` and synchronous `Cypress.expose(key)`. Never copy the whole environment into it.
4. Update every producer: config, CLI, CI variables, suite overrides, custom helpers, and plugin inputs.
5. If a synchronous helper needs a secret, make the operation chainable and use it within the callback; do not export a module-global secret or pretend the command returns a plain value.

Illustrative public-value shape, not a classification of Harja's database settings:

```js
const { defineConfig } = require('cypress')

module.exports = defineConfig({
  expose: { pilottitila: true },
})
```

```js
const pilottitila = Cypress.expose('pilottitila')
```

Illustrative sensitive-value access:

```js
cy.env(['salasana']).then(({ salasana }) => {
  cy.get('[data-cy=salasana]').type(salasana, { log: false })
})
```

Ensure the value exists without printing it. `cy.env()` is read-only, yields an object, and an undefined key yields `undefined`. It cannot run at module scope or outside a running test/hook. Its default lookup timeout is 4000 ms, independent of `defaultCommandTimeout`.

The yielded object is not automatically redacted. Avoid direct assertions, `.its()`, logs, or failure messages containing its secret values. `log: false` on an action does not guarantee every surrounding error is safe.

## Producers and runtime state

| Old input/use | Cypress 16 migration |
| --- | --- |
| Public `--env key=value` | `--expose key=value` |
| Custom public `CYPRESS_key` | Does not automatically populate `expose`. Prefer `--expose`, or explicitly map only the reviewed key from `config.env` before plugin registration and return config. |
| Standard `CYPRESS_VIDEO` / `CYPRESS_BASE_URL` | Cypress configuration overrides, not custom public values; do not mechanically convert these into `expose`. |
| Per-test/per-suite `env` | `expose` for public values; redesign sensitive access instead of publishing secrets. |
| `Cypress.env(key, value)` for test state | Alias/local chain for per-test state. If Node task state is necessary, make lifecycle/reset explicit; task state is not readable through `cy.env()`. |
| Cross-origin secret reads | Read only required keys inside the `cy.origin()` callback; do not pass an entire environment object. |
| Third-party plugin reads | Upgrade only plugins actually present/used. Known minimums (S8): `@cypress/grep` 6, `@cypress/code-coverage` 4, `cypress-mailpit` 2. Recheck their option transport. |

No `Cypress.env()` read remains in the current scanned pilot paths. The guidance above remains useful for APIs found during later expansion, but is not a requirement to add a new public/secret setting to this pilot.
