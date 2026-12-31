package us.nineworlds.serenity.activity.passworddialog

import us.nineworlds.serenity.common.mvi.MviEffect
import us.nineworlds.serenity.common.mvi.MviIntent
import us.nineworlds.serenity.common.mvi.MviViewState

/**
 * SPEC-002 Phase 7 (Task 7.1) — MVI contract for the password-input dialog,
 * strangling legacy `dialog_password_input.xml` + the `AlertDialog` block in
 * `LoginUserActivity.showPasswordDialog`.
 */
data class PasswordDialogState(val input: String, val title: String = "Enter Password") : MviViewState

sealed interface PasswordDialogIntent : MviIntent {

    /** IME text edit. */
    data class EditInput(val value: String) : PasswordDialogIntent

    /** Login action / ImeAction.Done. Suppressed while [PasswordDialogState.input] is blank. */
    data object Submit : PasswordDialogIntent

    /** Cancel action or D-pad BACK / Escape (dialog-dismiss, not screen-exit). */
    data object Dismiss : PasswordDialogIntent
}

sealed interface PasswordDialogEffect : MviEffect {

    /** Host performs the login with the entered password and dismisses. */
    data class Submit(val password: String) : PasswordDialogEffect

    /** Host dismisses the dialog without logging in. */
    data object Dismiss : PasswordDialogEffect
}
