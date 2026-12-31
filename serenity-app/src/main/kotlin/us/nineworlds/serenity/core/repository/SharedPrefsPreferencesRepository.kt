package us.nineworlds.serenity.core.repository

import android.content.SharedPreferences
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import toothpick.InjectConstructor
import us.nineworlds.serenity.common.domain.model.ClientType
import us.nineworlds.serenity.common.domain.model.ServerConnection
import us.nineworlds.serenity.common.domain.model.ServerConnectionState
import us.nineworlds.serenity.common.domain.repository.PreferencesRepository

/**
 * SharedPreferences-backed [PreferencesRepository] using the legacy keys
 * (`"server"`, `"serverport"`, `"serverclient"`) so saved server connections
 * persist across app launches and stay compatible with existing preferences.
 */
@Singleton
@InjectConstructor
class SharedPrefsPreferencesRepository(private val sharedPreferences: SharedPreferences) :
    PreferencesRepository {

    private val _serverConnectionState = MutableStateFlow(readConnectionState())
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
        persist(resolved)
        _serverConnectionState.update { resolved }
    }

    private fun persist(state: ServerConnectionState) {
        when (state) {
            is ServerConnectionState.Connected -> {
                sharedPreferences.edit()
                    .putString(KEY_SERVER_CLIENT, state.connection.clientType.name)
                    .putString(KEY_SERVER_IP, state.connection.ipAddress)
                    .putString(KEY_SERVER_PORT, state.connection.port)
                    .apply()
            }
            ServerConnectionState.None -> {
                sharedPreferences.edit()
                    .remove(KEY_SERVER_CLIENT)
                    .remove(KEY_SERVER_IP)
                    .remove(KEY_SERVER_PORT)
                    .apply()
            }
        }
    }

    private fun readConnectionState(): ServerConnectionState {
        val clientName = sharedPreferences.getString(KEY_SERVER_CLIENT, null) ?: return ServerConnectionState.None
        val clientType = ClientType.entries.firstOrNull {
            it.name.equals(clientName, ignoreCase = true)
        } ?: return ServerConnectionState.None
        val ip = sharedPreferences.getString(KEY_SERVER_IP, null).orEmpty()
        if (ip.isBlank()) return ServerConnectionState.None
        val port = sharedPreferences.getString(KEY_SERVER_PORT, null).orEmpty()
            .ifBlank { clientType.defaultPort }
        return ServerConnectionState.Connected(
            ServerConnection(
                clientType = clientType,
                ipAddress = ip,
                port = port
            )
        )
    }

    private companion object {
        const val KEY_SERVER_CLIENT = "serverclient"
        const val KEY_SERVER_IP = "server"
        const val KEY_SERVER_PORT = "serverport"
    }
}
