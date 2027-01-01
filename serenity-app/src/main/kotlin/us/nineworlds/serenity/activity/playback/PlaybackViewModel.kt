package us.nineworlds.serenity.activity.playback

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import toothpick.InjectConstructor
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.mvi.StateDelegate
import us.nineworlds.serenity.common.mvi.StateDelegateImpl
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.domain.model.PlaybackDebugInfo
import us.nineworlds.serenity.domain.model.StreamSource
import us.nineworlds.serenity.domain.repository.PlaybackController
import us.nineworlds.serenity.domain.repository.PlaybackPreferencesRepository
import us.nineworlds.serenity.domain.repository.PlaybackRepository
import us.nineworlds.serenity.domain.repository.PlaybackSurfaceHandle
import us.nineworlds.serenity.domain.repository.VideoQueueRepository

/**
 * Task 3.2 — MVI ViewModel for PlaybackScreen,
 * strangling legacy `ExoplayerPresenter.kt` + `ExoplayerContract.ExoplayerPresenter`.
 *
 * SPEC-01 — implements the kernel presenter contract directly (one class per
 * feature owns state, intents, effects); [StateDelegateImpl] delegation
 * supplies the [MviPresenter] surface.
 */
@InjectConstructor
class PlaybackViewModel(
    private val playbackRepository: PlaybackRepository,
    private val playbackController: PlaybackController,
    private val videoQueueRepository: VideoQueueRepository,
    private val playbackPreferencesRepository: PlaybackPreferencesRepository
) : ViewModel(),
    MviPresenter<PlaybackIntent, PlaybackState, PlaybackEffect>,
    StateDelegate<PlaybackState, PlaybackEffect> by StateDelegateImpl(PlaybackState.Loading) {

    val surfaceHandle: PlaybackSurfaceHandle
        get() = playbackController.surfaceHandle

    /** Injectable auto-hide timeout (loaded from preferences, settable in tests). */
    internal var hudAutoHideTimeout: Duration = playbackPreferencesRepository.hudAutoHideTimeout()

    private var lastPrepareIntent: PlaybackIntent.PreparePlayback? = null
    private var currentStreamSource: StreamSource? = null
    private var hudAutoHideJob: Job? = null
    private var progressSyncJob: Job? = null
    private var controllerObserverJob: Job? = null
    private var isBackgrounded: Boolean = false
    private var backgroundedPositionMs: Long = 0L
    private var hasReportedWatched: Boolean = false
    private var hasAutoSelectedSubtitle: Boolean = false

    init {
        observeController()
    }

    private fun observeController() {
        controllerObserverJob = viewModelScope.launch {
            launch {
                playbackController.position.collect { pos ->
                    if (pos.durationMs > 0L || pos.currentPositionMs > 0L) {
                        updatePosition(
                            PlaybackIntent.UpdatePosition(
                                positionMs = pos.currentPositionMs,
                                durationMs = pos.durationMs
                            )
                        )
                    }
                }
            }
            launch {
                playbackController.tracks.collect { tracks ->
                    if (tracks.audioTracks.isNotEmpty() || tracks.subtitleTracks.isNotEmpty()) {
                        updateTracks(
                            PlaybackIntent.UpdateTracks(
                                audioTracks = tracks.audioTracks,
                                subtitleTracks = tracks.subtitleTracks
                            )
                        )
                    }
                }
            }
            launch {
                playbackController.errors.collect { message ->
                    hudAutoHideJob?.cancel()
                    progressSyncJob?.cancel()
                    updateState { PlaybackState.Error(message) }
                    emitEffect(PlaybackEffect.ShowError(message))
                }
            }
            launch {
                playbackController.isBuffering.collect { buffering ->
                    updateState { state ->
                        (state as? PlaybackState.Playing)?.copy(isBuffering = buffering) ?: state
                    }
                }
            }
            launch {
                playbackController.debugInfo.collect { snapshot ->
                    updateState { state ->
                        (state as? PlaybackState.Playing)?.let { playing ->
                            playing.copy(debugInfo = mergeDebugInfo(snapshot, playing.video, currentStreamSource))
                        } ?: state
                    }
                }
            }
            launch {
                playbackController.completed.collect {
                    advanceToNext(markWatched = true)
                }
            }
        }
    }

    fun startFromQueue(autoResume: Boolean = false) {
        val video = videoQueueRepository.pollNext()
        if (video == null) {
            viewModelScope.launch { emitEffect(PlaybackEffect.PlaybackEnded) }
            return
        }
        processIntent(
            PlaybackIntent.PreparePlayback(
                video = video,
                initialPosition = 0L,
                autoResume = autoResume
            )
        )
    }

    override fun processIntent(intent: PlaybackIntent) {
        when (intent) {
            is PlaybackIntent.PreparePlayback -> preparePlayback(intent)
            is PlaybackIntent.UpdatePosition -> updatePosition(intent)
            is PlaybackIntent.TogglePlayPause -> togglePlayPause()
            is PlaybackIntent.SeekBy -> seekBy(intent)
            is PlaybackIntent.SeekTo -> seekTo(intent)
            is PlaybackIntent.SeekBackward -> seekByDelta(-playbackPreferencesRepository.skipBackwardMs())
            is PlaybackIntent.SeekForward -> seekByDelta(playbackPreferencesRepository.skipForwardMs())
            is PlaybackIntent.SeekToPercentage -> seekToPercentage(intent.digit)
            is PlaybackIntent.ToggleHud -> toggleHud(intent)
            is PlaybackIntent.SelectAudioTrack -> selectAudioTrack(intent)
            is PlaybackIntent.SelectSubtitleTrack -> selectSubtitleTrack(intent)
            is PlaybackIntent.ShowAudioTrackDialog -> showAudioTrackDialog(intent)
            is PlaybackIntent.ShowSubtitleTrackDialog -> showSubtitleTrackDialog(intent)
            is PlaybackIntent.UpdateTracks -> updateTracks(intent)
            is PlaybackIntent.ToggleDebugView -> toggleDebugView()
            is PlaybackIntent.Previous -> playPrevious()
            is PlaybackIntent.Next -> advanceToNext(markWatched = false)
            is PlaybackIntent.OnBackgrounded -> onBackgrounded()
            is PlaybackIntent.OnForegrounded -> onForegrounded()
            is PlaybackIntent.StopPlayback -> stopPlayback()
            is PlaybackIntent.Retry -> retry()
        }
    }

    private fun preparePlayback(intent: PlaybackIntent.PreparePlayback) {
        lastPrepareIntent = intent
        isBackgrounded = false
        hasReportedWatched = false
        hasAutoSelectedSubtitle = false
        val initialPosition = when {
            intent.initialPosition > 0L -> intent.initialPosition
            intent.autoResume -> intent.video.resumeOffset.toLong().coerceAtLeast(0L)
            else -> 0L
        }

        val streamSource = try {
            playbackRepository.resolveStreamUrl(intent.video, initialPosition)
        } catch (ex: Exception) {
            val msg = ex.message ?: "Failed to resolve stream URL"
            progressSyncJob?.cancel()
            updateState { PlaybackState.Error(msg) }
            viewModelScope.launch { emitEffect(PlaybackEffect.ShowError(msg)) }
            return
        }
        currentStreamSource = streamSource

        updateState {
            PlaybackState.Playing(
                video = intent.video,
                currentPosition = initialPosition,
                isPlaying = true,
                debugInfo = mergeDebugInfo(PlaybackDebugInfo(), intent.video, streamSource),
                hasNext = videoQueueRepository.hasNext(),
                hasPrevious = videoQueueRepository.hasPrevious()
            )
        }
        playbackController.prepare(streamSource.url, initialPosition)
        syncHudAutoHideTimer()
        syncProgressSyncTimer()

        viewModelScope.launch {
            try {
                val sessionId = playbackRepository.startPlaying(intent.video.id().orEmpty())
                updateState {
                    (it as? PlaybackState.Playing)?.copy(playSessionId = sessionId) ?: it
                }
            } catch (ex: Exception) {
                val msg = ex.message ?: "Failed to start playback"
                progressSyncJob?.cancel()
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
        syncProgressSyncTimer()
        if (newPlaying) {
            playbackController.play()
        } else {
            playbackController.pause()
        }
    }

    private fun seekBy(intent: PlaybackIntent.SeekBy) {
        seekByDelta(intent.deltaMs)
    }

    private fun seekByDelta(deltaMs: Long) {
        val current = state.value as? PlaybackState.Playing ?: return
        seekToClamped(current.currentPosition + deltaMs)
    }

    private fun seekTo(intent: PlaybackIntent.SeekTo) {
        seekToClamped(intent.positionMs)
    }

    private fun seekToPercentage(digit: Int) {
        val current = state.value as? PlaybackState.Playing ?: return
        if (digit !in 0..9 || current.duration <= 0L) return
        seekToClamped((current.duration * digit) / 10L)
    }

    private fun seekToClamped(targetPositionMs: Long) {
        val current = state.value as? PlaybackState.Playing ?: return
        val maxDuration = if (current.duration > 0L) current.duration else Long.MAX_VALUE
        val clamped = targetPositionMs.coerceIn(0L, maxDuration)
        updateState { current.copy(currentPosition = clamped) }
        syncHudAutoHideTimer()
        playbackController.seekTo(clamped)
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
        playbackController.selectAudioTrack(intent.track)
    }

    private fun selectSubtitleTrack(intent: PlaybackIntent.SelectSubtitleTrack) {
        val current = state.value as? PlaybackState.Playing ?: return
        hasAutoSelectedSubtitle = true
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
        playbackController.selectSubtitleTrack(intent.track)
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
        val formattedAudio = intent.audioTracks.map(::formatTrackLabel)
        var formattedSubtitles = intent.subtitleTracks.map(::formatTrackLabel)
        val selAudio = formattedAudio.firstOrNull { it.isSelected } ?: current.selectedAudioTrack
        var selSub = formattedSubtitles.firstOrNull { it.isSelected } ?: current.selectedSubtitleTrack

        if (!hasAutoSelectedSubtitle && formattedSubtitles.isNotEmpty()) {
            hasAutoSelectedSubtitle = true
            if (playbackPreferencesRepository.isAutomaticSubtitleSelectionEnabled()) {
                val preferredLang = playbackPreferencesRepository.preferredSubtitleLanguage()
                if (!preferredLang.isNullOrBlank()) {
                    val matched = formattedSubtitles.firstOrNull { matchesLanguage(it.language, preferredLang) }
                    if (matched != null) {
                        val selectedTrack = matched.copy(isSelected = true)
                        formattedSubtitles = formattedSubtitles.map {
                            it.copy(isSelected = it.id == selectedTrack.id)
                        }
                        selSub = selectedTrack
                        playbackController.selectSubtitleTrack(selectedTrack)
                    }
                }
            }
        }

        updateState {
            current.copy(
                availableAudioTracks = formattedAudio,
                selectedAudioTrack = selAudio,
                availableSubtitleTracks = formattedSubtitles,
                selectedSubtitleTrack = selSub
            )
        }
    }

    private fun matchesLanguage(trackLanguage: String, preferredLanguage: String): Boolean {
        if (trackLanguage.equals(preferredLanguage, ignoreCase = true)) return true
        val trackNormalized = Locale.forLanguageTag(trackLanguage).language
        val preferredNormalized = Locale.forLanguageTag(preferredLanguage).language
        return trackNormalized.isNotBlank() && trackNormalized.equals(preferredNormalized, ignoreCase = true)
    }

    private fun formatTrackLabel(track: TrackOption): TrackOption {
        if (track.label.isNotBlank()) return track
        val lang = track.language.takeIf { it.isNotBlank() } ?: return track
        val display = Locale.forLanguageTag(lang).displayLanguage
        return if (display.isNotBlank()) track.copy(label = display) else track
    }

    private fun toggleDebugView() {
        val current = state.value as? PlaybackState.Playing ?: return
        updateState { current.copy(isDebugViewVisible = !current.isDebugViewVisible) }
    }

    private fun playPrevious() {
        val current = state.value as? PlaybackState.Playing ?: return
        if (current.currentPosition > PREVIOUS_RESTART_THRESHOLD_MS) {
            seekTo(PlaybackIntent.SeekTo(0L))
            return
        }
        val previousVideo = videoQueueRepository.previous()
        if (previousVideo != null) {
            preparePlayback(
                PlaybackIntent.PreparePlayback(
                    video = previousVideo,
                    initialPosition = 0L,
                    autoResume = false
                )
            )
        } else {
            seekTo(PlaybackIntent.SeekTo(0L))
        }
    }

    private fun advanceToNext(markWatched: Boolean) {
        val current = state.value as? PlaybackState.Playing ?: return
        hudAutoHideJob?.cancel()
        progressSyncJob?.cancel()
        current.video.resumeOffset = current.currentPosition.toInt()
        val nextVideo = videoQueueRepository.pollNext()
        val shouldMarkWatched = markWatched && !hasReportedWatched
        if (shouldMarkWatched) {
            hasReportedWatched = true
        }
        viewModelScope.launch {
            try {
                playbackRepository.stopPlaying(current.video.id().orEmpty(), current.currentPosition)
                if (shouldMarkWatched) {
                    playbackRepository.watched(current.video.id().orEmpty())
                } else if (!markWatched) {
                    playbackRepository.updatePlaybackPosition(current.video, current.playSessionId)
                }
            } catch (_: Exception) {
            }
            if (nextVideo == null) {
                playbackController.release()
                emitEffect(PlaybackEffect.PlaybackEnded)
            }
        }
        if (nextVideo != null) {
            preparePlayback(
                PlaybackIntent.PreparePlayback(
                    video = nextVideo,
                    initialPosition = 0L,
                    autoResume = false
                )
            )
        }
    }

    private fun onBackgrounded() {
        val current = state.value as? PlaybackState.Playing ?: return
        if (isBackgrounded) return
        isBackgrounded = true
        backgroundedPositionMs = current.currentPosition
        hudAutoHideJob?.cancel()
        progressSyncJob?.cancel()
        current.video.resumeOffset = current.currentPosition.toInt()
        playbackController.release()
        updateState { current.copy(isPlaying = false) }
        viewModelScope.launch {
            try {
                playbackRepository.stopPlaying(current.video.id().orEmpty(), current.currentPosition)
                playbackRepository.updatePlaybackPosition(current.video, current.playSessionId)
            } catch (_: Exception) {
            }
        }
    }

    private fun onForegrounded() {
        if (!isBackgrounded) return
        val current = state.value as? PlaybackState.Playing ?: return
        isBackgrounded = false
        val resumePosition = backgroundedPositionMs.coerceAtLeast(0L)
        val streamSource = try {
            playbackRepository.resolveStreamUrl(current.video, resumePosition)
        } catch (ex: Exception) {
            val msg = ex.message ?: "Failed to resolve stream URL"
            progressSyncJob?.cancel()
            updateState { PlaybackState.Error(msg) }
            viewModelScope.launch { emitEffect(PlaybackEffect.ShowError(msg)) }
            return
        }
        currentStreamSource = streamSource
        updateState {
            current.copy(
                currentPosition = resumePosition,
                isPlaying = true,
                debugInfo = mergeDebugInfo(current.debugInfo, current.video, streamSource)
            )
        }
        playbackController.prepare(streamSource.url, resumePosition)
        syncHudAutoHideTimer()
        syncProgressSyncTimer()
        if (current.playSessionId == null) {
            viewModelScope.launch {
                try {
                    val sessionId = playbackRepository.startPlaying(current.video.id().orEmpty())
                    updateState {
                        (it as? PlaybackState.Playing)?.copy(playSessionId = sessionId) ?: it
                    }
                } catch (ex: Exception) {
                    val msg = ex.message ?: "Failed to start playback"
                    progressSyncJob?.cancel()
                    updateState { PlaybackState.Error(msg) }
                    emitEffect(PlaybackEffect.ShowError(msg))
                }
            }
        }
    }

    private fun stopPlayback() {
        hudAutoHideJob?.cancel()
        progressSyncJob?.cancel()
        val current = state.value as? PlaybackState.Playing ?: return
        current.video.resumeOffset = current.currentPosition.toInt()
        viewModelScope.launch {
            withContext(NonCancellable) {
                withTimeoutOrNull(STOP_SYNC_TIMEOUT) {
                    try {
                        playbackRepository.stopPlaying(current.video.id().orEmpty(), current.currentPosition)
                        playbackRepository.updatePlaybackPosition(current.video, current.playSessionId)
                    } catch (_: Exception) {
                    }
                }
            }
            playbackController.release()
            emitEffect(PlaybackEffect.PlaybackEnded)
        }
    }

    private fun retry() {
        lastPrepareIntent?.let { preparePlayback(it) }
    }

    public override fun onCleared() {
        controllerObserverJob?.cancel()
        hudAutoHideJob?.cancel()
        progressSyncJob?.cancel()
        playbackController.release()
        super.onCleared()
    }

    private fun mergeDebugInfo(snapshot: PlaybackDebugInfo, video: VideoContentInfo, streamSource: StreamSource?): PlaybackDebugInfo = snapshot.copy(
        isTranscoding = streamSource?.isTranscoding ?: false,
        originalVideoCodec = video.videoCodec,
        originalAudioCodec = video.audioCodec
    )

    private fun syncProgressSyncTimer() {
        progressSyncJob?.cancel()
        val current = state.value as? PlaybackState.Playing ?: return
        if (!current.isPlaying || isBackgrounded) return

        progressSyncJob = viewModelScope.launch {
            while (isActive) {
                delay(PROGRESS_SYNC_INTERVAL)
                reportPeriodicProgress()
            }
        }
    }

    private suspend fun reportPeriodicProgress() {
        val playing = state.value as? PlaybackState.Playing ?: return
        if (!playing.isPlaying || isBackgrounded) return
        playing.video.resumeOffset = playing.currentPosition.toInt()
        val isPastWatchedThreshold = playing.duration > 0L &&
            playing.currentPosition.toDouble() / playing.duration.toDouble() > WATCHED_THRESHOLD
        try {
            if (isPastWatchedThreshold) {
                if (!hasReportedWatched) {
                    hasReportedWatched = true
                    playbackRepository.watched(playing.video.id().orEmpty())
                }
            } else {
                playbackRepository.updatePlaybackPosition(playing.video, playing.playSessionId)
            }
        } catch (_: Exception) {
        }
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
        val PROGRESS_SYNC_INTERVAL: Duration = 10.seconds
        val STOP_SYNC_TIMEOUT: Duration = 2.seconds
        const val WATCHED_THRESHOLD: Double = 0.90
        const val PREVIOUS_RESTART_THRESHOLD_MS: Long = 5_000L
    }
}
