# ADR-20261228-05-stateflow-repositories-and-result-contract → Spec Plan

**Source ADR:** `prompts/plans/adr/ADR-20261228-05-stateflow-repositories-and-result-contract.md`
**Constraint:** The `Result` contract and the sealed `ServerConnectionState` must stay
pure Kotlin in `:serenity-common` — zero `androidx.*` / Moxy / presentation
dependencies at every step; the working binary (app assemble + full test suite)
must be green at every spec close, and the connection contract must never expose
a null-typed or default-valued `ServerConnection` again.
**Pattern:** Strangler-fig interface migration (introduce + wire + remove in one
spec) over an already-established repository seam, followed by a
DataStore-backed persistence swap with an official one-shot migration.

---

## Core Principle

Much of ADR-05's Extraction 1–4 surface **already exists** on disk — landed early
via ADR-03's SPEC-001/002 slices:

- `ServerRepository` (`servers: StateFlow<List<EmbyServer>>`,
  `isDiscovering: StateFlow<Boolean>`, `suspend fun refresh(): Result<Unit>`) with
  `ServerRepositoryImpl` — **exists**, satisfies Extraction 1.
- `ServerDiscovery` seam + `EmbyServerDiscoveryAdapter` in the wiring layer —
  **exists**.
- `ServerConnection(clientType, ipAddress, port)` required-params data class in
  `domain/model/` — **exists**, satisfies the type half of Extraction 4.
- `Result` sealed contract (`Success`/`Error`) in
  `us.nineworlds.serenity.common.repository` — **exists**; the P2 work is its
  *consumption contract* (presenter mapping), not its existence.

Therefore this plan decomposes the **delta** the ADR still requires, not the
already-shipped whole. The governing principle: each spec closes one coherent
seam change — the binary stays green, `:serenity-common` stays pure, and at the
end of the plan the legacy `StringPreference` triad read path and the
"default-valued connection lie" are gone with no coexistence window left open.

The three deltas, in dependency order:

1. **Connection state contract** — ADR §4 (Extraction 4): sealed
   `ServerConnectionState` (`None`, `Connected(ServerConnection)`) and the
   connection-shaped `PreferencesRepository` surface
   (`serverConnectionState: StateFlow<ServerConnectionState>`,
   `suspend fun setServerConnection(...)`). Today's
   `PreferencesRepository` exposes `Flow<ServerConnection>` (non-null,
   default-valued, empty-IP initial) — exactly the "default lies" and
   "nullable/default" alternatives the ADR explicitly rejected. This is a
   breaking interface change: introduce + wire + remove old surface **in one
   spec**.
2. **DataStore persistence + migration** — ADR §2 + §3 (Extractions 2–3):
   replace `SharedPrefsPreferencesRepository` with a DataStore-backed
   implementation on the dedicated `server_connection.preferences_pb` file,
   wired via official `SharedPreferencesMigration` (`produceMigrations`, lazy
   first read, legacy keys deleted by the migration machinery). Per G1, the
   DataStore adapter lives in the wiring layer; framework-as-subject testing
   under Robolectric.
3. **Result consumption contract** — ADR §5 (Extraction 5, P2): presenters map
   `Result.Error` into MVI `State`/`Effect`;
   `catch (e: CancellationException) { throw e }` only at the presenter
   coroutine boundary; the "Manual" server becomes a first-class
   `ServerConnection` (already true through `TvManualServerSettingsViewModel`
   — verified by contract tests, not re-decided).

---

## Spec Breakdown

## Spec 1 — Sealed Connection State: PreferencesRepository Contract Migration

**ADR Phases / Sections:** §Extraction Details §4 (Sealed `ServerConnectionState`
+ required-params `ServerConnection`); §Consequences ("Typed connection state
reaching ViewModels without null-guards").
**Exit Criterion:** `PreferencesRepository` exposes
`serverConnectionState: StateFlow<ServerConnectionState>` and
`suspend fun setServerConnection(state)`; the sealed type has exactly the
variants `None` and `Connected(ServerConnection)`; zero production references
to the old `serverConnection`/`saveServerConnection` surface remain; full test
suite green.

### Rule
One breaking interface change, fully closed inside this spec: new contract +
all call sites migrated + old surface deleted — never a coexistence window.

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| New sealed `ServerConnectionState` (`None`, `Connected`) in `:serenity-common/domain/model/` | The ADR names the exact variant set; the state space must exist before the interface that exposes it |
| `PreferencesRepository` interface change to `StateFlow<ServerConnectionState>` + `setServerConnection` | Breaking change isolated to one spec with a focused TDD cycle |
| `PreferencesRepositoryImpl` + `SharedPrefsPreferencesRepository` reimplementation against the new contract | Both implementations must satisfy the same contract; the in-memory impl's default-valued `MutableStateFlow(ServerConnection(...))` init is deleted here |
| Call-site migration: `ServerSelectionViewModel`, `TvManualServerSettingsViewModel`, `ServerSelectionComposeActivity` | Strangler rule — wiring in the same spec; the Activity's `saved.ipAddress.isNotBlank()` null-guard-style check becomes `when (state)` |
| Port-defaulting (`"8096"`/`"32400"`) stays inside the repository mapping | ADR: domain rule inside the repository, never UI logic — must be asserted by tests, not moved |

### Why It Is Safe
The seam is small (one interface, three call sites, two implementations — all
verified on disk). Rollback boundary is the single spec commit; the old surface
is deleted only after every migrated site compiles and the suite is green.
`ServerConnection` itself is untouched, so no downstream type changes ripple.

### TDD Anchors
- Initial connection state emits `ServerConnectionState.None` (Turbine) — no
  default-valued `ServerConnection` is ever exposed
- `setServerConnection(Connected(...))` transitions state to
  `Connected` with the exact connection values
- Setting a blank-port connection resolves the port by `clientType`
  (`Emby → "8096"`, `Plex → "32400"`) inside the repository
- Port-defaulting is repository-internal: UI layer contains no
  `"8096"`/`"32400"` literals (guard grep)
- `ServerSelectionState.Ready.savedConnection` types flow from the sealed state
  without null-guards in the ViewModel
- The "Manual" server entry produces a first-class `Connected(ServerConnection)`
  — not a synthetic map entry

---

## Spec 2 — DataStore Persistence & SharedPreferencesMigration

**ADR Phases / Sections:** §Extraction Details §2 (PreferencesRepository —
DataStore, per-topic file, app-scoped singleton); §3 (Migration — official
`SharedPreferencesMigration`, `produceMigrations`, lazy, legacy keys deleted).
**Exit Criterion:** `PreferencesRepository` is backed by a DataStore
implementation on the dedicated `server_connection.preferences_pb` file with
`SharedPreferencesMigration` wired via `produceMigrations` (lazy first read);
legacy keys (`server`, `serverport`, `serverclient`) are consumed and deleted by
the migration; a Robolectric test proves legacy preferences round-trip into
`ServerConnectionState.Connected`; `SharedPrefsPreferencesRepository` and its
binding are removed.

### Rule
DataStore operations live entirely in the `data/` wiring adapter — composables
and presenters never touch DataStore — and the migration is the official
`SharedPreferencesMigration` path, never a hand-rolled dual-write.

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| `DataStorePreferencesRepository` (wiring layer) implementing the Spec 1 contract over `server_connection.preferences_pb` | Per-topic DataStore file is a G1 seam-placement rule; multiple DataStore instances per file throw — one app-scoped singleton |
| `SharedPreferencesMigration` via `produceMigrations`, lazy on first read, legacy keys deleted by the machinery | Official path per ADR §3; hand-rolled dual-write was explicitly rejected |
| Robolectric migration test with a legacy-keys fixture | Framework-as-subject per ADR-04 testing matrix; the migration is the regression-critical behaviour |
| Delete `SharedPrefsPreferencesRepository` + Toothpick binding; bind the DataStore impl in `SerenityModule` | Ring enforcement last: the swap is the gate, not an intermediate step |
| `:serenity-common` purity check | DataStore (`androidx.*`) must never leak into the contract ring |

### Why It Is Safe
The interface does not change in this spec — only the backing implementation.
The Robolectric fixture proves existing users' connections survive the upgrade
(the ADR's zero-regression criterion); rollback is reverting the binding swap.

### TDD Anchors
- Fresh install (no legacy prefs): first read emits `ServerConnectionState.None`
- Legacy fixture (`server`/`serverport`/`serverclient` set): first read emits
  `Connected(ServerConnection(...))` with the migrated values
- Legacy keys are deleted after migration completes (second read stays migrated,
  keys absent from SharedPreferences)
- `saveServerConnection`/`setServerConnection` persists and re-reads across
  repository instances sharing the same file
- Blank port resolves by client type on the persistence path too
- Zero `androidx.datastore` imports in `:serenity-common` (guard grep)

---

## Spec 3 — Result Consumption: Presenter Error Mapping

**ADR Phases / Sections:** §Extraction Details §5 (Result contract on
network-facing repositories — the D8 fold); §Testing Strategy ("`Result` mapping
into presenter state covered by presenter contract tests").
**Exit Criterion:** `ServerSelectionViewModel` maps discovery `Result.Error`
into an observable error `ServerSelectionState` (with `Retry` recovering into
discovery), `CancellationException` is rethrown — never swallowed — at the
presenter boundary, and `:serenity-common`'s `Result` file contains zero
presentation imports; full suite green.

### Rule
`Result` stays presentation-free in `:serenity-common`; error translation to
MVI types happens only inside presenters, and cancellation always propagates.

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| Error `ServerSelectionState` variant driven by `refresh(): Result.Error` | The contract exists; its consumption in the presenter is the missing half (D8) |
| `CancellationException { throw it }` at the presenter coroutine boundary | ADR-specified presenter-only rule; needs a test proving rethrow |
| Purity guard on `Result.kt` in `:serenity-common` | Review-enforced per ADR Consequences; a guard test/grep makes it structural |
| Retry path maps `Result.Success` back to the ready/discovering states | Error and recovery are one behaviour pair — same phase |

### Why It Is Safe
No interface changes — pure presenter-layer behaviour addition. Existing
`ServerSelectionContractTest` is the regression harness; the in-memory
implementations from Spec 1 keep the whole thing JVM-pure and fast.

### TDD Anchors
- Discovery error surfaces an error state containing the failure (not a silent
  empty-list `Ready`)
- `Retry` after error re-enters discovery and clears the error on success
- A thrown `CancellationException` inside the presenter scope is rethrown, not
  converted into an error state
- `Result.Error` produced by a failing `ServerDiscovery` port reaches the
  presenter through the repository without presentation types crossing the ring

---

## Dependency Chain

```
Spec 1 ──► Spec 2 ──► Spec 3
(sealed       (DataStore     (presenter
 contract      impl +         error
 + wiring)     migration)     mapping)
```

Spec 2 implements the Spec 1 contract over DataStore; Spec 3 builds error
mapping on the stabilized contract. No spec is parallelizable — each one
tightens the same seam.

## Non-Negotiable Rules Across All Specs

1. **Baseline GREEN first** — Phase 1 of every spec runs the full test suite
   before any production change; record counts in the spec's
   `memory/phase_manifest.yml`.
2. **Strangler seam closed per spec** — introduce + wire + remove old surface
   within one spec (Spec 1: old `PreferencesRepository` surface; Spec 2:
   `SharedPrefsPreferencesRepository`; Spec 3: no removal, behaviour only).
3. **`:serenity-common` purity** — zero `androidx.*`, Moxy, or presentation
   imports in the contract ring at every spec close (grep-gated).
4. **Port-defaulting lives in the repository** — `"8096"`/`"32400"` literals
   never appear in UI/presenter code.
5. **No null-typed or default-valued connection exposure** — `None` state is
   the only "unset" representation; empty-IP default `ServerConnection` is
   deleted, never re-created.
6. **TDD hard rules** — MockK without annotations, no `relaxed = true`,
   AssertK, Turbine for flows, `runTest(UnconfinedTestDispatcher())`, strict
   vertical slices, mock only at system boundaries (DataStore file I/O under
   Robolectric is framework-as-subject, not mocked).
7. **Working binary at every close** — `:serenity-app` compiles and the full
   suite is green before any spec's `[WAIT FOR APPROVAL]` is lifted.
8. **Determinism gate** — the `adr_requirements.yml` manifest is produced by
   `extract_adr_requirements.py` (Phase 1.5), and every generated spec passes
   `verify_tdd_spec.py` before user review, with `verify_adr_coverage.py`
   exiting 0 across the set.
