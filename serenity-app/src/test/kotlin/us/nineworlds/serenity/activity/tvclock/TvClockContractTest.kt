package us.nineworlds.serenity.activity.tvclock

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.nineworlds.serenity.common.mvi.MviPresenter

/**
 * SPEC-002 Task 4.1 (Phase 4) — contract tests for the TvClock MVI state
 * machine, extracted from legacy `ui/views/TextClock.java`.
 *
 * Pure JVM; no Robolectric, no Android framework. The clock source and time
 * formatter are injected as fakes so tests are locale/timezone independent.
 * Extracted legacy behavior:
 *  - displays time-of-day without seconds (minute-level ticks)
 *  - 12-hour pattern "h:mm aa", 24-hour pattern "k:mm"
 *  - re-formats on every tick and on format/timezone changes
 *
 * SPEC-01 Phase 9 — coverage-gap regression tests appended for the companion
 * formatter and the SetTimeZone branch (pure JVM, no framework mocks).
 */
class TvClockContractTest {

    private val fakeFormatter: (Long, Boolean, String?) -> String = { now, is24Hour, _ ->
        "fake-$now-24h=$is24Hour"
    }

    /** Typed as the kernel presenter contract: removing MviPresenter from the
     *  ViewModel's supertypes fails this file's compilation (SPEC-01 Phase 6). */
    private fun underTest(): MviPresenter<TvClockIntent, TvClockState, TvClockEffect> =
        TvClockViewModel().apply { format = fakeFormatter }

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

    @Test
    fun `SetTimeZone re-formats with the new time zone`() = runTest {
        val capturedTimeZones = mutableListOf<String?>()
        val timeZoneCapturingFormatter: (Long, Boolean, String?) -> String = { now, is24Hour, timeZoneId ->
            capturedTimeZones.add(timeZoneId)
            "fake-$now-24h=$is24Hour-tz=$timeZoneId"
        }
        val underTest = TvClockViewModel().apply { format = timeZoneCapturingFormatter }

        underTest.processIntent(TvClockIntent.Tick(nowMillis = 1000L))
        underTest.processIntent(TvClockIntent.SetTimeZone(timeZoneId = "UTC"))

        val visible = underTest.state.value as TvClockState.Visible
        assertThat(visible.timeZoneId).isEqualTo("UTC")
        assertThat(visible.formattedTime).isEqualTo("fake-1000-24h=false-tz=UTC")
        assertThat(capturedTimeZones).isEqualTo(listOf(null, "UTC"))
    }

    @Test
    fun `SetTimeZone before first tick uses default 24-hour setting`() = runTest {
        val underTest = TvClockViewModel().apply { format = fakeFormatter }

        underTest.processIntent(TvClockIntent.SetTimeZone(timeZoneId = "UTC"))

        val visible = underTest.state.value as TvClockState.Visible
        assertThat(visible.is24Hour).isEqualTo(TvClockViewModel.DEFAULT_IS_24_HOUR)
        assertThat(visible.timeZoneId).isEqualTo("UTC")
    }

    @Test
    fun `default formatter renders legacy 12-hour pattern`() {
        assertThat(TvClockViewModel.formatTime(millisForUtc(13, 30), is24Hour = false, timeZoneId = "UTC"))
            .isEqualTo("1:30 pm")
    }

    @Test
    fun `default formatter renders legacy 24-hour pattern`() {
        assertThat(TvClockViewModel.formatTime(millisForUtc(13, 30), is24Hour = true, timeZoneId = "UTC"))
            .isEqualTo("13:30")
    }

    @Test
    fun `default formatter renders midnight as 24 in legacy 24-hour pattern`() {
        // Legacy "k:mm" maps hour-of-day 0 to 24.
        assertThat(TvClockViewModel.formatTime(millisForUtc(0, 0), is24Hour = true, timeZoneId = "UTC"))
            .isEqualTo("24:00")
    }

    @Test
    fun `default formatter renders midnight as 12 am in legacy 12-hour pattern`() {
        assertThat(TvClockViewModel.formatTime(millisForUtc(0, 5), is24Hour = false, timeZoneId = "UTC"))
            .isEqualTo("12:05 am")
    }

    private fun millisForUtc(hourOfDay: Int, minute: Int): Long {
        val calendar = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        calendar.set(java.util.Calendar.HOUR_OF_DAY, hourOfDay)
        calendar.set(java.util.Calendar.MINUTE, minute)
        calendar.set(java.util.Calendar.SECOND, 0)
        calendar.set(java.util.Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }
}
