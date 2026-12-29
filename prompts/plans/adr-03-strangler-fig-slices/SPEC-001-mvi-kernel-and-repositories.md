# [SPEC-001] MVI Kernel & Repositories — Phase 1 Gates

<!-- ============================================================
  TDD TASK SPEC — strict RED→GREEN→REFACTOR
  Generated from: prompts/plans/adr-03-strangler-fig-slices/PLAN.md (SPEC-001 row)
  ADR: prompts/plans/adr/ADR-20261228-03-strangler-fig-vertical-slice-migration.md
  PRD: todo/migrate-to-compose-prd.md §D3, §D4, §7 Phase 1
  ============================================================ -->

> **⚠️ TDD Spec — Activate TDD Skill If Present**
> `Activate Skill: tdd` → read `.agents/skills/tdd/SKILL.md` if available.
> All phases follow strict RED→GREEN→REFACTOR. Horizontal slicing is **prohibited**.
>
> **⚙️ Spec Validation (run before requesting approval):**
> ```bash
> python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/adr-03-strangler-fig-slices/SPEC-001-mvi-kernel-and-repositories.md
> ```
> Expected: `✅ ALL CHECKS PASSED`.

## Goal
- Land the MVI kernel (`MviPresenter`, `StateDelegate`/`StateDelegateImpl`) in `:serenity-common` before any feature slice begins.
- Land `ServerRepository` (Candidate A′: discovery StateFlow + `refresh(): Result` + `isDiscovering`) and `PreferencesRepository` (typed `ServerConnection`, DataStore) in `domain/repository/`.
- Resolve G2: draw the pure-core boundary (which logic stays free of `androidx.*` imports) with a structure test enforcing it.
- Existing suites must remain green at recorded baseline throughout (zero-regression, ADR-03 R-017).

## Context
- **Current State:** Legacy app mixes Moxy MVP, EventBus server plumbing, and the `StringPreference` triad. No MVI kernel exists; repositories live as concrete classes coupled to Android.
- **ADR:** `prompts/plans/adr/ADR-20261228-03-strangler-fig-vertical-slice-migration.md` §Extraction Details 1; PRD §D3 (Candidate A′ accepted), §D4 (preferred-server ownership), §9 G1/G2.
- **Constraints:**
  - Kernel types live in `us.nineworlds.serenity.common.mvi` (ADR-02 module fold already landed this root).
  - `ServerRepository` hides `EmbyServerDiscover` and the EventBus bridge behind the interface; UI never sees protocol types.
  - Port defaults `"8096"`/`"32400"` are domain rules inside `PreferencesRepository`, not UI logic.
  - MockK without annotations; AssertK; Turbine; `runTest(UnconfinedTestDispatcher())`.
  - No mocking of domain data classes or classes you own without I/O.

---

> ### 📖 ADR Reference Policy — MANDATORY
> When in doubt, READ THE ADR FIRST (plus PRD §D3/§D4/§7 Phase 1 and `prompts/agents/serenity_mvi.md`, the canonical MVI reference). Do not infer type names or signatures — use the exact ones stated there.

> ### 🔧 Tooling Constraints — MANDATORY (@prompts/agents/TOOLING_CONSTRAINTS.md)
> These requirements bind every executor of this spec. Violations are spec failures, not style choices.
> 1. **Tool Hierarchy (strict order):** Internal native agent tools → domain-specific build tools → MCP/standardized interfaces → filesystem APIs → **terminal/shell as ABSOLUTE last resort.**
> 2. **Terminal justification required:** Before ANY shell command, state: "I have attempted [Tool A, Tool B] and they were unable to resolve this. I am now proceeding to shell execution as a last resort."
> 3. **Dedicated tools over shell (hard mapping):**
>    - Search file contents → `grep` tool (never `bash grep`/`rg`)
>    - Locate files by name/glob → `find`/`find_files` tool (never `bash find`/`fd`)
>    - Read a known file path → `read_file` tool (never `cat`/`head`/`tail`)
>    - Write/overwrite files → `write_file` (never `echo`/`tee`/heredoc)
>    - In-place edits → `edit_file` (never `sed`/`awk`)
>    - List directories → `list_files`/`find` tool (never `ls` via shell)
>    - Build/test execution → `studio_gradle_build` (never `./gradlew` via shell)
>    - Deploy to device → `studio_deploy` (never `adb install`)
>    - Trace symbol usage → `studio_find_usages` (never text-search alone)
>    - Resolve build/test task names → build-system project model (`studio_get_test_task_for_artifact`, `studio_get_assemble_task_for_artifact`), never from naming convention
> 4. **Directory creation:** No shell `mkdir` — use `write_file` with a `.gitkeep` placeholder.
> 5. **No delete/move via shell:** Write to the new destination, log the old path in "Cleanup & Manual Actions".
> 6. **Context economy:** Lazy discovery — pull metadata before loading full file contents; do not bulk-read via generic search.
> 7. **Verification commands in specs** must be sourced from the build system's project model, never invented from memory or naming convention.
> 8. **Impact analysis** must use semantic usage search + build consumer mapping before proposing cross-module changes.
> 9. **Static analysis before structural refactoring:** run analyzer on a file before proposing structural changes to it.
> 10. **Batched self-checks only:** shell one-liners are acceptable ONLY for verifying counts/line totals over files written in the current session; any search for new project information uses dedicated tools.

---

## Standards Compliance
- [ ] **Testing**: MockK (no annotations), `clearAllMocks()` in `@AfterEach`, `runTest`, Turbine, AssertK
- [ ] **TDD Skill**: Activated before execution; Hard Rules enforced throughout
- [ ] **Vertical TDD**: One behavior RED→GREEN before the next test is written
- [ ] **No Relaxed Mocks**: explicit stubs only
- [ ] **Memory**: `memory/spec001_manifest.md` initialized; discovery log maintained

## Impact Surface
- **Dependencies:** None — kernel types are leaf modules; nothing existing consumes them yet.
- **Consumers:** SPEC-002…004 slice ViewModels; `SerenityModule` Toothpick bindings (Phase N-1 wiring only).
- **Test Suites at Risk:** None (all-new types); legacy suites must stay green at baseline.

## Risk & Rollback
- **Potential Risks:** G2 boundary drawn too wide forces `androidx.*` into `:serenity-common`; `Channel(BUFFERED)` backpressure semantics need a test.
- **Rollback Strategy:** All phases add new files only until Phase N-1 (DI wiring), which is `git revert`-able independently.

---

## Phase 1: Discovery & Setup

### Tasks
- [ ] Task 1.1: Initialize `memory/phase_manifest.yml` from `prompts/templates/phase_manifest.yml` (pre-seeded by spec author; executor refreshes at kickoff). The `memory/spec001_manifest.md` markdown log from the ADR-01 precedent remains in use for baseline evidence and G2 memo references — the two are complementary.
- [ ] Task 1.2: Verify test dependencies in `serenity-common/build.gradle.kts`: `mockk`, `assertk`, `turbine`, `kotlinx-coroutines-test`
- [ ] Task 1.3: Confirm test package dir exists: `serenity-common/src/test/kotlin/us/nineworlds/serenity/common/mvi/`
- [ ] Task 1.4: Confirm target test files do NOT exist (clean slate): `StateDelegateImplTest.kt`, `MviPresenterContractTest.kt`, `ServerRepositoryContractTest.kt`, `PreferencesRepositoryContractTest.kt`
- [ ] Task 1.5: Run baseline suite; record passing count in `memory/spec001_manifest.md`
- [ ] Task 1.6: G2 resolution memo in `memory/g2_boundary.md`: enumerate what stays `androidx.*`-free (`mvi/` package: all four kernel types), what may import Android (repositories may import DataStore types), and the enforcement mechanism (structure test).
- [ ] Task 1.7: **OTHER** — `java/` → `kotlin/` source-tree consolidation (PRD §7 gating note: early Phase 1 step, precedes all moves — NOT deferred to Phase 5). Consolidate `serenity-common/src/main/java` → `src/main/kotlin` declarations; sweep other modules for stragglers. Baseline suite stays green.
- [ ] Task 1.8: **OTHER** — §11.2 staleness-map updates (same-PR rule): `framework-toothpick` skill (binding examples → repositories/trackers per D2), `architecture-core` skill (add StateFlow-repo + MVI-kernel data-flow vocabulary), `feature_package_structure.puml` regenerated to the D5 activity-first tree.

### Verification
```bash
grep -r "mockk\|assertk\|turbine\|coroutines-test" serenity-common/build.gradle.kts
ls serenity-common/src/test/kotlin/us/nineworlds/serenity/common/mvi/ 2>&1  # expected: NOT FOUND or empty
python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/adr-03-strangler-fig-slices/SPEC-001-mvi-kernel-and-repositories.md
```
Expected: dependencies confirmed; test files absent; `✅ ALL CHECKS PASSED`.

### [WAIT FOR APPROVAL]

---

## Phase 1b: TvTheme & Atomic Components (PRD §7 Phase-1 UI groundwork)

### Context
PRD §7 requires TvTheme and core atomic components (Cards, Badges, Indicators) to exist before any slice screen renders. Small TDD cycle; no kernel coupling.

### Tasks
- [ ] Task 1.9: **RED** — `TvThemeTest.kt`: theme-snapshot check asserting `TvTheme` (tv.material3) provides the Compose TV color/typography/shape scheme. Verify **RED** (no TvTheme exists). ✗
- [ ] Task 1.10: **GREEN** — Create `TvTheme` composable (androidx.tv.material3 `MaterialTheme` wrapper with dark TV palette, per PRD §7 Phase 1 "TvTheme setup with androidx.tv.material3"). Verify **GREEN**. ✓
- [ ] Task 1.11: **GREEN** — Core atomic components (PRD §7 Phase 1 "Core atomic components: Cards, Badges, Indicators"): `TvBadge`, `TvProgressIndicator`, `SerenityCompactCard` composables with tv.material3 primitives; Compose UI snapshot tests each. ✓
- [ ] Task 1.12: **REFACTOR** — Confirm atomic components import only tv.material3 + `TvTheme` (no app-screen dependencies).

### Verification
```bash
./gradlew :serenity-common:test --tests "*TvTheme*" --tests "*Atoms*"
```

### [WAIT FOR APPROVAL]

---

## Phase 2: Tracer Bullet — StateDelegateImpl Initial State

### Context
Prove the kernel compiles and state wiring works with the smallest possible surface: one `StateDelegateImpl` fact. This is the root of every later slice ViewModel.

### Tasks
- [ ] Task 2.1: **RED** — Create `StateDelegateImplTest.kt` with exactly one test:
  `constructed with initialState, currentState returns that state`
  Construct `StateDelegateImpl(TestState(initial = "a"))`. Assert `currentState.initial == "a"`.
  Confirm **compile failure** — class does not exist. ✗ RED
- [ ] Task 2.2: **GREEN** — Create `mvi/MviViewState.kt` (marker interface), `mvi/MviEffect.kt` (marker), `mvi/StateDelegate.kt` (interface per serenity_mvi.md: `state`, `effect`, `currentState`, `updateState(transform)`, `emitEffect(effect)`), and `mvi/StateDelegateImpl.kt` with only `currentState` working (fields exist, transform/emit throw `TODO()` if touched — no, use minimal real bodies but no assertions exercise them yet). ✓ GREEN
- [ ] Task 2.3: **RED** → **GREEN (free)** — Add test: `state StateFlow emits initialState to a collector`
  Turbine: `state.test { assertThat(awaitItem().initial).isEqualTo("a") }`. Verify GREEN with **no additional production code**. ✓
- [ ] Task 2.4: **REFACTOR** — Confirm package `us.nineworlds.serenity.common.mvi`; marker interfaces have no members; `StateDelegateImpl` constructor takes `initialState` positionally only.

### Verification
```bash
./gradlew :serenity-common:test --tests "us.nineworlds.serenity.common.mvi.StateDelegateImplTest"
```
Expected: 2 tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 3: StateDelegate State Transitions

### Context
Drive `updateState` semantics: transform application, immutability of exposed StateFlow, sequential updates. These are the behaviors every slice ViewModel relies on.

### Tasks
- [ ] Task 3.1: **RED** — Add test: `updateState applies transform to currentState`
  `delegate.updateState { it.copy(initial = "b") }`; assert `currentState.initial == "b"`. Verify **RED** (TODO body). ✗
- [ ] Task 3.2: **GREEN** — Fill `updateState` body: `_state.update(transform)`. Verify **GREEN**. ✓
- [ ] Task 3.3: **RED** — Add test: `updateState exposes new value to StateFlow subscribers`
  Turbine: `state.test { skipItems(1); delegate.updateState { it.copy(initial = "c") }; assertThat(awaitItem().initial).isEqualTo("c") }`. Verify **GREEN with no additional code**. ✓ (free)
- [ ] Task 3.4: **RED** — Add test: `updateState preserves prior fields not touched by transform`
  Two-field `TestState`; transform only `initial`; assert other field unchanged. Verify **GREEN with no additional code**. ✓ (free)
- [ ] Task 3.5: **REFACTOR** — No structural changes needed.

### Verification
```bash
./gradlew :serenity-common:test --tests "us.nineworlds.serenity.common.mvi.StateDelegateImplTest"
```
Expected: 5 tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 4: StateDelegate Effect Emission

### Context
`effect` is a single-fire side-effect channel (`Channel(BUFFERED)` → `receiveAsFlow()`). Behaviors: emit before subscribe buffers; subscriber receives exactly one emission per `emitEffect`; no replay on re-subscribe.

### Tasks
- [ ] Task 4.1: **RED** — Add test: `emitEffect delivers effect to subscriber`
  `delegate.emitEffect(TestEffect.Navigate)`; collect `effect` via Turbine; assert item. Verify **RED** (TODO body). ✗
- [ ] Task 4.2: **GREEN** — Fill `emitEffect` body: `_effect.trySend(effect)` with `Channel(E) (Channel.BUFFERED)` backing field and `receiveAsFlow()` exposure. Verify **GREEN**. ✓
- [ ] Task 4.3: **RED** — Add test: `emitEffect before subscription buffers and delivers on subscribe`
  Emit first, subscribe after; assert the buffered effect is received. Verify **GREEN with no additional code**. ✓ (free — BUFFERED semantics)
- [ ] Task 4.4: **RED** — Add test: `effect does not replay to a second subscriber`
  Two sequential subscriptions; assert second receives no item (times out / no emission within a tick). Verify **GREEN with no additional code**. ✓ (free)
- [ ] Task 4.5: **REFACTOR** — No structural changes needed.

### Verification
```bash
./gradlew :serenity-common:test --tests "us.nineworlds.serenity.common.mvi.StateDelegateImplTest"
```
Expected: 9 tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 5: MviPresenter Contract + StateDelegate Composition

### Context
`MviPresenter<I, VS, E>` is the generic contract (`state`, `effect`, `processIntent`). Prove a feature presenter can compose `StateDelegate` via `by stateDelegate` delegation — the composition-over-inheritance rule (serenity_mvi.md rule 2, no base presenter classes).

### Tasks
- [ ] Task 5.1: **RED** — Create `MviPresenterContractTest.kt` with one test:
  `feature ViewModel implementing MviPresenter via StateDelegate delegation exposes state and processes an intent`
  Define `TestFeatureContract` (sealed `Intent`/`State`/`Effect`, `State` as data class with a counter field). Write `TestFeaturePresenter : MviPresenter<TestIntent, TestState, TestEffect>` composing `StateDelegateImpl(TestState())`. Call `processIntent(TestIntent.Increment)`; assert `currentState.counter == 1`. Verify **compile failure** — `MviPresenter` interface does not exist. ✗ RED
- [ ] Task 5.2: **GREEN** — Create `mvi/MviIntent.kt`, `mvi/MviPresenter.kt` exactly per serenity_mvi.md signatures. Verify **GREEN**. ✓
- [ ] Task 5.3: **RED** — Add test: `effect flow from composed presenter is the delegated channel`
  Emit an effect inside `processIntent`; collect `effect`; assert received. Verify **GREEN with no additional code**. ✓ (free — delegation)
- [ ] Task 5.4: **REFACTOR** — Confirm `TestFeaturePresenter` uses `by stateDelegate` composition, not inheritance; no `BasePresenter` exists anywhere in the test sources.

### Verification
```bash
./gradlew :serenity-common:test --tests "us.nineworlds.serenity.common.mvi.MviPresenterContractTest"
```
Expected: 2 tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 6: ServerRepository Contract (Candidate A′)

### Context
Pure interface contract tests: the seam hides `EmbyServerDiscover` and EventBus bridging. Three members only: `servers`, `isDiscovering`, `refresh()`. This phase defines the interface and its contract expectations; the impl (bridging `:emby-lib`) lands in Phase N-1 wiring with a real faked source.

### Tasks
- [ ] Task 6.1: **RED** — Create `ServerRepositoryContractTest.kt` with one test:
  `refresh() success updates servers StateFlow and stops isDiscovering`
  MockK `fakedDiscovery` (boundary mock: hides `:emby-lib` protocol types). Implement `ServerRepositoryImpl` minimal. Verify **compile failure** — interface absent. ✗ RED
- [ ] Task 6.2: **GREEN** — Create `domain/repository/ServerRepository.kt` interface per PRD §D3 A′:
  `val servers: StateFlow<List<EmbyServer>>`, `val isDiscovering: StateFlow<Boolean>`, `suspend fun refresh(): Result<Unit>` (Result type per ADR-05 contract; confirm exact generic at implementation against ADR-05). Verify **GREEN**. ✓
- [ ] Task 6.3: **RED** — Add test: `refresh() failure updates servers to empty and stops isDiscovering`
  Faked discovery returning error. Verify **GREEN with no additional code** if impl already handles Result.fold. ✓
- [ ] Task 6.4: **RED** — Add test: `isDiscovering toggles true during refresh() and false after`
  Turbine on `isDiscovering`. Verify **GREEN with no additional code**. ✓ (free)
- [ ] Task 6.5: **REFACTOR** — Confirm `ServerRepositoryImpl` imports zero `androidx.*` (G2 boundary holds at repository ring).

### Verification
```bash
./gradlew :serenity-common:test --tests "us.nineworlds.serenity.common.domain.repository.ServerRepositoryContractTest"
```
Expected: 3 tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 7: PreferencesRepository Contract (ServerConnection + Port Rules)

### Context
Typed `ServerConnection(clientType, ipAddress, port)` replaces the `StringPreference` triad. Port defaults `"8096"`/`"32400"` are domain rules inside the repository. Preferred-server ownership per PRD §D4. G1 scoping decision recorded here; impl uses DataStore.

### Tasks
- [ ] Task 7.1: **RED** — Create `PreferencesRepositoryContractTest.kt` with one test:
  `serverConnection returns default port for known client type`
  Given no stored preference, `serverConnection.first()` yields `ServerConnection(clientType = Emby, port = "8096")`. Verify **compile failure**. ✗ RED
- [ ] Task 7.2: **GREEN** — Create `domain/model/ServerConnection.kt` (data class) and `domain/repository/PreferencesRepository.kt` interface: `val serverConnection: Flow<ServerConnection>`, `suspend fun saveServerConnection(connection: ServerConnection)`, preferred-server accessor per §D4. Verify **GREEN**. ✓
- [ ] Task 7.3: **RED** — Add test: `saveServerConnection then serverConnection round-trips`
  Save then read; assert equality. Verify **GREEN with no additional code** if impl stores on write. ✓
- [ ] Task 7.4: **RED** — Add test: `port defaults differ per client type ("8096" Emby, "32400" Plex)`
  Both client types asserted. Verify **GREEN with no additional code** if defaults live in repository. ✓
- [ ] Task 7.5: **REFACTOR** — Extract `private fun defaultPort(clientType)` if defaulting logic appears in 2+ branches; otherwise inline. Confirm G1 scoping decision recorded in `memory/spec001_manifest.md`.

### Verification
```bash
./gradlew :serenity-common:test --tests "us.nineworlds.serenity.common.domain.repository.PreferencesRepositoryContractTest"
```
Expected: 4 tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 8: Guard Conditions — G2 Structure Enforcement

### Context
G2's enforcement is itself a behavior: a structure test that fails the build if kernel packages import `androidx.*`. This is the "illegal operation" phase for the kernel ring.

### Tasks
- [ ] Task 8.1: **RED** — Add structure test: `kernel package imports no androidx classes`
  Scan `us.nineworlds.serenity.common.mvi` sources for `import androidx.` — assert none. Verify **RED** if any violation exists today (expect none; if red, the ADR-02 fold left a stray import — fix in 8.2). ✗
- [ ] Task 8.2: **GREEN** — If red: remove the stray import / move the type. Verify **GREEN**. ✓
- [ ] Task 8.3: **RED** — Add second guard: `domain.repository interfaces import no toothpick annotations`
  Assert no `toothpick.` imports in repository interface files. Verify **RED**, then **GREEN** with no additional production code (interfaces are annotation-free by construction). ✓
- [ ] Task 8.4: **REFACTOR** — No structural changes needed.

### Verification
```bash
./gradlew :serenity-common:test --tests "us.nineworlds.serenity.common.mvi.*"
```
Expected: all kernel tests pass including structure guards.

### [WAIT FOR APPROVAL]

---

## Phase 9: Wiring & Integration — DI Bindings (GREEN-ONLY)

### Context
Kernel + repository contracts fully tested. Wire Toothpick bindings so slices can consume them. No new tests; existing suites are the regression harness.

### Tasks
- [ ] Task 9.1: **Baseline GREEN** — Full `:serenity-common` suite before touching bindings; record count in `memory/spec001_manifest.md`. ✓
- [ ] Task 9.2: **GREEN** — Add Toothpick `@Provides` into the app-scope module: `ServerRepository` → `ServerRepositoryImpl`, `PreferencesRepository` → `PreferencesRepositoryImpl`. Bind **only** interfaces — never `StateDelegateImpl` (it is composed, not injected) and never presenter interfaces (ADR-03 R-010). Run full suite — GREEN. ✓
- [ ] Task 9.3: **VERIFY** — Zero presenter-interface Toothpick bindings:
  ```bash
  grep -rn "Contract.Presenter" --include="*.kt" serenity-app/src/main/kotlin | grep -i "bind\|provide"
  ```
  Expected: empty output. ✓
- [ ] Task 9.4: **GREEN** — Confirm `:serenity-common` API surface exposes only `mvi/` + `domain/` packages (no leakage of impl classes into public API). Run full app build — GREEN. ✓

### Verification
```bash
./gradlew :serenity-common:test
./gradlew :serenity-app:compileDebugKotlin
grep -rn "Contract.Presenter" --include="*.kt" serenity-app/src/main/kotlin | grep -i "bind\|provide"   # expected: empty
```
Expected: all green; grep empty.

### [WAIT FOR APPROVAL]

---

## Phase 10: Documentation & Diagram Update

### Context
The ADR-02/PRD package tree now gains `mvi/` + `domain/` rings in `:serenity-common`.
Docs must match the tree in the same PR (§11.3 same-PR rule; ADR-01 R-x feature_package_structure rule).

### Tasks
- [ ] Task 10.1: **OTHER** — Update `feature_package_structure.puml` to include `us.nineworlds.serenity.common.mvi` kernel ring and `domain/{repository,model}` rings; commit in this phase.
- [ ] Task 10.2: **OTHER** — Update `prompts/agents/serenity_mvi.md` if any signature drifted during implementation (expected: none; verify only).
- [ ] Task 10.3: **OTHER** — Record G2 boundary in `memory/g2_boundary.md` and reference from `memory/spec001_manifest.md`.

### Verification
```bash
grep -n "serenity.common.mvi" docs/feature_package_structure.puml   # expected: non-empty
```

### [WAIT FOR APPROVAL]

---

## Phase 11: Final Verification & Coverage

### Tasks
- [ ] Task 11.1: Full test suite for `:serenity-common` — zero failures
- [ ] Task 11.2: Full app test suite — zero failures, count == baseline (R-017 zero-regression)
- [ ] Task 11.3: JaCoCo report: `./gradlew :serenity-common:jacocoTestReport`
- [ ] Task 11.4: Instruction coverage `StateDelegateImpl.kt` ≥ 80%
- [ ] Task 11.5: Instruction coverage `ServerRepositoryImpl.kt` / `PreferencesRepositoryImpl.kt` ≥ 80%
- [ ] Task 11.6: `python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/adr-03-strangler-fig-slices/SPEC-001-mvi-kernel-and-repositories.md` → `✅ ALL CHECKS PASSED`
- [ ] Task 11.7: Update `memory/spec001_manifest.md` — all phases COMPLETED; artifacts listed; G2 boundary memo referenced

### Verification
```bash
./gradlew :serenity-common:test
./gradlew :serenity-common:jacocoTestReport
python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/adr-03-strangler-fig-slices/SPEC-001-mvi-kernel-and-repositories.md
```

### [WAIT FOR APPROVAL]

---

## Final Deliverables
- `serenity-common/src/main/kotlin/us/nineworlds/serenity/common/mvi/` — `MviViewState.kt`, `MviIntent.kt`, `MviEffect.kt`, `MviPresenter.kt`, `StateDelegate.kt`, `StateDelegateImpl.kt`
- `serenity-common/src/main/kotlin/us/nineworlds/serenity/common/domain/repository/` — `ServerRepository.kt`, `PreferencesRepository.kt` + impls
- `serenity-common/src/main/kotlin/us/nineworlds/serenity/common/domain/model/ServerConnection.kt`
- `serenity-common/src/test/kotlin/us/nineworlds/serenity/common/mvi/` — `StateDelegateImplTest.kt`, `MviPresenterContractTest.kt`, `ServerRepositoryContractTest.kt`, `PreferencesRepositoryContractTest.kt` (~19 behaviors)
- `TvTheme.kt` + `ui/atoms/` atomic components (`TvBadge`, `TvProgressIndicator`, `SerenityCompactCard`) with snapshot tests
- `java/` → `kotlin/` consolidation across modules (PRD §7 early-Phase-1 gate)
- `memory/spec001_manifest.md`, `memory/g2_boundary.md`

## TDD Behavior Inventory (Execution Order)

All 19 behaviors driven in strict vertical-slice order. Do NOT write behavior N+1 until N is GREEN.

| # | Behavior | Phase |
|---|----------|-------|
| 1 | `StateDelegateImpl.currentState` returns constructor state (tracer bullet) | 2 |
| 2 | `state` StateFlow emits initialState to collector (free) | 2 |
| 3 | `updateState` applies transform to currentState | 3 |
| 4 | `updateState` exposes new value to StateFlow subscribers (free) | 3 |
| 5 | `updateState` preserves untouched fields (free) | 3 |
| 6 | `emitEffect` delivers effect to subscriber | 4 |
| 7 | `emitEffect` before subscription buffers and delivers on subscribe (free) | 4 |
| 8 | `effect` does not replay to second subscriber (free) | 4 |
| 9 | Composed presenter exposes `state`/`effect`/`processIntent` via delegation (tracer) | 5 |
| 10 | Effect from composed presenter flows through delegated channel (free) | 5 |
| 11 | `refresh()` success updates `servers` + stops `isDiscovering` (tracer) | 6 |
| 12 | `refresh()` failure yields empty servers + stopped discovery (free) | 6 |
| 13 | `isDiscovering` toggles during `refresh()` (free) | 6 |
| 14 | Default port for known client type (tracer) | 7 |
| 15 | `saveServerConnection` → `serverConnection` round-trip (free) | 7 |
| 16 | Port defaults differ per client type ("8096"/"32400") (free) | 7 |
| 17 | Kernel package imports no `androidx.*` (G2 structure guard) | 8 |
| 18 | Repository interfaces import no Toothpick annotations (guard, free) | 8 |
| 19 | TvTheme scheme provided (theme-snapshot tracer, Phase 1b) | 1b |
| 20 | Atomic components render in snapshot tests (free ×3) | 1b |
| 21 | Full-suite green at baseline after wiring (regression harness, Phase 9/10) | 9–10 |

## Discovery & Learning Log
- [ ] Discovery 1.1: `prompts/templates/phase_manifest.yml` does not exist in this repo; ADR-01 precedent (`memory/spec001_manifest.md` markdown) substituted — recorded here.
- [ ] Discovery 1.2: `Result` generic for `refresh()` must be confirmed against ADR-05's Result contract at implementation time (interface may be `Result<Unit>` or a domain `Result` type).
- [ ] Additional discoveries during execution recorded with phase number and impact.

## Cleanup & Manual Actions (Human Required)
- [ ] Verify DataStore Preferences coexistence with legacy SharedPreferences is acceptable for read-only migration (G1 open item — recorded, not blocking kernel).
- [ ] Confirm `EmbyServer` domain model naming after PRD §D3 type-note resolution during implementation.
- [ ] Confirm G7 (Emby vs Jellyfin adapter selection mechanism) remains deferred to integration time.

---

<!-- ============================================================
  TDD SKILL HARD RULES — embedded for executor reference
  ============================================================
  1. NEVER write all tests upfront — horizontal slicing prohibited
  2. NEVER mock internal collaborators — only at system boundaries
     (`:emby-lib` discovery, DataStore, external SDKs)
  3. NEVER test private methods — public interfaces only
  4. NEVER refactor while RED — GREEN first
  5. NEVER skip compile checks — compile after each green
  6. NEVER use nested/inner test classes for different behaviors
  7. NEVER verify implementation details — observable behavior only
  8. NEVER use @MockK annotations — mockk<T>() only
  9. NEVER use relaxed = true — explicit stubs only
  10. NEVER skip the Wiring-phase baseline GREEN check
  ============================================================ -->
