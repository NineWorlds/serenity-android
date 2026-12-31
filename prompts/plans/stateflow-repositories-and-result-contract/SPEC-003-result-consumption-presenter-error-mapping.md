# [SPEC-003] Result Consumption — Presenter Error Mapping

<!-- ============================================================
  TDD TASK SPEC — strict RED→GREEN→REFACTOR
  Generated from: prompts/plans/adr/discovery/ADR-20261228-05-stateflow-repositories-and-result-contract-to-spec-plan.md (Spec 3)
  Covers ADR requirements: R-001, R-005, R-006, R-009 (memory/adr_requirements.yml)
  ============================================================ -->

## Goal
- Close the D8 fold of ADR-05: presenters map discovery `Result.Error` into an
  observable MVI error state with a working `Retry` recovery path, and
  `CancellationException` is rethrown — never swallowed — at the presenter
  coroutine boundary. The `Result` contract itself already exists in
  `:serenity-common` (`us.nineworlds.serenity.common.repository.Result`) and
  must remain presentation-free.

## Context
- **Current State:** `ServerRepositoryImpl.refresh()` already returns
  `Result<Unit>` (`Result.Error` → `_servers.value = emptyList()`), and
  `EmbyServerDiscoveryAdapter` already wraps discovery failures into
  `Result.Error(ex)`. But `ServerSelectionViewModel` collapses every emission
  into `ServerSelectionState.Ready` — a discovery failure today surfaces as a
  silent empty-list Ready with no error indication and no distinction between
  "still discovering" and "failed".
- **Constraints:** `Result` stays pure Kotlin in `:serenity-common` — zero Moxy /
  presentation imports (review-enforced per ADR Consequences; guard grep makes
  it structural); `catch (e: CancellationException) { throw e }` applies only at
  the presenter coroutine boundary — never in repositories; `ServerRepository`
  surface (`servers`, `isDiscovering`, `suspend refresh(): Result<Unit>`,
  app-scoped singleton with constructor-injected `CoroutineScope` via
  `ServerRepositoryImpl(discovery)`) is unchanged by this spec.
- **Files:**
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/serverselection/ServerSelectionState.kt`
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/serverselection/ServerSelectionViewModel.kt`
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/ui/serverselection/ServerSelectionContractTest.kt`
  - `serenity-common/src/main/kotlin/us/nineworlds/serenity/common/repository/Result.kt` (purity guard only — no source change expected)

## Standards
- TDD hard rules: MockK without annotations (explicit `mockk()` initialization,
  no `relaxed = true` per TESTING.md), AssertK,
  Turbine, `runTest(UnconfinedTestDispatcher())`; mock only at system
  boundaries (`ServerRepository` / `PreferencesRepository` fakes in presenter
  contract tests).
- No interface changes — pure presenter-layer behavior addition; the existing
  `ServerSelectionContractTest` is the regression harness and the in-memory
  implementations from SPEC-001 keep the whole thing JVM-pure.

## TDD Behavior Inventory

| # | Behavior | Phase | Test |
|---|----------|-------|------|
| B1 | Discovery `Result.Error` surfaces an error state (not a silent empty-list `Ready`) | 2 | `ServerSelectionContractTest` |
| B2 | `Retry` after error re-enters discovery and clears the error on success | 2 | `ServerSelectionContractTest` |
| B3 | `CancellationException` thrown inside the presenter scope is rethrown, not converted into an error state | 2 | `ServerSelectionContractTest` |
| B4 | `Result.Error` from a failing `ServerDiscovery` port reaches the presenter through the repository without presentation types crossing the ring | 3 | `ServerRepositoryImplTest` + purity grep |
| B5 | `:serenity-common` `Result.kt` contains zero presentation imports | 4 | Guard grep |
| B6 | `ServerRepository` surface unchanged: `servers`/`isDiscovering` StateFlows, `refresh(): Result<Unit>`, app-scoped singleton with constructor-injected `CoroutineScope`; `isDiscovering` stays `false` through the error path so Retry can re-enter | 2 | `ServerRepositoryImplTest` (regression, asserted inside the error-state cycle) |

---

## Phase 1: Discovery & Setup

- [ ] Task 1.1: Initialize `memory/phase_manifest.yml` for this spec (status IN_PROGRESS, phase 1 tasks logged).
- [ ] Task 1.2: Verify presenter test dependencies (`kotlinx-coroutines-test`, Turbine, AssertK, MockK) are on the `:serenity-app` test classpath — no new dependencies expected.
- [ ] Task 1.3: Confirm the error-state target location in `ServerSelectionState.kt`; no new files needed in this spec.
- [ ] Task 1.4: File-absent check — confirm no error variant exists yet in `ServerSelectionState` and no `CancellationException` handling exists in `ServerSelectionViewModel`.
- [ ] Task 1.5: Baseline run — `:serenity-app:testDebugUnitTest` + `:serenity-common:test`; record pass/fail counts in `memory/phase_manifest.yml`.

### [WAIT FOR APPROVAL]

---

## Phase 2: Error State & Cancellation Semantics

### Context
The presenter is the only place where `Result` translates into MVI types. A
discovery failure must be observable state (with `Retry` recovering into
discovery), and cancellation must always propagate — swallowing it breaks
structured concurrency and leaks coroutines.

- [ ] Task 2.1: **RED** — In `ServerSelectionContractTest`, fake `ServerRepository.refresh()` returning `Result.Error(Exception("discovery down"))`; assert the collected state surfaces an error state (not `Ready(emptyList())`). Fails — no error variant exists. Verify RED.
- [ ] Task 2.2: **GREEN** — Add the error variant to `ServerSelectionState` and map `Result.Error` from the repository flow/refresh into it in `ServerSelectionViewModel`; keep `Ready` semantics for the success path. Verify GREEN.
- [ ] Task 2.3: **RED** — Add tests: after the error state, `Retry` re-invokes discovery (fake now succeeds) and the state returns to the ready/discovering flow with the error cleared. Verify RED.
- [ ] Task 2.4: **GREEN** — Wire `Retry` handling to clear the error state and re-enter discovery. Verify GREEN.
- [ ] Task 2.5: **RED** — Add test: a `CancellationException` thrown inside the presenter's coroutine is rethrown to the caller — never converted into the error state. Verify RED.
- [ ] Task 2.6: **GREEN** — Wrap the presenter's collection/launch boundary with `catch (e: CancellationException) { throw e }` semantics so cancellation propagates while real failures map to the error state. Verify GREEN.
- [ ] Task 2.7: **REFACTOR** — Extract the `Result` → state mapping into a single private function in the ViewModel; re-run the contract suite, stays green.

### [WAIT FOR APPROVAL]

---

## Phase 3: Tracer Bullet — Error From the Real Discovery Port

### Context
End-to-end tracer: prove a failure originating in the `ServerDiscovery` seam
(`EmbyServerDiscoveryAdapter` wrapping `EmbyServerDiscover`) traverses
repository → presenter unchanged, with no presentation types crossing the
`:serenity-common` ring.

- [ ] Task 3.1: **RED** — Extend `ServerRepositoryImplTest`: a `ServerDiscovery` fake that throws surfaces as `refresh() == Result.Error` with the servers list emptied, and the presenter contract maps it to the error state (repository → presenter path asserted together). Verify RED for the presenter half only.
- [ ] Task 3.2: **GREEN** — Close the gap found by the tracer (expected: none beyond the already-green repository path — if green immediately, mark and record). Verify GREEN.
- [ ] Task 3.3: **REFACTOR** — Consolidate any duplicated fake/discovery test scaffolding between repository and presenter tests; suite stays green.

### [WAIT FOR APPROVAL]

---

## Phase 4: Wiring & Regression (Green-Only)

### Context
No new tests — the existing suites plus the new error-state tests are the
regression harness.

- [ ] Task 4.1: Full suite run (`:serenity-app:testDebugUnitTest`, `:serenity-common:test`); all green, counts recorded.
- [ ] Task 4.2: Purity grep — `us.nineworlds.serenity.common.repository.Result.kt` contains zero `androidx.*` / Moxy / presentation imports (structural enforcement of the review-enforced purity rule).
- [ ] Task 4.3: Boundary grep — `catch (e: CancellationException)` appears only at the presenter boundary, never inside `:serenity-common` repositories.

### [WAIT FOR APPROVAL]

---

## Phase 5: Documentation & Diagram Updates

- [ ] Task 5.1: Update `prompts/agents/serenity_mvi.md`: Result → State/Effect mapping pattern, presenter-only `CancellationException` rethrow rule.
- [ ] Task 5.2: Update the ADR-05 spec-plan `memory/phase_manifest.yml` (spec status, test counts, lessons).
- [ ] Task 5.3: Update the MVI data-flow `.puml` diagram showing the error path (discovery failure → `Result.Error` → error state → Retry).

### [WAIT FOR APPROVAL]

---

## Phase 6: Final Verification & Coverage

- [ ] Task 6.1: Full suite run — all affected modules; record counts in `memory/phase_manifest.yml`.
- [ ] Task 6.2: Guard greps — presentation imports absent from `:serenity-common`; `CancellationException` handling confined to the presenter boundary; error-state variant present.
- [ ] Task 6.3: Coverage check on the changed presenter sources meets the JaCoCo threshold; run `git status` — only intended files changed.
- [ ] Task 6.4: `code-reviewer` skill pass (ADR mandatory) — Golden Standards gate on the presenter seam before this spec's merge.

### [WAIT FOR APPROVAL]
