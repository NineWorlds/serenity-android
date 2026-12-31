package us.nineworlds.serenity.activity.serverselection

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isNotInstanceOf
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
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
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun server(name: String) = EmbyServer(name = name, ipAddress = "192.168.1.$name", port = "8096")

    /** Direct construction path (real repository): stubs preferences and builds the presenter. */
    private fun TestScope.presenterOver(serverRepository: ServerRepository): MviPresenter<ServerSelectionIntent, ServerSelectionState, ServerSelectionEffect> {
        every { preferencesRepository.serverConnectionState } returns MutableStateFlow(ServerConnectionState.Connected(ServerConnection(ClientType.Emby, "192.168.1.1", "8096")))
        coEvery { preferencesRepository.setServerConnection(any()) } just Runs
        return ServerSelectionViewModel(
            serverRepository = serverRepository,
            preferencesRepository = preferencesRepository
        )
    }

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
            preferencesRepository = preferencesRepository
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
    fun `discovery error surfaces an error state not a silent empty ready`() = runTest {
        val underTest = underTest(servers = emptyList())
        runCurrent()
        coEvery { serverRepository.refresh() } returns Result.Error(Exception("discovery down"))

        underTest.processIntent(ServerSelectionIntent.Retry)
        runCurrent()

        assertThat(underTest.state.value).isInstanceOf(ServerSelectionState.Error::class)
    }

    @Test
    fun `Retry after error re-enters discovery and clears the error on success`() = runTest {
        val servers = MutableStateFlow(listOf(server("living-room")))
        val discovering = MutableStateFlow(false)
        every { serverRepository.servers } returns servers
        every { serverRepository.isDiscovering } returns discovering
        coEvery { serverRepository.refresh() } returnsMany listOf(
            Result.Error(Exception("discovery down")),
            Result.Success(Unit)
        )
        val underTest = presenterOver(serverRepository)
        runCurrent()

        underTest.processIntent(ServerSelectionIntent.Retry)
        runCurrent()
        assertThat(underTest.state.value).isInstanceOf(ServerSelectionState.Error::class)

        servers.value = listOf(server("living-room"), server("den"))
        discovering.value = true

        underTest.processIntent(ServerSelectionIntent.Retry)
        runCurrent()

        val ready = underTest.state.value as ServerSelectionState.Ready
        assertThat(ready.servers).isEqualTo(listOf(server("living-room"), server("den")))
        assertThat(ready.isDiscovering).isEqualTo(true)
        coVerify(exactly = 2) { serverRepository.refresh() }
    }

    @Test
    fun `CancellationException from refresh is rethrown not converted to an error state`() = runTest {
        val underTest = underTest(servers = listOf(server("living-room")))
        runCurrent()
        coEvery { serverRepository.refresh() } throws CancellationException("scope torn down")

        underTest.processIntent(ServerSelectionIntent.Retry)
        runCurrent()

        assertThat(underTest.state.value).isNotInstanceOf(ServerSelectionState.Error::class)
        coVerify { serverRepository.refresh() }
    }

    /**
     * Tracer (SPEC-003 Phase 3): a real ServerRepositoryImpl over a throwing
     * ServerDiscovery port — failure originates at the domain seam and must
     * surface as the presenter error state without any presentation type
     * crossing into :serenity-common.
     */
    @Test
    fun `discovery port failure traverses repository into presenter error state`() = runTest {
        val discovery: us.nineworlds.serenity.common.domain.service.ServerDiscovery = mockk()
        coEvery { discovery.findServers() } throws java.io.IOException("network down")
        val realRepository: ServerRepository =
            us.nineworlds.serenity.common.domain.repository.ServerRepositoryImpl(discovery)

        val underTest = presenterOver(realRepository)
        runCurrent()

        underTest.processIntent(ServerSelectionIntent.Retry)
        runCurrent()

        assertThat(underTest.state.value).isInstanceOf(ServerSelectionState.Error::class)
        assertThat(realRepository.servers.value).isEqualTo(emptyList())
        assertThat(realRepository.isDiscovering.value).isEqualTo(false)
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
        every { preferencesRepository.serverConnectionState } returns MutableStateFlow(
            ServerConnectionState.Connected(
                ServerConnection(ClientType.Emby, "", "8096")
            )
        )
        coEvery { preferencesRepository.setServerConnection(any()) } just Runs

        val underTest = ServerSelectionViewModel(
            serverRepository = serverRepository,
            preferencesRepository = preferencesRepository
        )
        runCurrent()

        assertThat((underTest.state.value as ServerSelectionState.Ready).isDiscovering).isEqualTo(true)

        discovering.value = false
        runCurrent()

        assertThat((underTest.state.value as ServerSelectionState.Ready).isDiscovering).isEqualTo(false)
    }
}
