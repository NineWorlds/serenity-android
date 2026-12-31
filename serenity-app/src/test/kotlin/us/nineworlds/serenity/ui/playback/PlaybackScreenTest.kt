package us.nineworlds.serenity.ui.playback

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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

    private fun mockVideo(title: String = "Interstellar"): VideoContentInfo = mockk(relaxed = true) {
        every { getTitle() } returns title
        every { getSummary() } returns "A team of explorers travel through a wormhole in space."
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
        assertThat(lastIntent).isEqualTo(PlaybackIntent.SeekBy(-10000L))

        composeTestRule.onNodeWithTag("seek_forward_button").performSemanticsAction(SemanticsActions.OnClick)
        assertThat(lastIntent).isEqualTo(PlaybackIntent.SeekBy(30000L))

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
}
