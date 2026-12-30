# [SPEC] SPEC-03: Testing Matrix with Framework-as-Subject Rule

> ⚠️ TDD Spec — strict RED→GREEN→REFACTOR. Horizontal slicing is prohibited.
>
> 📋 Pre-Spec Behavior Planning Gate: approved 2026-12-29.
>
> ⚙️ Validation before every phase approval:
> `python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-03-testing-matrix-framework-as-subject.md`
> Expected: `✅ ALL CHECKS PASSED`.
> Depends on SPEC-02 (scope discipline and kernel purity already locked).
>
> 🔧 **AMENDED before execution (2026-12-30, Amendment 1):** All test-source guards migrated from a
> fixture-driven JUnit structure test (`PresenterLayerTestingMatrixTest.kt`) to custom lint
> detectors in `:lint-rules` (same amendment as SPEC-02 — see its Discovery 0.1 for the full
> rationale). Test-source targeting uses AGP's `checkTestSources = true` so test sources enter
> lint analysis. RED/GREEN relocates to permanent `LintDetectorTest` cases. The documentation
> phase remains JUnit/grep-based — it is docs, not a structural guard.
>
> 🔧 **RESCOPED before execution (2026-12-30, Amendment 2 — grill-me session):** Phase structure
> renumbered to contiguous 1–5; the issue set reduced from four to three; lane definitions
> rewritten from path-scoping to naming/package conventions. Summary of decisions:
> 1. **Build-gate semantics:** `abortOnError` stays `false`. SPEC-03 violations are *reported as
>    ERROR in the lint report*; the blocking commit-time gate is owned by SPEC-06. No wording in
>    this spec may claim lint "fails the build".
> 2. **Lane redefinition:** the earlier `ui/**`-path scoping was backwards — Robolectric *belongs*
>    in UI tests. A "presenter-layer test" is now identified by convention: a test file whose name
>    matches `*ContractTest` or which resides under a `**/presenter/**` test package.
>    `RobolectricInPresenterLayer` fires when such a file imports/uses Robolectric.
> 3. **Issue dropped:** `RobolectricOutsideSubjectLane` is removed — redundant once lanes are
>    convention-based; Robolectric use outside presenter-lane tests is a judgment call, not a
>    lint finding.
> 4. **`RelaxedMockInPresenterTest` is global:** relaxed mocks and `@MockK` annotations are banned
>    in *every* module's test sources, lane-independent (issue renamed in message text only; ID
>    kept for registry stability).
> 5. **`ActivityScenarioRequired` is a pure UAST call-check:** flags `Robolectric.setupActivity` /
>    `Robolectric.setupFragment` call sites anywhere in test sources; message advises
>    `ActivityScenario.launch`. JUnit4-based lint checks are NOT viable for unit-test sources —
>    only UAST checks are.
> 6. **No planted files in the real tree.** RED/GREEN is entirely synthetic `LintDetectorTest`
>    fixtures inside `:lint-rules` (the `LegacyPreferenceDetectorTest` pattern). A real-tree lint
>    run is a one-time sanity check recorded in the manifest — never an oracle.
> 7. **Module wiring:** `serenity-common` carries `com.android.lint` + `lintChecks(:lint-rules)`
>    (wired in SPEC-02 Phase 1; verified, not re-wired, here). `checkTestSources = true` is added
>    to `serenity-app`'s lint block.
> 8. **Severities:** all three surviving issues are ERROR in the registry.
> 9. **Policy check:** per the SPEC-02 retirement policy ("a custom lint rule only when no
>    existing check, compiler error, or test covers the behavior"), Phase 1 records an explicit
>    waiver-or-drop decision for each surviving issue before any detector is written.

## Goal
- The layered testing division (contract → JUnit; presenter logic → pure JVM `runTest`;
  plumbing/screens/activities → Robolectric) is documented and enforced by lint detectors in
  `:lint-rules`.
- Observable capability: a presenter-lane test file (`*ContractTest` / `**/presenter/**`)
  importing Robolectric, or any test source using a relaxed mock / `@MockK` annotation, or any
  test calling `Robolectric.setupActivity`/`setupFragment`, is **reported as ERROR in the lint
  report** at edit time. (The commit-time blocking gate is deferred to SPEC-06; with
  `abortOnError = false` the lint task itself does not fail the build.)
- Existing suites that must stay green throughout: all of `serenity-app` and `serenity-common`
  tests, `:lint-rules:test`, and the `lint` tasks.

## Context
- **Current State:** presenter-layer tests are already pure JVM (all `*ContractTest` classes run
  on JUnit without Robolectric); no enforcement exists — a future test could silently drag itself
  into Robolectric. The real tree currently contains ~23 Robolectric suites, most legitimately
  framework-as-subject (Compose screens, services, receivers, custom views); under the
  convention-based lane definition none of them are presenter-lane tests, so the detectors are
  expected to land with zero findings on the existing tree.
- **ADR:** `prompts/plans/adr/ADR-20261228-04-viewmodel-as-presenter-mvi-over-mvvm.md` (Extraction 3, P1)
- **Constraints:**
  - MockK without annotations; AssertK; Turbine; `runTest`
  - Never hand-mock the framework — Robolectric with real shadows for framework-as-subject
  - No production code changes in this spec
  - `serenity-app/build.gradle.kts` gains `lint { checkTestSources = true }` (test sources enter
    lint analysis; the UAST call-check and lane checks need them)
  - `serenity-common` already carries the standalone `com.android.lint` plugin +
    `lintChecks(project(":lint-rules"))` from SPEC-02 Phase 1 — verify, do not re-wire
- **Files:**
  - `lint-rules/src/main/java/us/nineworlds/serenity/lint/TestingMatrixDetector.kt` (NEW — issues
    `RobolectricInPresenterLayer` ERROR (lane: `*ContractTest` / `**/presenter/**` test sources),
    `RelaxedMockInPresenterTest` ERROR (global, all test sources), `ActivityScenarioRequired`
    ERROR (global, all test sources))
  - `lint-rules/src/main/java/us/nineworlds/serenity/lint/PreferenceMigrationIssueRegistry.kt` (extend `issues`)
  - `lint-rules/src/test/java/us/nineworlds/serenity/lint/TestingMatrixDetectorTest.kt` (NEW —
    synthetic `LintDetectorTest` fixtures; these ARE the permanent regression cases)
  - `serenity-app/build.gradle.kts` (lint block: `checkTestSources = true`; `abortOnError`
    stays `false`)

## Standards Compliance
- [ ] **Architecture**: testing boundaries mirror the module/layer boundaries
- [ ] **Testing**: MockK (no annotations), AssertK, Turbine, `runTest` — now enforced by lint
- [ ] **TDD Skill**: Activated before execution; Hard Rules enforced throughout
- [ ] **Vertical TDD**: Each behavior driven RED→GREEN before the next test is written
- [ ] **No Relaxed Mocks**: `RelaxedMockInPresenterTest` enforces zero `relaxed = true` /
  `@MockK` in all test sources, every module
- [ ] **Memory**: `memory/phase_manifest.yml` updated; discovery log maintained
- [ ] **Required Skills** (announce each with "Activating Skill: <name>" before use):
  - `tdd` — entire execution; every phase follows RED→GREEN→REFACTOR with Hard Rules enforced
  - `testing-mockk` — Phases 2–3; the matrix the detectors enforce IS this skill's standard
    (MockK without annotations, zero `relaxed = true`, InjectingTest patterns)
  - `codebase-design` — Phases 2–3; seam-placement judgment: framework-as-subject vs
    framework-as-dependency is a seam-placement rule, and the lane conventions are a seam
    inventory
  - `refactoring` — every REFACTOR task; shared helper extraction across detector checks
  - `code-reviewer` — pre-merge gate per slice (PRD §8 Critical Review)
  - `jacoco-coverage` — Phase 5 coverage verification; no production regression (test-only spec)
- [ ] **Deprecated Skills**: `framework-moxy`, `ui-leanback`, `ui-refactor` must NOT guide migrated
  code — readable for legacy comprehension only

## Impact Surface
- **Dependencies:** none — test-source and lint-rule only.
- **Consumers:** all future test authors (matrix is the decision table); SPEC-06 (consumes the
  ERROR severities for the commit-time gate).
- **Test Suites at Risk:** none (additive).

## Risk & Rollback
- **Potential Risks:** over-broad lane matching could false-positive on non-presenter tests that
  happen to end in `ContractTest` — the lane is intentionally narrow (contract-test naming +
  presenter packages); global relaxed-mock ban could surface pre-existing violations in
  `emby-lib`/`jellyfin-lib` tests — those modules are NOT wired for lint in this spec (serenity-common
  only); any real finding is a tree fix, never a rule weakening.
- **Rollback Strategy:** delete the new detector/test files and revert the lint-block line.

---

## Phase 1: Discovery & Setup

### Tasks
- [ ] Task 1.1: Verify `memory/phase_manifest.yml` current; add SPEC-03 (rescoped) phase entries
- [ ] Task 1.2: Confirm test dependencies present in `serenity-app/build.gradle.kts`: `mockk`, `assertk`, `turbine`, `kotlinx-coroutines-test`
- [ ] Task 1.3: Confirm target files do NOT exist: `TestingMatrixDetector.kt`, `TestingMatrixDetectorTest.kt`
- [ ] Task 1.4: Confirm baseline suites pass before any change (`serenity-common:test`,
  `serenity-app:testDebugUnitTest`, `:lint-rules:test`)
- [ ] Task 1.5: Record baseline passing counts in `memory/phase_manifest.yml`
- [ ] Task 1.6: **Policy check (Amendment 2, decision 9)** — for each of the three surviving
  issues, confirm no existing lint check, compiler error, or test already enforces the behavior;
  record either a written waiver or a drop in the manifest discovery log BEFORE Phase 2.
  Expected outcome: all three waived (Robolectric-in-lane, relaxed-mock ban, and
  `setupActivity` steering have no compiler or existing-check equivalent).
- [ ] Task 1.7: Inventory the real Robolectric suites (file list only — no lint run) and record
  in the manifest; confirms the expectation that zero current files match the presenter lane.

### Verification
```bash
studio_grep pattern "mockk|assertk|turbine|coroutines-test" path serenity-app/build.gradle.kts
studio_find_files query TestingMatrix
studio_gradle_build "serenity-common:test serenity-app:testDebugUnitTest :lint-rules:test"
studio_grep pattern "com.android.lint|lintChecks" path serenity-common/build.gradle.kts
```
Expected: dependencies confirmed; detector files absent; baseline counts recorded; serenity-common
lint wiring present from SPEC-02; policy waivers logged.

### [WAIT FOR APPROVAL]

---

## Phase 2: Lint Detector TDD — Three Testing-Matrix Detectors in `:lint-rules`

<!-- RESCOPED (Amendment 2): three issues, convention-based lanes, synthetic LintDetectorTest
     fixtures only. No planted files in the real tree; no "tree state oracle". -->

### Context
Three structural rules from the ADR matrix become lint issues. Lane definition (shared):
a **presenter-lane test** is a test-source file whose simple name matches `*ContractTest` or
whose package path contains a `presenter` segment.

- `RobolectricInPresenterLayer` (ERROR): a presenter-lane test file imports or references
  Robolectric (`org.robolectric.*` import, `RobolectricTestRunner`, `@Config`). Message: presenter
  logic is pure JVM — move framework subjects to a framework-as-subject suite.
- `RelaxedMockInPresenterTest` (ERROR, **global**): any test source in any lint-wired module
  using `relaxed = true` (or `relaxed = true` named args on `mockk`/`every`) or the `@MockK`
  annotation. Message: explicit stubs only (MockK without annotations).
- `ActivityScenarioRequired` (ERROR, **global**): any test-source call to
  `Robolectric.setupActivity(...)` or `Robolectric.setupFragment(...)`. Message: launch via
  `ActivityScenario.launch`. Pure UAST call-check — JUnit4 detectors do not run on unit-test
  sources.

`checkTestSources = true` in `serenity-app` brings its test sources into lint analysis;
`serenity-common`'s standalone lint plugin already covers its test sources via its own
`checkTestSources` default for the standalone plugin (verified in Phase 4).

### Tasks
- [ ] Task 2.1: **RED** — Create `TestingMatrixDetectorTest.kt` with the
  `RobolectricInPresenterLayer` pair: a fixture file named `FooContractTest.kt` importing
  `org.robolectric.RobolectricTestRunner` reports the issue; a clean fixture with the same name
  and no Robolectric passes (`expectClean()`). Include a negative-lane control: a file named
  `FooScreenTest.kt` WITH Robolectric must NOT report (lane is convention-scoped).
  Verify RED — detector does not exist. ✗ RED
- [ ] Task 2.2: **GREEN** — Implement the lane check in `TestingMatrixDetector.kt`
  (UAST import/reference scan gated on file-name/package convention; severity ERROR), register
  the issue in `PreferenceMigrationIssueRegistry`. Run `:lint-rules:test` — GREEN. ✓ GREEN
- [ ] Task 2.3: **REFACTOR** — Extract the shared lane-matching helper
  (`isPresenterLaneTest(file)`) only if Task 2.4's check needs it; otherwise inline and note the
  decision.
- [ ] Task 2.4: **RED** — Add the `RelaxedMockInPresenterTest` fixtures: a plain-JVM fixture using
  `mockk<Foo>(relaxed = true)` reports; a fixture using `@MockK` annotation reports; a clean
  fixture with explicit stubs and constructor-injected mocks passes. Verify RED. ✗ RED
- [ ] Task 2.5: **GREEN** — Implement the global relaxed-mock/`@MockK` check (UAST call +
  annotation scan, no lane gate), register the issue. `:lint-rules:test` — GREEN. ✓ GREEN
- [ ] Task 2.6: **REFACTOR** — Consolidate any duplicated UAST traversal between the two checks.
- [ ] Task 2.7: **RED** — Add the `ActivityScenarioRequired` fixtures: a fixture calling
  `Robolectric.setupActivity(FooActivity::class.java)` reports; a clean fixture using
  `ActivityScenario.launch(FooActivity::class.java)` passes. Verify RED. ✗ RED
- [ ] Task 2.8: **GREEN** — Implement the UAST call-check (method-call visitor on
  `Robolectric.setupActivity`/`setupFragment`, no lane gate), register the issue.
  `:lint-rules:test` — GREEN. ✓ GREEN
- [ ] Task 2.9: **REFACTOR** — Final pass over `TestingMatrixDetector.kt`: naming, message
  wording per Amendment 2, shared helpers extracted; no behavior change.

### Verification
```bash
studio_gradle_build ":lint-rules:test"
```
Expected: detector tests green — every planted fixture permanently passing; three issues
registered, all ERROR; no files outside `lint-rules/` touched in this phase.

### [WAIT FOR APPROVAL]

---

## Phase 3: Documentation Update — The Matrix Decision Table

### Tasks
- [ ] Task 3.1: **RED** — `studio_grep` the mvi package-info/README for the matrix phrases
  (`framework-as-dependency`, `framework-as-subject`, `Robolectric with real shadows`) — verify missing. ✗ RED
- [ ] Task 3.2: **GREEN** — Document the full decision table (layer → runner → mocking rules →
  lint issue) in the mvi package-info/README, including the convention-based lane definition and
  the note that the blocking gate arrives with SPEC-06. ✓ GREEN
- [ ] Task 3.3: **REFACTOR** — No structural changes needed.

### Verification
```bash
studio_grep pattern "framework-as-dependency|framework-as-subject|Robolectric with real shadows" path serenity-common/src/main/kotlin/us/nineworlds/serenity/common/mvi
```
Expected: all phrases present.

### [WAIT FOR APPROVAL]

---

## Phase 4: Wiring & Integration — Real-Tree Sanity Check

<!-- GREEN-ONLY: no new tests. RESCOPED (Amendment 2): the gate is NOT the build (abortOnError
     stays false); this phase wires test sources into lint analysis and performs a one-time
     sanity run of the real tree, recorded in the manifest. The blocking commit gate is SPEC-06. -->

### Tasks
- [ ] Task 4.1: **Baseline GREEN** — Full suite before change; record counts. ✓
- [ ] Task 4.2: **GREEN** — Add `checkTestSources = true` to the `serenity-app` lint block
  (`abortOnError` untouched, stays `false`). ✓
- [ ] Task 4.3: **SANITY** — Run `:serenity-app:lintDebug` and `:serenity-common:lint` once; read
  both reports. Expected: zero findings from the three new issues (the current tree has no
  presenter-lane Robolectric tests and no relaxed mocks in wired modules — confirmed by Task 1.7).
  Any finding = a real violation: fix the tree, never the rule, and log the discovery.
  Record report paths and finding counts in the manifest — this is a one-time sanity record,
  not a RED/GREEN oracle. ✓
- [ ] Task 4.4: **VERIFY** — `studio_grep pattern "checkTestSources" path serenity-app/build.gradle.kts`
  — expected: one match (lint block configured). ✓

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest"
studio_gradle_build ":serenity-app:lintDebug"
studio_gradle_build ":serenity-common:lint"
studio_grep pattern "checkTestSources" path serenity-app/build.gradle.kts
```
Expected: full suite green; both lint runs complete with zero new-issue findings; test sources in
lint scope.

### [WAIT FOR APPROVAL]

---

## Phase 5: Final Verification & Coverage

### Tasks
- [ ] Task 5.1: Run full suite (`serenity-common`, `serenity-app`, `:lint-rules`) — zero failures
- [ ] Task 5.2: Run `serenity-app:assembleDebug` — working binary
- [ ] Task 5.3: Generate JaCoCo report; confirm no production coverage regression (no production changes in this spec)
- [ ] Task 5.4: Run TDD spec verification → `✅ ALL CHECKS PASSED`
- [ ] Task 5.5: Update `memory/phase_manifest.yml` — all phases `COMPLETED`

### Verification
```bash
studio_gradle_build "serenity-common:test serenity-app:testDebugUnitTest :lint-rules:test"
studio_gradle_build "serenity-app:assembleDebug"
python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-03-testing-matrix-framework-as-subject.md
```

### [WAIT FOR APPROVAL]

---

## Final Deliverables
- `lint-rules/src/main/java/us/nineworlds/serenity/lint/TestingMatrixDetector.kt` — NEW (issues:
  `RobolectricInPresenterLayer` (lane: `*ContractTest` / `**/presenter/**`),
  `RelaxedMockInPresenterTest` (global), `ActivityScenarioRequired` (UAST call-check) — all ERROR;
  `RobolectricOutsideSubjectLane` dropped per Amendment 2)
- `PreferenceMigrationIssueRegistry` — extended with the three new issues
- `lint-rules/src/test/java/us/nineworlds/serenity/lint/TestingMatrixDetectorTest.kt` — NEW
  (synthetic `LintDetectorTest` fixtures; the permanent regression corpus)
- `serenity-app/build.gradle.kts` — `checkTestSources = true` in the lint block (`abortOnError`
  unchanged)
- mvi package-info/README — matrix decision table documented
- `prompts/plans/viewmodel-as-presenter/memory/phase_manifest.yml` — updated (including the
  Phase 1 policy waivers and the Phase 4 sanity-run record)

---

## TDD Behavior Inventory (Execution Order)

| # | Behavior | Phase |
|---|----------|-------|
| 1 | Policy waiver-or-drop recorded for each of the three issues (SPEC-02 policy) | 1 |
| 2 | Presenter-lane tests (`*ContractTest` / `**/presenter/**`) import zero Robolectric — lint `RobolectricInPresenterLayer` (fixture in detector test) | 2 |
| 3 | All test sources, all wired modules: zero relaxed mocks / `@MockK` — lint `RelaxedMockInPresenterTest` (fixture in detector test) | 2 |
| 4 | All test sources: no `Robolectric.setupActivity`/`setupFragment` — lint `ActivityScenarioRequired` (fixture in detector test) | 2 |
| 5 | `checkTestSources = true` wired; one-time real-tree lint sanity run recorded in manifest | 4 |
| 6 | Blocking commit-time gate on ERROR findings | SPEC-06 (out of scope here) |
| 7 | Matrix decision table documented (incl. lane conventions) | 3 |
| 8 | Repository-adapter tests fake ports (covered by the lane convention) | 2 |
| 9 | Activity-shell conversion (if a future violation exists) follows `ActivityScenarioRequired` message | 2 |

---

## Discovery & Learning Log
- [x] Discovery 0.1 (AMENDMENT 1 — pre-execution, 2026-12-30): All test-source guards migrated
  from a fixture-driven JUnit scanner to lint detectors in `:lint-rules`; see SPEC-02 Discovery
  0.1 for the shared rationale (lint-on-JVM-modules exists via `com.android.lint`; scanner tests
  rescan the whole tree every run; lint fires in-editor; fixtures survive as permanent detector
  tests). Test-source targeting uses AGP `checkTestSources = true`.
- [x] Discovery 0.2 (RESCOPE — Amendment 2, grill-me session, 2026-12-30): Twelve-question grill
  resolved: build gate deferred to SPEC-06 (report-ERROR semantics only); phases renumbered 1–5;
  lane redefined from `ui/**` path-scoping (backwards — Robolectric belongs in UI tests) to
  `*ContractTest`/`**/presenter/**` conventions; `RobolectricOutsideSubjectLane` dropped as
  redundant; `RelaxedMockInPresenterTest` made global; `ActivityScenarioRequired` scoped to a
  pure UAST call-check (JUnit4 lint checks do not run on unit-test sources); no planted files in
  the real tree (synthetic `LintDetectorTest` fixtures only); serenity-common lint wiring
  verified (already present from SPEC-02 Phase 1); all severities ERROR; SPEC-02's
  custom-lint-rule policy requires explicit waivers in Phase 1.
- [ ] Discovery 1.1: Policy waivers from Task 1.6 and the real-tree Robolectric-suite inventory
  from Task 1.7, recorded before Phase 2 begins.
- [ ] Discovery 4.1: One-time real-tree lint sanity run results (report paths, finding counts)
  recorded in the manifest — informational only, never an oracle.

## Cleanup & Manual Actions (Human Required)
- [ ] Confirm the lane conventions (`*ContractTest`, `**/presenter/**`) still match the tree at
  execution time (new test types may have appeared since the 2026-12-30 inventory)
- [ ] Confirm CI runs `testDebugUnitTest` (not a filtered variant)
- [ ] Confirm SPEC-06 consumes the three ERROR issue IDs when implementing the commit gate
