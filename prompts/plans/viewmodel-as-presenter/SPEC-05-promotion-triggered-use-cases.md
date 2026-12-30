# [SPEC — DEPRECATED] SPEC-05: Promotion-Triggered Use Cases (No Speculative Layer)

> 🚫 **DEPRECATED (2026-12-30): This spec has been deprecated and will not be executed.**
> Do not implement, reference, or plan against it. Content below is retained for historical
> context only.

> ⚠️ TDD Spec — strict RED→GREEN→REFACTOR. Horizontal slicing is prohibited.
>
> 📋 Pre-Spec Behavior Planning Gate: approved 2026-12-29.
>
> ⚙️ Validation before every phase approval:
> `python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-05-promotion-triggered-use-cases.md`
> Expected: `✅ ALL CHECKS PASSED`.
> Depends on SPEC-04 (presenter rules fully enforced before the absence guard is added).
>
> 🔧 **AMENDED before execution (2026-12-30):** Both absence guards migrated from a fixture-driven
> JUnit scanner (`UseCaseAbsenceTest.kt`) to custom lint detectors in `:lint-rules` (same
> amendment as SPEC-02 — see its Discovery 0.1). Severity models the two-tier policy from the
> panel review: `UseCase` type/package declarations are a hard architectural boundary (ERROR);
> orchestration-shaped names (`Interactor`/`Orchestrator`/`*Manager`) are a heuristic proxy for
> pass-through orchestration (WARNING — advisory, false-positive-prone; the panel verdict).
> Because lint covers both the Android module and (via `com.android.lint`, wired in SPEC-02
> Task 1.6) the JVM module, the two-root coverage the JUnit scanner provided is preserved.

## Goal
- No dedicated use-case layer exists in any module — ViewModels compose repositories directly; repositories own business rules.
- Observable capability: lint issue `UseCaseLayerProhibited` (ERROR) fails the `lint` task the moment a `UseCase` type or `usecase` package appears in either module; `OrchestrationNamingHeuristic` (WARNING) flags orchestration-shaped names; promotion rules are documented for the executor who eventually promotes.
- Existing suites that must stay green throughout: `serenity-app` and `serenity-common` full suites, `:lint-rules:test`, and the `lint` task.

## Context
- **Current State:** zero `UseCase` types exist in migrated source roots; ViewModels compose repositories directly; repositories own business rules (e.g. D3 port-defaulting).
- **ADR:** `prompts/plans/adr/ADR-20261228-04-viewmodel-as-presenter-mvi-over-mvvm.md` (Extraction 5, P3; Alternatives Considered)
- **Constraints:**
  - MockK without annotations; AssertK; `runTest`
  - Promoted use cases (when a trigger fires later) must be pure Kotlin, `androidx`-free, `runTest`-tested — rules documented, not implemented now
  - No production code changes in this spec
- **Files:**
  - `lint-rules/src/main/java/us/nineworlds/serenity/lint/UseCaseAbsenceDetector.kt` (NEW — issues `UseCaseLayerProhibited` ERROR, `OrchestrationNamingHeuristic` WARNING)
  - `lint-rules/src/main/java/us/nineworlds/serenity/lint/PreferenceMigrationIssueRegistry.kt` (extend `issues`)
  - `lint-rules/src/test/java/us/nineworlds/serenity/lint/UseCaseAbsenceDetectorTest.kt` (NEW)
  - `serenity-common/src/main/kotlin/us/nineworlds/serenity/common/mvi/package-info.kt` (or mvi README — docs)

## Standards Compliance
- [ ] **Architecture**: no speculative layer — promotion only on Fowler rule-of-three / Beck promotion / two-adapter trigger
- [ ] **Testing**: MockK (no annotations), AssertK, `runTest`
- [ ] **TDD Skill**: Activated before execution; Hard Rules enforced throughout
- [ ] **Vertical TDD**: Each behavior driven RED→GREEN before the next test is written
- [ ] **No Relaxed Mocks**: Zero `relaxed = true` in all new tests
- [ ] **Memory**: `memory/phase_manifest.yml` updated; discovery log maintained
- [ ] **Required Skills** (announce each with "Activating Skill: <name>" before use):
  - `tdd` — entire execution; every phase follows RED→GREEN→REFACTOR with Hard Rules enforced
  - `testing-mockk` — Phase 2; MockK without annotations, zero `relaxed = true`, `runTest`
  - `codebase-design` — Phases 2 & 4; deep-module vocabulary for the promotion decision: a
    promoted use case must deepen its module, not add a shallow pass-through layer. The
    direct-composition audit (Phase 2) is a shallow-wrapper hunt
  - `architecture-core` — Phase 4; promoted-use-case purity rules (pure Kotlin, `androidx`-free,
    repository ownership of business rules) are data-flow decisions
  - `refactoring` — every REFACTOR task; scanner helper extraction only on real duplication
  - `code-reviewer` — pre-merge gate per slice (PRD §8 Critical Review; the no-speculative-layer
    rule is review-enforced)
  - `jacoco-coverage` — Phase 6 coverage verification; no production regression (test-only spec)
- [ ] **Deprecated Skills**: `framework-moxy`, `ui-leanback`, `ui-refactor` must NOT guide migrated
  code — readable for legacy comprehension only

## Impact Surface
- **Dependencies:** none — additive test + docs only.
- **Consumers:** future executors (promotion rules) and CI (absence guard).
- **Test Suites at Risk:** none (additive).

## Risk & Rollback
- **Potential Risks:** scan could false-positive on the word "UseCase" in comments/kdoc — scanner matches type/package declarations only (`class|interface|object .*UseCase` / `package .*usecase`).
- **Rollback Strategy:** delete the new test/doc files.

---

## Phase 1: Discovery & Setup

### Tasks
- [ ] Task 1.1: Verify `memory/phase_manifest.yml` current; add SPEC-05 phase entries
- [ ] Task 1.2: Confirm test dependencies present in `serenity-app/build.gradle.kts` (`mockk`, `assertk`, `kotlinx-coroutines-test`)
- [ ] Task 1.3: Confirm target test file does NOT exist: `UseCaseAbsenceTest.kt`
- [ ] Task 1.4: Confirm baseline suites pass before any change
- [ ] Task 1.5: Record baseline passing counts in `memory/phase_manifest.yml`

### Verification
```bash
studio_grep pattern "mockk|assertk|coroutines-test" path serenity-app/build.gradle.kts
studio_list_files absolutePath serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract   # AbsenceTest absent expected
studio_gradle_build "serenity-app:testDebugUnitTest"
```
Expected: dependencies confirmed; file absent; baseline counts recorded.

### [WAIT FOR APPROVAL]

---

## Phase 2: Lint Detector TDD — UseCase Absence in `:lint-rules`

<!-- AMENDED: replaces the JUnit scanner (tracer + fixtures). -->

### Context
Two lint issues encode the rule: `UseCaseLayerProhibited` (ERROR) — declarations matching
`(class|interface|object) \w*UseCase\w*` or package declarations `...usecase` in either module —
and `OrchestrationNamingHeuristic` (WARNING) — orchestration-shaped class names (`Interactor`,
`Orchestrator`, `*Manager`) in presenter-layer packages (advisory: a name is a weak proxy for
pass-through orchestration; design judgment required).

### Tasks
- [ ] Task 2.1: **RED** — Create `UseCaseAbsenceDetectorTest.kt` with planted-violation cases:
  a file declaring `class PlaybackLoadUseCase` reports `UseCaseLayerProhibited`; a file declaring
  `package us.nineworlds.serenity.ui.usecase` reports it; a class named `UserSessionManager` in a
  presenter package reports `OrchestrationNamingHeuristic` as a warning. Each has a clean case
  (`expectClean()`): a repository class, a legitimately-named class in a non-presenter package.
  Verify RED — detector does not exist. ✗ RED
- [ ] Task 2.2: **GREEN** — Implement `UseCaseAbsenceDetector.kt` (UAST: class/object/interface
  name matching + package-directive check; name-heuristic check scoped to presenter packages;
  severities ERROR/WARNING as specified). Register both issues in the registry. Run
  `:lint-rules:test` — GREEN. ✓ GREEN
- [ ] Task 2.3: **GREEN (tracer relocated)** — Run `:serenity-app:lintDebug` and
  `:serenity-common:lint`, read both reports: zero findings expected on the current tree
  (self-proving tracer; a finding means the tree already violates — log and resolve). ✓
- [ ] Task 2.4: **REFACTOR** — Extract a shared name-pattern helper if duplicated with the
  SPEC-03/04 detectors.

### Verification
```bash
studio_gradle_build ":lint-rules:test"
studio_gradle_build ":serenity-app:lintDebug :serenity-common:lint"
```
Expected: detector tests green; both lint reports clean.

### [WAIT FOR APPROVAL]

---

## Phase 4: Promotion Rules Documentation — Triggers and Purity Contract

### Context
The ADR's Beck/Fowler consensus must survive to the executor who eventually promotes. The
documentation is driven RED→GREEN like any behavior.

### Tasks
- [ ] Task 4.1: **RED** — `studio_grep` the mvi package-info/README for the promotion phrases
  (`rule of three`, `two-adapter rule`, `pure Kotlin`, `androidx-free`, `runTest-tested`) — verify missing. ✗ RED
- [ ] Task 4.2: **GREEN** — Document the promotion triggers and promoted-use-case purity rules in
  the mvi package-info/README. ✓ GREEN
- [ ] Task 4.3: **REFACTOR** — No structural changes needed.

### Verification
```bash
studio_grep pattern "rule of three|two-adapter rule|pure Kotlin|androidx-free|runTest-tested" path serenity-common/src/main/kotlin/us/nineworlds/serenity/common/mvi
```
Expected: all phrases present.

### [WAIT FOR APPROVAL]

---

## Phase 5: Wiring & Integration — Absence Guard Gates the Default Suite

<!-- GREEN-ONLY: no new tests. -->

### Context
The absence guard must run in CI's default unit-test task.

### Tasks
- [ ] Task 5.1: **Baseline GREEN** — Full suite before change; record counts. ✓
- [ ] Task 5.2: **GREEN** — Confirm `:serenity-app:lintDebug` and `:serenity-common:lint` run
  the absence detectors and pass on the current tree (zero ERROR findings). ✓
- [ ] Task 5.3: **VERIFY** — `studio_grep pattern "class \\w*UseCase|interface \\w*UseCase" path serenity-app/src/main`
  — expected: empty. ✓

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest"
studio_gradle_build ":serenity-app:lintDebug :serenity-common:lint"
studio_grep pattern "class \\w*UseCase|interface \\w*UseCase" path serenity-app/src/main
```
Expected: suite green; both lint reports clean; grep empty.

### [WAIT FOR APPROVAL]

---

## Phase 6: Final Verification & Coverage

### Tasks
- [ ] Task 6.1: Run full suite (`serenity-common`, `serenity-app`) — zero failures
- [ ] Task 6.2: Run `serenity-app:assembleDebug` — working binary
- [ ] Task 6.3: Generate JaCoCo report; confirm no production coverage regression (no production changes in this spec)
- [ ] Task 6.4: Run TDD spec verification → `✅ ALL CHECKS PASSED`
- [ ] Task 6.5: Update `memory/phase_manifest.yml` — all phases `COMPLETED`

### Verification
```bash
studio_gradle_build "serenity-common:test serenity-app:testDebugUnitTest"
studio_gradle_build "serenity-app:assembleDebug"
studio_gradle_build ":lint-rules:test"
studio_gradle_build ":serenity-app:lintDebug :serenity-common:lint"
python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-05-promotion-triggered-use-cases.md
```

### [WAIT FOR APPROVAL]

---

## Final Deliverables
- `lint-rules/src/main/java/us/nineworlds/serenity/lint/UseCaseAbsenceDetector.kt` — NEW (issues: `UseCaseLayerProhibited` ERROR, `OrchestrationNamingHeuristic` WARNING)
- `PreferenceMigrationIssueRegistry` — extended with both issues
- `lint-rules/src/test/java/us/nineworlds/serenity/lint/UseCaseAbsenceDetectorTest.kt` — NEW (planted violations as permanent cases)
- mvi package-info/README — promotion triggers + purity rules documented
- `prompts/plans/viewmodel-as-presenter/memory/phase_manifest.yml` — updated

---

## TDD Behavior Inventory (Execution Order)

| # | Behavior | Phase |
|---|----------|-------|
| 1 | Zero UseCase types/packages in either module — lint `UseCaseLayerProhibited` (fixture in detector test) | 2 |
| 2 | Orchestration-shaped names flagged in presenter layer — lint `OrchestrationNamingHeuristic` (WARNING) | 2 |
| 3 | Lint runs over both real modules are the tracer (zero findings expected) | 2 |
| 4 | Promotion triggers and purity rules documented | 4 |
| 5 | Lint task gates CI for both modules (explicit invocation) | 5 (GREEN-only) |

---

## Discovery & Learning Log
- [x] Discovery 0.1 (AMENDMENT — pre-execution, 2026-12-30): Absence guards migrated from a
  fixture-driven JUnit scanner to lint detectors; see SPEC-02 Discovery 0.1 for the shared
  rationale. Two-tier severity per the panel: type/package declarations = ERROR (hard
  boundary), orchestration names = WARNING (weak proxy). Two-root coverage preserved via
  `com.android.lint` on the JVM module (wired in SPEC-02 Task 1.6).
- [ ] Discovery 1.1: Detector matches declarations only (not comments) to avoid false positives; confirm exclusions during Phase 2.
- [ ] Additional discoveries during execution will be recorded here with phase number and impact.

## Cleanup & Manual Actions (Human Required)
- [ ] Confirm no legitimate business-rule orchestration is currently inlined in a ViewModel that is one copy away from the rule-of-three trigger (log as future promotion candidate — do NOT extract now)
- [ ] Confirm CI runs the default `testDebugUnitTest` task
