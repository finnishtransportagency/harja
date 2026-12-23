# Cypress 16 pilot — progress log

Execution state, runs, and findings, executed through the [execution guide](execution-guide.md) and kept small by its [Compaction rules](execution-guide.md#compaction-rules). User decisions live in [decisions.md](decisions.md). Read from the top through `## Open findings`; look up runs and resolved findings by ID.

## Logging rules

- Follow the guide's [Compaction rules](execution-guide.md#compaction-rules).
- Keep finding IDs stable. Status values: `open`, `resolved`, `accepted`, `hypothesis`; tag framework-independent lessons `e2e-general`. No credentials or raw logs.
- Record user approvals only in [decisions.md](decisions.md), and only when the user decides.

## Current state

- Phase 1 incomplete: standalone 10.2.0 baselines R-004–R-006 passed; combined R-007 aborted between specs on Chrome 159 (F-012). BaseUrl and database-route blockers are resolved (F-010, F-011). No 16.x migration has started.
- Next card: P1 on the pinned browser (`chrome asenna` only with approval, one `varmista baseline silta`, the four baseline workloads from the next free run ID).
- Phase start: `a55ebcd2b9` on branch `kokeile-cypress-v16`; pilot package/config/spec/support match source checkpoint `91d169f7f3`, which the baseline guard enforces. Untracked user files remain untouched.
- Runtime (2026-12-22): Node 24.22.1 / npm 11.19.1; Cypress package/binary 10.2.0 (Electron 18.3.0, bundled Node 16.13.2). Pinned Chrome for Testing 157.0.8103.78 is not yet installed or verified; system Chrome 159 is not the pilot browser (F-012). Project-local caches/HOME/XDG and the Xvfb practice are prepared (F-006, F-008).
- Readiness: the 2026-12-22 confirmations (Harja/dev build, services, fixtures/attachments, writes to `localhost:5432` database/role `harja` per F-009, reset-on-request, remaining runs) are session-bound; reconfirm before the next execution phase. No credentials are stored.
- Scripts: script tests pass 37/37, documentation guard exits 0. `aja … sarja` and the `(Run Finished)` duration parser are implemented; neither the `aja` summary/log path nor the parser has run with real Cypress (format verified from the installed 10.2.0 source only).

## Open findings

| ID | Status / tags | Finding and action |
| --- | --- | --- |
| F-003 | hypothesis · cypress, e2e-general | User reports severe slowdown after 10.2.0; proxy overload from the unoptimized ClojureScript build is unproven. Evaluate 16.x native Chrome networking; do not claim a root cause yet. |
| F-004 | accepted · harja, e2e-general | Cost planning depends on accumulated browser/database state. Approved file-scoped `testIsolation: false`; no suite-wide independence claim. |
| F-005 | open · harja, cypress, e2e-general | Invoked database helpers use removed `cy.exec()`. Migrate to named tasks using the [current contract](references/api-migration.md#pilot-task-contract). |
| F-012 | open · cypress, e2e-general | R-007 reproduced `* is not a valid URL` when 10.2.0 switched from the passing navigation spec to cost planning on Chrome 159.0.8154.112. Trace: `open_project.js` new-tab initializer → `resetBrowserState` → `cdp_automation.js` `Storage.clearDataForOrigin({ origin: '*' })`. [Upstream issue](https://github.com/cypress-io/cypress/issues/35195): deliberate Chrome 158+ origin validation, same second-spec failure; upstream now clears concrete origins. Browser/Cypress compatibility, not a Harja assertion or database-route failure. Pinned CfT 157.0.8103.78 is the prepared candidate; not yet installed or verified. Stop until a separately approved compatible test browser is prepared. Keep browser/version identical for baseline and target; rerun all four workloads if it changes. Do not patch the baseline binary, skip browser resets, split away the combined requirement, or migrate to 16.x before baseline acceptance. |

## Run log

One row per run: Cypress-reported pass/fail/skip counts and duration; note hang stops, reset requests, and finding IDs.

| ID | Date | Phase | Cypress | Spec(s) | Result | Duration | Notes |
| --- | --- | --- | --- | --- | --- | --- | --- |
| R-001 | 2026-12-21 | Phase 1 baseline | 10.2.0 | `s3_nakymien_avaus.cy.js` | Startup failure; no tests executed | — | Failed before `Running:`: `Missing X server or $DISPLAY`; `The platform failed to initialize. Exiting.` Exit 1; no database operations. F-006, F-007. |
| R-002 | 2026-12-22 | Phase 1 baseline | 10.2.0 | `s3_nakymien_avaus.cy.js` | Startup failure; no tests executed | — | BaseUrl check for `http://localhost:3000` failed before `Running:` after three retries; exit 1. Proxy-aware curl returned HTTP 200, while direct access was refused; no database operations. F-010. |
| R-003 | 2026-12-22 | Phase 1 baseline | 10.2.0 | `s3_nakymien_avaus.cy.js` | 15 tests: 14 passed, 1 failed, 0 pending, 0 skipped | 1:04 | Exit 1; no hang stop or reset requested. Approved process-local `<-loopback>` exception passed startup and browser navigation (F-010). `Avaa Yleiset, Työmaapäiväkirja Turvallisuus` failed on the first `alustaKanta` DELETE: `psql` exit 2, `connection to server at "localhost" (127.0.0.1), port 5432 failed: Connection refused`; that SQL did not reach PostgreSQL. F-011. |
| R-004 | 2026-12-22 | Phase 1 baseline | 10.2.0 | `s3_nakymien_avaus.cy.js` | 15 tests: 15 passed, 0 failed, 0 pending, 0 skipped | 1:00 | Cypress and wrapper exit 0; no hang stop/reset requested. Approved `<-loopback>` plus same-sandbox fixed-target TCP bridge; installed baseUrl checker and SQL-free PostgreSQL protocol check passed before Cypress. All navigation tests, including database initialization, passed. Bridge connections/listener closed; post-close check returned `ECONNREFUSED`, confirming no listener remained. F-011. |
| R-005 | 2026-12-22 | Phase 1 baseline | 10.2.0 | `s1_mhu_kustannussuunnitelma.cy.js` | 22 tests: 22 passed, 0 failed, 0 pending, 0 skipped | 0:54 | Cypress/wrapper exit 0; no hang stop/reset requested. Same route as R-004; bridge closed, post-close check passed. |
| R-006 | 2026-12-22 | Phase 1 baseline | 10.2.0 | `s2_sanktiot.cy.js` | 19 tests: 19 passed, 0 failed, 0 pending, 0 skipped | 2:38 | Cypress/wrapper exit 0; no hang stop/reset requested. Attachment persistence and final cleanup assertions passed. Same route as R-004; bridge closed, post-close check passed. |
| R-007 | 2026-12-22 | Phase 1 baseline | 10.2.0 | All three pilot specs | Aborted between specs; navigation reported 15 passed, 0 failed/pending/skipped; no combined totals | — | Actual `Running:` order: navigation, then cost planning; sanctions never reached `Running:`. Navigation duration 1:02. Before any cost-planning tests, inter-spec CDP browser reset failed with `* is not a valid URL`; Cypress/wrapper exit 1. No hang stop/reset requested; bridge closed and post-close check confirmed no listener remained. F-012. Do not report unexecuted cases as skipped or count this as a passing combined run. |

## Resolved findings

| ID | Status / tags | Finding and action |
| --- | --- | --- |
| F-006 | resolved · cypress, e2e-general | Startup failed with `Missing X server or $DISPLAY` / SIGSEGV under inherited `DISPLAY=:0` (R-001), also without `--no-install`. After the user installed Xvfb and approved the narrow Xvfb `/tmp` exception, empty `DISPLAY` lets 10.2.0 start its own Xvfb; separate verify/info passed (2026-12-21). Remedy lives in `pilotti.cjs` (empty `DISPLAY` on every call) and [virtual display](references/run-protocol.md#sandbox-virtual-display-practice). SIGSEGV cause and sandbox contribution unproven; startup only. |
| F-007 | resolved · process, e2e-general | R-001 was launched after failed verification: a chained `version && info && verify` stopped at SIGSEGV, so the binary was never verified, and user-terminal browser success was treated as agent readiness. Remedy: every failed prerequisite is a hard stop; `varmista` runs the prerequisite checks sequentially and stops on the first failure. No model-specific runtime defect shown. |
| F-008 | resolved · process, e2e-general | The cache decision existed only in the log; runnable instructions omitted it. Remedy: `pilotti.cjs` applies project-local Cypress/npm caches and HOME/XDG on every call ([prelude](references/run-protocol.md#mandatory-shell-prelude)); test-time writes stay under the sandbox boundary. The earlier default cache is untouched and never reused. |
| F-009 | resolved · harja, e2e-general | `harjadb` is the container name, not the database. User approved writes to host `localhost:5432`, database/role `harja`, with identity output `harja / harja / 172.18.0.2 / 5432` (the server's container address), 2026-12-21. Host `psql` 14.25; legacy Docker path absent. No agent database connection was made for this identity check. Rule lives in [guide boundary 4](execution-guide.md#mandatory-operating-boundaries); agent route in F-011. |
| F-010 | resolved · cypress, e2e-general | BaseUrl check failed before `Running:` (R-002): installed 10.2.0 `server/lib/util/args.js` calls `loadSystemProxySettings`; `util/proxy.js` appends loopback hosts to `NO_PROXY` unless it contains `<-loopback>`; `util/ensure-url.js` honors that list. The agent reaches Harja only through the sandbox proxy (curl via proxy 200, direct refused). Remedy (approved 2026-12-22): `pilotti.cjs` `valmisteleYmparisto` appends `<-loopback>` once to both `NO_PROXY`/`no_proxy` on the `silta` route only (`suora` unchanged); the installed checker passed 3/3 ([upstream doc](https://docs.cypress.io/app/references/proxy-configuration#Loopback-addresses-Cypress-adds-to-NO_PROXY)). If a target bundle lacks the checker, the runner stops. Startup only. |
| F-011 | resolved · harja, process, e2e-general | R-003's first `alustaKanta` SQL never reached PostgreSQL: host `psql` exit 2, `Connection refused`. Agent IPv4/IPv6 loopback checks failed and gateway/container TCP timed out; do not retry those routes. The sandbox proxy's fixed `CONNECT localhost:5432` returned 200 and SSLRequest returned `N`. User-terminal identity evidence had substituted for agent TCP readiness. Remedy: same-invocation fixed-target loopback bridge `tcp-silta.cjs` through `pilotti.sh … silta`, SQL-free checks 3/3, closed after each run with post-close refusal; verified by R-004–R-006. Do not change host target, helpers, or policy, or start services. Connectivity only. |
