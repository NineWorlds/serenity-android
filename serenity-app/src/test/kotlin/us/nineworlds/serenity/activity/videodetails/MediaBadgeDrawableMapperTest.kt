package us.nineworlds.serenity.activity.videodetails

import assertk.assertThat
import assertk.assertions.isEqualTo
import org.junit.Test
import us.nineworlds.serenity.R

/**
 * Task 4.1 — Unit tests for MediaBadgeDrawableMapper (SPEC-005 Phase 4).
 */
class MediaBadgeDrawableMapperTest {

    private val mapper = MediaBadgeDrawableMapper()

    @Test
    fun `contentRatingDrawable maps MPAA ratings to exact drawable resource IDs`() {
        assertThat(mapper.contentRatingDrawable("G", isTv = false)).isEqualTo(R.drawable.mpaa_g)
        assertThat(mapper.contentRatingDrawable("PG", isTv = false)).isEqualTo(R.drawable.mpaa_pg)
        assertThat(mapper.contentRatingDrawable("PG-13", isTv = false)).isEqualTo(R.drawable.mpaa_pg13)
        assertThat(mapper.contentRatingDrawable("R", isTv = false)).isEqualTo(R.drawable.mpaa_r)
        assertThat(mapper.contentRatingDrawable("NC-17", isTv = false)).isEqualTo(R.drawable.mpaa_nc17)
        assertThat(mapper.contentRatingDrawable("UnknownRating", isTv = false)).isEqualTo(R.drawable.mpaa_nr)
        assertThat(mapper.contentRatingDrawable(null, isTv = false)).isEqualTo(R.drawable.mpaa_nr)
    }

    @Test
    fun `contentRatingDrawable maps TV ratings to exact drawable resource IDs`() {
        assertThat(mapper.contentRatingDrawable("TV-G", isTv = true)).isEqualTo(R.drawable.tvg)
        assertThat(mapper.contentRatingDrawable("TV-PG", isTv = true)).isEqualTo(R.drawable.tvpg)
        assertThat(mapper.contentRatingDrawable("TV-14", isTv = true)).isEqualTo(R.drawable.tv14)
        assertThat(mapper.contentRatingDrawable("TV-MA", isTv = true)).isEqualTo(R.drawable.tvma)
        assertThat(mapper.contentRatingDrawable("TV-Y", isTv = true)).isEqualTo(R.drawable.tvy)
        assertThat(mapper.contentRatingDrawable("TV-Y7", isTv = true)).isEqualTo(R.drawable.tvy7)
        assertThat(mapper.contentRatingDrawable("TV-Y7-FV", isTv = true)).isEqualTo(R.drawable.tvy7)
        assertThat(mapper.contentRatingDrawable("UnknownTV", isTv = true)).isEqualTo(R.drawable.tvnr)
        assertThat(mapper.contentRatingDrawable(null, isTv = true)).isEqualTo(R.drawable.tvnr)
    }

    @Test
    fun `audioCodecDrawable maps legacy audio codecs and returns null for modern formats`() {
        assertThat(mapper.audioCodecDrawable("aac")).isEqualTo(R.drawable.aac)
        assertThat(mapper.audioCodecDrawable("audio/mp4a-latm")).isEqualTo(R.drawable.aac)
        assertThat(mapper.audioCodecDrawable("mp4a-latm")).isEqualTo(R.drawable.aac)
        assertThat(mapper.audioCodecDrawable("mp4a")).isEqualTo(R.drawable.aac)
        assertThat(mapper.audioCodecDrawable("audio/aac")).isEqualTo(R.drawable.aac)
        assertThat(mapper.audioCodecDrawable("ac3")).isEqualTo(R.drawable.ac3)
        assertThat(mapper.audioCodecDrawable("audio/ac3")).isEqualTo(R.drawable.ac3)
        assertThat(mapper.audioCodecDrawable("eac3")).isEqualTo(R.drawable.eac3)
        assertThat(mapper.audioCodecDrawable("dts")).isEqualTo(R.drawable.dts)
        assertThat(mapper.audioCodecDrawable("dca")).isEqualTo(R.drawable.dca)
        assertThat(mapper.audioCodecDrawable("flac")).isEqualTo(R.drawable.flac)
        assertThat(mapper.audioCodecDrawable("mp3")).isEqualTo(R.drawable.mp3)
        assertThat(mapper.audioCodecDrawable("ogg")).isEqualTo(R.drawable.ogg)
        assertThat(mapper.audioCodecDrawable("wma")).isEqualTo(R.drawable.wma)

        assertThat(mapper.audioCodecDrawable("truehd")).isEqualTo(null)
        assertThat(mapper.audioCodecDrawable("opus")).isEqualTo(null)
        assertThat(mapper.audioCodecDrawable(null)).isEqualTo(null)
    }

    @Test
    fun `audioChannelsDrawable maps channel counts and returns null for unmapped values`() {
        assertThat(mapper.audioChannelsDrawable("0")).isEqualTo(R.drawable.audio_0)
        assertThat(mapper.audioChannelsDrawable("1")).isEqualTo(R.drawable.audio_1)
        assertThat(mapper.audioChannelsDrawable("2")).isEqualTo(R.drawable.audio_2)
        assertThat(mapper.audioChannelsDrawable("6")).isEqualTo(R.drawable.audio_6)
        assertThat(mapper.audioChannelsDrawable("8")).isEqualTo(R.drawable.audio_8)

        assertThat(mapper.audioChannelsDrawable("6.1")).isEqualTo(null)
        assertThat(mapper.audioChannelsDrawable(null)).isEqualTo(null)
    }

    @Test
    fun `videoCodecDrawable maps legacy video codecs and returns null for HEVC AV1`() {
        assertThat(mapper.videoCodecDrawable("h264")).isEqualTo(R.drawable.h264)
        assertThat(mapper.videoCodecDrawable("video/h264")).isEqualTo(R.drawable.h264)
        assertThat(mapper.videoCodecDrawable("video/avc")).isEqualTo(R.drawable.h264)
        assertThat(mapper.videoCodecDrawable("avc")).isEqualTo(R.drawable.h264)
        assertThat(mapper.videoCodecDrawable("mpeg2")).isEqualTo(R.drawable.mpeg2video)
        assertThat(mapper.videoCodecDrawable("vc-1")).isEqualTo(R.drawable.vc_1)
        assertThat(mapper.videoCodecDrawable("divx")).isEqualTo(R.drawable.divx)
        assertThat(mapper.videoCodecDrawable("xvid")).isEqualTo(R.drawable.xvid)

        assertThat(mapper.videoCodecDrawable("hevc")).isEqualTo(null)
        assertThat(mapper.videoCodecDrawable("av1")).isEqualTo(null)
        assertThat(mapper.videoCodecDrawable(null)).isEqualTo(null)
    }

    @Test
    fun `resolutionDrawable maps resolutions and returns null for 4K 2160`() {
        assertThat(mapper.resolutionDrawable("480")).isEqualTo(R.drawable.res480)
        assertThat(mapper.resolutionDrawable("576")).isEqualTo(R.drawable.res576)
        assertThat(mapper.resolutionDrawable("720")).isEqualTo(R.drawable.res720)
        assertThat(mapper.resolutionDrawable("1080")).isEqualTo(R.drawable.res1080)
        assertThat(mapper.resolutionDrawable("hd")).isEqualTo(R.drawable.hd)

        assertThat(mapper.resolutionDrawable("2160")).isEqualTo(null)
        assertThat(mapper.resolutionDrawable("4k")).isEqualTo(null)
        assertThat(mapper.resolutionDrawable(null)).isEqualTo(null)
    }

    @Test
    fun `aspectRatioDrawable maps aspect ratios and returns null for unknown values`() {
        assertThat(mapper.aspectRatioDrawable("1.33")).isEqualTo(R.drawable.aspect_1_33)
        assertThat(mapper.aspectRatioDrawable("1.66")).isEqualTo(R.drawable.aspect_1_66)
        assertThat(mapper.aspectRatioDrawable("1.78")).isEqualTo(R.drawable.aspect_1_78)
        assertThat(mapper.aspectRatioDrawable("1.85")).isEqualTo(R.drawable.aspect_1_85)
        assertThat(mapper.aspectRatioDrawable("2.20")).isEqualTo(R.drawable.aspect_2_20)
        assertThat(mapper.aspectRatioDrawable("2.35")).isEqualTo(R.drawable.aspect_2_35)

        assertThat(mapper.aspectRatioDrawable("1.0")).isEqualTo(null)
        assertThat(mapper.aspectRatioDrawable(null)).isEqualTo(null)
    }

    @Test
    fun `input normalization handles mixed case and whitespace`() {
        assertThat(mapper.contentRatingDrawable("  pg-13  ", isTv = false)).isEqualTo(R.drawable.mpaa_pg13)
        assertThat(mapper.contentRatingDrawable(" tv-14  ", isTv = true)).isEqualTo(R.drawable.tv14)
        assertThat(mapper.audioCodecDrawable("  AAC  ")).isEqualTo(R.drawable.aac)
        assertThat(mapper.audioChannelsDrawable(" 6 ")).isEqualTo(R.drawable.audio_6)
        assertThat(mapper.videoCodecDrawable(" H264 ")).isEqualTo(R.drawable.h264)
        assertThat(mapper.resolutionDrawable(" 1080 ")).isEqualTo(R.drawable.res1080)
        assertThat(mapper.aspectRatioDrawable(" 1.78 ")).isEqualTo(R.drawable.aspect_1_78)
    }
}
