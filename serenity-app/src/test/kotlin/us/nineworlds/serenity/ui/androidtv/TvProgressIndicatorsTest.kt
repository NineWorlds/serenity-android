package us.nineworlds.serenity.ui.androidtv

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TvProgressIndicatorsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `TvLoadingIndicator exposes indeterminate progress semantics`() {
        composeTestRule.setContent {
            TvLoadingIndicator()
        }

        composeTestRule
            .onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
            .assertExists()
            .assertRangeInfoEquals(ProgressBarRangeInfo.Indeterminate)
    }

    @Test
    fun `TvLinearProgressBar exposes determinate progress semantics`() {
        composeTestRule.setContent {
            TvLinearProgressBar(progress = { 0.4f })
        }

        val expected = ProgressBarRangeInfo(current = 0.4f, range = 0f..1f)
        composeTestRule
            .onNode(hasProgressBarRangeInfo(expected))
            .assertExists()
            .assertRangeInfoEquals(expected)
    }

    @Test
    fun `TvLinearProgressBar clamps out of range progress values`() {
        composeTestRule.setContent {
            TvLinearProgressBar(progress = { 1.5f })
        }

        val expected = ProgressBarRangeInfo(current = 1f, range = 0f..1f)
        composeTestRule
            .onNode(hasProgressBarRangeInfo(expected))
            .assertExists()
            .assertRangeInfoEquals(expected)
    }
}
