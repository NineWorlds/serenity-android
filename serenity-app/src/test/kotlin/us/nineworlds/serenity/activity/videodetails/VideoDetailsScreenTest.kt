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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import assertk.assertThat
import assertk.assertions.contains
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
}
