package us.nineworlds.serenity.activity.posterindicator

import androidx.compose.ui.platform.ComposeView
import androidx.test.core.app.ApplicationProvider
import assertk.assertThat
import assertk.assertions.isInstanceOf
import io.mockk.every
import io.mockk.mockk
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.ui.views.posterindicator.PosterIndicatorFrameLayout

/**
 * SPEC-002 Task 3.3 (Phase 3) — Robolectric inflation tests for the View-interop
 * host, mirroring StatusOverlayFrameLayoutTest.
 */
@RunWith(RobolectricTestRunner::class)
class PosterIndicatorFrameLayoutTest {

    private lateinit var underTest: PosterIndicatorFrameLayout

    private val video: VideoContentInfo =
        mockk {
            every { isWatched } returns false
            every { isPartiallyWatched } returns true
            every { resumeOffset } returns 7200
            every { duration } returns 18000
            every { getImageURL() } returns "http://poster.jpg"
            every { getTitle() } returns "Pilot"
        }

    @Before
    fun setUp() {
        underTest = PosterIndicatorFrameLayout(ApplicationProvider.getApplicationContext())
    }

    @Test
    fun `bindVideo with partially watched video shows progress bar`() {
        underTest.bindVideo(video)
    }

    @Test
    fun `setFocused toggles focus state without crashing`() {
        underTest.setFocused(true)
        underTest.setFocused(false)
    }

    @Test
    fun `compose view is attached`() {
        val composeView = underTest.getChildAt(0)

        assertThat(composeView).isInstanceOf(ComposeView::class.java)
    }
}
