package us.nineworlds.serenity.common.mvi

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

/**
 * Concrete pure-Kotlin implementation of [StateDelegate].
 *
 * Composed (not inherited) by feature presenters; holds the state
 * [MutableStateFlow] and the single-fire effect [Channel].
 */
class StateDelegateImpl<VS : MviViewState, E : MviEffect>(
    initialState: VS,
) : StateDelegate<VS, E> {

    private val _state = MutableStateFlow(initialState)
    override val state: StateFlow<VS> = _state.asStateFlow()

    private val _effect = Channel<E>(Channel.BUFFERED)
    override val effect: Flow<E> = _effect.receiveAsFlow()

    override val currentState: VS
        get() = _state.value

    override fun updateState(transform: (currentState: VS) -> VS) {
        _state.update(transform)
    }

    override fun emitEffect(effect: E) {
        _effect.trySend(effect)
    }
}
