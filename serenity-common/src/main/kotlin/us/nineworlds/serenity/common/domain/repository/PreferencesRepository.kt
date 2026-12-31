package us.nineworlds.serenity.common.domain.repository

import kotlinx.coroutines.flow.StateFlow
import us.nineworlds.serenity.common.domain.model.ServerConnectionState

/**
 * Contract for typed server-connection preferences.
 *
 * Connection state is exposed as a [StateFlow] of the sealed
 * [ServerConnectionState] — [ServerConnectionState.None] is the only unset
 * representation; no default-valued connection is ever exposed.
 *
 * Port defaults ("8096" Emby, "32400" Plex) are domain rules living
 * inside the implementation, not the caller's responsibility.
 */
interface PreferencesRepository {
    val serverConnectionState: StateFlow<ServerConnectionState>

    suspend fun setServerConnection(state: ServerConnectionState)
}
