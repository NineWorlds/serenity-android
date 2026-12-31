package us.nineworlds.serenity.activity.passworddialog

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.nineworlds.serenity.common.mvi.MviPresenter

/**
 * RED contract tests for the password-input dialog MVI state machine
 * (SPEC-002 Phase 7, Task 7.2). Pure JVM — no Compose/Robolectric.
 *
 * Legacy parity (`dialog_password_input.xml` + the `AlertDialog` block in
 * LoginUserActivity.showPasswordDialog): title "Enter Password",
 * Login/Cancel actions, blank-input suppression, and dialog-dismiss (not
 * screen-exit) on cancel/BACK.
 */
class PasswordDialogContractTest {

    @Test
    fun `initial state is empty input`() {
        val underTest: MviPresenter<PasswordDialogIntent, PasswordDialogState, PasswordDialogEffect> = PasswordDialogViewModel()

        assertThat(underTest.state.value).isEqualTo(PasswordDialogState(input = ""))
    }

    @Test
    fun `EditInput updates input`() {
        val underTest: MviPresenter<PasswordDialogIntent, PasswordDialogState, PasswordDialogEffect> = PasswordDialogViewModel()

        underTest.processIntent(PasswordDialogIntent.EditInput("secret"))

        assertThat(underTest.state.value).isEqualTo(PasswordDialogState(input = "secret"))
    }

    @Test
    fun `Submit emits effect with current input`() = runTest {
        val underTest: MviPresenter<PasswordDialogIntent, PasswordDialogState, PasswordDialogEffect> = PasswordDialogViewModel()
        underTest.processIntent(PasswordDialogIntent.EditInput("secret"))

        underTest.effect.test {
            underTest.processIntent(PasswordDialogIntent.Submit)
            val effect = awaitItem()
            assertThat(effect).isInstanceOf(PasswordDialogEffect.Submit::class)
            assertThat((effect as PasswordDialogEffect.Submit).password).isEqualTo("secret")
        }
    }

    @Test
    fun `Cancel emits Dismiss effect`() = runTest {
        val underTest: MviPresenter<PasswordDialogIntent, PasswordDialogState, PasswordDialogEffect> = PasswordDialogViewModel()

        underTest.effect.test {
            underTest.processIntent(PasswordDialogIntent.Dismiss)
            assertThat(awaitItem()).isEqualTo(PasswordDialogEffect.Dismiss)
        }
    }

    @Test
    fun `Submit with empty input does not emit`() = runTest {
        val underTest: MviPresenter<PasswordDialogIntent, PasswordDialogState, PasswordDialogEffect> = PasswordDialogViewModel()

        underTest.effect.test {
            underTest.processIntent(PasswordDialogIntent.Submit)
            expectNoEvents()
        }
    }
}
