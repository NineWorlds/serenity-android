package us.nineworlds.serenity.activity.tvsettings

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.core.repository.SettingsRepository

/**
 * RED contract tests for the TvSettings MVI state machine (SPEC-002 Phase 6,
 * Task 6.1). Pure JVM; [SettingsRepository] is a MockK fake. Preference
 * load/save round-trips must flow through the repository — no direct
 * SharedPreferences usage (Task 6.7 invariant).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TvSettingsContractTest {

    private val settingsRepository: SettingsRepository = mockk()
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.underTest(): MviPresenter<TvSettingsIntent, TvSettingsState, TvSettingsEffect> {
        every { settingsRepository.getBoolean(any(), any()) } returns false
        every { settingsRepository.getString(any(), any()) } returns "all"
        every { settingsRepository.setBoolean(any(), any()) } just Runs
        every { settingsRepository.setString(any(), any()) } just Runs
        return TvSettingsViewModel(
            settingsRepository = settingsRepository
        )
    }

    @Test
    fun `initial state loads settings from repository`() = runTest {
        val underTest = underTest()
        every { settingsRepository.getBoolean("overscan_compensation", false) } returns true
        every { settingsRepository.getBoolean("external_player", false) } returns true
        every { settingsRepository.getString("serenity_category_filter", "all") } returns "movies"
        runCurrent()

        val ready = underTest.state.value as TvSettingsState.Ready
        assertThat(ready.items.first { it.key == "overscan_compensation" }.isChecked).isEqualTo(true)
        assertThat(ready.items.first { it.key == "external_player" }.isChecked).isEqualTo(true)
        assertThat(ready.items.first { it.key == "serenity_category_filter" }.value).isEqualTo("movies")
    }

    @Test
    fun `Toggle saves through repository and updates state`() = runTest {
        every { settingsRepository.getBoolean(any(), any()) } returns false
        every { settingsRepository.getString(any(), any()) } returns "all"
        val underTest = underTest()
        runCurrent()

        underTest.processIntent(TvSettingsIntent.Toggle(key = "overscan_compensation", value = true))
        runCurrent()

        verify { settingsRepository.setBoolean("overscan_compensation", true) }
        val ready = underTest.state.value as TvSettingsState.Ready
        assertThat(ready.items.first { it.key == "overscan_compensation" }.isChecked).isEqualTo(true)
    }

    @Test
    fun `SelectListOption saves through repository and updates state`() = runTest {
        every { settingsRepository.getBoolean(any(), any()) } returns false
        every { settingsRepository.getString(any(), any()) } returns "all"
        val underTest = underTest()
        runCurrent()

        underTest.processIntent(TvSettingsIntent.SelectListOption(key = "serenity_category_filter", value = "movies"))
        runCurrent()

        verify { settingsRepository.setString("serenity_category_filter", "movies") }
        val ready = underTest.state.value as TvSettingsState.Ready
        assertThat(ready.items.first { it.key == "serenity_category_filter" }.value).isEqualTo("movies")
    }

    @Test
    fun `OpenManualServer emits NavigateToManualServer effect`() = runTest {
        every { settingsRepository.getBoolean(any(), any()) } returns false
        every { settingsRepository.getString(any(), any()) } returns "all"
        val underTest = underTest()
        runCurrent()

        underTest.effect.test {
            underTest.processIntent(TvSettingsIntent.OpenManualServer)
            runCurrent()
            assertThat(awaitItem()).isInstanceOf(TvSettingsEffect.NavigateToManualServer::class)
        }
    }
}
