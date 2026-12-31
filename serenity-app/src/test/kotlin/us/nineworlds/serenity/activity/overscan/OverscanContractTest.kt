package us.nineworlds.serenity.activity.overscan

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.core.repository.SettingsRepository

/**
 * RED contract tests for the overscan-setup MVI state machine (SPEC-002
 * Phase 7, Task 7.4). Legacy parity: `OverscanSetupActivity` persisted four
 * int prefs (overscan_left/top/right/bottom, default 50). Persistence now
 * routes exclusively through [SettingsRepository] (Task 7.7 invariant).
 */
class OverscanContractTest {

    private val settingsRepository: SettingsRepository = mockk {
        every { setInt(any(), any()) } returns Unit
    }

    private fun underTest(): MviPresenter<OverscanIntent, OverscanState, OverscanEffect> = OverscanViewModel(settingsRepository)

    @Test
    fun `initial state uses repository defaults of 50`() {
        val state = underTest().state.value

        assertThat(state.left).isEqualTo(50)
        assertThat(state.top).isEqualTo(50)
        assertThat(state.right).isEqualTo(50)
        assertThat(state.bottom).isEqualTo(50)
    }

    @Test
    fun `Nudge decrements only the targeted offset`() {
        val underTest = underTest()

        underTest.processIntent(OverscanIntent.NudgeLeft(decrement = 5))
        underTest.processIntent(OverscanIntent.NudgeTop(decrement = 3))

        val state = underTest.state.value
        assertThat(state.left).isEqualTo(45)
        assertThat(state.top).isEqualTo(47)
        assertThat(state.right).isEqualTo(50)
        assertThat(state.bottom).isEqualTo(50)
    }

    @Test
    fun `NudgeRight decrements only the right offset`() {
        val underTest = underTest()

        underTest.processIntent(OverscanIntent.NudgeRight(decrement = 7))

        val state = underTest.state.value
        assertThat(state.right).isEqualTo(43)
        assertThat(state.left).isEqualTo(50)
        assertThat(state.top).isEqualTo(50)
        assertThat(state.bottom).isEqualTo(50)
    }

    @Test
    fun `NudgeBottom decrements only the bottom offset and clamps at zero`() {
        val underTest = underTest()

        underTest.processIntent(OverscanIntent.NudgeBottom(decrement = 10))
        repeat(10) { underTest.processIntent(OverscanIntent.NudgeBottom(decrement = 10)) }

        val state = underTest.state.value
        assertThat(state.bottom).isEqualTo(0)
        assertThat(state.left).isEqualTo(50)
        assertThat(state.top).isEqualTo(50)
        assertThat(state.right).isEqualTo(50)
    }

    @Test
    fun `Nudge clamps at zero`() {
        val underTest = underTest()

        repeat(20) { underTest.processIntent(OverscanIntent.NudgeLeft(decrement = 5)) }

        assertThat(underTest.state.value.left).isEqualTo(0)
    }

    @Test
    fun `Save persists all four offsets and emits NavigateBack`() = runTest {
        val underTest = underTest()
        underTest.processIntent(OverscanIntent.NudgeLeft(decrement = 5))

        underTest.processIntent(OverscanIntent.Save)

        coVerify {
            settingsRepository.setInt("overscan_left", 45)
            settingsRepository.setInt("overscan_top", 50)
            settingsRepository.setInt("overscan_right", 50)
            settingsRepository.setInt("overscan_bottom", 50)
        }
        underTest.effect.test {
            assertThat(awaitItem()).isEqualTo(OverscanEffect.NavigateBack)
        }
    }

    @Test
    fun `Reset restores all offsets to 50 without persisting`() {
        val underTest = underTest()
        underTest.processIntent(OverscanIntent.NudgeLeft(decrement = 20))

        underTest.processIntent(OverscanIntent.Reset)

        val state = underTest.state.value
        assertThat(state.left).isEqualTo(50)
        assertThat(state.top).isEqualTo(50)
        assertThat(state.right).isEqualTo(50)
        assertThat(state.bottom).isEqualTo(50)
        coVerify(exactly = 0) { settingsRepository.setInt(any(), any()) }
    }
}
