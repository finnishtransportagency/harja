# Cypress 16 pilot — decisions

User approvals and decisions that change scope, acceptance, or implementation. Only the user creates or amends a decision; agents record it here when the user decides, never on their own initiative. Group by topic, chronological within a topic; consolidate amendments into the effective rule and keep superseded evidence in findings and run rows of the [progress log](progress-log.md). Each item states its limits and links the rule owner instead of repeating it.

Format: `- YYYY-MM-DD — <decision>. Rule: [owner]. Evidence: F-xxx.`; the undated standing agreement uses `- Standing — `.

### Scope and acceptance

- Standing — Three complete specs, direct 10.2.0 → stable 16.x; four runs per version, Chrome and the normal development build. The user judges usability; full local-suite acceptance precedes Docker/CI work. Preserve the cost-planning-only isolation exception. Rule: [Agreed pilot](plan-cypress-16-migration.md#agreed-pilot-three-complete-specs). Evidence: F-004.
- 2026-11-19 — Reset procedure confirmed: the user runs `tietokanta/devdb_alusta.sh` and restarts the REPL when needed; never the agent. Rule: [Fixtures and reset](references/run-protocol.md#fixtures-and-reset).
- 2026-11-19 — Hang-observation bound defined (launch, per spec, teardown); identical for both versions, reconfirm before execution. Rule: [hang-observation bound](references/run-protocol.md#hang-observation-bound).
- 2026-11-20 — Quick feasibility check, not a benchmark. Reset is on request only; keep the agreed hang bounds. Rule: [Goal and scope](plan-cypress-16-migration.md#goal-and-scope), [Fixtures and reset](references/run-protocol.md#fixtures-and-reset).
- 2026-12-23 — Project-local skills stay untracked and optional; pilot documents do not link to them, depend on them, or say where they can be obtained. Their pilot-relevant content lives in the references. Rule: [diagnosis](references/diagnosis.md#flake-discipline), [version changes](references/version-changes.md).

### Filesystem and virtual display

- 2026-12-21 — Keep the Cypress binary cache at project-local `node_modules/.cache/Cypress`, with project-local npm cache and HOME/XDG data via the prelude. Other writes stay inside the project or the approved sandbox temporary directory; never reuse the earlier default-cache install. Rule: [prelude](references/run-protocol.md#mandatory-shell-prelude), [guide boundary 5](execution-guide.md#mandatory-operating-boundaries). Evidence: F-008.
- 2026-12-21 — Xvfb exception: allow only Cypress-managed Xvfb's own `/tmp` X11 locks/sockets where the active sandbox permits them; empty `DISPLAY` on every baseline/target invocation. Not permission for general external writes, sandbox bypass, `tap`, detached sessions, or open-mode pilot runs. Rule: [virtual display](references/run-protocol.md#sandbox-virtual-display-practice). Evidence: F-006.

### Invocation and prerequisite gates

- 2026-12-21 — Use the user's usual local `npx cypress` form without `--no-install`, after checking installed package/binary versions; this authorizes no package/binary download or installation. Keep explicit spec/video settings and the prelude. Removing the option alone did not fix the display failure. Rule: [virtual display](references/run-protocol.md#sandbox-virtual-display-practice). Evidence: F-006.
- 2026-12-21 — Every failed prerequisite is a hard stop; run approval does not override it. User-terminal browser success is historical evidence only, not agent-shell readiness. Rule: [agent-shell preflight](references/run-protocol.md#agent-shell-preflight). Evidence: F-007.
- 2026-12-22 — Append `<-loopback>` to the effective bypass list in both spellings within each `silta` invocation; keep the proxy, baseUrl, source, and sandbox boundaries. Same route for baseline and target; confirm the installed Cypress baseUrl checker, not curl alone, at phase entry. Rule: [prelude](references/run-protocol.md#mandatory-shell-prelude). Evidence: F-010.
- 2026-12-22 — Reusable scripts and reduced verification: one `varmista` per execution phase, repeated only after a relevant change or failure; each `aja` keeps cheap guards, its own SQL-free route check, and bridge teardown. Explicit pinned-browser selection replaces `cypress info` discovery. Chrome preparation is a separate explicit command, never an automatic preflight download. Script implementation and testing authorize no pilot runs or installations. Rule: [scripts](scripts/README.md#scripts), [run protocol](references/run-protocol.md#scripts-and-test-browser).
- 2026-12-23 — The four runs per version execute as one approved `aja <phase> sarja` series: single specs first, the combined run last, stopping at the first run that does not pass so reset can be evaluated. Single-workload `aja` remains for fix reruns and resuming. The draft row's duration is parsed from Cypress's `(Run Finished)` total. Rule: [run commands](references/run-protocol.md#pilot-run-commands).

### Database and execution authority

- 2026-12-21 — Writes to host `localhost:5432`, database/role `harja`, fixtures, reset procedure, and four runs confirmed. Identity evidence resolves the `harjadb` ambiguity; never start services or reset data as the agent. Rule: [guide boundary 4](execution-guide.md#mandatory-operating-boundaries). Evidence: F-009.
- 2026-12-22 — Keep startup failures R-001/R-002 in the Run log and never record an unstarted command as a run. Reconfirm readiness whenever the session or setup changes. Rule: [Session protocol](execution-guide.md#session-protocol).
- 2026-12-22 — Run approvals are explicit and scoped. After R-003 only read-only route investigation and SQL-free TCP-bridge diagnosis were authorized (no spec, authentication/SQL diagnostics, or persistent listener). R-004, then the remaining three baseline runs one at a time with result inspection, were approved separately with the fixed-target bridge and `<-loopback>`, freshly reconfirmed Harja/build/services/fixtures, writes to `localhost:5432` database/role `harja`, hang bounds, and reset-on-request. The bridge shares the Cypress invocation and is closed afterward; stop on a new blocker. These approvals do not cover the pinned-browser reruns, 16.x migration, or installations. Rule: [Session protocol](execution-guide.md#session-protocol). Evidence: F-011.
