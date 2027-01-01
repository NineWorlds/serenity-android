package us.nineworlds.serenity.activity.statusoverlay

import androidx.lifecycle.ViewModel
import toothpick.InjectConstructor
import us.nineworlds.serenity.common.mvi.MviEffect
import us.nineworlds.serenity.common.mvi.MviIntent
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.mvi.MviViewState
import us.nineworlds.serenity.common.mvi.StateDelegate
import us.nineworlds.serenity.common.mvi.StateDelegateImpl
import us.nineworlds.serenity.common.rest.Types
import us.nineworlds.serenity.core.model.VideoContentInfo

/**
 * SPEC-002 Task 2.2 (Phase 2) — MVI state machine for the poster StatusOverlay.
 *
 * Pure Kotlin (no Android framework, no Moxy). Replaces the legacy
 * [StatusOverlayPresenter] behavior:
 *  - [StatusOverlayIntent.BindContent] → populate poster/title/watch state (was
 *    `populatePosterImage` + `episodeInfo` + `toggleWatchedIndicator`)
 *  - partially watched → progress percent with the legacy 10% floor (was
 *    `toggleProgressIndicator`)
 *  - [StatusOverlayIntent.Refresh] → rebind last content (was `refresh()`)
 *  - [StatusOverlayIntent.Hide] → reset to idle (was `reset()`)
 *
 * SPEC-01 — implements the kernel presenter contract directly (one class per
 * feature owns state, intents, effects); [StateDelegateImpl] delegation
 * supplies the [MviPresenter] surface.
 */
@InjectConstructor
class StatusOverlayViewModel :
    ViewModel(),
    MviPresenter<StatusOverlayIntent, StatusOverlayState, StatusOverlayEffect>,
    StateDelegate<StatusOverlayState, StatusOverlayEffect> by StateDelegateImpl(StatusOverlayState.Idle) {

    override fun processIntent(intent: StatusOverlayIntent) {
        when (intent) {
            is StatusOverlayIntent.BindContent -> bind(intent.video)

            StatusOverlayIntent.Refresh -> currentState.let { state ->
                val current = (state as? StatusOverlayState.Visible)?.content ?: return
                bind(current)
            }

            StatusOverlayIntent.Hide -> updateState { StatusOverlayState.Idle }
        }
    }

    private fun bind(video: VideoContentInfo) {
        val isPartiallyWatched = video.isPartiallyWatched

        val progressPercent =
            if (isPartiallyWatched && video.duration > 0) {
                val percent = (video.resumeOffset * 100) / video.duration
                if (percent < 10) 10 else percent
            } else {
                null
            }

        val titleLines =
            when (video.getType()) {
                Types.EPISODE -> listOfNotNull(video.seriesName, video.getTitle())
                else -> listOfNotNull(video.getTitle())
            }

        updateState {
            StatusOverlayState.Visible(
                posterUrl = video.getImageURL().orEmpty(),
                titleLines = titleLines,
                isWatched = !isPartiallyWatched && video.isWatched,
                progressPercent = progressPercent,
                content = video
            )
        }
    }
}
