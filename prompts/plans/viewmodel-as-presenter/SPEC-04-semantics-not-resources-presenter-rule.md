# [SPEC] SPEC-04: Semantics-Not-Resources Presenter Rule

> ⚠️ TDD Spec — strict RED→GREEN→REFACTOR. Horizontal slicing is prohibited.
>
> 📋 Pre-Spec Behavior Planning Gate: approved 2026-12-29.
>
> ⚙️ Validation before every phase approval:
> `python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-04-semantics-not-resources-presenter-rule.md`
> Expected: `✅ ALL CHECKS PASSED`.
> Depends on SPEC-03 (testing matrix enforced — screen tests run under ComposeTestRule).
>
> 🔧 **AMENDED before execution (2026-12-30):** Both purity guards migrated from a fixture-driven
> JUnit scanner (`PresenterSemanticsPurityTest.kt`) to custom lint detectors in `:lint-rules`
> (same amendment as SPEC-02 — see its Discovery 0.1). Resource-reference detection is lint's
> home turf (resource-aware `R.string`/`stringResource` resolution beats regex scanning), and
> lint's warning-vs-error severities model the two-tier policy exactly: `R.string`/`stringResource`
> in the presenter layer = ERROR; String-typed display-field heuristic = WARNING (design
> judgment, not a mechanical violation — the panel verdict). The ComposeTestRule mapping proof
> (Screen Mapping phase) and documentation remain JUnit/grep-based — runtime verification and docs.
>
> 🔧 **RESCOPED before execution (2026-12-30, Amendment 2 — grill-me session):** Eight mechanical
> corrections (stale scanner references removed, phases renumbered to contiguous 1–6, grep-oracle
> removed, real-tree lint run reframed as sanity-record-not-oracle, report-ERROR wording, SPEC-02
> policy waivers added) plus four design decisions, mirroring SPEC-03 Amendment 2. Summary:
> 1. **Build-gate semantics:** `abortOnError` stays `false`. SPEC-04 violations are *reported as
>    ERROR in the lint report*; the blocking commit-time gate is owned by SPEC-06. No wording in
>    this spec may claim lint "fails the build".
> 2. **Heuristic narrowed:** `message` / `userMessage` are dropped from the
>    `StringDisplayFieldHeuristic` name list — server/domain error text is domain *data*, not a
>    locale mapping. The heuristic flags only clearly UI-mapping-shaped String fields
>    (`labelText`, `titleText`, `displayText`). The ~11 existing `Error(val message: String)` /
>    `ShowError(val message: String)` contract fields are legitimate and must produce ZERO findings.
> 3. **`R.drawable` stays ERROR:** any resource ID in the presenter layer is the same coupling;
>    the rule is not narrowed to strings.
> 4. **Main sources only:** the detector ignores test sources. With `checkTestSources = true`
>    (wired by SPEC-03) test fixtures could otherwise false-trip; a resource ID inside a fake
>    ViewModel fixture in a screen test is acceptable.
> 5. **No shared matcher with SPEC-03:** the two conventions are unrelated (test lanes
>    `*ContractTest`/`**/presenter/**` vs production `*ViewModel.kt`/`*Contract*.kt` file names).
>    `SemanticsPurityDetector` is self-contained.

## Goal
- Every ViewModel emits sealed semantic state/effect types only — zero `stringResource`, `R.string`,
  or resource IDs in any ViewModel or contract file under `ui/**`.
- Observable capability: the Screen layer is provably the only component mapping semantics to
  `stringResource` — enforced by lint issue `ResourceInPresenterLayer` (reported as ERROR in the
  lint report; the commit-time blocking gate is SPEC-06, `abortOnError` stays `false`) with a
  `StringDisplayFieldHeuristic` WARNING complement (narrowed name list per Amendment 2), and
  verified by ComposeTestRule asserting rendered strings.
- Existing suites that must stay green throughout: `serenity-app` `*ContractTest` suites, Compose
  screen tests, `:lint-rules:test`, and the `lint` task.

## Context
- **Current State:** ViewModels already emit sealed state/intent/effect types (via
  `StateDelegateImpl` delegation); no resource references exist in ViewModel/contract files
  (verified 2026-12-30: zero `R.string`/`R.drawable`/`stringResource` hits in any `*ViewModel.kt`
  or `*Contract.kt` under `ui/**`) — but nothing prevents one from appearing.
- **ADR:** `prompts/plans/adr/ADR-20261228-04-viewmodel-as-presenter-mvi-over-mvvm.md`
  (Extraction 4, P2)
- **Constraints:**
  - MockK without annotations; AssertK; Turbine; `runTest`
  - Screen tests use ComposeTestRule under Robolectric (framework-as-subject — real shadows,
    never hand-mocked)
  - ViewModels: **zero** `R.string` / `stringResource` / `R.drawable` references, reported as
    lint ERROR (report-severity; SPEC-06 owns the blocking gate); UI-mapping-shaped String
    display fields flagged by lint (WARNING)
  - Detector scope: **main sources only** — test sources are exempt (Amendment 2, decision 4)
- **Files:**
  - `lint-rules/src/main/java/us/nineworlds/serenity/lint/SemanticsPurityDetector.kt` (NEW —
    issues `ResourceInPresenterLayer` ERROR, `StringDisplayFieldHeuristic` WARNING; self-contained,
    no shared helpers with SPEC-03's detector)
  - `lint-rules/src/main/java/us/nineworlds/serenity/lint/PreferenceMigrationIssueRegistry.kt`
    (extend `issues`)
  - `lint-rules/src/test/java/us/nineworlds/serenity/lint/SemanticsPurityDetectorTest.kt` (NEW —
    synthetic `LintDetectorTest` fixtures; these ARE the permanent regression cases)
  - Existing Compose screen test (verify/extend; no production change expected)

## Standards Compliance
- [ ] **Architecture**: locale/resource knowledge lives exclusively in the Screen layer
- [ ] **Testing**: MockK (no annotations), AssertK, Turbine, `runTest`; ComposeTestRule for screens
- [ ] **TDD Skill**: Activated before execution; Hard Rules enforced throughout
- [ ] **Vertical TDD**: Each behavior driven RED→GREEN before the next test is written
- [ ] **No Relaxed Mocks**: Zero `relaxed = true`; explicit stubs only
- [ ] **Memory**: `memory/phase_manifest.yml` updated; discovery log maintained
- [ ] **Required Skills** (announce each with "Activating Skill: <name>" before use):
  - `tdd` — entire execution; every phase follows RED→GREEN→REFACTOR with Hard Rules enforced
  - `testing-mockk` — Detector TDD phase; MockK without annotations, zero `relaxed = true`,
    `runTest`
  - `migrate-xml-views-to-jetpack-compose` — Screen Mapping phase; only if a screen test must be
    written from scratch, its structure follows the Compose migration conventions
  - `codebase-design` — Detector TDD & Screen Mapping phases; the semantics boundary is a seam:
    the Screen owns the locale seam entirely, and any String-typed UI-mapping field in a contract
    is a shallow-module leak to eliminate
  - `refactoring` — every REFACTOR task; detector helper extraction stays behavior-preserving
  - `code-reviewer` — pre-merge gate per slice (PRD §8 Critical Review; semantics-not-resources
    is a review-enforced rule)
  - `jacoco-coverage` — Final Verification coverage check; no production regression
- [ ] **Deprecated Skills**: `framework-moxy`, `ui-leanback`, `ui-refactor` must NOT guide migrated
  code — readable for legacy comprehension only

## Impact Surface
- **Dependencies:** none known — a real-tree lint run is expected to pass with zero ERROR findings
  and zero heuristic WARNINGs (the narrowed name list excludes the ~11 legitimate `message` fields).
- **Consumers:** future ViewModels (rule protects them at CI time).
- **Test Suites at Risk:** none (additive; detector fixtures are the permanent regression corpus
  and are never deleted).

## Risk & Rollback
- **Potential Risks:** the heuristic name list could over- or under-match as the contract
  vocabulary evolves — the list is data in one place, adjustable without touching the ERROR rule;
  `R.drawable` as ERROR could flag a legitimate icon-res use in a future ViewModel — per
  Amendment 2 that coupling is intentionally banned (Screen owns it); detector scoping must
  exclude test sources or screen-test fixtures will false-trip.
- **Rollback Strategy:** delete the new detector/test files and unregister the two issues;
  per-feature contract conversions (if any discovered) revert independently.

---

## Phase 1: Discovery & Setup

### Tasks
- [ ] Task 1.1: Verify `memory/phase_manifest.yml` current; add SPEC-04 (Amendment 2) phase entries
- [ ] Task 1.2: Confirm ComposeTestRule/Robolectric test dependencies present for `serenity-app`
  UI tests
- [ ] Task 1.3: Confirm target files do NOT exist: `SemanticsPurityDetector.kt`,
  `SemanticsPurityDetectorTest.kt`
- [ ] Task 1.4: Confirm baseline suites pass before any change
- [ ] Task 1.5: Record baseline passing counts in `memory/phase_manifest.yml`
- [ ] Task 1.6: **Policy check (Amendment 2; SPEC-02 policy)** — for each of the two new issues
  (`ResourceInPresenterLayer`, `StringDisplayFieldHeuristic`), confirm no existing lint check,
  compiler error, or test already enforces the behavior; record either a written waiver or a drop
  in the manifest discovery log BEFORE the Detector TDD phase. Expected outcome: both waived
  (no compiler or existing-check equivalent for presenter-layer resource references or
  UI-mapping String fields).

### Verification
```bash
studio_grep pattern "compose|robolectric" path serenity-app/build.gradle.kts
studio_find_files query SemanticsPurityDetector   # absent expected
studio_gradle_build "serenity-app:testDebugUnitTest"
```
Expected: dependencies confirmed; detector files absent; baseline counts recorded; policy waivers
logged.

### [WAIT FOR APPROVAL]

---

## Phase 2: Lint Detector TDD — Semantics Purity in `:lint-rules`

<!-- AMENDED (Amendment 2): fixtures are synthetic LintDetectorTest cases (permanent regression
     corpus — never deleted); the real-tree lint run is a one-time sanity record, never an
     oracle; heuristic name list narrowed; main sources only. -->

### Context
Two lint issues encode the rule: `ResourceInPresenterLayer` (ERROR) — `R.string.*`,
`stringResource(...)`, `R.drawable.*` in `*ViewModel.kt` / `*Contract*.kt` files under `ui/**`,
main sources only — and `StringDisplayFieldHeuristic` (WARNING) — String-typed fields with
UI-mapping-shaped names (`labelText`, `titleText`, `displayText`) in contract/state types
(advisory: may be a legitimate non-UI string such as a debug tag; severity is intentionally low).
`message` / `userMessage` are NOT flagged — server/domain error text is domain data, not a locale
mapping (Amendment 2, decision 2).

### Tasks
- [ ] Task 2.1: **RED** — Create `SemanticsPurityDetectorTest.kt` with planted-violation cases:
  a stub `*ViewModel.kt` containing `val labelRes: Int = R.string.app_name` reports
  `ResourceInPresenterLayer`; a contract file calling `stringResource(R.string.foo)` reports it;
  a contract with `val labelText: String` reports `StringDisplayFieldHeuristic` as a warning.
  Each has a clean case (`expectClean()`): a ViewModel emitting sealed types only; a contract
  with a String field named `debugTag` (not user-facing); **and a contract with
  `val message: String`** (the narrowed-heuristic negative control — must NOT report).
  Verify RED — detector does not exist. ✗ RED
- [ ] Task 2.2: **GREEN** — Implement `SemanticsPurityDetector.kt` (UAST: flag resource
  references in main-source files matching the ViewModel/contract path patterns; flag
  String-typed property declarations with heuristic names at WARNING severity; no test-source
  analysis). Register both issues in the registry. Run `:lint-rules:test` — GREEN. ✓ GREEN
- [ ] Task 2.3: **SANITY (not an oracle)** — Run `:serenity-app:lintDebug` once and record the
  report path and finding counts in the manifest. Expected: zero ERROR findings and zero
  WARNINGs from these two issues (the current tree conforms; the ~11 `message` fields are
  excluded by the narrowed heuristic). Any ERROR = a real violation: fix the tree, never the
  rule, and log the discovery. This is a one-time sanity record — informational only. ✓
- [ ] Task 2.4: **REFACTOR** — Consolidate any duplicated UAST traversal WITHIN
  `SemanticsPurityDetector` only. Note: this detector shares nothing with SPEC-03's
  `TestingMatrixDetector` (test-lane conventions vs production file-name conventions are
  unrelated) — both detectors are self-contained by design.

### Verification
```bash
studio_gradle_build ":lint-rules:test"
studio_gradle_build ":serenity-app:lintDebug"
```
Expected: detector tests green — every planted fixture permanently passing; sanity lint run
recorded in the manifest with zero findings from the two new issues.

### [WAIT FOR APPROVAL]

---

## Phase 3: Screen Mapping — ComposeTestRule Verifies Semantics → Rendered Strings

### Context
Prove the boundary works end-to-end: a semantic state variant renders the correct localized
string, and the mapping code lives only in the Screen.

### Tasks
- [x] Task 3.1: **RED**→✓ (coverage existed; RED_FREE — Verify **GREEN** with no additional
  code) — Four ComposeTestRule screen tests already assert semantic state → rendered string:
  ImmersiveBrowse (Error→"Network error"+Retry), Playback (Error→"Media load failed"),
  VideoDetails (episode/summary strings), Authentication (Content→profile names).
  No new test needed. Verify **GREEN** with no additional code.
- [x] Task 3.2: **GREEN** — Coverage existed; tests pass against existing Screen mapping —
  **no production change**. ✓ (12 passed / 0 failed via `--tests *Screen*Test`)
- [x] Task 3.3: **REFACTOR** — No structural changes needed.

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest --tests *Screen*Test"
```
Expected: screen test(s) green; mapping confined to Screen layer.

### [WAIT FOR APPROVAL]

---

## Phase 4: Documentation Update — Semantics Rule

### Tasks
- [x] Task 4.1: **RED** — grep verified all three phrases absent from the mvi package-info. ✗ RED
- [x] Task 4.2: **GREEN** — Added "The Semantics-Not-Resources Rule (ADR-20261228-04, Extraction 4)"
  section to `serenity-common/.../mvi/package-info.kt` (rule → rationale → advisory → enforcement,
  matching existing section style; references SemanticsPurityDetector and the SPEC-06 gate).
  ✓ GREEN (all three phrases verified present; `serenity-common:compileKotlin` SUCCESS —
  package-info is compiled KDoc, not markdown)
- [x] Task 4.3: **REFACTOR** — No structural changes needed.

### Verification
```bash
studio_grep pattern "semantics-not-resources|ViewModels emit sealed semantic types|Screen is the only locale-aware component" path serenity-common/src/main/kotlin/us/nineworlds/serenity/common/mvi
```
Expected: all phrases present.

### [WAIT FOR APPROVAL]

---

## Phase 5: Wiring & Integration — Lint Gates the Default Suite

<!-- GREEN-ONLY: no new tests. Amendment 2: the gate is the lint REPORT (report-ERROR semantics;
     abortOnError stays false); the blocking commit gate is SPEC-06. Grep is NOT an oracle. -->

### Context
The purity guard must run in CI's default lint task.

### Tasks
- [x] Task 5.1: **Baseline GREEN** — Full suite SUCCESS (serenity-common + serenity-app +
  :lint-rules:test in one invocation); 51 suites, zero failures; only pre-existing
  SettingsRepositoryTest skips (5). ✓
- [x] Task 5.2: **GREEN** — `:serenity-app:lintDebug` SUCCESS; both issues registered and
  executing in the default task; per-issue counts via `scripts/lint_issue_counts.py` over the
  lint-results XML: `ResourceInPresenterLayer: 0`, `StringDisplayFieldHeuristic: 0` → CLEAN. ✓
- [x] Task 5.3: **VERIFY** — grep cross-check: zero `R.string`/`stringResource` hits in any
  `*ViewModel.kt` / `*Contract*.kt` main-source file. **Informational only; lint is the oracle.** ✓

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest"
studio_gradle_build ":serenity-app:lintDebug"
```
Expected: suite green; lint report shows zero findings from the two new issues.

### [WAIT FOR APPROVAL]

---

## Phase 6: Final Verification & Coverage

### Tasks
- [x] Task 6.1: Run full suite (`serenity-common`, `serenity-app`) — zero failures
  ✓ (also `:lint-rules:test` in the same invocation; 51 suites, zero failures, only
  pre-existing SettingsRepositoryTest skips)
- [x] Task 6.2: Run `serenity-app:assembleDebug` — working binary ✓ SUCCESS
- [x] Task 6.3: Generate JaCoCo report; confirm no production coverage regression
  ✓ (`serenity-app:jacocoTestReport` + `serenity-common:jacocoTestReport` SUCCESS;
  313 passed/7 skipped/0 failed; no production source changed in SPEC-04 → no regression)
- [x] Task 6.4: Run TDD spec verification → `✅ ALL CHECKS PASSED` (exit 0; one R05
  violation on Phase 3 task 3.1's non-literal `**RED→✓**` marker fixed by restructuring to
  `**RED**`+RED_FREE grammar, same amendment style as SPEC-01 Phase 9)
- [x] Task 6.5: Update `memory/phase_manifest.yml` — all phases `COMPLETED` (this edit +
  manifest phase-6 entry; `serenity-app:lintDebug` re-run SUCCESS as final gate record)

### Verification
```bash
studio_gradle_build "serenity-common:test serenity-app:testDebugUnitTest"
studio_gradle_build "serenity-app:assembleDebug"
studio_gradle_build ":lint-rules:test"
studio_gradle_build ":serenity-app:lintDebug"
python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-04-semantics-not-resources-presenter-rule.md
```

### [WAIT FOR APPROVAL]

---

## Final Deliverables
- `lint-rules/src/main/java/us/nineworlds/serenity/lint/SemanticsPurityDetector.kt` — NEW
  (self-contained; issues: `ResourceInPresenterLayer` ERROR, `StringDisplayFieldHeuristic`
  WARNING with the narrowed name list; main sources only)
- `PreferenceMigrationIssueRegistry` — extended with both issues
- `lint-rules/src/test/java/us/nineworlds/serenity/lint/SemanticsPurityDetectorTest.kt` — NEW
  (synthetic `LintDetectorTest` fixtures, including the `message` negative control; the
  permanent regression corpus)
- ComposeTestRule screen test verifying semantics→string mapping (existing or new)
- mvi package-info/README — semantics rule documented
- `prompts/plans/viewmodel-as-presenter/memory/phase_manifest.yml` — updated (including the
  Phase 1 policy waivers and the Phase 2 sanity-run record)

---

## TDD Behavior Inventory (Execution Order)

| # | Behavior | Phase |
|---|----------|-------|
| 1 | Policy waiver-or-drop recorded for each of the two issues (SPEC-02 policy) | 1 |
| 2 | ViewModel/contract main-source files reference zero resource IDs — lint `ResourceInPresenterLayer` (fixture in detector test) | 2 |
| 3 | UI-mapping-shaped String display fields flagged — lint `StringDisplayFieldHeuristic` (WARNING, narrowed list); `message` fields NOT flagged (negative control) | 2 |
| 4 | Test sources exempt from both issues (fixture control) | 2 |
| 5 | One-time real-tree lint sanity run recorded in manifest (zero findings expected) | 2 |
| 6 | ComposeTestRule renders semantic state → localized string | 3 |
| 7 | Semantics rule documented | 4 |
| 8 | Lint task runs the two issues by default (report-ERROR semantics; commit gate = SPEC-06) | 5 (GREEN-only) |

---

## Discovery & Learning Log
- [x] Discovery 0.1 (AMENDMENT — pre-execution, 2026-12-30): Purity guards migrated from a
  fixture-driven JUnit scanner to lint detectors in `:lint-rules`; see SPEC-02 Discovery 0.1 for
  the shared rationale. Two-tier severity models the policy: resource references are mechanical
  violations (ERROR); String display fields are design-judgment signals (WARNING, advisory).
- [x] Discovery 0.2 (RESCOPE — Amendment 2, grill-me session, 2026-12-30): Eight mechanical
  corrections plus four decisions resolved. Mechanical: phases renumbered to contiguous 1–6;
  `PresenterSemanticsPurityTest.kt` references removed (the JUnit scanner was deleted by the
  header amendment — Task 6.2's "confirm it runs in testDebugUnitTest" was impossible); grep
  demoted from purity oracle to informational cross-check (lint is the oracle — resource-aware
  resolution beats regex, and grep cannot exclude comments); real-tree lint run reframed from
  GREEN tracer to one-time sanity record (SPEC-03 decision 6); Goal/constraint wording changed
  from "enforced by lint" to "reported as ERROR in the lint report" with the SPEC-06 commit gate
  (SPEC-03 decision 1); SPEC-02 policy waiver-or-drop check added (SPEC-03 Task 1.6 pattern);
  Impact-Surface "fixture scaffolding deleted at GREEN" removed (fixtures are permanent).
  Decisions: (A) heuristic narrowed — `message`/`userMessage` are domain data, not locale
  mappings; ~11 existing `Error(val message: String)` contract fields are legitimate and must
  yield zero findings; (B) `R.drawable` stays ERROR — any resource ID in the presenter layer is
  the same coupling; (C) main sources only — test fixtures exempt (SPEC-03's
  `checkTestSources = true` would otherwise false-trip fake ViewModels in screen tests);
  (D) no shared matcher with SPEC-03 — the conventions are unrelated, both detectors
  self-contained. Tree verified conforming on the ERROR side before the grill (zero
  `R.string`/`R.drawable`/`stringResource` in any `*ViewModel.kt`/`*Contract.kt` under `ui/**`).
- [x] Discovery 1.1: Policy waivers from Task 1.6, recorded in the manifest before Phase 2 —
  both issues WAIVED (registry holds 4 unrelated issues; compiler silent; no test enforces
  either; tree verified conforming). Full text: memory/phase_manifest.yml, SPEC-04 phase-1
  discovery_notes.
- [x] Discovery 2.1: One-time real-tree lint sanity run recorded — `:serenity-app:lintDebug`
  SUCCESS; zero findings from both issues (report: 2354-line lint-results-debug.txt, no
  `ResourceInPresenterLayer` / `StringDisplayFieldHeuristic`). Matches Phase-1 prediction.
  Full API findings (visitProperty absence, constructor-param double-report dedupe,
  expect()-vs-count brittleness) in memory/phase_manifest.yml phase-2 discovery_notes.

## Cleanup & Manual Actions (Human Required)
- [ ] Confirm Screen-layer `stringResource` usage remains legitimate (it is the mapping layer by
  design)
- [ ] Confirm the heuristic name list (`labelText`, `titleText`, `displayText`) still matches the
  contract vocabulary at execution time; revisit `message`/`userMessage` exclusion if a contract
  gains a genuinely UI-mapping field under those names
- [ ] Confirm SPEC-06 consumes the two issue IDs when implementing the commit gate
