package us.nineworlds.serenity.data.playback

import javax.inject.Inject
import us.nineworlds.serenity.domain.repository.DeviceCodecCapabilityResolver

class Media3DeviceCodecCapabilityResolver @Inject constructor(private val platformCapabilities: PlatformCodecCapabilities) : DeviceCodecCapabilityResolver {

    override fun normalizeVideoMimeType(codec: String?): String? = normalizeToken(codec, prefix = "video/")?.let(VIDEO_MIME_BY_CODEC::get)

    override fun normalizeAudioMimeType(codec: String?): String? = normalizeToken(codec, prefix = "audio/")?.let(AUDIO_MIME_BY_CODEC::get)

    override fun preferredAudioMimeTypes(): List<String> {
        val passthrough = PASSTHROUGH_AUDIO_RANKING.filter(platformCapabilities::isPassthroughSupported)
        val nativeDecode = NATIVE_DECODE_AUDIO_RANKING.filter(platformCapabilities::hasAudioDecoder)
        return (passthrough + nativeDecode).distinct()
    }

    override fun isVideoSupported(codec: String?): Boolean = normalizeVideoMimeType(codec)?.let(platformCapabilities::hasVideoDecoder) ?: false

    override fun resolveAudioSupport(availableCodecs: Collection<String?>): String? {
        val availableMimes = availableCodecs.mapNotNull(::normalizeAudioMimeType).toSet()
        if (availableMimes.isEmpty()) return null

        val rankedMatch = preferredAudioMimeTypes().firstOrNull(availableMimes::contains)
        if (rankedMatch != null) return rankedMatch

        return availableMimes.firstOrNull { mime ->
            platformCapabilities.isPassthroughSupported(mime) || platformCapabilities.hasAudioDecoder(mime)
        }
    }

    private fun normalizeToken(codec: String?, prefix: String): String? = codec
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.lowercase()
        ?.removePrefix(prefix)

    private companion object {
        val PASSTHROUGH_AUDIO_RANKING: List<String> = listOf(
            "audio/true-hd",
            "audio/vnd.dts.hd",
            "audio/eac3-joc",
            "audio/eac3",
            "audio/vnd.dts",
            "audio/ac3"
        )

        val NATIVE_DECODE_AUDIO_RANKING: List<String> = listOf(
            "audio/flac",
            "audio/opus",
            "audio/mp4a-latm",
            "audio/mpeg"
        )
        val VIDEO_MIME_BY_CODEC: Map<String, String> = mapOf(
            "h264" to "video/avc",
            "avc" to "video/avc",
            "avc1" to "video/avc",
            "h265" to "video/hevc",
            "hevc" to "video/hevc",
            "hev1" to "video/hevc",
            "hvc1" to "video/hevc",
            "av1" to "video/av01",
            "av01" to "video/av01",
            "vp9" to "video/x-vnd.on2.vp9",
            "x-vnd.on2.vp9" to "video/x-vnd.on2.vp9",
            "vp8" to "video/x-vnd.on2.vp8",
            "x-vnd.on2.vp8" to "video/x-vnd.on2.vp8",
            "vc1" to "video/wvc1",
            "wvc1" to "video/wvc1",
            "mpeg2" to "video/mpeg2",
            "mpeg2video" to "video/mpeg2",
            "mpeg4" to "video/mp4v-es",
            "mp4v-es" to "video/mp4v-es",
            "mp4v" to "video/mp4v-es",
            "dolby-vision" to "video/dolby-vision",
            "dvhe" to "video/dolby-vision",
            "dvh1" to "video/dolby-vision"
        )

        val AUDIO_MIME_BY_CODEC: Map<String, String> = mapOf(
            "truehd" to "audio/true-hd",
            "true-hd" to "audio/true-hd",
            "mlp" to "audio/true-hd",
            "dts-hd" to "audio/vnd.dts.hd",
            "dtshd" to "audio/vnd.dts.hd",
            "vnd.dts.hd" to "audio/vnd.dts.hd",
            "eac3" to "audio/eac3",
            "ec-3" to "audio/eac3",
            "e-ac-3" to "audio/eac3",
            "dd+" to "audio/eac3",
            "dts" to "audio/vnd.dts",
            "dca" to "audio/vnd.dts",
            "vnd.dts" to "audio/vnd.dts",
            "ac3" to "audio/ac3",
            "ac-3" to "audio/ac3",
            "flac" to "audio/flac",
            "opus" to "audio/opus",
            "aac" to "audio/mp4a-latm",
            "mp4a" to "audio/mp4a-latm",
            "mp4a-latm" to "audio/mp4a-latm",
            "mp3" to "audio/mpeg",
            "mpeg" to "audio/mpeg",
            "vorbis" to "audio/vorbis",
            "pcm" to "audio/raw",
            "lpcm" to "audio/raw",
            "raw" to "audio/raw"
        )
    }
}
