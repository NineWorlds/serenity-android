package us.nineworlds.serenity.activity.tvsettings

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import us.nineworlds.serenity.common.domain.model.ClientType
import us.nineworlds.serenity.common.domain.model.ServerConnection
import us.nineworlds.serenity.common.domain.model.ServerConnectionState
import us.nineworlds.serenity.common.domain.repository.PreferencesRepository
import us.nineworlds.serenity.common.mvi.MviPresenter

/**
 * RED contract tests for the manual-server-entry MVI state machine (SPEC-002
 * Phase 6, Task 6.3). Pure JVM; [PreferencesRepository] is a MockK fake.
 * Port defaults come from the repository contract (Emby 8096 / Plex 32400).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TvManualServerSettingsContractTest {

    private val preferencesRepository: PreferencesRepository = mockk()
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.underTest(
        saved: ServerConnection = ServerConnection(ClientType.Emby, "192.168.1.50", "8096")
    ): MviPresenter<TvManualServerSettingsIntent, TvManualServerSettingsState, TvManualServerSettingsEffect> {
        every { preferencesRepository.serverConnectionState } returns MutableStateFlow(ServerConnectionState.Connected(saved))
        coEvery { preferencesRepository.setServerConnection(any()) } just Runs
        return TvManualServerSettingsViewModel(
            preferencesRepository = preferencesRepository
        )
    }

    @Test
    fun `initial state pre-fills from saved connection`() = runTest {
        val underTest = underTest(saved = ServerConnection(ClientType.Emby, "192.168.1.60", "8096"))
        runCurrent()

        val ready = underTest.state.value as TvManualServerSettingsState.Ready
        assertThat(ready.clientType).isEqualTo(ClientType.Emby)
        assertThat(ready.ipAddress).isEqualTo("192.168.1.60")
        assertThat(ready.port).isEqualTo("8096")
    }

    @Test
    fun `EditAddress updates ipAddress in state`() = runTest {
        val underTest = underTest()
        runCurrent()

        underTest.processIntent(TvManualServerSettingsIntent.EditAddress("10.0.0.7"))
        runCurrent()

        val ready = underTest.state.value as TvManualServerSettingsState.Ready
        assertThat(ready.ipAddress).isEqualTo("10.0.0.7")
    }

    @Test
    fun `Connect saves typed connection with default port when blank`() = runTest {
        val underTest = underTest()
        runCurrent()

        underTest.processIntent(TvManualServerSettingsIntent.EditAddress("10.0.0.7"))
        underTest.processIntent(TvManualServerSettingsIntent.Connect)
        runCurrent()

        coVerify {
            preferencesRepository.setServerConnection(
                ServerConnectionState.Connected(ServerConnection(ClientType.Emby, "10.0.0.7", "8096"))
            )
        }
        underTest.effect.test {
            assertThat(awaitItem()).isInstanceOf(TvManualServerSettingsEffect.NavigateBack::class)
        }
    }

    @Test
    fun `Connect submits blank port for repository-side defaulting`() = runTest {
        val underTest = underTest()
        runCurrent()

        underTest.processIntent(TvManualServerSettingsIntent.SelectClientType(ClientType.Plex))
        underTest.processIntent(TvManualServerSettingsIntent.EditAddress("10.0.0.8"))
        underTest.processIntent(TvManualServerSettingsIntent.Connect)
        runCurrent()

        coVerify {
            preferencesRepository.setServerConnection(
                ServerConnectionState.Connected(ServerConnection(ClientType.Plex, "10.0.0.8", ""))
            )
        }
    }
}
