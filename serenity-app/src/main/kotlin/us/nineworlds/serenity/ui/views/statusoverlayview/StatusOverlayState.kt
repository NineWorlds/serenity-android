package us.nineworlds.serenity.ui.views.statusoverlayview

import us.nineworlds.serenity.common.mvi.MviEffect
import us.nineworlds.serenity.common.mvi.MviIntent
import us.nineworlds.serenity.common.mvi.MviViewState
import us.nineworlds.serenity.core.model.VideoContentInfo

/**
 * SPEC-002 Task 2.2 (Phase 2) — MVI contract for the StatusOverlay sub-component.
 *
 * Strangles the legacy Moxy pair (StatusOverlayContract.java /
 * StatusOverlayPresenter.java) with a pure-Kotlin state machine backed by the
 * SPEC-001 kernel [StateDelegateImpl].
 */

/**
 * Immutable UI state for the poster overlay.
 */
sealed interface StatusOverlayState : MviViewState {
    data object Idle : StatusOverlayState

    data class Visible(
        val posterUrl: String,
        val titleLines: List<String>,
        val isWatched: Boolean,
        val progressPercent: Int?,
        val content: VideoContentInfo? = null,
    ) : StatusOverlayState
}

/**
 * User intents / view events for the overlay.
 */
sealed interface StatusOverlayIntent : MviIntent {
    data class BindContent(val video: VideoContentInfo) : StatusOverlayIntent
    data object Refresh : StatusOverlayIntent
    data object Hide : StatusOverlayIntent
}

/**
 * Single-fire side effects. Currently none — reserved so the View can observe
 * [us.nineworlds.serenity.common.mvi.StateDelegate.effect] uniformly.
 */
sealed interface StatusOverlayEffect : MviEffect
