# [SPEC-002] DataStore Persistence & SharedPreferencesMigration

<!-- ============================================================
  TDD TASK SPEC — strict RED→GREEN→REFACTOR
  Generated from: prompts/plans/adr/discovery/ADR-20261228-05-stateflow-repositories-and-result-contract-to-spec-plan.md (Spec 2)
  Covers ADR requirements: R-002, R-003, R-007, R-009 (memory/adr_requirements.yml)
  ============================================================ -->

## Goal
- Replace `SharedPrefsPreferencesRepository` with a DataStore-backed
  implementation of the Spec-001 sealed contract, persisted in a dedicated
  `server_connection.preferences_pb` file, migrated from legacy
  `SharedPreferences` keys via the official `SharedPreferencesMigration`
  (wired through `produceMigrations`, lazy on first read) — then delete the
  SharedPrefs implementation and its binding.

## Context
- **Current State:** After SPEC-001,
  `PreferencesRepository` exposes `serverConnectionState: StateFlow<ServerConnectionState>`
  + `setServerConnection`. The active production implementation is
  `SharedPrefsPreferencesRepository`
  (`serenity-app/src/main/kotlin/us/nineworlds/serenity/core/repository/SharedPrefsPreferencesRepository.kt`),
  bound in `SerenityModule` via
  `bind(PreferencesRepository.class).to(SharedPrefsPreferencesRepository.class).singleton()`.
  Legacy keys: `server`, `serverport`, `serverclient`.
- **Constraints:** DataStore operations live entirely in the wiring-layer `data/`
  adapter — composables and presenters never touch DataStore; one app-scoped
  singleton (multiple DataStore instances on the same file throw
  `IllegalStateException`); the migration is the official
  `SharedPreferencesMigration` path — manual dual-write coexistence is rejected
  (ADR alternative); `:serenity-common` stays free of `androidx.datastore`
  imports; existing users' connections survive the upgrade with zero regression.
- **Files:**
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/data/DataStorePreferencesRepository.kt` (new)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/core/repository/SharedPrefsPreferencesRepository.kt` (deleted)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/injection/modules/SerenityModule.java`
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/data/DataStorePreferencesRepositoryTest.kt` (new, Robolectric)
  - `serenity-app/build.gradle.kts` (add `androidx.datastore:datastore-preferences` if not present)

## Standards
- TDD hard rules: MockK without annotations (explicit `mockk()` initialization,
  no `relaxed = true` per TESTING.md), AssertK,
  Turbine, `runTest(UnconfinedTestDispatcher())`.
- Framework-as-subject: the DataStore adapter's file/migration behavior is
  exercised under Robolectric with a legacy-keys fixture — not mocked. Repository
  logic in `:serenity-common` stays pure-JVM `runTest` over faked ports (MockK,
  no annotations); the Result mapping into presenter state is covered by
  presenter contract tests per the ADR testing strategy.
- The interface does not change in this spec; only the backing implementation
  and its binding swap. The swap is the gate, not an intermediate step.

## TDD Behavior Inventory

| # | Behavior | Phase | Test |
|---|----------|-------|------|
| B1 | Fresh install (no legacy prefs): first read emits `ServerConnectionState.None` | 2 | `DataStorePreferencesRepositoryTest` (Robolectric + Turbine) |
| B2 | Legacy-keys fixture (`server`/`serverport`/`serverclient` set): first read emits `Connected(...)` with migrated values | 2 | `DataStorePreferencesRepositoryTest` |
| B3 | Legacy keys deleted after migration; second read stays migrated | 2 | `DataStorePreferencesRepositoryTest` |
| B4 | `setServerConnection(Connected(...))` persists and re-reads across repository instances sharing the same file | 2 | `DataStorePreferencesRepositoryTest` |
| B5 | Blank port resolves by client type on the persistence path too | 2 | `DataStorePreferencesRepositoryTest` |
| B6 | Zero `androidx.datastore` imports in `:serenity-common`; SharedPrefs impl gone from sources and binding | 4 | Guard greps (Final Verification shared) |

---

## Phase 1: Discovery & Setup

- [ ] Task 1.1: Initialize `memory/phase_manifest.yml` for this spec (status IN_PROGRESS, phase 1 tasks logged).
- [ ] Task 1.2: Check `:serenity-app` dependencies for `androidx.datastore:datastore-preferences`; record the version decision (latest stable per version catalog) if the dependency must be added.
- [ ] Task 1.3: Confirm target directories exist (`serenity-app/src/main/kotlin/us/nineworlds/serenity/data/`, `serenity-app/src/test/kotlin/us/nineworlds/serenity/data/`) — create only when Phase 2 begins.
- [ ] Task 1.4: File-absent check — confirm `DataStorePreferencesRepository.kt` and its test do not exist; confirm `SharedPrefsPreferencesRepository` is the currently bound implementation.
- [ ] Task 1.5: Baseline run — `:serenity-app:testDebugUnitTest`; record pass/fail counts in `memory/phase_manifest.yml`.

### [WAIT FOR APPROVAL]

---

## Phase 2: DataStore Adapter — Persistence Contract Behavior

### Context
The migration is the regression-critical behavior: existing users' saved
connections must round-trip from the legacy key triad into
`ServerConnectionState.Connected` through the official
`SharedPreferencesMigration` machinery, wired via `produceMigrations` so the
read is lazy on first access and legacy keys are deleted by the migration
itself — no dual-write, no hand-rolled fallback.

- [ ] Task 2.1: **RED** — Add `DataStorePreferencesRepositoryTest` (Robolectric): fresh install, first read of `serverConnectionState` emits `None` (Turbine inside `runTest`). Compilation fails — class does not exist. Verify RED.
- [ ] Task 2.2: **GREEN** — Create `DataStorePreferencesRepository` in the wiring `data/` package implementing the sealed contract over `server_connection.preferences_pb` (Preference DataStore, `produceMigrations` + `SharedPreferencesMigration` from the app's `SharedPreferences`), seeded to emit `None` on empty state. Verify GREEN.
- [ ] Task 2.3: **RED** — Add legacy-keys fixture test: a `SharedPreferences` containing `server`/`serverport`/`serverclient` migrates on first read into `Connected(ServerConnection(...))` with the persisted values. Verify RED.
- [ ] Task 2.4: **GREEN** — Implement the `produceMigrations` mapping (legacy keys `server`/`serverport`/`serverclient` → `Connected`, blank port resolved by client type) so the fixture passes. Verify GREEN.
- [ ] Task 2.5: **RED** — Add persistence tests: after `setServerConnection(Connected(...))`, a second repository instance over the same file emits the saved `Connected` state; legacy keys are deleted post-migration (second read stays migrated, keys absent from SharedPreferences). Verify RED.
- [ ] Task 2.6: **GREEN** — Implement the write path (serialize `ServerConnectionState` into Preferences DataStore, dedupe instances via app-scoped singleton to avoid the per-file `IllegalStateException`). Verify GREEN.
- [ ] Task 2.7: **REFACTOR** — Extract the shared legacy-key → state mapping into one testable mapper function alongside the adapter; re-run suite, stays green.

### [WAIT FOR APPROVAL]

---

## Phase 3: Tracer Bullet — End-to-End Binding Swap

### Context
Tracer bullet proving the full path end-to-end in production wiring: bind the
DataStore implementation in `SerenityModule`, exercise through the existing
Compose host flow.

- [ ] Task 3.1: **RED** — Wire the binding swap expectation: update the `SerenityModule` binding reference in the test source set (module smoke test asserting `PreferencesRepository` resolves to the DataStore implementation). Verify RED.
- [ ] Task 3.2: **GREEN** — Rebind `PreferencesRepository` to `DataStorePreferencesRepository` as an app-scoped singleton; module smoke test passes. Verify GREEN.
- [ ] Task 3.3: **REFACTOR** — Confirm no other production reference to `SharedPrefsPreferencesRepository` remains; suite re-run stays green.

### [WAIT FOR APPROVAL]

---

## Phase 4: Legacy Removal & Wiring Regression (Green-Only)

### Context
Regression harness: the full existing suite plus the new Robolectric tests. No
new RED cycles here — this phase deletes the old implementation and re-locks
the ring.

- [ ] Task 4.1: Delete `SharedPrefsPreferencesRepository` and its test source file; confirm zero source references remain (grep).
- [ ] Task 4.2: Full suite run (`:serenity-app:testDebugUnitTest`, `:serenity-common:test`); all green, counts recorded.
- [ ] Task 4.3: Purity guard — grep `:serenity-common` for `androidx.datastore`: zero matches (DataStore confined to the wiring adapter).

### [WAIT FOR APPROVAL]

---

## Phase 5: Documentation & Diagram Updates

- [ ] Task 5.1: Update `prompts/agents/serenity_mvi.md` persistence notes: DataStore-backed preferences, per-topic file, official migration path.
- [ ] Task 5.2: Update the ADR-05 spec-plan `memory/phase_manifest.yml` (spec status, test counts, lessons).
- [ ] Task 5.3: Update the preferences/data-layer `.puml` diagram to show the DataStore adapter and the deleted SharedPrefs path.

### [WAIT FOR APPROVAL]

---

## Phase 6: Final Verification & Coverage

- [ ] Task 6.1: Full suite run — all modules affected; record counts in `memory/phase_manifest.yml`.
- [ ] Task 6.2: Zero-regression recap — the legacy-fixture migration test is green, proving the zero-regression criterion (existing users' connections survive upgrade).
- [ ] Task 6.3: Guard greps — `SharedPrefsPreferencesRepository` absent from sources; `androidx.datastore` absent from `:serenity-common`; dual-write patterns absent (single source of truth).
- [ ] Task 6.4: Coverage check on the new adapter meets the JaCoCo threshold; run `git status` — only intended files changed.
- [ ] Task 6.5: `code-reviewer` skill pass (ADR mandatory) — Golden Standards gate on the persistence/migration seam before this spec's merge.

### [WAIT FOR APPROVAL]
