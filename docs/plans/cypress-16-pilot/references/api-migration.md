# Removed API replacements for the pilot

Snapshot: 2026-11-16. Sources: S1, S2, S8 in [source register](README.md#source-register). Migrate selected specs and their loaded helpers first; do not introduce a suite-wide compatibility shim.

## `cy.exec()` to named `cy.task()`

Execution moves from browser-side command declarations into the Node configuration process registered by `setupNodeEvents`. Existing Harja registration delegates to `cypress/plugins/index.js`; extend that path instead of creating competing plugin wiring.

| Concern | Required contract |
| --- | --- |
| Task names | Finnish, purpose-specific names following repository conventions; identify operations rather than accepting arbitrary terminal commands. |
| Arguments | Serializable structured data. Validate the expected input shape and allowed database target before executing anything. |
| Database access | Default: host `psql -h localhost -U harja harja` to `harjadb`'s published port (the route all current helpers actually use on this host). With `tietokantaKontti` set: unchanged `docker exec <container>` route after name validation. Select explicitly from configuration; no Docker probing and no fallback between routes; a failing route fails the task. |
| Process invocation | Use `execFileSync` or equivalent argument-array invocation, not shell concatenation. Invoking a process in a task still requires its executable inside that process's environment. |
| SQL | Argument arrays solve shell quoting, not SQL injection. Keep SQL fixed where possible; validate/parameterize dynamic data using the existing database approach. For `psql`, fail on SQL errors with `ON_ERROR_STOP=1`. |
| Return | Return the needed serializable data or `null`; `undefined` fails. Return/await a Promise if asynchronous. |
| Errors | Reject/throw on failure with actionable, non-sensitive context. Do not suppress errors or return success-shaped empty data. |
| Result migration | Old consumers use `stdout` and sometimes `code`; decide a small explicit task result/value and update consumers together. `code → exitCode` alone cannot fix removal of the command. Pilot decision: `alustaKanta` and `siivoaSanktiotKannasta` read no `stdout`/`code`, so their tasks resolve `null` on success and reject on failure. The only pilot-path consumer, `terminaaliKomento` (`docker ps` output and `code`), is replaced by Node-side target resolution rather than mapped to a new result shape. Non-pilot `stdout` consumers (for example YHA number reads in `commands.js`) define their result shape in phase 4. |
| Timing | Default `taskTimeout` is 60 seconds. A timeout does not prove a database operation was cancelled: inspect state before retrying a mutating task. |
| Type declarations | Update `cypress/support/index.d.ts` if custom command signatures change; preserve chainability and return types. |

Harja's existing `terminaaliKomento` probes `/usr/local/bin/docker`, inspects `harjadb`, and otherwise selects direct `psql`; on the pilot host that path does not exist, so direct `psql` is what runs. Replace the pilot helpers' dependence on that shell prefix with purpose-specific tasks. Preserve the complete `alustaKanta` setup and sanctions cleanup operations; uncalled POT/bonus/other cleanup paths can wait until phase 4. Docker access (worktree route only) is for an already running user-managed database; never start/build a container from a task.

Tasks are one-shot operations, not retrying queries. Do not rely on `.should()` to rerun database mutations. Complete setup before navigation and verify the resulting application state.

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
| Third-party plugin reads | Upgrade only plugins actually present/used. Known skill minimums: `@cypress/grep` 6, `@cypress/code-coverage` 4, `cypress-mailpit` 2. Recheck their option transport. |

In Harja, `tietokantaKontti` has a safety check against accidentally operating on the default database when `baseUrl` uses a non-default port. The pilot can consume the existing input in Node configuration (`config.env`) and perform routing/validation in tasks, removing the need for a browser read at all. Preserve the input, guard, container-name validation, and intended target consistently for setup and cleanup. Do not simply rename the getter or publish the database configuration to the browser unnecessarily.
