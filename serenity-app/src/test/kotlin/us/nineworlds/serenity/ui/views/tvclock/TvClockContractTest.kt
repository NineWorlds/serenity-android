package us.nineworlds.serenity.ui.views.tvclock

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * SPEC-002 Task 4.1 (Phase 4) — RED contract tests for the TvClock MVI state
 * machine, extracted from legacy `ui/views/TextClock.java`.
 *
 * Pure JVM; no Robolectric, no Android framework. The clock source and time
 * formatter are injected as fakes so tests are locale/timezone independent.
 * Extracted legacy behavior:
 *  - displays time-of-day without seconds (minute-level ticks)
 *  - 12-hour pattern "h:mm aa", 24-hour pattern "k:mm"
 *  - re-formats on every tick and on format changes
 */
class TvClockContractTest {

    private val fakeFormatter: (Long, Boolean, String?) -> String = { now, is24Hour, _ ->
        "fake-$now-24h=$is24Hour"
    }

    private fun underTest() = TvClockViewModel(format = fakeFormatter)

    @Test
    fun `initial state is hidden`() = runTest {
        assertThat(underTest().state.value).isEqualTo(TvClockState.Hidden)
    }

    @Test
    fun `Tick emits formatted time using fake clock source`() = runTest {
        val underTest = underTest()

        underTest.processIntent(TvClockIntent.Tick(nowMillis = 1000L))

        val visible = underTest.state.value as TvClockState.Visible
        assertThat(visible.formattedTime).isEqualTo("fake-1000-24h=false")
        assertThat(visible.is24Hour).isEqualTo(false)
    }

    @Test
    fun `Tick re-emits when time advances`() = runTest {
        val underTest = underTest()

        underTest.processIntent(TvClockIntent.Tick(nowMillis = 1000L))
        underTest.processIntent(TvClockIntent.Tick(nowMillis = 2000L))

        val visible = underTest.state.value as TvClockState.Visible
        assertThat(visible.formattedTime).isEqualTo("fake-2000-24h=false")
    }

    @Test
    fun `SetFormat switches to 24-hour display`() = runTest {
        val underTest = underTest()

        underTest.processIntent(TvClockIntent.SetFormat(is24Hour = true))
        underTest.processIntent(TvClockIntent.Tick(nowMillis = 1000L))

        val visible = underTest.state.value as TvClockState.Visible
        assertThat(visible.is24Hour).isEqualTo(true)
        assertThat(visible.formattedTime).isEqualTo("fake-1000-24h=true")
    }

    @Test
    fun `SetFormat without tick re-formats immediately`() = runTest {
        val underTest = underTest()

        underTest.processIntent(TvClockIntent.Tick(nowMillis = 1000L))
        underTest.processIntent(TvClockIntent.SetFormat(is24Hour = true))

        val visible = underTest.state.value as TvClockState.Visible
        assertThat(visible.is24Hour).isEqualTo(true)
        assertThat(visible.formattedTime).isEqualTo("fake-1000-24h=true")
    }

    @Test
    fun `state flow emits each transition`() = runTest {
        val underTest = underTest()

        underTest.state.test {
            assertThat(awaitItem()).isEqualTo(TvClockState.Hidden)

            underTest.processIntent(TvClockIntent.Tick(nowMillis = 1000L))
            assertThat(awaitItem()).isInstanceOf(TvClockState.Visible::class)

            underTest.processIntent(TvClockIntent.SetFormat(is24Hour = true))
            assertThat(awaitItem()).isInstanceOf(TvClockState.Visible::class)
        }
    }
}
