package us.nineworlds.serenity.common.domain.service

import us.nineworlds.serenity.common.domain.model.EmbyServer
import us.nineworlds.serenity.common.repository.Result

/**
 * Domain-owned seam for server discovery.
 *
 * Implemented in the wiring layer by adapting `:emby-lib`'s
 * `EmbyServerDiscover` (G2 boundary: serenity-common never depends
 * on protocol libraries directly).
 */
interface ServerDiscovery {
    suspend fun findServers(): Result<List<EmbyServer>>
}
