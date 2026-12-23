# Pilot diagnosis

Provenance: reference snapshot 2026-11-16; source evidence 2026-12-17. Sources: S1, S5, S6, S8 in the [source register](README.md#source-register). Read on a concrete failure or during the P4 static scan. Run rules live in the [run protocol](run-protocol.md).

## Static scan

Run from the repository root. It lists API usage only; chain-shape heuristics (for example a chain continued after an action) need code reading:

```sh
git grep -nE 'cy\.exec\(|execTimeout|Cypress\.env\(|\.end\(\)|cy\.(server|route)\(|experimental(MemoryManagement|FastVisibility|SourceRewriting|SessionAndOrigin)|Cypress\.config\([^)]*(viewport|blockHosts)|cy\.get(All)?Cookies?\(|cy\.getAll(Local|Session)Storage\(|keystrokeDelay|cy\.wait\([0-9]|force: *true' -- cypress/e2e/s3_nakymien_avaus.cy.js cypress/e2e/s1_mhu_kustannussuunnitelma.cy.js cypress/e2e/s2_sanktiot.cy.js cypress/support cypress.config.js cypress/plugins/index.js
```

The selected import closure includes all six JavaScript support files and `cypress/support/index.d.ts`. Baseline counts: [Scanner snapshot](harja-integration-map.md#scanner-snapshot). Rescan if sources change.

Interpretation:

- Matches are heuristic, not confirmed defects or runtime failures; the inventory does not trace imports or measure performance.
- Classify each removed/changed API match as evaluated at import, invoked by the pilot, or deferred/uninvoked.
- Uncalled removed APIs can remain until full migration.
- Zero matches across all support code is not the pilot gate.

## Symptom-to-investigation map

| Symptom | First investigation; avoid |
| --- | --- |
| `Missing X server or $DISPLAY` / SIGSEGV before a spec | Stop before `cypress run`; check display access and authentication in the actual sandbox shell. A set DISPLAY is not proof of a working X11 connection; no Xvfb fallback without explicit setup approval. Keep a SIGSEGV's cause separate until demonstrated. |
| Missing command/config-load error | Confirm package/binary versions, removed API location, imported support path, and CommonJS/ESM scope. Do not tune timeouts. |
| `* is not a valid URL` when switching to the second spec | R-007/F-012: Chrome 158+ rejects the legacy `Storage.clearDataForOrigin({ origin: '*' })` browser reset in Cypress 10.2.0. Confirm the runner selected the pinned CfT adapter ([test browser](../scripts/README.md#test-browser)); do not patch the baseline binary, omit the reset, or count separate runs as the required combined run. If the browser changes, rerun all four baseline workloads and keep the same browser for target comparison. |
| Blank page after first test or session restore | Check isolation, hook scope, and explicit visit. For cost planning, verify all original suites are inside its approved `false` boundary; do not apply that exception globally. Browser isolation is not a database reset. |
| `cy.wait('@alias')` timeout | Confirm intercept exists before trigger/visit, request method, full URL/query matching, and cache behavior. Every wait consumes a request. |
| Slow first visit | Separate spec bundling/browser startup from document/assets/backend waits; inspect network and last logged command. Large source maps have relevant 16.3 fixes, not a proven Harja diagnosis. |
| Fast first visit, slow repeated navigation | Compare cache behavior, setup work, memory growth, and recording mode. HTTP localhost does not establish an HTTP/2 performance explanation. |
| Detached DOM or table/dropdown failure | Identify rerender between query and action/assertion; re-query from the top after actions or assertion boundaries. Do not force stale subjects. |
| Input loses characters | Assert actual value, inspect per-key rerender/debounce, and synchronize on real final state. Do not globally restore typing delay. |
| Action blocked/covered/disabled | Read the exact actionability error and establish the real ready state. Do not add `force: true`. |
| Database task failure/timeout | Verify intended target, executable availability, SQL exit/error behavior, and whether a timed-out mutation completed before retry. |
| Apparent process hang | Record last output and process/browser evidence, respect the [hang-observation bound](run-protocol.md#hang-observation-bound), and stop only the specific started process. No name-based mass process termination. |

If native-network behavior is suspected, first match documented differences in [version changes](version-changes.md). A separately labeled one-variable A/B diagnostic may help locate a cause, but a legacy-network or legacy-visibility result is not the default-mode pilot acceptance result.

## Flake discipline

- Reproduce first, read the complete error, inspect recent changes, state one root-cause hypothesis, then make one focused change and rerun. Scanner or inventory matches alone are not reproduction.
- Replace fixed waits only after identifying the condition: intercept registered before the trigger (before `cy.visit()` for page-load requests), positive resulting DOM state, or an understood application timer. Do not guess a new delay.
- Each `cy.wait('@alias')` consumes one matching request: wait once per expected call, or assert the resulting DOM instead.
- `cy.intercept()` globs match the full URL including the query string and every method when none is given; the latest matching definition runs first; browser-cached responses never reach it.
- `.then()` and tasks execute once; linked queries and `.should()` retry; preserve retryable assertions when changing a chain. No Cypress commands or mutations inside a `.should()` callback.
- An action or passed mid-chain assertion can leave a stale DOM subject. Start a fresh query chain for later work after rerender-prone boundaries; splitting a chain after an action is a judgement call: split when the element rerenders.
- A negative absence assertion can pass before rendering starts. Assert the positive completed state instead of using a disappearing spinner as sole readiness proof.
- With `testIsolation: false`, order dependence is expected behavior, not flake: check the configuration first.
- Prefer existing `data-cy` selectors. Request any necessary application readiness marker explicitly; do not silently modify application behavior to make tests pass.
- Fix shared helpers before repeated call sites, keep changes bounded, and do not hide failures with new retries, longer timeouts, or forced actions.

Report baseline failures, target results, unresolved findings, and application defects separately. A short feasibility check is not a stability claim. After full migration, run the complete suite to expose order dependence.
