package us.nineworlds.serenity.core.repository

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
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
class EmbyServerDiscoveryAdapter @JvmOverloads constructor(
    private val mediaServers: Map<String, Server>,
    private val context: Context? = null,
    private val discover: suspend () -> List<Server> = { EmbyServerDiscover().findServers() },
) : ServerDiscovery {

    override suspend fun findServers(): Result<List<EmbyServer>> = withContext(Dispatchers.IO) {
        val multicastLock = acquireMulticastLock()
        try {
            val discovered = discover()
            val combined = (discovered + mediaServers.values)
                .mapNotNull { server ->
                    val ip = server.ipAddress ?: return@mapNotNull null
                    EmbyServer(
                        name = server.serverName.orEmpty(),
                        ipAddress = ip,
                        port = server.port.orEmpty()
                    )
                }
                .distinctBy { "${it.ipAddress}:${it.port}" }
            Result.Success(combined)
        } catch (ex: Exception) {
            Result.Error(ex)
        } finally {
            runCatching {
                if (multicastLock?.isHeld == true) {
                    multicastLock.release()
                }
            }
        }
    }

    private fun acquireMulticastLock(): WifiManager.MulticastLock? = try {
        val wifiManager = context?.applicationContext?.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        wifiManager?.createMulticastLock(MULTICAST_LOCK_TAG)?.apply {
            setReferenceCounted(false)
            acquire()
        }
    } catch (ex: Exception) {
        Timber.w(ex, "Unable to acquire WifiManager.MulticastLock for server discovery")
        null
    }

    private companion object {
        const val MULTICAST_LOCK_TAG = "SerenityEmbyDiscovery"
    }
}
