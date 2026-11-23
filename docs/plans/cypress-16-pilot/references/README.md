# Offline reference index

Prepared: 2026-11-16. Scope: Harja E2E pilot, Cypress 10.2.0 directly to 16.3.0.

These are original condensed summaries, not mirrors of upstream documentation. They contain the working guidance needed for the planned pilot; external links record provenance and are not required to read the package. Repository paths and commands assume the repository root unless stated otherwise.

## Read by task

| Need | Local reference |
| --- | --- |
| Understand scope, approvals, and phases | [Plan](../plan-cypress-16-migration.md) |
| Resume work; see current state, runs, findings, history | [Progress log](../progress-log.md) |
| Check breaking behavior across every skipped major | [Version changes](version-changes.md) |
| Migrate configuration; prepare runtime and offline dependencies | [Configuration and installation](configuration-and-installation.md) |
| Replace removed execution/environment APIs | [API migration](api-migration.md) |
| Find Harja-specific files, database routes, and CI integration | [Harja integration map](harja-integration-map.md) |
| Run the quick feasibility pilot and diagnose failures | [Pilot runbook](pilot-runbook.md) |

Read the plan's operating boundaries before any execution. Documentation access does not require Harja to run; installations, test execution, and migration implementation require the user-confirmation gates. This package does not authorize implementation.

## Evidence and limits

- **Observed repository facts** are identified in the integration map. Recheck files before editing; this snapshot is not a permanent source of truth.
- **Documented Cypress behavior** comes from the source register below and the project skill.
- **Reported Harja performance problems** have not been reproduced or diagnosed during preparation. No performance result is claimed.
- **Agreed scope:** complete navigation (15), heavy cost-planning (22), and sanctions (18) specs: 55 active cases. See the plan for exact filenames and selection rationale.
- **Agreed boundaries:** local host Cypress/Chrome, developer-started PostgreSQL container, and a temporary cost-planning-only `testIsolation: false` enclosing suite. No per-test independence overhaul during the pilot.
- **Decision rules:** quick feasibility check (simplified 2026-11-20): four runs per version (each spec alone, then all three together), no measurement or open-mode runs, database reset only on request; no fixed threshold, the user judges from the observed runs whether 16.x is usable locally. Speedup is the goal. All runs use `--browser chrome`, `video=false`, and the local development build. Leading slowdown hypothesis: the Cypress HTTP proxy under heavy ClojureScript request volume (isolation ruled out by the user). Full-suite migration follows explicit local go; Docker/CI integration is last.
- **Outstanding execution gates:** per-phase user confirmation that the Harja REPL/dev build is running. A `harjadb` reset (`tietokanta/devdb_alusta.sh`, run by the user) is requested only in the cases listed in the [runbook](pilot-runbook.md#stop-gates). Database identity (`harjadb` via host `psql` on `localhost:5432`), test data, and reset procedure were confirmed on 2026-11-19. Host runtime (Node 24.22.1, npm 11.19.1, Chrome) was confirmed and the [hang-observation bound](pilot-runbook.md#hang-observation-bound) defined on 2026-11-19.
- **Scanner status:** the initial exit 127 was caused by missing NVM initialization in the non-interactive tool shell, not a missing Node installation or scanner defect. Node 24.22.1 subsequently scanned 12 files successfully: 119 heuristic findings for target major 16. A 2026-11-19 rescan found 125 findings for both majors 10 and 16 after a sanctions test was added on 2026-11-17. Counts and the verified initialization command are in the runbook; no Cypress tests were run.
- 16.3.0 was the registry's latest release at collection time. Prefer this known snapshot when offline; when online, check for a newer stable 16.x and review its delta before changing the target.
- The package is documentation, not an offline dependency bundle: npm packages, the platform-specific Cypress binary, browsers, and system libraries must be available separately.
- This is a focused E2E digest, not a complete archive of every component-testing change, plugin, patch release, or future Cypress behavior. Stop on an undocumented blocker; do not guess an unsupported workaround.

## Source register

All web sources were retrieved on 2026-11-16. Migration section markdown reported source revision `386f8af5aa6e370f787792e707416c649d15306e`, updated `2026-11-16T04:05:54.425Z`. Documentation pages are live sources; the local summaries preserve the relevant collected behavior.

| ID | Source | Used for |
| --- | --- | --- |
| S1 | [Migration guide](https://docs.cypress.io/app/references/migration-guide), individual sections [11](https://docs.cypress.io/app/references/migration-guide/migrating-to-cypress-11-0.md), [12](https://docs.cypress.io/app/references/migration-guide/migrating-to-cypress-12-0.md), [13](https://docs.cypress.io/app/references/migration-guide/migrating-to-cypress-13-0.md), [14](https://docs.cypress.io/app/references/migration-guide/migrating-to-cypress-14-0.md), [15](https://docs.cypress.io/app/references/migration-guide/migrating-to-cypress-15-0.md), [16](https://docs.cypress.io/app/references/migration-guide/migrating-to-cypress-16-0.md) | Cross-major changes and requirements |
| S2 | [Environment migration](https://docs.cypress.io/app/references/migration-guide/migrating-away-from-cypress-env.md) | Secret/public split, asynchronous reads, CI/plugin inputs |
| S3 | [Configuration](https://docs.cypress.io/app/references/configuration) | Option scope, module loading, timeouts, memory defaults |
| S4 | [Installation](https://docs.cypress.io/app/get-started/install-cypress), [advanced installation](https://docs.cypress.io/app/references/advanced-installation) | Runtime requirements, explicit binary install, separate caches |
| S5 | [Native network interception](https://docs.cypress.io/app/guides/native-network-interception) | Chrome/Edge changes and network assertions |
| S6 | [Retry-ability](https://docs.cypress.io/app/core-concepts/retry-ability) | Query chains, assertion boundaries, rerenders |
| S7 | [Changelog](https://docs.cypress.io/app/references/changelog#16-3-0), [npm release metadata](https://registry.npmjs.org/cypress/latest) | 16.3.0 target and relevant patch fixes |
| S8 | Repository [skill](../../../../.github/skills/fixing-cypress-flaky-tests/SKILL.md), [removed APIs](../../../../.github/skills/fixing-cypress-flaky-tests/references/removed-apis.md), [gotchas](../../../../.github/skills/fixing-cypress-flaky-tests/references/gotchas.md), [anti-patterns](../../../../.github/skills/fixing-cypress-flaky-tests/references/anti-patterns.md), [report format](../../../../.github/skills/fixing-cypress-flaky-tests/references/report-format.md) | Flake discipline, scanner interpretation, verification evidence |

The linked repository skill and scanner are already available offline in the checkout. Their pilot-critical guidance is also condensed into these documents; do not duplicate or fork the scanner here.
