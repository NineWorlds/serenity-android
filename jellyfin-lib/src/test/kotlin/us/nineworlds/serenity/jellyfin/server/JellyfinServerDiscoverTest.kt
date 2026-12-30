package us.nineworlds.serenity.jellyfin.server

import assertk.assertThat
import assertk.assertions.isEqualTo
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.SocketException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLog
import timber.log.Timber

@RunWith(RobolectricTestRunner::class)
class JellyfinServerDiscoverTest {
    private lateinit var serverDiscovery: JellyfinServerDiscover
    private lateinit var fakeServer: FakeJellyfinServer

    @Before
    fun setUp() {
        Timber.plant(Timber.DebugTree())
        ShadowLog.stream = System.out
        serverDiscovery = JellyfinServerDiscover()
        fakeServer = FakeJellyfinServer()
    }

    @After
    fun tearDown() {
        if (::fakeServer.isInitialized) {
            fakeServer.stop()
        }
    }

    @Test
    fun `discover any known servers`() = runTest {
        fakeServer.start()
        fakeServer.awaitReady()
        var discoveredServer: us.nineworlds.serenity.common.Server? = null
        val subscriber = object {
            @org.greenrobot.eventbus.Subscribe
            fun onServerDiscovered(server: us.nineworlds.serenity.common.Server) {
                if (server.serverName?.startsWith("Jellyfin") == true) {
                    discoveredServer = server
                }
            }
        }
        org.greenrobot.eventbus.EventBus.getDefault().register(subscriber)
        try {
            serverDiscovery.findServers()
            assertThat(discoveredServer?.serverName).isEqualTo("Jellyfin - Jellyfin Server")
        } finally {
            org.greenrobot.eventbus.EventBus.getDefault().unregister(subscriber)
            fakeServer.stop()
        }
    }
}

class FakeJellyfinServer {
    private var socket: DatagramSocket? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val isReady = CompletableDeferred<Unit>()

    suspend fun awaitReady() {
        isReady.await()
    }

    fun start() {
        scope.launch {
            try {
                socket = DatagramSocket(7359)
                isReady.complete(Unit)

                val receiveData = ByteArray(1024)
                while (isActive) {
                    val receivePacket = DatagramPacket(receiveData, receiveData.size)
                    try {
                        socket?.receive(receivePacket)
                        val responseJson = """
                            {
                               "Address": "http://127.0.0.1:8096",
                               "Id": "someid",
                               "Name": "Jellyfin Server"
                            }
                        """.trimIndent()
                        val sendData = responseJson.toByteArray()
                        val sendPacket = DatagramPacket(
                            sendData,
                            sendData.size,
                            receivePacket.address,
                            receivePacket.port,
                        )
                        socket?.send(sendPacket)
                    } catch (e: SocketException) {
                        break
                    }
                }
            } catch (e: Exception) {
                isReady.completeExceptionally(e)
            }
        }
    }

    fun stop() {
        socket?.close()
        scope.cancel()
    }
}
