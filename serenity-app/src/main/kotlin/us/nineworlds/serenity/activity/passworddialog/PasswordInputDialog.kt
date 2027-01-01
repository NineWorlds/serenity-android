package us.nineworlds.serenity.activity.passworddialog

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview

/**
 * SPEC-002 Phase 7 (Task 7.2) — TV password dialog, strangling legacy
 * `dialog_password_input.xml` + the `AlertDialog` block in
 * `LoginUserActivity.showPasswordDialog`.
 *
 * TV behaviors preserved: ImeAction.Done triggers [onSubmit]; D-pad BACK /
 * Escape dismisses the dialog (never the screen behind it — the host routes
 * [PasswordDialogIntent.Dismiss] to [onDismiss]).
 */
@Composable
fun PasswordInputDialog(
    state: PasswordDialogState,
    onIntent: (PasswordDialogIntent) -> Unit,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = { onIntent(PasswordDialogIntent.Dismiss) },
        modifier = modifier,
        title = { Text(text = state.title) },
        text = {
            OutlinedTextField(
                value = state.input,
                onValueChange = { value -> onIntent(PasswordDialogIntent.EditInput(value)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        val input = state.input
                        if (input.isNotBlank()) {
                            onSubmit(input)
                        }
                    },
                ),
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val input = state.input
                    if (input.isNotBlank()) {
                        onIntent(PasswordDialogIntent.Submit)
                        onSubmit(input)
                    }
                },
                enabled = state.input.isNotBlank(),
            ) {
                Text("Login")
            }
        },
        dismissButton = {
            TextButton(onClick = { onIntent(PasswordDialogIntent.Dismiss) }) {
                Text("Cancel")
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

@Preview(name = "PasswordDialog")
@Composable
private fun PasswordDialogPreview() {
    MaterialTheme {
        PasswordInputDialog(
            state = PasswordDialogState(input = ""),
            onIntent = {},
            onSubmit = {},
            onDismiss = {},
        )
    }
}
