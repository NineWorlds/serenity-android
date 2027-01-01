package us.nineworlds.serenity.activity.passworddialog

import androidx.lifecycle.ViewModel
import toothpick.InjectConstructor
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
@InjectConstructor
class PasswordDialogViewModel :
    ViewModel(),
    MviPresenter<PasswordDialogIntent, PasswordDialogState, PasswordDialogEffect>,
    StateDelegate<PasswordDialogState, PasswordDialogEffect> by StateDelegateImpl(PasswordDialogState(input = "")) {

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
