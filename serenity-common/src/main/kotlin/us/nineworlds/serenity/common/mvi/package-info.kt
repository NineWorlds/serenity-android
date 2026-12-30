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
 */
package us.nineworlds.serenity.common.mvi
