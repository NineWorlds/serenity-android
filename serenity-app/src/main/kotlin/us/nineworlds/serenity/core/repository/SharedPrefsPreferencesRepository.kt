package us.nineworlds.serenity.core.repository

import android.content.SharedPreferences
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import toothpick.InjectConstructor
import us.nineworlds.serenity.common.domain.model.ClientType
import us.nineworlds.serenity.common.domain.model.ServerConnection
import us.nineworlds.serenity.common.domain.repository.PreferencesRepository

/**
 * SharedPreferences-backed [PreferencesRepository] using the legacy keys
 * (`"server"`, `"serverport"`, `"serverclient"`) so saved server connections
 * persist across app launches and stay compatible with existing preferences.
 */
@Singleton
@InjectConstructor
class SharedPrefsPreferencesRepository(private val sharedPreferences: SharedPreferences) : PreferencesRepository {

    private val _serverConnection = MutableStateFlow(readConnection())
    override val serverConnection: Flow<ServerConnection> = _serverConnection.asStateFlow()

    override suspend fun saveServerConnection(connection: ServerConnection) {
        val resolvedPort = connection.port.ifBlank { defaultPort(connection.clientType) }
        val resolved = connection.copy(port = resolvedPort)
        sharedPreferences.edit()
            .putString(KEY_SERVER_CLIENT, resolved.clientType.name)
            .putString(KEY_SERVER_IP, resolved.ipAddress)
            .putString(KEY_SERVER_PORT, resolved.port)
            .apply()
        _serverConnection.value = resolved
    }

    private fun readConnection(): ServerConnection {
        val clientName = sharedPreferences.getString(KEY_SERVER_CLIENT, ClientType.Emby.name)
        val clientType = ClientType.entries.firstOrNull {
            it.name.equals(clientName, ignoreCase = true)
        } ?: ClientType.Emby
        val ip = sharedPreferences.getString(KEY_SERVER_IP, "").orEmpty()
        val port = sharedPreferences.getString(KEY_SERVER_PORT, "").orEmpty()
            .ifBlank { defaultPort(clientType) }
        return ServerConnection(
            clientType = clientType,
            ipAddress = ip,
            port = port
        )
    }

    private companion object {
        const val KEY_SERVER_CLIENT = "serverclient"
        const val KEY_SERVER_IP = "server"
        const val KEY_SERVER_PORT = "serverport"

        fun defaultPort(clientType: ClientType): String = when (clientType) {
            ClientType.Emby -> "8096"
            ClientType.Plex -> "32400"
        }
    }
}
