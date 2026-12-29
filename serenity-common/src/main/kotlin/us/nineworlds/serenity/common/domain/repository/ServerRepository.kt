package us.nineworlds.serenity.common.domain.repository

import kotlinx.coroutines.flow.StateFlow
import us.nineworlds.serenity.common.domain.model.EmbyServer
import us.nineworlds.serenity.common.repository.Result

/**
 * Seam hiding discovery (via [ServerDiscovery]) and EventBus bridging.
 *
 * Three members only, per PRD §D3 candidate A′.
 */
interface ServerRepository {
    val servers: StateFlow<List<EmbyServer>>
    val isDiscovering: StateFlow<Boolean>

    suspend fun refresh(): Result<Unit>
}
