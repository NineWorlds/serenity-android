package us.nineworlds.serenity.ui.views.posterindicator

import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import us.nineworlds.serenity.activity.posterindicator.PosterIndicatorIntent
import us.nineworlds.serenity.activity.posterindicator.PosterIndicatorScreen
import us.nineworlds.serenity.activity.posterindicator.PosterIndicatorViewModel
import us.nineworlds.serenity.core.model.VideoContentInfo

/**
 * SPEC-002 Task 3.3 (Phase 3) — View-interop host for the Compose PosterIndicator.
 *
 * Drop-in replacement for the legacy `poster_indicator_view.xml` FrameLayout:
 * keeps the same public surface so existing grid adapters keep inflating it,
 * while rendering with Compose via [ComposeView].
 */
class PosterIndicatorFrameLayout @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) : FrameLayout(context, attrs, defStyleAttr) {

    private val viewModel = PosterIndicatorViewModel()

    private val composeView: ComposeView = ComposeView(context).apply {
        setContent {
            val state by viewModel.state.collectAsState()
            PosterIndicatorScreen(state)
        }
    }

    init {
        addView(composeView)
    }

    /** Replaces legacy `toggleWatchedIndicator()`. */
    fun bindVideo(video: VideoContentInfo) {
        viewModel.processIntent(PosterIndicatorIntent.BindVideo(video))
    }

    /** Replaces legacy `toggleProgressIndicator(dividend, divisor)`. */
    fun bindProgress(dividend: Int, divisor: Int) {
        viewModel.processIntent(PosterIndicatorIntent.BindProgress(dividend = dividend, divisor = divisor))
    }

    /** Replaces legacy focus-change brightening. */
    fun setFocused(focused: Boolean) {
        viewModel.processIntent(
            if (focused) PosterIndicatorIntent.Focus else PosterIndicatorIntent.Unfocus
        )
    }
}
