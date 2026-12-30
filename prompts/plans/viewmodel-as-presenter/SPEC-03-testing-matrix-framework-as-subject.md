# [SPEC] SPEC-03: Testing Matrix with Framework-as-Subject Rule

> ⚠️ TDD Spec — strict RED→GREEN→REFACTOR. Horizontal slicing is prohibited.
>
> 📋 Pre-Spec Behavior Planning Gate: approved 2026-12-29.
>
> ⚙️ Validation before every phase approval:
> `python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-03-testing-matrix-framework-as-subject.md`
> Expected: `✅ ALL CHECKS PASSED`.
> Depends on SPEC-02 (scope discipline and kernel purity already locked).

## Goal
- The layered testing division (contract → JUnit; presenter logic → pure JVM `runTest`; plumbing/screens/activities → Robolectric) is documented and enforced by an executable structure test.
- Observable capability: a presenter-layer test file importing Robolectric fails CI; Robolectric suites are confined to framework-as-subject subjects; zero `relaxed = true`/`@MockK` in presenter-layer tests.
- Existing suites that must stay green throughout: all of `serenity-app` and `serenity-common` tests.

## Context
- **Current State:** presenter-layer tests are already pure JVM (all `*ContractTest` classes run on JUnit without Robolectric); no enforcement exists — a future test could silently drag itself into Robolectric.
- **ADR:** `prompts/plans/adr/ADR-20261228-04-viewmodel-as-presenter-mvi-over-mvvm.md` (Extraction 3, P1)
- **Constraints:**
  - MockK without annotations; AssertK; Turbine; `runTest`
  - Never hand-mock the framework — Robolectric with real shadows for framework-as-subject
  - No production code changes in this spec
- **Files:**
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract/PresenterLayerTestingMatrixTest.kt` (NEW)
  - `serenity-common/src/main/kotlin/us/nineworlds/serenity/common/mvi/package-info.kt` (or mvi README — docs)

## Standards Compliance
- [ ] **Architecture**: testing boundaries mirror the module/layer boundaries
- [ ] **Testing**: MockK (no annotations), AssertK, Turbine, `runTest` — and now enforced by structure test
- [ ] **TDD Skill**: Activated before execution; Hard Rules enforced throughout
- [ ] **Vertical TDD**: Each behavior driven RED→GREEN before the next test is written
- [ ] **No Relaxed Mocks**: Guard enforces zero `relaxed = true` in presenter-layer tests
- [ ] **Memory**: `memory/phase_manifest.yml` updated; discovery log maintained
- [ ] **Required Skills** (announce each with "Activating Skill: <name>" before use):
  - `tdd` — entire execution; every phase follows RED→GREEN→REFACTOR with Hard Rules enforced
  - `testing-mockk` — Phases 2–4; the matrix the scanner enforces IS this skill's standard
    (MockK without annotations, zero `relaxed = true`, InjectingTest patterns)
  - `codebase-design` — Phases 2–4; seam-placement judgment: framework-as-subject vs
    framework-as-dependency is a seam-placement rule, and the allowed-subtree list (Phase 4) is a
    seam inventory
  - `refactoring` — every REFACTOR task; shared `scanTestSources` helper extraction
  - `code-reviewer` — pre-merge gate per slice (PRD §8 Critical Review)
  - `jacoco-coverage` — Phase 7 coverage verification; no production regression (test-only spec)
- [ ] **Deprecated Skills**: `framework-moxy`, `ui-leanback`, `ui-refactor` must NOT guide migrated
  code — readable for legacy comprehension only

## Impact Surface
- **Dependencies:** none — test-source and documentation only.
- **Consumers:** all future test authors (matrix is the decision table).
- **Test Suites at Risk:** none (additive).

## Risk & Rollback
- **Potential Risks:** over-broad source scanning could false-positive on legitimate Robolectric suites — scan is scoped to the presenter-layer package only.
- **Rollback Strategy:** delete the new test/doc files.

---

## Phase 1: Discovery & Setup

### Tasks
- [ ] Task 1.1: Verify `memory/phase_manifest.yml` current; add SPEC-03 phase entries
- [ ] Task 1.2: Confirm test dependencies present in `serenity-app/build.gradle.kts`: `mockk`, `assertk`, `turbine`, `kotlinx-coroutines-test`
- [ ] Task 1.3: Confirm target test file does NOT exist: `PresenterLayerTestingMatrixTest.kt`
- [ ] Task 1.4: Confirm baseline suites pass before any change
- [ ] Task 1.5: Record baseline passing counts in `memory/phase_manifest.yml`

### Verification
```bash
studio_grep pattern "mockk|assertk|turbine|coroutines-test" path serenity-app/build.gradle.kts
studio_list_files absolutePath serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract   # MatrixTest absent expected
studio_gradle_build "serenity-app:testDebugUnitTest"
```
Expected: dependencies confirmed; file absent; baseline counts recorded.

### [WAIT FOR APPROVAL]

---

## Phase 2: Tracer Bullet — Presenter-Layer Tests Are Robolectric-Free

### Context
Prove the matrix scanner works against the real tree: presenter-layer tests already conform. One
extra behavior in this phase.

### Tasks
- [ ] Task 2.1: **RED** — Create `PresenterLayerTestingMatrixTest.kt` with exactly one test:
  `presenter-layer test sources import zero Robolectric classes`
  Scan `serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/**` test files (excluding the
  scanner itself) for `import org.robolectric` / `RobolectricTestRunner`. The scan must pass.
  If it does not pass, the tree has a violation — fix the tree, not the scanner. Verify test is
  GREEN on the current tree (this is a self-proving tracer; if RED, the discovery is logged). ✓
- [ ] Task 2.2: **RED** — Add test: `presenter-layer test sources contain zero relaxed mocks and zero @MockK annotations`
  Scan for `relaxed = true` and `@MockK`. Verify **GREEN with no additional code** (current tree
  conforms). ✓ (free)
- [ ] Task 3.3 forward-planning note: guard fixtures come in Phase 3 — do NOT plant them yet (vertical discipline).
- [ ] Task 2.3: **REFACTOR** — Extract a `scanTestSources(predicate)` helper used by all matrix tests.

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest --tests us.nineworlds.serenity.ui.presentercontract.PresenterLayerTestingMatrixTest"
```
Expected: 2 tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 3: Guard Fixture — Robolectric Import in the Presenter Layer Must Fail

### Context
A passing scanner proves nothing about its detection power. Fixture-driven RED proves the guard
actually fires; deletion restores GREEN.

### Tasks
- [ ] Task 3.1: **RED** — Plant fixture: temporary test file
  `ui/presentercontract/fixture/RobolectricFixtureTest.kt` importing Robolectric with a
  `@RunWith(RobolectricTestRunner::class)` class. Run the matrix test — it must **fail**. ✗ RED
- [ ] Task 3.2: **GREEN** — Delete the fixture. Matrix test passes again. ✓ GREEN
- [ ] Task 3.3: **RED** — Plant second fixture: presenter-layer test using `mockk(relaxed = true)`.
  Verify the relaxed-mock guard fails. Delete fixture — **GREEN with no additional code**. ✓
- [ ] Task 3.4: **REFACTOR** — Consolidate fixture plant/remove steps into one helper if repeated.

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest --tests us.nineworlds.erenity.ui.presentercontract.PresenterLayerTestingMatrixTest"
```

### [WAIT FOR APPROVAL]

---

## Phase 4: Framework-as-Subject Partition — Robolectric Suites Stay in Their Lane

### Context
Robolectric suites exist legitimately for framework-as-subject subjects (Compose screens,
activities, framework plumbing). The matrix must not flag them — it must only confine them.

### Tasks
- [ ] Task 4.1: **RED** — Add test: `Robolectric-bearing suites exist only under framework-as-subject subjects`
  Enumerate test files importing Robolectric; assert each resides in an allowed package subtree
  (`ui/**` screen/activity/plumbing packages, per the ADR matrix). Verify state of tree. ✗
- [ ] Task 4.2: **GREEN** — If violations exist, relocate or re-scope them to allowed subtrees;
  otherwise verify **GREEN with no additional code**. ✓
- [ ] Task 4.3: **RED** — Add test: `repository-adapter tests fake their ports and import zero Robolectric classes`
  Repository adapters over faked ports are framework-as-dependency (ADR matrix row): their tests
  must be pure JVM. Scan repository-adapter test files for `import org.robolectric` — assert zero,
  and assert they construct fakes of their ports rather than Robolectric shadows. Verify state of
  tree. ✗
- [ ] Task 4.4: **GREEN** — If violations exist, fake the port seam and drop the Robolectric import;
  otherwise verify **GREEN with no additional code**. ✓
- [ ] Task 4.5: **RED** — Add test: `Activity-shell tests use ActivityScenario`
  Activity-shell tests are framework-as-subject (ADR matrix row): Robolectric is required, and the
  shell must be exercised via `ActivityScenario` rather than hand-driven lifecycle. Scan activity
  test files for `ActivityScenario` presence and `Robolectric.setupActivity` misuse. Verify state
  of tree. ✗
- [ ] Task 4.6: **GREEN** — Convert violating activity tests to `ActivityScenario.launch`; otherwise
  verify **GREEN with no additional code**. ✓
- [ ] Task 4.7: **REFACTOR** — No structural changes needed beyond the Phase 2 helper.

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest --tests us.nineworlds.serenity.ui.presentercontract.PresenterLayerTestingMatrixTest"
```

### [WAIT FOR APPROVAL]

---

## Phase 5: Documentation Update — The Matrix Decision Table

### Tasks
- [ ] Task 5.1: **RED** — `studio_grep` the mvi package-info/README for the matrix phrases
  (`framework-as-dependency`, `framework-as-subject`, `Robolectric with real shadows`) — verify missing. ✗ RED
- [ ] Task 5.2: **GREEN** — Document the full decision table (layer → runner → mocking rules) in
  the mvi package-info/README. ✓ GREEN
- [ ] Task 5.3: **REFACTOR** — No structural changes needed.

### Verification
```bash
studio_grep pattern "framework-as-dependency|framework-as-subject|Robolectric with real shadows" path serenity-common/src/main/kotlin/us/nineworlds/serenity/common/mvi
```
Expected: all phrases present.

### [WAIT FOR APPROVAL]

---

## Phase 6: Wiring & Integration — Matrix Test Runs in the Default Suite

<!-- GREEN-ONLY: no new tests. -->

### Context
The matrix must actually gate CI, not live in an opt-in bucket.

### Tasks
- [ ] Task 6.1: **Baseline GREEN** — Full suite before change; record counts. ✓
- [ ] Task 6.2: **GREEN** — Confirm `PresenterLayerTestingMatrixTest` runs in the default
  `testDebugUnitTest` task (no special @Tag exclusion). ✓
- [ ] Task 6.3: **VERIFY** — `studio_grep pattern "@Tag" path serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract`
  — expected: empty (no opt-out tags). ✓

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest"
studio_grep pattern "@Tag" path serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract
```
Expected: full suite green including the matrix test; no tags.

### [WAIT FOR APPROVAL]

---

## Phase 7: Final Verification & Coverage

### Tasks
- [ ] Task 7.1: Run full suite (`serenity-common`, `serenity-app`) — zero failures
- [ ] Task 7.2: Run `serenity-app:assembleDebug` — working binary
- [ ] Task 7.3: Generate JaCoCo report; confirm no production coverage regression (no production changes in this spec)
- [ ] Task 7.4: Run TDD spec verification → `✅ ALL CHECKS PASSED`
- [ ] Task 7.5: Update `memory/phase_manifest.yml` — all phases `COMPLETED`

### Verification
```bash
studio_gradle_build "serenity-common:test serenity-app:testDebugUnitTest"
studio_gradle_build "serenity-app:assembleDebug"
python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-03-testing-matrix-framework-as-subject.md
```

### [WAIT FOR APPROVAL]

---

## Final Deliverables
- `serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract/PresenterLayerTestingMatrixTest.kt` — NEW (tracer + 2 guards + partition rule)
- mvi package-info/README — matrix decision table documented
- `prompts/plans/viewmodel-as-presenter/memory/phase_manifest.yml` — updated

---

## TDD Behavior Inventory (Execution Order)

| # | Behavior | Phase |
|---|----------|-------|
| 1 | Presenter-layer tests import zero Robolectric (tracer, self-proving) | 2 |
| 2 | Presenter-layer tests contain zero relaxed mocks / @MockK | 2 (free) |
| 3 | Guard fires: planted Robolectric fixture fails the matrix test | 3 |
| 4 | Guard fires: planted relaxed-mock fixture fails the matrix test | 3 |
| 5 | Robolectric suites confined to framework-as-subject subtrees | 4 |
| 6 | Repository-adapter tests fake ports, zero Robolectric | 4 |
| 7 | Activity-shell tests use ActivityScenario | 4 |
| 8 | Matrix decision table documented | 5 |
| 9 | Matrix test runs in default CI suite | 6 (GREEN-only) |

---

## Discovery & Learning Log
- [ ] Discovery 1.1: Scanner excludes itself to avoid self-reference; confirm exclusion list during Phase 2.
- [ ] Additional discoveries during execution will be recorded here with phase number and impact.

## Cleanup & Manual Actions (Human Required)
- [ ] Confirm the allowed-subtree list in Phase 4 matches the actual Robolectric suites in the tree
- [ ] Confirm CI runs `testDebugUnitTest` (not a filtered variant)
