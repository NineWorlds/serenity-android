package us.nineworlds.serenity.data

import android.content.Context
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import us.nineworlds.serenity.common.domain.model.ClientType
import us.nineworlds.serenity.common.domain.model.ServerConnection
import us.nineworlds.serenity.common.domain.model.ServerConnectionState

/**
 * Framework-as-subject: exercises the real Preference DataStore file
 * (`server_connection.preferences_pb`) under Robolectric, including the
 * official `SharedPreferencesMigration` path from the app's default
 * SharedPreferences file. No DataStore mocks.
 */
@RunWith(RobolectricTestRunner::class)
class DataStorePreferencesRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        // Robolectric gives each test a fresh filesDir; delete defensively anyway.
        context.preferencesDataStoreFile("server_connection").delete()
    }

    /** B1: fresh install (no legacy prefs) — first read emits [ServerConnectionState.None]. */
    @Test
    fun `fresh install first read of serverConnectionState emits None`() = runTest(UnconfinedTestDispatcher()) {
        val repository = DataStorePreferencesRepository(newDataStore(backgroundScope))

        repository.serverConnectionState.test {
            assertThat(awaitItem()).isEqualTo(ServerConnectionState.None)
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * B2: legacy SharedPreferences triad (`serverclient`, `server`, `serverport`)
     * migrates into DataStore on first read and emits the persisted [Connected] state.
     */
    @Test
    fun `legacy preferences migrate into serverConnectionState Connected`() = runTest(UnconfinedTestDispatcher()) {
        PreferenceManager.getDefaultSharedPreferences(context)
            .edit()
            .putString("serverclient", "Plex")
            .putString("server", "192.168.1.10")
            .putString("serverport", "32400")
            .commit()

        val repository = DataStorePreferencesRepository(newDataStore(backgroundScope))

        repository.serverConnectionState.test {
            assertThat(awaitItem()).isEqualTo(
                ServerConnectionState.Connected(
                    ServerConnection(
                        clientType = ClientType.Plex,
                        ipAddress = "192.168.1.10",
                        port = "32400"
                    )
                )
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * B3: setServerConnection(Connected) persists to DataStore — a brand-new
     * repository instance over the same file reads the value back. A blank port
     * resolves by client type on the persistence path (B5).
     */
    @Test
    fun `setServerConnection Connected persists across repository instances`() = runTest(UnconfinedTestDispatcher()) {
        val writerScope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        DataStorePreferencesRepository(newDataStore(writerScope)).setServerConnection(
            ServerConnectionState.Connected(
                ServerConnection(
                    clientType = ClientType.Emby,
                    ipAddress = "10.0.0.5",
                    port = ""
                )
            )
        )
        // DataStore allows only one active connection per file: release the
        // writer's connection before opening the reader's.
        writerScope.cancel()

        val reader = DataStorePreferencesRepository(newDataStore(backgroundScope))

        reader.serverConnectionState.test {
            assertThat(awaitItem()).isEqualTo(
                ServerConnectionState.Connected(
                    ServerConnection(
                        clientType = ClientType.Emby,
                        ipAddress = "10.0.0.5",
                        port = ClientType.Emby.defaultPort
                    )
                )
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * B4: setServerConnection(None) clears the persisted keys — a new repository
     * instance over the same file reads None back.
     */
    @Test
    fun `setServerConnection None clears persisted state`() = runTest(UnconfinedTestDispatcher()) {
        val writerScope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val writer = DataStorePreferencesRepository(newDataStore(writerScope))
        writer.setServerConnection(
            ServerConnectionState.Connected(
                ServerConnection(
                    clientType = ClientType.Plex,
                    ipAddress = "192.168.1.10",
                    port = "32400"
                )
            )
        )
        writer.setServerConnection(ServerConnectionState.None)
        // DataStore allows only one active connection per file: release the
        // writer's connection before opening the reader's.
        writerScope.cancel()

        val reader = DataStorePreferencesRepository(newDataStore(backgroundScope))

        reader.serverConnectionState.test {
            assertThat(awaitItem()).isEqualTo(ServerConnectionState.None)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `migrates legacy server_client underscore key with server and serverport`() = runTest(UnconfinedTestDispatcher()) {
        val prefs = context.getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("server_client", "Emby")
            .putString("server", "192.168.68.97")
            .putString("serverport", "8096")
            .commit()

        val repository = DataStorePreferencesRepository(newDataStore(backgroundScope))

        repository.serverConnectionState.test {
            assertThat(awaitItem()).isEqualTo(
                ServerConnectionState.Connected(
                    ServerConnection(
                        clientType = ClientType.Emby,
                        ipAddress = "192.168.68.97",
                        port = "8096"
                    )
                )
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun newDataStore(scope: CoroutineScope) = PreferenceDataStoreFactory.create(
        scope = scope,
        produceFile = { context.preferencesDataStoreFile("server_connection") },
        migrations = listOf(
            SharedPreferencesMigration(context, "${context.packageName}_preferences")
        )
    )
}
