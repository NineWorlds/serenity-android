package us.nineworlds.serenity.common.domain.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import us.nineworlds.serenity.common.domain.model.ServerConnectionState

/**
 * In-memory contract implementation (G1 scoping decision: the
 * DataStore-backed implementation lives in the wiring layer, so this
 * contract ring stays pure — zero `androidx.*` dependencies).
 */
class PreferencesRepositoryImpl : PreferencesRepository {

    private val _serverConnectionState =
        MutableStateFlow<ServerConnectionState>(ServerConnectionState.None)
    override val serverConnectionState: StateFlow<ServerConnectionState> =
        _serverConnectionState.asStateFlow()

    override suspend fun setServerConnection(state: ServerConnectionState) {
        val resolved = when (state) {
            is ServerConnectionState.Connected -> {
                val resolvedPort = state.connection.port.ifBlank { state.connection.clientType.defaultPort }
                ServerConnectionState.Connected(state.connection.copy(port = resolvedPort))
            }

            ServerConnectionState.None -> state
        }
        _serverConnectionState.update { resolved }
    }
}
