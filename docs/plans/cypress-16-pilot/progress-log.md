# Cypress 16 pilot — progress log

Single source of truth for **execution state, run results, findings, and history**. The [plan](plan-cypress-16-migration.md) holds scope and rules; this file holds what actually happened.

## How to use (read first)

- **Resuming work:** read only `Current state`, then open findings (`Status: open`). Read older entries only when needed.
- **Update when:** after every run, every root-caused problem, every user decision, and before ending a session.
- **Current state:** overwrite in place. Keep it at most 8 lines.
- **Run log, Findings, History:** append only. Never delete or rewrite old entries; change a finding's `Status` instead and reference the replacing finding.
- **Be brief:** one row per run; 2–4 lines per finding. Quote only the decisive error line, never full stack traces or raw output. No credentials, personal data, or user-specific paths.
- **Tags** for findings (one or more):
  - `harja` — Harja code, data, or environment specific.
  - `cypress` — Cypress version, API, or configuration specific.
  - `e2e-general` — framework-independent lesson; must also hold for a rewrite to Playwright or another tool.
- **Phase numbers** follow the plan's phases 1–5; `0` means planning, before any execution.
- **Finding statuses:** `open`, `resolved`, `accepted` (known limitation), `superseded by F-NNN`, `hypothesis` (unproven).

## Current state

- Phase: 1 (10.2.0 baseline) — not started.
- Branch / checkpoint: not created.
- Last action: 2026-11-20 run protocol simplified to a quick feasibility check.
- Next step: ask the user to confirm Harja REPL/dev build is running, then do the four 10.2.0 baseline runs; log them as R-001… (see [runbook](references/pilot-runbook.md)).
- Blockers: none known.

## Run log

Result = passed/failed/skipped counts. Duration = Cypress-reported total. Notes: hang stop, reset requested, finding IDs.

| ID | Date | Phase | Cypress | Spec(s) | Result | Duration | Notes |
| --- | --- | --- | --- | --- | --- | --- | --- |

## Findings

Template:

```
### F-NNN Short title
Date: YYYY-MM-DD · Phase: N · Tags: ... · Status: ...
Observation: what happened, with the decisive error line or evidence (run ID).
Cause / action: root cause if known, change made (file), or why it is accepted.
```

### F-001 Non-interactive tool shell lacks NVM Node
Date: 2026-11-16 · Phase: 0 · Tags: harja, e2e-general · Status: resolved
Observation: scanner failed with `node: command not found` (exit 127).
Cause / action: `.bashrc` returns before NVM init in non-interactive shells. Initialize NVM explicitly in each tool command (runbook has the command).

### F-002 No Docker access on host; database via host psql
Date: 2026-11-19 · Phase: 0 · Tags: harja · Status: accepted
Observation: no `/usr/local/bin/docker`, user not in `docker` group; `terminaaliKomento` falls back to host `psql -h localhost -U harja harja`.
Cause / action: pilot keeps the host-`psql` route explicitly; `CYPRESS_tietokantaKontti` stays unset.

### F-003 Historical slowdown after 10.2.0
Date: 2026-11-16 · Phase: 0 · Tags: cypress, e2e-general · Status: hypothesis
Observation: user reports all tests very slow / timing out on versions after 10.2.0 (12+ tested); `testIsolation` ruled out by the user.
Cause / action: suspected Cypress HTTP proxy overload from the many requests of the unoptimized ClojureScript dev build. Relevant to any tool that proxies traffic. Pilot tests it with 16.x native Chrome networking.

### F-004 Cost-planning spec depends on accumulated browser state
Date: 2026-11-16 · Phase: 0 · Tags: harja, e2e-general · Status: accepted
Observation: `s1_mhu_kustannussuunnitelma.cy.js` opens the page once in `before`; later suites rely on that page and database state.
Cause / action: temporary enclosing suite with `testIsolation: false`. Any rewrite (Cypress or other tool) must either keep a shared page per file or make tests independent.

### F-005 Tests run database setup/cleanup via shell
Date: 2026-11-16 · Phase: 0 · Tags: harja, cypress, e2e-general · Status: open
Observation: `alustaKanta` and `siivoaSanktiotKannasta` use removed `cy.exec()`; sanctions helper reads removed `Cypress.env`.
Cause / action: replace with named Node-side database tasks (see [API contract](references/api-migration.md)). The same Node-side helpers can be reused by another framework's fixtures.

## History

One line per session or decision: `YYYY-MM-DD — what was done or decided (finding/run IDs)`.

- 2026-11-16 — Pilot scope agreed: three specs, 55 cases, direct jump 10.2.0 → 16.x, cost-planning isolation exception (F-004). Scanner: 119 findings (F-001).
- 2026-11-19 — Host runtime confirmed (Node 24.22.1, npm 11.19.1, Chrome); `harjadb` via host `psql` (F-002); hang-observation bound defined; rescan 125 findings.
- 2026-11-20 — Run protocol simplified to a quick feasibility check (four runs per version, user judges). Progress log introduced.
