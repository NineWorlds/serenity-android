package us.nineworlds.serenity.data.playback

import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import us.nineworlds.serenity.common.rest.SerenityClient
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.domain.model.StreamSource
import us.nineworlds.serenity.domain.repository.DeviceCodecCapabilityResolver
import us.nineworlds.serenity.domain.repository.PlaybackRepository

class PlaybackRepositoryImpl @Inject constructor(private val serenityClient: SerenityClient, private val codecCapabilityResolver: DeviceCodecCapabilityResolver) : PlaybackRepository {

    override fun resolveStreamUrl(video: VideoContentInfo, resumeOffset: Long): StreamSource {
        val directPlayUrl = video.directPlayUrl?.takeIf { it.isNotBlank() }
        val videoSupported = codecCapabilityResolver.isVideoSupported(video.videoCodec)
        val supportedAudioMime = codecCapabilityResolver.resolveAudioSupport(listOfNotNull(video.audioCodec))

        if (directPlayUrl != null && videoSupported && supportedAudioMime != null) {
            return StreamSource(
                url = directPlayUrl,
                isTranscoding = false,
                reason = "Direct Play (video=${video.videoCodec}, audio=$supportedAudioMime)"
            )
        }

        val transcodeReason = when {
            directPlayUrl == null -> "Transcoding (no direct play URL)"
            !videoSupported -> "Transcoding (unsupported video codec=${video.videoCodec})"
            else -> "Transcoding (unsupported audio codec=${video.audioCodec})"
        }
        val transcodeUrl = serenityClient.createTranscodeUrl(
            id = video.id().orEmpty(),
            offset = resumeOffset.toInt()
        )
        return StreamSource(
            url = transcodeUrl,
            isTranscoding = true,
            reason = transcodeReason
        )
    }

    override suspend fun startPlaying(videoId: String): String? = withContext(Dispatchers.IO) {
        val playSessionId = serenityClient.startPlaying(videoId)
        Timber.d("Playback Session Id: $playSessionId")
        playSessionId
    }

    override suspend fun stopPlaying(videoId: String, offset: Long) {
        withContext(Dispatchers.IO) {
            serenityClient.stopPlaying(videoId, offset)
        }
    }

    override suspend fun updatePlaybackPosition(video: VideoContentInfo, playSessionId: String?): Boolean = withContext(Dispatchers.IO) {
        val videoId: String = video.id().orEmpty()
        if (video.isWatched) {
            serenityClient.watched(videoId)
            serenityClient.progress(videoId, "0", playSessionId)
        } else {
            serenityClient.progress(videoId, video.resumeOffset.toString(), playSessionId)
        }
    }

    override suspend fun watched(videoId: String): Boolean = withContext(Dispatchers.IO) {
        serenityClient.watched(videoId)
    }
}
