package us.nineworlds.serenity.ui.serverselection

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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.nineworlds.serenity.common.domain.model.ClientType
import us.nineworlds.serenity.common.domain.model.EmbyServer
import us.nineworlds.serenity.common.domain.model.ServerConnection
import us.nineworlds.serenity.common.domain.model.ServerConnectionState
import us.nineworlds.serenity.common.domain.repository.PreferencesRepository
import us.nineworlds.serenity.common.domain.repository.ServerRepository
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.repository.Result

/**
 * RED contract tests for the ServerSelection MVI state machine (SPEC-002
 * Phase 5). Pure JVM; both repositories are MockK fakes (no annotations,
 * per TESTING.md); the ViewModel scope is the TestScope's backgroundScope so
 * repository collection runs on the test scheduler deterministically.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ServerSelectionContractTest {

    private val serverRepository: ServerRepository = mockk()
    private val preferencesRepository: PreferencesRepository = mockk()

    private fun server(name: String) = EmbyServer(name = name, ipAddress = "192.168.1.$name", port = "8096")

    private fun TestScope.underTest(
        servers: List<EmbyServer>,
        savedConnection: ServerConnection = ServerConnection(ClientType.Emby, "192.168.1.1", "8096")
    ): MviPresenter<ServerSelectionIntent, ServerSelectionState, ServerSelectionEffect> {
        every { serverRepository.servers } returns MutableStateFlow(servers)
        every { serverRepository.isDiscovering } returns MutableStateFlow(false)
        coEvery { serverRepository.refresh() } returns Result.Success(Unit)
        every { preferencesRepository.serverConnectionState } returns MutableStateFlow(ServerConnectionState.Connected(savedConnection))
        coEvery { preferencesRepository.setServerConnection(any()) } just Runs
        return ServerSelectionViewModel(
            serverRepository = serverRepository,
            preferencesRepository = preferencesRepository,
            scope = backgroundScope
        )
    }

    @Test
    fun `initial state collects servers and selects saved server`() = runTest {
        val underTest = underTest(
            servers = listOf(server("living-room"), server("den")),
            savedConnection = ServerConnection(ClientType.Emby, "192.168.1.1", "8096")
        )
        runCurrent()

        val ready = underTest.state.value as ServerSelectionState.Ready
        assertThat(ready.servers).isEqualTo(listOf(server("living-room"), server("den")))
        assertThat(ready.selected).isEqualTo(server("living-room"))
    }

    @Test
    fun `Select changes selection`() = runTest {
        val underTest = underTest(servers = listOf(server("a"), server("b")))
        runCurrent()

        underTest.processIntent(ServerSelectionIntent.Select(index = 1))

        val ready = underTest.state.value as ServerSelectionState.Ready
        assertThat(ready.selected).isEqualTo(server("b"))
    }

    @Test
    fun `Connect emits NavigateToServer effect with typed connection`() = runTest {
        val underTest = underTest(
            servers = listOf(server("a"), server("b")),
            savedConnection = ServerConnection(ClientType.Emby, "192.168.1.9", "8096")
        )
        runCurrent()
        underTest.processIntent(ServerSelectionIntent.Select(index = 1))

        underTest.effect.test {
            underTest.processIntent(ServerSelectionIntent.Connect)
            runCurrent()
            val effect = awaitItem()
            assertThat(effect).isInstanceOf(ServerSelectionEffect.NavigateToServer::class)
            val navigation = effect as ServerSelectionEffect.NavigateToServer
            assertThat(navigation.connection.ipAddress).isEqualTo("192.168.1.b")
            assertThat(navigation.connection.port).isEqualTo("8096")
            assertThat(navigation.connection.clientType).isEqualTo(ClientType.Emby)
        }
    }

    @Test
    fun `Retry triggers repository refresh`() = runTest {
        val underTest = underTest(servers = emptyList())

        underTest.processIntent(ServerSelectionIntent.Retry)
        runCurrent()

        coVerify { serverRepository.refresh() }
    }

    @Test
    fun `isDiscovering updates reactively in state`() = runTest {
        val discovering = MutableStateFlow(true)
        every { serverRepository.servers } returns MutableStateFlow(emptyList())
        every { serverRepository.isDiscovering } returns discovering
        coEvery { serverRepository.refresh() } returns Result.Success(Unit)
        every { preferencesRepository.serverConnectionState } returns MutableStateFlow(ServerConnectionState.Connected(
            ServerConnection(ClientType.Emby, "", "8096")
        ))
        coEvery { preferencesRepository.setServerConnection(any()) } just Runs

        val underTest = ServerSelectionViewModel(
            serverRepository = serverRepository,
            preferencesRepository = preferencesRepository,
            scope = backgroundScope
        )
        runCurrent()

        assertThat((underTest.state.value as ServerSelectionState.Ready).isDiscovering).isEqualTo(true)

        discovering.value = false
        runCurrent()

        assertThat((underTest.state.value as ServerSelectionState.Ready).isDiscovering).isEqualTo(false)
    }
}
