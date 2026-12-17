# Pilot execution and diagnosis

Reference snapshot: 2026-11-16; run protocol simplified on 2026-11-20; source/runtime/scanner evidence refreshed on 2026-12-17. Sources: S5–S8 in [source register](README.md#source-register), plus observed repository facts in the [integration map](harja-integration-map.md).

## Stop gates

Before any execution phase, freshly confirm Harja/dev build, services, database target, write permission, fixtures, and reset procedure. Historical 2026-11-19 confirmations are not current readiness evidence. On 2026-12-17 the user authorized static checks only and did not confirm Harja readiness. Never start a REPL, application, or container. The intended pilot route is host Cypress/Chrome and host `psql` against the developer-started database on `localhost:5432`. If setup is missing, stop and request it; do not substitute a Cypress container.

The three specs are agreed. This is a quick feasibility check, not a benchmark: no fixed speed threshold and no measurement protocol; the user judges from the observed runs. The [hang-observation bound](#hang-observation-bound) below stops stalled runs consistently in both versions. Every run uses `--browser chrome` and `video=false,videoCompression=false`, against the normal local development build (unoptimized ClojureScript), because the suspected proxy bottleneck depends on request volume.

On 2026-12-17 `/usr/local/bin/docker` was absent and `psql` was on PATH. Both current helpers call the same `terminaaliKomento` discovery function, so the baseline's expected route is host `psql -h localhost -U harja harja`. No database connection/identity check was performed. Confirm the effective port and endpoint, and keep `CYPRESS_tietokantaKontti` unset: current source no longer reads it. If the probe route or endpoint differs, stop before writes; migrated tasks must use the same explicitly confirmed host route without probing.

The required fixture contract covers both cost-planning targets (the copied Suomussalmi contract and the Rovaniemi test contract) plus Kajaani MHU25, Sodankylä MHU26, Suomussalmi MHU24, Oulu MHU19, and working attachment-upload storage for the added sanctions attachment test. Freshly confirm these fixtures. `alustaKanta` deletes/soft-deletes substantial contract data; it is not a harmless readiness check. The historically agreed database is shared development data, not a disposable isolated test database.

Reset procedure (confirmed 2026-11-19): the user runs `tietokanta/devdb_alusta.sh` (migrations and test data in maintenance mode; requires `sudo` on this host, so never run by the agent) and, when needed, restarts or `dev-restart`s the REPL; see `tietokanta/README.md`.

Reset is **on request only** (decision 2026-11-20). Tests clean up the data they add, so the same specs can normally be rerun without a reset. Ask the user to reset and wait for confirmation when:

- a run was interrupted or stopped at the hang-observation bound (after-hooks may not have run);
- a failure skipped cleanup, or leftover data is a plausible cause of a following failure;
- 16.x task-based database operations are not yet working correctly.

Never assume a timed-out database mutation rolled back.

## Hang-observation bound

Defined on 2026-11-19; reconfirm continued acceptance before execution. Apply identically to 10.2.0 and 16.x; do not change it between versions or mid-series. The configured reporter is JUnit with console output, so run mode prints no per-test progress; wall-clock per spec is the observable signal.

| Situation | Bound | Rationale |
| --- | --- | --- |
| Launch to first spec | No `Running:` header within **5 min** of the command start | Covers binary verification, browser start, and spec bundling with a wide margin. |
| Run mode, each spec | Spec not finished within **20 min** of its `Running:` header (combined runs apply this per spec, no separate total) | Observation limit, not a derived maximum: many individually valid waits may accumulate. A stop at this bound is not by itself proof of deadlock; record whether progress was visible. |
| Teardown | Process not exited within **3 min** after the `(Run Finished)` table | Separates post-run hangs from test execution. |

When a bound is exceeded: look at the last terminal output, the spec, elapsed time, and browser/process state; then stop only the specific started Cypress process by PID. Record the run in the [progress log](../progress-log.md) as **stopped at bound** (failed), with the last output line and elapsed time, and ask the user for a reset before the next run.

If a 10.2.0 baseline spec legitimately completes but uses more than half of its bound, stop and agree an adjusted bound with the user before any target run.

## Baseline and target sequence

1. Record current user changes and the 10.2.0 checkpoint in the progress log `Current state`, without reverting unrelated work. Confirm CLI/binary/runtime/browser versions and record them in its history.
2. With 10.2.0 unchanged, run each selected file alone, then all three in one run (four runs). Expected declarations are maintained only in the [plan's scope table](../plan-cypress-16-migration.md#agreed-pilot-three-complete-specs); verify executed counts against it. Read the complete error of every failure and record it as described in [Run record](#run-record). If the baseline cannot complete, diagnose it or request a compatible setup before target migration.
3. Review relevant 11–16 configuration changes and the import/invocation inventory. After implementation approval, migrate only necessary pilot paths directly to pinned 16.x. Add one enclosing `{ testIsolation: false }` suite around all existing cost-planning suites; preserve their original hooks/order and all active cases. Navigation and sanctions retain `true`. No intermediate-major installs or mass independence refactor.
4. Verify the target binary and repeat the **same four runs**. Diagnose reproduced failures with one hypothesis/change at a time and rerun the affected spec; finish with the four runs on the final candidate.
5. Present the observed results; the user decides go/no-go/inconclusive and checks `cypress open` manually. Only after go, migrate and accept the remaining suite locally. **Only after full local-suite acceptance**, perform Docker/CI integration, user-run image checks, and rollout.

This pilot checks local usability with one approved isolation exception, not independent tests, all Cypress defaults, or long-term stability. Revisiting `testIsolation: true` comes later.

## Command shapes

Commands below run from the repository root, after installed-tool checks, setup confirmation, and local dependency provisioning. Cypress commands have **not** been executed for this documentation task.

The initial scanner exit 127 was a shell-initialization issue: tool calls use non-interactive, non-login Bash without NVM's Node directory on `PATH`. The user's `.bashrc` returns for non-interactive shells before its NVM initialization. Node 24.22.1 was already installed; no installation or scanner edit was needed. Explicit NVM initialization was verified to restore `node` resolution:

```sh
. "$HOME/.nvm/nvm.sh"
node --version
```

Apply that initialization in the same shell invocation as commands requiring Node; shell environment changes do not persist across separate tool calls. Do not source the entire interactive `.bashrc` or alter global shell configuration for this task.

```sh
node --version
npm --version
npx --no-install cypress version
npx --no-install cypress info
npx --no-install cypress verify
```

Skill scanner: scan the selected specs, support, and configuration against both majors. The selected import closure includes all six JavaScript support files; `cypress/support/index.d.ts` is also included. Both commands below were rerun with NVM on 2026-12-17:

```sh
node .github/skills/fixing-cypress-flaky-tests/scripts/scan-cypress.mjs cypress/e2e/s3_nakymien_avaus.cy.js cypress/e2e/s1_mhu_kustannussuunnitelma.cy.js cypress/e2e/s2_sanktiot.cy.js cypress/support cypress.config.js cypress/plugins/index.js --json --cypress-major 10
node .github/skills/fixing-cypress-flaky-tests/scripts/scan-cypress.mjs cypress/e2e/s3_nakymien_avaus.cy.js cypress/e2e/s1_mhu_kustannussuunnitelma.cy.js cypress/e2e/s2_sanktiot.cy.js cypress/support cypress.config.js cypress/plugins/index.js --json --cypress-major 16
```

Recorded on 2026-12-17 at source checkpoint `91d169f7f3`, Node 24.22.1 / npm 11.19.1 (NVM initialized in the same shell): both commands completed with exit 0, scanning 12 files and reporting **131 findings** each. Default rule set, no `--strict`, no added suppressions, no source changes by the pilot.

| Rule | Major 10 | Major 16 |
| --- | --- | --- |
| CY001 fixed wait | 17 warn | 17 warn |
| CY004 forced action | 21 warn | 21 warn |
| CY005 chain after action | 55 warn + 1 info | 55 warn + 1 info |
| CY007 removed/changed API | 32 warn | **32 error** |
| CY008 conditional on DOM | 1 warn | 1 warn |
| CY010 cleanup in after-hook | 4 info | 4 info |
| **Total** | 131 | 131 |

Only CY007 severity differs: all its findings are now `cy.exec()` calls; the old `Cypress.env()` call is gone. Findings per file (major 16): `s2_sanktiot.cy.js` 60, `kustannussuunnitelmaFns.js` 21, `apurit.js` 15, `commands.js` 15, `s1_mhu_kustannussuunnitelma.cy.js` 11, `sanktiotJaBonuksetFns.js` 5, `s3_nakymien_avaus.cy.js` 4. Earlier counts in the append-only progress history are historical snapshots, not the current inventory. Rescan if sources change before baseline.

Node/npm were freshly verified. On 2026-12-17 the user manually confirmed Chrome works with `npx cypress run --browser chrome` in their terminal. No executable-path investigation is needed; record the browser version from the actual pilot run output. This browser check is not a recorded pilot baseline or confirmation of Harja readiness.

These are before-migration heuristic counts, not confirmed defects or before/after improvement. `--cypress-major 16` simulates target API grading; Cypress remains pinned to 10.2.0. The scanner's “Installed major is 16” finding text reflects that override, not an installed Cypress 16 binary. Exit 0 means the scan completed under its default `--fail-on never`, not that no findings exist.

The target-major override changes API severity; it does not install or run Cypress. Findings require manual confirmation. Classify them as import-time, invoked by the pilot, or deferred/uninvoked. Uncalled removed APIs can remain until full migration; zero findings across all support is not the pilot gate. A scan does not trace imports, prove runtime failure, or measure performance. Exit 2 may indicate usage/I/O errors, including no matching files; inspect the actual message.

Run each file alone in each version, then the combined run. Cypress prints per-spec and total durations in its run summary; no separate timing is needed:

```sh
npx --no-install cypress run --browser chrome --spec "cypress/e2e/s3_nakymien_avaus.cy.js" --config video=false,videoCompression=false
npx --no-install cypress run --browser chrome --spec "cypress/e2e/s1_mhu_kustannussuunnitelma.cy.js" --config video=false,videoCompression=false
npx --no-install cypress run --browser chrome --spec "cypress/e2e/s2_sanktiot.cy.js" --config video=false,videoCompression=false
npx --no-install cypress run --browser chrome --spec "cypress/e2e/s3_nakymien_avaus.cy.js,cypress/e2e/s1_mhu_kustannussuunnitelma.cy.js,cypress/e2e/s2_sanktiot.cy.js" --config video=false,videoCompression=false
```

Run them one at a time, not as an unattended batch, so a reset can be requested between runs when needed. Keep retries at zero. Do not add `.only`, silently skip tests, use `--config-file false`, globally disable isolation, or increase command timeouts.

Open mode (`npx --no-install cypress open --e2e --browser chrome`) is not part of the pilot; the user verifies it manually.

Keep `CYPRESS_tietokantaKontti` unset for both versions so setup and sanctions cleanup use the same host-`psql` route to `harjadb`.

## Run record

Record each run as one row in the [progress log](../progress-log.md) run log: Cypress version, spec(s), passed/failed/skipped counts, Cypress-reported duration, hang stops, and reset requests. Record each failure's decisive error line and root cause as a finding there. Note Node/npm/Chrome versions once per version in the history. Keep raw non-sensitive output outside tracked documentation; JUnit files may be overwritten by later runs. Do not add credentials or private data.

## Local go/no-go

| Gate | Pass condition |
| --- | --- |
| Workload | On 16.x each complete file passes alone and the full workload in the plan's scope table passes in the combined run, without retries, new skips, dropped assertions, or timeout increases. Keep all failures in the report. |
| Speed/usability | The user judges from the observed runs whether 16.x is clearly usable and worthwhile; no run stops at the [hang-observation bound](#hang-observation-bound). |
| Scope | Disclose the cost-planning-only isolation exception and the `keystrokeDelay` 10 → 0 default change. No full-suite, open-mode, or default-isolation claim follows from this pilot. |

Speedup is the desired result; a newer version alone does not promise it. Require the user's explicit go before expanding. A persistent local compatibility/performance failure means **no-go**: stop the remaining migration and Docker/CI work, then request a separate Playwright/other OSS E2E evaluation. Do not implement an alternative framework within this pilot.

## Symptom-to-investigation map

| Symptom | First investigation; avoid |
| --- | --- |
| Missing command/config-load error | Confirm package/binary versions, removed API location, imported support path, and CommonJS/ESM scope. Do not tune timeouts. |
| Blank page after first test or session restore | Check isolation, hook scope, and explicit visit. For cost planning, verify all original suites are inside its approved `false` boundary; do not apply that exception globally. Browser isolation is not a database reset. |
| `cy.wait('@alias')` timeout | Confirm intercept exists before trigger/visit, request method, full URL/query matching, and cache behavior. Every wait consumes a request. |
| Slow first visit | Separate spec bundling/browser startup from document/assets/backend waits; inspect network and last logged command. Large source maps have relevant 16.3 fixes, not a proven Harja diagnosis. |
| Fast first visit, slow repeated navigation | Compare cache behavior, setup work, memory growth, and recording mode. HTTP localhost does not establish an HTTP/2 performance explanation. |
| Detached DOM or table/dropdown failure | Identify rerender between query and action/assertion; re-query from the top after actions or assertion boundaries. Do not force stale subjects. |
| Input loses characters | Assert actual value, inspect per-key rerender/debounce, and synchronize on real final state. Do not globally restore typing delay. |
| Action blocked/covered/disabled | Read the exact actionability error and establish the real ready state. Do not add `force: true`. |
| Database task failure/timeout | Verify intended target, executable availability, SQL exit/error behavior, and whether a timed-out mutation completed before retry. |
| Apparent process hang | Record last output and process/browser evidence, respect the [hang-observation bound](#hang-observation-bound), and stop only the specific started process. No name-based mass process termination. |

If native-network behavior is suspected, first match documented differences in [version changes](version-changes.md). A separately labeled one-variable A/B diagnostic may help locate a cause, but a legacy-network or legacy-visibility result is not the default-mode pilot acceptance result.

## Flake discipline condensed from the skill

- Reproduce first, read the complete error, inspect recent changes, state one root-cause hypothesis, then make one focused change and rerun. Scanner warnings alone are not reproduction.
- Replace fixed waits only after identifying the condition: intercept registered before the trigger, positive resulting DOM state, or an understood application timer. Do not guess a new delay.
- `.then()` and tasks execute once; linked queries and `.should()` retry. No Cypress commands or mutations inside a `.should()` callback.
- An action or passed mid-chain assertion can leave a stale DOM subject. Start a fresh query chain for later work after rerender-prone boundaries.
- A negative absence assertion can pass before rendering starts. Assert the positive completed state instead of using a disappearing spinner as sole readiness proof.
- Prefer existing `data-cy` selectors. Request any necessary application readiness marker explicitly; do not silently modify application behavior to make tests pass.
- Fix shared helpers before repeated call sites, keep changes bounded, and do not hide failures with new retries, longer timeouts, or forced actions.

Report baseline failures, target results, unresolved findings, and application defects separately. A short feasibility check is not a stability claim. After full migration, run the complete suite to expose order dependence.

## Rollback and handoff

Retain the baseline manifests, tests/configuration, binary/runtime, and image reference as a coherent checkpoint. Restore only migration-owned changes, never the user's unrelated work. Leave the shared image/digest untouched until acceptance.

The handoff is the [progress log](../progress-log.md); it must state the runs performed, the isolation exception, every acceptance result, and remaining uncertainty. A pilot go authorizes only the next user-approved local-suite migration, not image work. Image/environment preparation for Docker/CI belongs to the final phase after full local acceptance.
