package us.nineworlds.serenity.emby.server

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.greenrobot.eventbus.EventBus
import timber.log.Timber
import us.nineworlds.serenity.common.Server

class EmbyServerDiscover {

    private val eventBus = EventBus.getDefault()
    private val moshiBuilder = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    suspend fun findServers(): List<Server> = withContext(Dispatchers.IO) {
        try {
            val c = DatagramSocket()
            c.broadcast = true

            val sendData = "who is EmbyServer?".toByteArray()
            val port = DISCOVERY_PORT

            try {
                val sendPacket = DatagramPacket(
                    sendData,
                    sendData.size,
                    InetAddress.getByName("255.255.255.255"),
                    port
                )
                c.send(sendPacket)
                Timber.d(">>> Request packet sent to: 255.255.255.255 (DEFAULT)")
            } catch (e: Exception) {
                Timber.e(e, "Error sending DatagramPacket")
            }

            try {
                val sendPacket =
                    DatagramPacket(sendData, sendData.size, useMultiCastAddress(), port)
                c.send(sendPacket)
            } catch (e: Exception) {
                Timber.e(e, "error sending to multicast address")
            }

            val localIpv4Addresses = mutableListOf<Inet4Address>()

            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val networkInterface = interfaces.nextElement() as NetworkInterface

                if (networkInterface.isLoopback || !networkInterface.isUp) {
                    continue
                }

                for (interfaceAddress in networkInterface.interfaceAddresses) {
                    (interfaceAddress.address as? Inet4Address)?.let { localIpv4Addresses.add(it) }
                    val broadcast = interfaceAddress.broadcast ?: continue

                    try {
                        val sendPacket = DatagramPacket(sendData, sendData.size, broadcast, port)
                        c.send(sendPacket)
                    } catch (e: Exception) {
                        Timber.e(e, "Error sending DatagramPacket")
                    }

                    Timber.d(
                        ">>> Request packet sent to: " + broadcast.hostAddress +
                            "; Interface: " +
                            networkInterface.displayName
                    )
                }
            }

            Timber.d(">>> Done looping over all network interfaces. Now waiting for a reply!")

            val found = receive(c, BROADCAST_TIMEOUT_MS).toMutableList()
            if (found.isEmpty() && localIpv4Addresses.isNotEmpty()) {
                Timber.d(">>> No broadcast replies; falling back to unicast /24 subnet probes")
                sendUnicastSubnetProbes(c, sendData, port, localIpv4Addresses)
                found.addAll(receive(c, UNICAST_TIMEOUT_MS))
            }

            c.close()
            found.distinctBy { "${it.ipAddress}:${it.port}" }
        } catch (ex: Exception) {
            Timber.e(ex, "Error finding servers")
            emptyList()
        }
    }

    private fun sendUnicastSubnetProbes(
        socket: DatagramSocket,
        sendData: ByteArray,
        port: Int,
        localAddresses: List<Inet4Address>
    ) {
        val probedSubnets = mutableSetOf<String>()
        for (localAddr in localAddresses) {
            val bytes = localAddr.address
            val subnetPrefix = "${bytes[0].toInt() and 0xFF}.${bytes[1].toInt() and 0xFF}.${bytes[2].toInt() and 0xFF}"
            if (!probedSubnets.add(subnetPrefix)) continue
            val selfHost = bytes[3].toInt() and 0xFF
            for (host in 1..254) {
                if (host == selfHost) continue
                try {
                    val targetBytes = byteArrayOf(bytes[0], bytes[1], bytes[2], host.toByte())
                    val target = InetAddress.getByAddress(targetBytes)
                    socket.send(DatagramPacket(sendData, sendData.size, target, port))
                } catch (_: Exception) {
                    // Ignore unreachable host errors during subnet sweep.
                }
            }
        }
    }

    @Throws(IOException::class)
    private suspend fun receive(c: DatagramSocket, timeoutMs: Long): List<Server> {
        var timeout = timeoutMs
        val servers = ArrayList<Server>()
        val seenKeys = mutableSetOf<String>()

        while (timeout > 0) {
            val startTime = System.currentTimeMillis()

            val recvBuf = ByteArray(15000)
            val receivePacket = DatagramPacket(recvBuf, recvBuf.size)
            c.soTimeout = timeout.toInt().coerceAtLeast(1)

            try {
                c.receive(receivePacket)
            } catch (e: SocketTimeoutException) {
                Timber.d("Server discovery timed out waiting for response.")
                break
            }

            Timber.d(">>> Broadcast response from server: " + receivePacket.address.hostAddress)

            val message = String(receivePacket.data, 0, receivePacket.length).trim { it <= ' ' }

            Timber.d(javaClass.name + ">>> Broadcast response from server: " + message)

            val embyServerInfo = runCatching {
                moshiBuilder.adapter(EmbyServerInfo::class.java).fromJson(message)
            }.getOrNull() ?: continue

            val server = EmbyServer()
            val uri = URI.create(embyServerInfo.remoteAddres)
            Timber.d("Server Remote Address: ${embyServerInfo.remoteAddres}")
            Timber.d("Server host: ${uri.host}")

            server.ipAddress = uri.host ?: receivePacket.address.hostAddress
            server.port = if (uri.port > 0) uri.port.toString() else DEFAULT_EMBY_PORT
            Timber.d("Server Port: ${server.port}")

            server.serverName = "Emby - " + embyServerInfo.name

            val key = "${server.ipAddress}:${server.port}"
            if (seenKeys.add(key)) {
                servers.add(server)
                eventBus.post(server)
            }

            val elapsed = System.currentTimeMillis() - startTime
            timeout = minOf(timeout - elapsed, SETTLE_AFTER_HIT_MS)
        }

        Timber.d("Found %d servers", servers.size)
        return servers
    }

    @Throws(IOException::class)
    suspend fun useMultiCastAddress(): InetAddress = InetAddress.getByName(MULTICAST_ADDRESS)

    companion object {
        const val MULTICAST_ADDRESS = "239.255.255.250"
        private const val DISCOVERY_PORT = 7359
        private const val DEFAULT_EMBY_PORT = "8096"
        private const val BROADCAST_TIMEOUT_MS = 1500L
        private const val UNICAST_TIMEOUT_MS = 2500L
        private const val SETTLE_AFTER_HIT_MS = 500L
    }
}
