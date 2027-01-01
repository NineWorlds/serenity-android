package us.nineworlds.serenity.activity.playback

import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.test.performSemanticsAction
import assertk.assertThat
import assertk.assertions.isEqualTo
import io.mockk.every
import io.mockk.mockk
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import us.nineworlds.serenity.core.model.VideoContentInfo

/**
 * Task 3.4 — Robolectric Compose UI test for PlaybackScreen (§4.2#5) (SPEC-004 Phase 3).
 */
@RunWith(RobolectricTestRunner::class)
class PlaybackScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun mockVideo(
        title: String = "Interstellar",
        seriesNameParam: String? = null,
    ): VideoContentInfo = mockk {
        every { getTitle() } returns title
        every { seriesName } returns seriesNameParam
        every { getSummary() } returns "A team of explorers travel through a wormhole in space."
    }

    @Test
    fun `playback screen loading state renders root container with black background tag`() {
        composeTestRule.setContent {
            PlaybackScreen(
                state = PlaybackState.Loading,
                onIntent = {}
            )
        }
        composeTestRule.onNodeWithTag("playback_root_black_bg").assertExists()
    }

    @Test
    fun `playback screen error state renders root container with black background tag`() {
        composeTestRule.setContent {
            PlaybackScreen(
                state = PlaybackState.Error("Error"),
                onIntent = {}
            )
        }
        composeTestRule.onNodeWithTag("playback_root_black_bg").assertExists()
    }

    @Test
    fun `playback screen playing state renders root container with black background tag`() {
        val videoItem = mockVideo("Interstellar")
        composeTestRule.setContent {
            PlaybackScreen(
                state = PlaybackState.Playing(
                    video = videoItem,
                    isHudVisible = true
                ),
                onIntent = {}
            )
        }
        composeTestRule.onNodeWithTag("playback_root_black_bg").assertExists()
    }

    @Test
    fun `playing state formats TV episode title as seriesName newline title`() {
        val episodeItem = mockVideo(title = "Dulcinea", seriesNameParam = "The Expanse")
        val playingState = PlaybackState.Playing(
            video = episodeItem,
            isHudVisible = true
        )

        composeTestRule.setContent {
            PlaybackScreen(
                state = playingState,
                onIntent = {}
            )
        }

        composeTestRule.onNodeWithText("The Expanse\nDulcinea").assertExists()
    }

    @Test
    fun `center transport row displays 5 icon buttons and dispatches intents`() {
        val videoItem = mockVideo("Interstellar")
        val intents = mutableListOf<PlaybackIntent>()

        val playingState = PlaybackState.Playing(
            video = videoItem,
            isHudVisible = true,
            hasPrevious = true,
            hasNext = true,
        )

        composeTestRule.setContent {
            PlaybackScreen(
                state = playingState,
                onIntent = { intents.add(it) }
            )
        }

        composeTestRule.onNodeWithTag("previous_button").performSemanticsAction(SemanticsActions.OnClick)
        assertThat(intents.last()).isEqualTo(PlaybackIntent.Previous)

        composeTestRule.onNodeWithTag("seek_back_button").performSemanticsAction(SemanticsActions.OnClick)
        assertThat(intents.last()).isEqualTo(PlaybackIntent.SeekBackward)

        composeTestRule.onNodeWithTag("play_pause_button").performSemanticsAction(SemanticsActions.OnClick)
        assertThat(intents.last()).isEqualTo(PlaybackIntent.TogglePlayPause)

        composeTestRule.onNodeWithTag("seek_forward_button").performSemanticsAction(SemanticsActions.OnClick)
        assertThat(intents.last()).isEqualTo(PlaybackIntent.SeekForward)

        composeTestRule.onNodeWithTag("next_button").performSemanticsAction(SemanticsActions.OnClick)
        assertThat(intents.last()).isEqualTo(PlaybackIntent.Next)
    }

    @Test
    fun `bottom right controls render debug toggle and track buttons dispatching intents`() {
        val videoItem = mockVideo("Interstellar")
        val intents = mutableListOf<PlaybackIntent>()

        val playingState = PlaybackState.Playing(
            video = videoItem,
            isHudVisible = true
        )

        composeTestRule.setContent {
            PlaybackScreen(
                state = playingState,
                onIntent = { intents.add(it) }
            )
        }

        composeTestRule.onNodeWithTag("debug_toggle_button").performSemanticsAction(SemanticsActions.OnClick)
        assertThat(intents.last()).isEqualTo(PlaybackIntent.ToggleDebugView)

        composeTestRule.onNodeWithTag("subtitle_track_button").performSemanticsAction(SemanticsActions.OnClick)
        assertThat(intents.last()).isEqualTo(PlaybackIntent.ShowSubtitleTrackDialog(true))

        composeTestRule.onNodeWithTag("audio_track_button").performSemanticsAction(SemanticsActions.OnClick)
        assertThat(intents.last()).isEqualTo(PlaybackIntent.ShowAudioTrackDialog(true))
    }


    @Test
    fun `error state renders error text and triggers retry intent`() {
        var receivedIntent: PlaybackIntent? = null

        composeTestRule.setContent {
            PlaybackScreen(
                state = PlaybackState.Error("Media load failed"),
                onIntent = { receivedIntent = it }
            )
        }

        composeTestRule.onNodeWithText("Media load failed").assertExists()
        composeTestRule.onNodeWithTag("retry_button").performSemanticsAction(SemanticsActions.OnClick)

        assertThat(receivedIntent).isEqualTo(PlaybackIntent.Retry)
    }

    @Test
    fun `playing state renders video metadata and transport control buttons`() {
        val videoItem = mockVideo("Interstellar")
        var lastIntent: PlaybackIntent? = null

        val playingState = PlaybackState.Playing(
            video = videoItem,
            currentPosition = 30000L,
            duration = 120000L,
            isPlaying = true,
            isHudVisible = true
        )

        composeTestRule.setContent {
            PlaybackScreen(
                state = playingState,
                onIntent = { lastIntent = it }
            )
        }

        composeTestRule.onNodeWithText("Interstellar").assertExists()

        composeTestRule.onNodeWithTag("seek_back_button").performSemanticsAction(SemanticsActions.OnClick)
        assertThat(lastIntent).isEqualTo(PlaybackIntent.SeekBackward)

        composeTestRule.onNodeWithTag("seek_forward_button").performSemanticsAction(SemanticsActions.OnClick)
        assertThat(lastIntent).isEqualTo(PlaybackIntent.SeekForward)

        composeTestRule.onNodeWithTag("play_pause_button").performSemanticsAction(SemanticsActions.OnClick)
        assertThat(lastIntent).isEqualTo(PlaybackIntent.TogglePlayPause)
    }

    @Test
    fun `track selection modal renders audio and subtitle tracks`() {
        val videoItem = mockVideo()
        var selectedTrack: TrackOption? = null

        val audioTrack = TrackOption(id = "a1", label = "English 5.1 (AC3)")
        val playingState = PlaybackState.Playing(
            video = videoItem,
            availableAudioTracks = listOf(audioTrack),
            isAudioTrackDialogVisible = true,
            isHudVisible = true
        )

        composeTestRule.setContent {
            PlaybackScreen(
                state = playingState,
                onIntent = { intent ->
                    if (intent is PlaybackIntent.SelectAudioTrack) {
                        selectedTrack = intent.track
                    }
                }
            )
        }

        composeTestRule.onNodeWithText("Select Audio Track").assertExists()
        composeTestRule.onNodeWithTag("track_item_a1").performSemanticsAction(SemanticsActions.OnClick)

        assertThat(selectedTrack).isEqualTo(audioTrack)
    }

    @Test
    fun `subtitle selection modal offers Off option that clears subtitle track`() {
        val videoItem = mockVideo()
        val subtitleTrack = TrackOption(id = "s1", label = "English (SDH)", isSelected = true)
        var receivedIntent: PlaybackIntent? = null

        val playingState = PlaybackState.Playing(
            video = videoItem,
            availableSubtitleTracks = listOf(subtitleTrack),
            selectedSubtitleTrack = subtitleTrack,
            isSubtitleTrackDialogVisible = true,
            isHudVisible = true
        )

        composeTestRule.setContent {
            PlaybackScreen(
                state = playingState,
                onIntent = { receivedIntent = it }
            )
        }

        composeTestRule.onNodeWithText("Select Subtitle Track").assertExists()
        composeTestRule.onNodeWithTag("track_item_off").performSemanticsAction(SemanticsActions.OnClick)

        assertThat(receivedIntent).isEqualTo(PlaybackIntent.SelectSubtitleTrack(null))
    }

    @Test
    fun `scrubber is focusable and dispatches seek intents on dpad left and right`() {
        val videoItem = mockVideo("Interstellar")
        val intents = mutableListOf<PlaybackIntent>()

        val playingState = PlaybackState.Playing(
            video = videoItem,
            currentPosition = 30000L,
            duration = 120000L,
            isHudVisible = true
        )

        composeTestRule.setContent {
            PlaybackScreen(
                state = playingState,
                onIntent = { intents.add(it) }
            )
        }

        val scrubberNode = composeTestRule.onNodeWithTag("playback_scrubber")
        scrubberNode.assertExists()
        scrubberNode.performSemanticsAction(SemanticsActions.RequestFocus)
        scrubberNode.assertIsFocused()

        scrubberNode.performKeyPress(
            KeyEvent(
                android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_LEFT)
            )
        )
        assertThat(intents.last()).isEqualTo(PlaybackIntent.SeekBackward)

        scrubberNode.performKeyPress(
            KeyEvent(
                android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_RIGHT)
            )
        )
        assertThat(intents.last()).isEqualTo(PlaybackIntent.SeekForward)
    }

    @Test
    fun `compact CC picker renders Off option and subtitle tracks dispatching intents`() {
        val videoItem = mockVideo()
        val subtitleTrack = TrackOption(id = "s1", label = "English (SDH)", isSelected = true)
        val intents = mutableListOf<PlaybackIntent>()

        val playingState = PlaybackState.Playing(
            video = videoItem,
            availableSubtitleTracks = listOf(subtitleTrack),
            selectedSubtitleTrack = subtitleTrack,
            isSubtitleTrackDialogVisible = true,
            isHudVisible = true
        )

        composeTestRule.setContent {
            PlaybackScreen(
                state = playingState,
                onIntent = { intents.add(it) }
            )
        }

        composeTestRule.onNodeWithTag("compact_cc_picker").assertExists()
        composeTestRule.onNodeWithTag("track_item_off").performSemanticsAction(SemanticsActions.OnClick)
        assertThat(intents.last()).isEqualTo(PlaybackIntent.SelectSubtitleTrack(null))

        composeTestRule.onNodeWithTag("track_item_s1").performSemanticsAction(SemanticsActions.OnClick)
        assertThat(intents.last()).isEqualTo(PlaybackIntent.SelectSubtitleTrack(subtitleTrack))
    }

    @Test
    fun `compact Audio picker renders tracks and pressing Back dispatches dismiss intent`() {
        val videoItem = mockVideo()
        val audioTrack = TrackOption(id = "a1", label = "English 5.1 (AC3)", isSelected = true)
        val intents = mutableListOf<PlaybackIntent>()

        val playingState = PlaybackState.Playing(
            video = videoItem,
            availableAudioTracks = listOf(audioTrack),
            selectedAudioTrack = audioTrack,
            isAudioTrackDialogVisible = true,
            isHudVisible = true
        )

        composeTestRule.setContent {
            PlaybackScreen(
                state = playingState,
                onIntent = { intents.add(it) }
            )
        }

        val pickerNode = composeTestRule.onNodeWithTag("compact_audio_picker")
        pickerNode.assertExists()

        composeTestRule.onNodeWithTag("track_item_a1").performSemanticsAction(SemanticsActions.OnClick)
        assertThat(intents.last()).isEqualTo(PlaybackIntent.SelectAudioTrack(audioTrack))

        pickerNode.performSemanticsAction(SemanticsActions.RequestFocus)
        pickerNode.performKeyPress(
            KeyEvent(
                android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_BACK)
            )
        )
        assertThat(intents.last()).isEqualTo(PlaybackIntent.ShowAudioTrackDialog(false))
    }

    @Test
    fun `debug overlay renders top left independent of HUD auto-hide when isDebugViewVisible is true`() {
        val videoItem = mockVideo()
        val debugInfo = us.nineworlds.serenity.domain.model.PlaybackDebugInfo(
            playbackState = "READY",
            videoCodec = "h264",
            audioCodec = "aac",
            videoWidth = 1920,
            videoHeight = 1080,
            bitrateKbps = 5000,
            isTranscoding = false
        )

        val playingState = PlaybackState.Playing(
            video = videoItem,
            isHudVisible = false,
            isDebugViewVisible = true,
            debugInfo = debugInfo
        )

        composeTestRule.setContent {
            PlaybackScreen(
                state = playingState,
                onIntent = {}
            )
        }

        composeTestRule.onNodeWithTag("playback_debug_overlay").assertExists()
        composeTestRule.onNodeWithText("Direct Play", substring = true).assertExists()
        composeTestRule.onNodeWithText("1920x1080", substring = true).assertExists()
    }

    @Test
    fun `mid playback buffering renders centered buffering indicator when isBuffering is true`() {
        val videoItem = mockVideo()
        val playingState = PlaybackState.Playing(
            video = videoItem,
            isBuffering = true,
            isHudVisible = false
        )

        composeTestRule.setContent {
            PlaybackScreen(
                state = playingState,
                onIntent = {}
            )
        }

        composeTestRule.onNodeWithTag("playback_buffering_indicator").assertExists()
    }
}
