# Cypress 10.2.0 to 16.x — local feasibility pilot

Status: Pilot scope and decision rules agreed on 2026-11-16; host runtime, hang-observation bound, and scanner inventory updated on 2026-11-19; run protocol simplified to a quick feasibility check and [progress log](progress-log.md) introduced on 2026-11-20. Planning only; implementation and execution still require explicit approval and environment confirmation.

Offline companion: [reference index and source register](references/README.md). Start there for configuration, API replacements, Harja integration points, and the pilot runbook without internet access.

**Resuming work:** read the `Current state` section of the [progress log](progress-log.md) first. Record every run, root-caused problem, user decision, and session end there, following its rules. Findings tagged `e2e-general` also support a possible later rewrite to Playwright or another tool.

## Goal and scope

Determine whether the latest stable Cypress `16.x` can make local Harja E2E testing usable and preferably faster than the pinned `10.2.0`. A successful local pilot is a prerequisite for migrating the rest of the suite. Docker and GitHub Actions integration are the final phase, after the complete suite works locally.

The user clarified that **all tests**, not one known slow spec, became extremely slow and usually timed out on previously tried versions after 10.2.0. This made Cypress practically unusable. The exact versions and cause have not been established here. Select representative workloads rather than claiming to have identified the historical reproducer. A newer major version is not evidence of improved performance.

The npm registry currently identifies **16.3.0** as the latest release, checked on 2026-11-16. Recheck the latest stable **16.x** before implementation, respect `.npmrc` release-age restrictions, and pin the exact version in `package.json` and `package-lock.json`. Do not automatically follow a future major.

The pilot is a **quick feasibility check**, not a benchmark (decision 2026-11-20). There is no fixed numerical threshold and no measurement protocol: the user watches the runs and judges whether 16.x is clearly fast or slow and whether the upgrade is worthwhile. The primary question is whether 16.x is usable for local development at all. See the [runbook](references/pilot-runbook.md) for exact commands.

## Mandatory operating boundaries

- Before starting each execution phase, explicitly ask the user to confirm the required Harja setup is running. Stop until confirmed; a previous session's confirmation is not sufficient.
- Never start Harja, a Leiningen REPL, Docker containers, or database services. If anything is unavailable, stop and ask the user to prepare it.
- No Cypress runs, installations, migration changes, image builds, or container starts are part of this planning task. Do not treat an earlier session's setup confirmation as current.
- Before database-writing tests, confirm the target test database, required fixtures, authentication configuration, and the user's reset procedure. Never assume the running development database is safe to modify. Confirmed on 2026-11-19: the target is the local development database `harjadb` (also used by CI and other local work), seeded with the test data the suite needs; tests initialize, create, and clean up their own data, which is normal practice against it.
- The local pilot uses host-installed Cypress and Chrome against a **developer-started PostgreSQL container**. Access to that existing database is a pilot prerequisite, not Cypress-container integration. Observed on 2026-11-19: `/usr/local/bin/docker` does not exist on the host and the user is not in the `docker` group, so `terminaaliKomento`'s `docker ps` probe fails and every current helper runs host `psql -h localhost -U harja harja` against `harjadb`'s published port 5432 (passwordless). No Docker call or `sudo` is involved. The pilot keeps this host-`psql` route explicitly (decision 2026-11-19).
- Leave Cypress Dockerfiles, image builds/references, container launchers, CI workflows, shards, caches, and artifact integration unchanged until the final phase. If host execution is unavailable, stop for the user to prepare it; do not move Docker/CI work into the pilot.
- In the final phase, the user manually builds and runs the Cypress image. Do not trigger an image build/publish workflow.
- Use local `npx --no-install cypress` subset runs after the environment confirmation gate.

## Observed starting point

| Surface | Observation and migration implication |
| --- | --- |
| Dependencies | `package.json` pins Cypress `10.2.0`; its declared Node 24 and npm 11 ranges satisfy Cypress 16's published requirements. User confirmed on 2026-11-19: Node 24.22.1, npm 11.19.1, and Chrome available on the host; Node/npm verified in an NVM-initialized tool shell. |
| Installation | `.npmrc` disables lifecycle scripts. Cypress binary installation must remain explicit; do not weaken this policy. |
| Configuration | `cypress.config.js` already uses `defineConfig` and `setupNodeEvents`, with `http://localhost:3000`, JUnit output, and a 180-second page-load timeout. `cypress/plugins/index.js` currently registers no tasks. |
| Tests | There are 34 specs under `cypress/e2e/`. The selected three contain 55 active `it(...)` declarations: 15 navigation, 22 cost-planning, 18 sanctions. These are source counts, not executed results; the sanctions count rose from 17 to 18 in a 2026-11-17 develop merge. Recount if the specs change again before baseline. |
| State dependence | The cost-planning file opens the page in its first suite's `before`, then later suites edit and inspect accumulated page/database state. Preserve this scenario initially with a file-bounded isolation exception, not a large independence refactor. |
| Removed APIs | Shared helpers and specs call `cy.exec()` for database operations. `commands.js` also checks an execution result's `code` field. `sanktiotJaBonuksetFns.js` reads `Cypress.env('tietokantaKontti')`. These are confirmed migration touchpoints, not a complete audit. |
| Docker | `tools/docker/cypress/Dockerfile` uses Node 26 / Debian 13, installs Chrome and Edge, and installs Cypress globally using a build argument derived from `package.json`. The base platform appears compatible; rebuilding for the new Cypress binary is still required. |
| CI and launchers | CI uses three filename-based shards, a Cypress container, JUnit reports, screenshots, and video artifact paths. Local launchers use both local `npx` and a globally installed container binary. Version alignment must cover both execution paths. |
| Historical blocker | The user reports that versions after 10.2.0 and before 16.x are unbearably slow and cause many timeouts in Harja. This is a reported regression, not a reproduced or diagnosed finding in this planning session. The user has tested a 12+ major and ruled out `testIsolation` as the cause. The user's leading hypothesis is the Cypress HTTP proxy: the local development ClojureScript build issues a very large number of HTTP requests, which may overload the proxy until tests time out. Cypress 16's native Chrome networking makes this hypothesis directly testable. Cypress 16's suitability remains unproven. |
| Planning evidence limits | The initial scanner attempt failed with `node: command not found` (exit 127): the non-interactive tool shell had not loaded the existing NVM installation. Using its Node 24.22.1 binary succeeded: 12 files, 119 heuristic findings with target major 16, exit 0. Rescanned on 2026-11-19 for majors 10 and 16: 125 findings each (exit 0); only CY007 severity differs (warn → error). The increase came from a 2026-11-17 develop merge that added one sanctions test. See the runbook for counts. No Cypress baseline or runtime result exists. |

## Agreed pilot: three complete specs

| Spec under `cypress/e2e/` | Active tests | Focus and reason for selection |
| --- | --- | --- |
| `s3_nakymien_avaus.cy.js` | 15 | Repeated startup/navigation, main and contract tabs, report loading, request waits, dropdowns, and rerenders. Its cost-planning initialization writes to the database; it is not read-only smoke coverage. |
| `s1_mhu_kustannussuunnitelma.cy.js` | 22 | Primary stress workload: large editable tables, typing/focus/blur, monthly and future-year copying, repeated save requests, Transit/index calculations, scrolling, reload, and persisted totals. More representative than the narrower 2024 compensation-only spec. |
| `s2_sanktiot.cy.js` | 18 | Side-panel forms, dates, dropdowns, validation, create/read/edit, historical/current contract variants, cleanup tasks, and the `tietokantaKontti` target-selection guard. Complements table-heavy coverage and exercises the removed environment API. |

Run all active tests in each file, including cleanup and final persisted-value assertions. Existing commented-out cases are not new pilot requirements, but must be listed as pre-existing coverage gaps. Do not add `.only`, `.skip`, grep filtering, or select only easy suites. Other 31 specs, bonuses, additional cost-planning variants, other browsers, and container/CI execution are outside the pilot.

The user approved preserving existing browser-state dependencies initially. Keep `testIsolation: true` for navigation and sanctions; wrap **all existing suites in the cost-planning file** in one enclosing suite configured with `{ testIsolation: false }`. Preserve hook scope, order, assertions, and all 22 test cases. Do not set global `testIsolation: false`; browser isolation also does not reset the database. If another spec needs an exception, demonstrate its browser-state dependency and obtain a separate decision first.

This is explicitly a local compatibility/performance pilot with one approved exception, **not validation of independent tests or Cypress defaults throughout the suite**. Reconsider `testIsolation: true` refactoring after the local go decision.

## Shared support: inspect all loaded modules, migrate necessary paths

The selected specs collectively load all six JavaScript support files. That requires reviewing them all, not rewriting every function before the pilot.

| Surface | Pilot treatment |
| --- | --- |
| `cypress/support/e2e.js` | Global entry point imports `commands.js` and `taulukkoFns.js`; preserve normal support loading. |
| `cypress/support/commands.js` | Review custom table/dropdown commands used by the pilot. Its `terminaaliKomento` performs removed `cy.exec()` calls and checks `code`; replace the pilot helpers' dependence on shell-prefix discovery with named database tasks. Do not add a generic execution compatibility shim. |
| `cypress/support/taulukkoFns.js` | Review synchronous table traversal and custom-command retry behavior. Change only when a reproduced pilot failure requires it. |
| `cypress/support/kustannussuunnitelmaFns.js` | Migrate the complete `alustaKanta` operation (15 execution calls), used by both navigation and cost-planning, to named Node-side setup work. Preserve operation order, database effects, chain completion, Transit parsing, and current assertions. |
| `cypress/support/apurit.js` | Pilot uses `avaaHarjaTimeoutilla` through direct/transitive imports. Uncalled sanctions-cleanup functions do not need migration merely because the module is imported. |
| `cypress/support/sanktiotJaBonuksetFns.js` | Migrate invoked sanctions cleanup (two execution calls) and its target-selection/environment handling. Retain navigation behavior and validation. Bonus cleanup is not invoked by this pilot. |
| `cypress/plugins/index.js`, `cypress.config.js` | Register purpose-specific tasks through the existing `setupNodeEvents` delegation; configure the exact target and normal support loading. No competing plugin entry point. |
| `cypress/support/index.d.ts` | Update if affected custom-command signatures change; a documentation or typing change is not evidence of runtime compatibility. |

Classify findings as **evaluated at import**, **called by the pilot**, or **unreachable in the pilot**. Fix import-time incompatibilities and all invoked removed APIs before acceptance. A removed API inside an uncalled function does not execute just because its file is imported; retain a deferred inventory for full migration. Do not require zero scanner findings across unexecuted helper code as a pilot exit condition.

Database tasks accept structured operation arguments, not SQL or shell commands supplied by specs. Resolve `tietokantaKontti` from the existing input in Node configuration; the database target need not be published to the browser. Default route (no `tietokantaKontti`, base URL port 3000): host `psql -h localhost -U harja harja` for both setup and cleanup. When `tietokantaKontti` is set, keep the existing worktree behavior unchanged (`docker exec <container>` after name validation); preserve the non-default-base-URL guard. Select the route explicitly from configuration, never by probing Docker, and apply one target consistently to setup and cleanup. A failing route must fail the task, not fall back to the other route. See the [API contract](references/api-migration.md).

## Method: direct version jump, strictly ordered phases

Use one isolated migration branch and jump directly **10.2.0 → latest stable 16.x**, first for a small pilot. Do not install or validate intermediate majors as routine milestones. Read the breaking changes for **every** crossed major and apply those relevant to configuration, loaded support code, plugins, and the selected tests.

This deliberately departs from the official guide's major-by-major recommendation: the reported intermediate-version slowdown makes that route costly without answering the immediate question. Limit the risk through a small scope, a quick 10.2.0 baseline, focused changes, and the user's go/no-go judgement rather than a whole-suite one-shot rewrite. Historical-version bisecting is a separate, optional investigation only if pilot evidence makes it worthwhile.

| Phase | High-level work | Exit gate |
| --- | --- | --- |
| 1. Local prerequisites and 10.2.0 baseline | Confirm Harja is running and record current changes. Run each unchanged spec alone, then all three in one run (four runs). Record them in the [progress log](progress-log.md). The scanner inventory was refreshed on 2026-11-19. | Baseline outcome known; stalled runs are stopped consistently using the defined [hang-observation bound](references/pilot-runbook.md#hang-observation-bound). If 10.2.0 cannot start or complete, stop for diagnosis/compatible user-prepared setup rather than losing the comparator. |
| 2. Minimum local compatibility migration | Review relevant 11–16 changes, pin package/lock/binary, migrate configuration and invoked helper/task/environment paths, and add the approved cost-planning isolation boundary. Reproduce blockers before focused fixes. | All three files execute on 16.x without config/removed-API errors; all 55 cases retained. Other tests may still be incompatible. No Docker/CI changes. |
| 3. Local feasibility and decision | Run each spec alone, then all three in one run (four runs), as in phase 1. Diagnose reproduced failures and stalls without speculative tuning. The user checks `cypress open` manually outside the pilot. | User decides go/no-go/inconclusive from the observed runs. No automatic expansion. |
| 4. Remaining suite, local only — after explicit go | Inventory remaining helpers and 31 specs; migrate API/style in small batches with no lost assertions. Revisit state dependence and the isolation exception without making an independence overhaul an implicit pilot prerequisite. Verify affected batches, then the whole suite locally. | Entire suite works locally on 16.x, performance is acceptable, remaining exceptions/gaps are explicitly resolved or accepted, and the user approves final integration work. |
| 5. Docker/CI integration and rollout — last | Only now align Cypress image/global binary, launchers, digests, caches, shards, reporter/artifact handling, and instructions. User manually builds/runs the image. Verify intended CI browser/shard execution and artifacts before switching shared references. | Local full-suite acceptance already exists; user confirms the image and CI results. Record exact package/image/browser/runtime versions and retain rollback. |

Use local `npx --no-install cypress` for every pilot run. A missing host prerequisite is a setup blocker, not permission to substitute a Cypress container or start services.

## Implementation constraints

- **Database commands:** Start with the two invoked shared operations, `alustaKanta` and `siivoaSanktiotKannasta`. Use argument-array process invocation of host `psql` against `localhost:5432` (or the unchanged `tietokantaKontti` container route), validated operation inputs, SQL error propagation (`ON_ERROR_STOP=1`), and serializable results or `null`. Neither pilot operation consumes `stdout`/`code`, so both tasks resolve `null` on success and reject on failure; `terminaaliKomento` is replaced by Node-side target resolution, not given a compatible result shape (see the [API contract](references/api-migration.md)). No arbitrary executor and no Docker probing or fallback between routes. Broader backend routing is deferred.
- **Environment values:** Keep database routing in Node configuration/tasks where possible, preserving the existing `CYPRESS_tietokantaKontti` input. For values genuinely needed in the browser, classify each key before selecting sensitive `cy.env([...])` or public `Cypress.expose()`. Never publish credentials or log them.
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
| Functional compatibility | On 16.x, each spec passes alone and all 55 active cases pass in one combined run. No new skips, dropped assertions, retries, or increased timeouts. Pre-existing 10.2.0 failures are noted and diagnosed, not excluded. |
| Speed and usability | No measurement protocol. The user compares the observed 10.2.0 and 16.x runs (Cypress-reported durations are enough) and judges whether 16.x is clearly usable and worthwhile. No run stops at the [hang-observation bound](references/pilot-runbook.md#hang-observation-bound) (5 min to first spec, 20 min per spec, 3 min teardown). |
| Interactive development | Not part of the pilot. If run mode works, open mode very likely works too; the user verifies `cypress open` manually and reports problems for fixing. |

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

The three specs, user-judged decision rule, explicit run settings, host-`psql` route to `harjadb`, and scoped isolation exception are agreed. Database identity (`harjadb`), test data, and reset procedure were confirmed on 2026-11-19. Before each execution phase, the user still confirms the Harja REPL/dev build is running; database resets happen only on request (see the run protocol). Baseline compatibility remains to be shown. Host Node 24.22.1, npm 11.19.1, and Chrome were confirmed on 2026-11-19. All current helpers (setup and sanctions cleanup) reach `harjadb` through the same host-`psql` route, so baseline routing is consistent; run baseline with `CYPRESS_tietokantaKontti` unset.

Record baseline results in the [progress log](progress-log.md). The hang-observation bound was defined on 2026-11-19. These are execution gates, not unresolved pilot-selection questions. Only static scanner execution (2026-11-16 and 2026-11-19) is recorded; no Cypress baseline or target execution is claimed.

## References

- [Offline reference package](references/README.md) — condensed, task-specific summaries with sources and limitations.
- Project skill: [fixing-cypress-flaky-tests](../../../.github/skills/fixing-cypress-flaky-tests/SKILL.md), especially [removed APIs](../../../.github/skills/fixing-cypress-flaky-tests/references/removed-apis.md) and [gotchas](../../../.github/skills/fixing-cypress-flaky-tests/references/gotchas.md).
- [Official migration guide](https://docs.cypress.io/app/references/migration-guide) — review every crossed major.
- [Cypress.env migration](https://docs.cypress.io/app/references/migration-guide/migrating-away-from-cypress-env).
- [Installation and system requirements](https://docs.cypress.io/app/get-started/install-cypress).
- [Retry-ability](https://docs.cypress.io/app/core-concepts/retry-ability).
- [npm latest-release metadata](https://registry.npmjs.org/cypress/latest) — resolve and pin a stable 16.x again at implementation time.
