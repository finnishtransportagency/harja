# Configuration, runtime, and offline preparation

Web snapshot: 2026-11-16; host evidence refreshed 2026-12-17. Sources: S1, S3, S4, S7 in [source register](README.md#source-register). Installation/Cypress commands are future instructions, not actions performed during the documentation review.

## Runtime requirements

- Cypress 16 npm/binary installation: Node 22.x, 24.x, or 26+; npm at least 10.1. Harja declares Node `^24.22.1` and npm `^11.18.0`; host Node 24.22.1 and npm 11.19.1 were verified with NVM on 2026-12-17.
- Supported Linux families include Debian 12+ and Ubuntu 22.04+ on x64; arm64 minimums are Debian 13 / Ubuntu 24.04. Cypress 15+ requires glibc at least 2.31.
- Harja's Cypress Dockerfile already uses Node 26 / Debian 13. System-library/browser verification is still required; an apparently compatible base is not proof of a working image.
- Use installed Chrome explicitly. The user confirmed it works with `npx cypress run --browser chrome` on 2026-12-17; no separate executable-path check is required. Record its version from pilot run output. Cypress documents the latest three major browser versions as supported. Compare against 10.2.0 on the same Chrome where feasible; record compatibility limitations instead of assuming historical Cypress supports a current browser.
- Do not upgrade Node, Chrome, application dependencies, and Cypress indiscriminately together. Record unavoidable differences separately.

## Configuration migration checklist

| Surface | Preserve/review for the pilot |
| --- | --- |
| Module system | Existing `require('cypress')` / `module.exports` config remains valid. No blanket ESM conversion. |
| Global options | Reporter/JUnit options, `watchForFileChanges`, recording choices, public `expose`, sensitive `env`. |
| `e2e` options | `baseUrl`, `specPattern`, support loading, `setupNodeEvents`, isolation, and current `pageLoadTimeout`. |
| Node events | Register named tasks through the existing `cypress/plugins/index.js` path. Return modified `config` when changing resolved configuration; retain existing plugin behavior. |
| Spec selection | Default pattern remains `cypress/e2e/**/*.cy.{js,jsx,ts,tsx}`. Use explicit `--spec` for the pilot, not `.only` or silent exclusions. |
| Existing timeout | Harja sets `e2e.pageLoadTimeout: 180000`; retain it initially and observe whether page loads approach it. Do not increase it to pass. |
| Test isolation | Keep `true` for navigation/sanctions. The user approved one temporary enclosing-suite `false` exception containing all cost-planning cases and their existing hook scopes/order. No global exception or mass independence refactor during the pilot. |
| Artifacts | JUnit path `cypress/test-results/results-[hash].xml`; screenshots and videos under existing folders. `video` is false by default in 16; pass `video=false,videoCompression=false` explicitly in every run of both versions. |
| Task timeout | Write `taskTimeout: 60000` (the default) explicitly in `e2e` config for visibility. |
| Browser/network | CLI `--browser chrome`; native network/default modern visibility/memory management initially unchanged. |
| Obsolete options | Apply the [version checklist](version-changes.md), including removal of `execTimeout`, `nodeVersion`, and unused experimental flags if found. |
| Overrides | Review CLI `--config`, `CYPRESS_*`, `cypress.env.json` if present, and Node event modifications. Static config alone is not the effective config. Never print secret values. |

`--config-file false` bypasses repository configuration and tasks. Do not use the old Dockerfile example with that flag or its obsolete `cypress/integration` spec path to validate this pilot.

## Timeout lookup

| Setting | Cypress default | Meaning |
| --- | --- | --- |
| `defaultCommandTimeout` | 4000 ms | Most DOM queries; in 16 also cookie/all-origin storage queries |
| `pageLoadTimeout` | 60000 ms | Page load events; Harja overrides to 180000 |
| `requestTimeout` | 5000 ms | Waiting for an aliased request to begin |
| `responseTimeout` | 30000 ms | Command response waits such as requests and aliased waits |
| `taskTimeout` | 60000 ms | Node task completion |
| `cy.env` lookup | 4000 ms | Independent default; not inherited from `defaultCommandTimeout` |

Identify which timeout actually fired. Application readiness, page load, alias matching, task execution, and secret lookup are different failure classes.

## Package and binary are separate

Harja's `.npmrc` sets `ignore-scripts=true`, `allow-git=none`, and `min-release-age=3`. Keep those protections. After the approved manifest change, use npm to update the exact pin and lockfile; explicit binary installation is still necessary.

Example only, after environment approval and version selection:

```sh
npm install --save-dev --save-exact cypress@16.3.0
npx --no-install cypress install
npx --no-install cypress verify
npx --no-install cypress version
```

For restoring an already updated lockfile, use `npm ci` instead of regenerating dependencies. Before any terminal-tool use, follow the repository's installed-tool check rule; if a required native tool is missing, ask the user to install it.

`npx --no-install` prevents accidental npm package acquisition when the local dependency is missing. It does not populate missing Cypress binary/browser/system dependencies. Verify both npm package and binary versions; beware `CYPRESS_RUN_BINARY`, `CYPRESS_CACHE_FOLDER`, and global container Cypress resolving a different executable.

## Prepare before losing internet access

1. Retain the working 10.2.0 manifest/lockfile and a reproducible baseline setup. Keep its binary; do not clear shared caches.
2. With implementation approved and connectivity available, provision the chosen target's npm dependency tree and matching platform/architecture binary. A lockfile alone does not provide package contents.
3. Confirm the required Chrome, OS libraries, display/Xvfb support, and database client exist. Do not install/start services automatically; request missing setup from the user.
4. Confirm the intended user can find and verify both baseline and target binaries from their caches. Standard Linux cache location is `~/.cache/Cypress`; npm's cache is separate.
5. If a target binary ZIP is supplied offline, `CYPRESS_INSTALL_BINARY` can point at the local ZIP for explicit installation. It must match the pinned package version and architecture. Do not record user-specific paths or secrets in tracked configuration.
6. Cypress-container inputs belong to the final integration phase, after full local-suite acceptance. Do not substitute a Cypress image when the pilot's host prerequisites are missing. The developer-started PostgreSQL container is only the local database endpoint and must already be prepared.

Do not silently bypass verification, weaken npm policies, or let offline cache failures become apparent performance regressions.
