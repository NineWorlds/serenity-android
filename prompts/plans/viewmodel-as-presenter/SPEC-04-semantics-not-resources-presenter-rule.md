# [SPEC] SPEC-04: Semantics-Not-Resources Presenter Rule

> ⚠️ TDD Spec — strict RED→GREEN→REFACTOR. Horizontal slicing is prohibited.
>
> 📋 Pre-Spec Behavior Planning Gate: approved 2026-12-29.
>
> ⚙️ Validation before every phase approval:
> `python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-04-semantics-not-resources-presenter-rule.md`
> Expected: `✅ ALL CHECKS PASSED`.
> Depends on SPEC-03 (testing matrix enforced — screen tests run under ComposeTestRule).

## Goal
- Every ViewModel emits sealed semantic state/effect types only — zero `stringResource`, `R.string`, or resource IDs in any ViewModel or contract file under `ui/**`.
- Observable capability: the Screen layer is provably the only component mapping semantics to `stringResource`, verified by ComposeTestRule asserting rendered strings.
- Existing suites that must stay green throughout: `serenity-app` `*ContractTest` suites and Compose screen tests.

## Context
- **Current State:** ViewModels already emit sealed state/intent/effect types (via `StateDelegateImpl` delegation); no resource references are known to exist in ViewModel/contract files — but nothing prevents one from appearing.
- **ADR:** `prompts/plans/adr/ADR-20261228-04-viewmodel-as-presenter-mvi-over-mvvm.md` (Extraction 4, P2)
- **Constraints:**
  - MockK without annotations; AssertK; Turbine; `runTest`
  - Screen tests use ComposeTestRule under Robolectric (framework-as-subject — real shadows, never hand-mocked)
  - ViewModels: **zero** `R.string` / `stringResource` / `R.drawable` references, enforced by structure test
- **Files:**
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract/PresenterSemanticsPurityTest.kt` (NEW)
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

## Phase 2: Tracer Bullet — ViewModels and Contracts Are Resource-Free

### Context
Prove the purity scanner works against the real tree, which is expected to conform already.

### Tasks
- [ ] Task 2.1: **RED** — Create `PresenterSemanticsPurityTest.kt` with exactly one test:
  `ViewModel and contract source files reference zero resource IDs or stringResource`
  Scan `serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/**` for `*ViewModel.kt` and
  `*Contract*.kt` files; assert zero matches of `R.string\.`, `stringResource\(`, `R.drawable\.`
  outside comments. If the tree violates, log the discovery and convert the violating file
  (behavior-preserving; Screen mapping updated in lockstep). Verify scanner outcome. ✓
- [ ] Task 2.2: **RED** — Add test: `no ViewModel exposes a String-typed user-facing display field`
  Scan contract/state types for fields named `message`, `userMessage`, `displayText` typed
  `String` carrying UI text. Verify **GREEN with no additional code** if absent (expected). ✓ (free)
- [ ] Task 2.3: **REFACTOR** — Extract `scanUiSources(predicate)` helper for reuse by both tests.

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest --tests us.nineworlds.serenity.ui.presentercontract.PresenterSemanticsPurityTest"
```
Expected: 2 tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 3: Guard Fixture — A Resource Reference in the Presenter Layer Must Fail

### Context
Fixture-driven RED proves detection power; deletion restores GREEN.

### Tasks
- [ ] Task 3.1: **RED** — Plant fixture: temporary `fixture/LeakyViewModel.kt` containing
  `val labelRes: Int = R.string.app_name`. Run purity test — must **fail**. ✗ RED
- [ ] Task 3.2: **GREEN** — Delete the fixture. Purity test passes again. ✓ GREEN
- [ ] Task 3.3: **RED** — Plant second fixture: contract file using `stringResource(R.string.foo)`.
  Verify the guard fails. Delete fixture — **GREEN with no additional code**. ✓
- [ ] Task 3.4: **REFACTOR** — Consolidate fixture plant/remove into one helper if repeated.

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest --tests us.nineworlds.serenity.ui.presentercontract.PresenterSemanticsPurityTest"
```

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
python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-04-semantics-not-resources-presenter-rule.md
```

### [WAIT FOR APPROVAL]

---

## Final Deliverables
- `serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract/PresenterSemanticsPurityTest.kt` — NEW (tracer + 2 guards + String-field scan)
- ComposeTestRule screen test verifying semantics→string mapping (existing or new)
- mvi package-info/README — semantics rule documented
- `prompts/plans/viewmodel-as-presenter/memory/phase_manifest.yml` — updated

---

## TDD Behavior Inventory (Execution Order)

| # | Behavior | Phase |
|---|----------|-------|
| 1 | ViewModel/contract files reference zero resource IDs (tracer) | 2 |
| 2 | No String-typed user-facing display fields in contracts | 2 (free) |
| 3 | Guard fires: planted `R.string` reference fails the purity test | 3 |
| 4 | Guard fires: planted `stringResource` usage fails the purity test | 3 |
| 5 | ComposeTestRule renders semantic state → localized string | 4 |
| 6 | Semantics rule documented | 5 |
| 7 | Purity test gates the default CI suite | 6 (GREEN-only) |

---

## Discovery & Learning Log
- [ ] Discovery 1.1: Expected tree state — zero resource references in presenter layer; any actual violation converts per-file with Screen mapping in lockstep.
- [ ] Additional discoveries during execution will be recorded here with phase number and impact.

## Cleanup & Manual Actions (Human Required)
- [ ] Confirm Screen-layer `stringResource` usage remains legitimate (it is the mapping layer by design)
- [ ] Confirm scanner comment-exclusion does not hide real violations in commented-out code worth resurrecting
