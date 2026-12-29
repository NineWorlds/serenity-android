# ADR-20261228-03-strangler-fig-vertical-slice-migration

> PRD counterpart: `todo/migrate-to-compose-prd.md` §D1 (PRD §10 maps this to "ADR-1").
> Execution order: 3 of 3 — governs every slice through Phase 5. Companion ADRs:
> ADR-20261228-01 (package architecture), ADR-20261228-02 (module roles).

## Status
Proposed

## Context
The app mixes Moxy MVP, XML layouts, and the Leanback toolkit. Moxy's imperative
view-proxy model (`MvpView`, `@StateStrategyType`, attach/detach) is structurally
incompatible with Compose's declarative state collection. Migrating all screens at
once is untestable; a two-step migration (Moxy to Compose first, then MVP to MVI)
refactors every screen twice.

## Analysis Findings
| Metric | Value |
|--------|-------|
| Scope | 13 screens/sub-components (PRD §4) plus legacy plumbing (Moxy, EventBus, `StringPreference` triad) |
| Coexistence requirement | Legacy and migrated screens must run safely at every intermediate state |

**Key issues:** risk concentrates at the old/new seams, which is why Phase 1 gates
carry more weight than any individual screen; per-PR scope is broader than a UI-only
change.

## Extractions (prioritized)
| # | Title | Dep. Category | Priority | Why This Order |
|---|-------|---------------|----------|----------------|
| 1 | Phase 1 gates before any slice | In-process | P1 | Kernel and repositories must exist first — risk lives at seams |
| 2 | Per-slice vertical migration pattern | In-process | P1 | The repeatable unit of displacement |
| 3 | Fig removal as scheduled Phase 5 deliverable | In-process | P2 | Deleting the legacy system is planned work, not cleanup |

## Extraction Details
### 1. Phase 1 gates (P1)
Kernel types in `presentation/mvi/`: `StateDelegateImpl`, the `MviPresenter` contract, `ServerRepository` (StateFlow-backed), and `PreferencesRepository` (DataStore) all land before the first slice; `G2` must be resolved before the first feature slice. These gates exist because old/new seams are where risk lives.

### 2. Per-slice pattern (P1)
Each screen is migrated in one vertical slice: MVI contract types, ViewModel
implementing the Presenter contract, Compose screen, and the Toothpick module swap —
the routing point handing traffic from the old system to the new. Legacy artifacts
for that screen (XML layouts, adapters, presenters, Moxy bindings) are deleted in
the same PR, never left dangling.

### 3. Fig removal (P2)
Phase 5 deletes Moxy, EventBus server plumbing, the `StringPreference` triad,
Leanback themes, `:serenity-android-common`, `:subtitle-converter`, and consolidates
the source tree — gated by the PRD §11.5 zero-agent-context-drift check.

## Mandatory Skills & Skill Consideration
- **Mandatory — `codebase-design`** (all slices): every slice's Contract/ViewModel/
  Screen is a module design — interface minimality, sealed contract types,
  `StateDelegate` composition, and the per-screen Toothpick swap are all seam
  decisions. Slice review asks: is the new screen's interface smaller than the Moxy
  proxy it replaces?
- **Mandatory — `tdd`** (every slice): red-green-refactor per slice. RED is contract
  tests for the MVI contract (`runTest`, MockK without annotations, constructor
  injection); GREEN is the ViewModel-as-presenter; the REFACTOR step follows the
  `refactoring` skill charter (surgical, behavior-preserving).
- **Mandatory — `code-reviewer`** (every slice, before merge): the PRD §8 per-slice
  Critical Code Review gate is the `code-reviewer` persona — Kent Beck's 4 rules,
  DIP, coroutines, Serenity MVI, Compose TV ergonomics. No slice merges without it.
- **Mandatory per screen type — migration workhorses** (PRD §8 selection matrix):
  `leanback-to-compose-tv-migration` is mandatory for all §4.1 Leanback screens and
  §4.2 core TV workflows (Browse, Details, Search, TV Settings, Playback, Login);
  `migrate-xml-views-to-jetpack-compose` is mandatory for all §4.3 sub-components
  (StatusOverlay, PosterIndicator, TextClock, password/about dialogs, overscan
  setup) via ComposeView interoperability.
- **As-appropriate — `testing-mockk`** (every slice's test authoring): MockK without
  annotations, constructor injection, `runTest`, InjectingTest patterns per §8.1.
- **Situational — `framework-toothpick`** (per-slice DI swaps): consulted when
  wiring the module swap; per D2 it binds repositories/trackers, never presenter
  interfaces.
- **Deprecated during migration, removed at fig removal — `framework-moxy`,
  `ui-leanback`, `ui-refactor`**: readable for legacy comprehension while
  strangling the old world, but marked as superseded per PRD §11.4; not used for
  new migrated code.

## Consequences
**Enables:**
- Each screen refactored exactly once.
- Isolated per-slice risk; legacy screens keep running unmigrated throughout.
- Sliceable cadence with a repeatable checklist.

**Risks:**
- Broader per-PR scope (UI, state, and DI in one change) — mitigated by the PRD §8
  per-slice checklist and the code-reviewer gate.
- Seam defects between old and new — mitigated by the Phase 1 gates.
- Cadence slips if kernel work stalls — mitigated because the gates are small,
  ordered, and testable.

## Alternatives Considered
- *Sequential migration (Moxy to Compose with Moxy, then MVP to MVI)* — rejected:
  refactors every screen twice and builds throwaway Moxy-to-Compose adapter layers
  to bridge the imperative/declarative mismatch. Challenger verdict: reject.
- *Big-bang rewrite* — rejected: no safe coexistence state; violates the
  zero-regression success criterion.

## Testing Strategy
Presenter logic is 100% covered by fast pure-Kotlin JVM tests (`runTest`, MockK
without annotations, constructor injection); migrated slices must not regress
legacy suites until the fig is removed.
