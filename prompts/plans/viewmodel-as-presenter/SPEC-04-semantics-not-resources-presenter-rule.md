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
> (Phase 4) and documentation remain JUnit/grep-based — runtime verification and docs.

## Goal
- Every ViewModel emits sealed semantic state/effect types only — zero `stringResource`, `R.string`, or resource IDs in any ViewModel or contract file under `ui/**`.
- Observable capability: the Screen layer is provably the only component mapping semantics to `stringResource` — enforced by lint issue `ResourceInPresenterLayer` (ERROR) with a `StringDisplayFieldHeuristic` WARNING complement — and verified by ComposeTestRule asserting rendered strings.
- Existing suites that must stay green throughout: `serenity-app` `*ContractTest` suites, Compose screen tests, `:lint-rules:test`, and the `lint` task.

## Context
- **Current State:** ViewModels already emit sealed state/intent/effect types (via `StateDelegateImpl` delegation); no resource references are known to exist in ViewModel/contract files — but nothing prevents one from appearing.
- **ADR:** `prompts/plans/adr/ADR-20261228-04-viewmodel-as-presenter-mvi-over-mvvm.md` (Extraction 4, P2)
- **Constraints:**
  - MockK without annotations; AssertK; Turbine; `runTest`
  - Screen tests use ComposeTestRule under Robolectric (framework-as-subject — real shadows, never hand-mocked)
  - ViewModels: **zero** `R.string` / `stringResource` / `R.drawable` references, enforced by lint (ERROR); String-typed display fields flagged by lint (WARNING)
- **Files:**
  - `lint-rules/src/main/java/us/nineworlds/serenity/lint/SemanticsPurityDetector.kt` (NEW — issues `ResourceInPresenterLayer` ERROR, `StringDisplayFieldHeuristic` WARNING)
  - `lint-rules/src/main/java/us/nineworlds/serenity/lint/PreferenceMigrationIssueRegistry.kt` (extend `issues`)
  - `lint-rules/src/test/java/us/nineworlds/serenity/lint/SemanticsPurityDetectorTest.kt` (NEW)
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
  - `testing-mockk` — Phase 2; MockK without annotations, zero `relaxed = true`, `runTest`
  - `migrate-xml-views-to-jetpack-compose` — Phase 4; only if a screen test must be written from
    scratch, its structure follows the Compose migration conventions
  - `codebase-design` — Phases 2 & 4; the semantics boundary is a seam: the Screen owns the
    locale seam entirely, and any String-typed display field in a contract is a shallow-module
    leak to eliminate
  - `refactoring` — every REFACTOR task; scanner helper extraction and any per-file semantic
    conversions stay behavior-preserving
  - `code-reviewer` — pre-merge gate per slice (PRD §8 Critical Review; semantics-not-resources
    is a review-enforced rule)
  - `jacoco-coverage` — Phase 7 coverage verification; no production regression
- [ ] **Deprecated Skills**: `framework-moxy`, `ui-leanback`, `ui-refactor` must NOT guide migrated
  code — readable for legacy comprehension only

## Impact Surface
- **Dependencies:** none known — purity scan is expected to pass on the current tree.
- **Consumers:** future ViewModels (rule protects them at CI time).
- **Test Suites at Risk:** none (additive; fixture scaffolding is deleted at GREEN).

## Risk & Rollback
- **Potential Risks:** scan regex could false-positive on comments mentioning resources — scanner matches import/reference patterns only (`R.string.`, `stringResource(`, `R.drawable.`) outside comment lines.
- **Rollback Strategy:** delete the new test file; per-feature contract conversions (if any discovered) revert independently.

---

## Phase 1: Discovery & Setup

### Tasks
- [ ] Task 1.1: Verify `memory/phase_manifest.yml` current; add SPEC-04 phase entries
- [ ] Task 1.2: Confirm ComposeTestRule/Robolectric test dependencies present for `serenity-app` UI tests
- [ ] Task 1.3: Confirm target test file does NOT exist: `PresenterSemanticsPurityTest.kt`
- [ ] Task 1.4: Confirm baseline suites pass before any change
- [ ] Task 1.5: Record baseline passing counts in `memory/phase_manifest.yml`

### Verification
```bash
studio_grep pattern "compose|robolectric" path serenity-app/build.gradle.kts
studio_list_files absolutePath serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract   # PurityTest absent expected
studio_gradle_build "serenity-app:testDebugUnitTest"
```
Expected: dependencies confirmed; file absent; baseline counts recorded.

### [WAIT FOR APPROVAL]

---

## Phase 2: Lint Detector TDD — Semantics Purity in `:lint-rules`

<!-- AMENDED: replaces the JUnit scanner (tracer + fixtures). -->

### Context
Two lint issues encode the rule: `ResourceInPresenterLayer` (ERROR) — `R.string.*`,
`stringResource(...)`, `R.drawable.*` in `*ViewModel.kt` / `*Contract*.kt` files under `ui/**` —
and `StringDisplayFieldHeuristic` (WARNING) — String-typed fields named `message`, `userMessage`,
`displayText` in contract/state types (advisory: may be a legitimate non-UI string such as a
debug tag; severity is intentionally low).

### Tasks
- [ ] Task 2.1: **RED** — Create `SemanticsPurityDetectorTest.kt` with planted-violation cases:
  a stub `*ViewModel.kt` containing `val labelRes: Int = R.string.app_name` reports
  `ResourceInPresenterLayer`; a contract file calling `stringResource(R.string.foo)` reports it;
  a contract with `val message: String` reports `StringDisplayFieldHeuristic` as a warning. Each
  has a clean case (`expectClean()`): a ViewModel emitting sealed types only, a contract with a
  String field named `debugTag` (not user-facing). Verify RED — detector does not exist. ✗ RED
- [ ] Task 2.2: **GREEN** — Implement `SemanticsPurityDetector.kt` (UAST: flag resource
  references in files matching the ViewModel/contract path patterns; flag String-typed property
  declarations with heuristic names at WARNING severity). Register both issues in the registry.
  Run `:lint-rules:test` — GREEN. ✓ GREEN
- [ ] Task 2.3: **GREEN (tracer relocated)** — Run `:serenity-app:lintDebug`, read the report:
  zero ERROR findings and an accepted WARNING baseline expected (current tree conforms). Any
  ERROR = a real violation: log the discovery and convert the violating file
  (behavior-preserving; Screen mapping updated in lockstep). ✓
- [ ] Task 2.4: **REFACTOR** — Extract a shared file-pattern matcher if duplicated with the
  SPEC-03 detector's path scoping.

### Verification
```bash
studio_gradle_build ":lint-rules:test"
studio_gradle_build ":serenity-app:lintDebug"
```
Expected: detector tests green; lint report clean of presenter-layer resource findings.

### [WAIT FOR APPROVAL]

---

## Phase 4: Screen Mapping — ComposeTestRule Verifies Semantics → Rendered Strings

### Context
Prove the boundary works end-to-end: a semantic state variant renders the correct localized
string, and the mapping code lives only in the Screen.

### Tasks
- [ ] Task 4.1: **RED** — Verify an existing ComposeTestRule screen test that renders a semantic
  state variant and asserts the displayed localized string (e.g. a screen test in
  `serenity-app/src/test` under Robolectric). If none exists for any screen, write exactly one
  such test for one screen. Verify it runs and reflects the mapping boundary. ✗/✓ (state of tree)
- [ ] Task 4.2: **GREEN** — If Task 4.1 was RED (no coverage existed): the test passes against the
  existing Screen mapping — **no production change**. ✓
- [ ] Task 4.3: **REFACTOR** — No structural changes needed.

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest --tests *Screen*Test"
```
Expected: screen test(s) green; mapping confined to Screen layer.

### [WAIT FOR APPROVAL]

---

## Phase 5: Documentation Update — Semantics Rule

### Tasks
- [ ] Task 5.1: **RED** — `studio_grep` the mvi package-info/README for `semantics-not-resources`,
  `ViewModels emit sealed semantic types`, `Screen is the only locale-aware component` — verify missing. ✗ RED
- [ ] Task 5.2: **GREEN** — Add the rule statements to the mvi package-info/README. ✓ GREEN
- [ ] Task 5.3: **REFACTOR** — No structural changes needed.

### Verification
```bash
studio_grep pattern "semantics-not-resources|ViewModels emit sealed semantic types|Screen is the only locale-aware component" path serenity-common/src/main/kotlin/us/nineworlds/serenity/common/mvi
```
Expected: all phrases present.

### [WAIT FOR APPROVAL]

---

## Phase 6: Wiring & Integration — Purity Test Gates the Default Suite

<!-- GREEN-ONLY: no new tests. -->

### Context
The purity guard must run in CI's default unit-test task.

### Tasks
- [ ] Task 6.1: **Baseline GREEN** — Full suite before change; record counts. ✓
- [ ] Task 6.2: **GREEN** — Confirm `PresenterSemanticsPurityTest` runs in default `testDebugUnitTest` (no tag exclusion). ✓
- [ ] Task 6.3: **VERIFY** — `studio_grep pattern "R.string|stringResource" path serenity-app/src/main/kotlin/us/nineworlds/serenity/ui` restricted to ViewModel/contract files — expected: zero presenter-layer hits (Screen files excluded from this check). ✓

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest"
studio_grep pattern "R\.string\.|stringResource\(" path serenity-app/src/main/kotlin/us/nineworlds/serenity/ui
```
Expected: suite green including purity test; grep hits (if any) confined to Screen files.

### [WAIT FOR APPROVAL]

---

## Phase 7: Final Verification & Coverage

### Tasks
- [ ] Task 7.1: Run full suite (`serenity-common`, `serenity-app`) — zero failures
- [ ] Task 7.2: Run `serenity-app:assembleDebug` — working binary
- [ ] Task 7.3: Generate JaCoCo report; confirm no production coverage regression
- [ ] Task 7.4: Run TDD spec verification → `✅ ALL CHECKS PASSED`
- [ ] Task 7.5: Update `memory/phase_manifest.yml` — all phases `COMPLETED`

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
- `lint-rules/src/main/java/us/nineworlds/serenity/lint/SemanticsPurityDetector.kt` — NEW (issues: `ResourceInPresenterLayer` ERROR, `StringDisplayFieldHeuristic` WARNING)
- `PreferenceMigrationIssueRegistry` — extended with both issues
- `lint-rules/src/test/java/us/nineworlds/serenity/lint/SemanticsPurityDetectorTest.kt` — NEW (planted violations as permanent cases)
- ComposeTestRule screen test verifying semantics→string mapping (existing or new)
- mvi package-info/README — semantics rule documented
- `prompts/plans/viewmodel-as-presenter/memory/phase_manifest.yml` — updated

---

## TDD Behavior Inventory (Execution Order)

| # | Behavior | Phase |
|---|----------|-------|
| 1 | ViewModel/contract files reference zero resource IDs — lint `ResourceInPresenterLayer` (fixture in detector test) | 2 |
| 2 | String-typed user-facing display fields flagged — lint `StringDisplayFieldHeuristic` (WARNING) | 2 |
| 3 | Lint run over the real tree is the tracer (zero ERRORs expected) | 2 |
| 4 | ComposeTestRule renders semantic state → localized string | 4 |
| 5 | Semantics rule documented | 5 |
| 6 | Lint task gates CI (explicit invocation) | 6 (GREEN-only) |

---

## Discovery & Learning Log
- [x] Discovery 0.1 (AMENDMENT — pre-execution, 2026-12-30): Purity guards migrated from a
  fixture-driven JUnit scanner to lint detectors; see SPEC-02 Discovery 0.1 for the shared
  rationale. Two-tier severity models the policy: resource references are mechanical violations
  (ERROR); String display fields are design-judgment signals (WARNING, advisory).
- [ ] Discovery 1.1: Expected tree state — zero resource references in presenter layer; any actual violation converts per-file with Screen mapping in lockstep.

## Cleanup & Manual Actions (Human Required)
- [ ] Confirm Screen-layer `stringResource` usage remains legitimate (it is the mapping layer by design)
- [ ] Confirm scanner comment-exclusion does not hide real violations in commented-out code worth resurrecting
