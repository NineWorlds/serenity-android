# [SPEC] SPEC-05: Promotion-Triggered Use Cases (No Speculative Layer)

> ⚠️ TDD Spec — strict RED→GREEN→REFACTOR. Horizontal slicing is prohibited.
>
> 📋 Pre-Spec Behavior Planning Gate: approved 2026-12-29.
>
> ⚙️ Validation before every phase approval:
> `python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-05-promotion-triggered-use-cases.md`
> Expected: `✅ ALL CHECKS PASSED`.
> Depends on SPEC-04 (presenter rules fully enforced before the absence guard is added).

## Goal
- No dedicated use-case layer exists in any module — ViewModels compose repositories directly; repositories own business rules.
- Observable capability: an executable absence guard fails CI the moment a `UseCase` type appears without a documented promotion trigger; promotion rules are documented for the executor who eventually promotes.
- Existing suites that must stay green throughout: `serenity-app` and `serenity-common` full suites.

## Context
- **Current State:** zero `UseCase` types exist in migrated source roots; ViewModels compose repositories directly; repositories own business rules (e.g. D3 port-defaulting).
- **ADR:** `prompts/plans/adr/ADR-20261228-04-viewmodel-as-presenter-mvi-over-mvvm.md` (Extraction 5, P3; Alternatives Considered)
- **Constraints:**
  - MockK without annotations; AssertK; `runTest`
  - Promoted use cases (when a trigger fires later) must be pure Kotlin, `androidx`-free, `runTest`-tested — rules documented, not implemented now
  - No production code changes in this spec
- **Files:**
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract/UseCaseAbsenceTest.kt` (NEW)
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

## Phase 2: Tracer Bullet — No UseCase Types Exist Anywhere

### Context
Prove the absence scanner works against the conformant tree.

### Tasks
- [ ] Task 2.1: **RED** — Create `UseCaseAbsenceTest.kt` with exactly one test:
  `zero UseCase types or usecase packages exist in migrated source roots`
  Scan `serenity-app/src/main/kotlin/**` and `serenity-common/src/main/kotlin/**` for
  declarations matching `(class|interface|object)\s+\w*UseCase\w*` and package
  declarations `package\s+\S*\.usecase\b`. Assert zero matches. Expected GREEN on current tree
  (self-proving tracer; a RED means the tree already has a violation — log and resolve). ✓
- [ ] Task 2.2: **RED** — Add test: `ViewModels compose repositories directly — no forwarding orchestration classes`
  Scan for orchestration-shaped names (`Interactor`, `Orchestrator`, `*Manager`) in
  presenter-layer packages. Verify **GREEN with no additional code** (expected absent). ✓ (free)
- [ ] Task 2.3: **REFACTOR** — Extract `scanSourceRoots(predicate)` helper shared with SPEC-03/04 scanners if duplicated.

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest --tests us.nineworlds.serenity.ui.presentercontract.UseCaseAbsenceTest"
```
Expected: 2 tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 3: Guard Fixture — A Planted UseCase Must Fail the Absence Test

### Context
Fixture-driven RED proves the absence guard actually fires.

### Tasks
- [ ] Task 3.1: **RED** — Plant fixture: temporary `fixture/PlaybackLoadUseCase.kt` declaring
  `class PlaybackLoadUseCase(...)`. Run absence test — must **fail**. ✗ RED
- [ ] Task 3.2: **GREEN** — Delete the fixture. Absence test passes again. ✓ GREEN
- [ ] Task 3.3: **RED** — Plant second fixture: a `package us.nineworlds.serenity.ui.usecase`
  declaration in a temp file. Verify guard fails. Delete fixture — **GREEN with no additional code**. ✓
- [ ] Task 3.4: **REFACTOR** — Consolidate fixture plant/remove into one helper if repeated.

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest --tests us.nineworlds.serenity.ui.presentercontract.UseCaseAbsenceTest"
```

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
- [ ] Task 5.2: **GREEN** — Confirm `UseCaseAbsenceTest` runs in default `testDebugUnitTest` (no tag exclusion). ✓
- [ ] Task 5.3: **VERIFY** — `studio_grep pattern "class \\w*UseCase|interface \\w*UseCase" path serenity-app/src/main`
  — expected: empty. ✓

### Verification
```bash
studio_gradle_build "serenity-app:testDebugUnitTest"
studio_grep pattern "class \\w*UseCase|interface \\w*UseCase" path serenity-app/src/main
```
Expected: suite green including absence guard; grep empty.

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
studio_gradle_build "serenity-common:test serency-app:testDebugUnitTest"
studio_gradle_build "serenity-app:assembleDebug"
python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/viewmodel-as-presenter/SPEC-05-promotion-triggered-use-cases.md
```

### [WAIT FOR APPROVAL]

---

## Final Deliverables
- `serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/presentercontract/UseCaseAbsenceTest.kt` — NEW (tracer + orchestration scan + 2 guards)
- mvi package-info/README — promotion triggers + purity rules documented
- `prompts/plans/viewmodel-as-presenter/memory/phase_manifest.yml` — updated

---

## TDD Behavior Inventory (Execution Order)

| # | Behavior | Phase |
|---|----------|-------|
| 1 | Zero UseCase types/packages in migrated source roots (tracer) | 2 |
| 2 | No forwarding orchestration classes in presenter layer | 2 (free) |
| 3 | Guard fires: planted UseCase class fails the absence test | 3 |
| 4 | Guard fires: planted usecase package fails the absence test | 3 |
| 5 | Promotion triggers and purity rules documented | 4 |
| 6 | Absence guard gates the default CI suite | 5 (GREEN-only) |

---

## Discovery & Learning Log
- [ ] Discovery 1.1: Scanner matches declarations only (not comments) to avoid false positives; confirm exclusions during Phase 2.
- [ ] Additional discoveries during execution will be recorded here with phase number and impact.

## Cleanup & Manual Actions (Human Required)
- [ ] Confirm no legitimate business-rule orchestration is currently inlined in a ViewModel that is one copy away from the rule-of-three trigger (log as future promotion candidate — do NOT extract now)
- [ ] Confirm CI runs the default `testDebugUnitTest` task
