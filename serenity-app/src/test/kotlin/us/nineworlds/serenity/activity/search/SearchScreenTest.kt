package us.nineworlds.serenity.activity.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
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

@RunWith(RobolectricTestRunner::class)
class SearchScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `built-in TV keyboard keys update query and survive state transitions`() {
        var state by mutableStateOf<SearchState>(SearchState.Idle)
        val queries = mutableListOf<String>()

        composeTestRule.setContent {
            SearchScreen(
                state = state,
                onQueryChanged = { queries.add(it) },
                onSelect = {}
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("S").performSemanticsAction(SemanticsActions.OnClick)
        state = SearchState.Searching
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("T").performSemanticsAction(SemanticsActions.OnClick)
        state = SearchState.NoResults
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Space").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("A").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()
        assertThat(queries.last()).isEqualTo("st a")

        composeTestRule.onNodeWithText("⌫").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()
        assertThat(queries.last()).isEqualTo("st ")

        composeTestRule.onNodeWithText("Clear").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()
        assertThat(queries.last()).isEqualTo("")
    }

    @Test
    fun `results state renders movie cards and invokes onSelect on click`() {
        val movie = mockk<VideoContentInfo> {
            every { getTitle() } returns "Three Amigos"
            every { getImageURL() } returns null
        }
        var selectedIndex = -1

        composeTestRule.setContent {
            SearchScreen(
                state = SearchState.Results(listOf(movie)),
                onQueryChanged = {},
                onSelect = { selectedIndex = it }
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Three Amigos")
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()
        assertThat(selectedIndex).isEqualTo(0)
    }
}
