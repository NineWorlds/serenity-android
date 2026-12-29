# ADR-20261228-06-navigation3-across-activities

> PRD counterpart: `todo/migrate-to-compose-prd.md` §D4 (PRD §10 maps this to "ADR-4").
> Execution order: 6 — resolved by the G3 grilling session (2026-12-28). Companion
> ADRs: ADR-20261228-01 (package architecture), ADR-20261228-04
> (ViewModel-as-Presenter), ADR-20261228-05 (repositories + Result).

## Status
Proposed (G3 resolved)

## Context
Navigation today is string extras and `startActivityForResult`: `putExtra("itemId")`,
`putExtra("videoType")`, a serializable `"server"` extra, request code 2000,
`onActivityResult` in two shells, and an Intent-launched `AndroidTV` vs `MainActivity`
split. D4 confirmed Nav3 over a retained multi-Activity structure; G3 resolved the
taxonomy, boundaries, effect mapping, and result adoption — including a
course-correction away from effect-stream navigation after knowledge-base research.

## Analysis Findings
| Metric | Value |
|--------|-------|
| File(s) | `ServerSelectionActivity` (`startActivityForResult(2000)`, `onActivityResult`), `MainActivity`/`ExoplayerVideoActivity` (`onActivityResult`), `DetailsActivity` (`getStringExtra`), `LoginUserActivity` (`getSerializableExtra("server")`) |
| Signals | String-typed navigation contracts; serializable domain objects in Intents; result plumbing spanning two shells; ambient state passed through Intents |

**Key issues:** untyped, stringly-typed navigation; results via request codes;
connection state smuggled through Intents instead of a single source of truth.

## Extractions (prioritized)
| # | Title | Dep. Category | Priority | Why This Order |
|---|-------|---------------|----------|----------------|
| 1 | Per-Activity sealed `NavKey` hierarchies + typed back stacks | In-process | P1 | The typed contract replacing all string extras |
| 2 | Activity-shell boundary map (ManualServer folds in) | In-process | P1 | Deletes an Activity and both `onActivityResult`s |
| 3 | State-driven navigation with acknowledgment | In-process | P1 | KB-aligned; fixes the re-fire/lost-effect bug class |
| 4 | Narrow-result rule for `ResultEventBus` adoption | In-process | P2 | Restricts the result API to genuine modal-lifetime choices |

## Extraction Details
### 1. NavKey taxonomy (P1)
Each Activity shell owns a sealed key hierarchy colocated in its package:
`activity/serverselection/ServerSelectionKey` (sealed: `ServerList`, `ManualEntry`),
`activity/main/MainKey` (sealed: `Home`, `Details(itemId, videoType)`, and more),
`activity/login/LoginKey` (`ProfileGrid`), AndroidTV `MainKey` variants (`Search`,
`Settings`, `Playback(itemId)`). Back stacks are `rememberNavBackStack` (saveable —
survives process death); `NavDisplay` + `entryProvider` per shell. Keys carry
identity payloads only (`itemId`, `videoType`); stateful data flows through
repositories, never through keys or Intents.

### 2. Shell boundaries (P1)
ServerSelection{`ServerList`, `ManualEntry`}; LoginUser{`ProfileGrid`} (distinct
entry/exit conditions, per-slice Toothpick isolation); AndroidTV{`Home`, `Details`,
`Search`, `Settings`, `Playback`} with Nav3 adaptive scenes for dual-pane Settings;
Main-mobile{`Home`, `Details`} grows per D7; Player stays its own shell (media
session/surface lifecycle distinct from browse stacks). `ManualServerActivity` is
deleted — it exists only as an `onActivityResult` wrapper; `ManualEntry` becomes a
modal destination returning its outcome through `PreferencesRepository`.

### 3. State-driven navigation (P1)
Official guidance: ViewModel events must result in UI state updates; one-off event
streams are the documented antipattern when the producer outlives the consumer —
delivery is not guaranteed across configuration changes, and latched events re-fire
on back-stack return. Convention: within-Activity `State.pendingNavigation: NavKey?`
consumed by the Screen, which dispatches `Intent.NavigationHandled`; cross-Activity
`State.launchTarget` (semantic sealed: `OpenLogin`, `LaunchMainTV`) interpreted only
by the Activity shell's collector, gated by `repeatOnLifecycle(STARTED)`;
back-stack-retained destinations use the documented `rememberSaveable` consumed-guard
pattern. `MviEffect` remains for transient non-navigation commands only (snackbar,
haptics) under the `userMessage` acknowledgment pattern. This supersedes the PRD
§4.2 `Effect.NavigateTo*` wording.

### 4. Narrow-result rule (P2)
Default: any return value representing a persisted decision flows through a
repository — the repository's StateFlow is the return channel (Manual-entry leads to
`ServerConnectionState`; playback position goes to the playback store).
`ResultEventBus` is only for in-memory modal-lifetime choices (track selection,
confirmations): `ResultEffect` when forwarding into ViewModels, `conflateAsState`
only for latest-wins UI modifiers, `removeResult` after consumption, screens expose
callbacks (bus wired in `entryProvider`, never read inside composables). A result
needing process-death survival is a state signal — promote it to a repository.

## Mandatory Skills & Skill Consideration
- **Mandatory — `codebase-design`** (all work): per-Activity key hierarchies are
  seam-placement decisions (a global key hierarchy is a shared bucket with one
  consumer); the narrow-result rule is the two-adapter vocabulary applied to result
  channels; shell-interpreted launches keep exactly one framework boundary.
- **Mandatory — `tdd`** (all slices): navigation logic becomes state assertions in
  pure-JVM `runTest` presenter tests (`pendingNavigation`/`launchTarget`
  transitions); shell collectors verified under Robolectric.
- **Mandatory — `code-reviewer`** (before merge): Golden Standards gate; reviews
  specifically that no navigation logic leaked into effect streams or composables.
- **As-appropriate — migration workhorses** per screen type:
  `leanback-to-compose-tv-migration` (TV workflows carrying Nav3 wiring),
  `migrate-xml-views-to-jetpack-compose` (modal destinations like `ManualEntry`).
- **As-appropriate — `testing-mockk`** (test authoring per ADR-04's matrix).
- **Situational — `framework-toothpick`** (per-shell scope install for each
  Activity shell).
- **Deprecated during migration — `framework-moxy`, `ui-leanback`,
  `ui-refactor`**: legacy comprehension only, per PRD §11.4; not used for new
  migrated code.

## Consequences
**Enables:**
- Typed, exhaustive navigation contracts (`when` over sealed keys).
- Process-death-safe back stacks.
- Deletion of `ManualServerActivity`, both `onActivityResult` implementations, and
  all string/serializable extras.
- Navigation fully unit-testable as state transitions.
- Framework-solved collector lifecycle (popped entries capped at `CREATED`).

**Risks:**
- Nav3 1.2+ `ResultEventBus` is in-memory — mitigated by the narrow-result rule.
- State-driven navigation adds a consumption-acknowledgment step per navigation
  state — mitigated: it is one dispatch, and it is the documented pattern.
- `androidx.navigation3` is a newer dependency — pin the version and monitor
  release notes per the version-check rule.

## Alternatives Considered
- *Global app-wide `NavKey` hierarchy* — rejected: shared bucket with no second
  consumer; key changes recompile everything. Challenger verdict: reject.
- *Per-feature keys independent of shells* — rejected: reintroduces the
  mechanism-based fragmentation D5 killed. Challenger verdict: reject.
- *Effect-stream navigation (`Effect.NavigateToX` over the `MviEffect` flow)* —
  rejected after KB research: the docs' "ViewModel events become UI state"
  principle and the one-off event antipattern (producer outlives consumer; no
  delivery guarantee across configuration changes; re-fire on back-stack return).
  Supersedes the PRD's original wording. Challenger verdict: reject.
- *Injected `Navigator` abstraction* — rejected: one-adapter seam (only Activities
  can implement it); the same argument D2 used against presenter interfaces.
  Challenger verdict: reject.
- *Folding Login into ServerSelection's stack* — rejected: conflates two vertical
  slices in one shell, complicating per-slice Toothpick swaps. Challenger verdict:
  reject.
- *Folding Player into Main's stack* — rejected: entangles media session teardown
  with browse navigation. Challenger verdict: reject.
- *Broad `ResultEventBus` adoption (all returns as results)* — rejected:
  contradicts the docs' process-death caution; the two `onActivityResult` flows
  would have been reimplemented as results that silently lose data. Challenger
  verdict: reject.

## Testing Strategy
Navigation transitions are presenter-contract state assertions (pure JVM, `runTest`,
MockK without annotations, injected scope); shell launch interpretation under
Robolectric; key saveability verified by back-stack save/restore tests; result flows
tested at the repository seam (faked ports) rather than through the bus.
