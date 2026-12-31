package us.nineworlds.serenity.activity.statusoverlay

import androidx.test.core.app.ApplicationProvider
import io.mockk.every
import io.mockk.mockk
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import us.nineworlds.serenity.common.rest.Types
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.ui.views.statusoverlayview.StatusOverlayFrameLayout

/**
 * SPEC-002 Task 2.3 (Phase 2) — Robolectric inflation test for the ComposeView
 * interop wrapper. Verifies the legacy View API surface still works after the
 * Compose strangulation.
 */
@RunWith(RobolectricTestRunner::class)
class StatusOverlayFrameLayoutTest {

    private val video: VideoContentInfo =
        mockk<VideoContentInfo> {
            every { getImageURL() } returns "http://example.com/poster.jpg"
            every { getTitle() } returns "Pilot"
            every { getType() } returns Types.EPISODE
            every { seriesName } returns "Serenity"
            every { isWatched } returns false
            every { isPartiallyWatched } returns false
            every { resumeOffset } returns 0
            every { duration } returns 1800000
        }

    @Test
    fun `inflates with Compose child without crashing`() {
        StatusOverlayFrameLayout(context = ApplicationProvider.getApplicationContext())
    }

    @Test
    fun `bindContent does not crash with episode content`() {
        val view =
            StatusOverlayFrameLayout(context = ApplicationProvider.getApplicationContext())

        view.bindContent(video)
        view.refresh()
        view.reset()
    }
}
