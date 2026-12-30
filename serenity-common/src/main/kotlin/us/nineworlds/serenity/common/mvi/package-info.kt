/**
 * MVI kernel: the minimal shared contracts for unidirectional data flow.
 *
 * ## The One-Class-Per-Feature Rule
 *
 * Every feature is a **single class** that implements [MviPresenter] directly
 * (in the app module, that class is the feature's `ViewModel`).
 *
 * - **One class per feature** — the ViewModel IS the presenter; it exposes
 *   `state`, `effect`, and `processIntent` via the [MviPresenter] supertype.
 * - **No `PresenterImpl`** — never introduce a forwarding/wrapper class that
 *   delegates to the ViewModel (or vice versa). The feature class is the
 *   terminal implementation, not a facade over another one.
 * - **DI binds collaborators only** — the injector provides the feature's
 *   dependencies (repositories, formatters, gateways); it never selects or
 *   swaps the feature's presenter implementation. There is exactly one
 *   implementation per contract, so there is nothing for a binding to choose.
 *
 * Rationale: a forwarding layer adds indirection with zero behavior, forces
 * every consumer and test to be re-typed against a duplicate surface, and
 * re-creates the ViewModel/Presenter split this kernel exists to remove.
 * Enforcement is compile-time: feature contract tests declare their subject
 * as `MviPresenter<Intent, State, Effect>`, so removing the supertype from a
 * feature class breaks that feature's own test compilation.
 *
 * New features should start from [StateDelegateImpl], which supplies the
 * `state`/`effect` plumbing so the feature class only maps intents to state
 * transitions and effects.
 *
 * ## The Testing Matrix (ADR-20261228-04, Extraction 3)
 *
 * Framework-as-dependency (the code under test merely *uses* a framework API):
 * fake the domain seam — pure JVM, `runTest`. Framework-as-subject (the
 * framework's *behavior* is what is verified): Robolectric with real shadows,
 * never hand-mocked.
 *
 * | Layer / subject | Runner | Mocking rules | Lint issue (all ERROR) |
 * |-----------------|--------|---------------|------------------------|
 * | Contract types | JUnit | none | — |
 * | ViewModel-as-Presenter logic | `runTest`, pure JVM | MockK without annotations, explicit stubs only, injected scope | `RelaxedMockInPresenterTest` |
 * | Repository-adapter logic over faked ports | pure JVM | fakes for ports | `RelaxedMockInPresenterTest` |
 * | Adapter framework plumbing (DataStore files, multicast lock, `ContentResolver`) | Robolectric | real shadows, never hand-mocked | `RelaxedMockInPresenterTest` |
 * | Compose screens | ComposeTestRule under Robolectric | real shadows | `RelaxedMockInPresenterTest` |
 * | Activity shells | Robolectric `ActivityScenario.launch` | real shadows | `ActivityScenarioRequired` |
 *
 * Presenter-lane tests — a test file whose simple name matches `*ContractTest`
 * or whose package path contains a `presenter` segment — are pure JVM and must
 * not import Robolectric (`RobolectricInPresenterLayer`). Framework subjects
 * belong in a dedicated framework-as-subject suite instead.
 *
 * These rules are lint issues in `:lint-rules` (`TestingMatrixDetector`),
 * scoped to test sources via AGP `checkTestSources = true`. Findings are
 * reported only; the blocking commit-time gate arrives with SPEC-06.
 */
package us.nineworlds.serenity.common.mvi
