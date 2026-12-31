package us.nineworlds.serenity.common.domain.repository

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.nineworlds.serenity.common.domain.model.ClientType
import us.nineworlds.serenity.common.domain.model.ServerConnection
import us.nineworlds.serenity.common.domain.model.ServerConnectionState

/**
 * B1 — Initial connection state is [ServerConnectionState.None]:
 * no default-valued `ServerConnection` is ever exposed.
 */
class PreferencesRepositoryImplTest {

    private val repository = PreferencesRepositoryImpl()

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun `initial connection state is None`() = runTest(UnconfinedTestDispatcher()) {
        repository.serverConnectionState.test {
            assertThat(awaitItem()).isEqualTo(ServerConnectionState.None)
            expectNoEvents()
        }
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun `setServerConnection transitions to Connected with exact values`() = runTest(UnconfinedTestDispatcher()) {
        val connected = ServerConnectionState.Connected(
            ServerConnection(
                clientType = ClientType.Plex,
                ipAddress = "192.168.1.50",
                port = "32400"
            )
        )

        repository.serverConnectionState.test {
            assertThat(awaitItem()).isEqualTo(ServerConnectionState.None)
            repository.setServerConnection(connected)
            assertThat(awaitItem()).isEqualTo(connected)
            expectNoEvents()
        }
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun `blank port resolves per client type inside the repository`() = runTest(UnconfinedTestDispatcher()) {
        repository.setServerConnection(
            ServerConnectionState.Connected(
                ServerConnection(clientType = ClientType.Emby, ipAddress = "host", port = "")
            )
        )
        assertThat(
            (repository.serverConnectionState.value as ServerConnectionState.Connected)
                .connection.port
        ).isEqualTo("8096")

        repository.setServerConnection(
            ServerConnectionState.Connected(
                ServerConnection(clientType = ClientType.Plex, ipAddress = "host", port = "")
            )
        )
        assertThat(
            (repository.serverConnectionState.value as ServerConnectionState.Connected)
                .connection.port
        ).isEqualTo("32400")
    }
}
