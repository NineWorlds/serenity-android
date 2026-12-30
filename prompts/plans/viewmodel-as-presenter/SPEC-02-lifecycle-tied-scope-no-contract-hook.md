# [SPEC] SPEC-02: Lifecycle-Tied Scope Without a Contract Hook

> 🛑 **STATUS: RETIRED (2026-12-30, after Phase 1).** Retired in a grill-me session at the
> start of Phase 2. None of the remaining phases protect anything that isn't already enforced.
> Phase 1 build wiring (`com.android.lint` plugin + `lintChecks(project(":lint-rules"))` on
> `serenity-common`) is **kept**: the module is linted regardless. See Discoveries 2.1–2.6.
> The phase bodies below are kept for history only. Do not execute them.

> ⚠️ TDD Spec — strict RED→GREEN→REFACTOR. Horizontal slicing is prohibited.
>
> 📋 Pre-Spec Behavior Planning Gate: approved 2026-12-29.
>
> ⚙️ Validation before every phase approval:
> `python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-02-lifecycle-tied-scope-no-contract-hook.md`
> Expected: `✅ ALL CHECKS PASSED`.
> Depends on SPEC-01 (all ViewModels implement `MviPresenter`).
>
> 🔧 **AMENDED before execution (2026-12-30):** Guard enforcement migrated from fixture-driven
> JUnit structure tests to custom lint detectors in `:lint-rules` (user decision after a
> Beck/Fowler/Martin panel review; recorded as Discovery 0.1 below). Basis: Android Lint runs
> on non-Android modules via the standalone `com.android.lint` Gradle plugin, and a
> tree-walking scanner test re-scans the whole tree on every test run, while lint fires in the
> editor at write time and scales incrementally. Fixture-driven RED survives relocation: each
> detector's planted violation is a permanent `LintDetectorTest` case in `:lint-rules` (the
> `LegacyPreferenceDetectorTest` pattern). Runtime behavior — the scope-cancellation tracer and
> effect semantics — remains JUnit: no static analyzer can verify it. SPEC-01 Phase 6 precedent
> applies: static/compile-time enforcement over decaying fixtures.

## Goal
- Every scope-consuming ViewModel runs work in a `CloseableCoroutineScope` that `androidx.lifecycle` 2.5+ closes automatically at the wiring point — cancellation owned by the lifecycle, never the contract.
- Observable capability: kernel purity is locked by lint issue `MviKernelPurity` (zero `android`/`androidx` imports in mvi kernel sources), contract shape by `MviContractShape`, the `viewModelScope` prohibition by `ViewModelScopeUsage`, effect semantics are re-verified by JUnit, and no ViewModel references `viewModelScope`.
- Existing suites that must stay green throughout: `serenity-common` mvi tests, all `*ContractTest` suites, `:lint-rules:test`.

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
  - `lint-rules/src/main/java/us/nineworlds/serenity/lint/MviKernelPurityDetector.kt` (NEW — issue `MviKernelPurity`, ERROR)
  - `lint-rules/src/main/java/us/nineworlds/serenity/lint/MviContractShapeDetector.kt` (NEW — issue `MviContractShape`, ERROR)
  - `lint-rules/src/main/java/us/nineworlds/serenity/lint/ViewModelScopeProhibitionDetector.kt` (NEW — issue `ViewModelScopeUsage`, ERROR)
  - `lint-rules/src/main/java/us/nineworlds/serenity/lint/PreferenceMigrationIssueRegistry.kt` (extend `issues` — class name unchanged; the `Lint-Registry-v2` jar manifest points at it)
  - `lint-rules/src/test/java/us/nineworlds/serenity/lint/MviKernelPurityDetectorTest.kt` (NEW)
  - `lint-rules/src/test/java/us/nineworlds/serenity/lint/MviContractShapeDetectorTest.kt` (NEW)
  - `lint-rules/src/test/java/us/nineworlds/serenity/lint/ViewModelScopeProhibitionDetectorTest.kt` (NEW)
  - `serenity-common/build.gradle.kts` (apply standalone `com.android.lint` plugin; add `lintChecks(project(":lint-rules"))`)
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract/ScopeDisciplineTest.kt` (NEW — runtime tracer only)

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
- [ ] Task 1.6: **Setup (AMENDED)** — Wire lint into the build: apply the standalone
  `com.android.lint` Gradle plugin to `serenity-common/build.gradle.kts` (AGP ships it for
  non-Android Kotlin modules) and add `lintChecks(project(":lint-rules"))` to its dependencies,
  mirroring `serenity-app/build.gradle.kts:122`. Verify `:serenity-common:lint` executes and
  `:lint-rules:test` still passes (existing 4 detector tests green).

### Verification
```bash
studio_grep pattern "lifecycle" path serenity-app/build.gradle.kts
studio_list_files absolutePath serenity-common/src/test/kotlin/us/nineworlds/serenity/common/mvi   # KernelPurityTest absent expected
studio_gradle_build "serenity-common:test serenity-app:testDebugUnitTest"
studio_gradle_build ":lint-rules:test"
studio_gradle_build ":serenity-common:lint"
```
Expected: lifecycle available; test files absent; baseline counts recorded; lint wired and green.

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

## Phase 3: Kernel Purity & Contract Shape — Lint Detectors in `:lint-rules`

<!-- AMENDED: was a fixture-driven JUnit scanner (KernelPurityTest.kt). The planted violation
     survives as a permanent LintDetectorTest case — fixture-driven RED is relocated, not
     discarded. -->

### Context
The kernel (package `us.nineworlds.serenity.common.mvi`) must import zero `android.*`/`androidx.*`
classes, and `MviPresenter` must declare exactly its three members (`state`, `effect`,
`processIntent`) — no lifecycle methods, ever. Both rules become lint detectors that fire on every
`lint` run and in the IDE while editing. `serenity-common` is linted via the standalone
`com.android.lint` plugin applied in Phase 1 Task 1.6.

### Tasks
- [ ] Task 3.1: **RED** — Create `MviKernelPurityDetectorTest.kt` (following the
  `LegacyPreferenceDetectorTest` conventions: `lint().files(...).issues(...).run().expect(...)`).
  Case 1: a Kotlin file in package `us.nineworlds.serenity.common.mvi` importing
  `androidx.lifecycle.Lifecycle` reports `MviKernelPurity`. Case 2 (clean): the same file
  importing only `kotlinx.coroutines.*` is `expectClean()`. Verify RED — detector does not
  exist. ✗ RED
- [ ] Task 3.2: **GREEN** — Implement `MviKernelPurityDetector.kt` (UAST: report on
  import/qualified-reference nodes resolving to `android.*`/`androidx.*` when the file's package
  is the mvi kernel package; severity ERROR). Register the issue in
  `PreferenceMigrationIssueRegistry.issues`. Run `:lint-rules:test` — GREEN. ✓ GREEN
- [ ] Task 3.3: **GREEN (tracer relocated)** — Run `:serenity-common:lint`. Zero
  `MviKernelPurity` findings expected on the current kernel (the RED/GREEN cycle for the tree
  state is the lint run itself). Any finding = kernel violation: fix the kernel, never the rule. ✓
- [ ] Task 3.4: **RED** — Add `MviContractShapeDetectorTest.kt`: a stub `MviPresenter`
  interface declaring a fourth member reports `MviContractShape`; the three-member contract is
  `expectClean()`. Verify RED. ✗ RED
- [ ] Task 3.5: **GREEN** — Implement `MviContractShapeDetector.kt` (UAST: resolve the
  `MviPresenter` interface declaration; count members; report on any addition). Register in the
  registry. Run `:lint-rules:test` — GREEN; then `:serenity-common:lint` — zero findings (the
  real contract has exactly three members). ✓ GREEN
- [ ] Task 3.6: **REFACTOR** — Extract a shared kernel-package/issue-definition helper if
  duplicated between the two detectors.

### Verification
```bash
studio_gradle_build ":lint-rules:test"
studio_gradle_build ":serenity-common:lint"
```
Expected: detector tests green (planted fixtures permanently passing inside the detector test);
lint on the real kernel reports zero issues.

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

## Phase 5: viewModelScope Prohibition — Lint Detector in `:lint-rules`

<!-- AMENDED: was a fixture-driven guard inside ScopeDisciplineTest.kt. ScopeDisciplineTest.kt
     (Phase 2) keeps only the runtime tracer. -->

### Context
A ViewModel reaching for `viewModelScope` directly silently drags itself into Robolectric
requirements. The prohibition becomes lint issue `ViewModelScopeUsage` (ERROR) so it fires in the
editor at write time and in every `lint` run.

### Tasks
- [ ] Task 5.1: **RED** — Create `ViewModelScopeProhibitionDetectorTest.kt`: a Kotlin class
  extending a stubbed `androidx.lifecycle.ViewModel` whose body references `viewModelScope`
  reports `ViewModelScopeUsage`; a class using an injected `CloseableCoroutineScope` is
  `expectClean()`. Verify RED. ✗ RED
- [ ] Task 5.2: **GREEN** — Implement `ViewModelScopeProhibitionDetector.kt` (UAST: flag
  references to the `viewModelScope` property inside classes whose supertype chain includes
  `androidx.lifecycle.ViewModel`; severity ERROR). Register in the registry. Run
  `:lint-rules:test` — GREEN. ✓ GREEN
- [ ] Task 5.3: **GREEN (tracer relocated)** — Run `:serenity-app:lintDebug`. Zero
  `ViewModelScopeUsage` findings expected on the current tree. Any finding = a ViewModel
  violation: convert it to the injected scope (behavior-preserving; `TestScope` stays a valid
  substitute via subtype compatibility). ✓
- [ ] Task 5.4: **REFACTOR** — No structural changes needed.

### Verification
```bash
studio_gradle_build ":lint-rules:test"
studio_gradle_build ":serenity-app:lintDebug"
```
Expected: detector tests green; lint reports zero `ViewModelScopeUsage`.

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
studio_gradle_build ":lint-rules:test"
studio_gradle_build ":serenity-common:lint :serenity-app:lintDebug"
python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-02-lifecycle-tied-scope-no-contract-hook.md
```

### [WAIT FOR APPROVAL]

---

## Final Deliverables
- `serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/**/*ViewModel.kt` — scopes typed `CloseableCoroutineScope`
- Wiring sites constructing `CloseableCoroutineScope(SupervisorJob())`
- `lint-rules/src/main/java/us/nineworlds/serenity/lint/MviKernelPurityDetector.kt` — NEW (issue `MviKernelPurity`, ERROR)
- `lint-rules/src/main/java/us/nineworlds/serenity/lint/MviContractShapeDetector.kt` — NEW (issue `MviContractShape`, ERROR)
- `lint-rules/src/main/java/us/nineworlds/serenity/lint/ViewModelScopeProhibitionDetector.kt` — NEW (issue `ViewModelScopeUsage`, ERROR)
- `PreferenceMigrationIssueRegistry` — extended with the three new issues (class name unchanged; jar manifest dependency)
- `lint-rules/src/test/java/us/nineworlds/serenity/lint/` — three new `*DetectorTest.kt` files (planted fixtures as permanent detector tests)
- `serenity-common/build.gradle.kts` — standalone `com.android.lint` plugin + `lintChecks(project(":lint-rules"))`
- `serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract/ScopeDisciplineTest.kt` — NEW (runtime tracer only)
- Effect-semantics tests in `serenity-common` (single-fire, no replay, conflation)
- `prompts/plans/viewmodel-as-presenter/memory/phase_manifest.yml` — updated

---

## TDD Behavior Inventory (Execution Order)

| # | Behavior | Phase |
|---|----------|-------|
| 1 | Work launched via injected scope cancelled when scope closes (tracer — JUnit, runtime) | 2 |
| 2 | Kernel imports zero android/androidx classes — lint `MviKernelPurity` (fixture in detector test) | 3 |
| 3 | `MviPresenter` declares exactly three members — lint `MviContractShape` | 3 |
| 4 | Effect single-fire, not replayed to late subscriber (JUnit, runtime) | 4 |
| 5 | State updates conflated to latest (JUnit, runtime, free) | 4 |
| 6 | Planted `viewModelScope` usage reports lint `ViewModelScopeUsage` | 5 |
| 7 | Wiring regression: scopes `CloseableCoroutineScope` at all sites | 6 (GREEN-only) |
| 8 | Scope discipline rule documented | 7 |

---

## Discovery & Learning Log
- [x] Discovery 0.1 (AMENDMENT — pre-execution, 2026-12-30): Guard enforcement migrated from
  fixture-driven JUnit structure tests to custom lint detectors in `:lint-rules`, after a
  Beck/Fowler/Martin panel review and user pushback. Two premises corrected: (a) Android Lint
  runs on non-Android modules via the standalone `com.android.lint` plugin — the earlier claim
  that lint cannot reach `serenity-common` was wrong; (b) a tree-walking scanner test re-scans
  the whole tree on every test run, while lint fires in-editor at write time and scales
  incrementally. Runtime behavior (scope-cancellation tracer, effect semantics) stays JUnit —
  no static analyzer can verify it. Fixture-driven RED survives as permanent `LintDetectorTest`
  cases (the `LegacyPreferenceDetectorTest` pattern). SPEC-01 Phase 6 precedent: static
  enforcement over decaying fixtures.
- [ ] Discovery 1.1: `TvClockViewModel`, `PasswordDialogViewModel`, `TvClockFrameLayout`-side VMs may not declare constructor scopes — confirm per-ViewModel during Phase 1 discovery.
- [ ] Discovery 1.2 (A4 — intentional tightening): Extraction 2 permits "`viewModelScope`, or a
  constructor-injected `CloseableCoroutineScope`"; this spec prohibits `viewModelScope` outright.
  Basis: extracted requirement R-003 ("No `viewModelScope` direct reach — injected scope only")
  and Extraction 3's warning that a ViewModel reaching for `viewModelScope` "silently drags
  itself into Robolectric requirements". The stricter rule is deliberate and reviewed.
- [x] Discovery 2.1 (RETIREMENT): androidx `CloseableCoroutineScope` is `internal`
  (`androidx.lifecycle.viewmodel.internal`, lifecycle 2.11.1). The spec assumed a public type.
- [x] Discovery 2.2 (RETIREMENT): No ViewModel extends `androidx.lifecycle.ViewModel`. All 7
  production wiring sites pass `scope = lifecycleScope`, which the Activity lifecycle already
  cancels. Swapping in a `CloseableCoroutineScope` that nothing closes would be a regression.
  Phase 2 (runtime tracer) and Phase 6 (wiring) are dropped: the tracer would only re-test
  kotlinx cancellation.
- [x] Discovery 2.3 (RETIREMENT): Phase 4 is dropped. Single-fire/no-replay is already covered by
  `StateDelegateImplTest` (`effect does not replay to a second subscriber` plus the buffer and
  delivery cases). Conflation is `MutableStateFlow` library behavior.
- [x] Discovery 2.4 (RETIREMENT): All three lint rules are dropped because something already
  enforces each one. `MviKernelPurity`: `serenity-common` is a plain JVM module with no
  `android.jar`, so `android.*` fails compilation. `MviContractShape`: a single 29-line
  interface. Code review catches changes, and a new abstract member forces every ViewModel to
  implement it. `ViewModelScopeUsage`: `viewModelScope` is an extension on
  `androidx.lifecycle.ViewModel`, which no ViewModel extends, so it is an unresolved reference.
- [x] Discovery 2.5: The Android Lint checks index
  (googlesamples.github.io/android-custom-lint-rules/checks) has no `viewModelScope` check.
  Related existing checks: `ViewModelConstructorInComposable`, `CoroutineCreationDuringComposition`.
  Policy going forward: add a custom lint rule only when neither an existing check, the
  compiler, nor an existing test covers the behavior in some form.
- [x] Discovery 2.6 (open, out of scope): `PlaybackViewModel` has no production construction site
  in `serenity-app/src/main`.
- [ ] Additional discoveries during execution will be recorded here with phase number and impact.

## Cleanup & Manual Actions (Human Required)
- [ ] Confirm lifecycle 2.5+ closure actually fires for composition-hosted ViewModels (manual device smoke)
- [ ] Confirm no test constructs a ViewModel with a scope it never closes (leak hygiene)
