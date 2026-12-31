package us.nineworlds.serenity.activity.playback

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isTrue
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import toothpick.Toothpick
import us.nineworlds.serenity.common.annotations.InjectionConstants
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.ui.video.player.PlaybackRepository

/**
 * Task 3.1 & 3.2 — Contract unit tests for PlaybackViewModel / PlaybackContract (SPEC-004 Phase 3).
 * Pure JVM, MockK fakes (no annotations per TESTING.md).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackContractTest {

    private val playbackRepository: PlaybackRepository = mockk {
        coEvery { startPlaying(any()) } returns null
        coEvery { stopPlaying(any(), any()) } just Runs
        coEvery { updatePlaybackPosition(any(), any()) } returns true
        coEvery { watched(any()) } returns false
    }

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        Toothpick.openScope(InjectionConstants.APPLICATION_SCOPE)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        Toothpick.reset()
    }

    private fun mockVideo(id: String = "v100", title: String = "Test Movie", resumeOffset: Int = 15000): VideoContentInfo = mockk {
        every { id() } returns id
        every { getTitle() } returns title
        every { getSummary() } returns "Movie description"
        every { this@mockk.resumeOffset } returns resumeOffset
        every { isWatched } returns false
    }

    private fun TestScope.underTest(
        hudAutoHideTimeout: Duration = 5.seconds
    ): MviPresenter<PlaybackIntent, PlaybackState, PlaybackEffect> {
        val viewModel = PlaybackViewModel(
            playbackRepository = playbackRepository
        )
        viewModel.hudAutoHideTimeout = hudAutoHideTimeout
        return viewModel
    }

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

    @Test
    fun `seekTo intent sets exact position within bounds and emits SeekPlayerTo effect`() = runTest {
        val videoItem = mockVideo()
        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        viewModel.processIntent(PlaybackIntent.UpdatePosition(positionMs = 30000L, durationMs = 120000L))
        runCurrent()

        viewModel.effect.test {
            viewModel.processIntent(PlaybackIntent.SeekTo(positionMs = 75000L))
            advanceUntilIdle()

            val effect = awaitItem() as PlaybackEffect.SeekPlayerTo
            assertThat(effect.positionMs).isEqualTo(75000L)
        }

        val state = viewModel.state.value as PlaybackState.Playing
        assertThat(state.currentPosition).isEqualTo(75000L)
    }

    @Test
    fun `toggleHud updates HUD visibility state`() = runTest {
        val videoItem = mockVideo()
        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.ToggleHud(visible = false))
        val state1 = viewModel.state.value as PlaybackState.Playing
        assertThat(state1.isHudVisible).isFalse()

        viewModel.processIntent(PlaybackIntent.ToggleHud(visible = null))
        val state2 = viewModel.state.value as PlaybackState.Playing
        assertThat(state2.isHudVisible).isTrue()
    }

    @Test
    fun `showAudioTrackDialog and showSubtitleTrackDialog update dialog visibility state`() = runTest {
        val videoItem = mockVideo()
        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.ShowAudioTrackDialog(true))
        var state = viewModel.state.value as PlaybackState.Playing
        assertThat(state.isAudioTrackDialogVisible).isTrue()

        viewModel.processIntent(PlaybackIntent.ShowSubtitleTrackDialog(true))
        state = viewModel.state.value as PlaybackState.Playing
        assertThat(state.isSubtitleTrackDialogVisible).isTrue()
    }

    @Test
    fun `updateTracks updates available audio and subtitle tracks`() = runTest {
        val videoItem = mockVideo()
        val audioTrack = TrackOption(id = "a1", label = "English", isSelected = true)
        val subtitleTrack = TrackOption(id = "s1", label = "English Subs", isSelected = true)

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.UpdateTracks(audioTracks = listOf(audioTrack), subtitleTracks = listOf(subtitleTrack)))
        val state = viewModel.state.value as PlaybackState.Playing
        assertThat(state.availableAudioTracks).isEqualTo(listOf(audioTrack))
        assertThat(state.selectedAudioTrack).isEqualTo(audioTrack)
        assertThat(state.availableSubtitleTracks).isEqualTo(listOf(subtitleTrack))
        assertThat(state.selectedSubtitleTrack).isEqualTo(subtitleTrack)
    }

    @Test
    fun `toggleDebugView toggles debug view visibility`() = runTest {
        val videoItem = mockVideo()
        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.ToggleDebugView)
        val state = viewModel.state.value as PlaybackState.Playing
        assertThat(state.isDebugViewVisible).isTrue()
    }

    @Test
    fun `stopPlayback invokes repository stop and updatePlaybackPosition then emits PlaybackEnded`() = runTest {
        val videoItem = mockVideo("200")
        coEvery { playbackRepository.startPlaying("200") } returns "session-200"

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        runCurrent()
        advanceUntilIdle()

        viewModel.effect.test {
            viewModel.processIntent(PlaybackIntent.StopPlayback)
            advanceUntilIdle()

            val effect = awaitItem()
            assertThat(effect).isInstanceOf(PlaybackEffect.PlaybackEnded::class)
        }

        coVerify { playbackRepository.stopPlaying("200", 15000L) }
        coVerify { playbackRepository.updatePlaybackPosition(videoItem, "session-200") }
    }

    @Test
    fun `retry intent re-triggers last prepare intent`() = runTest {
        val videoItem = mockVideo("300")
        coEvery { playbackRepository.startPlaying("300") } throws RuntimeException("Error") andThen "session-300"

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        runCurrent()
        advanceUntilIdle()

        assertThat(viewModel.state.value).isInstanceOf(PlaybackState.Error::class)

        viewModel.processIntent(PlaybackIntent.Retry)
        runCurrent()
        advanceUntilIdle()

        val state = viewModel.state.value as PlaybackState.Playing
        assertThat(state.playSessionId).isEqualTo("session-300")
    }

    @Test
    fun `intents ignored when in Loading state`() = runTest {
        val viewModel = underTest()
        assertThat(viewModel.state.value).isInstanceOf(PlaybackState.Loading::class)

        viewModel.processIntent(PlaybackIntent.TogglePlayPause)
        assertThat(viewModel.state.value).isInstanceOf(PlaybackState.Loading::class)
    }

    @Test
    fun `hud auto-hides after configured timeout once playback starts`() = runTest {
        val videoItem = mockVideo("400")
        coEvery { playbackRepository.startPlaying("400") } returns "session-400"

        val viewModel = underTest(hudAutoHideTimeout = 5.seconds)
        viewModel.state.test {
            assertThat(awaitItem()).isEqualTo(PlaybackState.Loading)

            viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
            val initialPlaying = awaitItem() as PlaybackState.Playing
            assertThat(initialPlaying.isHudVisible).isTrue()

            val withSession = awaitItem() as PlaybackState.Playing
            assertThat(withSession.isHudVisible).isTrue()

            advanceTimeBy(4.seconds)
            runCurrent()
            expectNoEvents()

            advanceTimeBy(1.seconds)
            runCurrent()
            val hiddenState = awaitItem() as PlaybackState.Playing
            assertThat(hiddenState.isHudVisible).isFalse()

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `hud stays visible while paused and auto-hides after resuming`() = runTest {
        val videoItem = mockVideo("401")
        coEvery { playbackRepository.startPlaying("401") } returns "session-401"

        val viewModel = underTest(hudAutoHideTimeout = 5.seconds)
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.TogglePlayPause)
        advanceTimeBy(10.seconds)
        runCurrent()

        val pausedState = viewModel.state.value as PlaybackState.Playing
        assertThat(pausedState.isPlaying).isFalse()
        assertThat(pausedState.isHudVisible).isTrue()

        viewModel.processIntent(PlaybackIntent.TogglePlayPause)
        advanceTimeBy(5.seconds)
        runCurrent()

        val resumedHiddenState = viewModel.state.value as PlaybackState.Playing
        assertThat(resumedHiddenState.isPlaying).isTrue()
        assertThat(resumedHiddenState.isHudVisible).isFalse()
    }

    @Test
    fun `hud stays visible while track dialog is open and auto-hides after closing`() = runTest {
        val videoItem = mockVideo("402")
        coEvery { playbackRepository.startPlaying("402") } returns "session-402"

        val viewModel = underTest(hudAutoHideTimeout = 5.seconds)
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.ShowAudioTrackDialog(true))
        advanceTimeBy(10.seconds)
        runCurrent()

        val dialogOpenState = viewModel.state.value as PlaybackState.Playing
        assertThat(dialogOpenState.isHudVisible).isTrue()

        viewModel.processIntent(PlaybackIntent.ShowAudioTrackDialog(false))
        advanceTimeBy(5.seconds)
        runCurrent()

        val dialogClosedHiddenState = viewModel.state.value as PlaybackState.Playing
        assertThat(dialogClosedHiddenState.isHudVisible).isFalse()
    }

    @Test
    fun `toggleHud true re-shows HUD and auto-hides again after timeout`() = runTest {
        val videoItem = mockVideo("403")
        coEvery { playbackRepository.startPlaying("403") } returns "session-403"

        val viewModel = underTest(hudAutoHideTimeout = 5.seconds)
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        advanceTimeBy(5.seconds)
        runCurrent()
        assertThat((viewModel.state.value as PlaybackState.Playing).isHudVisible).isFalse()

        viewModel.processIntent(PlaybackIntent.ToggleHud(visible = true))
        assertThat((viewModel.state.value as PlaybackState.Playing).isHudVisible).isTrue()

        advanceTimeBy(5.seconds)
        runCurrent()
        assertThat((viewModel.state.value as PlaybackState.Playing).isHudVisible).isFalse()
    }
}
