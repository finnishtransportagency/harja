# Configuration, runtime, and offline preparation

Snapshot: web sources 2026-11-16.

Current runtime status lives only in the [progress log](../progress-log.md#current-state). Sources: S1, S3, S4, S7, S9 in [source register](README.md#source-register). Installation/Cypress commands are future instructions, not actions performed during the documentation review.

## Runtime requirements

- Cypress 16 npm/binary installation: Node 22.x, 24.x, or 26+; npm at least 10.1. Harja declares Node `^24.22.1` and npm `^11.18.0`; verified host versions: progress log Current state.
- Supported Linux families include Debian 12+ and Ubuntu 22.04+ on x64; arm64 minimums are Debian 13 / Ubuntu 24.04. Cypress 15+ requires glibc at least 2.31.
- Harja's Cypress Dockerfile already uses Node 26 / Debian 13. System-library/browser verification is still required; an apparently compatible base is not proof of a working image.
- Use the pinned Chrome for Testing executable prepared and selected by the [saved scripts](../scripts/README.md#test-browser), not the system Chrome: Chrome 158+ breaks the 10.2.0 combined run (F-012). Cypress documents the latest three major browser versions as supported; compare both versions on the same pinned browser and record compatibility limitations.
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
| Test isolation | Per the plan's [Agreed pilot](../plan-cypress-16-migration.md#agreed-pilot-three-complete-specs). |
| Artifacts | JUnit path `cypress/test-results/results-[hash].xml`; screenshots and videos under existing folders. `video` is false by default in 16; pass `video=false,videoCompression=false` explicitly in every run of both versions. |
| Task timeout | Write `taskTimeout: 60000` (the default) explicitly in `e2e` config for visibility. |
| Browser/network | Pinned test-browser executable via the saved runner's `--browser`; native network/default modern visibility/memory management initially unchanged. |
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

Package/binary agreement and `verify` are checked only by `pilotti.sh varmista` (see the [run protocol](run-protocol.md#agent-shell-preflight)); do not run separate version/verify/info commands. Normal `npx cypress` is the user-approved command form, not permission to acquire a missing package. Installation is not scripted and is authorized only by separate approval; run steps separately and inspect each result before the next.

The following installation examples apply only after separate installation approval and target-version selection, not baseline recovery. Cypress 10.2.0 remains unchanged; the target below is the reference snapshot. Because installation bypasses the saved launcher, set the project-local binary cache and empty `DISPLAY` explicitly:

```sh
npm install --save-dev --save-exact cypress@16.3.0
```

```sh
DISPLAY= CYPRESS_CACHE_FOLDER="$PWD/node_modules/.cache/Cypress" npx cypress install
```

Then verify with `pilotti.sh varmista target <route>` in a separate call. Do not reinstall solely to repair a display error. If a binary is later missing, stop and obtain separate installation approval. A reported installation success is not proof of executable availability; verify package/binary versions from this cache before any browser launch. Do not chain an install with a potentially blocked follow-up or replay a completed install after a later failure.

For separately approved restoration of an already updated lockfile, use `npm ci` instead of regenerating dependencies. Before any terminal-tool use, follow the repository's installed-tool check rule; if a required native tool is missing, ask the user to install it.

The approved display exception covers only Xvfb's own `/tmp` lock/socket paths inside the active sandbox ([virtual-display practice](run-protocol.md#sandbox-virtual-display-practice)); it is not general temporary-directory or sandbox-bypass permission. Do not introduce tap/open/detach commands or a replacement baseline configuration. Beware `CYPRESS_RUN_BINARY`, `CYPRESS_CACHE_FOLDER`, and global container Cypress resolving a different executable.

## Prepare before losing internet access

1. Retain the working 10.2.0 manifest/lockfile and a reproducible baseline setup. Keep its binary; do not clear shared caches.
2. With implementation approved and connectivity available, provision the chosen target's npm dependency tree and matching platform/architecture binary. A lockfile alone does not provide package contents.
3. Confirm the pinned test browser (`pilotti.sh chrome tarkista`; download only with approval via `chrome asenna`), OS libraries, display/Xvfb support, and database client exist. Do not install/start services automatically; request missing setup from the user.
4. Verify target-binary readiness after separately approved provisioning. The saved scripts use project-local `node_modules/.cache/Cypress`, npm cache/logs in `node_modules/.cache/npm`, and the prepared HOME/XDG paths; never use the default `~/.cache/Cypress`. Preserve both version directories when available; do not run cache clear/prune during the pilot.
5. If a target binary ZIP is supplied offline, `CYPRESS_INSTALL_BINARY` can point at the local ZIP for explicit installation. It must match the pinned package version and architecture. Do not record user-specific paths or secrets in tracked configuration.
6. Cypress-container inputs belong to the final integration phase, after full local-suite acceptance. Do not substitute a Cypress image when the pilot's host prerequisites are missing. The developer-started PostgreSQL container is only the local database endpoint and must already be prepared.

Do not silently bypass verification, weaken npm policies, or let offline cache failures become apparent performance regressions.
