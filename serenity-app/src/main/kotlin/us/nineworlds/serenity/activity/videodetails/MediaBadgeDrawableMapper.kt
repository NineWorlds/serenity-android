package us.nineworlds.serenity.activity.videodetails

import androidx.annotation.DrawableRes
import us.nineworlds.serenity.R

/**
 * SPEC-005 Phase 4 — Pure @DrawableRes mapper converting media metadata tokens
 * (content rating, resolution, video/audio codecs, channels, aspect ratio) to legacy drawable resource IDs
 * or returning null for modern formats without drawables (HEVC, AV1, TrueHD, 4K).
 */
class MediaBadgeDrawableMapper {

    @DrawableRes
    fun contentRatingDrawable(rating: String?, isTv: Boolean): Int {
        val normalized = rating?.trim()?.uppercase()
        if (isTv || normalized?.startsWith("TV") == true) {
            return when (normalized) {
                "TV-G", "TVG" -> R.drawable.tvg
                "TV-PG", "TVPG" -> R.drawable.tvpg
                "TV-14", "TV14" -> R.drawable.tv14
                "TV-MA", "TVMA" -> R.drawable.tvma
                "TV-Y", "TVY" -> R.drawable.tvy
                "TV-Y7", "TVY7", "TV-Y7-FV", "TVY7FV" -> R.drawable.tvy7
                else -> R.drawable.tvnr
            }
        }
        return when (normalized) {
            "G" -> R.drawable.mpaa_g
            "PG" -> R.drawable.mpaa_pg
            "PG-13", "PG13" -> R.drawable.mpaa_pg13
            "R" -> R.drawable.mpaa_r
            "NC-17", "NC17" -> R.drawable.mpaa_nc17
            else -> R.drawable.mpaa_nr
        }
    }

    @DrawableRes
    fun audioCodecDrawable(codec: String?): Int? {
        val normalized = codec?.trim()?.lowercase()?.removePrefix("audio/") ?: return null
        return AUDIO_CODEC_DRAWABLES[normalized]
    }

    @DrawableRes
    fun audioChannelsDrawable(channels: String?): Int? = when (channels?.trim()?.lowercase()) {
        "0" -> R.drawable.audio_0
        "1" -> R.drawable.audio_1
        "2" -> R.drawable.audio_2
        "6" -> R.drawable.audio_6
        "8" -> R.drawable.audio_8
        else -> null
    }

    @DrawableRes
    fun videoCodecDrawable(codec: String?): Int? {
        val normalized = codec?.trim()?.lowercase()?.removePrefix("video/") ?: return null
        return VIDEO_CODEC_DRAWABLES[normalized]
    }

    private companion object {
        private val AUDIO_CODEC_DRAWABLES: Map<String, Int> = mapOf(
            "aac" to R.drawable.aac,
            "mp4a-latm" to R.drawable.aac,
            "mp4a" to R.drawable.aac,
            "mp4a.40.2" to R.drawable.aac,
            "ac3" to R.drawable.ac3,
            "ac-3" to R.drawable.ac3,
            "aif" to R.drawable.aif,
            "aifc" to R.drawable.aifc,
            "aiff" to R.drawable.aiff,
            "ape" to R.drawable.ape,
            "avc" to R.drawable.avc,
            "cdda" to R.drawable.cdda,
            "dca" to R.drawable.dca,
            "dts" to R.drawable.dts,
            "vnd.dts" to R.drawable.dts,
            "eac3" to R.drawable.eac3,
            "ec-3" to R.drawable.eac3,
            "e-ac-3" to R.drawable.eac3,
            "flac" to R.drawable.flac,
            "mp1" to R.drawable.mp1,
            "mp2" to R.drawable.mp2,
            "mp3" to R.drawable.mp3,
            "mpeg" to R.drawable.mp3,
            "ogg" to R.drawable.ogg,
            "vorbis" to R.drawable.ogg,
            "wma" to R.drawable.wma,
        )

        private val VIDEO_CODEC_DRAWABLES: Map<String, Int> = mapOf(
            "divx" to R.drawable.divx,
            "div3" to R.drawable.div3,
            "vc-1" to R.drawable.vc_1,
            "vc1" to R.drawable.vc_1,
            "wvc1" to R.drawable.vc_1,
            "h264" to R.drawable.h264,
            "mpeg4" to R.drawable.h264,
            "avc" to R.drawable.h264,
            "avc1" to R.drawable.h264,
            "mpeg2" to R.drawable.mpeg2video,
            "mpeg2video" to R.drawable.mpeg2video,
            "mpeg1" to R.drawable.mpeg1video,
            "xvid" to R.drawable.xvid,
        )
    }

    @DrawableRes
    fun resolutionDrawable(res: String?): Int? = when (res?.trim()?.lowercase()) {
        "sd", "480" -> R.drawable.res480
        "576" -> R.drawable.res576
        "720" -> R.drawable.res720
        "1080" -> R.drawable.res1080
        "hd" -> R.drawable.hd
        else -> null
    }

    @DrawableRes
    fun aspectRatioDrawable(ratio: String?): Int? = when (ratio?.trim()) {
        "1.33" -> R.drawable.aspect_1_33
        "1.66" -> R.drawable.aspect_1_66
        "1.78" -> R.drawable.aspect_1_78
        "1.85" -> R.drawable.aspect_1_85
        "2.20" -> R.drawable.aspect_2_20
        "2.35" -> R.drawable.aspect_2_35
        else -> null
    }
}
