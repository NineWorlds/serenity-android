package us.nineworlds.serenity.ui.views.tvclock

import android.content.Context
import android.text.format.DateFormat
import android.util.AttributeSet
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.constraintlayout.widget.ConstraintLayout
import us.nineworlds.serenity.activity.tvclock.TvClockScreen
import us.nineworlds.serenity.activity.tvclock.TvClockIntent
import us.nineworlds.serenity.activity.tvclock.TvClockViewModel

/**
 * SPEC-002 Task 4.3 (Phase 4) — View-interop host for the Compose TvClock.
 *
 * Drop-in replacement for legacy `us.nineworlds.serenity.ui.views.TextClock`
 * in XML hosts (`clock_layout.xml`, `activity_main.xml`, `video_playback.xml`,
 * `movie_custom_actionbar.xml`): an Android `View` that renders
 * [TvClockScreen] via [ComposeView], so existing layouts keep working while
 * the 345-line legacy TextClock copy is deleted.
 *
 * Legacy attributes not carried over: `style="@android:style/TextAppearance.Holo.Medium"`
 * (mapped to `MaterialTheme.typography.bodyLarge` inside the screen) and
 * `android:textColor="#F0F0F0"` (preserved as the screen default).
 */
class TvClockFrameLayout @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) : ConstraintLayout(context, attrs, defStyleAttr) {

    private val viewModel = TvClockViewModel()

    private val composeView: ComposeView = ComposeView(context).apply {
        setContent {
            val state by viewModel.state.collectAsState()
            TvClockScreen(state)
        }
    }

    init {
        addView(composeView)
        attachClock()
    }

    /**
     * Starts minute-level ticking. Legacy registered `ACTION_TIME_TICK`,
     * `ACTION_TIME_CHANGED` and `ACTION_TIMEZONE_CHANGED` broadcasts plus a
     * `Settings.System` content observer in `onAttachedToWindow` (and tore
     * them down in `onDetachedFromWindow`). The ticks arrive here via the
     * wrapper instead of a per-view receiver, so one lifecycle drives many
     * clocks.
     */
    fun attachClock() {
        viewModel.processIntent(TvClockIntent.SetFormat(is24Hour = DateFormat.is24HourFormat(context)))
        tick()
    }

    /** Re-published minute tick from the host's tick source. */
    fun tick() {
        viewModel.processIntent(TvClockIntent.Tick(nowMillis = System.currentTimeMillis()))
    }

    /** Mirrors legacy `ACTION_TIMEZONE_CHANGED` handling. */
    fun onTimeZoneChanged(timeZoneId: String) {
        viewModel.processIntent(TvClockIntent.SetTimeZone(timeZoneId))
    }
}
