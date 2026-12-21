# Cypress 10.2.0 to 16.x — local feasibility pilot

Execute through the [execution guide](execution-guide.md); its operating boundaries apply to every reader of this plan.
Current readiness, run results, and blockers: progress log [Current state](progress-log.md#current-state).
Offline reference index and source register: [references/README.md](references/README.md).

## Goal and scope

Determine whether the latest stable Cypress `16.x` can make local Harja E2E testing usable and preferably faster than the pinned `10.2.0`. A successful local pilot is a prerequisite for migrating the rest of the suite. Docker and GitHub Actions integration are the final phase, after the complete suite works locally.

Problem: according to the user, **all tests**, not one known slow spec, became extremely slow and usually timed out on the versions tried after 10.2.0, making Cypress practically unusable. The exact versions and cause are not established. The user tested a 12+ major and ruled out `testIsolation` as the cause. The user's leading hypothesis is the Cypress HTTP proxy: the unoptimized local ClojureScript build issues a very large number of HTTP requests, which may overload the proxy until tests time out. Cypress 16's native Chrome networking makes this hypothesis directly testable; its suitability is unproven, and a newer major is not evidence of improved performance. Select representative workloads rather than claiming to have identified the historical reproducer.

Recheck the latest stable **16.x** before implementation (offline reference target: [version changes](references/version-changes.md)), respect `.npmrc` release-age restrictions, and pin the exact version in `package.json` and `package-lock.json`. Do not automatically follow a future major.

The pilot is a **quick feasibility check**, not a benchmark. There is no fixed numerical threshold and no measurement protocol: the user watches the runs and judges whether 16.x is clearly fast or slow and whether the upgrade is worthwhile. The primary question is whether 16.x is usable for local development at all. Exact commands: [run protocol](references/run-protocol.md).

## Mandatory operating boundaries

Owned by the [execution guide](execution-guide.md#mandatory-operating-boundaries).

## Agreed pilot: three complete specs

| Spec under `cypress/e2e/` | Active tests | Focus and reason for selection |
| --- | --- | --- |
| `s3_nakymien_avaus.cy.js` | 15 | Repeated startup/navigation, main and contract tabs, report loading, request waits, dropdowns, and rerenders. Its cost-planning initialization writes to the database; it is not read-only smoke coverage. |
| `s1_mhu_kustannussuunnitelma.cy.js` | 22 | Primary stress workload: large editable tables, typing/focus/blur, monthly and future-year copying, repeated save requests, Transit/index calculations, scrolling, reload, and persisted totals. More representative than the narrower 2024 compensation-only spec. |
| `s2_sanktiot.cy.js` | 19 | Side-panel forms, dates, dropdowns, validation, create/read/edit, attachment upload/persistence, historical/current contract variants, and cleanup tasks. |
| **Total (source declarations at source checkpoint `91d169f7f3`)** | **56** | Not executed results; this table is the only current test-count inventory. |

Run all active tests in each file, including cleanup and final persisted-value assertions. Existing commented-out cases are not new pilot requirements, but must be listed as pre-existing coverage gaps. Do not add `.only`, `.skip`, grep filtering, or select only easy suites. Remaining specs, bonuses, additional cost-planning variants, other browsers, and container/CI execution are outside the pilot.

The user approved preserving existing browser-state dependencies initially. Keep `testIsolation: true` for navigation and sanctions; wrap **all existing suites in the cost-planning file** in one enclosing suite configured with `{ testIsolation: false }`. Preserve hook scope, order, assertions, and all its active cases. Do not set global `testIsolation: false`; browser isolation also does not reset the database. If another spec needs an exception, demonstrate its browser-state dependency and obtain a separate decision first.

This is explicitly a local compatibility/performance pilot with one approved exception, **not validation of independent tests or Cypress defaults throughout the suite**. Reconsider `testIsolation: true` refactoring after the local go decision.

## Shared support: inspect all loaded modules, migrate necessary paths

The selected specs collectively load all six JavaScript support files. That requires reviewing them all, not rewriting every function before the pilot. Per-file treatment: [Local pilot surfaces](references/harja-integration-map.md#local-pilot-surfaces).

Classify findings as **evaluated at import**, **called by the pilot**, or **unreachable in the pilot**. Fix import-time incompatibilities and all invoked removed APIs before acceptance. A removed API inside an uncalled function does not execute just because its file is imported; retain a deferred inventory for full migration. Do not require zero scanner findings across unexecuted helper code as a pilot exit condition. Database task rules: [API contract](references/api-migration.md#pilot-task-contract).

## Implementation phases — One phase at time

Use one isolated migration branch and jump directly **10.2.0 → latest stable 16.x**, first for a small pilot. Do not install or validate intermediate majors as routine milestones. Read the breaking changes for **every** crossed major and apply those relevant to configuration, loaded support code, plugins, and the selected tests.

This deliberately departs from the official guide's major-by-major recommendation: the reported intermediate-version slowdown makes that route costly without answering the immediate question. Limit the risk through a small scope, a quick 10.2.0 baseline, focused changes, and the user's go/no-go judgement rather than a whole-suite one-shot rewrite. Historical-version bisecting is a separate, optional investigation only if pilot evidence makes it worthwhile.

| Phase | High-level work | Exit gate |
| --- | --- | --- |
| 1. Local prerequisites and 10.2.0 baseline | Freshly confirm Harja/dev build, database and runtime readiness, then run the four unchanged baseline workloads per the [run protocol](references/run-protocol.md#baseline-and-target-sequence). Record them in the [progress log](progress-log.md). | Baseline outcome known; stalled runs are stopped consistently using the defined [hang-observation bound](references/run-protocol.md#hang-observation-bound). If 10.2.0 cannot start or complete, stop for diagnosis/compatible user-prepared setup rather than losing the comparator. |
| 2. Minimum local compatibility migration | Review relevant 11–16 changes, pin package/lock/binary, migrate configuration and invoked helper/task paths, and add the approved cost-planning isolation boundary. Reproduce blockers before focused fixes. | All selected files execute on 16.x without config/removed-API errors; the complete workload in the scope table is retained. Other tests may still be incompatible. No Docker/CI changes. |
| 3. Local feasibility and decision | Run the same four workloads on 16.x per the [run protocol](references/run-protocol.md#baseline-and-target-sequence). Diagnose reproduced failures and stalls without speculative tuning. The user checks `cypress open` manually outside the pilot. | User decides go/no-go/inconclusive from the observed runs. No automatic expansion. |
| 4. Remaining suite, local only — after explicit go | Inventory remaining helpers/specs; migrate API/style in small batches with no lost assertions. Revisit state dependence and the isolation exception without making an independence overhaul an implicit pilot prerequisite. Verify affected batches, then the whole suite locally. | Entire suite works locally on 16.x, performance is acceptable, remaining exceptions/gaps are explicitly resolved or accepted, and the user approves final integration work. |
| 5. Docker/CI integration and rollout — last | Only now align Cypress image/global binary, launchers, digests, caches, shards, reporter/artifact handling, and instructions. User manually builds/runs the image. Verify intended CI browser/shard execution and artifacts before switching shared references. | Local full-suite acceptance already exists; user confirms the image and CI results. Record exact package/image/browser/runtime versions and retain rollback. |

A missing host prerequisite is a setup blocker, not permission to install dependencies, substitute a Cypress container, or start services.

## Implementation constraints

- **Configuration first:** Review all applicable 11–16 changes, not just scanner results: isolation/session settings, video defaults, origin handling, removed options, and Node/browser/OS requirements. Keep necessary existing behavior explicit. Cypress 16's native Chrome/Edge networking is a reason to test, not proof that the historical slowdown is fixed; memory and visibility changes also need observation rather than speculative tuning.
- **Workload realism:** Run against the normal local development build (unoptimized ClojureScript with many separately loaded files), because the suspected proxy bottleneck depends on request volume. An optimized build would not exercise the hypothesis.
- **Accepted confounder:** The `keystrokeDelay` default changes from 10 ms to 0. Record it, but do not compensate; usability is the first question.
- **Flakiness scope:** Keep migration compatibility work separate from a broad suite cleanup. Fix only reproduced failures and directly necessary prerequisites. Do not increase timeouts, add retries, add `force: true`, or introduce fixed waits to make the migration appear successful.

## Verification approach

### Acceptance rules

| Dimension | Required evidence before go |
| --- | --- |
| Functional compatibility | On 16.x, each spec passes alone and the complete workload from the scope table passes in one combined run. No new skips, dropped assertions, retries, or increased timeouts. Pre-existing 10.2.0 failures are noted and diagnosed, not excluded. |
| Speed and usability | No measurement protocol. The user compares the observed 10.2.0 and 16.x runs (Cypress-reported durations are enough) and judges whether 16.x is clearly usable and worthwhile. No run stops at the [hang-observation bound](references/run-protocol.md#hang-observation-bound). |
| Interactive development | Outside the automated pilot: the user verifies `cypress open` manually. Run-mode success is not proof of open-mode responsiveness or stability. |

Before pilot code changes, run the 10.2.0 baseline. For each behavioral failure: reproduce it, read the full error, inspect recent changes, identify the root cause, make one focused change, and rerun the failing spec. The baseline and confirmed removed-API inventory inform compatibility changes; do not claim the historical performance root cause is known from documentation alone.

Run protocol (both versions, sequentially, same machine, pinned test browser, and development build):

- Run each spec alone, then all three specs in one run: **four runs per version, eight in total**, plus reruns needed to verify fixes. No warm-up, repeated measured runs, medians, or open-mode runs.
- Database reset: [Fixtures and reset](references/run-protocol.md#fixtures-and-reset). Run records: [Run record](references/run-protocol.md#run-record).
- Disclose the `keystrokeDelay` default change and the cost-planning isolation exception when reporting. No full-suite, open-mode, or default-isolation claim follows from this pilot.

Diagnose and fix per the [flake discipline](references/diagnosis.md#flake-discipline). A persistent local compatibility/performance failure is **no-go**: stop the remaining migration and Docker/CI work, then request a separate tool evaluation.

### Stop and alternative-tool decision

If 16.x still makes local tests unusably slow, times out, or cannot complete the selected workload, stop expansion. Diagnose the reproduced blocker, state a single hypothesis, and test one focused change at a time. Agree on a bounded follow-up before further attempts; “try everything” is not an unlimited tuning mandate.

If no acceptable working setup is demonstrated after that investigation, record **no-go** in the progress log history and ask for a separate evaluation of Playwright or another OSS E2E tool. Do not migrate the rest of the Cypress suite or update Docker/CI first. Alternative-tool implementation and any claim that it will be faster are outside this plan.

Rollback: keep the baseline manifests and lockfile, tests/configuration, compatible Cypress binary/runtime, user-managed database fixtures, and image reference as a coherent checkpoint. Restore only migration-owned changes, never unrelated user work. Container/CI references and the shared image/digest stay untouched until acceptance in the last phase.

Handoff: the [progress log](progress-log.md) states the runs performed, the isolation exception, every acceptance result, and remaining uncertainty. A pilot go authorizes only the next user-approved local-suite migration, not image work; Docker/CI image and environment preparation belongs to the final phase after full local acceptance.

## References

- [Offline reference package](references/README.md) — condensed, task-specific summaries with sources and limitations.
- [Official migration guide](https://docs.cypress.io/app/references/migration-guide) — review every crossed major.
- [Cypress.env migration](https://docs.cypress.io/app/references/migration-guide/migrating-away-from-cypress-env).
- [Installation and system requirements](https://docs.cypress.io/app/get-started/install-cypress).
- [Retry-ability](https://docs.cypress.io/app/core-concepts/retry-ability).
- [npm latest-release metadata](https://registry.npmjs.org/cypress/latest) — resolve and pin a stable 16.x again at implementation time.
