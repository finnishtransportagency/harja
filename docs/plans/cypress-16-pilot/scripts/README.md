# Pilot scripts

How the pilot scripts work. When to run them and with which approval is owned by the [run protocol](../references/run-protocol.md); its prohibitions apply to every invocation. Commands run from the repository root.

## Scripts

| Script | Purpose |
| --- | --- |
| [pilotti.sh](pilotti.sh) | Portable entry point; finds the repository, initializes Node/NVM before HOME changes, then delegates to `pilotti.cjs`. |
| [pilotti.cjs](pilotti.cjs) | One phase preflight (`varmista`), one workload, or the four-workload series (`aja`); shared environment ([prelude](../references/run-protocol.md#mandatory-shell-prelude)), baseline source-checkpoint guard, exact spec/browser selection, hang observation, and teardown. |
| [ajoyhteenveto.cjs](ajoyhteenveto.cjs) | Compact post-run summary from this run's JUnit files and a draft progress-log row with the next free R-ID. |
| [tcp-silta.cjs](tcp-silta.cjs) | Fixed `CONNECT localhost:5432` bridge bound only to sandbox loopback; SQL-free PostgreSQL protocol check and cleanup. Library for `pilotti.cjs` only. |
| [chrome-testiselain.cjs](chrome-testiselain.cjs) | Inspect or explicitly prepare pinned Chrome for Testing 157.0.8103.78/Linux x64 and its version-output adapter in the project cache. |
| [tarkista-dokumentit.cjs](tarkista-dokumentit.cjs) | Documentation guard for this package; see [Documentation guard](#documentation-guard). |

`bash docs/plans/cypress-16-pilot/scripts/pilotti.sh --help` prints the argument forms.

`baseline` preflights and runs stop before any preparation if `package.json`, `package-lock.json`, `cypress.config.js`, `cypress/plugins`, `cypress/support`, or the three pilot specs differ from source checkpoint `91d169f7f3` or have untracked/uncommitted changes (read-only `git diff`/`git status`).

## Phase preflight (varmista)

`pilotti.sh varmista <baseline|target> <silta|suora>` creates only the named project-local cache/runtime directories and checks, stopping on the first failure:

- conflicting overrides (`CYPRESS_tietokantaKontti`, `CYPRESS_RUN_BINARY`, `CYPRESS_SKIP_VERIFY`, base-URL and `PG*` overrides) and an executable `/usr/local/bin/docker`;
- runtime paths stay inside the project, and the existing `$TMPDIR` (or `/tmp`);
- package/binary agreement: exact 10.2.0 for `baseline`, a pinned 16.x for `target`;
- native tools `Xvfb`, `psql`, `ps`; Node and npm versions;
- the pinned browser version;
- one `cypress version` and one `cypress verify`;
- the installed Cypress baseUrl checker against `http://localhost:3000` (curl alone is insufficient, F-010);
- one SQL-free PostgreSQL SSLRequest on the selected route (`silta` opens and closes the bridge in the same invocation).

It sends no SQL, runs no specs, installs nothing, and starts no services.

## Run summary (aja)

`pilotti.sh aja <baseline|target> <navigointi|kustannussuunnittelu|sanktiot|kaikki|sarja> <silta|suora> --vahvistettu` runs one workload; `sarja` runs the three single specs and then `kaikki`, stopping at the first run that does not pass (non-zero exit, hang bound, missing JUnit result, or a failed test) and listing the workloads left unrun. Each run in a series is a full `aja` with its own route check, log, summary, and draft row. It repeats only cheap package/path/override guards and one SQL-free connection check, because each sandbox invocation has its own network namespace. It does not repeat `version`, `verify`, browser version checks, or the scripted baseUrl check; Cypress performs its own startup check.

The full Cypress stdout/stderr, including JUnit XML, goes to `node_modules/.cache/cypress-pilot/lokit/<timestamp>-<phase>-<workload>.log`. The console shows only `Running:` lines, hang-bound messages, then:

- per-spec counts and duration from JUnit files written during this run (missing specs flagged);
- up to five failures with the first message line;
- Cypress's run-finished lines;
- the last 20 non-XML lines on a non-zero exit;
- a draft run-log row with the next free R-ID, read from `../progress-log.md` (`| R-nnn |` rows anywhere in the file; consecutive within a series). Its duration is the Cypress `(Run Finished)` total, parsed from the captured run-finished lines; if not found, the JUnit sum marked `(JUnit)`.

At a hang bound the runner stops only its captured process tree (exit 124); SIGINT/SIGTERM also stop that tree and close the bridge.

## Test browser

```sh
bash docs/plans/cypress-16-pilot/scripts/pilotti.sh chrome tarkista
bash docs/plans/cypress-16-pilot/scripts/pilotti.sh chrome asenna
bash docs/plans/cypress-16-pilot/scripts/pilotti.sh chrome sovita
```

`sovita`, only with preparation approval, creates `chrome-cypress` beside the installed `chrome-linux64` directory; no download. It verifies the real pinned binary, normalizes only its sole `--version` response (including trailing spaces) to `Google Chrome <version>`, and rejects another version. Every other invocation uses `exec` with unchanged arguments and the same binary. The runner selects this adapter in both versions: preflight checks the real version and adapter integrity; each run checks adapter path/content/executability without repeating the version probe. Existing mismatched adapters are not overwritten. This is version-detection compatibility, not acceptance evidence (F-013).

`tarkista` inspects an existing installation without downloading. `asenna` uses the pinned official HTTPS Google CfT archive, validates archive paths/integrity and the executable version, and refuses an incomplete or wrong existing installation rather than overwriting it. It does not use apt/dpkg, change PATH/profiles, install dependencies, change sandbox permissions, or auto-update. Location: `node_modules/.cache/chrome-157.0.8103.78/chrome-linux64/chrome`. ZIP integrity validation is not a cryptographic signature. CfT 157 is outdated: use it only with trusted local pilot content, never with the main browser profile.

## Script tests

Fake proxy/browser/commands; no Harja, SQL, downloads, or real Cypress run. Initialize NVM in the same non-interactive shell:

```sh
export NVM_DIR="$HOME/.nvm"; . "$NVM_DIR/nvm.sh"
node --test docs/plans/cypress-16-pilot/scripts/*.test.cjs
```

## Documentation guard

```sh
node docs/plans/cypress-16-pilot/scripts/tarkista-dokumentit.cjs
```

Scans every `*.md` in this package and prints a size table. Exit 1 on any error (`file:line: message`); warnings do not change the exit code. Limits are constants at the top of the script. Checks:

1. Relative link targets exist.
2. Same-file and cross-file anchors exist (GitHub slugs; duplicates get `-1`, `-2`).
3. File size: error above the hard limit (the `view` tool truncates larger files), warning above the warning limit.
4. No path literal into the untracked project-local skills directory (constant `SKILLS_POLKU`) outside temporary work-plan files listed in `TYOSUUNNITELMAT` (empty when no such plan exists).
5. Dates only in `progress-log.md`, `decisions.md`, those work-plan files, `Snapshot:`/`Provenance:` lines, and source-register rows of `references/README.md`.
6. `progress-log.md` structure: section order, Current state length, ascending unique R-rows inside Run log, finding rows in the section matching their status, row size limits.
7. `decisions.md` items under H3 topics start with a date or `Standing`.

Fenced code is ignored for headings, links, and dates; inline code is ignored for links and dates.
