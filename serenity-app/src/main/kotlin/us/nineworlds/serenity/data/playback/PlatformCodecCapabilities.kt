package us.nineworlds.serenity.data.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import javax.inject.Inject

interface PlatformCodecCapabilities {
    fun isPassthroughSupported(mimeType: String): Boolean
    fun hasAudioDecoder(mimeType: String): Boolean
    fun hasVideoDecoder(mimeType: String): Boolean
}

@OptIn(UnstableApi::class)
class Media3PlatformCodecCapabilities @Inject constructor(private val context: Context) : PlatformCodecCapabilities {

    private val audioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()

    override fun isPassthroughSupported(mimeType: String): Boolean {
        val encodings = PASSTHROUGH_ENCODINGS_BY_MIME[mimeType] ?: return false
        val capabilities = AudioCapabilities.getCapabilities(context, audioAttributes, null)
        return encodings.any(capabilities::supportsEncoding)
    }

    override fun hasAudioDecoder(mimeType: String): Boolean = hasDecoder(mimeType)

    override fun hasVideoDecoder(mimeType: String): Boolean = hasDecoder(mimeType)

    private fun hasDecoder(mimeType: String): Boolean = runCatching {
        MediaCodecUtil.getDecoderInfos(mimeType, false, false).isNotEmpty()
    }.getOrDefault(false)

    private companion object {
        val PASSTHROUGH_ENCODINGS_BY_MIME: Map<String, List<Int>> = mapOf(
            "audio/true-hd" to listOf(C.ENCODING_DOLBY_TRUEHD),
            "audio/vnd.dts.hd" to listOf(C.ENCODING_DTS_HD, C.ENCODING_DTS_UHD_P2),
            "audio/eac3-joc" to listOf(C.ENCODING_E_AC3_JOC),
            "audio/eac3" to listOf(C.ENCODING_E_AC3),
            "audio/vnd.dts" to listOf(C.ENCODING_DTS),
            "audio/ac3" to listOf(C.ENCODING_AC3)
        )
    }
}
