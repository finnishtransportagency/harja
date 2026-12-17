# Cypress 16 pilot — progress log

Execution state and material results only. Scope and rules belong in the [plan](plan-cypress-16-migration.md); commands and setup guidance belong in the [runbook](references/pilot-runbook.md).

## Logging rules

- Update `Current state` in place, at most six lines. Do not append routine session summaries.
- Add one row per pilot run and one brief finding per significant compatibility/performance problem. Keep run results; consolidate setup notes instead of logging each command, PATH issue, scanner refresh, or documentation correction.
- Record only decisions that change scope, acceptance, or implementation. Link to reference details rather than repeating them.
- Keep finding IDs stable. Use `open`, `resolved`, `accepted`, or `hypothesis`; tag framework-independent lessons `e2e-general`. No credentials or raw logs.

## Current state

- Phase 1 baseline: not started; no recorded pilot runs or migration implementation.
- Source checkpoint: `kokeile-cypress-v16` / `91d169f7f353e5850a94b7f63af6592557a7cbd2`.
- Runtime: Node/npm verified; user confirmed Chrome works via `npx cypress run --browser chrome` on 2026-12-17.
- Next: fresh Harja/dev-build and database/fixture/reset confirmation, confirm hang bound, obtain execution approval, then R-001.
- Chrome is not a blocker. Previous setup confirmations are not current permission to run tests or modify the database.

## Run log

One row per run: Cypress-reported pass/fail/skip counts and duration; note hang stops, reset requests, and finding IDs.

| ID | Date | Phase | Cypress | Spec(s) | Result | Duration | Notes |
| --- | --- | --- | --- | --- | --- | --- | --- |

## Material findings

| ID | Status / tags | Finding and action |
| --- | --- | --- |
| F-003 | hypothesis · cypress, e2e-general | User reports severe slowdown after 10.2.0; proxy overload from the unoptimized ClojureScript build is unproven. Evaluate 16.x native Chrome networking; do not claim a root cause yet. |
| F-004 | accepted · harja, e2e-general | Cost planning depends on accumulated browser/database state. Approved file-scoped `testIsolation: false`; no suite-wide independence claim. |
| F-005 | open · harja, cypress, e2e-general | Invoked database helpers use removed `cy.exec()`. Migrate to named tasks using the [current contract](references/api-migration.md#pilot-task-contract). |

## Decisions

- Local pilot: three complete specs, direct 10.2.0 → 16.x; four runs per version, user judges usability. Full local-suite acceptance precedes Docker/CI work.
- 2026-12-17 — Chrome availability accepted from the user's manual Cypress run. Documentation/setup history condensed; current scanner/source evidence remains in the references. No additional execution authorized.
