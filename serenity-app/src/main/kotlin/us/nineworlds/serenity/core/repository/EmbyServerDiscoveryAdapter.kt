package us.nineworlds.serenity.core.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import us.nineworlds.serenity.common.Server
import us.nineworlds.serenity.common.domain.model.EmbyServer
import us.nineworlds.serenity.common.domain.service.ServerDiscovery
import us.nineworlds.serenity.common.repository.Result
import us.nineworlds.serenity.emby.server.EmbyServerDiscover

/**
 * Wiring-layer adapter bridging `:emby-lib`'s [EmbyServerDiscover] and the
 * application-scoped `@ForMediaServers` map to `:serenity-common`'s pure
 * [ServerDiscovery] seam.
 */
class EmbyServerDiscoveryAdapter @JvmOverloads constructor(private val mediaServers: Map<String, Server>, private val discover: suspend () -> Unit = { EmbyServerDiscover().findServers() }) :
    ServerDiscovery {

    override suspend fun findServers(): Result<List<EmbyServer>> = withContext(Dispatchers.IO) {
        try {
            discover()
            val mapped = mediaServers.values.mapNotNull { server ->
                val ip = server.ipAddress ?: return@mapNotNull null
                EmbyServer(
                    name = server.serverName.orEmpty(),
                    ipAddress = ip,
                    port = server.port.orEmpty()
                )
            }
            Result.Success(mapped)
        } catch (ex: Exception) {
            Result.Error(ex)
        }
    }
}
