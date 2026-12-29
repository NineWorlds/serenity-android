package us.nineworlds.serenity.common.domain.repository

import kotlinx.coroutines.flow.Flow
import us.nineworlds.serenity.common.domain.model.ServerConnection

/**
 * Contract for typed server-connection preferences.
 *
 * Port defaults ("8096" Emby, "32400" Plex) are domain rules living
 * inside the implementation, not the caller's responsibility.
 */
interface PreferencesRepository {
    val serverConnection: Flow<ServerConnection>

    suspend fun saveServerConnection(connection: ServerConnection)
}
