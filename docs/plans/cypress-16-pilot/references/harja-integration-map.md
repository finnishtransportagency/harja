# Harja integration map

Pilot source observations revalidated 2026-12-17 at `91d169f7f3`; container/CI notes remain the earlier snapshot. Paths are relative to the repository root; re-read files before implementation. This is a navigation map, not a full runtime audit.

## Local pilot surfaces

| File/path | Observed behavior | Why it matters |
| --- | --- | --- |
| `package.json`, `package-lock.json` | Exact Cypress 10.2.0; Node 24/npm 11 declarations; `transit-js` dependency | Update pin and lock coherently; retain application dependencies. |
| `.npmrc` | Lifecycle scripts disabled, minimum release age, restricted git dependencies | Explicit binary installation; no policy bypass. |
| `cypress.config.js` | CommonJS `defineConfig`, JUnit reporter, `watchForFileChanges: false`, `e2e.pageLoadTimeout: 180000`, base URL localhost:3000 | Start from actual config, not a generated replacement. |
| `cypress/plugins/index.js` | Empty exported Node event function | Natural registration point for new named database tasks. |
| `cypress/support/e2e.js` | Imports `taulukkoFns` and `commands` globally | Even a small `--spec` selection loads shared support; import-time failures can block all selected tests. |
| `cypress/support/commands.js` | Table/dropdown custom commands; `terminaaliKomento` uses removed execution API and `tulos.code`; database writes elsewhere in file | Replace pilot helpers' shell-prefix dependency with purpose-specific tasks; inspect invoked custom commands. Uncalled legacy functions can remain for phase 4. |
| `cypress/support/kustannussuunnitelmaFns.js` | Many database setup/cleanup executions | Imported by navigation and cost-planning tests; the selected navigation spec also modifies the database. |
| `cypress/support/apurit.js` | Shared navigation helpers and database executions | Pilot calls `avaaHarjaTimeoutilla`; its separate sanctions-cleanup functions are not invoked by these three specs. |
| `cypress/support/sanktiotJaBonuksetFns.js` | Sanctions cleanup chooses `kohde` or fallback `perustelu`, deletes attachment links before quality deviations, and uses `terminaaliKomento` | The old `Cypress.env` reader/container guard was removed upstream. Preserve current cleanup semantics, not obsolete routing. |
| `cypress/support/taulukkoFns.js`, `cypress/support/index.d.ts` | Shared table helpers and custom command declarations | Inspect affected query chains/types rather than rewriting all helpers. |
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

Local Cypress runs on the host. `/usr/local/bin/docker` was absent on 2026-12-17, so both existing helpers' shared probe selects host `psql`. No connection/database identity is verified by that observation. Freshly confirm the intended `localhost:5432` endpoint before baseline; migrated tasks use it explicitly without probing/fallback. `tietokantaKontti` is no longer supported by current source; do not silently treat an alternate-target input as effective.

The scanner was refreshed with NVM on 2026-12-17; the [runbook](pilot-runbook.md#command-shapes) owns current counts. The source/package checkpoint and upstream changes are recorded in the [plan](../plan-cypress-16-migration.md#source-and-package-checkpoint). No Cypress runtime result exists.

## Container and CI surfaces

Deferred in their entirety until the pilot receives explicit go **and** all remaining specs/helpers are migrated and accepted locally. Do not move this phase earlier when a host prerequisite is missing.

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
