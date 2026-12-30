package us.nineworlds.serenity.ui.browse

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import assertk.assertThat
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
import us.nineworlds.serenity.core.menus.MenuItem
import us.nineworlds.serenity.core.model.CategoryInfo
import us.nineworlds.serenity.core.model.VideoContentInfo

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
                    dataSource = coil.decode.DataSource.MEMORY_CACHE,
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
        val menuItem = MenuItem().apply { title = "Movies"; type = "movies" }
        val categoryInfo = CategoryInfo().apply { category = "Popular Movies" }
        val movieItem = video("1", "Inception")

        val contentState = BrowseState.Content(
            menuItems = listOf(menuItem),
            selectedMenuItem = menuItem,
            categories = listOf(categoryInfo),
            rows = listOf(BrowseCategoryRow(category = categoryInfo, items = listOf(movieItem))),
        )

        var selectedMenu: MenuItem? = null
        var selectedVideo: VideoContentInfo? = null

        composeTestRule.setContent {
            ImmersiveBrowseScreen(
                state = contentState,
                onSelectMenuItem = { selectedMenu = it },
                onFocusItem = {},
                onSelectItem = { selectedVideo = it },
                onRetry = {},
            )
        }

        composeTestRule.onNodeWithText("Movies").assertExists()
        composeTestRule.onNodeWithText("Popular Movies").assertExists()
        composeTestRule.onNodeWithText("Inception").assertExists()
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
                onRetry = { retried = true },
            )
        }

        composeTestRule.onNodeWithText("Network error").assertExists()
        composeTestRule.onNodeWithText("Retry").performClick()

        assertThat(retried).isTrue()
    }
}
