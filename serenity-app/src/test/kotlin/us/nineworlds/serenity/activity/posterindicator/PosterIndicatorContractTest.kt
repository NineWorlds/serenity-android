package us.nineworlds.serenity.activity.posterindicator

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.core.model.VideoContentInfo

/**
 * SPEC-002 Task 3.1 (Phase 3) — RED contract tests for the PosterIndicator MVI
 * state machine.
 *
 * Pure JVM; no Robolectric, no Android framework. Extracts the indicator
 * behavior from legacy `AbstractPosterImageViewHolder.toggleProgressIndicator`:
 *  - progress fraction with the legacy 10% floor (progress < 10 → 10)
 *  - watched indicator visibility (watched hides the progress indicator)
 *  - focused/unfocused visual state for TV browsing
 */
class PosterIndicatorContractTest {

    private val video: VideoContentInfo =
        mockk {
            every { isWatched } returns false
            every { isPartiallyWatched } returns false
            every { resumeOffset } returns 0
            every { duration } returns 1800000
            every { getImageURL() } returns "http://example.com/poster.jpg"
            every { getTitle() } returns "Pilot"
        }

    @Test
    fun `initial state is hidden`() = runTest {
        val underTest: MviPresenter<PosterIndicatorIntent, PosterIndicatorState, PosterIndicatorEffect> = PosterIndicatorViewModel()

        assertThat(underTest.state.value).isEqualTo(PosterIndicatorState.Hidden)
    }

    @Test
    fun `BindProgress exposes progress fraction`() = runTest {
        val underTest: MviPresenter<PosterIndicatorIntent, PosterIndicatorState, PosterIndicatorEffect> = PosterIndicatorViewModel()

        underTest.processIntent(PosterIndicatorIntent.BindProgress(dividend = 7200, divisor = 18000))

        val visible = underTest.state.value as PosterIndicatorState.Visible
        assertThat(visible.progressFraction).isEqualTo(0.4f)
        assertThat(visible.isWatched).isEqualTo(false)
    }

    @Test
    fun `BindProgress applies ten percent floor`() = runTest {
        val underTest: MviPresenter<PosterIndicatorIntent, PosterIndicatorState, PosterIndicatorEffect> = PosterIndicatorViewModel()

        underTest.processIntent(PosterIndicatorIntent.BindProgress(dividend = 900, divisor = 18000))

        val visible = underTest.state.value as PosterIndicatorState.Visible
        assertThat(visible.progressFraction).isEqualTo(0.1f)
    }

    @Test
    fun `BindProgress clamps to full when watched`() = runTest {
        every { video.isWatched } returns true
        val underTest: MviPresenter<PosterIndicatorIntent, PosterIndicatorState, PosterIndicatorEffect> = PosterIndicatorViewModel()

        underTest.processIntent(PosterIndicatorIntent.BindVideo(video))

        val visible = underTest.state.value as PosterIndicatorState.Visible
        assertThat(visible.isWatched).isEqualTo(true)
        assertThat(visible.progressFraction).isNull()
    }

    @Test
    fun `BindProgress ignores zero divisor`() = runTest {
        val underTest: MviPresenter<PosterIndicatorIntent, PosterIndicatorState, PosterIndicatorEffect> = PosterIndicatorViewModel()

        underTest.processIntent(PosterIndicatorIntent.BindProgress(dividend = 100, divisor = 0))

        assertThat(underTest.state.value).isEqualTo(PosterIndicatorState.Hidden)
    }

    @Test
    fun `Focus marks state focused`() = runTest {
        val underTest: MviPresenter<PosterIndicatorIntent, PosterIndicatorState, PosterIndicatorEffect> = PosterIndicatorViewModel()
        underTest.processIntent(PosterIndicatorIntent.BindProgress(dividend = 7200, divisor = 18000))

        underTest.processIntent(PosterIndicatorIntent.Focus)

        val visible = underTest.state.value as PosterIndicatorState.Visible
        assertThat(visible.isFocused).isEqualTo(true)
    }

    @Test
    fun `Unfocus marks state unfocused`() = runTest {
        val underTest: MviPresenter<PosterIndicatorIntent, PosterIndicatorState, PosterIndicatorEffect> = PosterIndicatorViewModel()
        underTest.processIntent(PosterIndicatorIntent.BindProgress(dividend = 7200, divisor = 18000))
        underTest.processIntent(PosterIndicatorIntent.Focus)

        underTest.processIntent(PosterIndicatorIntent.Unfocus)

        val visible = underTest.state.value as PosterIndicatorState.Visible
        assertThat(visible.isFocused).isEqualTo(false)
    }

    @Test
    fun `Hide returns to hidden state`() = runTest {
        val underTest: MviPresenter<PosterIndicatorIntent, PosterIndicatorState, PosterIndicatorEffect> = PosterIndicatorViewModel()
        underTest.processIntent(PosterIndicatorIntent.BindProgress(dividend = 7200, divisor = 18000))

        underTest.processIntent(PosterIndicatorIntent.Hide)

        assertThat(underTest.state.value).isEqualTo(PosterIndicatorState.Hidden)
    }

    @Test
    fun `state flow emits each transition`() = runTest {
        val underTest: MviPresenter<PosterIndicatorIntent, PosterIndicatorState, PosterIndicatorEffect> = PosterIndicatorViewModel()

        underTest.state.test {
            assertThat(awaitItem()).isEqualTo(PosterIndicatorState.Hidden)

            underTest.processIntent(PosterIndicatorIntent.BindProgress(dividend = 7200, divisor = 18000))
            assertThat(awaitItem()).isInstanceOf(PosterIndicatorState.Visible::class)

            underTest.processIntent(PosterIndicatorIntent.Hide)
            assertThat(awaitItem()).isEqualTo(PosterIndicatorState.Hidden)
        }
    }
}
