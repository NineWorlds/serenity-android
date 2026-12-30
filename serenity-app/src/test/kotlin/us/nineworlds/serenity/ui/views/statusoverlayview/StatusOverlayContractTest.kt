package us.nineworlds.serenity.ui.views.statusoverlayview

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.rest.Types
import us.nineworlds.serenity.core.model.VideoContentInfo

/**
 * SPEC-002 Task 2.1 (Phase 2) — RED contract tests for the StatusOverlay MVI state machine.
 *
 * Pure JVM; no Robolectric, no Android framework. Covers the legacy Moxy behavior
 * (StatusOverlayContract.java + StatusOverlayPresenter.java):
 *  - idle → visible lifecycle (replaces reset()/refresh())
 *  - watched indicator (replaces toggleWatchedIndicator)
 *  - partially-watched progress indicator with 10% floor (replaces toggleProgressIndicator)
 *  - poster + title metadata population (replaces populatePosterImage / episodeInfo)
 */
class StatusOverlayContractTest {

    private val video: VideoContentInfo =
        mockk(relaxed = true) {
            every { getImageURL() } returns "http://example.com/poster.jpg"
            every { getTitle() } returns "Pilot"
            every { seriesName } returns "Serenity"
            every { getType() } returns Types.EPISODE
            every { isWatched } returns false
            every { isPartiallyWatched } returns false
            every { resumeOffset } returns 0
            every { duration } returns 1800000
        }

    @Test
    fun `initial state is idle`() = runTest {
        val underTest: MviPresenter<StatusOverlayIntent, StatusOverlayState, StatusOverlayEffect> = StatusOverlayViewModel()

        assertThat(underTest.state.value).isEqualTo(StatusOverlayState.Idle)
    }

    @Test
    fun `BindContent transitions idle to visible with poster url and watched state`() = runTest {
        val underTest: MviPresenter<StatusOverlayIntent, StatusOverlayState, StatusOverlayEffect> = StatusOverlayViewModel()
        every { video.isWatched } returns true

        underTest.processIntent(StatusOverlayIntent.BindContent(video))

        val visible = underTest.state.value as StatusOverlayState.Visible
        assertThat(visible.posterUrl).isEqualTo("http://example.com/poster.jpg")
        assertThat(visible.isWatched).isEqualTo(true)
        assertThat(visible.titleLines).isEqualTo(listOf("Serenity", "Pilot"))
    }

    @Test
    fun `BindContent for movie hides series title line`() = runTest {
        val underTest: MviPresenter<StatusOverlayIntent, StatusOverlayState, StatusOverlayEffect> = StatusOverlayViewModel()
        every { video.getType() } returns Types.MOVIES

        underTest.processIntent(StatusOverlayIntent.BindContent(video))

        val visible = underTest.state.value as StatusOverlayState.Visible
        assertThat(visible.titleLines).isEqualTo(listOf("Pilot"))
    }

    @Test
    fun `partially watched video floors progress percent at 10`() = runTest {
        val underTest: MviPresenter<StatusOverlayIntent, StatusOverlayState, StatusOverlayEffect> = StatusOverlayViewModel()
        every { video.isPartiallyWatched } returns true
        every { video.resumeOffset } returns 90000 // 5% of 30min → floored to 10

        underTest.processIntent(StatusOverlayIntent.BindContent(video))

        val visible = underTest.state.value as StatusOverlayState.Visible
        assertThat(visible.progressPercent).isEqualTo(10)
    }

    @Test
    fun `partially watched video computes progress percent normally above floor`() = runTest {
        val underTest: MviPresenter<StatusOverlayIntent, StatusOverlayState, StatusOverlayEffect> = StatusOverlayViewModel()
        every { video.isPartiallyWatched } returns true
        every { video.resumeOffset } returns 900000 // 50% of 30min

        underTest.processIntent(StatusOverlayIntent.BindContent(video))

        val visible = underTest.state.value as StatusOverlayState.Visible
        assertThat(visible.progressPercent).isEqualTo(50)
    }

    @Test
    fun `partially watched video never shows watched indicator`() = runTest {
        val underTest: MviPresenter<StatusOverlayIntent, StatusOverlayState, StatusOverlayEffect> = StatusOverlayViewModel()
        every { video.isPartiallyWatched } returns true
        every { video.isWatched } returns true // legacy quirk: partial wins over watched

        underTest.processIntent(StatusOverlayIntent.BindContent(video))

        val visible = underTest.state.value as StatusOverlayState.Visible
        assertThat(visible.isWatched).isEqualTo(false)
    }

    @Test
    fun `Refresh rebinds content into visible state`() = runTest {
        val underTest: MviPresenter<StatusOverlayIntent, StatusOverlayState, StatusOverlayEffect> = StatusOverlayViewModel()
        every { video.isWatched } returns true

        underTest.processIntent(StatusOverlayIntent.BindContent(video))
        underTest.processIntent(StatusOverlayIntent.Refresh)

        val visible = underTest.state.value as StatusOverlayState.Visible
        assertThat(visible.isWatched).isEqualTo(true)
    }

    @Test
    fun `Hide transitions back to idle`() = runTest {
        val underTest: MviPresenter<StatusOverlayIntent, StatusOverlayState, StatusOverlayEffect> = StatusOverlayViewModel()

        underTest.processIntent(StatusOverlayIntent.BindContent(video))
        underTest.processIntent(StatusOverlayIntent.Hide)

        assertThat(underTest.state.value).isEqualTo(StatusOverlayState.Idle)
    }

    @Test
    fun `Hide from idle is a no-op`() = runTest {
        val underTest: MviPresenter<StatusOverlayIntent, StatusOverlayState, StatusOverlayEffect> = StatusOverlayViewModel()

        underTest.processIntent(StatusOverlayIntent.Hide)

        assertThat(underTest.state.value).isEqualTo(StatusOverlayState.Idle)
    }
}
