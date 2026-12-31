package us.nineworlds.serenity.activity.tvclock

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

/**
 * SPEC-002 Task 4.3 (Phase 4) — Compose re-implementation of the TV clock,
 * replacing legacy `ui/views/TextClock.java` (345 lines — a copy of platform
 * `TextClock` kept alive only because pre-API-17 `DigitalClock` lacked
 * minute-level ticking).
 *
 * Layout parity with the legacy XML hosts (Task 4.4):
 *  - `layout-large/clock_layout.xml`: right-aligned, vertically centered,
 *    `Holo.Medium`-scale text, `#F0F0F0` color, 10dp end padding.
 *  - `layout-large/video_playback.xml` / `layout/movie_custom_actionbar.xml`:
 *    same style, positioned by the legacy host container.
 */
@Composable
fun TvClockScreen(
    state: TvClockState,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    contentColor: Color = ClockTextColor,
) {
    when (state) {
        TvClockState.Hidden -> Unit

        is TvClockState.Visible -> Text(
            text = state.formattedTime,
            color = contentColor,
            style = textStyle,
            modifier = modifier.padding(end = ClockEndPadding),
        )
    }
}

/** Legacy `android:textColor="#F0F0F0"` from `clock_layout.xml`. */
private val ClockTextColor = Color(0xFFF0F0F0)

/** Legacy `android:paddingRight="10dp"` from `clock_layout.xml`. */
private val ClockEndPadding = 10.dp

@Preview(name = "TvClock — 12h", widthDp = 240, heightDp = 48, showBackground = true, backgroundColor = 0xFF121212)
@Composable
private fun TvClock12hPreview() {
    TvClockScreen(state = TvClockState.Visible(formattedTime = "9:41 pm", is24Hour = false))
}

@Preview(name = "TvClock — 24h", widthDp = 240, heightDp = 48, showBackground = true, backgroundColor = 0xFF121212)
@Composable
private fun TvClock24hPreview() {
    TvClockScreen(state = TvClockState.Visible(formattedTime = "21:41", is24Hour = true))
}
