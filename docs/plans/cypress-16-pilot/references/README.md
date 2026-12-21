# Offline reference index

Provenance: web snapshot 2026-11-16 (S1–S8); S9 reviewed 2026-12-21; pilot repository evidence 2026-12-17. Migration section markdown reported source revision `386f8af5aa6e370f787792e707416c649d15306e`, updated 2026-11-16.

Current status lives only in the [progress log](../progress-log.md#current-state). Scope: Harja E2E pilot, Cypress 10.2.0 directly to 16.x; offline API references target 16.3.0.

These are original condensed summaries, not mirrors of upstream documentation. They contain the working guidance needed for the planned pilot; external links record provenance and are not required to read the package. Repository paths and commands assume the repository root unless stated otherwise.

## Documents

Which files to read for a phase is owned by the cards of the [execution guide](../execution-guide.md); its operating boundaries apply before any execution. This package does not authorize implementation.

| Document | Purpose |
| --- | --- |
| [Plan](../plan-cypress-16-migration.md) | Goal, agreed pilot, phases, acceptance, stop and rollback |
| [Progress log](../progress-log.md) | Current state, findings, runs |
| [Decisions](../decisions.md) | Dated user approvals |
| [Run protocol](run-protocol.md) | Stop gates, fixtures and reset, preflight, prelude, display, hang bound, run commands, run record |
| [Diagnosis](diagnosis.md) | Static scan, symptom map, flake discipline |
| [Version changes](version-changes.md) | Breaking behavior across every skipped major |
| [Configuration and installation](configuration-and-installation.md) | Configuration migration, runtime, offline preparation |
| [API migration](api-migration.md) | Removed execution/environment APIs, database task contract |
| [Harja integration map](harja-integration-map.md) | Harja files, database routes, CI surfaces, scanner snapshot |
| [Scripts](../scripts/README.md) | How the pilot scripts work |

## Evidence and limits

- **Observed repository facts** are identified in the integration map. Recheck files before editing; this snapshot is not a permanent source of truth.
- **Documented Cypress behavior** comes from the source register below.
- **Reported Harja performance problems** have not been reproduced or diagnosed during preparation. No performance result is claimed.
- 16.3.0 was the registry's latest release at collection time. Prefer this known snapshot when offline; when online, check for a newer stable 16.x and review its delta before changing the target.
- The package is documentation, not an offline dependency bundle: npm packages, the platform-specific Cypress binary, browsers, and system libraries must be available separately.
- This is a focused E2E digest, not a complete archive of every component-testing change, plugin, patch release, or future Cypress behavior. Stop on an undocumented blocker; do not guess an unsupported workaround.

## Source register

Retrieval dates: Provenance line above. Documentation pages are live sources; the local summaries preserve the relevant collected behavior.

| ID | Source | Used for |
| --- | --- | --- |
| S1 | [Migration guide](https://docs.cypress.io/app/references/migration-guide), individual sections [11](https://docs.cypress.io/app/references/migration-guide/migrating-to-cypress-11-0.md), [12](https://docs.cypress.io/app/references/migration-guide/migrating-to-cypress-12-0.md), [13](https://docs.cypress.io/app/references/migration-guide/migrating-to-cypress-13-0.md), [14](https://docs.cypress.io/app/references/migration-guide/migrating-to-cypress-14-0.md), [15](https://docs.cypress.io/app/references/migration-guide/migrating-to-cypress-15-0.md), [16](https://docs.cypress.io/app/references/migration-guide/migrating-to-cypress-16-0.md) | Cross-major changes and requirements |
| S2 | [Environment migration](https://docs.cypress.io/app/references/migration-guide/migrating-away-from-cypress-env.md) | Secret/public split, asynchronous reads, CI/plugin inputs |
| S3 | [Configuration](https://docs.cypress.io/app/references/configuration) | Option scope, module loading, timeouts, memory defaults |
| S4 | [Installation](https://docs.cypress.io/app/get-started/install-cypress), [advanced installation](https://docs.cypress.io/app/references/advanced-installation) | Runtime requirements, explicit binary install, separate caches |
| S5 | [Native network interception](https://docs.cypress.io/app/guides/native-network-interception) | Chrome/Edge changes and network assertions |
| S6 | [Retry-ability](https://docs.cypress.io/app/core-concepts/retry-ability) | Query chains, assertion boundaries, rerenders |
| S7 | [Changelog](https://docs.cypress.io/app/references/changelog#16-3-0), [npm release metadata](https://registry.npmjs.org/cypress/latest) | 16.3.0 target and relevant patch fixes |
| S8 | Project-local flaky-test guidance (optional); its pilot content is in diagnosis and version-changes. | Flake discipline, scan interpretation, verification evidence |
| S9 | [Run Cypress in an AI agent sandbox](https://docs.cypress.io/app/tooling/cypress-agent-sandboxes), reviewed 2026-12-21 | Linux virtual-display guidance adapted to installed 10.2.0 sources in the [sandbox virtual-display practice](run-protocol.md#sandbox-virtual-display-practice); no newer interactive-agent features, tap/open/detach workflow, or replacement baseline configuration. Local run evidence belongs in the progress log, not this source. |
