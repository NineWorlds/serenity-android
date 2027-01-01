package us.nineworlds.serenity.activity.videodetails

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.isEqualTo
import coil.Coil
import coil.ImageLoader
import coil.intercept.Interceptor
import coil.request.SuccessResult
import io.mockk.every
import io.mockk.mockk
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import us.nineworlds.serenity.core.model.SeriesContentInfo
import us.nineworlds.serenity.core.model.VideoContentInfo

@RunWith(RobolectricTestRunner::class)
class VideoDetailsScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val requestedUrls = mutableListOf<Any>()

    @Before
    fun setUp() {
        requestedUrls.clear()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val interceptor = object : Interceptor {
            override suspend fun intercept(chain: Interceptor.Chain): coil.request.ImageResult {
                requestedUrls.add(chain.request.data)
                return SuccessResult(
                    drawable = ColorDrawable(Color.DKGRAY),
                    request = chain.request,
                    dataSource = coil.decode.DataSource.MEMORY_CACHE
                )
            }
        }
        Coil.setImageLoader(
            ImageLoader.Builder(context)
                .components { add(interceptor) }
                .build()
        )
    }

    private fun mockSeries(): SeriesContentInfo = mockk {
        every { getTitle() } returns "Brisco County"
        every { getSummary() } returns "Western sci-fi adventure"
        every { getBackgroundURL() } returns null
        every { getImageURL() } returns ""
        every { thumbNailURL } returns "http://emby/series-poster.jpg"
        every { key } returns "s1"
    }

    private fun mockSeason(): SeriesContentInfo = mockk {
        every { getTitle() } returns "Season 1"
        every { key } returns "season-1"
    }

    private fun mockEpisode(id: String, title: String): VideoContentInfo = mockk {
        every { id() } returns id
        every { getTitle() } returns title
        every { getImageURL() } returns "http://emby/ep-$id.jpg"
        every { resumeOffset } returns 0
        every { duration } returns 0
    }

    @Test
    fun `series details loads thumbNailURL poster and focuses first episode when window gains focus`() {
        var windowFocused by mutableStateOf(false)
        val fakeWindowInfo = object : WindowInfo {
            override val isWindowFocused: Boolean
                get() = windowFocused
        }

        val season = mockSeason()
        val pilot = mockEpisode("1", "Pilot")
        val content = VideoDetailsState.Content(
            videoInfo = mockSeries(),
            seasons = listOf(season),
            seasonEpisodes = mapOf("Season 1" to listOf(pilot))
        )

        lateinit var focusManager: FocusManager

        composeTestRule.setContent {
            focusManager = LocalFocusManager.current
            CompositionLocalProvider(LocalWindowInfo provides fakeWindowInfo) {
                VideoDetailsScreen(
                    state = content,
                    onPlayVideo = { _, _ -> },
                    onSelectEpisode = {},
                    onAddToQueue = {},
                    onRetry = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.runOnIdle {
            focusManager.clearFocus(force = true)
            windowFocused = true
        }
        composeTestRule.waitForIdle()

        assertThat(requestedUrls).contains("http://emby/series-poster.jpg")
        composeTestRule.onNodeWithText("Pilot").assertIsFocused()
    }

    @Test
    fun `hero title and poster stay visible when multiple seasons are scrolled`() {
        val season1 = mockk<SeriesContentInfo> {
            every { getTitle() } returns "Season 1"
            every { key } returns "s1"
        }
        val season2 = mockk<SeriesContentInfo> {
            every { getTitle() } returns "Season 2"
            every { key } returns "s2"
        }
        val season3 = mockk<SeriesContentInfo> {
            every { getTitle() } returns "Season 3"
            every { key } returns "s3"
        }

        val content = VideoDetailsState.Content(
            videoInfo = mockSeries(),
            seasons = listOf(season1, season2, season3),
            seasonEpisodes = mapOf(
                "Season 1" to listOf(mockEpisode("1", "Emissary")),
                "Season 2" to listOf(mockEpisode("2", "The Homecoming")),
                "Season 3" to listOf(mockEpisode("3", "The Search"))
            )
        )

        composeTestRule.setContent {
            VideoDetailsScreen(
                state = content,
                onPlayVideo = { _, _ -> },
                onSelectEpisode = {},
                onAddToQueue = {},
                onRetry = {}
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Season 3").performScrollTo()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Brisco County").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Brisco County").assertIsDisplayed()
    }

    @Test
    fun `focused episode title, season, and summary render beneath series summary in hero`() {
        val season = mockSeason()
        val pilot = mockk<VideoContentInfo> {
            every { id() } returns "ep-1"
            every { getTitle() } returns "Pilot"
            every { seasonNumber } returns 1
            every { episodeNumber } returns 1
            every { getSummary() } returns "Brisco hunts down John Bly across the frontier."
            every { getImageURL() } returns "http://emby/ep-1.jpg"
            every { resumeOffset } returns 0
            every { duration } returns 0
        }

        val content = VideoDetailsState.Content(
            videoInfo = mockSeries(),
            seasons = listOf(season),
            seasonEpisodes = mapOf("Season 1" to listOf(pilot)),
            focusedEpisode = pilot
        )

        composeTestRule.setContent {
            VideoDetailsScreen(
                state = content,
                onPlayVideo = { _, _ -> },
                onSelectEpisode = {},
                onAddToQueue = {},
                onRetry = {}
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Season 1 • Episode 1 — Pilot").assertIsDisplayed()
        composeTestRule.onNodeWithText("Brisco hunts down John Bly across the frontier.").assertIsDisplayed()
    }

    @Test
    fun `media badges row renders mapped legacy icons and modern HEVC pill fallback`() {
        val movie = mockk<VideoContentInfo> {
            every { id() } returns "m1"
            every { getTitle() } returns "Interstellar"
            every { getSummary() } returns "Wormhole adventure"
            every { getBackgroundURL() } returns null
            every { getImageURL() } returns "http://emby/movie-poster.jpg"
        }

        val content = VideoDetailsState.Content(
            videoInfo = movie,
            mediaBadges = MediaBadgeInfo(
                contentRating = "PG-13",
                videoResolution = "1080",
                videoCodec = "hevc",
                audioCodec = "aac",
                audioChannels = "6",
                isDirectPlay = true
            )
        )

        composeTestRule.setContent {
            VideoDetailsScreen(
                state = content,
                onPlayVideo = { _, _ -> },
                onSelectEpisode = {},
                onAddToQueue = {},
                onRetry = {}
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("media_badge_row").assertIsDisplayed()
        composeTestRule.onNodeWithText("HEVC").assertIsDisplayed()
    }

    @Test
    fun `media badges row does not exist when mediaBadges is null`() {
        val movie = mockk<VideoContentInfo> {
            every { id() } returns "m1"
            every { getTitle() } returns "Interstellar"
            every { getSummary() } returns "Wormhole adventure"
            every { getBackgroundURL() } returns null
            every { getImageURL() } returns "http://emby/movie-poster.jpg"
        }

        val content = VideoDetailsState.Content(
            videoInfo = movie,
            mediaBadges = null
        )

        composeTestRule.setContent {
            VideoDetailsScreen(
                state = content,
                onPlayVideo = { _, _ -> },
                onSelectEpisode = {},
                onAddToQueue = {},
                onRetry = {}
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("media_badge_row").assertDoesNotExist()
    }

    @Test
    fun `resume button displays formatted timestamp when resumePosition is greater than zero`() {
        val movie = mockk<VideoContentInfo> {
            every { id() } returns "m1"
            every { getTitle() } returns "Interstellar"
            every { getSummary() } returns "Wormhole adventure"
            every { getBackgroundURL() } returns null
            every { getImageURL() } returns "http://emby/movie-poster.jpg"
        }

        val content = VideoDetailsState.Content(
            videoInfo = movie,
            resumePosition = 2_535_000L // 42m 15s
        )

        composeTestRule.setContent {
            VideoDetailsScreen(
                state = content,
                onPlayVideo = { _, _ -> },
                onSelectEpisode = {},
                onAddToQueue = {},
                onRetry = {}
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Resume (42:15)").assertIsDisplayed()
    }

    @Test
    fun `hero displays Resume at timestamp when focused episode has resumeOffset greater than zero`() {
        val season = mockSeason()
        val pilot = mockk<VideoContentInfo> {
            every { id() } returns "ep-1"
            every { getTitle() } returns "Pilot"
            every { seasonNumber } returns 1
            every { episodeNumber } returns 1
            every { getSummary() } returns "Brisco hunts down John Bly."
            every { getImageURL() } returns "http://emby/ep-1.jpg"
            every { resumeOffset } returns 862_000 // 14m 22s
            every { duration } returns 0
        }

        val content = VideoDetailsState.Content(
            videoInfo = mockSeries(),
            seasons = listOf(season),
            seasonEpisodes = mapOf("Season 1" to listOf(pilot)),
            focusedEpisode = pilot
        )

        composeTestRule.setContent {
            VideoDetailsScreen(
                state = content,
                onPlayVideo = { _, _ -> },
                onSelectEpisode = {},
                onAddToQueue = {},
                onRetry = {}
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Resume at 14:22").assertIsDisplayed()
    }

    @Test
    fun `formatResumeTime formats milliseconds correctly for minutes and hours`() {
        assertThat(formatResumeTime(2_535_000L)).isEqualTo("42:15")
        assertThat(formatResumeTime(4_350_000L)).isEqualTo("1:12:30")
        assertThat(formatResumeTime(9_000L)).isEqualTo("0:09")
        assertThat(formatResumeTime(0L)).isEqualTo("0:00")
    }

    @Test
    fun `episode card displays progress bar overlay when resumeOffset and duration are greater than zero`() {
        val season = mockSeason()
        val pilot = mockk<VideoContentInfo> {
            every { id() } returns "ep-1"
            every { getTitle() } returns "Pilot"
            every { seasonNumber } returns 1
            every { episodeNumber } returns 1
            every { getSummary() } returns "Brisco hunts down John Bly."
            every { getImageURL() } returns "http://emby/ep-1.jpg"
            every { resumeOffset } returns 862_000
            every { duration } returns 2_700_000
        }

        val content = VideoDetailsState.Content(
            videoInfo = mockSeries(),
            seasons = listOf(season),
            seasonEpisodes = mapOf("Season 1" to listOf(pilot)),
            focusedEpisode = pilot
        )

        composeTestRule.setContent {
            VideoDetailsScreen(
                state = content,
                onPlayVideo = { _, _ -> },
                onSelectEpisode = {},
                onAddToQueue = {},
                onRetry = {}
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("episode_progress_bar", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `clicking partially watched episode card toggles sub-card action overlay with Resume and Play options`() {
        val season = mockSeason()
        val pilot = mockk<VideoContentInfo> {
            every { id() } returns "ep-1"
            every { getTitle() } returns "Pilot"
            every { seasonNumber } returns 1
            every { episodeNumber } returns 1
            every { getSummary() } returns "Brisco hunts down John Bly."
            every { getImageURL() } returns "http://emby/ep-1.jpg"
            every { resumeOffset } returns 862_000
            every { duration } returns 2_700_000
        }

        val content = VideoDetailsState.Content(
            videoInfo = mockSeries(),
            seasons = listOf(season),
            seasonEpisodes = mapOf("Season 1" to listOf(pilot)),
            focusedEpisode = pilot
        )

        val playInvocations = mutableListOf<Pair<VideoContentInfo, Boolean>>()

        composeTestRule.setContent {
            VideoDetailsScreen(
                state = content,
                onPlayVideo = { video, isResume -> playInvocations.add(video to isResume) },
                onSelectEpisode = {},
                onAddToQueue = {},
                onRetry = {}
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNode(hasClickAction() and hasText("Pilot"))
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("episode_action_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithText("Resume (14:22)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Play").assertIsDisplayed()

        composeTestRule.onNodeWithText("Resume (14:22)")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()

        assertThat(playInvocations).isEqualTo(listOf(pilot to true))
        composeTestRule.onNodeWithTag("episode_action_overlay").assertDoesNotExist()

        composeTestRule.onNode(hasClickAction() and hasText("Pilot"))
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Play")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()

        assertThat(playInvocations).isEqualTo(listOf(pilot to true, pilot to false))
        composeTestRule.onNodeWithTag("episode_action_overlay").assertDoesNotExist()
    }

    @Test
    fun `hero displays Transcode indicator when direct play is not supported`() {
        val movie = mockk<VideoContentInfo> {
            every { id() } returns "m1"
            every { getTitle() } returns "Interstellar"
            every { getSummary() } returns "Wormhole adventure"
            every { getBackgroundURL() } returns null
            every { getImageURL() } returns "http://emby/movie-poster.jpg"
        }

        val content = VideoDetailsState.Content(
            videoInfo = movie,
            mediaBadges = MediaBadgeInfo(
                videoCodec = "hevc",
                audioCodec = "dts",
                isDirectPlay = false
            )
        )

        composeTestRule.setContent {
            VideoDetailsScreen(
                state = content,
                onPlayVideo = { _, _ -> },
                onSelectEpisode = {},
                onAddToQueue = {},
                onRetry = {}
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("transcode_indicator").assertIsDisplayed()
        composeTestRule.onNodeWithText("Transcode").assertIsDisplayed()
    }

    @Test
    fun `hero hides Transcode indicator when direct play is supported`() {
        val movie = mockk<VideoContentInfo> {
            every { id() } returns "m1"
            every { getTitle() } returns "Interstellar"
            every { getSummary() } returns "Wormhole adventure"
            every { getBackgroundURL() } returns null
            every { getImageURL() } returns "http://emby/movie-poster.jpg"
        }

        val content = VideoDetailsState.Content(
            videoInfo = movie,
            mediaBadges = MediaBadgeInfo(
                videoCodec = "h264",
                audioCodec = "aac",
                isDirectPlay = true
            )
        )

        composeTestRule.setContent {
            VideoDetailsScreen(
                state = content,
                onPlayVideo = { _, _ -> },
                onSelectEpisode = {},
                onAddToQueue = {},
                onRetry = {}
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("transcode_indicator").assertDoesNotExist()
    }
}
