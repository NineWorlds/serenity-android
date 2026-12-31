package us.nineworlds.serenity.activity.playback

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import toothpick.InjectConstructor
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.mvi.StateDelegate
import us.nineworlds.serenity.common.mvi.StateDelegateImpl
import us.nineworlds.serenity.domain.repository.PlaybackRepository

/**
 * Task 3.2 — MVI ViewModel for PlaybackScreen,
 * strangling legacy `ExoplayerPresenter.kt` + `ExoplayerContract.ExoplayerPresenter`.
 *
 * SPEC-01 — implements the kernel presenter contract directly (one class per
 * feature owns state, intents, effects); [StateDelegateImpl] delegation
 * supplies the [MviPresenter] surface.
 */
@InjectConstructor
class PlaybackViewModel(private val playbackRepository: PlaybackRepository) :
    ViewModel(),
    MviPresenter<PlaybackIntent, PlaybackState, PlaybackEffect>,
    StateDelegate<PlaybackState, PlaybackEffect> by StateDelegateImpl(PlaybackState.Loading) {

    /** Injectable auto-hide timeout (settable in tests). */
    internal var hudAutoHideTimeout: Duration = DEFAULT_HUD_AUTO_HIDE_TIMEOUT

    private var lastPrepareIntent: PlaybackIntent.PreparePlayback? = null
    private var hudAutoHideJob: Job? = null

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
                isPlaying = true
            )
        }
        syncHudAutoHideTimer()

        viewModelScope.launch {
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
                duration = intent.durationMs
            )
        }
    }

    private fun togglePlayPause() {
        val current = state.value as? PlaybackState.Playing ?: return
        val newPlaying = !current.isPlaying
        updateState { current.copy(isPlaying = newPlaying) }
        syncHudAutoHideTimer()
        viewModelScope.launch {
            emitEffect(PlaybackEffect.SetPlayerPlayWhenReady(newPlaying))
        }
    }

    private fun seekBy(intent: PlaybackIntent.SeekBy) {
        val current = state.value as? PlaybackState.Playing ?: return
        val maxDuration = if (current.duration > 0) current.duration else Long.MAX_VALUE
        val newPos = (current.currentPosition + intent.deltaMs).coerceIn(0L, maxDuration)
        updateState { current.copy(currentPosition = newPos) }
        syncHudAutoHideTimer()
        viewModelScope.launch {
            emitEffect(PlaybackEffect.SeekPlayerTo(newPos))
        }
    }

    private fun seekTo(intent: PlaybackIntent.SeekTo) {
        val current = state.value as? PlaybackState.Playing ?: return
        val maxDuration = if (current.duration > 0) current.duration else Long.MAX_VALUE
        val newPos = intent.positionMs.coerceIn(0L, maxDuration)
        updateState { current.copy(currentPosition = newPos) }
        syncHudAutoHideTimer()
        viewModelScope.launch {
            emitEffect(PlaybackEffect.SeekPlayerTo(newPos))
        }
    }

    private fun toggleHud(intent: PlaybackIntent.ToggleHud) {
        val current = state.value as? PlaybackState.Playing ?: return
        val newHud = intent.visible ?: !current.isHudVisible
        updateState { current.copy(isHudVisible = newHud) }
        syncHudAutoHideTimer()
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
                isAudioTrackDialogVisible = false
            )
        }
        syncHudAutoHideTimer()
        viewModelScope.launch {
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
                isSubtitleTrackDialogVisible = false
            )
        }
        syncHudAutoHideTimer()
        viewModelScope.launch {
            emitEffect(PlaybackEffect.ApplyTrackSelection(audioTrack = current.selectedAudioTrack, subtitleTrack = intent.track))
        }
    }

    private fun showAudioTrackDialog(intent: PlaybackIntent.ShowAudioTrackDialog) {
        val current = state.value as? PlaybackState.Playing ?: return
        updateState { current.copy(isAudioTrackDialogVisible = intent.show) }
        syncHudAutoHideTimer()
    }

    private fun showSubtitleTrackDialog(intent: PlaybackIntent.ShowSubtitleTrackDialog) {
        val current = state.value as? PlaybackState.Playing ?: return
        updateState { current.copy(isSubtitleTrackDialogVisible = intent.show) }
        syncHudAutoHideTimer()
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
                selectedSubtitleTrack = selSub
            )
        }
    }

    private fun toggleDebugView() {
        val current = state.value as? PlaybackState.Playing ?: return
        updateState { current.copy(isDebugViewVisible = !current.isDebugViewVisible) }
    }

    private fun stopPlayback() {
        hudAutoHideJob?.cancel()
        val current = state.value as? PlaybackState.Playing ?: return
        viewModelScope.launch {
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

    private fun syncHudAutoHideTimer() {
        hudAutoHideJob?.cancel()
        val current = state.value as? PlaybackState.Playing ?: return
        val shouldAutoHide = current.isHudVisible &&
            current.isPlaying &&
            !current.isAudioTrackDialogVisible &&
            !current.isSubtitleTrackDialogVisible &&
            hudAutoHideTimeout > Duration.ZERO
        if (!shouldAutoHide) return

        hudAutoHideJob = viewModelScope.launch {
            delay(hudAutoHideTimeout)
            updateState { state ->
                val playing = state as? PlaybackState.Playing ?: return@updateState state
                if (playing.isHudVisible && playing.isPlaying &&
                    !playing.isAudioTrackDialogVisible && !playing.isSubtitleTrackDialogVisible
                ) {
                    playing.copy(isHudVisible = false)
                } else {
                    playing
                }
            }
        }
    }

    companion object {
        val DEFAULT_HUD_AUTO_HIDE_TIMEOUT: Duration = 5.seconds
    }
}
