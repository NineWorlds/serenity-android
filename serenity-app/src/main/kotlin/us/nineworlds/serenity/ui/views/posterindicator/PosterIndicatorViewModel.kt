package us.nineworlds.serenity.ui.views.posterindicator

import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.mvi.StateDelegate
import us.nineworlds.serenity.common.mvi.StateDelegateImpl
import us.nineworlds.serenity.core.model.VideoContentInfo

/**
 * SPEC-002 Task 3.2 (Phase 3) — MVI kernel for the poster progress/focus
 * indicator, extracted from legacy
 * `AbstractPosterImageViewHolder.toggleProgressIndicator` /
 * `toggleWatchedIndicator`.
 *
 * Mirrors the Slice 1 [us.nineworlds.serenity.ui.views.statusoverlayview.StatusOverlayViewModel]
 * pattern: intents in, immutable state out, no Android dependencies.
 *
 * SPEC-01 — implements the kernel presenter contract directly (one class per
 * feature owns state, intents, effects); [StateDelegateImpl] delegation
 * supplies the [MviPresenter] surface.
 */
class PosterIndicatorViewModel(
    private val delegate: StateDelegate<PosterIndicatorState, PosterIndicatorEffect> =
        StateDelegateImpl(PosterIndicatorState.Hidden),
) : MviPresenter<PosterIndicatorIntent, PosterIndicatorState, PosterIndicatorEffect>,
    StateDelegate<PosterIndicatorState, PosterIndicatorEffect> by delegate {

    override fun processIntent(intent: PosterIndicatorIntent) {
        when (intent) {
            is PosterIndicatorIntent.BindVideo -> bindVideo(intent.video)
            is PosterIndicatorIntent.BindProgress -> bindProgress(dividend = intent.dividend, divisor = intent.divisor)
            PosterIndicatorIntent.Focus -> focus(true)
            PosterIndicatorIntent.Unfocus -> focus(false)
            PosterIndicatorIntent.Hide -> update { PosterIndicatorState.Hidden }
        }
    }

    private fun bindVideo(video: VideoContentInfo) {
        if (!video.isPartiallyWatched && !video.isWatched) {
            update { PosterIndicatorState.Hidden }
        } else if (video.isWatched) {
            update {
                PosterIndicatorState.Visible(
                    posterUrl = video.getImageURL().orEmpty(),
                    title = video.getTitle().orEmpty(),
                    progressFraction = null,
                    isWatched = true,
                )
            }
        } else {
            bindProgress(
                posterUrl = video.getImageURL().orEmpty(),
                title = video.getTitle().orEmpty(),
                dividend = video.resumeOffset,
                divisor = video.duration,
            )
        }
    }

    private fun bindProgress(
        posterUrl: String = "",
        title: String = "",
        dividend: Int,
        divisor: Int,
    ) {
        if (divisor <= 0) {
            update { PosterIndicatorState.Hidden }
            return
        }
        val fraction = dividend.toFloat() / divisor.toFloat()
        val floored = if (fraction < 0.1f) 0.1f else fraction
        update {
            PosterIndicatorState.Visible(
                posterUrl = posterUrl,
                title = title,
                progressFraction = floored,
                isWatched = false,
            )
        }
    }

    private fun focus(isFocused: Boolean) {
        val current = currentState
        if (current is PosterIndicatorState.Visible) {
            updateState { state ->
                if (state is PosterIndicatorState.Visible) {
                    state.copy(isFocused = isFocused)
                } else {
                    state
                }
            }
        }
    }

    private fun update(transform: (PosterIndicatorState) -> PosterIndicatorState) {
        updateState(transform)
    }
}
