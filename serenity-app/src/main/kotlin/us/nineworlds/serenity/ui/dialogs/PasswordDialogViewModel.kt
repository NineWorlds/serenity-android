package us.nineworlds.serenity.ui.dialogs

import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.mvi.StateDelegate
import us.nineworlds.serenity.common.mvi.StateDelegateImpl

/**
 * SPEC-002 Phase 7 (Task 7.2) — password dialog kernel. Mirrors the Slice
 * contract pattern: intents in, immutable state out, effects for the host.
 *
 * SPEC-01 — implements the kernel presenter contract directly (one class per
 * feature owns state, intents, effects); [StateDelegateImpl] delegation
 * supplies the [MviPresenter] surface.
 */
class PasswordDialogViewModel(
    private val delegate: StateDelegate<PasswordDialogState, PasswordDialogEffect> =
        StateDelegateImpl(PasswordDialogState(input = ""))
) : MviPresenter<PasswordDialogIntent, PasswordDialogState, PasswordDialogEffect>,
    StateDelegate<PasswordDialogState, PasswordDialogEffect> by delegate {

    override fun processIntent(intent: PasswordDialogIntent) {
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
