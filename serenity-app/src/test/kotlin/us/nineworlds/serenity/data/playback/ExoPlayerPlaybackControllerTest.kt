package us.nineworlds.serenity.data.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.hasSize
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isTrue
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import toothpick.Toothpick
import us.nineworlds.serenity.domain.repository.DeviceCodecCapabilityResolver
import us.nineworlds.serenity.domain.repository.PlaybackController
import us.nineworlds.serenity.domain.repository.PlaybackPosition

@OptIn(ExperimentalCoroutinesApi::class)
@androidx.annotation.OptIn(UnstableApi::class)
class ExoPlayerPlaybackControllerTest {

    private val codecCapabilityResolver: DeviceCodecCapabilityResolver = mockk()
    private val mockPlayer: Player = mockk()

    @After
    fun tearDown() {
        clearAllMocks()
        Toothpick.reset()
    }

    @Test
    fun `surfaceHandle implements Media3PlayerProvider emits player on prepare and null on release`() = runTest(UnconfinedTestDispatcher()) {
        every { codecCapabilityResolver.preferredAudioMimeTypes() } returns listOf("audio/mp4a-latm")
        every { mockPlayer.addListener(any()) } just runs
        every { mockPlayer.removeListener(any()) } just runs
        every { mockPlayer.release() } just runs
        every { mockPlayer.currentPosition } returns 0L
        every { mockPlayer.duration } returns 0L

        var preparedUrl: String? = null
        var preparedPositionMs: Long? = null

        val controller: PlaybackController = ExoPlayerPlaybackController(
            playerFactory = { _, _ ->
                ManagedMedia3Player(
                    player = mockPlayer,
                    disableTunneling = {},
                    prepareStream = { url, positionMs ->
                        preparedUrl = url
                        preparedPositionMs = positionMs
                    }
                )
            },
            codecCapabilityResolver = codecCapabilityResolver,
            tunnelingEnabledByDefault = false,
            pollingDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        assertThat(controller.surfaceHandle).isInstanceOf(Media3PlayerProvider::class)
        val provider = controller.surfaceHandle as Media3PlayerProvider
        assertThat(provider.player.value).isNull()

        controller.prepare("https://server/Videos/42/stream.mkv", 12_000L)

        assertThat(provider.player.value).isEqualTo(mockPlayer)
        assertThat(preparedUrl).isEqualTo("https://server/Videos/42/stream.mkv")
        assertThat(preparedPositionMs).isEqualTo(12_000L)

        controller.release()

        assertThat(provider.player.value).isNull()
        verify(exactly = 1) { mockPlayer.release() }
    }

    @Test
    fun `onPlayerError with decoder or audio track init failure while tunneling enabled disables tunneling and re-prepares without fatal error`() = runTest(UnconfinedTestDispatcher()) {
        listOf(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED
        ).forEach { errorCode ->
            val listenerSlot = slot<Player.Listener>()
            every { codecCapabilityResolver.preferredAudioMimeTypes() } returns listOf("audio/mp4a-latm")
            every { mockPlayer.addListener(capture(listenerSlot)) } just runs
            every { mockPlayer.removeListener(any()) } just runs
            every { mockPlayer.release() } just runs
            every { mockPlayer.currentPosition } returns 45_000L
            every { mockPlayer.duration } returns 120_000L

            var tunnelingDisabledCount = 0
            val preparedCalls = mutableListOf<Pair<String, Long>>()

            val controller = ExoPlayerPlaybackController(
                playerFactory = { _, _ ->
                    ManagedMedia3Player(
                        player = mockPlayer,
                        disableTunneling = { tunnelingDisabledCount++ },
                        prepareStream = { url, pos -> preparedCalls.add(url to pos) }
                    )
                },
                codecCapabilityResolver = codecCapabilityResolver,
                tunnelingEnabledByDefault = true,
                pollingDispatcher = UnconfinedTestDispatcher(testScheduler)
            )

            controller.errors.test {
                controller.prepare("https://server/Videos/42/stream.mkv", 10_000L)

                val error = PlaybackException("init failed", null, errorCode)
                listenerSlot.captured.onPlayerError(error)

                assertThat(tunnelingDisabledCount).isEqualTo(1)
                assertThat(preparedCalls).isEqualTo(
                    listOf(
                        "https://server/Videos/42/stream.mkv" to 10_000L,
                        "https://server/Videos/42/stream.mkv" to 45_000L
                    )
                )
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
            controller.release()
        }
    }

    @Test
    fun `onPlayerError with tunneling disabled emits fatal error message`() = runTest(UnconfinedTestDispatcher()) {
        val listenerSlot = slot<Player.Listener>()
        every { codecCapabilityResolver.preferredAudioMimeTypes() } returns listOf("audio/mp4a-latm")
        every { mockPlayer.addListener(capture(listenerSlot)) } just runs
        every { mockPlayer.removeListener(any()) } just runs
        every { mockPlayer.release() } just runs
        every { mockPlayer.currentPosition } returns 0L
        every { mockPlayer.duration } returns 0L

        val controller = ExoPlayerPlaybackController(
            playerFactory = { _, _ ->
                ManagedMedia3Player(
                    player = mockPlayer,
                    disableTunneling = {},
                    prepareStream = { _, _ -> }
                )
            },
            codecCapabilityResolver = codecCapabilityResolver,
            tunnelingEnabledByDefault = false,
            pollingDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        controller.errors.test {
            controller.prepare("https://server/Videos/42/stream.mkv", 0L)
            val error = PlaybackException("network timeout", null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT)
            listenerSlot.captured.onPlayerError(error)

            assertThat(awaitItem()).isEqualTo("network timeout")
            cancelAndIgnoreRemainingEvents()
        }
        controller.release()
    }

    @Test
    fun `onPlaybackStateChanged toggles isBuffering and emits completed on STATE_ENDED`() = runTest(UnconfinedTestDispatcher()) {
        val listenerSlot = slot<Player.Listener>()
        every { codecCapabilityResolver.preferredAudioMimeTypes() } returns listOf("audio/mp4a-latm")
        every { mockPlayer.addListener(capture(listenerSlot)) } just runs
        every { mockPlayer.removeListener(any()) } just runs
        every { mockPlayer.release() } just runs
        every { mockPlayer.currentPosition } returns 0L
        every { mockPlayer.duration } returns 0L

        val controller = ExoPlayerPlaybackController(
            playerFactory = { _, _ ->
                ManagedMedia3Player(
                    player = mockPlayer,
                    disableTunneling = {},
                    prepareStream = { _, _ -> }
                )
            },
            codecCapabilityResolver = codecCapabilityResolver,
            tunnelingEnabledByDefault = false,
            pollingDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        controller.completed.test {
            controller.prepare("https://server/Videos/42/stream.mkv", 0L)

            listenerSlot.captured.onPlaybackStateChanged(Player.STATE_BUFFERING)
            assertThat(controller.isBuffering.value).isTrue()
            assertThat(controller.debugInfo.value.playbackState).isEqualTo("BUFFERING")

            listenerSlot.captured.onPlaybackStateChanged(Player.STATE_READY)
            assertThat(controller.isBuffering.value).isFalse()
            assertThat(controller.debugInfo.value.playbackState).isEqualTo("READY")

            listenerSlot.captured.onPlaybackStateChanged(Player.STATE_ENDED)
            assertThat(controller.isBuffering.value).isFalse()
            assertThat(awaitItem()).isEqualTo(Unit)
            cancelAndIgnoreRemainingEvents()
        }
        controller.release()
    }

    @Test
    fun `onTracksChanged emits audio and subtitle TrackOptions and PlaybackDebugInfo snapshot`() = runTest(UnconfinedTestDispatcher()) {
        val listenerSlot = slot<Player.Listener>()
        every { codecCapabilityResolver.preferredAudioMimeTypes() } returns listOf("audio/mp4a-latm")
        every { mockPlayer.addListener(capture(listenerSlot)) } just runs
        every { mockPlayer.removeListener(any()) } just runs
        every { mockPlayer.release() } just runs
        every { mockPlayer.currentPosition } returns 0L
        every { mockPlayer.duration } returns 0L

        val videoFormat = Format.Builder()
            .setId("v1")
            .setSampleMimeType("video/hevc")
            .setWidth(1920)
            .setHeight(1080)
            .setAverageBitrate(8_000_000)
            .build()
        val audioFormat = Format.Builder()
            .setId("a1")
            .setSampleMimeType("audio/eac3")
            .setLanguage("en")
            .setLabel("English 5.1")
            .build()
        val textFormat = Format.Builder()
            .setId("t1")
            .setSampleMimeType("application/x-subrip")
            .setLanguage("es")
            .setLabel("Spanish")
            .build()

        val videoGroup = Tracks.Group(
            TrackGroup("v", videoFormat),
            false,
            intArrayOf(C.FORMAT_HANDLED),
            booleanArrayOf(true)
        )
        val audioGroup = Tracks.Group(
            TrackGroup("a", audioFormat),
            false,
            intArrayOf(C.FORMAT_HANDLED),
            booleanArrayOf(true)
        )
        val textGroup = Tracks.Group(
            TrackGroup("t", textFormat),
            false,
            intArrayOf(C.FORMAT_HANDLED),
            booleanArrayOf(false)
        )
        val tracks = Tracks(listOf(videoGroup, audioGroup, textGroup))

        val controller = ExoPlayerPlaybackController(
            playerFactory = { _, _ ->
                ManagedMedia3Player(
                    player = mockPlayer,
                    disableTunneling = {},
                    prepareStream = { _, _ -> }
                )
            },
            codecCapabilityResolver = codecCapabilityResolver,
            tunnelingEnabledByDefault = false,
            pollingDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        controller.prepare("https://server/Videos/42/stream.mkv", 0L)
        listenerSlot.captured.onTracksChanged(tracks)

        assertThat(controller.tracks.value.audioTracks).hasSize(1)
        assertThat(controller.tracks.value.audioTracks[0].label).isEqualTo("English 5.1")
        assertThat(controller.tracks.value.audioTracks[0].isSelected).isTrue()
        assertThat(controller.tracks.value.audioTracks[0].groupIndex).isEqualTo(1)

        assertThat(controller.tracks.value.subtitleTracks).hasSize(1)
        assertThat(controller.tracks.value.subtitleTracks[0].language).isEqualTo("es")
        assertThat(controller.tracks.value.subtitleTracks[0].isSelected).isFalse()
        assertThat(controller.tracks.value.subtitleTracks[0].groupIndex).isEqualTo(2)

        val debug = controller.debugInfo.value
        assertThat(debug.videoCodec).isEqualTo("video/hevc")
        assertThat(debug.audioCodec).isEqualTo("audio/eac3")
        assertThat(debug.videoWidth).isEqualTo(1920)
        assertThat(debug.videoHeight).isEqualTo(1080)
        assertThat(debug.bitrateKbps).isEqualTo(8000)

        controller.release()
    }

    @Test
    fun `position flow emits periodic updates while prepared and stops on release`() = runTest {
        var currentPos = 1_000L
        every { codecCapabilityResolver.preferredAudioMimeTypes() } returns listOf("audio/mp4a-latm")
        every { mockPlayer.addListener(any()) } just runs
        every { mockPlayer.removeListener(any()) } just runs
        every { mockPlayer.release() } just runs
        every { mockPlayer.currentPosition } answers {
            val value = currentPos
            currentPos += 1_000L
            value
        }
        every { mockPlayer.duration } returns 120_000L

        val controller = ExoPlayerPlaybackController(
            playerFactory = { _, _ ->
                ManagedMedia3Player(
                    player = mockPlayer,
                    disableTunneling = {},
                    prepareStream = { _, _ -> }
                )
            },
            codecCapabilityResolver = codecCapabilityResolver,
            tunnelingEnabledByDefault = false,
            pollingDispatcher = StandardTestDispatcher(testScheduler)
        )

        controller.prepare("https://server/Videos/42/stream.mkv", 1_000L)
        runCurrent()
        assertThat(controller.position.value).isEqualTo(PlaybackPosition(1_000L, 120_000L))

        advanceTimeBy(1_000L)
        runCurrent()
        assertThat(controller.position.value).isEqualTo(PlaybackPosition(2_000L, 120_000L))

        controller.release()
        val positionAtRelease = controller.position.value

        advanceTimeBy(5_000L)
        runCurrent()
        assertThat(controller.position.value).isEqualTo(positionAtRelease)
    }

    @Test
    fun `playback commands delegate to underlying player and track selection callbacks`() = runTest(UnconfinedTestDispatcher()) {
        every { codecCapabilityResolver.preferredAudioMimeTypes() } returns listOf("audio/mp4a-latm")
        every { mockPlayer.addListener(any()) } just runs
        every { mockPlayer.removeListener(any()) } just runs
        every { mockPlayer.release() } just runs
        every { mockPlayer.currentPosition } returns 0L
        every { mockPlayer.duration } returns 0L
        every { mockPlayer.play() } just runs
        every { mockPlayer.pause() } just runs
        every { mockPlayer.seekTo(any()) } just runs
        every { mockPlayer.stop() } just runs

        var selectedAudio: Pair<Int, Int>? = null
        var selectedSubtitle: Pair<Int?, Int?>? = null

        val controller = ExoPlayerPlaybackController(
            playerFactory = { _, _ ->
                ManagedMedia3Player(
                    player = mockPlayer,
                    disableTunneling = {},
                    prepareStream = { _, _ -> },
                    selectAudioTrack = { g, t -> selectedAudio = g to t },
                    selectSubtitleTrack = { g, t -> selectedSubtitle = g to t }
                )
            },
            codecCapabilityResolver = codecCapabilityResolver,
            tunnelingEnabledByDefault = false,
            pollingDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        controller.prepare("https://server/Videos/42/stream.mkv", 0L)
        controller.play()
        controller.pause()
        controller.seekTo(30_000L)
        controller.seekTo(-500L)
        controller.selectAudioTrack(us.nineworlds.serenity.domain.model.TrackOption(id = "a1", groupIndex = 1, trackIndex = 0))
        controller.selectSubtitleTrack(us.nineworlds.serenity.domain.model.TrackOption(id = "t1", groupIndex = 2, trackIndex = 1))
        assertThat(selectedSubtitle).isEqualTo(2 to 1)
        controller.selectSubtitleTrack(null)
        assertThat(selectedSubtitle).isEqualTo(null to null)
        controller.stop()
        controller.release()

        verify(exactly = 1) { mockPlayer.play() }
        verify(exactly = 1) { mockPlayer.pause() }
        verify(exactly = 1) { mockPlayer.seekTo(30_000L) }
        verify(exactly = 1) { mockPlayer.seekTo(0L) }
        verify(exactly = 1) { mockPlayer.stop() }
        assertThat(selectedAudio).isEqualTo(1 to 0)
    }
}
