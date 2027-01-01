package us.nineworlds.serenity.activity.playback

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isTrue
import io.mockk.Runs
import io.mockk.clearAllMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import toothpick.Toothpick
import us.nineworlds.serenity.common.annotations.InjectionConstants
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.domain.model.PlaybackDebugInfo
import us.nineworlds.serenity.domain.model.StreamSource
import us.nineworlds.serenity.domain.repository.PlaybackController
import us.nineworlds.serenity.domain.repository.PlaybackPosition
import us.nineworlds.serenity.domain.repository.PlaybackPreferencesRepository
import us.nineworlds.serenity.domain.repository.PlaybackRepository
import us.nineworlds.serenity.domain.repository.PlaybackSurfaceHandle
import us.nineworlds.serenity.domain.repository.PlaybackTracks
import us.nineworlds.serenity.domain.repository.VideoQueueRepository

/**
 * Contract unit tests for PlaybackViewModel / PlaybackContract.
 * Pure JVM, MockK fakes (no annotations, no relaxed mocks per TESTING.md).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackContractTest {

    private val surfaceHandle: PlaybackSurfaceHandle = mockk()

    private val playbackRepository: PlaybackRepository = mockk()
    private val playbackController: PlaybackController = mockk()
    private val videoQueueRepository: VideoQueueRepository = mockk()
    private val playbackPreferencesRepository: PlaybackPreferencesRepository = mockk()

    private val controllerPosition = MutableStateFlow(PlaybackPosition())
    private val controllerTracks = MutableStateFlow(PlaybackTracks())
    private val controllerErrors = MutableSharedFlow<String>()
    private val controllerCompleted = MutableSharedFlow<Unit>()
    private val controllerBuffering = MutableStateFlow(false)
    private val controllerDebugInfo = MutableStateFlow(PlaybackDebugInfo())

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        Toothpick.openScope(InjectionConstants.APPLICATION_SCOPE)

        every { playbackRepository.resolveStreamUrl(any(), any()) } returns
            StreamSource(url = "https://server/direct/default.mp4", isTranscoding = false)
        coEvery { playbackRepository.startPlaying(any()) } returns null
        coEvery { playbackRepository.stopPlaying(any(), any()) } just Runs
        coEvery { playbackRepository.updatePlaybackPosition(any(), any()) } returns true
        coEvery { playbackRepository.watched(any()) } returns false

        every { playbackController.surfaceHandle } returns surfaceHandle
        every { playbackController.position } returns controllerPosition
        every { playbackController.tracks } returns controllerTracks
        every { playbackController.errors } returns controllerErrors
        every { playbackController.completed } returns controllerCompleted
        every { playbackController.isBuffering } returns controllerBuffering
        every { playbackController.debugInfo } returns controllerDebugInfo
        every { playbackController.prepare(any(), any()) } just Runs
        every { playbackController.play() } just Runs
        every { playbackController.pause() } just Runs
        every { playbackController.seekTo(any()) } just Runs
        every { playbackController.selectAudioTrack(any()) } just Runs
        every { playbackController.selectSubtitleTrack(any()) } just Runs
        every { playbackController.release() } just Runs

        every { videoQueueRepository.hasNext() } returns false
        every { videoQueueRepository.hasPrevious() } returns false

        every { playbackPreferencesRepository.hudAutoHideTimeout() } returns 5.seconds
        every { playbackPreferencesRepository.isAutomaticSubtitleSelectionEnabled() } returns false
        every { playbackPreferencesRepository.preferredSubtitleLanguage() } returns null
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        clearAllMocks()
        Toothpick.reset()
    }

    private fun mockVideo(id: String = "v100", title: String = "Test Movie", resumeOffset: Int = 15000): VideoContentInfo = mockk {
        every { id() } returns id
        every { getTitle() } returns title
        every { getSummary() } returns "Movie description"
        every { this@mockk.resumeOffset } returns resumeOffset
        every { this@mockk.resumeOffset = any() } just Runs
        every { isWatched } returns false
        every { videoCodec } returns "hevc"
        every { audioCodec } returns "ac3"
    }

    private val createdViewModels = mutableListOf<PlaybackViewModel>()

    private fun runPlaybackTest(block: suspend TestScope.() -> Unit) = runTest(testDispatcher) {
        try {
            block()
        } finally {
            createdViewModels.forEach { it.onCleared() }
            createdViewModels.clear()
        }
    }

    private fun TestScope.underTest(hudAutoHideTimeout: Duration = 5.seconds): PlaybackViewModel {
        every { playbackPreferencesRepository.hudAutoHideTimeout() } returns hudAutoHideTimeout
        return PlaybackViewModel(
            playbackRepository = playbackRepository,
            playbackController = playbackController,
            videoQueueRepository = videoQueueRepository,
            playbackPreferencesRepository = playbackPreferencesRepository
        ).also { createdViewModels.add(it) }
    }

    @Test
    fun `preparePlayback sets Playing state and invokes startPlaying on repository`() = runPlaybackTest {
        val videoItem = mockVideo("101", "Inception", 12000)
        coEvery { playbackRepository.startPlaying("101") } returns "session-123"

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem, initialPosition = 12000L))
        runCurrent()

        val state = viewModel.state.value
        assertThat(state).isInstanceOf(PlaybackState.Playing::class)
        val playingState = state as PlaybackState.Playing
        assertThat(playingState.video).isEqualTo(videoItem)
        assertThat(playingState.playSessionId).isEqualTo("session-123")
        assertThat(playingState.currentPosition).isEqualTo(12000L)

        coVerify { playbackRepository.startPlaying("101") }
    }

    @Test
    fun `updatePosition intent updates position and duration in Playing state`() = runPlaybackTest {
        val videoItem = mockVideo()
        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.UpdatePosition(positionMs = 45000L, durationMs = 120000L))
        runCurrent()

        val state = viewModel.state.value as PlaybackState.Playing
        assertThat(state.currentPosition).isEqualTo(45000L)
        assertThat(state.duration).isEqualTo(120000L)
    }

    @Test
    fun `seekBy intent adjusts position and delegates seekTo to PlaybackController`() = runPlaybackTest {
        val videoItem = mockVideo()
        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        viewModel.processIntent(PlaybackIntent.UpdatePosition(positionMs = 30000L, durationMs = 120000L))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.SeekBy(deltaMs = 30000L)) // seek +30s
        runCurrent()

        verify { playbackController.seekTo(60000L) }
        val state = viewModel.state.value as PlaybackState.Playing
        assertThat(state.currentPosition).isEqualTo(60000L)
    }

    @Test
    fun `togglePlayPause intent flips isPlaying flag and delegates pause and play to PlaybackController`() = runPlaybackTest {
        val videoItem = mockVideo()
        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.TogglePlayPause)
        runCurrent()

        verify { playbackController.pause() }
        assertThat((viewModel.state.value as PlaybackState.Playing).isPlaying).isFalse()

        viewModel.processIntent(PlaybackIntent.TogglePlayPause)
        runCurrent()

        verify { playbackController.play() }
        assertThat((viewModel.state.value as PlaybackState.Playing).isPlaying).isTrue()
    }

    @Test
    fun `selectAudioTrack and selectSubtitleTrack intents delegate to PlaybackController`() = runPlaybackTest {
        val videoItem = mockVideo()
        val audioTrack = TrackOption(id = "audio-1", language = "eng", label = "English 5.1", isSelected = true)
        val subtitleTrack = TrackOption(id = "sub-1", language = "eng", label = "English Subtitles", isSelected = true)

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.SelectAudioTrack(audioTrack))
        viewModel.processIntent(PlaybackIntent.SelectSubtitleTrack(subtitleTrack))

        verify { playbackController.selectAudioTrack(audioTrack) }
        verify { playbackController.selectSubtitleTrack(subtitleTrack) }

        val state = viewModel.state.value as PlaybackState.Playing
        assertThat(state.selectedAudioTrack).isEqualTo(audioTrack)
        assertThat(state.selectedSubtitleTrack).isEqualTo(subtitleTrack)
    }

    @Test
    fun `playback error transitions to Error state and emit ShowError effect`() = runPlaybackTest {
        val videoItem = mockVideo("999")
        coEvery { playbackRepository.startPlaying("999") } throws RuntimeException("Connection timeout")

        val viewModel = underTest()
        viewModel.effect.test {
            viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
            runCurrent()

            val effect = awaitItem()
            assertThat(effect).isInstanceOf(PlaybackEffect.ShowError::class)
            assertThat((effect as PlaybackEffect.ShowError).message).isEqualTo("Connection timeout")
        }

        val state = viewModel.state.value
        assertThat(state).isInstanceOf(PlaybackState.Error::class)
        assertThat((state as PlaybackState.Error).message).isEqualTo("Connection timeout")
    }

    @Test
    fun `seekTo intent sets exact position within bounds and delegates to PlaybackController`() = runPlaybackTest {
        val videoItem = mockVideo()
        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        viewModel.processIntent(PlaybackIntent.UpdatePosition(positionMs = 30000L, durationMs = 120000L))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.SeekTo(positionMs = 75000L))
        runCurrent()

        verify { playbackController.seekTo(75000L) }
        val state = viewModel.state.value as PlaybackState.Playing
        assertThat(state.currentPosition).isEqualTo(75000L)
    }

    @Test
    fun `toggleHud updates HUD visibility state`() = runPlaybackTest {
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
    fun `showAudioTrackDialog and showSubtitleTrackDialog update dialog visibility state`() = runPlaybackTest {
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
    fun `updateTracks updates available audio and subtitle tracks`() = runPlaybackTest {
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
    fun `toggleDebugView toggles debug view visibility`() = runPlaybackTest {
        val videoItem = mockVideo()
        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.ToggleDebugView)
        val state = viewModel.state.value as PlaybackState.Playing
        assertThat(state.isDebugViewVisible).isTrue()
    }

    @Test
    fun `stopPlayback invokes repository stop and updatePlaybackPosition then emits PlaybackEnded`() = runPlaybackTest {
        val videoItem = mockVideo("200")
        coEvery { playbackRepository.startPlaying("200") } returns "session-200"

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem, autoResume = true))
        runCurrent()

        viewModel.effect.test {
            viewModel.processIntent(PlaybackIntent.StopPlayback)
            runCurrent()

            val effect = awaitItem()
            assertThat(effect).isInstanceOf(PlaybackEffect.PlaybackEnded::class)
        }

        coVerify { playbackRepository.stopPlaying("200", 15000L) }
        coVerify { playbackRepository.updatePlaybackPosition(videoItem, "session-200") }
    }

    @Test
    fun `retry intent re-triggers last prepare intent`() = runPlaybackTest {
        val videoItem = mockVideo("300")
        coEvery { playbackRepository.startPlaying("300") } throws RuntimeException("Error") andThen "session-300"

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        runCurrent()

        assertThat(viewModel.state.value).isInstanceOf(PlaybackState.Error::class)

        viewModel.processIntent(PlaybackIntent.Retry)
        runCurrent()

        val state = viewModel.state.value as PlaybackState.Playing
        assertThat(state.playSessionId).isEqualTo("session-300")
    }

    @Test
    fun `intents ignored when in Loading state`() = runPlaybackTest {
        val viewModel = underTest()
        assertThat(viewModel.state.value).isInstanceOf(PlaybackState.Loading::class)

        viewModel.processIntent(PlaybackIntent.TogglePlayPause)
        assertThat(viewModel.state.value).isInstanceOf(PlaybackState.Loading::class)
    }

    @Test
    fun `hud auto-hides after configured timeout once playback starts`() = runPlaybackTest {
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
    fun `hud stays visible while paused and auto-hides after resuming`() = runPlaybackTest {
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
    fun `hud stays visible while track dialog is open and auto-hides after closing`() = runPlaybackTest {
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
    fun `toggleHud true re-shows HUD and auto-hides again after timeout`() = runPlaybackTest {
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

    @Test
    fun `startFromQueue polls queue resolves stream url loads hud timeout prepares controller and exposes surfaceHandle`() = runPlaybackTest {
        val videoItem = mockVideo(id = "500", title = "Matrix", resumeOffset = 42000)
        every { videoQueueRepository.pollNext() } returns videoItem
        every { playbackRepository.resolveStreamUrl(videoItem, 42000L) } returns
            StreamSource(url = "https://server/stream/500.mp4", isTranscoding = false)
        coEvery { playbackRepository.startPlaying("500") } returns "session-500"

        val viewModel = underTest(hudAutoHideTimeout = 7.seconds)

        assertThat(viewModel.surfaceHandle).isEqualTo(surfaceHandle)

        viewModel.startFromQueue(autoResume = true)
        runCurrent()

        verify { videoQueueRepository.pollNext() }
        verify { playbackPreferencesRepository.hudAutoHideTimeout() }
        verify { playbackRepository.resolveStreamUrl(videoItem, 42000L) }
        verify { playbackController.prepare("https://server/stream/500.mp4", 42000L) }

        advanceTimeBy(6.seconds)
        runCurrent()
        assertThat((viewModel.state.value as PlaybackState.Playing).isHudVisible).isTrue()

        advanceTimeBy(1.seconds)
        runCurrent()
        assertThat((viewModel.state.value as PlaybackState.Playing).isHudVisible).isFalse()
    }

    @Test
    fun `preparePlayback with autoResume false starts at 0L even when video has resumeOffset`() = runPlaybackTest {
        val videoItem = mockVideo(id = "501", title = "Interstellar", resumeOffset = 42000)
        every { videoQueueRepository.pollNext() } returns videoItem
        every { playbackRepository.resolveStreamUrl(videoItem, 0L) } returns
            StreamSource(url = "https://server/stream/501.mp4", isTranscoding = false)
        coEvery { playbackRepository.startPlaying("501") } returns "session-501"

        val viewModel = underTest()
        viewModel.startFromQueue(autoResume = false)
        runCurrent()

        verify { playbackRepository.resolveStreamUrl(videoItem, 0L) }
        verify { playbackController.prepare("https://server/stream/501.mp4", 0L) }
        assertThat((viewModel.state.value as PlaybackState.Playing).currentPosition).isEqualTo(0L)
    }

    @Test
    fun `preparePlayback with autoResume true starts at video resumeOffset`() = runPlaybackTest {
        val videoItem = mockVideo(id = "502", title = "Dune", resumeOffset = 42000)
        every { playbackRepository.resolveStreamUrl(videoItem, 42000L) } returns
            StreamSource(url = "https://server/stream/502.mp4", isTranscoding = false)
        coEvery { playbackRepository.startPlaying("502") } returns "session-502"

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(video = videoItem, initialPosition = 0L, autoResume = true))
        runCurrent()

        verify { playbackRepository.resolveStreamUrl(videoItem, 42000L) }
        verify { playbackController.prepare("https://server/stream/502.mp4", 42000L) }
        assertThat((viewModel.state.value as PlaybackState.Playing).currentPosition).isEqualTo(42000L)
    }

    @Test
    fun `onBackgrounded releases controller and reports progress then onForegrounded resumes without duplicating startPlaying`() = runPlaybackTest {
        val videoItem = mockVideo(id = "503", title = "Arrival", resumeOffset = 0)
        every { videoItem.resumeOffset = any() } just Runs
        every { playbackController.release() } just Runs
        every { playbackRepository.resolveStreamUrl(videoItem, 0L) } returns
            StreamSource(url = "https://server/stream/503.mp4", isTranscoding = false)
        every { playbackRepository.resolveStreamUrl(videoItem, 65000L) } returns
            StreamSource(url = "https://server/stream/503.mp4", isTranscoding = false)
        coEvery { playbackRepository.startPlaying("503") } returns "session-503"

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(video = videoItem, initialPosition = 0L, autoResume = false))
        runCurrent()
        viewModel.processIntent(PlaybackIntent.UpdatePosition(positionMs = 65000L, durationMs = 180000L))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.OnBackgrounded)
        runCurrent()

        verify { playbackController.release() }
        coVerify { playbackRepository.stopPlaying("503", 65000L) }
        coVerify { playbackRepository.updatePlaybackPosition(videoItem, "session-503") }

        viewModel.processIntent(PlaybackIntent.OnForegrounded)
        runCurrent()

        verify { playbackRepository.resolveStreamUrl(videoItem, 65000L) }
        verify { playbackController.prepare("https://server/stream/503.mp4", 65000L) }
        coVerify(exactly = 1) { playbackRepository.startPlaying("503") }
        val resumed = viewModel.state.value as PlaybackState.Playing
        assertThat(resumed.playSessionId).isEqualTo("session-503")
        assertThat(resumed.currentPosition).isEqualTo(65000L)
    }

    @Test
    fun `onCleared cancels timers and releases PlaybackController`() = runPlaybackTest {
        val videoItem = mockVideo(id = "504")
        every { playbackController.release() } just Runs
        val viewModel = underTest(hudAutoHideTimeout = 5.seconds)
        viewModel.processIntent(PlaybackIntent.PreparePlayback(videoItem))
        runCurrent()

        viewModel.onCleared()
        advanceTimeBy(5.seconds)
        runCurrent()

        verify { playbackController.release() }
        assertThat((viewModel.state.value as PlaybackState.Playing).isHudVisible).isTrue()
    }

    @Test
    fun `periodic progress sync updates position every 10s and marks watched past 90 percent`() = runPlaybackTest {
        val videoItem = mockVideo(id = "600", title = "Blade Runner", resumeOffset = 0)
        every { videoItem.resumeOffset = any() } just Runs
        coEvery { playbackRepository.startPlaying("600") } returns "session-600"

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(video = videoItem, initialPosition = 0L, autoResume = false))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.UpdatePosition(positionMs = 30_000L, durationMs = 100_000L))
        runCurrent()

        advanceTimeBy(10.seconds)
        runCurrent()

        verify { videoItem.resumeOffset = 30_000 }
        coVerify(exactly = 1) { playbackRepository.updatePlaybackPosition(videoItem, "session-600") }
        coVerify(exactly = 0) { playbackRepository.watched("600") }

        viewModel.processIntent(PlaybackIntent.UpdatePosition(positionMs = 91_000L, durationMs = 100_000L))
        runCurrent()

        advanceTimeBy(10.seconds)
        runCurrent()

        coVerify(exactly = 1) { playbackRepository.watched("600") }

        advanceTimeBy(10.seconds)
        runCurrent()

        coVerify(exactly = 1) { playbackRepository.watched("600") }
    }

    @Test
    fun `stopPlayback updates resumeOffset releases controller and emits PlaybackEnded within 2s timeout when server hangs`() = runPlaybackTest {
        val videoItem = mockVideo(id = "601", title = "Dune Part Two", resumeOffset = 0)
        coEvery { playbackRepository.startPlaying("601") } returns "session-601"
        coEvery { playbackRepository.stopPlaying("601", 48_000L) } coAnswers {
            kotlinx.coroutines.delay(10.seconds)
        }

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(video = videoItem, initialPosition = 0L, autoResume = false))
        runCurrent()
        viewModel.processIntent(PlaybackIntent.UpdatePosition(positionMs = 48_000L, durationMs = 120_000L))
        runCurrent()

        viewModel.effect.test {
            viewModel.processIntent(PlaybackIntent.StopPlayback)
            advanceTimeBy(2.seconds)
            runCurrent()

            assertThat(awaitItem()).isInstanceOf(PlaybackEffect.PlaybackEnded::class)
        }

        verify { videoItem.resumeOffset = 48_000 }
        verify { playbackController.release() }
    }

    @Test
    fun `controller error transitions to Error state and Retry re-prepares playback`() = runPlaybackTest {
        val videoItem = mockVideo(id = "602", title = "Tenet", resumeOffset = 0)
        every { playbackRepository.resolveStreamUrl(videoItem, 0L) } returns
            StreamSource(url = "https://server/stream/602.mp4", isTranscoding = false)
        coEvery { playbackRepository.startPlaying("602") } returns "session-602"

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(video = videoItem, initialPosition = 0L, autoResume = false))
        runCurrent()

        controllerErrors.emit("Decoder initialization failed")
        runCurrent()

        val errorState = viewModel.state.value as PlaybackState.Error
        assertThat(errorState.message).isEqualTo("Decoder initialization failed")

        viewModel.processIntent(PlaybackIntent.Retry)
        runCurrent()

        assertThat(viewModel.state.value).isInstanceOf(PlaybackState.Playing::class)
        verify(exactly = 2) { playbackController.prepare("https://server/stream/602.mp4", 0L) }
    }

    @Test
    fun `controller isBuffering and debugInfo flows propagate merged debug state into Playing`() = runPlaybackTest {
        val videoItem = mockVideo(id = "603", title = "Avatar", resumeOffset = 0)
        every { playbackRepository.resolveStreamUrl(videoItem, 0L) } returns
            StreamSource(url = "https://server/transcode/603.m3u8", isTranscoding = true, reason = "HEVC unsupported")
        coEvery { playbackRepository.startPlaying("603") } returns "session-603"

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(video = videoItem, initialPosition = 0L, autoResume = false))
        runCurrent()

        controllerBuffering.value = true
        controllerDebugInfo.value = PlaybackDebugInfo(
            playbackState = "READY",
            videoCodec = "video/avc",
            audioCodec = "audio/mp4a-latm",
            videoWidth = 1920,
            videoHeight = 1080,
            decoderName = "c2.android.avc.decoder",
            droppedFrames = 2,
            bitrateKbps = 8500
        )
        runCurrent()

        val playing = viewModel.state.value as PlaybackState.Playing
        assertThat(playing.isBuffering).isTrue()
        assertThat(playing.debugInfo.playbackState).isEqualTo("READY")
        assertThat(playing.debugInfo.videoCodec).isEqualTo("video/avc")
        assertThat(playing.debugInfo.isTranscoding).isTrue()
        assertThat(playing.debugInfo.originalVideoCodec).isEqualTo("hevc")
        assertThat(playing.debugInfo.originalAudioCodec).isEqualTo("ac3")
    }

    @Test
    fun `previous intent restarts at 0L when position exceeds 5s and pops queue previous when at or below 5s`() = runPlaybackTest {
        val firstVideo = mockVideo(id = "700", title = "Episode 1", resumeOffset = 0)
        val secondVideo = mockVideo(id = "701", title = "Episode 2", resumeOffset = 0)
        every { playbackRepository.resolveStreamUrl(secondVideo, 0L) } returns
            StreamSource(url = "https://server/stream/701.mp4", isTranscoding = false)
        every { playbackRepository.resolveStreamUrl(firstVideo, 0L) } returns
            StreamSource(url = "https://server/stream/700.mp4", isTranscoding = false)
        coEvery { playbackRepository.startPlaying("701") } returns "session-701"
        coEvery { playbackRepository.startPlaying("700") } returns "session-700"
        every { videoQueueRepository.previous() } returns firstVideo

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(video = secondVideo, initialPosition = 0L, autoResume = false))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.UpdatePosition(positionMs = 8_000L, durationMs = 120_000L))
        runCurrent()
        viewModel.processIntent(PlaybackIntent.Previous)
        runCurrent()

        verify { playbackController.seekTo(0L) }
        verify(exactly = 0) { videoQueueRepository.previous() }
        assertThat((viewModel.state.value as PlaybackState.Playing).currentPosition).isEqualTo(0L)

        viewModel.processIntent(PlaybackIntent.UpdatePosition(positionMs = 5_000L, durationMs = 120_000L))
        runCurrent()
        viewModel.processIntent(PlaybackIntent.Previous)
        runCurrent()

        verify(exactly = 1) { videoQueueRepository.previous() }
        verify { playbackController.prepare("https://server/stream/700.mp4", 0L) }
        assertThat((viewModel.state.value as PlaybackState.Playing).video).isEqualTo(firstVideo)
    }

    @Test
    fun `controller completed advances to next queued item and updates hasNext and hasPrevious`() = runPlaybackTest {
        val ep1 = mockVideo(id = "702", title = "Episode 1", resumeOffset = 0)
        val ep2 = mockVideo(id = "703", title = "Episode 2", resumeOffset = 0)
        every { playbackRepository.resolveStreamUrl(ep1, 0L) } returns
            StreamSource(url = "https://server/stream/702.mp4", isTranscoding = false)
        every { playbackRepository.resolveStreamUrl(ep2, 0L) } returns
            StreamSource(url = "https://server/stream/703.mp4", isTranscoding = false)
        coEvery { playbackRepository.startPlaying("702") } returns "session-702"
        coEvery { playbackRepository.startPlaying("703") } returns "session-703"
        every { videoQueueRepository.hasNext() } returnsMany listOf(true, false)
        every { videoQueueRepository.hasPrevious() } returnsMany listOf(false, true)
        every { videoQueueRepository.pollNext() } returns ep2

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(video = ep1, initialPosition = 0L, autoResume = false))
        runCurrent()

        val initial = viewModel.state.value as PlaybackState.Playing
        assertThat(initial.hasNext).isTrue()
        assertThat(initial.hasPrevious).isFalse()

        controllerCompleted.emit(Unit)
        runCurrent()

        coVerify { playbackRepository.watched("702") }
        verify { playbackController.prepare("https://server/stream/703.mp4", 0L) }
        val advanced = viewModel.state.value as PlaybackState.Playing
        assertThat(advanced.video).isEqualTo(ep2)
        assertThat(advanced.hasNext).isFalse()
        assertThat(advanced.hasPrevious).isTrue()
    }

    @Test
    fun `next intent emits PlaybackEnded when queue is empty`() = runPlaybackTest {
        val ep1 = mockVideo(id = "704", title = "Finale", resumeOffset = 0)
        every { videoQueueRepository.pollNext() } returns null

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(video = ep1, initialPosition = 0L, autoResume = false))
        runCurrent()

        viewModel.effect.test {
            viewModel.processIntent(PlaybackIntent.Next)
            runCurrent()

            assertThat(awaitItem()).isInstanceOf(PlaybackEffect.PlaybackEnded::class)
        }
        verify { playbackController.release() }
    }

    @Test
    fun `seekBackward and seekForward use configured preference deltas and clamp to duration`() = runPlaybackTest {
        val videoItem = mockVideo(id = "705", title = "Inception", resumeOffset = 0)
        every { playbackPreferencesRepository.skipBackwardMs() } returns 15_000L
        every { playbackPreferencesRepository.skipForwardMs() } returns 45_000L

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(video = videoItem, initialPosition = 0L, autoResume = false))
        viewModel.processIntent(PlaybackIntent.UpdatePosition(positionMs = 20_000L, durationMs = 60_000L))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.SeekBackward)
        runCurrent()
        verify { playbackController.seekTo(5_000L) }
        assertThat((viewModel.state.value as PlaybackState.Playing).currentPosition).isEqualTo(5_000L)

        viewModel.processIntent(PlaybackIntent.SeekBackward)
        runCurrent()
        verify { playbackController.seekTo(0L) }
        assertThat((viewModel.state.value as PlaybackState.Playing).currentPosition).isEqualTo(0L)

        viewModel.processIntent(PlaybackIntent.SeekForward)
        runCurrent()
        verify { playbackController.seekTo(45_000L) }
        assertThat((viewModel.state.value as PlaybackState.Playing).currentPosition).isEqualTo(45_000L)

        viewModel.processIntent(PlaybackIntent.SeekForward)
        runCurrent()
        verify { playbackController.seekTo(60_000L) }
        assertThat((viewModel.state.value as PlaybackState.Playing).currentPosition).isEqualTo(60_000L)
    }

    @Test
    fun `seekToPercentage jumps to 0 through 90 percent of duration`() = runPlaybackTest {
        val videoItem = mockVideo(id = "706", title = "Dunkirk", resumeOffset = 0)
        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(video = videoItem, initialPosition = 0L, autoResume = false))
        viewModel.processIntent(PlaybackIntent.UpdatePosition(positionMs = 10_000L, durationMs = 200_000L))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.SeekToPercentage(0))
        runCurrent()
        verify { playbackController.seekTo(0L) }

        viewModel.processIntent(PlaybackIntent.SeekToPercentage(5))
        runCurrent()
        verify { playbackController.seekTo(100_000L) }

        viewModel.processIntent(PlaybackIntent.SeekToPercentage(9))
        runCurrent()
        verify { playbackController.seekTo(180_000L) }
        assertThat((viewModel.state.value as PlaybackState.Playing).currentPosition).isEqualTo(180_000L)
    }

    @Test
    fun `updateTracks formats blank subtitle label using human-readable language display name`() = runPlaybackTest {
        val videoItem = mockVideo(id = "800", title = "Pan's Labyrinth", resumeOffset = 0)
        val spanishSub = TrackOption(id = "sub-es", language = "es", label = "", isSelected = false)

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(video = videoItem, initialPosition = 0L, autoResume = false))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.UpdateTracks(audioTracks = emptyList(), subtitleTracks = listOf(spanishSub)))
        runCurrent()

        val state = viewModel.state.value as PlaybackState.Playing
        assertThat(state.availableSubtitleTracks.first().label).isEqualTo("Spanish")
    }

    @Test
    fun `updateTracks auto-selects preferred subtitle once and respects manual Off selection`() = runPlaybackTest {
        val videoItem = mockVideo(id = "801", title = "Parasite", resumeOffset = 0)
        every { playbackPreferencesRepository.isAutomaticSubtitleSelectionEnabled() } returns true
        every { playbackPreferencesRepository.preferredSubtitleLanguage() } returns "en"

        val koSub = TrackOption(id = "sub-ko", language = "ko", label = "Korean", isSelected = false)
        val enSub = TrackOption(id = "sub-en", language = "en", label = "English", isSelected = false)

        val viewModel = underTest()
        viewModel.processIntent(PlaybackIntent.PreparePlayback(video = videoItem, initialPosition = 0L, autoResume = false))
        runCurrent()

        viewModel.processIntent(PlaybackIntent.UpdateTracks(audioTracks = emptyList(), subtitleTracks = listOf(koSub, enSub)))
        runCurrent()

        verify(exactly = 1) { playbackController.selectSubtitleTrack(enSub.copy(isSelected = true)) }
        assertThat((viewModel.state.value as PlaybackState.Playing).selectedSubtitleTrack?.id).isEqualTo("sub-en")

        viewModel.processIntent(PlaybackIntent.SelectSubtitleTrack(null))
        runCurrent()

        verify(exactly = 1) { playbackController.selectSubtitleTrack(null) }
        assertThat((viewModel.state.value as PlaybackState.Playing).selectedSubtitleTrack).isEqualTo(null)

        // Subsequent track emission for the same video must not override manual Off selection
        viewModel.processIntent(PlaybackIntent.UpdateTracks(audioTracks = emptyList(), subtitleTracks = listOf(koSub, enSub)))
        runCurrent()

        verify(exactly = 1) { playbackController.selectSubtitleTrack(enSub.copy(isSelected = true)) }
        assertThat((viewModel.state.value as PlaybackState.Playing).selectedSubtitleTrack).isEqualTo(null)
    }
}
