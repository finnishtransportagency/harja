# Cross-major changes for the direct jump

Snapshot: 2026-11-16; 16.3.0 (released 2026-11-10) was the latest release checked on 2026-11-16.

Sources: S1, S5, S6, S7, S8 in [source register](README.md#source-register). Apply only relevant changes, but inspect the entire loaded support/import path, not just selected test bodies.

## Versions 11–15

| Version | E2E-relevant change | Pilot action |
| --- | --- | --- |
| 11 | Guide changes primarily concern component mounting APIs | No component migration is indicated by the observed E2E configuration. Do not add a component toolchain. |
| 12 | `testIsolation` defaults to `true`: blank page, cookies and local/session storage cleared across origins before each test | Identify browser-state dependencies; the pilot's single exception is owned by the [Agreed pilot](../plan-cypress-16-migration.md#agreed-pilot-three-complete-specs). `false` is not identical to Cypress 10's partial cleanup. Per-test independence refactoring is deferred. |
| 12 | `experimentalSessionAndOrigin` removed; sessions/origins stable | Remove the flag if found. `cy.session()` restores browser storage, not DOM; explicitly visit afterwards. Database state is not reset by isolation/session commands. |
| 12 | `cy.server()`, `cy.route()`, `Cypress.Server.defaults`, cookie-preservation APIs removed | Use intercepts and validated sessions where relevant. Match method/URL explicitly; this is not a textual rename. |
| 12 | DOM aliases re-query; queries differ from one-shot commands | Avoid aliases whose selector ceases to match after an action. Use `.as(name, { type: 'static' })` only for intentionally static values, not stale DOM. Query overrides use `overwriteQuery`, not `overwrite`. |
| 12 | `.invoke()` may repeat and rejects Promise-returning functions | Keep queries side-effect free. Use `.then()` for a one-time Promise-returning operation. |
| 12 | Cypress commands inside `.should(callback)` throw | Keep callback assertions synchronous and side-effect free. Put Cypress commands outside or in `.then()` as appropriate; do not lose required retry behavior. |
| 12 | `.within()` requires one subject element | Narrow intentionally, or iterate each element with its own scope; do not select `.first()` merely to suppress a coverage failure. |
| 12 | `cy.request({ qs })` serialization changed; cookies default to hostname rather than superdomain | Check complex query parameters and explicitly intended cross-subdomain cookies if encountered. |
| 13 | `video` and `videoCompression` default to `false`; `videoUploadOnPasses` removed | Align recording/compression across all pilot runs (`video=false`). Enable video only if required for the intended workflow. |
| 13 | `cy.readFile()` becomes a retrying query | Review overrides and assumptions about one-shot filesystem reads. |
| 13 | `nodeVersion` config removed; Node event/result object changes | Remove obsolete option if found. Check custom run/spec reporters if introduced; current plugin is empty. |
| 14 | No default `document.domain` injection | A second origin, including another subdomain, requires `cy.origin()` for interaction. Origin includes scheme, hostname, and port. |
| 14 | `experimentalSkipDomainInjection` and `experimentalFetchPolyfill` removed | Remove if present. `injectDocumentDomain` is a deprecated escape hatch, not a migration strategy. |
| 14 | Old array-style browser launch event argument removed | Use `launchOptions.args` if a browser hook exists. `resourceType` intercept matching is deprecated. |
| 15 | `cy.exec()` result `code` becomes `exitCode` | For the direct jump to 16, replace the command with a task and define its result contract; do not spend a checkpoint migrating to the intermediate API. |
| 15 | Three-argument `cy.stub(object, method, replacement)` removed | Use `cy.stub(object, method).callsFake(replacement)`. |
| 15 | Webpack 4/custom preprocessor support and built-in shims reduced | Node-only code belongs in tasks/configuration, not browser support code. Do not install custom preprocessing unless the pilot actually needs it. |
| 15 | `Cypress.SelectorPlayground` replaced; Vite dev-server package ESM-only | Use `Cypress.ElementSelector` if found. ESM-only component tooling does not require converting Harja's existing CommonJS E2E config. |
| 15.17+ | Config module format selected using Node rules, without alternate-loader fallback | `.js` plus no `"type": "module"` remains CommonJS. Check real module scope if a config load error appears. |

## Cypress 16 required API/config review

| Removed/changed | Replacement or action |
| --- | --- |
| `Cypress.env()` | Sensitive: `cy.env(['key']).then(...)`. Public: `Cypress.expose('key')`. See [API migration](api-migration.md). |
| Test/suite `env` overrides | Public test configuration uses `expose`; never move secrets there. Top-level `env` still exists for sensitive configuration. |
| `allowCypressEnv` | Remove. No 15.x transition flag is needed for this direct-jump pilot. |
| `cy.exec()` and `execTimeout` | Named Node tasks and `taskTimeout`; propagate failures and return a serializable value or `null`. |
| `.end()` | Remove it; start a fresh `cy` chain when needed. |
| Runtime `Cypress.config()` writes to viewport dimensions or `blockHosts` | `cy.viewport()` for viewport changes; suite/test config for scoped host blocking. |
| `experimentalMemoryManagement` | Remove if `true`; replace explicit `false` with `manageBrowserMemory: false`. Default is now `true` for Chromium. |
| `experimentalFastVisibility` | Remove; modern visibility is default. Do not default back to deprecated `visibilityStrategy: 'legacy'`. |
| `experimentalSourceRewriting` | Remove. Only consider `removeSRIAttributes` for reproduced integrity-attribute failures. |
| Cookie and all-origin storage getters become queries | Direct `.should()` retries; `.then()` remains one-shot. Query overrides use `overwriteQuery`. Query timeout is `defaultCommandTimeout`. |
| Default typing delay drops from 10 ms to 0 | Assert resulting input values; diagnose rerenders/debounce. Do not globally restore delay as an unexplained workaround. |
| CoffeeScript Cypress files | Convert if found; none is indicated by the current JS E2E inventory. |
| Electron test browser deprecated | Explicit Chrome is the pilot browser; Electron does not exercise the native network path. |

Component minimums (Angular 21, Vite 8, Next.js 15.0.4) are only relevant if component testing is discovered; they are not requirements to rebuild the Harja application.

## Why use 16.3 rather than an early 16.0

The 16.3.0 release documents faster browser discovery and initial spec startup, fixes for large inline source maps causing slow loads/crashes, and clearer errors when the Node config process exits. It also fixes native-network `Set-Cookie` rewrites, a circular-object command-log hang, and Chrome 158 second-spec failures.

The 16.2.1 release fixes a native-network hang at initial cross-origin navigation with very large bundled specs. These fixes matter when distinguishing an application timeout from a runner/bundler failure. They are **not evidence** that any particular fix addresses Harja's historical problem.

In 16.3, multiple handlers for certain Node events now all run in registration order instead of only the last handler winning. Recheck this if plugins/hook registration are added; do not accidentally register the same work twice.

## Native network differences to recognize

Chrome/Chromium/Edge use the native browser network by default; Firefox/WebKit/Electron retain the legacy path. Supported server protocols can now remain HTTP/2 or HTTP/3. Harja's observed base URL is plain HTTP localhost, so do not assume multiplexing or TLS changes explain its performance.

| Symptom/change | Interpretation/action |
| --- | --- |
| Missing compression/length headers on intercepted responses | Bodies are decoded; assert application data rather than transport metadata. |
| `req.httpVersion` absent, response version `null` | Do not assert the old proxy hop's `'1.1'`. |
| Revalidation appears as `200`, not `304` | Browser supplies the merged cached response; use `cy.request()` for server-side cache status checks when needed. |
| Stubbed/rewritten responses requested again on navigation | These may not enter the browser cache; do not assume identical intercept counts across versions. |
| Browser rejects response; interception has no response | Assert the application's actual error state, not an invented successful response. |
| Stub declares compression inconsistent with supplied bytes | Fix the stub; native decoding exposes the mismatch. |
| Intercept response-handler timeout differs | Handler upstream wait no longer uses configured `responseTimeout`; use an explicit alias wait bound. Ordinary `cy.wait()`/`cy.request()` timeout rules still apply. |
| Self-signed HTTPS assets repeatedly downloaded | 16.1+ `trustedCertificates` can enable correct Chromium cache trust. Not applicable to plain HTTP without an actual HTTPS path. |

Keep `forceHttp1` at its default `false`. A temporary, explicitly recorded A/B diagnostic is not an accepted migration setting; enabling it changes the feature being evaluated and cannot substantiate the native-network pilot result.
