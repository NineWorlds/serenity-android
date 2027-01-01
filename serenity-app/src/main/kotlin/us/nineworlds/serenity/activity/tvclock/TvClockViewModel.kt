package us.nineworlds.serenity.activity.tvclock

import androidx.lifecycle.ViewModel
import toothpick.InjectConstructor
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.mvi.StateDelegate
import us.nineworlds.serenity.common.mvi.StateDelegateImpl

/**
 * SPEC-002 Task 4.2 (Phase 4) — MVI kernel for the TV clock, extracted from
 * legacy `ui/views/TextClock.java`.
 *
 * Mirrors the Slice 1/2 pattern
 * ([us.nineworlds.serenity.activity.posterindicator.PosterIndicatorViewModel]):
 * intents in, immutable state out, no Android dependencies. The formatter is
 * formatter is injectable so time presentation is testable without a device.
 *
 * SPEC-01 — implements the kernel presenter contract directly (one class per
 * feature owns state, intents, effects); [StateDelegateImpl] delegation
 * supplies the [MviPresenter] surface.
 */
@InjectConstructor
class TvClockViewModel :
    ViewModel(),
    MviPresenter<TvClockIntent, TvClockState, TvClockEffect>,
    StateDelegate<TvClockState, TvClockEffect> by StateDelegateImpl(TvClockState.Hidden) {

    /** Injectable formatter (settable in tests); defaults to [formatTime]. */
    internal var format: (nowMillis: Long, is24Hour: Boolean, timeZoneId: String?) -> String =
        { now, is24Hour, timeZoneId -> formatTime(now, is24Hour, timeZoneId) }

    /** Last ticked time. Format/timezone changes re-render against this value
     *  (not the wall clock) so re-formatting is deterministic and testable. */
    private var lastNowMillis: Long = 0L

    override fun processIntent(intent: TvClockIntent) {
        when (intent) {
            is TvClockIntent.Tick -> tick(intent.nowMillis)
            is TvClockIntent.SetFormat -> setFormat(intent.is24Hour)
            is TvClockIntent.SetTimeZone -> setTimeZone(intent.timeZoneId)
        }
    }

    private fun tick(nowMillis: Long) {
        lastNowMillis = nowMillis
        update(nowMillis)
    }

    private fun setFormat(is24Hour: Boolean) {
        val visible = currentState as? TvClockState.Visible
        update {
            TvClockState.Visible(
                formattedTime = format(lastNowMillis, is24Hour, visible?.timeZoneId),
                is24Hour = is24Hour,
                timeZoneId = visible?.timeZoneId
            )
        }
    }

    private fun setTimeZone(timeZoneId: String) {
        val visible = currentState as? TvClockState.Visible
        update {
            TvClockState.Visible(
                formattedTime = format(lastNowMillis, visible?.is24Hour ?: DEFAULT_IS_24_HOUR, timeZoneId),
                is24Hour = visible?.is24Hour ?: DEFAULT_IS_24_HOUR,
                timeZoneId = timeZoneId
            )
        }
    }

    private fun update(nowMillis: Long) {
        val visible = currentState as? TvClockState.Visible
        updateState {
            TvClockState.Visible(
                formattedTime = format(nowMillis, visible?.is24Hour ?: DEFAULT_IS_24_HOUR, visible?.timeZoneId),
                is24Hour = visible?.is24Hour ?: DEFAULT_IS_24_HOUR,
                timeZoneId = visible?.timeZoneId
            )
        }
    }

    private fun update(transform: (TvClockState) -> TvClockState) {
        updateState(transform)
    }

    companion object {
        /** Legacy reads the 12/24h setting from the system; tests inject the value. */
        const val DEFAULT_IS_24_HOUR = false

        /**
         * Legacy patterns: `h:mm aa` (12h) / `k:mm` (24h) via
         * `android.text.format.DateFormat`. Kept here so no other file formats
         * clock text (Task 4.5 — single source of time-formatting).
         */
        fun formatTime(nowMillis: Long, is24Hour: Boolean, timeZoneId: String?): String {
            val calendar = java.util.Calendar.getInstance(
                if (timeZoneId != null) java.util.TimeZone.getTimeZone(timeZoneId) else java.util.TimeZone.getDefault()
            ).apply { timeInMillis = nowMillis }

            val hourOfDay = calendar.get(java.util.Calendar.HOUR_OF_DAY)
            val minute = calendar.get(java.util.Calendar.MINUTE)
            return if (is24Hour) {
                // Legacy 24h pattern "k:mm" — k is 1-24 hour-of-day, not 0-23.
                String.format("%02d:%02d", if (hourOfDay == 0) HOURS_PER_DAY else hourOfDay, minute)
            } else {
                // Legacy 12h pattern "h:mm aa" — 12-hour clock with am/pm.
                val hour12 = if (hourOfDay % HOURS_ON_CLOCK == 0) HOURS_ON_CLOCK else hourOfDay % HOURS_ON_CLOCK
                val amPm = if (hourOfDay < HOURS_ON_CLOCK) "am" else "pm"
                String.format("%d:%02d %s", hour12, minute, amPm)
            }
        }

        private const val HOURS_ON_CLOCK = 12
        private const val HOURS_PER_DAY = 24
    }
}
