# ADR-20261228-05-stateflow-repositories-and-result-contract

> PRD counterpart: `todo/migrate-to-compose-prd.md` §D3 + §D8 (PRD §10 maps these to
> "ADR-3" and folds D8 here). Execution order: 5 — resolved by the G1 grilling
> session (2026-12-28). Companion ADRs: ADR-20261228-01 (package architecture),
> ADR-20261228-03 (strangler-fig slices), ADR-20261228-04 (ViewModel-as-Presenter).

## Status
Proposed (G1 resolved)

## Context
Server discovery and connection state today flow through ambient globals: `EventBus`
plus a `SerenityApplication`-held `ConcurrentHashMap` mutated by both the application
and UI (`servers["Manual"] = server`), plus a `Handler.postDelayed(5000L)` hack
because discovery completion is unobservable. Connection state is three named
`StringPreference`s (`"server"`, `"serverport"`, client type) with port-defaulting
rules living in the UI layer. Errors from network-facing code have no uniform
contract. D3 decided the replacement shape; G1 resolved scoping, migration, and the
connection state space.

## Analysis Findings
| Metric | Value |
|--------|-------|
| File(s) | `SerenityApplication` server map, EventBus `ServerChannel`, `StringPreference` triad, UI-layer port-defaulting code |
| Signals | Ambient mutable global state; unobservable discovery completion; connection identity spread across three string preferences; heterogeneous error handling |

**Key issues:** shared state with no single source of truth; the 5-second timer hack
exists because completion is unobservable; port rules in UI; no error contract at
the repository seam.

## Extractions (prioritized)
| # | Title | Dep. Category | Priority | Why This Order |
|---|-------|---------------|----------|----------------|
| 1 | `ServerRepository` — minimal discovery interface (Candidate A′) | In-process | P1 | Kills EventBus, the map, and the timer at the interface level |
| 2 | `PreferencesRepository` — connection-only, app-scoped singleton | In-process | P1 | G1: owns `ServerConnectionState`; per-topic DataStore file |
| 3 | `SharedPreferencesMigration` — lazy one-shot | In-process | P1 | Official path; preserves user connections on upgrade |
| 4 | Sealed `ServerConnectionState` + required-params `ServerConnection` | In-process | P1 | G1: no nulls, no default lies; port-defaulting inside the repository |
| 5 | `Result` contract on network-facing repositories | In-process | P2 | D8 folded here — the error half of the same seam |

## Extraction Details
### 1. ServerRepository (P1)
Interface in `domain/repository/`: `servers: StateFlow<List<EmbyServer>>`,
`isDiscovering: StateFlow<Boolean>`, `suspend fun refresh(): Result`.
`EmbyServerDiscover` and the interim EventBus-to-flow bridge hide behind the
interface. App-scoped singleton (app-oriented operation — repositories outliving
screens receive a constructor-injected `CoroutineScope`).

### 2. PreferencesRepository (P1)
Connection-only scope per G1: `serverConnectionState:
StateFlow<ServerConnectionState>`, `suspend fun setServerConnection(...)`,
preferred-server ownership. Backed by one dedicated `server_connection.preferences_pb`
DataStore file; app-scoped singleton — multiple `DataStore` instances per file throw
`IllegalStateException`. DataStore operations live entirely in the `data/` adapter;
composables never touch DataStore directly.

### 3. Migration (P1)
Official `SharedPreferencesMigration` wired via `produceMigrations`, lazy on first
read; legacy keys deleted by the migration machinery. Staleness caveat: DataStore
becomes authoritative when the ServerSelection slice ships — the first slice, so
the window is theoretical.

### 4. Connection state (P1)
Sealed `ServerConnectionState` (`None`, `Connected(ServerConnection)`);
`ServerConnection(clientType, ipAddress, port)` is a required-params value class in
`domain/model/`; port-defaulting (`"8096"`/`"32400"`) is a domain rule inside the
repository mapping, never UI logic. The synthetic "Manual" server becomes this
first-class value, not a fake map entry.

### 5. Result contract (P2)
Network-facing repositories return `us.nineworlds.serenity.common.repository.Result`
(sealed `Success`/`Error`), pure Kotlin in `:serenity-common` — no Moxy/presentation
dependencies. Presenters map `Result.Error` into `State`/`Effect`;
`catch (e: CancellationException) { throw e }` applies only at the presenter
coroutine boundary. D8 is folded here: it is the error half of the interfaces
decided above, not a separate decision.

## Mandatory Skills & Skill Consideration
- **Mandatory — `codebase-design`** (all work): Candidate A′ is the minimal-interface
  decision (G4); Candidate B (fat repository owning discovery + connection +
  selection) was rejected as seam inflation — one binding, but two concepts in one
  module; Candidate C (full `DiscoveryStatus` enum) rejected until a caller needs
  the taxonomy (a boolean captures 90% of the value). The per-topic DataStore split
  is a seam-placement rule.
- **Mandatory — `tdd`** (Extractions 1–4): red-green-refactor; RED is contract tests
  over faked ports (pure JVM `runTest` per ADR-04's testing matrix); the DataStore
  adapter's file/migration behavior is framework-as-subject — Robolectric.
- **Mandatory — `code-reviewer`** (before merge): Golden Standards gate on the
  repository seam.
- **As-appropriate — `testing-mockk`** (test authoring): MockK without annotations,
  constructor injection, InjectingTest patterns, `runTest`.
- **As-appropriate — `network-retrofit`** (ServerRepository/adapter implementation,
  DTO mapping behind `SerenityClient`).
- **Situational — `framework-toothpick`** (singleton bindings for both repositories
  in the app scope).
- **Deprecated during migration, removed at fig removal — `framework-moxy`,
  `ui-leanback`, `ui-refactor`**: readable for legacy comprehension while
  strangling the old world, but marked as superseded per PRD §11.4; not used for
  new migrated code.

## Consequences
**Enables:**
- Single source of truth for connection and discovery state.
- The 5-second delay, EventBus subscriptions, and map mutation deleted at the
  interface level.
- Typed connection state reaching ViewModels without null-guards.
- Migration of existing users' connections without regression.
- A uniform error contract that presenters map into MVI types.

**Risks:**
- Migration timing couples Phase 1 delivery to the first slice — mitigated: they
  land back-to-back per the strangler gates.
- Per-topic DataStore files multiply if tenants appear carelessly — mitigated by
  G1's reopen trigger governing each new tenant.
- `Result` must stay presentation-free or kernel purity erodes — review-enforced.

## Alternatives Considered
- *Candidate B (fat ServerRepository)* — rejected: premature breadth; fatter seam
  than any caller needs. Challenger verdict: reject.
- *Candidate C (`DiscoveryStatus` enum)* — rejected: no caller for the full
  taxonomy. Challenger verdict: reject.
- *General-purpose preferences facade* — rejected: couples unrelated preferences
  into one file and one emission stream; official guidance recommends per-topic
  DataStores. Challenger verdict: reject.
- *Manual dual-write coexistence* — rejected: keeps the `StringPreference` triad
  alive longer and preserves the ambient-global coupling D3 exists to kill.
  Challenger verdict: reject.
- *Fresh start, no migration* — rejected: every existing user re-selects their
  server; violates the zero-regression criterion. Challenger verdict: reject.
- *Nullable `StateFlow<ServerConnection?>`* — rejected: pushes null-handling into
  every ViewModel; conflates unset with partial. Challenger verdict: reject.
- *Default-valued `ServerConnection` with `isConfigured` flag* — rejected: magic
  defaults are the bug class being purged. Challenger verdict: reject.

## Testing Strategy
Repository logic pure-JVM `runTest` over faked ports (MockK, no annotations);
DataStore adapter file handling and migration behavior under Robolectric
(framework-as-subject, per ADR-04); migration verified with a legacy-keys fixture;
`Result` mapping into presenter state covered by presenter contract tests.
