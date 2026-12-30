package us.nineworlds.serenity.emby.server

import app.cash.turbine.turbineScope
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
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
class EmbyServerDiscoverTest {
    private lateinit var serverDiscovery: EmbyServerDiscover
    private lateinit var fakeServer: FakeEmbyServer

    @Before
    fun setUp() {
        Timber.plant(Timber.DebugTree())
        ShadowLog.stream = System.out
        serverDiscovery = EmbyServerDiscover()
        fakeServer = FakeEmbyServer()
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
                discoveredServer = server
            }
        }
        org.greenrobot.eventbus.EventBus.getDefault().register(subscriber)
        try {
            serverDiscovery.findServers()
            assertThat(discoveredServer?.serverName).isEqualTo("Emby - Emby Server")
        } finally {
            org.greenrobot.eventbus.EventBus.getDefault().unregister(subscriber)
            fakeServer.stop()
        }
    }
}

class FakeEmbyServer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var socket: DatagramSocket? = null
    private val ready = CompletableDeferred<Unit>()

    fun start() {
        scope.launch {
            try {
                socket = DatagramSocket(null).apply {
                    reuseAddress = true
                    bind(java.net.InetSocketAddress(7359))
                }
                ready.complete(Unit)
                while (isActive) {
                    val buf = ByteArray(256)
                    val packet = DatagramPacket(buf, buf.size)
                    val s = socket ?: break
                    s.receive(packet)

                    val response =
                        """
                        {
                           "Address": "http://127.0.0.1:8096",
                           "Id": "someid",
                           "Name": "Emby Server"
                        }
                        """.trimIndent()

                    val responsePacket =
                        DatagramPacket(
                            response.toByteArray(),
                            response.length,
                            packet.address,
                            packet.port
                        )
                    s.send(responsePacket)
                }
            } catch (e: SocketException) {
                Timber.d("FakeEmbyServer socket closed, server stopping.")
            } catch (e: Exception) {
                if (isActive) {
                    Timber.e(e, "FakeEmbyServer error")
                }
            } finally {
                try {
                    socket?.close()
                } catch (e: Exception) {
                    // ignore
                }
                socket = null
            }
        }
    }

    suspend fun awaitReady() {
        ready.await()
    }

    fun stop() {
        try {
            socket?.close()
        } catch (e: Exception) {
            // ignore
        } finally {
            socket = null
            scope.cancel()
        }
    }
}
