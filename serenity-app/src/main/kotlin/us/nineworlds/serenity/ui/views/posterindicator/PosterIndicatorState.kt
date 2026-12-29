package us.nineworlds.serenity.ui.views.posterindicator

import us.nineworlds.serenity.common.mvi.MviEffect
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.common.mvi.MviIntent
import us.nineworlds.serenity.common.mvi.MviViewState

/**
 * Immutable UI state for the poster progress/focus indicator.
 */
sealed interface PosterIndicatorState : MviViewState {
    data object Hidden : PosterIndicatorState

    data class Visible(
        val posterUrl: String = "",
        val title: String = "",
        val progressFraction: Float? = null,
        val isWatched: Boolean = false,
        val isFocused: Boolean = false,
    ) : PosterIndicatorState
}

/**
 * User intents / view events for the indicator.
 */
sealed interface PosterIndicatorIntent : MviIntent {
    data class BindVideo(val video: VideoContentInfo) : PosterIndicatorIntent
    data class BindProgress(val dividend: Int, val divisor: Int) : PosterIndicatorIntent
    data object Focus : PosterIndicatorIntent
    data object Unfocus : PosterIndicatorIntent
    data object Hide : PosterIndicatorIntent
}

/**
 * Single-fire side effects. Currently none — reserved so the View can observe
 * [us.nineworlds.serenity.common.mvi.StateDelegate.effect] uniformly.
 */
sealed interface PosterIndicatorEffect : MviEffect
