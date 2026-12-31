package us.nineworlds.serenity.data.playback

import assertk.assertThat
import assertk.assertions.isEqualTo
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import toothpick.Toothpick
import us.nineworlds.serenity.common.rest.SerenityClient
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.domain.repository.DeviceCodecCapabilityResolver

class PlaybackRepositoryImplTest {

    private val serenityClient: SerenityClient = mockk()
    private val codecCapabilityResolver: DeviceCodecCapabilityResolver = mockk()
    private val video: VideoContentInfo = mockk()

    @After
    fun tearDown() {
        clearAllMocks()
        Toothpick.reset()
    }

    @Test
    fun `resolveStreamUrl returns Direct Play StreamSource when video and audio codecs are supported`() {
        every { video.directPlayUrl } returns "https://server/Videos/42/stream.mkv"
        every { video.videoCodec } returns "hevc"
        every { video.audioCodec } returns "aac"
        every { codecCapabilityResolver.isVideoSupported("hevc") } returns true
        every { codecCapabilityResolver.resolveAudioSupport(listOf("aac")) } returns "audio/mp4a-latm"

        val repository = PlaybackRepositoryImpl(serenityClient, codecCapabilityResolver)

        val result = repository.resolveStreamUrl(video, 0L)

        assertThat(result.url).isEqualTo("https://server/Videos/42/stream.mkv")
        assertThat(result.isTranscoding).isEqualTo(false)
        verify(exactly = 0) { serenityClient.createTranscodeUrl(any(), any(), any()) }
    }

    @Test
    fun `resolveStreamUrl falls back to transcode URL when video codec is unsupported`() {
        every { video.id() } returns "42"
        every { video.directPlayUrl } returns "https://server/Videos/42/stream.mkv"
        every { video.videoCodec } returns "av1"
        every { video.audioCodec } returns "aac"
        every { codecCapabilityResolver.isVideoSupported("av1") } returns false
        every { codecCapabilityResolver.resolveAudioSupport(listOf("aac")) } returns "audio/mp4a-latm"
        every { serenityClient.createTranscodeUrl("42", 120_000) } returns "https://server/Videos/42/master.m3u8"

        val repository = PlaybackRepositoryImpl(serenityClient, codecCapabilityResolver)

        val result = repository.resolveStreamUrl(video, 120_000L)

        assertThat(result.url).isEqualTo("https://server/Videos/42/master.m3u8")
        assertThat(result.isTranscoding).isEqualTo(true)
        verify(exactly = 1) { serenityClient.createTranscodeUrl("42", 120_000) }
    }

    @Test
    fun `resolveStreamUrl falls back to transcode URL when audio codec is unsupported`() {
        every { video.id() } returns "99"
        every { video.directPlayUrl } returns "https://server/Videos/99/stream.mkv"
        every { video.videoCodec } returns "h264"
        every { video.audioCodec } returns "dts"
        every { codecCapabilityResolver.isVideoSupported("h264") } returns true
        every { codecCapabilityResolver.resolveAudioSupport(listOf("dts")) } returns null
        every { serenityClient.createTranscodeUrl("99", 120_000) } returns "https://server/Videos/99/master.m3u8"

        val repository = PlaybackRepositoryImpl(serenityClient, codecCapabilityResolver)

        val result = repository.resolveStreamUrl(video, 120_000L)

        assertThat(result.url).isEqualTo("https://server/Videos/99/master.m3u8")
        assertThat(result.isTranscoding).isEqualTo(true)
        verify(exactly = 1) { serenityClient.createTranscodeUrl("99", 120_000) }
    }

    @Test
    fun `startPlaying, stopPlaying, and watched delegate to SerenityClient`() = runTest {
        every { serenityClient.startPlaying("vid-1") } returns "session-1"
        every { serenityClient.stopPlaying("vid-1", 45_000L) } just runs
        every { serenityClient.watched("vid-1") } returns true

        val repository = PlaybackRepositoryImpl(serenityClient, codecCapabilityResolver)

        val sessionId = repository.startPlaying("vid-1")
        repository.stopPlaying("vid-1", 45_000L)
        repository.watched("vid-1")

        assertThat(sessionId).isEqualTo("session-1")
        verify(exactly = 1) { serenityClient.startPlaying("vid-1") }
        verify(exactly = 1) { serenityClient.stopPlaying("vid-1", 45_000L) }
        verify(exactly = 1) { serenityClient.watched("vid-1") }
    }

    @Test
    fun `updatePlaybackPosition marks watched and resets progress when video is watched`() = runTest {
        every { video.id() } returns "vid-2"
        every { video.isWatched } returns true
        every { serenityClient.watched("vid-2") } returns true
        every { serenityClient.progress("vid-2", "0", "session-2") } returns true

        val repository = PlaybackRepositoryImpl(serenityClient, codecCapabilityResolver)

        repository.updatePlaybackPosition(video, "session-2")

        verify(exactly = 1) { serenityClient.watched("vid-2") }
        verify(exactly = 1) { serenityClient.progress("vid-2", "0", "session-2") }
    }

    @Test
    fun `updatePlaybackPosition reports resumeOffset progress when video is unwatched`() = runTest {
        every { video.id() } returns "vid-3"
        every { video.isWatched } returns false
        every { video.resumeOffset } returns 65_000
        every { serenityClient.progress("vid-3", "65000", "session-3") } returns true

        val repository = PlaybackRepositoryImpl(serenityClient, codecCapabilityResolver)

        repository.updatePlaybackPosition(video, "session-3")

        verify(exactly = 0) { serenityClient.watched(any()) }
        verify(exactly = 1) { serenityClient.progress("vid-3", "65000", "session-3") }
    }
}
