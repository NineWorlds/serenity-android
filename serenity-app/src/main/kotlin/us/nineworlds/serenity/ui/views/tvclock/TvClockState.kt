package us.nineworlds.serenity.ui.views.tvclock

import us.nineworlds.serenity.common.mvi.MviEffect
import us.nineworlds.serenity.common.mvi.MviIntent
import us.nineworlds.serenity.common.mvi.MviViewState

/**
 * SPEC-002 Task 4.2 (Phase 4) — MVI contract for the TvClock sub-component.
 *
 * Strangles legacy `ui/views/TextClock.java` (345L Android view copied from
 * platform `TextClock`) with a pure-Kotlin state machine backed by the
 * SPEC-001 kernel [us.nineworlds.serenity.common.mvi.StateDelegateImpl].
 *
 * Legacy behavior preserved:
 *  - time-of-day without seconds (minute-level ticks)
 *  - 12-hour pattern "h:mm aa", 24-hour pattern "k:mm"
 *  - format switch re-renders immediately (was ContentObserver on
 *    Settings.System)
 *  - timezone override (was setTimeZone / ACTION_TIMEZONE_CHANGED)
 */
enum class TvClockMode {
    /** Legacy `DEFAULT_FORMAT_12_HOUR` — "h:mm aa". */
    HOURS_12,

    /** Legacy `DEFAULT_FORMAT_24_HOUR` — "k:mm". */
    HOURS_24,
}

/**
 * Immutable UI state for the clock.
 */
sealed interface TvClockState : MviViewState {

    /** Nothing to show yet (legacy: view not yet attached). */
    data object Hidden : TvClockState

    data class Visible(
        /** Formatted time-of-day string, e.g. "9:41 pm" or "21:41". */
        val formattedTime: String,
        /** Whether the 24-hour format is in use (mirrors legacy `is24HourModeEnabled`). */
        val is24Hour: Boolean,
        /** Explicit time-zone override, mirroring legacy `setTimeZone`. Null = system zone. */
        val timeZoneId: String? = null,
    ) : TvClockState
}

/**
 * User intents / system events for the clock.
 */
sealed interface TvClockIntent : MviIntent {

    /** Minute tick. Legacy source: `Intent.ACTION_TIME_TICK` broadcast. */
    data class Tick(val nowMillis: Long) : TvClockIntent

    /** Format change. Legacy sources: `ACTION_TIME_CHANGED` + Settings.System observer. */
    data class SetFormat(val is24Hour: Boolean) : TvClockIntent

    /** Timezone change. Legacy source: `ACTION_TIMEZONE_CHANGED` broadcast. */
    data class SetTimeZone(val timeZoneId: String) : TvClockIntent
}

/**
 * Single-fire side effects. Currently none — reserved so the host can observe
 * [us.nineworlds.serenity.common.mvi.StateDelegate.effect] uniformly.
 */
sealed interface TvClockEffect : MviEffect
