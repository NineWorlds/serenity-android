package us.nineworlds.serenity.domain.repository

import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.domain.model.StreamSource

/**
 * Domain contract for resolving playable media stream URLs (Direct Play vs. server transcode)
 * and reporting playback session lifecycle and watch progress to the active media server.
 */
interface PlaybackRepository {

    /**
     * Resolves the optimal [StreamSource] for [video] at [resumeOffset], preferring Direct Play
     * when device codec capabilities support the video and at least one audio track, and falling
     * back to a server transcode URL otherwise.
     */
    fun resolveStreamUrl(video: VideoContentInfo, resumeOffset: Long = 0L): StreamSource

    /** Starts a server playback session for [videoId] and returns the session identifier if provided. */
    suspend fun startPlaying(videoId: String): String?

    /** Notifies the server that playback of [videoId] stopped at [offset] milliseconds. */
    suspend fun stopPlaying(videoId: String, offset: Long)

    /** Reports watch progress or completion for [video] within the optional [playSessionId]. */
    suspend fun updatePlaybackPosition(video: VideoContentInfo, playSessionId: String? = null): Boolean

    /** Marks [videoId] as watched on the server. */
    suspend fun watched(videoId: String): Boolean
}
