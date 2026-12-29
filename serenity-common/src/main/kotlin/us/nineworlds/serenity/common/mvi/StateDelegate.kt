package us.nineworlds.serenity.common.mvi

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Interface for composed state and effect handling within a presenter.
 *
 * @param VS The type of immutable [MviViewState].
 * @param E The type of one-off [MviEffect].
 */
interface StateDelegate<VS : MviViewState, E : MviEffect> {
    /**
     * Immutable state stream observed by the View.
     */
    val state: StateFlow<VS>

    /**
     * Single-fire side effect stream observed by the View.
     */
    val effect: Flow<E>

    /**
     * The current snapshot of the UI state.
     */
    val currentState: VS

    /**
     * Thread-safe transformation of the current UI state.
     */
    fun updateState(transform: (currentState: VS) -> VS)

    /**
     * Emit a single-fire side effect.
     */
    fun emitEffect(effect: E)
}
