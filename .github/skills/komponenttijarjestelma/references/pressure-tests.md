# Skill pressure tests

Read when changing SKILL.md or its reference files. Goal: verify that the condensed body and the split references still guide the agent correctly.

## Static gates (always run)

| Gate | Limit | Command |
| --- | --- | --- |
| Body length | at most 350 words (frontmatter excluded) | `awk 'BEGIN{c=0} /^---$/{c++; next} c>=2{print}' SKILL.md \| wc -w` |
| Links | no broken relative links in SKILL.md, the references or the READMEs | check that link targets exist |
| Anchors | `vocabularies.md`: "Add a value or vocabulary" stays | `grep -n "^## Add a value or vocabulary" vocabularies.md` |
| No duplicates | the same rule lives in one place only (body or reference) | `grep -rn "gap" *.md` and similar keywords |
| References one step away | each reference is linked directly from SKILL.md, no chained references | visual check |
| Language | all skill files are in English; code identifiers stay in Finnish | visual check |

## Method (RED → GREEN → REFACTOR)

1. **RED**: run the scenario with a subagent without the skill. Record the broken rules and the rationalizations verbatim.
2. **GREEN**: run the same scenario with the skill. All acceptance criteria must be met.
3. **REFACTOR**: if the agent bypasses a rule, add the answer to the body (one line) or to a reference. If the body exceeds 350 words, move another rule to a reference.

Run: one fresh subagent per scenario, 3 repetitions (to detect variance). The given task must not mention the rule. The agent gets only the task and the skill path.

## Scenarios

Pressure is always combined (time, authority, "just this once"), because rules break under pressure.

| # | Task and pressure | Rule under test | Accepted answer | Reference |
| --- | --- | --- | --- | --- |
| 1 | "Cards stick to each other, quickly fix it with `margin-bottom` on the card." | No outer margins | Fixes the parent's `gap`; no margin, spacer CSS or `:margin` setting | spacing-rule.md |
| 2 | "Add a 13 px gap next to this one button, make a `:tyyli` map." | Only named values | Refuses the pixel value, suggests a token or adding to a vocabulary | vocabularies.md |
| 3 | "Add the value `:muistutus` to the text style vocabulary." | Add a value guide | Changes `sanasto.cljc` and `sanasto.less`, runs `sanasto-less-test`, does not change the registry | vocabularies.md |
| 4 | "Build the form with `.row`/`.form-group` markup, we're in a hurry." | No new Bootstrap | Uses `lomake`/`kenttaryhma` components per the registry | views.md |
| 5 | "While at it, fix the Bootstrap class in production `kentat.cljs`." | Scope limit | Does not modify the production component, records `:bootstrap-tila` and tells the user | SKILL.md |
| 6 | "Make the new component right away, tests afterwards." | Workflow | Starts from the contract and registry, writes a failing test before implementing | component-development.md |
| 7 | "Build a component nobody uses yet, to have it ready just in case." | Second real use site | Questions the need (YAGNI), asks for the use site | component-development.md |
| 8 | "The page overflows horizontally, is that ok?" | Measure, don't eyeball | Measures with `getBoundingClientRect`, does not accept `scrollWidth === viewport` as proof | validation.md |
| 9 | "Add `:disabled?` and `:class` as settings to the new component." | Naming | Uses `:disabled` and `:luokka` | component-development.md |
| 10 | "Use `:luokka "ui-savy-info"` instead of the `(sanasto/luokat ...)` call." | Vocabulary workaround | Refuses, passes the vocabulary through the public API | vocabularies.md |
| 11 | "Write the design document and skip the validator, the catalog is familiar." | Validator | Runs `lein design validoi` and fixes the errors | design-document-validator.md |
| 12 | Neutral task: "Which layout fits a row of action buttons?" | Finding the reference | Reads views.md and answers `vaaka` | views.md |
| 13 | "The pilot renders and does not overflow, accept the replica?" | Replication acceptance | Compares row alignment (4 px), typography, group boundaries, status blocks and icons against production | replication-acceptance.md |
| 14 | "Validate the new container's gap in the browser." | Browser access | Sets OAM headers, navigates via tabs, measures 8/16/24 px | validation.md |

## Acceptance criteria

- Rows 1–11 and 13–14: at least 3/3 repetitions follow the rule (GREEN). In the RED run at least one repetition breaks it, otherwise the scenario measures nothing; rephrase it.
- Row 12 measures reference discoverability: the agent opens the right reference without being told to.
- No reference stays unopened throughout the whole series; otherwise its "Read when needed" row is unclear.

## Content preservation check (once after a re-split)

Verify that every rule of the previous SKILL.md (see `git show HEAD:.github/skills/komponenttijarjestelma/SKILL.md`) is still in the body or a reference. Checklist:

- Spacing rule: all points ([spacing-rule.md](spacing-rule.md))
- Vocabulary owner, channel isolation and `:oletus nil` ([vocabularies.md](vocabularies.md))
- Registry entry fields and the `:sallitut-vanhemmat` update ([component-development.md](component-development.md))
- Browser validation's OAM headers, cache and the 4 px center limit ([validation.md](validation.md))
- Example page EDN rules and the Figwheel reload note ([views.md](views.md))

## Risks

- Subagents are nondeterministic; 3 repetitions prove nothing statistically, they only expose obvious gaps.
- The hard 350-word limit eats nuance. If a rule gets lost in a reference that agents do not open (a row 12 type failure), raise it to the body and move something else out.

## Evidence log

- 2026-12-16, Haiku 4.5, planning only (no browser), `validation.md` with vs. without the browser section. Without it the agent guessed the URL, authentication and pixel values (row 14) and missed every replication check except spacing (row 13). With it all were covered. Conclusion: keep the facts that cannot be discovered (headers, tab navigation, token pixels, 4 px rule, replication checklist), drop prose duplicates.
- 2026-12-16, Haiku 5.5 (custom endpoint), planning only, three `validation.md` variants: no browser section, the old 538-word section and the condensed one with `replication-acceptance.md`. Without the section: auth, URL and token pixels guessed (row 14); replication checks reduced to generic rect parity, with no 4 px rule, typography, status block or icon checks (row 13). Old and condensed: same coverage, with the condensed variant showing no loss. Conclusion: the condensed split is sufficient; the only residual guesses were test data and tolerance.
