package us.nineworlds.serenity.common.domain.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import us.nineworlds.serenity.common.domain.model.ClientType
import us.nineworlds.serenity.common.domain.model.ServerConnection

/**
 * In-memory contract implementation (G1 scoping decision: the
 * DataStore-backed implementation lives in the wiring layer, so this
 * contract ring stays pure — zero `androidx.*` dependencies).
 */
class PreferencesRepositoryImpl : PreferencesRepository {

    private val _serverConnection = MutableStateFlow(
        ServerConnection(
            clientType = ClientType.Emby,
            ipAddress = "",
            port = defaultPort(ClientType.Emby),
        )
    )
    override val serverConnection: Flow<ServerConnection> = _serverConnection.asStateFlow()

    override suspend fun saveServerConnection(connection: ServerConnection) {
        val resolved = if (connection.port.isBlank()) {
            connection.copy(port = defaultPort(connection.clientType))
        } else {
            connection
        }
        _serverConnection.update { resolved }
    }

    private companion object {
        fun defaultPort(clientType: ClientType): String = when (clientType) {
            ClientType.Emby -> "8096"
            ClientType.Plex -> "32400"
        }
    }
}
