# [SPEC] SPEC-02: Lifecycle-Tied Scope Without a Contract Hook

> ⚠️ TDD Spec — strict RED→GREEN→REFACTOR. Horizontal slicing is prohibited.
>
> 📋 Pre-Spec Behavior Planning Gate: approved 2026-12-29.
>
> ⚙️ Validation before every phase approval:
> `python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-02-lifecycle-tied-scope-no-contract-hook.md`
> Expected: `✅ ALL CHECKS PASSED`.
> Depends on SPEC-01 (all ViewModels implement `MviPresenter`).

## Goal
- Every scope-consuming ViewModel runs work in a `CloseableCoroutineScope` that `androidx.lifecycle` 2.5+ closes automatically at the wiring point — cancellation owned by the lifecycle, never the contract.
- Observable capability: kernel purity is locked by an executable test (zero `androidx` imports in mvi sources), effect semantics are re-verified, and `viewModelScope` never appears in any ViewModel.
- Existing suites that must stay green throughout: `serenity-common` mvi tests, all `*ContractTest` suites.

## Context
- **Current State:** ViewModels take plain `CoroutineScope` constructor params; kernel (`MviPresenter`, `StateDelegate`, `StateDelegateImpl`) is already pure Kotlin with green pure-JVM tests; no ViewModel references `viewModelScope`.
- **ADR:** `prompts/plans/adr/ADR-20261228-04-viewmodel-as-presenter-mvi-over-mvvm.md` (Extraction 2, P1)
- **Constraints:**
  - MockK without annotations; AssertK; Turbine; `runTest`
  - Kernel contract stays exactly three members (`state`, `effect`, `processIntent`) — no lifecycle methods, ever
  - Tests keep injecting `TestScope` via constructor injection
- **Files:**
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/**/*ViewModel.kt` (scope-declaring ones, to be modified)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/activity/*.kt` (wiring sites, to be modified)
  - `serenity-common/src/test/kotlin/us/nineworlds/serenity/common/mvi/KernelPurityTest.kt` (NEW)
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract/ScopeDisciplineTest.kt` (NEW)

## Standards Compliance
- [ ] **Architecture**: MVI kernel pure; lifecycle tie lives only in the wiring layer
- [ ] **Testing**: MockK (no annotations), AssertK, Turbine, `runTest`
- [ ] **TDD Skill**: Activated before execution; Hard Rules enforced throughout
- [ ] **Vertical TDD**: Each behavior driven RED→GREEN before the next test is written
- [ ] **No Relaxed Mocks**: No mocks — real ViewModels + `TestScope` injection
- [ ] **Memory**: `memory/phase_manifest.yml` updated; discovery log maintained
- [ ] **Required Skills** (announce each with "Activating Skill: <name>" before use):
  - `tdd` — entire execution; every phase follows RED→GREEN→REFACTOR with Hard Rules enforced
  - `testing-mockk` — Phases 2, 4–5; `TestScope` injection, Turbine on `state`/`effect`,
    MockK without annotations, NEVER `relaxed = true`
  - `architecture-core` — Phases 2 & 6; async/coroutine boundary decisions (injected scope is the
    only launch context; `androidx.lifecycle` owns cancellation at the wiring layer)
  - `framework-toothpick` — Phase 6 scope construction at Activity/composition wiring points and
    any DI touchpoints (binds repositories/trackers only, never presenter interfaces)
  - `codebase-design` — Phases 2 & 6; the contract stays three pure members — any pressure to add
    lifecycle machinery is a design failure to surface, not absorb
  - `refactoring` — every REFACTOR task; scope-type conversions stay surgical
  - `code-reviewer` — pre-merge gate per slice (PRD §8 Critical Review; scope-injection discipline
    is a review-enforced rule)
  - `jacoco-coverage` — Phase 8 coverage verification; no regression in ViewModels or
    `StateDelegateImpl`
- [ ] **Deprecated Skills**: `framework-moxy`, `ui-leanback`, `ui-refactor` must NOT guide migrated
  code — readable for legacy comprehension only

> **Intentional tightening (A4):** Extraction 2 permits "`viewModelScope`, or a
> constructor-injected `CloseableCoroutineScope`". This spec prohibits `viewModelScope` outright,
> per extracted requirement R-003 and Extraction 3's warning that reaching for `viewModelScope`
> "silently drags itself into Robolectric requirements". Recorded deliberately in the Discovery
> log at Phase 1.

## Impact Surface
- **Dependencies:** `CloseableCoroutineScope` is a subtype of `CoroutineScope` — constructor injection sites stay source-compatible.
- **Consumers:** Activity/composition wiring points construct the scope; lifecycle closes it.
- **Test Suites at Risk:** ViewModel constructor calls in tests (params unchanged — `TestScope` still fits).

## Risk & Rollback
- **Potential Risks:** wiring a scope at the wrong lifecycle level could leak or cancel early; effect semantics could regress if `StateDelegateImpl` is touched (it must not be).
- **Rollback Strategy:** `git revert` the scope-type commits; kernel is never modified in this spec.

---

## Phase 1: Discovery & Setup

### Tasks
- [ ] Task 1.1: Verify `memory/phase_manifest.yml` is current from SPEC-01; add SPEC-02 phase entries
- [ ] Task 1.2: Verify `androidx.lifecycle` (2.5+) is available to `serenity-app` for `CloseableCoroutineScope`
- [ ] Task 1.3: Confirm target test files do NOT exist: `serenity-common/.../mvi/KernelPurityTest.kt`, `serenity-app/.../presentercontract/ScopeDisciplineTest.kt`
- [ ] Task 1.4: Confirm baseline suite passes (`serenity-common:test`, `serenity-app:testDebugUnitTest`) before any change
- [ ] Task 1.5: Record baseline passing counts per suite in `memory/phase_manifest.yml` (required before Phase 2)

### Verification
```bash
studio_grep pattern "lifecycle" path serenity-app/build.gradle.kts
studio_list_files absolutePath serenity-common/src/test/kotlin/us/nineworlds/serenity/common/mvi   # KernelPurityTest absent expected
studio_gradle_build "serenity-common:test serenity-app:testDebugUnitTest"
```
Expected: lifecycle available; test files absent; baseline counts recorded.

### [WAIT FOR APPROVAL]

---

## Phase 2: Tracer Bullet — Injected Scope Is the Only Launch Context

### Context
Prove on one ViewModel that work launched through the injected scope dies with the scope — the exact mechanism `androidx.lifecycle` owns. One test beyond the tracer.

### Tasks
- [ ] Task 2.1: **RED** — Create `ScopeDisciplineTest.kt` with exactly one test:
  `work launched via injected scope is cancelled when the scope closes`
  Construct a real ViewModel with a `TestScope`; drive an intent that launches async work;
  cancel the scope; assert the work does not advance state further (Turbine on `state`).
  Verify **RED** — no ViewModel currently guarantees scope-cancellation semantics in test terms. ✗
- [ ] Task 2.2: **GREEN** — Use `CloseableCoroutineScope` semantics in the test's scope construction
  (create → run → `close()` → assert quiescence). Minimal test-side change only; if a ViewModel
  needs its scope typed as `CloseableCoroutineScope`, change only that ViewModel. ✓ GREEN
- [ ] Task 2.3: **REFACTOR** — Extract a test helper `scopeThatIsClosedDuring(...)` if the close-and-assert pattern repeats.

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest --tests us.nineworlds.serenity.ui.presentercontract.ScopeDisciplineTest"
```
Expected: 1 test passes.

### [WAIT FOR APPROVAL]

---

## Phase 3: Kernel Purity Guard — Zero Framework Imports in `serenity-common` mvi

### Context
The "no lifecycle machinery in the kernel" rule becomes a failing test. Fixture-driven: a planted
violation must fail the guard, removal restores it.

### Tasks
- [ ] Task 3.1: **RED** — Create `KernelPurityTest.kt` in `serenity-common` test sources with:
  `mvi kernel sources import zero android or androidx classes`.
  Plant a fixture: temporary file in the kernel package importing `androidx.lifecycle.Lifecycle`.
  Verify the purity test **fails**. ✗ RED
- [ ] Task 3.2: **GREEN** — Delete the fixture. Verify the purity test passes. ✓ GREEN
- [ ] Task 3.3: **RED** — Add test: `MviPresenter declares exactly three members (state, effect, processIntent)`.
  Verify **GREEN with no additional code** — the kernel already conforms. ✓ (free)
- [ ] Task 3.4: **REFACTOR** — Extract shared source-scanning helper if duplicated with SPEC-01 guards.

### Verification
```bash
studio_gradle_build "serenity-common:test --tests us.nineworlds.serenity.common.mvi.KernelPurityTest"
```

### [WAIT FOR APPROVAL]

---

## Phase 4: Effect Semantics Re-Verification — Single-Fire, No Replay

### Context
Extraction 2 names effect buffering as the lifecycle-adjacent risk. `StateDelegateImpl` already
implements the semantics; this phase locks them with explicit tests (no production change).

### Tasks
- [ ] Task 4.1: **RED** — Add test to `StateDelegateImplTest` (or a new pure-JVM test):
  `effect is single-fire and not replayed to a late subscriber` (Turbine:
  first subscriber receives the effect; a subscriber that arrives after consumption receives
  nothing). Verify **RED or GREEN with no additional code** — if already satisfied by existing
  coverage, mark RED_FREE and record it. ✓
- [ ] Task 4.2: **GREEN** — Only if Task 4.1 was RED: extend `StateDelegateImpl` minimally.
  Expected outcome: no production change (existing `Channel(BUFFERED)` + `receiveAsFlow` suffices). ✓
- [ ] Task 4.3: **RED** — Add test: `state updates are conflated — rapid updates collapse to latest`
  (`updateState` in tight sequence; single Turbine `awaitItem()` observes the final value).
  Verify **GREEN with no additional code**. ✓ (free)
- [ ] Task 4.4: **REFACTOR** — No structural changes needed.

### Verification
```bash
studio_gradle_build "serenity-common:test --tests us.nineworlds.serenity.common.mvi.StateDelegateImplTest"
```

### [WAIT FOR APPROVAL]

---

## Phase 5: viewModelScope Prohibition Guard

### Context
A ViewModel reaching for `viewModelScope` directly silently drags itself into Robolectric
requirements. The prohibition becomes an executable guard.

### Tasks
- [ ] Task 5.1: **RED** — Add to `ScopeDisciplineTest.kt`:
  `no ViewModel references viewModelScope directly`.
  Plant a fixture ViewModel using `viewModelScope`. Verify the guard **fails**. ✗ RED
- [ ] Task 5.2: **GREEN** — Delete the fixture. Verify the guard passes. ✓ GREEN
- [ ] Task 5.3: **REFACTOR** — No structural changes needed.

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest --tests us.nineworlds.serenity.ui.presentercontract.ScopeDisciplineTest"
```

### [WAIT FOR APPROVAL]

---

## Phase 6: Wiring & Integration — CloseableCoroutineScope at Every Construction Site

<!-- GREEN-ONLY: no new tests. Regression harness = existing suites. -->

### Context
Convert production scopes to `CloseableCoroutineScope` at wiring points. `TestScope` in tests is
unaffected (subtype compatibility).

### Tasks
- [ ] Task 6.1: **Baseline GREEN** — Full suite before any change; record counts. ✓
- [ ] Task 6.2: **GREEN** — Type each scope-declaring ViewModel's constructor param as
  `CloseableCoroutineScope`. Run full suite — GREEN. ✓
- [ ] Task 6.3: **GREEN** — At each Activity/composition wiring site, construct
  `CloseableCoroutineScope(SupervisorJob())` where the ViewModel is created. Run suite — GREEN. ✓
- [ ] Task 6.4: **VERIFY** — `studio_grep pattern "private val scope: CoroutineScope" path serenity-app/src/main`
  — expected: zero matches (all migrated to `CloseableCoroutineScope`). ✓
- [ ] Task 6.5: **GREEN** — Assemble debug binary; run all `*ContractTest` suites — GREEN. ✓

### Verification
```bash
studio_gradle_build "serenity-app:assembleDebug"
studio_gradle_build "serenity-common:test serenity-app:testDebugUnitTest"
studio_grep pattern "private val scope: CoroutineScope" path serenity-app/src/main
```
Expected: builds pass; suites green; grep empty.

### [WAIT FOR APPROVAL]

---

## Phase 7: Documentation Update — Scope Discipline Rule

### Tasks
- [ ] Task 7.1: **RED** — `studio_grep` the mvi package-info/README for `CloseableCoroutineScope`,
  `cancellation owned by androidx.lifecycle`, `no lifecycle methods on the contract` — verify missing. ✗ RED
- [ ] Task 7.2: **GREEN** — Add the rule statements to the mvi package-info/README. ✓ GREEN
- [ ] Task 7.3: **REFACTOR** — No structural changes needed.

### Verification
```bash
studio_grep pattern "CloseableCoroutineScope|cancellation owned by androidx.lifecycle|no lifecycle methods on the contract" path serenity-common/src/main/kotlin/us/nineworlds/serenity/common/mvi
```
Expected: all phrases present.

### [WAIT FOR APPROVAL]

---

## Phase 8: Final Verification & Coverage

### Tasks
- [ ] Task 8.1: Run full suite (`serenity-common`, `serenity-app`) — zero failures
- [ ] Task 8.2: Run `serenity-app:assembleDebug` — working binary
- [ ] Task 8.3: Generate JaCoCo report; confirm no coverage regression in ViewModels or `StateDelegateImpl`
- [ ] Task 8.4: Run TDD spec verification for this spec → `✅ ALL CHECKS PASSED`
- [ ] Task 8.5: Update `memory/phase_manifest.yml` — all phases `COMPLETED`

### Verification
```bash
studio_gradle_build "serenity-common:test serenity-app:testDebugUnitTest"
studio_gradle_build "serenity-app:assembleDebug"
python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-02-lifecycle-tied-scope-no-contract-hook.md
```

### [WAIT FOR APPROVAL]

---

## Final Deliverables
- `serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/**/*ViewModel.kt` — scopes typed `CloseableCoroutineScope`
- Wiring sites constructing `CloseableCoroutineScope(SupervisorJob())`
- `serenity-common/src/test/kotlin/us/nineworlds/serenity/common/mvi/KernelPurityTest.kt` — NEW (2 guards + 1 free)
- `serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract/ScopeDisciplineTest.kt` — NEW (tracer + prohibition guard)
- Effect-semantics tests in `serenity-common` (single-fire, no replay, conflation)
- `prompts/plans/viewmodel-as-presenter/memory/phase_manifest.yml` — updated

---

## TDD Behavior Inventory (Execution Order)

| # | Behavior | Phase |
|---|----------|-------|
| 1 | Work launched via injected scope cancelled when scope closes (tracer) | 2 |
| 2 | Kernel imports zero android/androidx classes (guard w/ fixture) | 3 |
| 3 | `MviPresenter` declares exactly three members | 3 (free) |
| 4 | Effect single-fire, not replayed to late subscriber | 4 |
| 5 | State updates conflated to latest | 4 (free) |
| 6 | Guard: planted `viewModelScope` usage fails the prohibition test | 5 |
| 7 | Wiring regression: scopes `CloseableCoroutineScope` at all sites | 6 (GREEN-only) |
| 8 | Scope discipline rule documented | 7 |

---

## Discovery & Learning Log
- [ ] Discovery 1.1: `TvClockViewModel`, `PasswordDialogViewModel`, `TvClockFrameLayout`-side VMs may not declare constructor scopes — confirm per-ViewModel during Phase 1 discovery.
- [ ] Discovery 1.2 (A4 — intentional tightening): Extraction 2 permits "`viewModelScope`, or a
  constructor-injected `CloseableCoroutineScope`"; this spec prohibits `viewModelScope` outright.
  Basis: extracted requirement R-003 ("No `viewModelScope` direct reach — injected scope only")
  and Extraction 3's warning that a ViewModel reaching for `viewModelScope` "silently drags
  itself into Robolectric requirements". The stricter rule is deliberate and reviewed.
- [ ] Additional discoveries during execution will be recorded here with phase number and impact.

## Cleanup & Manual Actions (Human Required)
- [ ] Confirm lifecycle 2.5+ closure actually fires for composition-hosted ViewModels (manual device smoke)
- [ ] Confirm no test constructs a ViewModel with a scope it never closes (leak hygiene)
