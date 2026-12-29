package us.nineworlds.serenity.ui.dialogs

import us.nineworlds.serenity.common.mvi.StateDelegate
import us.nineworlds.serenity.common.mvi.StateDelegateImpl

/**
 * SPEC-002 Phase 7 (Task 7.2) — password dialog kernel. Mirrors the Slice
 * contract pattern: intents in, immutable state out, effects for the host.
 */
class PasswordDialogViewModel(
    private val delegate: StateDelegate<PasswordDialogState, PasswordDialogEffect> =
        StateDelegateImpl(PasswordDialogState(input = "")),
) : StateDelegate<PasswordDialogState, PasswordDialogEffect> by delegate {

    fun processIntent(intent: PasswordDialogIntent) {
        when (intent) {
            is PasswordDialogIntent.EditInput -> updateState { it.copy(input = intent.value) }
            is PasswordDialogIntent.Submit -> {
                val input = currentState.input
                if (input.isNotBlank()) {
                    emitEffect(PasswordDialogEffect.Submit(input))
                }
            }
            is PasswordDialogIntent.Dismiss -> emitEffect(PasswordDialogEffect.Dismiss)
        }
    }
}
