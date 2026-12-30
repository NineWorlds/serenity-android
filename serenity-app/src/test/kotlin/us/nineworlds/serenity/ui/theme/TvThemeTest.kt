package us.nineworlds.serenity.ui.theme

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.tv.material3.Text
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TvThemeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `TvTheme renders content inside TvMaterialTheme`() {
        composeTestRule.setContent {
            TvTheme {
                Text("TvTheme Content")
            }
        }

        composeTestRule.onNodeWithText("TvTheme Content").assertExists()
    }
}
