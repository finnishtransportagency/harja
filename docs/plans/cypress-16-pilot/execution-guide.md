# Cypress 16 pilot — execution guide

Entry point for executing the [pilot plan](plan-cypress-16-migration.md). It selects the work; it grants no approval.

## Start here

1. Read this whole guide.
2. Read [progress-log.md](progress-log.md) from the top through `## Open findings` (the whole file is acceptable). Read Run log rows and resolved findings only by ID when a card or finding names them, for example `rg -n '^\| (R-00[4-6]|F-010) ' docs/plans/cypress-16-pilot/progress-log.md`.
3. Select the card named by `Next card` in [Current state](progress-log.md#current-state). Read only that card's files, whole.
4. On a concrete failure, read [diagnosis.md](references/diagnosis.md).

## Mandatory operating boundaries

1. Before each execution phase, ask the user to confirm that the required Harja setup is running; stop until confirmed. A previous session's confirmation is not sufficient.
2. Never start Harja, a Leiningen REPL, Docker containers, or database services. If anything is unavailable, stop and ask the user to prepare it.
3. Documentation work authorizes no Cypress runs, installations, migration changes, image builds, or container starts. Each phase needs its own approval.
4. Before database-writing tests, freshly confirm the target, write permission, fixtures, authentication, and reset procedure. Target: host `localhost:5432`, database and role `harja`; `harjadb` is the container, not the database (F-009). It is shared development data, not disposable; historical permission and cleanup do not make writes harmless.
5. Test-process writes stay inside the project or the approved temporary directory. Every Cypress invocation, including install/version/info/verify, uses project-local `CYPRESS_CACHE_FOLDER` (`node_modules/.cache/Cypress`); the scripts apply it, and a separately approved install sets it explicitly. The binary cache alone is not filesystem isolation. Do not use, inspect, or delete the earlier default cache. Stop on a sandbox denial and request a policy/setup correction; no bypass or automatic replay. The only exception is Xvfb's own `/tmp` locks/sockets ([virtual display](references/run-protocol.md#sandbox-virtual-display-practice)).
6. Route: host Cypress/Chrome and host `psql` to the developer-started PostgreSQL container on `localhost:5432`. The legacy probe selects host `psql`, which proves neither connection health nor database identity. Both migrated tasks use the same explicit route; no Docker probing, container start, or route fallback.
7. Docker/CI surfaces (Cypress Dockerfiles, images, launchers, workflows, shards, caches, artifacts) stay unchanged until the final phase. If host execution is unavailable, stop for the user; do not move Docker/CI work into the pilot.
8. In the final phase the user builds and runs the image; never trigger an image build/publish workflow.
9. Run Cypress only through the saved runner after the confirmation gate, except a separately approved `cypress install` per the [configuration reference](references/configuration-and-installation.md#package-and-binary-are-separate). The runner applies the [prelude](references/run-protocol.md#mandatory-shell-prelude) and empty `DISPLAY`; it authorizes no installation.

## Session protocol

- Approvals are per session and per step; ask before each. They are never inherited from earlier sessions or from this guide.
- Run `varmista` once per phase. Rerun it only after a change of phase, source/dependencies, browser, database target, services, or sandbox setup, or a failed prerequisite. A failed prerequisite is a hard stop, even when runs are approved.
- Each started run gets the next free R-ID (the `aja` draft row). Startup failures are not baselines; never record an unstarted command as a run.
- Record runs, root-caused findings, and Current state. Omit routine setup troubleshooting and unchanged session-end entries. Tag framework-independent findings `e2e-general` (useful for a later Playwright evaluation).
- Never write [decisions.md](decisions.md) without a user decision.
- Finish with: changed files, exact commands and results, the guard size table, blockers, next card.

## Compaction rules

- **Replace, do not append.** Edit the owner in place and delete the superseded text in the same edit.
- **Find the owner first.** Before adding a fact, run `git grep -n '<key term>' -- docs/plans/cypress-16-pilot`; if an owner exists, edit it or link to it.
- **Rules, not history.** Plan, guide, and references state current rules only: no dates, no "was/now/previously/changed", no reasons for an edit. Evidence goes into a finding, approvals into `decisions.md`, run results into the Run log.
- **Progress log.** Rewrite `## Current state` whole at the end of every session; it names the next card and the phase-start commit. One Run log row per started run, short Notes; details go into a finding. A finding states each fact once. On resolution rewrite it in resolved form (symptom; root cause; tried-and-failed routes; remedy and where it lives; scope limit) and move it from `## Open findings` to `## Resolved findings`.
- **Representation.** Tables for repeated structure; R-/F-IDs instead of restating results; commands only in their owner; no session narrative; no setup troubleshooting that would not prevent a repeat failure.
- **Delete test.** Delete text when an owner already states it; it is history outside the log files; it describes a change instead of a rule; it repeats an approval in `decisions.md`; it restates a count or version owned by Current state or a run row; or it is resolved troubleshooting with no prevention value.
- **Keep test (wins).** Keep rules, prohibitions, commands, stop conditions, and evidence of failed routes. When unsure, keep it and report it in the session summary.
- **Limits.** The [documentation guard](scripts/README.md#documentation-guard) enforces them: `node docs/plans/cypress-16-pilot/scripts/tarkista-dokumentit.cjs`. On a guard failure, compact; never raise a limit. Changing a limit is a user decision recorded in `decisions.md`.

## P1 Baseline

- **Tier:** standard (scripted hard stops).
- **Approvals:** fresh readiness; `chrome asenna` separately; the `aja baseline sarja` series once.
- **Read:** this guide, progress-log, [run-protocol](references/run-protocol.md).
- **Do:**
  1. `bash docs/plans/cypress-16-pilot/scripts/pilotti.sh chrome tarkista`
  2. Only if missing and approved: `bash docs/plans/cypress-16-pilot/scripts/pilotti.sh chrome asenna`, then repeat step 1.
  3. With separate preparation approval, `bash docs/plans/cypress-16-pilot/scripts/pilotti.sh chrome sovita`; it creates only the [version-output adapter](scripts/README.md#test-browser), not a browser installation. Then `bash docs/plans/cypress-16-pilot/scripts/pilotti.sh varmista baseline silta`.
  4. The [baseline series](references/run-protocol.md#pilot-run-commands) (`aja baseline sarja`); inspect every run summary. Expected counts: [Agreed pilot](plan-cypress-16-migration.md#agreed-pilot-three-complete-specs), as in R-004–R-006.
  5. Apply the [Compaction rules](#compaction-rules); the guard exits 0.
- **Stop:** any non-zero exit, count mismatch, new error, or a spec using over half its [bound](references/run-protocol.md#hang-observation-bound): stop, record, hand to the strong tier.
- **Record:** one R-row per run; findings; Current state.
- **Exit:** four runs on the pinned browser recorded. Then [PC](#pc-compaction).

## P2 Packages and config

- **Tier:** strong.
- **Approvals:** phase 2 implementation; `npm install` and `cypress install` separately.
- **Read:** this guide, progress-log, [plan](plan-cypress-16-migration.md), [configuration-and-installation](references/configuration-and-installation.md), [version-changes](references/version-changes.md).
- **Do:**
  1. Check the latest stable 16.x online, respecting the `.npmrc` release age; offline, agree on 16.3.0 with the user.
  2. `npm install --save-dev --save-exact cypress@<version>`
  3. In a separate call: `DISPLAY= CYPRESS_CACHE_FOLDER="$PWD/node_modules/.cache/Cypress" npx cypress install`
  4. Apply the [configuration checklist](references/configuration-and-installation.md#configuration-migration-checklist) and the relevant [version changes](references/version-changes.md).
  5. `bash docs/plans/cypress-16-pilot/scripts/pilotti.sh varmista target silta`
  6. Apply the Compaction rules; the guard exits 0.
- **Stop:** `.npmrc` release-age block, missing prerequisite, configuration error.
- **Record:** exact versions in Current state; config changes and findings.
- **Exit:** exact versions and configuration changes documented. Then PC.

## P3 Database tasks

- **Tier:** strong; an independent strong-tier reviewer before any database-writing validation.
- **Approvals:** fresh write permission for each validation run.
- **Read:** this guide, progress-log, [api-migration](references/api-migration.md), [integration map](references/harja-integration-map.md), run-protocol.
- **Do:**
  1. Implement `alustaKanta`, then `siivoaSanktiotKannasta`, one at a time per the [task contract](references/api-migration.md#pilot-task-contract).
  2. Give the reviewer the contract, the diff, the SQL-step inventory, non-writing check results, and one question; resolve its findings.
  3. Validate each task with one approved `aja target <workload> silta --vahvistettu` whose spec invokes it. Database-writing runs never run in parallel.
  4. Apply the Compaction rules; the guard exits 0.
- **Stop:** unclear contract; a partial-completion failure (inspect state, ask the user to reset).
- **Record:** runs, findings, review outcome.
- **Exit:** review done; validation recorded. Then PC.

## P4 Specs and support

- **Tier:** strong.
- **Approvals:** each validation run separately.
- **Read:** this guide, progress-log, plan, integration map, version-changes, diagnosis, run-protocol.
- **Do:**
  1. Run the [static scan](references/diagnosis.md#static-scan).
  2. Classify matches as import-time, invoked, or deferred.
  3. Add the cost-planning isolation wrapper ([Agreed pilot](plan-cypress-16-migration.md#agreed-pilot-three-complete-specs)).
  4. Fix only reproduced failures ([flake discipline](references/diagnosis.md#flake-discipline)).
  5. Phase 2 exit run: each spec once with `aja target <workload> silta --vahvistettu`.
  6. Apply the Compaction rules; the guard exits 0.
- **Stop:** an unreproduced issue, or a fix that needs a speculative workaround.
- **Record:** runs, findings, deferred inventory.
- **Exit:** the plan's phase 2 exit gate is met. Then PC.

## P5 Feasibility

- **Tier:** standard for runs; strong for diagnosis.
- **Approvals:** fresh phase 3 readiness; the `aja target sarja` series once.
- **Read:** this guide, progress-log, run-protocol, plan; diagnosis on failure.
- **Do:**
  1. `bash docs/plans/cypress-16-pilot/scripts/pilotti.sh varmista target silta`
  2. The [target series](references/run-protocol.md#pilot-run-commands) (`aja target sarja`), inspecting every run summary.
  3. Report per the plan's [Acceptance rules](plan-cypress-16-migration.md#acceptance-rules).
  4. Apply the Compaction rules; the guard exits 0.
- **Stop:** as P1.
- **Record:** runs, findings, the user's decision.
- **Exit:** the user decides go/no-go/inconclusive. Then PC.

## PC Compaction

- **Tier:** strong, fresh session (the phase session is biased toward keeping what it wrote).
- **Approvals:** none for documentation edits; no runs.
- **Read:** this guide; `git diff --stat <phase-start>..` and `git diff <phase-start>.. -- docs/plans/cypress-16-pilot`. `<phase-start>` is the commit in Current state; for uncommitted changes diff against it including the working tree. Read other files only where a hunk touches them.
- **Do:**
  1. Apply the delete and keep tests to every added or changed hunk. Check the owner sections named by the phase's new findings for text the findings made obsolete.
  2. Run the guard. Report the size table before and after and the net byte change per file. Non-log files shrink or stay level unless the phase added a rule; justify any growth in one line.
  3. Rewrite Current state: next card; phase-start commit for the next phase is HEAD after the user commits.
  4. No Cypress, npm, or database commands. Edit only under `docs/plans/cypress-16-pilot/`, never scripts.
- **Stop:** a deletion would lose a preserved fact class: keep it and report.
- **Exit:** guard exits 0; net byte change reported; Current state names the next card.

## Later work

Phases 4–5 of the plan need separate approval and their own plan; do not preload container/CI material. Tier note: "standard" relies on the scripts' hard stops (F-007: a model continued past a failed prerequisite); "strong" is required where judgement or code changes are needed. The user picks the model for each tier.
