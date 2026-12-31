package us.nineworlds.serenity.data.playback

import assertk.assertThat
import assertk.assertions.isEqualTo
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.mockk
import org.junit.After
import org.junit.Test
import toothpick.Toothpick
import us.nineworlds.serenity.domain.model.StreamSource

class Media3DeviceCodecCapabilityResolverTest {

    private val platformCapabilities: PlatformCodecCapabilities = mockk()

    @After
    fun tearDown() {
        clearAllMocks()
        Toothpick.reset()
    }

    @Test
    fun `StreamSource exposes fields and h264 normalizes to video avc`() {
        val source = StreamSource(
            url = "https://srv/v.mkv",
            isTranscoding = false,
            reason = "Direct Play"
        )
        val resolver = Media3DeviceCodecCapabilityResolver(platformCapabilities)

        assertThat(source.url).isEqualTo("https://srv/v.mkv")
        assertThat(source.isTranscoding).isEqualTo(false)
        assertThat(source.reason).isEqualTo("Direct Play")
        assertThat(resolver.normalizeVideoMimeType("h264")).isEqualTo("video/avc")
    }

    @Test
    fun `normalizeVideoMimeType normalizes Emby and Jellyfin video codecs case-insensitively`() {
        val resolver = Media3DeviceCodecCapabilityResolver(platformCapabilities)

        assertThat(resolver.normalizeVideoMimeType("H264")).isEqualTo("video/avc")
        assertThat(resolver.normalizeVideoMimeType("avc")).isEqualTo("video/avc")
        assertThat(resolver.normalizeVideoMimeType("h265")).isEqualTo("video/hevc")
        assertThat(resolver.normalizeVideoMimeType("HEVC")).isEqualTo("video/hevc")
        assertThat(resolver.normalizeVideoMimeType("video/hevc")).isEqualTo("video/hevc")
        assertThat(resolver.normalizeVideoMimeType("av1")).isEqualTo("video/av01")
        assertThat(resolver.normalizeVideoMimeType("AV01")).isEqualTo("video/av01")
        assertThat(resolver.normalizeVideoMimeType("vp9")).isEqualTo("video/x-vnd.on2.vp9")
        assertThat(resolver.normalizeVideoMimeType("VP8")).isEqualTo("video/x-vnd.on2.vp8")
        assertThat(resolver.normalizeVideoMimeType("vc1")).isEqualTo("video/wvc1")
        assertThat(resolver.normalizeVideoMimeType("WVC1")).isEqualTo("video/wvc1")
        assertThat(resolver.normalizeVideoMimeType("mpeg2")).isEqualTo("video/mpeg2")
        assertThat(resolver.normalizeVideoMimeType("MPEG4")).isEqualTo("video/mp4v-es")
        assertThat(resolver.normalizeVideoMimeType("dolby-vision")).isEqualTo("video/dolby-vision")
        assertThat(resolver.normalizeVideoMimeType("dvhe")).isEqualTo("video/dolby-vision")
        assertThat(resolver.normalizeVideoMimeType("DVH1")).isEqualTo("video/dolby-vision")
        assertThat(resolver.normalizeVideoMimeType(null)).isEqualTo(null)
        assertThat(resolver.normalizeVideoMimeType("unknown")).isEqualTo(null)
    }

    @Test
    fun `normalizeAudioMimeType normalizes Emby and Jellyfin audio codecs case-insensitively`() {
        val resolver = Media3DeviceCodecCapabilityResolver(platformCapabilities)

        assertThat(resolver.normalizeAudioMimeType("truehd")).isEqualTo("audio/true-hd")
        assertThat(resolver.normalizeAudioMimeType("MLP")).isEqualTo("audio/true-hd")
        assertThat(resolver.normalizeAudioMimeType("dts-hd")).isEqualTo("audio/vnd.dts.hd")
        assertThat(resolver.normalizeAudioMimeType("DTSHD")).isEqualTo("audio/vnd.dts.hd")
        assertThat(resolver.normalizeAudioMimeType("eac3")).isEqualTo("audio/eac3")
        assertThat(resolver.normalizeAudioMimeType("ec-3")).isEqualTo("audio/eac3")
        assertThat(resolver.normalizeAudioMimeType("E-AC-3")).isEqualTo("audio/eac3")
        assertThat(resolver.normalizeAudioMimeType("dd+")).isEqualTo("audio/eac3")
        assertThat(resolver.normalizeAudioMimeType("audio/eac3")).isEqualTo("audio/eac3")
        assertThat(resolver.normalizeAudioMimeType("dts")).isEqualTo("audio/vnd.dts")
        assertThat(resolver.normalizeAudioMimeType("DCA")).isEqualTo("audio/vnd.dts")
        assertThat(resolver.normalizeAudioMimeType("ac3")).isEqualTo("audio/ac3")
        assertThat(resolver.normalizeAudioMimeType("FLAC")).isEqualTo("audio/flac")
        assertThat(resolver.normalizeAudioMimeType("opus")).isEqualTo("audio/opus")
        assertThat(resolver.normalizeAudioMimeType("AAC")).isEqualTo("audio/mp4a-latm")
        assertThat(resolver.normalizeAudioMimeType("audio/mp4a-latm")).isEqualTo("audio/mp4a-latm")
        assertThat(resolver.normalizeAudioMimeType("mp3")).isEqualTo("audio/mpeg")
        assertThat(resolver.normalizeAudioMimeType("VORBIS")).isEqualTo("audio/vorbis")
        assertThat(resolver.normalizeAudioMimeType("pcm")).isEqualTo("audio/raw")
        assertThat(resolver.normalizeAudioMimeType("LPCM")).isEqualTo("audio/raw")
        assertThat(resolver.normalizeAudioMimeType(null)).isEqualTo(null)
        assertThat(resolver.normalizeAudioMimeType("unknown")).isEqualTo(null)
    }

    @Test
    fun `preferredAudioMimeTypes ranks supported passthrough before native decode and omits unsupported codecs`() {
        every { platformCapabilities.isPassthroughSupported(any()) } returns false
        every { platformCapabilities.isPassthroughSupported("audio/true-hd") } returns true
        every { platformCapabilities.isPassthroughSupported("audio/eac3") } returns true
        every { platformCapabilities.hasAudioDecoder(any()) } returns false
        every { platformCapabilities.hasAudioDecoder("audio/mp4a-latm") } returns true

        val resolver = Media3DeviceCodecCapabilityResolver(platformCapabilities)

        assertThat(resolver.preferredAudioMimeTypes()).isEqualTo(
            listOf("audio/true-hd", "audio/eac3", "audio/mp4a-latm")
        )
    }

    @Test
    fun `isAudioSupported selects AAC fallback when higher-tier codecs are unsupported`() {
        every { platformCapabilities.isPassthroughSupported(any()) } returns false
        every { platformCapabilities.hasAudioDecoder(any()) } returns false
        every { platformCapabilities.hasAudioDecoder("audio/mp4a-latm") } returns true

        val resolver = Media3DeviceCodecCapabilityResolver(platformCapabilities)

        assertThat(resolver.isAudioSupported(listOf("truehd", "aac"))).isEqualTo(true)
        assertThat(resolver.resolveAudioSupport(listOf("truehd", "aac"))).isEqualTo("audio/mp4a-latm")
        assertThat(resolver.isAudioSupported(listOf("truehd", "dts"))).isEqualTo(false)
        assertThat(resolver.resolveAudioSupport(listOf("truehd", "dts"))).isEqualTo(null)
    }

    @Test
    fun `isVideoSupported delegates normalized MIME to PlatformCodecCapabilities and returns false when unsupported`() {
        every { platformCapabilities.hasVideoDecoder("video/hevc") } returns true
        every { platformCapabilities.hasVideoDecoder("video/av01") } returns false

        val resolver = Media3DeviceCodecCapabilityResolver(platformCapabilities)

        assertThat(resolver.isVideoSupported("h265")).isEqualTo(true)
        assertThat(resolver.isVideoSupported("HEVC")).isEqualTo(true)
        assertThat(resolver.isVideoSupported("av1")).isEqualTo(false)
        assertThat(resolver.isVideoSupported("unknown")).isEqualTo(false)
        assertThat(resolver.isVideoSupported(null)).isEqualTo(false)
    }
}
