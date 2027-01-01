package us.nineworlds.serenity.domain.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import us.nineworlds.serenity.domain.model.PlaybackDebugInfo
import us.nineworlds.serenity.domain.model.TrackOption

interface PlaybackSurfaceHandle

data class PlaybackPosition(val currentPositionMs: Long = 0L, val durationMs: Long = 0L)

data class PlaybackTracks(val audioTracks: List<TrackOption> = emptyList(), val subtitleTracks: List<TrackOption> = emptyList())

interface PlaybackController {
    val surfaceHandle: PlaybackSurfaceHandle
    val position: StateFlow<PlaybackPosition>
    val tracks: StateFlow<PlaybackTracks>
    val isBuffering: StateFlow<Boolean>
    val debugInfo: StateFlow<PlaybackDebugInfo>
    val errors: Flow<String>
    val completed: Flow<Unit>

    fun prepare(streamUrl: String, initialPositionMs: Long = 0L)

    fun play()

    fun pause()

    fun seekTo(positionMs: Long)

    fun selectAudioTrack(track: TrackOption)

    fun selectSubtitleTrack(track: TrackOption?)

    fun stop()

    fun release()
}
