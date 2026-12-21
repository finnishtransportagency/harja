# Pilot run protocol

Provenance: reference snapshot 2026-11-16; source evidence 2026-12-17; script protocol 2026-12-22. Sources: S5–S9 in the [source register](README.md#source-register) and the [integration map](harja-integration-map.md). This file says when and with which approval; [scripts/README.md](../scripts/README.md) says how.

## Stop gates

Before any execution phase, freshly confirm Harja/dev build, services, database target, write permission, fixtures, and reset procedure per the guide's [boundaries](../execution-guide.md#mandatory-operating-boundaries) 1–4; if setup is missing, stop and request it (boundaries 2 and 7).

Scope and judgement: plan [Goal and scope](../plan-cypress-16-migration.md#goal-and-scope) and [Agreed pilot](../plan-cypress-16-migration.md#agreed-pilot-three-complete-specs). Run settings: [Explicit run settings](#explicit-run-settings). Stalled runs: [hang-observation bound](#hang-observation-bound).

Both current helpers use the `terminaaliKomento` discovery function; the runner stops if `/usr/local/bin/docker` exists, so the baseline's route is host `psql -h localhost -U harja harja`. That does not prove database identity (identity evidence: F-009). Keep `CYPRESS_tietokantaKontti` unset: current source does not read it, and the runner rejects it. If the route or endpoint differs, stop before writes ([boundary 6](../execution-guide.md#mandatory-operating-boundaries)).

## Explicit run settings

Every run in both versions uses the pinned Chrome for Testing executable via `--browser` and `video=false,videoCompression=false`, against the normal local development build ([workload realism](../plan-cypress-16-migration.md#implementation-constraints)). Never select the system Chrome by name: Chrome 158+ breaks the 10.2.0 combined run (F-012). The saved runner applies these settings.

## Fixtures and reset

The required fixture contract covers both cost-planning targets (the copied Suomussalmi contract and the Rovaniemi test contract) plus Kajaani MHU25, Sodankylä MHU26, Suomussalmi MHU24, Oulu MHU19, and working attachment-upload storage for the sanctions attachment test. `alustaKanta` deletes/soft-deletes substantial contract data; it is not a harmless readiness check (shared data: [boundary 4](../execution-guide.md#mandatory-operating-boundaries)).

Reset procedure: the user runs `tietokanta/devdb_alusta.sh` (migrations and test data in maintenance mode; requires `sudo` on this host, so never run by the agent) and, when needed, restarts or `dev-restart`s the REPL; see `tietokanta/README.md`.

Reset is **on request only**. Tests clean up the data they add, so the same specs can normally be rerun without a reset. Ask the user to reset and wait for confirmation when:

- a run was interrupted or stopped at the hang-observation bound (after-hooks may not have run);
- a failure skipped cleanup, or leftover data is a plausible cause of a following failure;
- 16.x task-based database operations are not yet working correctly.

Never assume a timed-out database mutation rolled back.

## Agent-shell preflight

Complete this gate **once per execution phase** ([session protocol](../execution-guide.md#session-protocol) says when to repeat it), in the actual sandboxed shell that will run Cypress, not the user's interactive terminal. Read the progress log and obtain one fresh readiness/write-permission confirmation first.

`varmista` ([pilotti.sh](../scripts/pilotti.sh)) requires setup approval. It writes only smoke-test/cache state and never sends SQL, runs specs, installs Cypress, starts Harja/database services, copies credentials, or resets data.

1. **Readiness and scope:** freshly confirm Harja at `http://localhost:3000` with the normal development build, fixtures/attachment storage, the exact database target ([boundary 4](../execution-guide.md#mandatory-operating-boundaries)) and write permission, user-run reset procedure, hang bounds, and four-run approval. Keep the original 10.2.0 package/config/specs unchanged. Resolve any conflicting confirmation before proceeding.
2. **Setup approval:** the checks are listed in [Phase preflight](../scripts/README.md#phase-preflight-varmista). **Any failure is a hard stop**, even when runs are approved. Check installed native tools as repository instructions require, inspect only required environment variables, and never use a mutation as a permission probe.
3. **Missing binary or browser:** a provisioning blocker, not a test failure. Install only with separate approval, into the project cache only, inspect the result, then rerun `varmista` in a separate call. Never reinstall solely to repair a display error, and never bypass verification with `CYPRESS_SKIP_VERIFY`.
4. **Display:** use only the approved [sandbox virtual-display practice](#sandbox-virtual-display-practice). In any other environment stop and ask the user to prepare display access: do not invent a display number, start Xvfb yourself, or add `--no-sandbox`.
5. **Database route:** choose `silta` (sandbox proxy bridge) or `suora` (developer-prepared direct route) explicitly; there is no automatic fallback. A protocol response proves reachability, not database identity or authentication: obtain user-provided identity/role evidence once per phase, or use a separately approved read-only account. Never probe using initialization/cleanup SQL or a write-capable account. Credentials: [prelude](#mandatory-shell-prelude).

After readiness/setup approval, run the single gate:

```sh
bash docs/plans/cypress-16-pilot/scripts/pilotti.sh varmista baseline silta
```

Use `target` only after the separately approved 16.x migration; use `suora` only for the explicitly confirmed direct database route. If the installed Cypress bundle no longer exposes the version-specific baseUrl checker, stop and inspect that version rather than silently falling back to curl.

`aja` repeats only cheap guards ([Run summary](../scripts/README.md#run-summary-aja)). A TCP bridge always shares the Cypress invocation and is closed afterward. Startup failures and aborted combined runs are not pass/fail/skip totals. Do not advance without a usable baseline.

### Mandatory shell prelude

The prelude is implemented once in [pilotti.sh](../scripts/pilotti.sh) and [pilotti.cjs](../scripts/pilotti.cjs); do not paste or maintain a second copy. Every invocation applies it automatically before spawning npm/Cypress:

- Initialize Node/NVM before replacing HOME.
- Keep Cypress/npm caches and HOME/XDG data under `node_modules/.cache`; reject escaping paths/symlinks and conflicting route/verification overrides.
- Preserve an existing sandbox `$TMPDIR`; if unset, the launcher uses the shell's standard `/tmp` and requires that directory to exist.
- On the explicitly selected `silta` route, preserve the effective proxy bypass list while adding `<-loopback>` once to both spellings. `suora` keeps the developer's proxy environment unchanged.
- Select the pinned Chrome executable explicitly; never alter PATH, npm policy, global shell files, or the main browser.

Environment variables do not enforce isolation: keep the OS sandbox active; on a denied path stop and do not retry through another tool.

A local HOME can change X11 authentication (`.Xauthority`), PostgreSQL credentials (`.pgpass`), npm user config, and desktop integration. Have the user explicitly prepare needed authentication or a reviewed read-only credential path (for example `XAUTHORITY`/`PGPASSFILE`) before launch; do not copy credentials, log them, or restore external write paths to make a run pass. Keep the effective setup identical for baseline and target. If replacing `XDG_RUNTIME_DIR` prevents the desktop/display connection, stop for a user-prepared compatible setup rather than pointing it back at an external writable directory.

## Scripts and test browser

Mechanics: [scripts README](../scripts/README.md). Rules:

- `tcp-silta.cjs` is used only through `pilotti.sh`; it has no `--help`, any direct invocation performs a live proxy/protocol check; never start it as a background service.
- If the `baseline` source-checkpoint guard (`91d169f7f3`, [scripts](../scripts/README.md#scripts)) stops, inspect the change before running.
- The full log is `node_modules/.cache/cypress-pilot/lokit/<timestamp>-<phase>-<workload>.log`; read it only when the summary is insufficient for root cause.
- `pilotti.sh chrome tarkista` inspects without downloading; `pilotti.sh chrome asenna` only with explicit download approval.
- Missing system libraries need separate user preparation; never add `--no-sandbox` as recovery.
- If the browser changes, rerun all four baseline workloads and keep that browser for the target comparison.

## Sandbox virtual-display practice

Rule (evidence: F-006): every Cypress invocation uses an empty `DISPLAY` so that Cypress 10.2.0 starts its own Xvfb (an inherited nonempty `DISPLAY` suppresses that). The scripts apply this; do not guess a display number or change the user's global environment. This applies only to the explicitly prepared pilot setup, not arbitrary environments.

Narrow exception: Cypress's bundled Xvfb hardcodes `/tmp/.X<number>-lock` and X11 sockets under `/tmp/.X11-unix`, which project HOME/XDG/cache paths and `$TMPDIR` do not redirect. Only these Xvfb-owned paths are allowed, and only where the active sandbox policy permits them. Do not allow general external writes, manipulate existing displays/locks, or run outside the sandbox (denials: [boundary 5](../execution-guide.md#mandatory-operating-boundaries)).

The [Cypress agent-sandbox page](https://docs.cypress.io/app/tooling/cypress-agent-sandboxes) (S9) targets 16.3+: do not adopt its `tap`, `open --headless`, `nohup`, detached-session, reinstall-on-verify-failure, or configuration-scaffolding recipes. The usual `npx cypress` form without `--no-install` authorizes no package or binary installation.

Allow Cypress to manage its own Xvfb lifecycle; keep the invocation attached and verify completion, reporting any leftover process or temporary-resource cleanup issue without deleting other displays' files.

## Hang-observation bound

Reconfirm continued acceptance before execution. Apply identically to 10.2.0 and 16.x; do not change it between versions or mid-series. The configured reporter is JUnit with console output, so run mode prints no per-test progress; wall-clock per spec is the observable signal.

| Situation | Bound |
| --- | --- |
| Launch to first spec (verification, browser start, bundling) | No `Running:` header within **5 min** of the command start |
| Run mode, each spec | Spec not finished within **20 min** of its `Running:` header (combined runs apply this per spec, no separate total) |
| Teardown (separates post-run hangs) | Process not exited within **3 min** after the `(Run Finished)` table |

The spec bound is an observation limit, not a derived maximum: many individually valid waits may accumulate. A stop at it is not by itself proof of deadlock; record whether progress was visible.

The saved runner watches these markers and stops only its captured Cypress process tree at the bound (exit 124). When a bound is exceeded, inspect the last terminal output, spec, elapsed time, and any cleanup warning; if external termination is needed, stop only the specific invocation/process tree. Record the run in the [progress log](../progress-log.md#run-log) as **stopped at bound** (failed), with the last output line and elapsed time, and ask the user for a reset before the next run.

If a 10.2.0 baseline spec legitimately completes but uses more than half of its bound, stop and agree an adjusted bound with the user before any target run.

## Baseline and target sequence

1. Complete the [agent-shell preflight](#agent-shell-preflight); any failed check stops the sequence before tests. Record current user changes and the 10.2.0 checkpoint in the progress log `Current state`, without reverting unrelated work. Record freshly confirmed CLI/binary/runtime/browser versions there.
2. With 10.2.0 unchanged, run each selected file alone, then all three in one run (four runs). Expected declarations are maintained only in the [plan's scope table](../plan-cypress-16-migration.md#agreed-pilot-three-complete-specs); verify executed counts against it. Read the complete error of every failure and record it as described in [Run record](#run-record). If the baseline cannot complete, diagnose it or request a compatible setup before target migration.
3. Review relevant 11–16 configuration changes and the import/invocation inventory. After implementation approval, migrate only necessary pilot paths directly to pinned 16.x, including the approved isolation boundary ([Agreed pilot](../plan-cypress-16-migration.md#agreed-pilot-three-complete-specs)). No intermediate-major installs.
4. Verify the target binary and repeat the **same four runs**. Diagnose reproduced failures with one hypothesis/change at a time and rerun the affected spec; finish with the four runs on the final candidate.
5. Present the observed results; the user decides go/no-go/inconclusive. Later work follows the [plan phases](../plan-cypress-16-migration.md#implementation-phases--one-phase-at-time).

## Pilot run commands

Commands run from the repository root, only through `pilotti.sh` after the [agent-shell preflight](#agent-shell-preflight).

`--vahvistettu` is the caller's explicit confirmation of fresh readiness, the approved database identity/write permission, fixtures/attachments, reset-on-request, and hang bounds; the script cannot infer them. The combined `--spec` list selects the files but does not guarantee this listed order; record the actual `Running:` order.

Baseline (10.2.0):

```sh
bash docs/plans/cypress-16-pilot/scripts/pilotti.sh aja baseline navigointi silta --vahvistettu
```

```sh
bash docs/plans/cypress-16-pilot/scripts/pilotti.sh aja baseline kustannussuunnittelu silta --vahvistettu
```

```sh
bash docs/plans/cypress-16-pilot/scripts/pilotti.sh aja baseline sanktiot silta --vahvistettu
```

```sh
bash docs/plans/cypress-16-pilot/scripts/pilotti.sh aja baseline kaikki silta --vahvistettu
```

Target (pinned 16.x, after `varmista target silta`):

```sh
bash docs/plans/cypress-16-pilot/scripts/pilotti.sh aja target navigointi silta --vahvistettu
```

```sh
bash docs/plans/cypress-16-pilot/scripts/pilotti.sh aja target kustannussuunnittelu silta --vahvistettu
```

```sh
bash docs/plans/cypress-16-pilot/scripts/pilotti.sh aja target sanktiot silta --vahvistettu
```

```sh
bash docs/plans/cypress-16-pilot/scripts/pilotti.sh aja target kaikki silta --vahvistettu
```

Select **one** command per call, never an unattended batch, so a reset can be requested between runs when needed. Retain the tool's shell/session handle and inspect the complete output/exit status before the next run. If the command remains running, monitor that same invocation against the [hang bounds](#hang-observation-bound); never launch a duplicate or detach it. A denied follow-up does not roll back earlier effects: inspect completed effects before recovery, and do not replay installations or database-writing runs automatically. Keep retries at zero. Do not add `.only`, silently skip tests, use `--config-file false`, globally disable isolation, or increase command timeouts.

## Run record

Record each run as one row in the [run log](../progress-log.md#run-log), starting from the `aja` draft row: replace its JUnit-based duration with the Cypress-reported run-finished duration; keep Cypress version, spec(s), and passed/failed/skipped counts; add hang stops, reset requests, route/bridge notes, and the decisive error. Record each failure's decisive error line and root cause as a finding there; versions go into `Current state` ([sequence](#baseline-and-target-sequence) step 1). Keep raw non-sensitive output outside tracked documentation; JUnit files may be overwritten by later runs. Do not add credentials or private data.
