# ADR-20261228-04-viewmodel-as-presenter-mvi-over-mvvm → Spec Plan

**Source ADR:** `prompts/plans/adr/ADR-20261228-04-viewmodel-as-presenter-mvi-over-mvvm.md`
**Constraint:** Presenter logic stays pure JVM — every ViewModel runs its work in a
constructor-injected scope (`CloseableCoroutineScope` closed by `androidx.lifecycle`), never
`viewModelScope` directly; all presenter-layer tests remain pure `runTest` with Robolectric
confined to framework-as-subject and UI verification.
**Pattern:** Contract-implementation flattening (ViewModel-implements-Presenter, one class per
feature) + executable-rule enforcement (scope discipline and testing-matrix rules as failing
tests, not review conventions).

## Core Principle
Every spec closes with the full build and existing test suites green, the MVI kernel in
`:serenity-common` untouched in behavior, and one ADR extraction made true — structurally and
verifiably — in the running app. The MVI contract surface (`MviPresenter`: `state`, `effect`,
`processIntent`) is never widened with lifecycle machinery; cancellation responsibility is
delegated to `androidx.lifecycle` via the injected scope. Presenter logic remains testable on
the pure JVM (`runTest` + MockK no-annotations + injected `TestScope`); Robolectric and
ComposeTestRule appear only where the framework is the subject.

## Spec Breakdown

## Spec 1 — ViewModel Implements `<Feature>Contract.Presenter` Directly

**ADR Sections:** Extraction 1 (ViewModel-is-Presenter, P1); Context (Moxy proxy elimination).
**Exit Criterion:** Every migrated ViewModel in `serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/**`
declares `: MviPresenter` (via its `<Feature>Contract.Presenter` typealias/contract) in its class
signature — state, intents, and effects owned by one class; zero forwarding `PresenterImpl`
classes exist; zero presenter interfaces bound in Toothpick modules. Full suite green with
baseline count recorded.

### Rule
One class per feature owns state, intents, and effects — the ViewModel implements the feature
contract directly; no forwarding layer may exist anywhere in the presenter path.

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| Add `<Feature>Contract.Presenter` declarations (extending `MviPresenter`) and make each migrated ViewModel implement it directly (delegation to `StateDelegate` satisfies the interface) | The structural anchor: the contract the Compose screens already collect against must be the ViewModel's own type |
| Verify no `PresenterImpl` / forwarding classes exist (structural grep gate) | Flattening is only real if the forwarding layer is absent, not merely unused |
| Verify Toothpick binding modules contain no presenter-interface bindings — only repositories/trackers the ViewModel consumes | DI-bound presenter contracts were the Moxy-era coupling; the new world binds collaborators, never presenters |
| Contract-level `MviPresenter` conformance checks for representative ViewModels (pure JVM) | Proves the flattened type actually satisfies the three-member contract without lifecycle machinery |

### Why It Is Safe
The ViewModels already delegate to `StateDelegateImpl`; declaring the contract is a
type-system change with no behavior change — the full existing contract-test suite
(`PlaybackContractTest`, `BrowseContractTest`, …) is the regression harness. Rollback is a
single revert of the signature declarations; the kernel in `:serenity-common` is untouched.

### TDD Anchors
- Baseline GREEN: full test count recorded before any signature change.
- `MviPresenter` conformance: a ViewModel instance is assignable to its feature contract and
  exposes `state: StateFlow`, `effect: Flow`, and `processIntent` — pure JVM.
- Structural assertion: zero occurrences of `PresenterImpl` in `serenity-app/src/main`.
- Structural assertion: no DI module binds a presenter interface.

## Spec 2 — Lifecycle-Tied Scope Without a Contract Hook

**ADR Sections:** Extraction 2 (Scope without a hook, P1); Consequences (StateDelegateImpl risk).
**Exit Criterion:** Every scope-consuming ViewModel takes a `CloseableCoroutineScope` constructor
parameter (auto-closed by `androidx.lifecycle` 2.5+ at the composition/activity wiring point);
`MviPresenter`, `StateDelegate`, and `StateDelegateImpl` in `:serenity-common` retain exactly
their three-member pure surface (no `onStart`/`onStop`/`dispose`, no `androidx` imports);
`StateDelegateImpl` effect behavior (single-fire, conflated, no-replay) verified by the existing
pure `runTest` suite. Full suite green.

### Rule
Cancellation on screen death is owned by `androidx.lifecycle` through the injected scope — the
MVI contract stays three pure members and never grows lifecycle methods.

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| Convert ViewModel constructor scopes from plain `CoroutineScope` to `CloseableCoroutineScope` (tests keep injecting `TestScope`) | Lifecycle 2.5+ closes `CloseableCoroutineScope` automatically when the ViewModel is cleared — the ADR's cancellation mechanism |
| Wire the scope at each Activity/composition entry point (`CloseableCoroutineScope(SupervisorJob())` created where the ViewModel is constructed) | The lifecycle tie lives in the wiring layer, not the contract |
| Kernel purity structure test: zero `androidx`/`android` imports under `serenity-common/src/main/kotlin/.../mvi/` | The "no lifecycle machinery in the kernel" rule becomes a failing test, not a review note |
| Re-run/extend `StateDelegateImplTest` effect verifications (single-fire, conflated, no-replay) | Extraction 2 explicitly names effect buffering as the lifecycle-adjacent risk that must be spec'd and tested before first slice |

### Why It Is Safe
`CloseableCoroutineScope` is a drop-in subtype of `CoroutineScope` — test injection points stay
`CoroutineScope`-typed or `TestScope`, so existing tests compile unchanged. The kernel is
already pure and already tested; this spec only locks the invariant behind an executable test.
Rollback is `git revert` of the scope parameter type changes.

### TDD Anchors
- Kernel purity test: scanning `serenity-common/.../mvi/` sources finds zero `android.` /
  `androidx.` imports (passes today — proves no regression later).
- `StateDelegateImpl` effect: emitted once, not replayed to a late subscriber (existing green —
  re-verified in this spec's verification block).
- Structure assertion: every ViewModel constructor scope parameter is `CloseableCoroutineScope`
  (grep for `private val scope: CoroutineScope` returns zero in migrated ViewModels).

## Spec 3 — Testing Matrix with Framework-as-Subject Rule

**ADR Sections:** Extraction 3 (Testing matrix, P1); Testing Strategy.
**Exit Criterion:** The layered testing division is documented and enforced: contract types on
JUnit; ViewModel-as-Presenter logic pure JVM (`runTest` + MockK no-annotations + injected
scope); repository adapters over faked ports pure JVM; adapter framework plumbing
(DataStore file handling, multicast lock, `ContentResolver`) under Robolectric with real
shadows; Compose screens under mandatory ComposeTestRule (Robolectric host); Activity shells
under Robolectric `ActivityScenario`. A test-package structure test fails any ViewModel test
suite that reaches for Robolectric when its subject is framework-as-dependency. Full suite green.

### Rule
Framework-as-dependency → fake the domain seam on the pure JVM; framework-as-subject →
Robolectric with real shadows — hand-mocking the framework is prohibited in both directions.

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| Testing-matrix structure test (JUnit engine scanning test source sets): presenter-layer test files must not import Robolectric; framework-plumbing tests must run under Robolectric runner | The ADR's grey-zone resolution must be executable — a ViewModel silently dragging itself into Robolectric is a test failure, not a review comment |
| Document the matrix in the `mvi` README/package-info with per-layer runner + mocking rules | The matrix is the team's daily decision table; it lives next to the kernel |
| Audit existing test suites for matrix conformance (identify any presenter tests that grew Robolectric dependencies) | Baseline enforcement before the remaining slices migrate |

### Why It Is Safe
Only test-source and documentation changes plus one new structure test — no production code
moves. The structure test passes against the current (already-conformant) suites. Rollback is
deleting the new test/doc files.

### TDD Anchors
- Tracer bullet: matrix test asserts the presenter-layer test set imports zero Robolectric
  classes — passes on the current tree.
- Violation detection: a fixture test file importing Robolectric in the presenter layer fails
  the matrix test (fixture-driven, same pattern as ADR-01's purity test).
- Structural assertion: zero `relaxed = true` and zero `@MockK` in all new presenter test files.

## Spec 4 — Semantics-Not-Resources Presenter Rule

**ADR Sections:** Extraction 4 (Semantics-not-resources, P2).
**Exit Criterion:** Every migrated ViewModel emits sealed semantic state/effect types only —
zero `stringResource`, `R.string`, or resource-ID values in any ViewModel or contract file under
`ui/**`; the Compose Screen layer is the only component mapping semantics to `stringResource`;
existing ComposeTestRule screen tests verify rendered strings. Full suite green.

### Rule
ViewModels speak semantics, never strings or resource IDs — locale/resource knowledge lives
exclusively in the Screen.

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| Structure test: ViewModel + contract source files contain no `R.string`, `stringResource`, or `R.drawable` references | The load-bearing rule becomes a failing test, protecting every future slice |
| Audit existing migrated contracts for string-typed display fields; convert any display strings to sealed semantic variants (behavior-preserving — Screen mapping updated in lockstep) | Even one leak (`userMessage: String`) re-couples the presenter to locale |
| Verify ComposeTestRule screen tests assert rendered output derived from semantics | Proves the mapping boundary works end-to-end without presenter-side resources |

### Why It Is Safe
The structure test is additive; contract adjustments are localized per feature with the
existing contract tests as the regression harness, and screen text mapping is verified by
ComposeTestRule. Rollback is per-feature revert — each conversion is independent.

### TDD Anchors
- Tracer bullet: purity test scans `ui/**` ViewModel/contract files for resource references —
  passes on the conformant current tree.
- Violation detection: fixture file with `R.string` reference fails the scan.
- Screen mapping: a ComposeTestRule test renders a semantic state and asserts the localized
  string appears.

## Spec 5 — Promotion-Triggered Use Cases (No Speculative Layer)

**ADR Sections:** Extraction 5 (Promotion-triggered use cases, P3); Alternatives Considered.
**Exit Criterion:** No dedicated use-case layer exists in any module; ViewModels compose
repositories directly (repositories own business rules, e.g. D3 port-defaulting); a structure
test asserts zero `usecase`/`UseCase` package/type declarations in migrated source roots; the
promotion triggers (rule of three duplication / second consumer) are documented in the mvi
package-info. Full suite green.

### Rule
No use case may be created before a promotion trigger fires — duplication across three sites or
a second real consumer — and promoted use cases must be pure Kotlin, `androidx`-free, and
`runTest`-tested.

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| Structure test: zero `UseCase` types/packages in `serenity-app` and `serenity-common` source roots (until promotion) | Makes the "no speculative layer" decision executable — creating a use case without a trigger fails CI |
| Document promotion triggers + promoted-use-case purity rules (pure Kotlin, `androidx`-free, `runTest`) in the mvi package-info | Beck/Fowler rule preserved for the executor who eventually promotes |
| Audit: confirm migrated ViewModels compose repositories directly (no forwarding orchestration classes sneaking in under other names) | Prevents the rejected Uncle Bob layer from re-entering under a different name |

### Why It Is Safe
Purely additive: one structure test plus documentation — zero production changes. The test
passes against the current tree. Rollback is deleting the new files.

### TDD Anchors
- Tracer bullet: absence test scans migrated source roots for `UseCase` declarations — passes
  on the current tree.
- Violation detection: fixture declaring a `UseCase` class fails the absence test.
- Documentation anchor: package-info states the exact promotion triggers and purity rules.

## Dependency Chain

```
Spec 1 (ViewModel implements contract directly)
   │
   └──► Spec 2 (Lifecycle-tied scope, kernel purity lock)
          │
          └──► Spec 3 (Testing matrix + structure enforcement)
                 │
                 └──► Spec 4 (Semantics-not-resources)
                        │
                        └──► Spec 5 (Promotion-triggered use cases)
```

Strictly sequential: Spec 2's scope discipline is only enforceable once the
ViewModel-is-Presenter shape is universal (Spec 1); Spec 3's matrix test governs the test
suites that Spec 4's screen-conversion work depends on; Spec 5's absence test is meaningful
only after the layer it forbids could plausibly appear (post-migration presenters).

## Non-Negotiable Rules Across All Specs

1. **Baseline GREEN first** — every spec's Phase 1 records the passing test count before any
   change; the same count must pass at close.
2. **Kernel purity is permanent** — `MviPresenter` stays three members (`state`, `effect`,
   `processIntent`); no lifecycle methods, no `androidx` imports in `serenity-common` mvi code,
   ever.
3. **No PresenterImpl, ever** — flattening is re-verified structurally in every spec that
   touches a ViewModel.
4. **Scope injection discipline** — ViewModels never reach for `viewModelScope`; the injected
   scope is the only launch context, enforced by structure tests and review.
5. **Framework mocking is prohibited below the screen** — Robolectric with real shadows for
   framework-as-subject; pure JVM with faked ports for framework-as-dependency.
6. **MockK without annotations, never `relaxed = true`, AssertK + Turbine + `runTest`** in all
   new tests.
7. **Semantics at the presenter boundary** — no resource references in ViewModel/contract code,
   enforced by the Spec 4 structure test.
8. **No speculative use-case layer** — promotion only on trigger, enforced by the Spec 5
   absence test.
9. **Working binary at every close** — `assembleDebug` plus the full test suite pass at every
   phase gate.
