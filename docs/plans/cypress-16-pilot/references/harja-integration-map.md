# Harja integration map

Snapshot: pilot source observations 2026-12-17 at `91d169f7f3`; container/CI notes are an earlier snapshot.
Upstream changes before that checkpoint: `70716ad5a0` removed `tietokantaKontti` routing; `3fdc551a42` added attachment coverage and link cleanup; `51b67f67e3` added unit-price cleanup to `alustaKanta`.

Paths are relative to the repository root; re-read files before implementation. This is a navigation map, not a full runtime audit.

## Local pilot surfaces

| File/path | Observed behavior | Why it matters; pilot treatment |
| --- | --- | --- |
| `package.json`, `package-lock.json` | Exact Cypress 10.2.0; Node 24/npm 11 declarations; `transit-js` dependency | Update pin and lock coherently; retain application dependencies. |
| `.npmrc` | Lifecycle scripts disabled, minimum release age, restricted git dependencies | Explicit binary installation; no policy bypass. |
| `cypress.config.js` | CommonJS `defineConfig` with `setupNodeEvents` delegating to `cypress/plugins/index.js`, JUnit reporter, `watchForFileChanges: false`, `e2e.pageLoadTimeout: 180000`, base URL localhost:3000 | Start from actual config, not a generated replacement. Configure the exact target and normal support loading. |
| `cypress/plugins/index.js` | Empty exported Node event function; registers no tasks | Register the purpose-specific database tasks here through the existing `setupNodeEvents` delegation; no competing plugin entry point. |
| `cypress/support/e2e.js` | Imports `taulukkoFns` and `commands` globally | Even a small `--spec` selection loads shared support; import-time failures can block all selected tests. Preserve normal support loading. |
| `cypress/support/commands.js` | Table/dropdown custom commands; `terminaaliKomento` uses removed `cy.exec()` and reads `code`/`stdout`; database writes elsewhere in file | Review custom commands used by the pilot. Replace the pilot helpers' shell-prefix discovery with named database tasks; no generic execution compatibility shim. Uncalled legacy functions can remain for phase 4. |
| `cypress/support/taulukkoFns.js` | Synchronous table traversal and custom-command retry behavior | Change only when a reproduced pilot failure requires it. |
| `cypress/support/kustannussuunnitelmaFns.js` | Many database setup/cleanup executions | Imported by navigation and cost-planning tests; the selected navigation spec also modifies the database. Migrate the complete current `alustaKanta`, including unit-price cleanup; preserve order, database effects, chain completion, Transit parsing, and assertions ([task contract](api-migration.md#pilot-task-contract)). |
| `cypress/support/apurit.js` | Shared navigation helpers and database executions | Pilot calls `avaaHarjaTimeoutilla` through direct/transitive imports; its separate sanctions-cleanup functions are not invoked by these three specs and need no migration merely because the module is imported. |
| `cypress/support/sanktiotJaBonuksetFns.js` | Sanctions cleanup chooses `kohde` or fallback `perustelu`, deletes attachment links before quality deviations, and uses `terminaaliKomento` | Migrate current sanctions cleanup with these semantics, not obsolete routing; retain navigation behavior. Bonus cleanup is not invoked by this pilot. |
| `cypress/support/index.d.ts` | Custom command declarations | Update if affected custom-command signatures change; a typing change is not evidence of runtime compatibility. |
| `kaynnista_cypress.sh` | Installs npm dependencies if absent, explicitly installs binary, opens Cypress | User's local workflow; do not execute as a shortcut during documentation work. |
| `start-cypress-in-docker.sh` | Starts a Docker container using mutable `latest`, mounts checkout, calls global Cypress with Chrome | User-only execution; different binary source from local `npx`. |

## Pilot selection implications

The selected complete files are listed below. Current declaration counts are maintained only in the [plan's scope table](../plan-cypress-16-migration.md#agreed-pilot-three-complete-specs):

- `cypress/e2e/s3_nakymien_avaus.cy.js`: broad navigation and `beforeEach` visits. It imports cost-planning helpers and calls `alustaKanta` for `Rovaniemen MHU testiurakka (1. hoitovuosi)`. Fixed waits, forced interactions, and commented-out coverage remain pre-existing findings, not authorization for broad cleanup.
- `cypress/e2e/s1_mhu_kustannussuunnitelma.cy.js`: primary heavy-table/save/reload workload. `alustaKanta` targets `KOPIO POP MHU Suomussalmi 2024-2029`. Existing suites share browser/database state; an enclosing-suite `testIsolation: false` exception is approved for this file, not global configuration.
- `cypress/e2e/s2_sanktiot.cy.js`: side-panel/date/validation/create/read/edit and attachment upload/persistence coverage. Contracts include Kajaani MHU25, Sodankylä MHU26, Suomussalmi MHU24, and Oulu MHU19. Freshly confirm seeded data and attachment-storage prerequisites before running.

Source declaration counts are not executed results. The historical regression affected all tests according to the user; no unique slow reproducer was identified. Bonuses and other cost-planning variants are deferred.

The import closure is `e2e.js → commands.js + taulukkoFns.js`; navigation/cost planning also import `kustannussuunnitelmaFns.js → apurit.js + transit-js`; sanctions import `sanktiotJaBonuksetFns.js + apurit.js`. All six JavaScript support files load, but not every exported function runs. Prioritize evaluated import-time code and invoked operations; migrating every helper body is not a pilot prerequisite.

The invoked database work is `alustaKanta` and sanctions cleanup, plus legacy `terminaaliKomento` discovery. The [task contract](api-migration.md#pilot-task-contract) owns the current SQL-step inventory and result model. Retain a deferred inventory for uncalled bonus cleanup, POT commands, and separate `apurit.js` cleanup; static findings there do not demonstrate pilot failure.

Local Cypress runs on the host. The runner rejects `/usr/local/bin/docker`, so both existing helpers' shared probe selects host `psql`; that alone does not verify database identity (user-supplied identity evidence: F-009 in the progress log). Migrated tasks use the confirmed endpoint explicitly without probing/fallback; retain effective-target validation and write authorization before mutations. Current source does not support `tietokantaKontti`; do not silently treat an alternate-target input as effective.

Run status and open gates live only in the [progress log](../progress-log.md#current-state).

## Scanner snapshot

Snapshot: 2026-12-17 at source checkpoint `91d169f7f3`, Node 24.22.1 / npm 11.19.1; project-local skill scanner over the selected specs, support, and configuration, default rule set, no `--strict` or suppressions, both majors exit 0, 12 files, **131 findings** each.

| Rule | Major 10 | Major 16 |
| --- | --- | --- |
| CY001 fixed wait | 17 warn | 17 warn |
| CY004 forced action | 21 warn | 21 warn |
| CY005 chain after action | 55 warn + 1 info | 55 warn + 1 info |
| CY007 removed/changed API | 32 warn | **32 error** |
| CY008 conditional on DOM | 1 warn | 1 warn |
| CY010 cleanup in after-hook | 4 info | 4 info |
| **Total** | 131 | 131 |

Only CY007 severity differs: all its findings are `cy.exec()` calls; no `Cypress.env()` call remains. Findings per file (major 16): `s2_sanktiot.cy.js` 60, `kustannussuunnitelmaFns.js` 21, `apurit.js` 15, `commands.js` 15, `s1_mhu_kustannussuunnitelma.cy.js` 11, `sanktiotJaBonuksetFns.js` 5, `s3_nakymien_avaus.cy.js` 4. These are before-migration heuristic counts, not confirmed defects.

Snapshot: [static scan](diagnosis.md#static-scan) inventory baseline at HEAD `d6efb954d7` (2026-12-23): 71 lines; `cy.exec(` 32 (= CY007), `force: true` 21 (= CY004), numeric `cy.wait(` 18 (CY001 reported 17; the counting differs, read the code). CY005 chain shapes are not inventoried; P4 classifies them by reading the code.

## Container and CI surfaces

Deferred in their entirety until the pilot receives explicit go **and** all remaining specs/helpers are migrated and accepted locally. Do not move this phase earlier when a host prerequisite is missing. Local launchers use both local `npx` and a globally installed container binary; version alignment must cover both execution paths.

| File/path | Observed behavior / handoff |
| --- | --- |
| `tools/docker/cypress/Dockerfile` | Node 26 Debian 13; global Cypress from `NPM_CYPRESS_VERSION`; explicit install/verify; shared readable root cache; `postgresql-client`; Chrome/Edge; final `node` user. Rebuild needed for target Cypress, not necessarily a base change. |
| `tools/docker/cypress/build-image.sh` | Reads exact version from root package manifest and passes build argument. User executes build; verify invocation working directory from the script. |
| `tools/docker/cypress/entrypoint.sh` | Logs identity and executes supplied command. Does not itself synchronize local/global Cypress versions. |
| `tools/docker/docker-compose.ci.yml` | Cypress image is pinned by digest even though tag says `latest`; host network, `node` user, workspace mount, browser/spec variables, global `cypress run`. **Changing the registry tag alone will not update this digest.** |
| `.github/actions/start-cypress/action.yml` | Pulls image, prepares writable screenshot/video/download/JUnit folders, starts one-off Compose container with `--no-deps`. User-only manual execution for this migration; no workflow dispatch as a substitute. |
| `.github/workflows/reusable_run_app_tests.yml` | Filename-based three-shard spec selection `s${shard}_*.cy.js`; `transit-js` installation; JUnit publishing and failure-artifact upload paths. Preserve existing sharding and dependency resolution. |
| `.github/workflows/build_test_docker_images.yml` | Reads exact Cypress version from `package.json`; supports tagged publication and optional latest update. Do not trigger automatically. |

Compose already sets `CYPRESS_VIDEO: "false"`, despite video artifact upload paths existing in the workflow. Preserve this deliberate effective setting unless the user chooses otherwise; an upload step alone does not prove videos are expected to be generated.

## Safety invariants

- The user prepares Harja, its compiled frontend, authentication setup, database, and containers. Ask before each execution phase.
- Confirm which database every task will modify, especially for alternate ports/worktrees. No automatic fallback to an unrelated localhost database.
- Tasks may access an already running user-managed database but must never start Harja or containers.
- A candidate image must not replace the shared `latest`/digest before acceptance. Keep the known-good image and baseline environment available.
- Do not combine migration with SQL/data-model changes, sharding redesign, general flake cleanup, or a full runtime/browser overhaul.
