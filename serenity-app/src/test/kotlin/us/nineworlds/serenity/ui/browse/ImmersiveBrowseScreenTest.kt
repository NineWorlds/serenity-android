package us.nineworlds.serenity.ui.browse

import android.content.Context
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
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import assertk.assertThat
import assertk.assertions.isGreaterThan
import assertk.assertions.isGreaterThanOrEqualTo
import assertk.assertions.isLessThanOrEqualTo
import assertk.assertions.isTrue
import coil.Coil
import coil.ImageLoader
import io.mockk.every
import io.mockk.mockk
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import us.nineworlds.serenity.common.rest.Types
import us.nineworlds.serenity.core.menus.MenuItem
import us.nineworlds.serenity.core.model.CategoryInfo
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.ui.views.tvclock.TvClockState

/**
 * Task 3.4 — Robolectric Compose UI test for ImmersiveBrowseScreen (SPEC-003 Phase 3).
 */
@RunWith(RobolectricTestRunner::class)
class ImmersiveBrowseScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val syncInterceptor = object : coil.intercept.Interceptor {
            override suspend fun intercept(chain: coil.intercept.Interceptor.Chain): coil.request.ImageResult {
                val drawable = android.graphics.drawable.ColorDrawable(android.graphics.Color.RED)
                return coil.request.SuccessResult(
                    drawable = drawable,
                    request = chain.request,
                    dataSource = coil.decode.DataSource.MEMORY_CACHE
                )
            }
        }
        val imageLoader = ImageLoader.Builder(context)
            .components { add(syncInterceptor) }
            .build()
        Coil.setImageLoader(imageLoader)
    }

    private fun video(id: String, title: String): VideoContentInfo = mockk(relaxed = true) {
        every { id() } returns id
        every { getTitle() } returns title
        every { getBackgroundURL() } returns "http://bg/$id.jpg"
    }

    @Test
    fun `content state renders menu items and category rows`() {
        val menuItem = MenuItem().apply {
            title = "Movies"
            type = "movies"
        }
        val categoryInfo = CategoryInfo().apply { category = "Popular Movies" }
        val movieItem = video("1", "Inception")

        val contentState = BrowseState.Content(
            menuItems = listOf(menuItem),
            selectedMenuItem = menuItem,
            categories = listOf(categoryInfo),
            rows = listOf(BrowseCategoryRow(category = categoryInfo, items = listOf(movieItem)))
        )

        var selectedMenu: MenuItem? = null
        var selectedVideo: VideoContentInfo? = null

        composeTestRule.setContent {
            ImmersiveBrowseScreen(
                state = contentState,
                onSelectMenuItem = { selectedMenu = it },
                onFocusItem = {},
                onSelectItem = { selectedVideo = it },
                onRetry = {}
            )
        }

        composeTestRule.onNodeWithText("Movies").assertExists()
        composeTestRule.onNodeWithText("Popular Movies").assertExists()
        composeTestRule.onNodeWithContentDescription("Inception").assertExists()
    }

    @Test
    fun `selected menu item acquires focus when window gains focus`() {
        var windowFocused by mutableStateOf(false)
        val fakeWindowInfo = object : WindowInfo {
            override val isWindowFocused: Boolean
                get() = windowFocused
        }

        val movies = MenuItem().apply {
            title = "Movies"
            type = "movies"
        }
        val tvShows = MenuItem().apply {
            title = "TV shows"
            type = "tvshows"
        }
        val contentState = BrowseState.Content(
            menuItems = listOf(movies, tvShows),
            selectedMenuItem = movies
        )

        lateinit var focusManager: FocusManager

        composeTestRule.setContent {
            focusManager = LocalFocusManager.current
            CompositionLocalProvider(LocalWindowInfo provides fakeWindowInfo) {
                ImmersiveBrowseScreen(
                    state = contentState,
                    onSelectMenuItem = {},
                    onFocusItem = {},
                    onSelectItem = {},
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

        composeTestRule.onNodeWithText("Movies").assertIsFocused()
    }

    @Test
    fun `error state renders error message and handles retry click`() {
        var retried = false

        composeTestRule.setContent {
            ImmersiveBrowseScreen(
                state = BrowseState.Error("Network error"),
                onSelectMenuItem = {},
                onFocusItem = {},
                onSelectItem = {},
                onRetry = { retried = true }
            )
        }

        composeTestRule.onNodeWithText("Network error").assertExists()
        composeTestRule.onNodeWithText("Retry").performSemanticsAction(SemanticsActions.OnClick)

        assertThat(retried).isTrue()
    }

    @Test
    fun `focused hero metadata stays visible above category rows without overlapping`() {
        val movies = MenuItem().apply {
            title = "Movies"
            type = "movies"
        }
        val cat1 = CategoryInfo().apply { category = "All" }
        val cat2 = CategoryInfo().apply { category = "Recently Added" }
        val cat3 = CategoryInfo().apply { category = "Action" }
        val focusedMovie = video("1", "Three Amigos").apply {
            every { getSummary() } returns "Three unemployed actors accept an invitation to a Mexican village."
        }

        val contentState = BrowseState.Content(
            menuItems = listOf(movies),
            selectedMenuItem = movies,
            focusedItem = focusedMovie,
            categories = listOf(cat1, cat2, cat3),
            rows = listOf(
                BrowseCategoryRow(cat1, listOf(focusedMovie)),
                BrowseCategoryRow(cat2, listOf(video("2", "Dune"))),
                BrowseCategoryRow(cat3, listOf(video("3", "Inception")))
            )
        )

        composeTestRule.setContent {
            ImmersiveBrowseScreen(
                state = contentState,
                onSelectMenuItem = {},
                onFocusItem = {},
                onSelectItem = {},
                onRetry = {}
            )
        }
        composeTestRule.waitForIdle()

        val heroBottom = composeTestRule.onNodeWithText("Three Amigos").getUnclippedBoundsInRoot().bottom
        val firstRowTop = composeTestRule.onNodeWithText("All").getUnclippedBoundsInRoot().top
        assertThat(heroBottom).isLessThanOrEqualTo(firstRowTop)

        composeTestRule.onAllNodes(hasScrollToIndexAction())[1].performScrollToIndex(2)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Action").assertIsDisplayed()
        composeTestRule.onNodeWithText("Three Amigos").assertIsDisplayed()
    }

    @Test
    fun `episode item renders landscape card with title overlay and shows seriesName in hero`() {
        val tvShows = MenuItem().apply {
            title = "TV shows"
            type = "tvshows"
        }
        val onDeck = CategoryInfo().apply { category = "ondeck" }
        val episode = video("ep-1", "The Homecoming").apply {
            every { getType() } returns Types.EPISODE
            every { seriesName } returns "Star Trek: Deep Space Nine"
            every { seasonNumber } returns 2
            every { episodeNumber } returns 1
            every { getSummary() } returns "Kira and O'Brien try to rescue a Bajoran resistance fighter."
        }

        val contentState = BrowseState.Content(
            menuItems = listOf(tvShows),
            selectedMenuItem = tvShows,
            focusedItem = episode,
            categories = listOf(onDeck),
            rows = listOf(BrowseCategoryRow(onDeck, listOf(episode)))
        )

        composeTestRule.setContent {
            ImmersiveBrowseScreen(
                state = contentState,
                onSelectMenuItem = {},
                onFocusItem = {},
                onSelectItem = {},
                onRetry = {}
            )
        }
        composeTestRule.waitForIdle()

        // Hero displays seriesName + S02E01
        composeTestRule.onNodeWithText("Star Trek: Deep Space Nine • S02E01").assertIsDisplayed()

        // Episode card is landscape (width > height)
        val cardBounds = composeTestRule.onNodeWithContentDescription("The Homecoming").getUnclippedBoundsInRoot()
        assertThat(cardBounds.right - cardBounds.left).isGreaterThan(cardBounds.bottom - cardBounds.top)

        // Episode card displays both seriesName and episode title
        composeTestRule.onNodeWithText("Star Trek: Deep Space Nine").assertIsDisplayed()
        val titleNodes = composeTestRule.onAllNodes(androidx.compose.ui.test.hasText("The Homecoming")).fetchSemanticsNodes()
        assertThat(titleNodes.size).isGreaterThan(1)
    }

    @Test
    fun `content state renders TvClock to the left of the top menu bar`() {
        val movies = MenuItem().apply {
            title = "Movies"
            type = "movies"
        }
        val contentState = BrowseState.Content(
            menuItems = listOf(movies),
            selectedMenuItem = movies,
            categories = emptyList(),
            rows = emptyList()
        )

        composeTestRule.setContent {
            ImmersiveBrowseScreen(
                state = contentState,
                onSelectMenuItem = {},
                onFocusItem = {},
                onSelectItem = {},
                onRetry = {},
                clockState = TvClockState.Visible(formattedTime = "9:41 pm", is24Hour = false)
            )
        }
        composeTestRule.waitForIdle()

        val clockNode = composeTestRule.onNodeWithText("9:41 pm")
        clockNode.assertIsDisplayed()

        val clockBounds = clockNode.getUnclippedBoundsInRoot()
        val menuBounds = composeTestRule.onNodeWithText("Movies").getUnclippedBoundsInRoot()
        assertThat(menuBounds.left - clockBounds.right).isGreaterThanOrEqualTo(12.dp)
    }
}
