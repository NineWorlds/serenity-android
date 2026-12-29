package us.nineworlds.serenity.common.domain.repository

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.nineworlds.serenity.common.domain.model.ClientType
import us.nineworlds.serenity.common.domain.model.ServerConnection

class PreferencesRepositoryContractTest {

    private val repository = PreferencesRepositoryImpl()

    @Test
    fun `serverConnection returns default port for known client type`() = runTest {
        val connection = repository.serverConnection.first()

        assertThat(connection.clientType).isEqualTo(ClientType.Emby)
        assertThat(connection.port).isEqualTo("8096")
    }

    @Test
    fun `saveServerConnection then serverConnection round-trips`() = runTest {
        val saved = ServerConnection(
            clientType = ClientType.Plex,
            ipAddress = "192.168.1.50",
            port = "32400",
        )

        repository.saveServerConnection(saved)
        val loaded = repository.serverConnection.first()

        assertThat(loaded).isEqualTo(saved)
    }

    @Test
    fun `port defaults differ per client type`() = runTest {
        repository.saveServerConnection(
            ServerConnection(clientType = ClientType.Emby, ipAddress = "host", port = "")
        )
        assertThat(repository.serverConnection.first().port).isEqualTo("8096")

        repository.saveServerConnection(
            ServerConnection(clientType = ClientType.Plex, ipAddress = "host", port = "")
        )
        assertThat(repository.serverConnection.first().port).isEqualTo("32400")
    }
}
