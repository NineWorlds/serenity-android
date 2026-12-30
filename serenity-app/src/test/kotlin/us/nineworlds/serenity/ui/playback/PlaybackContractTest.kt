package us.nineworlds.serenity.ui.playback

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import toothpick.Toothpick
import us.nineworlds.serenity.common.annotations.InjectionConstants
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.ui.video.player.PlaybackRepository

/**
 * Task 3.1 & 3.2 — Contract unit tests for PlaybackViewModel / PlaybackContract (SPEC-004 Phase 3).
 * Pure JVM, MockK fakes (no annotations per TESTING.md).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackContractTest {

    private val playbackRepository: PlaybackRepository = mockk(relaxed = true)

    @Before
    fun setUp() {
        Toothpick.openScope(InjectionConstants.APPLICATION_SCOPE)
    }

    @After
    fun tearDown() {
        Toothpick.reset()
    }

    private fun mockVideo(id: String = "v100", title: String = "Test Movie", resumeOffset: Int = 15000): VideoContentInfo = mockk {
        every { id() } returns id
        every { getTitle() } returns title
        every { getSummary() } returns "Movie description"
        every { this@mockk.resumeOffset } returns resumeOffset
        every { isWatched } returns false
    }

    private fun TestScope.underTest(): PlaybackViewModel =
        PlaybackViewModel(
            playbackRepository = playbackRepository,
            scope = backgroundScope,
        )

    @Test
    fun `preparePlayback sets Playing state and invokes startPlaying on repository`() = runTest {
        val videoItem = mockVideo("101", "Inception", 12000)
        coEvery { playbackRepository.startPlaying("101") } returns "session-123"

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem, initialPosition = 12000L))
        runCurrent()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertThat(state).isInstanceOf(PlaybackState.Playing::class)
        val playingState = state as PlaybackState.Playing
        assertThat(playingState.video).isEqualTo(videoItem)
        assertThat(playingState.playSessionId).isEqualTo("session-123")
        assertThat(playingState.currentPosition).isEqualTo(12000L)

        coVerify { playbackRepository.startPlaying("101") }
    }

    @Test
    fun `updatePosition intent updates position and duration in Playing state`() = runTest {
        val videoItem = mockVideo()
        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        runCurrent()
        advanceUntilIdle()

        viewModel.processIntent(PlaybackIntent.UpdatePosition(positionMs = 45000L, durationMs = 120000L))
        runCurrent()

        val state = viewModel.state.value as PlaybackState.Playing
        assertThat(state.currentPosition).isEqualTo(45000L)
        assertThat(state.duration).isEqualTo(120000L)
    }

    @Test
    fun `seekBy intent adjusts position and emits SeekPlayerTo effect`() = runTest {
        val videoItem = mockVideo()
        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        viewModel.processIntent(PlaybackIntent.UpdatePosition(positionMs = 30000L, durationMs = 120000L))
        runCurrent()

        viewModel.effect.test {
            viewModel.processIntent(PlaybackIntent.SeekBy(deltaMs = 30000L)) // seek +30s
            advanceUntilIdle()

            val effect = awaitItem()
            assertThat(effect).isInstanceOf(PlaybackEffect.SeekPlayerTo::class)
            assertThat((effect as PlaybackEffect.SeekPlayerTo).positionMs).isEqualTo(60000L)
        }

        val state = viewModel.state.value as PlaybackState.Playing
        assertThat(state.currentPosition).isEqualTo(60000L)
    }

    @Test
    fun `togglePlayPause intent flips isPlaying flag and emits SetPlayerPlayWhenReady effect`() = runTest {
        val videoItem = mockVideo()
        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        runCurrent()

        viewModel.effect.test {
            viewModel.processIntent(PlaybackIntent.TogglePlayPause)
            advanceUntilIdle()

            val effect = awaitItem()
            assertThat(effect).isInstanceOf(PlaybackEffect.SetPlayerPlayWhenReady::class)
            assertThat((effect as PlaybackEffect.SetPlayerPlayWhenReady).playWhenReady).isFalse()
        }

        val state = viewModel.state.value as PlaybackState.Playing
        assertThat(state.isPlaying).isFalse()
    }

    @Test
    fun `selectAudioTrack and selectSubtitleTrack intents emit ApplyTrackSelection effect`() = runTest {
        val videoItem = mockVideo()
        val audioTrack = TrackOption(id = "audio-1", language = "eng", label = "English 5.1", isSelected = true)
        val subtitleTrack = TrackOption(id = "sub-1", language = "eng", label = "English Subtitles", isSelected = true)

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        runCurrent()

        viewModel.effect.test {
            viewModel.processIntent(PlaybackIntent.SelectAudioTrack(audioTrack))
            val audioEffect = awaitItem() as PlaybackEffect.ApplyTrackSelection
            assertThat(audioEffect.audioTrack).isEqualTo(audioTrack)

            viewModel.processIntent(PlaybackIntent.SelectSubtitleTrack(subtitleTrack))
            val subEffect = awaitItem() as PlaybackEffect.ApplyTrackSelection
            assertThat(subEffect.subtitleTrack).isEqualTo(subtitleTrack)
        }

        val state = viewModel.state.value as PlaybackState.Playing
        assertThat(state.selectedAudioTrack).isEqualTo(audioTrack)
        assertThat(state.selectedSubtitleTrack).isEqualTo(subtitleTrack)
    }

    @Test
    fun `playback error transitions to Error state and emit ShowError effect`() = runTest {
        val videoItem = mockVideo("999")
        coEvery { playbackRepository.startPlaying("999") } throws RuntimeException("Connection timeout")

        val viewModel = underTest()
        viewModel.effect.test {
            viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
            advanceUntilIdle()

            val effect = awaitItem()
            assertThat(effect).isInstanceOf(PlaybackEffect.ShowError::class)
            assertThat((effect as PlaybackEffect.ShowError).message).isEqualTo("Connection timeout")
        }

        val state = viewModel.state.value
        assertThat(state).isInstanceOf(PlaybackState.Error::class)
        assertThat((state as PlaybackState.Error).message).isEqualTo("Connection timeout")
    }
}
