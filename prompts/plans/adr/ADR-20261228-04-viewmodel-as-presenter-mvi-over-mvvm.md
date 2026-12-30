# ADR-20261228-04-viewmodel-as-presenter-mvi-over-mvvm

> PRD counterpart: `todo/migrate-to-compose-prd.md` §D2 (PRD §10 maps this to "ADR-2").
> Execution order: 4 — resolved by the G2 grilling session (2026-12-28). Companion ADRs:
> ADR-20261228-01 (package architecture), ADR-20261228-02 (module roles),
> ADR-20261228-03 (strangler-fig slices).

## Status
Accepted (G2 resolved; enforcement amended 2026-12-30 — see Extractions 2/3/5 notes)

## Context
The legacy stack uses Moxy MVP. The migration needs a presentation architecture that
survives configuration changes, works naturally with Compose state collection, and
eliminates Moxy. D2 decided ViewModel-implements-Presenter; the open question (G2)
was how much logic stays `androidx`-free and how testing maps to layers, given that
Robolectric and ComposeTestRule are mandatory for UI portions and the framework's
own capabilities (shadows, scope machinery) should be leveraged rather than mocked.

## Analysis Findings
| Metric | Value |
|--------|-------|
| File(s) | `serenity-common/mvi/` (MviPresenter, StateDelegate — already pure Kotlin, `kotlinx.coroutines.flow` only); legacy Moxy presenter stack |
| Signals | Imperative view-proxy model structurally incompatible with declarative state collection; presenter contracts bound in DI; testing dogma (PRD §8.1) superseded by mandatory Robolectric/ComposeTestRule constraint |

**Key issues:** the framework boundary location; whether the MVI contract needs
lifecycle machinery; how Robolectric, ComposeTestRule, and pure-JVM tests divide
responsibility across layers.

## Extractions (prioritized)
| # | Title | Dep. Category | Priority | Why This Order |
|---|-------|---------------|----------|----------------|
| 1 | ViewModel implements `MviPresenter` directly | In-process | P1 | Decided in D2; the structural anchor every slice uses |
| 2 | Lifecycle-tied scope, no contract hook | In-process | P1 | Kernel stays pure; cancellation delegated to `androidx.lifecycle` |
| 3 | Layered testing matrix with framework-as-subject rule | In-process | P1 | Resolves the grey zone (repositories/ViewModels/use cases) |
| 4 | Semantics-not-resources presenter rule | In-process | P2 | The load-bearing rule keeping presenters framework-free |
| 5 | Promotion-triggered use cases | In-process | P3 | Beck/Fowler/Uncle Bob consensus: no speculative layer |

## Extraction Details
### 1. ViewModel-is-Presenter (P1)
Android `ViewModel` classes implement `<Feature>Contract.Presenter` directly; no
`PresenterImpl` forwarding classes; DI binds only the repositories/trackers the
ViewModel consumes — never presenter interfaces. One class owns state, intents,
and effects.

### 2. Scope without a hook (P1)
`MviPresenter` stays three pure members. The ViewModel implements it and runs all
work in its lifecycle-tied scope (a constructor-injected
`CloseableCoroutineScope` that lifecycle 2.5+ closes automatically); cancellation
on screen death is owned by `androidx.lifecycle`, not the contract. Effects are
single-fire, conflated, no-replay — implemented in `StateDelegateImpl`, verified by
pure `runTest`. Tests substitute a `TestScope` via constructor injection.

*Enforcement amendment (2026-12-30):* `viewModelScope` prohibition, kernel purity
(zero `android`/`androidx` imports in the kernel), and the three-member contract
shape are enforced by custom lint detectors in `:lint-rules` (`ViewModelScopeUsage`,
`MviKernelPurity`, `MviContractShape` — all ERROR). Android Lint runs on the JVM
module via the standalone `com.android.lint` plugin. Runtime behavior (scope
cancellation tracer, effect semantics) remains pure-JVM JUnit. ADR-20261228-03's
enforcement ladder therefore reads: lint at edit/CI time, compile-time typed
subjects, review last.

### 3. Testing matrix — framework-as-dependency vs. framework-as-subject (P1)

*Enforcement amendment (2026-12-30):* the matrix's structural rules are lint issues
in `:lint-rules` — `RobolectricInPresenterLayer`, `RelaxedMockInPresenterTest`,
`RobolectricOutsideSubjectLane`, `ActivityScenarioRequired` (all ERROR), scoped to
test sources via AGP `checkTestSources = true` plus detector path-scoping for the
allowed-subtree partition. CI invokes the `lint` task explicitly (lint is not part
of the default build by design).
Framework-as-dependency (the code under test merely uses a framework API) — fake
the domain seam: pure JVM, `runTest`. Framework-as-subject (the framework's
behavior is what is verified) — Robolectric with real shadows, never hand-mocked.
Concretely: contract types = JUnit; ViewModel-as-Presenter logic = `runTest` +
MockK (no annotations) + injected scope, pure JVM; repository adapter logic over
faked ports = pure JVM; adapter framework plumbing (DataStore file handling,
multicast lock, `ContentResolver`) = Robolectric; Compose screens = ComposeTestRule
(mandatory) under Robolectric; Activity shells = Robolectric `ActivityScenario`. A
ViewModel reaching for `viewModelScope` directly instead of the injected scope
silently drags itself into Robolectric requirements — enforced in review.

### 4. Semantics-not-resources (P2)
ViewModels emit sealed semantic types, never strings or resource IDs; the Screen
maps semantics to `stringResource`. The Screen is the only component that knows
locale/resources, and mandatory ComposeTestRule verifies rendered strings naturally.

### 5. Promotion-triggered use cases (P3)
No dedicated use-case layer initially; ViewModels compose repositories directly
(repositories own business rules, e.g. D3 port-defaulting). Extract a use case when
orchestration is duplicated (Fowler's rule of three / Beck's promotion) or gains a
second consumer (two-adapter rule); promoted use cases are pure Kotlin,
`androidx`-free, `runTest`-tested.

*Enforcement amendment (2026-12-30):* absence is enforced by lint issue
`UseCaseLayerProhibited` (ERROR — `UseCase` type or `usecase` package declarations
in either module) with `OrchestrationNamingHeuristic` (WARNING — orchestration-shaped
names are a weak proxy; advisory only).

## Mandatory Skills & Skill Consideration
- **Mandatory — `codebase-design`** (all work): the ViewModel-is-Presenter shape is
  justified by the two-adapter rule (a pure-presenter seam would have one
  consumer); every slice's contract is an interface-minimality decision; the
  framework-as-subject rule is a seam-placement rule.
- **Mandatory — `tdd`** (all slices): red-green-refactor per slice; RED is MVI
  contract tests (`runTest`, MockK without annotations, constructor injection);
  the REFACTOR step follows the `refactoring` skill charter.
- **Mandatory — `code-reviewer`** (every slice, before merge): the PRD §8 Critical
  Code Review gate — scope-injection discipline and semantics-not-resources are
  review-enforced rules in this ADR.
- **As-appropriate — `testing-mockk`** (test authoring): MockK without annotations,
  constructor injection, InjectingTest patterns, `runTest`.
- **Situational — `framework-toothpick`** (per-slice DI swaps): binds
  repositories/trackers the ViewModel consumes, never presenter interfaces.
- **Deprecated during migration, removed at fig removal — `framework-moxy`,
  `ui-leanback`, `ui-refactor`**: readable for legacy comprehension while
  strangling the old world, but marked as superseded per PRD §11.4; not used for
  new migrated code.

## Consequences
**Enables:**
- One class per feature owning state/intents/effects — smaller interface than the
  Moxy proxy it replaces.
- Kernel purity in `:serenity-common` by construction.
- Fast pure-JVM presenter tests with Robolectric confined to framework-as-subject
  and UI; a single framework boundary (the ViewModel) satisfying the
  framework-free-application-logic concern without a forwarding layer.

**Risks:**
- Scope-injection discipline must be enforced in review or the pure-JVM guarantee
  erodes silently.
- `StateDelegateImpl` carries the lifecycle-adjacent risk (effect buffering) and
  must be spec'd and tested before the first slice.
- Use-case promotion relies on lint guardrails plus review vigilance rather than a
  structural rule.

## Alternatives Considered
- *Fixture-driven JUnit structure tests as the enforcement mechanism for the
  structural guards (kernel purity, contract shape, testing matrix, use-case
  absence)* — rejected 2026-12-30 after a Beck/Fowler/Martin panel review and user
  pushback: a tree-walking scanner test re-scans the whole tree on every test run,
  its fixtures are planted and deleted (detection power proven once, then the
  discipline decays — the SPEC-01 Phase 6 lesson), and feedback arrives at CI rather
  than in the editor. Custom lint detectors in `:lint-rules` (the existing
  `LegacyPreferenceDetector` pattern) fire at edit time and in every explicit `lint`
  run, run on the JVM module via the standalone `com.android.lint` plugin, and keep
  fixture-driven RED as permanent `LintDetectorTest` cases. Challenger verdict:
  reject — lint dominates on every axis except runtime semantics, which stays JUnit.
- *Detekt custom rules as a uniform JVM/Android toolchain* — rejected: detekt is not
  in the build; adopting it is a second toolchain for no gain over lint here, since
  lint already covers both module types. Challenger verdict: reject.
- *Pure-Kotlin presenter + thin ViewModel adapter (original findings proposal)* —
  rejected in D2: pre-promotes a seam with one adapter; every feature carries a
  forwarding class with nothing to vary across. Challenger verdict: reject.
- *Lifecycle methods on `MviPresenter`* (`onStart`/`onStop`/`dispose`) — rejected:
  re-invents `androidx.lifecycle` machinery one floor down inside a pure kernel;
  official guidance confirms `viewModelScope` cancellation is the lifecycle hook;
  deletion test fails. Challenger verdict: reject.
- *Robolectric everywhere below the screen* — rejected: pays startup cost on tests
  that never touch the framework; speculative. Challenger verdict: reject.
- *Mock the framework everywhere below the screen* — rejected: rebuilds Robolectric
  badly and framework mocks rot against real platform behavior; Robolectric exists
  precisely for framework-as-subject verification. Challenger verdict: reject
  (user-raised).
- *Uncle Bob's application-layer-by-default (mandatory use cases)* — rejected for
  this codebase: repositories already own the business rules, making a forwarding
  layer a one-adapter seam; his framework-free concern is satisfied by placement
  rules instead. Challenger verdict: reject here; revisit only if screen-level
  orchestration duplication emerges.
- *Dedicated use-case layer for multi-repo operations from day one* — rejected as
  premature; the promotion trigger covers it when written.

## Testing Strategy
Per the Extraction 3 matrix: contract types on JUnit; presenter logic 100% covered
by pure-JVM `runTest` + MockK (no annotations) with injected scopes; repository
adapters pure-JVM over fakes with Robolectric for framework-as-subject plumbing;
screens under mandatory ComposeTestRule; Activity shells under Robolectric.
Structural guards (scope discipline, kernel purity, contract shape, testing matrix,
use-case absence) are lint detectors in `:lint-rules` gated by the explicit `lint`
task in CI — with detector TDD (planted violations as permanent `LintDetectorTest`
cases) providing the RED→GREEN evidence for each rule. Only runtime semantics
(scope-cancellation tracer, effect single-fire/conflation) remain as JUnit tests.
