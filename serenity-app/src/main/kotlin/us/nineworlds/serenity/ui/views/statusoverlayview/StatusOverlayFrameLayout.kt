package us.nineworlds.serenity.ui.views.statusoverlayview

import android.content.Context
import android.util.AttributeSet
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.constraintlayout.widget.ConstraintLayout
import us.nineworlds.serenity.activity.statusoverlay.StatusOverlayIntent
import us.nineworlds.serenity.activity.statusoverlay.StatusOverlayScreen
import us.nineworlds.serenity.activity.statusoverlay.StatusOverlayViewModel
import us.nineworlds.serenity.core.model.VideoContentInfo

/**
 * SPEC-002 Task 2.3 (Phase 2) — View-interop host for the Compose StatusOverlay.
 *
 * Drop-in replacement for the legacy FrameLayout of the same name: same public
 * surface ([bindContent], [refresh], [reset], [setOnVideoSelectedListener] is
 * intentionally NOT carried over — click handling moves to the parent card),
 * so existing XML layouts keep working while rendering with Compose via
 * [ComposeView].
 */
class StatusOverlayFrameLayout @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) : ConstraintLayout(context, attrs, defStyleAttr) {

    private val viewModel = StatusOverlayViewModel()

    private val composeView: ComposeView = ComposeView(context).apply {
        setContent {
            val state by viewModel.state.collectAsState()
            StatusOverlayScreen(state)
        }
    }

    init {
        addView(composeView)
    }

    /** Replaces legacy `populatePosterImage(VideoContentInfo)` + `episodeInfo(...)`. */
    fun bindContent(video: VideoContentInfo) {
        viewModel.processIntent(StatusOverlayIntent.BindContent(video))
    }

    /** Replaces legacy `refresh()`. */
    fun refresh() {
        viewModel.processIntent(StatusOverlayIntent.Refresh)
    }

    /** Replaces legacy `reset()`. */
    fun reset() {
        viewModel.processIntent(StatusOverlayIntent.Hide)
    }
}
