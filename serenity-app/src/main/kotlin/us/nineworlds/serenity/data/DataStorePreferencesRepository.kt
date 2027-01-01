package us.nineworlds.serenity.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import us.nineworlds.serenity.common.domain.model.ClientType
import us.nineworlds.serenity.common.domain.model.ServerConnection
import us.nineworlds.serenity.common.domain.model.ServerConnectionState
import us.nineworlds.serenity.common.domain.repository.PreferencesRepository

/**
 * DataStore-backed [PreferencesRepository] in the wiring-layer `data/` ring.
 *
 * Persists the sealed [ServerConnectionState] into a dedicated
 * `server_connection.preferences_pb` Preference DataStore file, migrated from
 * the legacy SharedPreferences triad (`serverclient`, `server`, `serverport`)
 * via the official `SharedPreferencesMigration` wired through `produceMigrations`
 * (lazy on first read).
 *
 * Must be bound as an app-scoped singleton: DataStore forbids multiple instances
 * over the same file.
 */
@Singleton
class DataStorePreferencesRepository @Inject constructor(private val dataStore: DataStore<Preferences>) : PreferencesRepository {

    private val _serverConnectionState: MutableStateFlow<ServerConnectionState> =
        MutableStateFlow(ServerConnectionState.None)

    override val serverConnectionState: StateFlow<ServerConnectionState> =
        _serverConnectionState.asStateFlow()

    init {
        // Block only until the single DataStore read completes; a preference file
        // read is fast and this keeps the constructor returning a fully-seeded
        // StateFlow (no intermediate None emission to consumers).
        runBlocking { seedFromDisk() }
    }

    /**
     * Seeds the state flow from DataStore. Public visibility kept for the test
     * and for callers that want an explicit "reload from disk" entry point.
     */
    suspend fun seedFromDisk() {
        _serverConnectionState.value = readConnectionState()
    }

    override suspend fun setServerConnection(state: ServerConnectionState) {
        when (state) {
            is ServerConnectionState.Connected -> {
                dataStore.edit { prefs ->
                    prefs[KEY_CLIENT_PREF] = state.connection.clientType.name
                    prefs[KEY_IP_PREF] = state.connection.ipAddress
                    prefs[KEY_PORT_PREF] = state.connection.port
                }
            }

            ServerConnectionState.None -> {
                dataStore.edit { prefs ->
                    prefs.remove(KEY_CLIENT_PREF)
                    prefs.remove(KEY_LEGACY_CLIENT_PREF)
                    prefs.remove(KEY_IP_PREF)
                    prefs.remove(KEY_PORT_PREF)
                }
            }
        }
        _serverConnectionState.value = state
    }

    private suspend fun readConnectionState(): ServerConnectionState {
        val prefs = dataStore.data.first()

        val ip = prefs[KEY_IP_PREF].orEmpty()
        if (ip.isBlank()) return ServerConnectionState.None
        val clientName = prefs[KEY_CLIENT_PREF] ?: prefs[KEY_LEGACY_CLIENT_PREF]
        val clientType = ClientType.entries.firstOrNull {
            it.name.equals(clientName, ignoreCase = true)
        } ?: return ServerConnectionState.None
        val port = prefs[KEY_PORT_PREF].orEmpty().ifBlank { clientType.defaultPort }

        return ServerConnectionState.Connected(
            ServerConnection(
                clientType = clientType,
                ipAddress = ip,
                port = port
            )
        )
    }

    private companion object {
        val KEY_CLIENT_PREF = stringPreferencesKey("serverclient")
        val KEY_LEGACY_CLIENT_PREF = stringPreferencesKey("server_client")
        val KEY_IP_PREF = stringPreferencesKey("server")
        val KEY_PORT_PREF = stringPreferencesKey("serverport")
    }
}
