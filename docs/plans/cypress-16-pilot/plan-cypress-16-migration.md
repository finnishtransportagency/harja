# Cypress 10.2.0 to 16.x — local feasibility pilot

Status: Documentation revalidated on 2026-12-17 against checkpoint `91d169f7f3`. The earlier pilot scope and quick-feasibility protocol remain; source counts, database task contracts, and scanner evidence are refreshed. Planning only; implementation and Cypress execution still require explicit approval and fresh environment confirmation.

Offline companion: [reference index and source register](references/README.md). Start there for configuration, API replacements, Harja integration points, and the pilot runbook without internet access.

**Resuming work:** read the `Current state` section of the [progress log](progress-log.md) first. Record pilot runs, material findings, and decisions there; omit routine setup troubleshooting and unchanged session-end entries. Findings tagged `e2e-general` also support a possible later rewrite to Playwright or another tool.

## Goal and scope

Determine whether the latest stable Cypress `16.x` can make local Harja E2E testing usable and preferably faster than the pinned `10.2.0`. A successful local pilot is a prerequisite for migrating the rest of the suite. Docker and GitHub Actions integration are the final phase, after the complete suite works locally.

The user clarified that **all tests**, not one known slow spec, became extremely slow and usually timed out on previously tried versions after 10.2.0. This made Cypress practically unusable. The exact versions and cause have not been established here. Select representative workloads rather than claiming to have identified the historical reproducer. A newer major version is not evidence of improved performance.

The offline reference snapshot targets **16.3.0**, which was the latest release checked on 2026-11-16, not a current release claim. Recheck the latest stable **16.x** before implementation, respect `.npmrc` release-age restrictions, and pin the exact version in `package.json` and `package-lock.json`. Do not automatically follow a future major.

The pilot is a **quick feasibility check**, not a benchmark (decision 2026-11-20). There is no fixed numerical threshold and no measurement protocol: the user watches the runs and judges whether 16.x is clearly fast or slow and whether the upgrade is worthwhile. The primary question is whether 16.x is usable for local development at all. See the [runbook](references/pilot-runbook.md) for exact commands.

## Mandatory operating boundaries

- Before starting each execution phase, explicitly ask the user to confirm the required Harja setup is running. Stop until confirmed; a previous session's confirmation is not sufficient.
- Never start Harja, a Leiningen REPL, Docker containers, or database services. If anything is unavailable, stop and ask the user to prepare it.
- No Cypress runs, installations, migration changes, image builds, or container starts are part of this planning task. Do not treat an earlier session's setup confirmation as current.
- Before database-writing tests, freshly confirm the target database, permission to modify it, required fixtures, authentication, and reset procedure. The 2026-11-19 agreement named the shared local development database `harjadb`; it was not a disposable database. Do not treat that historical agreement as current permission or assume cleanup makes writes harmless.
- The intended pilot route is host-installed Cypress/Chrome and host `psql` to the **developer-started PostgreSQL container** on `localhost:5432`. Both current helpers use `terminaaliKomento`; `/usr/local/bin/docker` was still absent on 2026-12-17, so its legacy probe selects host `psql`. This static observation proves neither connection health nor database identity. Freshly confirm the endpoint before baseline; use the same explicit host route in both migrated tasks. No Docker probing, container start, or route fallback in new tasks.
- Leave Cypress Dockerfiles, image builds/references, container launchers, CI workflows, shards, caches, and artifact integration unchanged until the final phase. If host execution is unavailable, stop for the user to prepare it; do not move Docker/CI work into the pilot.
- In the final phase, the user manually builds and runs the Cypress image. Do not trigger an image build/publish workflow.
- Use local `npx --no-install cypress` subset runs after the environment confirmation gate.

## Observed starting point

| Surface | Observation and migration implication |
| --- | --- |
| Dependencies | Manifest and lockfile pin Cypress `10.2.0`; both are clean against HEAD. Node 24.22.1 / npm 11.19.1 verified with NVM on 2026-12-17. The user manually confirmed Chrome works with `npx cypress run --browser chrome` on 2026-12-17; shell PATH lookup is not a Chrome blocker. |
| Installation | `.npmrc` disables lifecycle scripts. Cypress binary installation must remain explicit; do not weaken this policy. |
| Configuration | `cypress.config.js` already uses `defineConfig` and `setupNodeEvents`, with `http://localhost:3000`, JUnit output, and a 180-second page-load timeout. `cypress/plugins/index.js` currently registers no tasks. |
| Tests | The selected files and their source-count inventory appear only in [Agreed pilot](#agreed-pilot-three-complete-specs). Recount if sources change before baseline; declarations are not executed results. |
| State dependence | The cost-planning file opens the page in its first suite's `before`, then later suites edit and inspect accumulated page/database state. Preserve this scenario initially with a file-bounded isolation exception, not a large independence refactor. |
| Removed APIs | Shared helpers call `cy.exec()` for database operations; `commands.js` reads execution `code`/`stdout`. The worktree/environment helper was removed upstream in `70716ad5a0`; no `Cypress.env()` read remains in the scanned pilot paths. Do not reintroduce a removed container-routing feature as migration work. |
| Docker | `tools/docker/cypress/Dockerfile` uses Node 26 / Debian 13, installs Chrome and Edge, and installs Cypress globally using a build argument derived from `package.json`. The base platform appears compatible; rebuilding for the new Cypress binary is still required. |
| CI and launchers | CI uses three filename-based shards, a Cypress container, JUnit reports, screenshots, and video artifact paths. Local launchers use both local `npx` and a globally installed container binary. Version alignment must cover both execution paths. |
| Historical blocker | The user reports that versions after 10.2.0 and before 16.x are unbearably slow and cause many timeouts in Harja. This is a reported regression, not a reproduced or diagnosed finding in this planning session. The user has tested a 12+ major and ruled out `testIsolation` as the cause. The user's leading hypothesis is the Cypress HTTP proxy: the local development ClojureScript build issues a very large number of HTTP requests, which may overload the proxy until tests time out. Cypress 16's native Chrome networking makes this hypothesis directly testable. Cypress 16's suitability remains unproven. |
| Planning evidence limits | Static scans were refreshed for both majors on 2026-12-17; the [runbook](references/pilot-runbook.md#command-shapes) owns the current scanner counts. Earlier scans are historical, not current evidence. No Cypress baseline or runtime result exists. |

### Source and package checkpoint

On 2026-12-17, branch `kokeile-cypress-v16` is at `91d169f7f353e5850a94b7f63af6592557a7cbd2` after a develop merge. Pilot source/config/package files match the locally available `origin/develop`; no fetch was performed, so this is not a claim about unseen remote changes. `git diff` reports no tracked working-tree changes before this documentation update; unrelated untracked files remain untouched.

The plan's source assumptions lagged behind upstream: `70716ad5a0` removed `tietokantaKontti` routing; `3fdc551a42` added attachment coverage and link cleanup; `51b67f67e3` added unit-price cleanup to `alustaKanta`. The latest merge additionally changes non-pilot notification tests and adds an Excel spec. Preserve current attachment setup, upload assertions, cleanup order, and unit-price cleanup when migrating.

The package modification reported in the older review is not present now. The latest committed lockfile update `37901b3dee` changes `cross-spawn` from 7.0.6 to 7.1.2 and synchronizes its root Node engine metadata; the Cypress pin is unchanged. Record this HEAD as a **source checkpoint**, not an executed baseline. Refresh it and inspect any new package changes before running.

## Agreed pilot: three complete specs

| Spec under `cypress/e2e/` | Active tests | Focus and reason for selection |
| --- | --- | --- |
| `s3_nakymien_avaus.cy.js` | 15 | Repeated startup/navigation, main and contract tabs, report loading, request waits, dropdowns, and rerenders. Its cost-planning initialization writes to the database; it is not read-only smoke coverage. |
| `s1_mhu_kustannussuunnitelma.cy.js` | 22 | Primary stress workload: large editable tables, typing/focus/blur, monthly and future-year copying, repeated save requests, Transit/index calculations, scrolling, reload, and persisted totals. More representative than the narrower 2024 compensation-only spec. |
| `s2_sanktiot.cy.js` | 19 | Side-panel forms, dates, dropdowns, validation, create/read/edit, attachment upload/persistence, historical/current contract variants, and cleanup tasks. |
| **Total (source declarations checked 2026-12-17)** | **56** | Not executed results; this table is the only current test-count inventory. |

Run all active tests in each file, including cleanup and final persisted-value assertions. Existing commented-out cases are not new pilot requirements, but must be listed as pre-existing coverage gaps. Do not add `.only`, `.skip`, grep filtering, or select only easy suites. Remaining specs, bonuses, additional cost-planning variants, other browsers, and container/CI execution are outside the pilot.

The user approved preserving existing browser-state dependencies initially. Keep `testIsolation: true` for navigation and sanctions; wrap **all existing suites in the cost-planning file** in one enclosing suite configured with `{ testIsolation: false }`. Preserve hook scope, order, assertions, and all its active cases. Do not set global `testIsolation: false`; browser isolation also does not reset the database. If another spec needs an exception, demonstrate its browser-state dependency and obtain a separate decision first.

This is explicitly a local compatibility/performance pilot with one approved exception, **not validation of independent tests or Cypress defaults throughout the suite**. Reconsider `testIsolation: true` refactoring after the local go decision.

## Shared support: inspect all loaded modules, migrate necessary paths

The selected specs collectively load all six JavaScript support files. That requires reviewing them all, not rewriting every function before the pilot.

| Surface | Pilot treatment |
| --- | --- |
| `cypress/support/e2e.js` | Global entry point imports `commands.js` and `taulukkoFns.js`; preserve normal support loading. |
| `cypress/support/commands.js` | Review custom table/dropdown commands used by the pilot. Its `terminaaliKomento` performs removed `cy.exec()` calls and checks `code`; replace the pilot helpers' dependence on shell-prefix discovery with named database tasks. Do not add a generic execution compatibility shim. |
| `cypress/support/taulukkoFns.js` | Review synchronous table traversal and custom-command retry behavior. Change only when a reproduced pilot failure requires it. |
| `cypress/support/kustannussuunnitelmaFns.js` | Migrate the complete current `alustaKanta` operation, including unit-price cleanup, used by navigation and cost-planning. Preserve order, database effects, chain completion, Transit parsing, and assertions. The [API contract](references/api-migration.md#pilot-task-contract) owns the operation inventory. |
| `cypress/support/apurit.js` | Pilot uses `avaaHarjaTimeoutilla` through direct/transitive imports. Uncalled sanctions-cleanup functions do not need migration merely because the module is imported. |
| `cypress/support/sanktiotJaBonuksetFns.js` | Migrate current sanctions cleanup by `kohde` or fallback `perustelu`, including attachment-link deletion before quality-deviation deletion. Retain navigation behavior. Bonus cleanup is not invoked by this pilot. |
| `cypress/plugins/index.js`, `cypress.config.js` | Register purpose-specific tasks through the existing `setupNodeEvents` delegation; configure the exact target and normal support loading. No competing plugin entry point. |
| `cypress/support/index.d.ts` | Update if affected custom-command signatures change; a documentation or typing change is not evidence of runtime compatibility. |

Classify findings as **evaluated at import**, **called by the pilot**, or **unreachable in the pilot**. Fix import-time incompatibilities and all invoked removed APIs before acceptance. A removed API inside an uncalled function does not execute just because its file is imported; retain a deferred inventory for full migration. Do not require zero scanner findings across unexecuted helper code as a pilot exit condition.

Database tasks accept structured operation arguments, not SQL or shell commands supplied by specs. Both use the same freshly confirmed host `psql` endpoint on `localhost:5432`; no database target is published to the browser. Neither current helper consumes `tietokantaKontti`, so it must not be presented as a functioning safety guard. Require the agreed base URL/endpoint before baseline and reject a non-empty legacy `CYPRESS_tietokantaKontti` input rather than silently ignoring a user's intended alternate database. Alternate-instance/container routing requires a separate decision, not a new pilot feature. See the [API contract](references/api-migration.md).

## Implementation phases — One phase at time

Use one isolated migration branch and jump directly **10.2.0 → latest stable 16.x**, first for a small pilot. Do not install or validate intermediate majors as routine milestones. Read the breaking changes for **every** crossed major and apply those relevant to configuration, loaded support code, plugins, and the selected tests.

This deliberately departs from the official guide's major-by-major recommendation: the reported intermediate-version slowdown makes that route costly without answering the immediate question. Limit the risk through a small scope, a quick 10.2.0 baseline, focused changes, and the user's go/no-go judgement rather than a whole-suite one-shot rewrite. Historical-version bisecting is a separate, optional investigation only if pilot evidence makes it worthwhile.

| Phase | High-level work | Exit gate |
| --- | --- | --- |
| 1. Local prerequisites and 10.2.0 baseline | Freshly confirm Harja/dev build, database and runtime readiness; record current changes. Run each unchanged spec alone, then all three in one run (four runs). Record them in the [progress log](progress-log.md). | Baseline outcome known; stalled runs are stopped consistently using the defined [hang-observation bound](references/pilot-runbook.md#hang-observation-bound). If 10.2.0 cannot start or complete, stop for diagnosis/compatible user-prepared setup rather than losing the comparator. |
| 2. Minimum local compatibility migration | Review relevant 11–16 changes, pin package/lock/binary, migrate configuration and invoked helper/task paths, and add the approved cost-planning isolation boundary. Reproduce blockers before focused fixes. | All selected files execute on 16.x without config/removed-API errors; the complete workload in the scope table is retained. Other tests may still be incompatible. No Docker/CI changes. |
| 3. Local feasibility and decision | Run each spec alone, then all three in one run (four runs), as in phase 1. Diagnose reproduced failures and stalls without speculative tuning. The user checks `cypress open` manually outside the pilot. | User decides go/no-go/inconclusive from the observed runs. No automatic expansion. |
| 4. Remaining suite, local only — after explicit go | Inventory remaining helpers/specs; migrate API/style in small batches with no lost assertions. Revisit state dependence and the isolation exception without making an independence overhaul an implicit pilot prerequisite. Verify affected batches, then the whole suite locally. | Entire suite works locally on 16.x, performance is acceptable, remaining exceptions/gaps are explicitly resolved or accepted, and the user approves final integration work. |
| 5. Docker/CI integration and rollout — last | Only now align Cypress image/global binary, launchers, digests, caches, shards, reporter/artifact handling, and instructions. User manually builds/runs the image. Verify intended CI browser/shard execution and artifacts before switching shared references. | Local full-suite acceptance already exists; user confirms the image and CI results. Record exact package/image/browser/runtime versions and retain rollback. |

Use local `npx --no-install cypress` for every pilot run. A missing host prerequisite is a setup blocker, not permission to substitute a Cypress container or start services.

## Implementation constraints

- **Database commands:** Start with `alustaKanta` and `siivoaSanktiotKannasta`. Use argument-array host `psql` invocation against the confirmed endpoint, validated operation inputs, and SQL error propagation (`ON_ERROR_STOP=1`). Tasks resolve `null` only after all steps succeed and reject/throw on failure. Replace discovery's `stdout`/`code` consumer with explicit Node-side target selection; do not emulate a shell result. Setup's diagnostic logs become non-sensitive step diagnostics, not raw process-result logs (see the [API contract](references/api-migration.md#pilot-task-contract)).
- **Environment values:** No current pilot `Cypress.env()` read requires conversion. Keep general replacement guidance for later inventory; do not invent a browser setting merely to exercise the new API. Reject stale alternate-target inputs before writing.
- **Configuration first:** Review all applicable 11–16 changes, not just scanner results: isolation/session settings, video defaults, origin handling, removed options, and Node/browser/OS requirements. Keep necessary existing behavior explicit. Cypress 16's native Chrome/Edge networking is a reason to test, not proof that the historical slowdown is fixed; memory and visibility changes also need observation rather than speculative tuning.
- **Explicit run settings:** Every run in both versions uses `--browser chrome` and `video=false` (plus `videoCompression=false`). Write `taskTimeout: 60000` (the default) explicitly in `cypress.config.js` for visibility; it needs no further design.
- **Workload realism:** Run against the normal local development build (unoptimized ClojureScript with many separately loaded files), because the suspected proxy bottleneck depends on request volume. An optimized build would not exercise the hypothesis.
- **Accepted confounder:** The `keystrokeDelay` default changes from 10 ms to 0. Record it, but do not compensate; usability is the first question.
- **Test isolation:** The cost-planning file has an approved temporary enclosing-suite exception; the other two use `true`. Record that limitation in every pilot decision. Consider independent tests later rather than rewriting the scenario merely to benchmark the new runner.
- **Flakiness scope:** Keep migration compatibility work separate from a broad suite cleanup. Fix only reproduced failures and directly necessary prerequisites. Do not increase timeouts, add retries, add `force: true`, or introduce fixed waits to make the migration appear successful.
- **Container scope:** No Cypress-container or CI integration before full local-suite acceptance. The existing PostgreSQL container is only the user-prepared database endpoint. A later Cypress-image rebuild will be necessary, but a base-image overhaul or sharding redesign is not justified by this pilot.

## Verification approach

### Acceptance rules

| Dimension | Required evidence before go |
| --- | --- |
| Functional compatibility | On 16.x, each spec passes alone and the complete workload from the scope table passes in one combined run. No new skips, dropped assertions, retries, or increased timeouts. Pre-existing 10.2.0 failures are noted and diagnosed, not excluded. |
| Speed and usability | No measurement protocol. The user compares the observed 10.2.0 and 16.x runs (Cypress-reported durations are enough) and judges whether 16.x is clearly usable and worthwhile. No run stops at the [hang-observation bound](references/pilot-runbook.md#hang-observation-bound) (5 min to first spec, 20 min per spec, 3 min teardown). |
| Interactive development | Outside the automated pilot: the user verifies `cypress open` manually. Run-mode success is not proof of open-mode responsiveness or stability. |

Before pilot code changes, run the 10.2.0 baseline. For each behavioral failure: reproduce it, read the full error, inspect recent changes, identify the root cause, make one focused change, and rerun the failing spec. The baseline and confirmed removed-API inventory inform compatibility changes; do not claim the historical performance root cause is known from documentation alone.

Run protocol (both versions, sequentially, same machine, Chrome, and development build):

- Run each spec alone, then all three specs in one run: **four runs per version, eight in total**, plus reruns needed to verify fixes. No warm-up, repeated measured runs, medians, or open-mode runs.
- Database reset is **not** routine. Tests clean up the data they add, so the same specs can normally be rerun. Ask the user to run the reset only when needed: after an interrupted or hang-stopped run, after a failure that skipped cleanup, or while 16.x task-based database operations are still broken. The user runs it manually.
- Record each run as one row in the [progress log](progress-log.md) run log (Cypress version, pass/fail/skip counts, Cypress-reported duration, hang stops, reset requests). Record each root-caused error as a finding. Disclose the `keystrokeDelay` default change and the cost-planning isolation exception when reporting.

Follow the flaky-test skill: scanner findings are heuristic, not proof; register intercepts before triggers; replace waits only after identifying the condition they cover; preserve retryable assertions. The pilot establishes feasibility, not stability. Full-suite verification belongs after the go decision and suite migration.

### Stop and alternative-tool decision

If 16.x still makes local tests unusably slow, times out, or cannot complete the selected workload, stop expansion. Diagnose the reproduced blocker, state a single hypothesis, and test one focused change at a time. Agree on a bounded follow-up before further attempts; “try everything” is not an unlimited tuning mandate.

If no acceptable working setup is demonstrated after that investigation, record **no-go** in the progress log history and ask for a separate evaluation of Playwright or another OSS E2E tool. Do not migrate the rest of the Cypress suite or update Docker/CI first. Alternative-tool implementation and any claim that it will be faster are outside this plan.

Rollback must restore a coherent local checkpoint: tests/configuration, `package.json`, lockfile, compatible Cypress binary/runtime, and user-managed database fixtures. Container/CI references remain untouched until the last phase. Never restore unrelated user changes.

## Execution readiness: deliberately outstanding

The user authorized documentation and static checks only on 2026-12-17 and left Harja readiness unconfirmed. Node/npm and scanner checks passed. The user subsequently confirmed Chrome works through `npx cypress run --browser chrome` in their terminal; no browser installation or separate executable-path investigation is required. This is a user-reported browser check, not a recorded pilot baseline or permission for agent-run tests.

Before baseline: obtain fresh confirmation of Harja REPL and unoptimized dev build, database endpoint/write permission, attachment fixtures and other seeded data, reset procedure, and continued acceptance of the documented hang bound. Record the browser version from Cypress's run output; verify Cypress package/binary alignment and unchanged source/package checkpoint. `psql` is on PATH, but no connection or database operation has been attempted by the agent. Keep `CYPRESS_tietokantaKontti` unset and confirm both legacy helpers resolve to the intended host endpoint.

These are execution gates, not permission to discard earlier scope decisions or silently reset the shared database. Record confirmations and future baseline results in the [progress log](progress-log.md); no Cypress baseline or target execution is claimed.

## References

- [Offline reference package](references/README.md) — condensed, task-specific summaries with sources and limitations.
- Project skill: [fixing-cypress-flaky-tests](../../../.github/skills/fixing-cypress-flaky-tests/SKILL.md), especially [removed APIs](../../../.github/skills/fixing-cypress-flaky-tests/references/removed-apis.md) and [gotchas](../../../.github/skills/fixing-cypress-flaky-tests/references/gotchas.md).
- [Official migration guide](https://docs.cypress.io/app/references/migration-guide) — review every crossed major.
- [Cypress.env migration](https://docs.cypress.io/app/references/migration-guide/migrating-away-from-cypress-env).
- [Installation and system requirements](https://docs.cypress.io/app/get-started/install-cypress).
- [Retry-ability](https://docs.cypress.io/app/core-concepts/retry-ability).
- [npm latest-release metadata](https://registry.npmjs.org/cypress/latest) — resolve and pin a stable 16.x again at implementation time.
