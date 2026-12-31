# [SPEC-001] Sealed Connection State — PreferencesRepository Contract Migration

<!-- ============================================================
  TDD TASK SPEC — strict RED→GREEN→REFACTOR
  Generated from: prompts/plans/adr/discovery/ADR-20261228-05-stateflow-repositories-and-result-contract-to-spec-plan.md (Spec 1)
  Covers ADR requirements: R-004, R-006, R-008 (memory/adr_requirements.yml)
  ============================================================ -->

## Goal
- Replace the default-valued `Flow<ServerConnection>` surface of
  `PreferencesRepository` with a sealed `ServerConnectionState`
  (`None`, `Connected(ServerConnection)`) exposed as a `StateFlow`, plus a
  `setServerConnection` write path — eliminating the empty-IP "default lie"
  entirely.

## Context
- **Current State:** `PreferencesRepository`
  (`serenity-common/src/main/kotlin/us/nineworlds/serenity/common/domain/repository/PreferencesRepository.kt`)
  exposes `val serverConnection: Flow<ServerConnection>` and
  `suspend fun saveServerConnection(connection: ServerConnection)`. Both
  implementations (`PreferencesRepositoryImpl`, `SharedPrefsPreferencesRepository`)
  seed a default `ServerConnection(ClientType.Emby, ipAddress = "", port = "8096")`.
  Call sites: `ServerSelectionViewModel`, `TvManualServerSettingsViewModel`,
  `ServerSelectionComposeActivity` (which guards with
  `saved.ipAddress.isNotBlank()`).
- **Constraints:** `:serenity-common` stays pure Kotlin (zero `androidx.*`); port
  defaults (`"8096"` Emby, `"32400"` Plex) remain a domain rule inside the
  repository mapping, never UI logic; no null-typed or default-valued connection
  exposure — `None` is the only unset representation (ADR alternatives
  `isConfigured` flags and `ServerConnection?` flows are rejected).
- **Files:**
  - `serenity-common/src/main/kotlin/us/nineworlds/serenity/common/domain/model/ServerConnectionState.kt` (new)
  - `serenity-common/src/main/kotlin/us/nineworlds/serenity/common/domain/repository/PreferencesRepository.kt`
  - `serenity-common/src/main/kotlin/us/nineworlds/serenity/common/domain/repository/PreferencesRepositoryImpl.kt`
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/core/repository/SharedPrefsPreferencesRepository.kt`
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/serverselection/ServerSelectionViewModel.kt`
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/serverselection/ServerSelectionState.kt`
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/tvsettings/TvManualServerSettingsViewModel.kt`
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/activity/ServerSelectionComposeActivity.kt`

## Standards
- TDD hard rules: MockK without annotations (explicit `mockk()` initialization,
  no `relaxed = true` per TESTING.md), AssertK,
  Turbine for flows, `runTest(UnconfinedTestDispatcher())`.
- One breaking interface change, fully closed inside this spec: new contract +
  all call sites migrated + old surface (`serverConnection`,
  `saveServerConnection`) deleted — never a coexistence window.
- Working binary green (`:serenity-app` assemble + full test suite) before each
  `[WAIT FOR APPROVAL]` gate is lifted.

## TDD Behavior Inventory

| # | Behavior | Phase | Test |
|---|----------|-------|------|
| B1 | Initial connection state is `ServerConnectionState.None` — no default-valued `ServerConnection` is ever exposed | 2 | `PreferencesRepositoryImplTest` (Turbine) |
| B2 | `setServerConnection(Connected(...))` transitions state to `Connected` with exact values | 2 | `PreferencesRepositoryImplTest` (Turbine) |
| B3 | Blank-port connection resolves port by `clientType` inside the repository (`"8096"` / `"32400"`) | 2 | `PreferencesRepositoryImplTest` |
| B4 | SharedPrefs impl satisfies the same contract (read/persist through the sealed state) | 3 | `SharedPrefsPreferencesRepositoryTest` |
| B5 | `ServerSelectionState.Ready.savedConnection` is derived from the sealed state without null-guards in the ViewModel | 3 | `ServerSelectionContractTest` |
| B6 | Manual server entry produces a first-class `Connected(ServerConnection)` — not a synthetic map entry | 3 | `TvManualServerSettingsContractTest` |

---

## Phase 1: Discovery & Setup

- [ ] Task 1.1: Initialize `memory/phase_manifest.yml` for this spec (status IN_PROGRESS, phase 1 tasks logged).
- [ ] Task 1.2: Verify test dependencies are already on the classpath for `:serenity-common` (kotlinx-coroutines-test, Turbine, AssertK, MockK) — no new dependencies expected in this spec.
- [ ] Task 1.3: Confirm target file locations exist; create `serenity-common/src/main/kotlin/us/nineworlds/serenity/common/domain/model/` entry point only when Phase 2 begins.
- [ ] Task 1.4: File-absent check — confirm `ServerConnectionState.kt` does not exist yet and no production reference to `ServerConnectionState` exists.
- [ ] Task 1.5: Baseline run — execute `:serenity-common:test` and `:serenity-app:testDebugUnitTest` and record pass/fail counts in `memory/phase_manifest.yml`.

### [WAIT FOR APPROVAL]

---

## Phase 2: Sealed Connection State Contract

### Context
The ADR mandates the exact variant set: `None` and `Connected(ServerConnection)`.
Today the in-memory impl seeds a default-valued connection — the "default lie"
this spec deletes. Port defaulting stays inside the repository mapping
(`"8096"` for Emby, `"32400"` for Plex), asserted by tests, never moved to UI.

- [ ] Task 2.1: **RED** — Add `PreferencesRepositoryImplTest`: initial emission is `ServerConnectionState.None` (Turbine, `runTest(UnconfinedTestDispatcher())`). Compile fails against the current `Flow<ServerConnection>` surface. Verify RED.
- [ ] Task 2.2: **GREEN** — Introduce `sealed interface ServerConnectionState` with exactly `data object None` and `data class Connected(val connection: ServerConnection)` in `domain/model/`; change `PreferencesRepository` to `val serverConnectionState: StateFlow<ServerConnectionState>` + `suspend fun setServerConnection(state: ServerConnectionState)`; reimplement `PreferencesRepositoryImpl` seeded with `None`. Verify GREEN.
- [ ] Task 2.3: **RED** — Extend tests: `setServerConnection(Connected(...))` transitions the flow to `Connected` with exact values; a connection with blank port resolves the port by `clientType` inside the repository (`"8096"` Emby / `"32400"` Plex) — the literals never appear in UI code. Verify RED.
- [ ] Task 2.4: **GREEN** — Implement the write path in `PreferencesRepositoryImpl`: store the resolved `Connected` state; keep port-defaulting as a private domain rule in the repository mapping. Verify GREEN.
- [ ] Task 2.5: **REFACTOR** — Hoist the duplicated `defaultPort(clientType)` helper into one shared internal location inside `:serenity-common` so both implementations reuse it; no behavior change, suite re-run stays green.

### [WAIT FOR APPROVAL]

---

## Phase 3: Call-Site Wiring & Legacy Surface Removal

### Context
Strangler rule: the old surface is removed in the same spec that introduces the
new one. The regression harness is the existing suite (`ServerSelectionContractTest`,
`TvManualServerSettingsContractTest`, `SharedPrefsPreferencesRepositoryTest`).
This phase is GREEN-only — no new RED cycles.

- [ ] Task 3.1: Migrate `SharedPrefsPreferencesRepository` to the sealed contract: seed from legacy keys into `Connected(...)` when present, `None` otherwise; persist via `setServerConnection`. Existing tests updated to the new surface; suite green.
- [ ] Task 3.2: Migrate `ServerSelectionViewModel` + `ServerSelectionState`: `combine` on `serverConnectionState`; map `None` → `savedConnection = null` in `Ready` and `Connected` → typed value — deriving `savedConnection` from the sealed state without null-guards in the ViewModel body. Suite green.
- [ ] Task 3.3: Migrate `TvManualServerSettingsViewModel` and `ServerSelectionComposeActivity`: the Activity's `saved.ipAddress.isNotBlank()` guard becomes a `when (state)` on `ServerConnectionState`; manual entry emits `Connected(ServerConnection(...))` as a first-class connection, not a synthetic map entry. Suite green.
- [ ] Task 3.4: Delete the old surface (`serverConnection`, `saveServerConnection`) from the interface and both implementations; grep confirms zero production references remain; full `:serenity-common` + `:serenity-app` suites green.
- [ ] Task 3.5: Cross-check remaining ADR-05 ambient-global surface: the legacy `ForMediaServers` map mutation, EventBus bridge, and `Handler.postDelayed(5000L)` hack are owned by ADR-03 SPEC-005 fig removal — confirm their planned deletion there (no duplication in this spec), and confirm nothing in this spec's changes extends their lifetime.

### [WAIT FOR APPROVAL]

---

## Phase 4: Documentation & Diagram Updates

- [ ] Task 4.1: Update `prompts/agents/serenity_mvi.md` repository section with the sealed `ServerConnectionState` contract and its `None`/`Connected` semantics.
- [ ] Task 4.2: Update the ADR-05 spec-plan `memory/phase_manifest.yml` (spec status, test counts, lessons).
- [ ] Task 4.3: Update any repository/sequence `.puml` diagrams referencing the old `serverConnection` flow surface.

### [WAIT FOR APPROVAL]

---

## Phase 5: Final Verification & Coverage

- [ ] Task 5.1: Full suite run — `:serenity-common:test`, `:serenity-app:testDebugUnitTest`; record counts in `memory/phase_manifest.yml`.
- [ ] Task 5.2: Purity guard — grep `:serenity-common` for `androidx.` / Moxy imports: zero matches.
- [ ] Task 5.3: UI-literal guard — grep `serenity-app` UI/presenter sources for `"8096"`/`"32400"`: zero matches (port-defaulting lives only in the repository mapping).
- [ ] Task 5.4: Default-lie guard — grep for `ServerConnection(` default seeds with empty `ipAddress` in production code: zero matches.
- [ ] Task 5.5: Coverage check on changed `:serenity-common` sources meets the project's JaCoCo threshold; run `git status` — only intended files changed.
- [ ] Task 5.6: `code-reviewer` skill pass (ADR mandatory) — Golden Standards gate on the repository seam before this spec's merge.

### [WAIT FOR APPROVAL]
