package us.nineworlds.serenity.ui.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.mvi.StateDelegate
import us.nineworlds.serenity.common.mvi.StateDelegateImpl
import us.nineworlds.serenity.ui.video.player.PlaybackRepository

/**
 * Task 3.2 — MVI ViewModel for PlaybackScreen,
 * strangling legacy `ExoplayerPresenter.kt` + `ExoplayerContract.ExoplayerPresenter`.
 *
 * SPEC-01 — implements the kernel presenter contract directly (one class per
 * feature owns state, intents, effects); [StateDelegateImpl] delegation
 * supplies the [MviPresenter] surface.
 */
class PlaybackViewModel(
    private val playbackRepository: PlaybackRepository,
    private val scope: CoroutineScope,
    private val delegate: StateDelegate<PlaybackState, PlaybackEffect> =
        StateDelegateImpl(PlaybackState.Loading),
) : MviPresenter<PlaybackIntent, PlaybackState, PlaybackEffect>,
    StateDelegate<PlaybackState, PlaybackEffect> by delegate {

    private var lastPrepareIntent: PlaybackIntent.PreparePlayback? = null

    override fun processIntent(intent: PlaybackIntent) {
        when (intent) {
            is PlaybackIntent.PreparePlayback -> preparePlayback(intent)
            is PlaybackIntent.UpdatePosition -> updatePosition(intent)
            is PlaybackIntent.TogglePlayPause -> togglePlayPause()
            is PlaybackIntent.SeekBy -> seekBy(intent)
            is PlaybackIntent.SeekTo -> seekTo(intent)
            is PlaybackIntent.ToggleHud -> toggleHud(intent)
            is PlaybackIntent.SelectAudioTrack -> selectAudioTrack(intent)
            is PlaybackIntent.SelectSubtitleTrack -> selectSubtitleTrack(intent)
            is PlaybackIntent.ShowAudioTrackDialog -> showAudioTrackDialog(intent)
            is PlaybackIntent.ShowSubtitleTrackDialog -> showSubtitleTrackDialog(intent)
            is PlaybackIntent.UpdateTracks -> updateTracks(intent)
            is PlaybackIntent.ToggleDebugView -> toggleDebugView()
            is PlaybackIntent.StopPlayback -> stopPlayback()
            is PlaybackIntent.Retry -> retry()
        }
    }

    private fun preparePlayback(intent: PlaybackIntent.PreparePlayback) {
        lastPrepareIntent = intent
        val initialPosition = if (intent.initialPosition > 0) {
            intent.initialPosition
        } else {
            intent.video.resumeOffset.toLong().coerceAtLeast(0L)
        }

        updateState {
            PlaybackState.Playing(
                video = intent.video,
                currentPosition = initialPosition,
                isPlaying = true,
            )
        }

        scope.launch {
            try {
                val sessionId = playbackRepository.startPlaying(intent.video.id().orEmpty())
                updateState {
                    (it as? PlaybackState.Playing)?.copy(playSessionId = sessionId) ?: it
                }
            } catch (ex: Exception) {
                val msg = ex.message ?: "Failed to start playback"
                updateState { PlaybackState.Error(msg) }
                emitEffect(PlaybackEffect.ShowError(msg))
            }
        }
    }

    private fun updatePosition(intent: PlaybackIntent.UpdatePosition) {
        val current = state.value as? PlaybackState.Playing ?: return
        updateState {
            current.copy(
                currentPosition = intent.positionMs,
                duration = intent.durationMs,
            )
        }
    }

    private fun togglePlayPause() {
        val current = state.value as? PlaybackState.Playing ?: return
        val newPlaying = !current.isPlaying
        updateState { current.copy(isPlaying = newPlaying) }
        scope.launch {
            emitEffect(PlaybackEffect.SetPlayerPlayWhenReady(newPlaying))
        }
    }

    private fun seekBy(intent: PlaybackIntent.SeekBy) {
        val current = state.value as? PlaybackState.Playing ?: return
        val maxDuration = if (current.duration > 0) current.duration else Long.MAX_VALUE
        val newPos = (current.currentPosition + intent.deltaMs).coerceIn(0L, maxDuration)
        updateState { current.copy(currentPosition = newPos) }
        scope.launch {
            emitEffect(PlaybackEffect.SeekPlayerTo(newPos))
        }
    }

    private fun seekTo(intent: PlaybackIntent.SeekTo) {
        val current = state.value as? PlaybackState.Playing ?: return
        val maxDuration = if (current.duration > 0) current.duration else Long.MAX_VALUE
        val newPos = intent.positionMs.coerceIn(0L, maxDuration)
        updateState { current.copy(currentPosition = newPos) }
        scope.launch {
            emitEffect(PlaybackEffect.SeekPlayerTo(newPos))
        }
    }

    private fun toggleHud(intent: PlaybackIntent.ToggleHud) {
        val current = state.value as? PlaybackState.Playing ?: return
        val newHud = intent.visible ?: !current.isHudVisible
        updateState { current.copy(isHudVisible = newHud) }
    }

    private fun selectAudioTrack(intent: PlaybackIntent.SelectAudioTrack) {
        val current = state.value as? PlaybackState.Playing ?: return
        val updatedTracks = current.availableAudioTracks.map {
            it.copy(isSelected = it.id == intent.track.id)
        }
        updateState {
            current.copy(
                availableAudioTracks = updatedTracks,
                selectedAudioTrack = intent.track,
                isAudioTrackDialogVisible = false,
            )
        }
        scope.launch {
            emitEffect(PlaybackEffect.ApplyTrackSelection(audioTrack = intent.track, subtitleTrack = current.selectedSubtitleTrack))
        }
    }

    private fun selectSubtitleTrack(intent: PlaybackIntent.SelectSubtitleTrack) {
        val current = state.value as? PlaybackState.Playing ?: return
        val updatedTracks = current.availableSubtitleTracks.map {
            it.copy(isSelected = intent.track != null && it.id == intent.track.id)
        }
        updateState {
            current.copy(
                availableSubtitleTracks = updatedTracks,
                selectedSubtitleTrack = intent.track,
                isSubtitleTrackDialogVisible = false,
            )
        }
        scope.launch {
            emitEffect(PlaybackEffect.ApplyTrackSelection(audioTrack = current.selectedAudioTrack, subtitleTrack = intent.track))
        }
    }

    private fun showAudioTrackDialog(intent: PlaybackIntent.ShowAudioTrackDialog) {
        val current = state.value as? PlaybackState.Playing ?: return
        updateState { current.copy(isAudioTrackDialogVisible = intent.show) }
    }

    private fun showSubtitleTrackDialog(intent: PlaybackIntent.ShowSubtitleTrackDialog) {
        val current = state.value as? PlaybackState.Playing ?: return
        updateState { current.copy(isSubtitleTrackDialogVisible = intent.show) }
    }

    private fun updateTracks(intent: PlaybackIntent.UpdateTracks) {
        val current = state.value as? PlaybackState.Playing ?: return
        val selAudio = intent.audioTracks.firstOrNull { it.isSelected } ?: current.selectedAudioTrack
        val selSub = intent.subtitleTracks.firstOrNull { it.isSelected } ?: current.selectedSubtitleTrack
        updateState {
            current.copy(
                availableAudioTracks = intent.audioTracks,
                selectedAudioTrack = selAudio,
                availableSubtitleTracks = intent.subtitleTracks,
                selectedSubtitleTrack = selSub,
            )
        }
    }

    private fun toggleDebugView() {
        val current = state.value as? PlaybackState.Playing ?: return
        updateState { current.copy(isDebugViewVisible = !current.isDebugViewVisible) }
    }

    private fun stopPlayback() {
        val current = state.value as? PlaybackState.Playing ?: return
        scope.launch {
            try {
                playbackRepository.stopPlaying(current.video.id().orEmpty(), current.currentPosition)
                playbackRepository.updatePlaybackPosition(current.video, current.playSessionId)
            } catch (ignored: Exception) {
            }
            emitEffect(PlaybackEffect.PlaybackEnded)
        }
    }

    private fun retry() {
        lastPrepareIntent?.let { preparePlayback(it) }
    }
}
