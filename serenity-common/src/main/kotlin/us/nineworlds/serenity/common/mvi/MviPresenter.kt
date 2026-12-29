package us.nineworlds.serenity.common.mvi

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Core generic Presenter contract for handling Unidirectional Data Flow (UDF).
 *
 * @param I The type of user [MviIntent] handled by this presenter.
 * @param VS The type of immutable [MviViewState] exposed to the View.
 * @param E The type of one-off [MviEffect] emitted to the View.
 */
interface MviPresenter<I : MviIntent, VS : MviViewState, E : MviEffect> {
    /**
     * Immutable state stream observed by the View.
     */
    val state: StateFlow<VS>

    /**
     * Single-fire side effect stream observed by the View.
     */
    val effect: Flow<E>

    /**
     * Entry point for the View to dispatch intents/events to the presenter.
     */
    fun processIntent(intent: I)
}
