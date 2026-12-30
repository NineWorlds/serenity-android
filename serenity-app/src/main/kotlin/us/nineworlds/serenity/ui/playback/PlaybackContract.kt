package us.nineworlds.serenity.ui.playback

import us.nineworlds.serenity.common.mvi.MviEffect
import us.nineworlds.serenity.common.mvi.MviIntent
import us.nineworlds.serenity.common.mvi.MviViewState
import us.nineworlds.serenity.core.model.VideoContentInfo

/**
 * Task 3.2 — MVI contract for PlaybackScreen & Media3 PlayerSurface,
 * strangling legacy `ExoplayerVideoActivity.kt` + `ExoplayerPresenter.kt` + `ExoplayerContract.kt`.
 */

data class TrackOption(
    val id: String,
    val language: String = "",
    val label: String = "",
    val isSelected: Boolean = false,
    val groupIndex: Int = 0,
    val trackIndex: Int = 0,
)

sealed interface PlaybackState : MviViewState {

    data object Loading : PlaybackState

    data class Playing(
        val video: VideoContentInfo,
        val playSessionId: String? = null,
        val currentPosition: Long = 0L,
        val duration: Long = 0L,
        val isPlaying: Boolean = true,
        val isHudVisible: Boolean = true,
        val availableAudioTracks: List<TrackOption> = emptyList(),
        val selectedAudioTrack: TrackOption? = null,
        val availableSubtitleTracks: List<TrackOption> = emptyList(),
        val selectedSubtitleTrack: TrackOption? = null,
        val isAudioTrackDialogVisible: Boolean = false,
        val isSubtitleTrackDialogVisible: Boolean = false,
        val isDebugViewVisible: Boolean = false,
    ) : PlaybackState

    data class Error(val message: String) : PlaybackState
}

sealed interface PlaybackIntent : MviIntent {

    data class PreparePlayback(
        val video: VideoContentInfo,
        val initialPosition: Long = 0L,
    ) : PlaybackIntent

    data class UpdatePosition(
        val positionMs: Long,
        val durationMs: Long,
    ) : PlaybackIntent

    data object TogglePlayPause : PlaybackIntent

    data class SeekBy(
        val deltaMs: Long,
    ) : PlaybackIntent

    data class SeekTo(
        val positionMs: Long,
    ) : PlaybackIntent

    data class ToggleHud(
        val visible: Boolean? = null,
    ) : PlaybackIntent

    data class SelectAudioTrack(
        val track: TrackOption,
    ) : PlaybackIntent

    data class SelectSubtitleTrack(
        val track: TrackOption?,
    ) : PlaybackIntent

    data class ShowAudioTrackDialog(
        val show: Boolean,
    ) : PlaybackIntent

    data class ShowSubtitleTrackDialog(
        val show: Boolean,
    ) : PlaybackIntent

    data class UpdateTracks(
        val audioTracks: List<TrackOption>,
        val subtitleTracks: List<TrackOption>,
    ) : PlaybackIntent

    data object ToggleDebugView : PlaybackIntent

    data object StopPlayback : PlaybackIntent

    data object Retry : PlaybackIntent
}

sealed interface PlaybackEffect : MviEffect {

    data class ApplyTrackSelection(
        val audioTrack: TrackOption? = null,
        val subtitleTrack: TrackOption? = null,
    ) : PlaybackEffect

    data class SeekPlayerTo(
        val positionMs: Long,
    ) : PlaybackEffect

    data class SetPlayerPlayWhenReady(
        val playWhenReady: Boolean,
    ) : PlaybackEffect

    data class ShowError(
        val message: String,
    ) : PlaybackEffect

    data object PlaybackEnded : PlaybackEffect
}
