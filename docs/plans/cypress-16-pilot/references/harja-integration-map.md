# Harja integration map

Repository observations collected 2026-11-16. Paths are relative to the repository root; re-read actual files before implementation. This is a navigation map, not a full static audit or a claim that the tests run successfully.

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
| `cypress/support/sanktiotJaBonuksetFns.js` | `Cypress.env('tietokantaKontti')`, validated container naming, non-default base-URL port guard, sanctions/bonus cleanup and navigation | Environment producer/consumer migration must preserve target safety. |
| `cypress/support/taulukkoFns.js`, `cypress/support/index.d.ts` | Shared table helpers and custom command declarations | Inspect affected query chains/types rather than rewriting all helpers. |
| `kaynnista_cypress.sh` | Installs npm dependencies if absent, explicitly installs binary, opens Cypress | User's local workflow; do not execute as a shortcut during documentation work. |
| `start-cypress-in-docker.sh` | Starts a Docker container using mutable `latest`, mounts checkout, calls global Cypress with Chrome | User-only execution; different binary source from local `npx`. |

## Pilot selection implications

There are 34 E2E spec files. The user selected these three complete files on 2026-11-16:

- `cypress/e2e/s3_nakymien_avaus.cy.js`: 15 active cases, broad navigation and `beforeEach` visits. It imports cost-planning helpers and calls `alustaKanta` for `Rovaniemen MHU testiurakka (1. hoitovuosi)`. Fixed waits, forced interactions, and commented-out coverage remain pre-existing findings, not authorization for broad cleanup.
- `cypress/e2e/s1_mhu_kustannussuunnitelma.cy.js`: 22 active cases, the primary heavy-table/save/reload workload. `alustaKanta` targets `KOPIO POP MHU Suomussalmi 2024-2029`. Existing suites share browser/database state; an enclosing-suite `testIsolation: false` exception is explicitly approved for this file, not global configuration.
- `cypress/e2e/s2_sanktiot.cy.js`: 18 active cases (17 before the 2026-11-17 `MHU26 laskettava sanktio` addition), side-panel/date/validation/create/read/edit coverage and invoked `Cypress.env('tietokantaKontti')` inside `siivoaSanktiotKannasta`. This is a function-time read, not a module-scope read. Contracts include Kajaani MHU25, Sodankylä MHU26, Suomussalmi MHU24, and Oulu MHU19; these fixtures are part of the seeded test data confirmed on 2026-11-19; if a run fails on missing contract data or dates, record a finding and ask the user.

The 55 declarations were counted from source, not executed. The historical regression affected all tests according to the user; no unique slow reproducer was identified. Bonuses and other cost-planning variants are deferred.

The import closure is `e2e.js → commands.js + taulukkoFns.js`; navigation/cost planning also import `kustannussuunnitelmaFns.js → apurit.js + transit-js`; sanctions import `sanktiotJaBonuksetFns.js + apurit.js`. All six JavaScript support files load, but not every exported function runs. Prioritize evaluated import-time code and invoked operations; migrating every helper body is not a pilot prerequisite.

The invoked database work is `alustaKanta` (15 `cy.exec` calls) and sanctions cleanup (two calls), plus legacy `terminaaliKomento` discovery. Move these pilot call paths to named tasks. Retain a deferred inventory for uncalled bonus cleanup, POT commands, and separate `apurit.js` cleanup; static findings there do not demonstrate pilot failure.

Local Cypress runs on the host. Observed on 2026-11-19: `/usr/local/bin/docker` does not exist on the host and the user is not in the `docker` group, so `terminaaliKomento`'s `docker ps` probe fails and every current helper runs host `psql -h localhost -U harja harja` against `harjadb`'s published port 5432 (passwordless). No Docker call or `sudo` is involved. Tasks use that host-`psql` route by default and keep the existing `tietokantaKontti` `docker exec` route unchanged for worktrees, selected explicitly on the Node side. No Docker probing or fallback between routes.

The initial scanner attempt failed because the non-interactive tool shell did not initialize NVM. Node 24.22.1 was already installed; using that binary completed the selected scan (12 files, 119 heuristic findings, target major 16, exit 0). The 2026-11-19 rescan reported 125 findings for majors 10 and 16. See the runbook for per-rule counts. No Cypress runtime result exists.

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
