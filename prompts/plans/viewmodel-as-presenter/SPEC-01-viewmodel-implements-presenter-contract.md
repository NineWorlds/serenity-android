# [SPEC] SPEC-01: ViewModel Implements `<Feature>Contract.Presenter` Directly

> ⚠️ TDD Spec — strict RED→GREEN→REFACTOR. Horizontal slicing (all tests then all code) is prohibited.
>
> 📋 Pre-Spec Behavior Planning Gate: approved 2026-12-29 (interfaces, behavior order, and mock
> boundaries presented and approved before this file was written).
>
> ⚙️ Validation before every phase approval:
> `python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-01-viewmodel-implements-presenter-contract.md`
> Expected: `✅ ALL CHECKS PASSED`.

## Goal
- Every migrated ViewModel in `serenity-app` implements its feature presenter contract (`MviPresenter`) directly — one class per feature owns state, intents, and effects.
- Observable capability: `viewModel : MviPresenter<Intent, State, Effect>` compiles for all 13 ViewModels; zero `PresenterImpl` forwarding classes; zero presenter interfaces bound in Toothpick.
- Existing suites that must stay green throughout: all `*ContractTest` classes in `serenity-app/src/test` and the `serenity-common` mvi kernel tests.

## Context
- **Current State:** 13 ViewModels in `serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/**` already delegate to `StateDelegateImpl` but none implement `MviPresenter`; the kernel (`serenity-common/.../mvi/`) is pure Kotlin with green tests.
- **ADR:** `prompts/plans/adr/ADR-20261228-04-viewmodel-as-presenter-mvi-over-mvvm.md` (Extraction 1, P1)
- **Constraints:**
  - MockK without annotations — `mockk<T>()` only; NO `@MockK`; NEVER `relaxed = true`
  - AssertK for all assertions; Turbine for `StateFlow`/`Flow`; `runTest` for coroutine tests
  - Strict vertical TDD; no mocking of internal collaborators — these specs mock nothing (real ViewModels, no I/O)
  - Kernel in `:serenity-common` must remain untouched
- **Files:**
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/**/*ViewModel.kt` (13, to be modified — signature only)
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract/ViewModelPresenterConformanceTest.kt` (NEW)
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract/PresenterStructureTest.kt` (NEW)

## Standards Compliance
- [ ] **Architecture**: MVI kernel (`MviPresenter`/`StateDelegate`) in `:serenity-common`; Toothpick binds collaborators only — never presenter interfaces
- [ ] **Testing**: MockK (no annotations), AssertK, Turbine, `runTest`
- [ ] **TDD Skill**: Activated before execution; Hard Rules enforced throughout
- [ ] **Vertical TDD**: Each behavior driven RED→GREEN before the next test is written
- [ ] **No Relaxed Mocks**: No mocks at all in this spec — real ViewModels under test
- [ ] **Memory**: `memory/phase_manifest.yml` updated; discovery log maintained
- [ ] **Skill Gates (ADR Mandatory Skills)**: `code-reviewer` approval required per slice before
  merge (PRD §8 Critical Review gate — scope-injection discipline and semantics-not-resources are
  review-enforced rules); `codebase-design` for every interface-minimality decision;
  `framework-toothpick` for any DI changes (binds repositories/trackers only, never presenter
  interfaces). Deprecated skills (`framework-moxy`, `ui-leanback`, `ui-refactor`) must NOT guide
  migrated code — readable for legacy comprehension only

## Impact Surface
- **Dependencies:** ViewModels already compose `StateDelegateImpl` via interface delegation — adding `MviPresenter` is satisfied by the same delegation.
- **Consumers:** Compose screens and Activity shells collect `state`/`effect` and call `processIntent` — unchanged (same members).
- **Test Suites at Risk:** all `serenity-app` `*ContractTest` suites (compile after signature change; should be unaffected).

## Risk & Rollback
- **Potential Risks:** signature changes touch 13 files; if any ViewModel lacks a delegated member the compiler surfaces it immediately.
- **Rollback Strategy:** `git revert` of the signature commits; all new test files are additive.

---

## Phase 1: Discovery & Setup

### Tasks
- [ ] Task 1.1: Initialize `prompts/plans/viewmodel-as-presenter/memory/phase_manifest.yml` from `prompts/templates/phase_manifest.yml`
- [ ] Task 1.2: Verify test dependencies present in `serenity-app/build.gradle.kts`: `mockk`, `assertk`, `turbine`, `kotlinx-coroutines-test`
- [ ] Task 1.3: Confirm test package directory exists: `serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract/`
- [ ] Task 1.4: Confirm target test files do NOT exist (clean slate): `ViewModelPresenterConformanceTest.kt`, `PresenterStructureTest.kt`
- [ ] Task 1.5: Run baseline test suite (`serenity-common:test`, `serenity-app:testDebugUnitTest`); record passing counts in `memory/phase_manifest.yml`

### Verification
```bash
studio_grep pattern "mockk|assertk|turbine|coroutines-test" path serenity-app/build.gradle.kts
studio_list_files absolutePath serenity-app/src/test/kotlin/us/nineworlds/serenity/ui   # presentercontract/ absent expected
studio_gradle_build "serenity-common:test serenity-app:testDebugUnitTest"               # record baseline counts
```
Expected: dependencies confirmed; test files absent; baseline counts recorded.

### [WAIT FOR APPROVAL]

---

## Phase 2: Tracer Bullet — TvClockViewModel Satisfies the Presenter Contract

### Context
Prove the flattening concept on the smallest ViewModel (`TvClockViewModel`). One failing compile → minimal signature change → GREEN. One test in this phase beyond the tracer.

### Tasks
- [ ] Task 2.1: **RED** — Create `ViewModelPresenterConformanceTest.kt` with exactly one test:
  `TvClockViewModel instance is assignable to MviPresenter<TvClockIntent, TvClockState, TvClockEffect>`
  Construct the real `TvClockViewModel` (injected `TestScope`), assign to a
  `MviPresenter<TvClockIntent, TvClockState, TvClockEffect>` val. Assert assignment compiles and
  `presenter.state.value` is `TvClockState.Hidden`.
  Confirm the test **fails to compile** — the class does not implement the contract yet. ✗ RED
- [ ] Task 2.2: **GREEN** — Add `MviPresenter<TvClockIntent, TvClockState, TvClockEffect>` to
  `TvClockViewModel`'s supertype list (delegation to `StateDelegate` already supplies all three
  members). No other code. ✓ GREEN
- [ ] Task 2.3: **RED** — Add tests: `effect stream is a Flow exposed through the presenter reference`
  and `processIntent drives state through the presenter reference` (Turbine:
  `presenter.state.test { ... }` after `presenter.processIntent(TvClockIntent.Tick(nowMillis))`).
  Verify **GREEN with no additional code**. ✓ (free)
- [ ] Task 2.4: **REFACTOR** — Confirm package, file, and test names match the spec. No duplication. No speculative code.

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest --tests us.nineworlds.serenity.ui.presentercontract.ViewModelPresenterConformanceTest"
```
Expected: 3 tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 3: Cluster A Contracts — Browse, Search, ServerSelection, Authentication

### Context
Screen-flow ViewModels that own async load logic via constructor-injected scope. The contract adoption is compile-driven; conformance assertions are free once the signature lands.

### Tasks
- [ ] Task 3.1: **RED** — Add test: `Cluster A ViewModels are assignable to their MviPresenter contracts`
  For each of `BrowseViewModel`, `SearchViewModel`, `ServerSelectionViewModel`,
  `AuthenticationViewModel`: assign an instance (real collaborators mocked at their I/O boundaries
  with `mockk<T>()`, explicit stubs) to its `MviPresenter<...>` typed val.
  Verify compile failure — none implement the contract yet. ✗ RED
- [ ] Task 3.2: **GREEN** — Add the matching `MviPresenter<Intent, State, Effect>` supertype to each
  of the four ViewModels. Signature-only change. ✓ GREEN
- [ ] Task 3.3: **RED** — Add tests: `contract-typed reference exposes initial state` for one Cluster A
  ViewModel (Turbine on `presenter.state`). Verify **GREEN with no additional code**. ✓ (free)
- [ ] Task 3.4: **REFACTOR** — Extract a shared `assertImplementsContract(presenter)` helper in the
  test file if the per-type assignment boilerplate duplicates 3+ times; otherwise inline.

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest --tests us.nineworlds.serenity.ui.presentercontract.ViewModelPresenterConformanceTest"
```

### [WAIT FOR APPROVAL]

---

## Phase 4: Cluster B Contracts — Playback, VideoDetails, Overscan, PasswordDialog

### Context
Media/detail flow ViewModels with the same shape as Cluster A; concerns kept separate to bound rollback.

### Tasks
- [ ] Task 4.1: **RED** — Add test: `Cluster B ViewModels are assignable to their MviPresenter contracts`
  (`PlaybackViewModel`, `VideoDetailsViewModel`, `OverscanViewModel`, `PasswordDialogViewModel`).
  Verify compile failure. ✗ RED
- [ ] Task 4.2: **GREEN** — Add the matching `MviPresenter<...>` supertype to each of the four. ✓ GREEN
- [ ] Task 4.3: **RED** — Add tests: `contract-typed reference drives an intent to a state transition`
  for `PlaybackViewModel` (`processIntent(PlaybackIntent.ToggleHud(visible = true))` → HUD state).
  Verify **GREEN with no additional code**. ✓ (free)
- [ ] Task 4.4: **REFACTOR** — No structural changes needed beyond the Phase 3 helper.

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest --tests us.nineworlds.serenity.ui.presentercontract.ViewModelPresenterConformanceTest"
```

### [WAIT FOR APPROVAL]

---

## Phase 5: Cluster C Contracts — TvSettings, TvManualServerSettings, StatusOverlay, PosterIndicator

### Context
Settings and overlay ViewModels complete the flattening; after this phase all 13 ViewModels implement the kernel contract.

### Tasks
- [ ] Task 5.1: **RED** — Add test: `Cluster C ViewModels are assignable to their MviPresenter contracts`
  (`TvSettingsViewModel`, `TvManualServerSettingsViewModel`, `StatusOverlayViewModel`,
  `PosterIndicatorViewModel`). Verify compile failure. ✗ RED
- [ ] Task 5.2: **GREEN** — Add the matching `MviPresenter<...>` supertype to each of the four. ✓ GREEN
- [ ] Task 5.3: **RED** — Add tests: `all 13 ViewModels expose the three-member contract` (final
  conformance sweep: `state`, `effect`, `processIntent` reachable through `MviPresenter`-typed refs).
  Verify **GREEN with no additional code**. ✓ (free)
- [ ] Task 5.4: **REFACTOR** — Consolidate any per-cluster duplication into the Phase 3 helper.

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest --tests us.nineworlds.serenity.ui.presentercontract.ViewModelPresenterConformanceTest"
```

### [WAIT FOR APPROVAL]

---

## Phase 6: Structural Guards — No Forwarding Layer, No DI Presenter Bindings

### Context
Flattening is only real if the forwarding layer is absent. Guard tests prove absence and are
fixture-driven: a planted violation must fail the guard (RED), removal restores it (GREEN).

### Tasks
- [ ] Task 6.1: **RED** — Create `PresenterStructureTest.kt` with:
  `zero PresenterImpl classes exist in serenity-app main sources` and
  `no Toothpick module binds a presenter interface`.
  Plant a fixture: a temporary `PlaybackPresenterImpl` class in the main source tree.
  Verify the structure test **fails**. ✗ RED
- [ ] Task 6.2: **GREEN** — Delete the fixture class. Verify both structure tests pass. ✓ GREEN
- [ ] Task 6.3: **RED** — Add fixture variant: a Toothpick test module binding a fake presenter
  interface. Verify `no DI presenter bindings` fails. Verify **GREEN with no additional code**
  after deleting the fixture module. ✓
- [ ] Task 6.4: **REFACTOR** — Extract shared source-scanning helper between the two guard tests if duplicated.

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest --tests us.nineworlds.serenity.ui.presentercontract.PresenterStructureTest"
```

### [WAIT FOR APPROVAL]

---

## Phase 7: Wiring & Integration — Confirm the Flattened Surface Against Consumers

<!-- GREEN-ONLY: no new tests. The regression harness is the existing *ContractTest suites. -->

### Context
With all 13 ViewModels flattened and guards green, confirm screens/activities compile against the
presenter-typed ViewModels and the full suite stays green.

### Tasks
- [ ] Task 7.1: **Baseline GREEN** — Run the full `serenity-app` + `serenity-common` suites before touching anything. Record counts in `memory/phase_manifest.yml`. ✓
- [ ] Task 7.2: **GREEN** — Compile all Compose screen/Activity consumers (`MainActivity`, `VideoDetailsComposeActivity`, `AuthenticationComposeActivity`, `ServerSelectionComposeActivity`, `SearchComposeActivity`, `TvSettingsComposeActivity`) against the flattened ViewModels. ✓
- [ ] Task 7.3: **GREEN** — Run every existing `*ContractTest` suite — all green. ✓
- [ ] Task 7.4: **VERIFY** — Confirm zero `PresenterImpl` references remain anywhere:
  `studio_grep pattern "PresenterImpl" path serenity-app/src/main` — expected: empty. ✓

### Verification
```bash
studio_gradle_build "serenity-app:assembleDebug"
studio_gradle_build "serenity-common:test serenity-app:testDebugUnitTest"
```
Expected: builds pass; all suites green; grep empty.

### [WAIT FOR APPROVAL]

---

## Phase 8: Documentation Update — One-Class-Per-Feature Rule

### Context
Record the flattened architecture rule where future slices will look for it.

### Tasks
- [ ] Task 8.1: **RED** — Run the documentation completeness check: `studio_grep` the mvi package-info/README for the required phrases (`one class per feature`, `no PresenterImpl`, `DI binds collaborators only`). Verify missing → check fails. ✗ RED
- [ ] Task 8.2: **GREEN** — Add the missing rule statements to `serenity-common/src/main/kotlin/us/nineworlds/serenity/common/mvi/package-info.kt` (or the mvi README). ✓ GREEN
- [ ] Task 8.3: **REFACTOR** — No structural changes needed.

### Verification
```bash
studio_grep pattern "one class per feature|no PresenterImpl|DI binds collaborators only" path serenity-common/src/main/kotlin/us/nineworlds/serenity/common/mvi
```
Expected: all three phrases present.

### [WAIT FOR APPROVAL]

---

## Phase 9: Final Verification & Coverage

### Tasks
- [ ] Task 9.1: Run full test suite for `serenity-common` and `serenity-app` — zero failures
- [ ] Task 9.2: Run `serenity-app:assembleDebug` — working binary
- [ ] Task 9.3: Generate JaCoCo coverage report for `serenity-app` unit tests
- [ ] Task 9.4: Check instruction coverage for the new test-support code reaches **≥ 80%** where applicable (structure-test sources)
- [ ] Task 9.5: Assert the ADR Testing Strategy's presenter-logic coverage bar: presenter logic
  (the 13 ViewModels' presenter surface — state/intent/effect handling) must be covered by the
  pure-JVM contract tests. Measure instruction coverage for the ViewModel presenter surface via
  JaCoCo and record the achieved percentage in `memory/phase_manifest.yml`. If 100% is not yet
  true of the tree, record the actual figure as the verified baseline and log the delta as a
  discovery — close gaps by adding pure-JVM contract tests, never framework mocks
- [ ] Task 9.6: Confirm no production coverage regression in the 13 ViewModels (signature-only change)
- [ ] Task 9.7: Run TDD spec verification — `python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-01-viewmodel-implements-presenter-contract.md` → `✅ ALL CHECKS PASSED`
- [ ] Task 9.8: Update `memory/phase_manifest.yml` — all phases `COMPLETED`; artifacts listed

### Verification
```bash
studio_gradle_build "serenity-common:test serenity-app:testDebugUnitTest"
studio_gradle_build "serenity-app:assembleDebug"
python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-01-viewmodel-implements-presenter-contract.md
```

### [WAIT FOR APPROVAL]

---

## Final Deliverables
- `serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/**/*ViewModel.kt` — 13 ViewModels implementing `MviPresenter` directly
- `serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract/ViewModelPresenterConformanceTest.kt` — NEW (~10 behaviors)
- `serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract/PresenterStructureTest.kt` — NEW (2 guards)
- `serenity-common/.../mvi/package-info.kt` (or mvi README) — one-class-per-feature rule documented
- `prompts/plans/viewmodel-as-presenter/memory/phase_manifest.yml` — all phases recorded

---

## TDD Behavior Inventory (Execution Order)

All behaviors driven in strict vertical-slice order. Do NOT write behavior N+1 until N is GREEN.

| # | Behavior | Phase |
|---|----------|-------|
| 1 | TvClockViewModel assignable to `MviPresenter` contract (tracer RED) | 2 |
| 2 | Presenter-typed `state` exposes initial state | 2 (free) |
| 3 | Presenter-typed `effect` is a Flow | 2 (free) |
| 4 | Presenter-typed `processIntent` drives state | 2 (free) |
| 5 | Cluster A ViewModels implement contracts | 3 |
| 6 | Contract-typed initial state exposure (Cluster A) | 3 (free) |
| 7 | Cluster B ViewModels implement contracts | 4 |
| 8 | Contract-typed intent→state transition (Playback) | 4 (free) |
| 9 | Cluster C ViewModels implement contracts | 5 |
| 10 | All 13 ViewModels expose three-member contract | 5 (free) |
| 11 | Guard: planted `PresenterImpl` fails structure test | 6 |
| 12 | Guard: planted DI presenter binding fails structure test | 6 |
| 13 | Wiring regression: consumers compile against flattened ViewModels | 7 (GREEN-only) |
| 14 | Documentation rule phrases present | 8 |

---

## Discovery & Learning Log
- [ ] Discovery 1.1: All 13 ViewModels already delegate to `StateDelegateImpl`; interface delegation supplies the entire `MviPresenter` surface without new members.
- [ ] Discovery 1.2: `TvClockViewModel` and `PasswordDialogViewModel` have no constructor scope — smallest tracer candidates.
- [ ] Additional discoveries during execution will be recorded here with phase number and impact.

## Cleanup & Manual Actions (Human Required)
- [ ] Confirm no screen/Activity still type-references a removed (never-existing) presenter interface
- [ ] Confirm `memory/phase_manifest.yml` baseline counts are committed before Phase 2
