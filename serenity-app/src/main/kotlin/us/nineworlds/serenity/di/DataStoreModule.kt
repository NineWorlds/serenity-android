package us.nineworlds.serenity.di

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import toothpick.config.Module
import us.nineworlds.serenity.core.repository.dataStore

/**
 * Wires the app-scoped [DataStore<Preferences>] instance for the
 * `server_connection` preference file, including the official
 * [SharedPreferencesMigration] from the app's legacy default SharedPreferences
 * and a recovery migration from `serenity_preferences` DataStore for devices
 * where an earlier unscoped migration moved the server keys there.
 *
 * MUST be a scope singleton: DataStore forbids multiple live instances over the
 * same file ([IllegalStateException]).
 */
@Singleton
class DataStoreModule(context: Context) : Module() {

    init {
        bind(DataStore::class.java)
            .toProviderInstance(DataStoreProvider(context.applicationContext))
            .providesSingleton()
    }

    /**
     * Lazily creates the DataStore on first resolution; the
     * [SharedPreferencesMigration] runs on first read (produceMigrations path),
     * copying the legacy triad (`serverclient`, `server`, `serverport`) and
     * removing the keys from SharedPreferences afterwards.
     */
    class DataStoreProvider(private val context: Context) : javax.inject.Provider<DataStore<Preferences>> {
        override fun get(): DataStore<Preferences> = PreferenceDataStoreFactory.create(
            produceFile = { context.preferencesDataStoreFile("server_connection") },
            migrations = listOf(
                SharedPreferencesMigration(
                    context = context,
                    sharedPreferencesName = "${context.packageName}_preferences",
                    keysToMigrate = SERVER_KEYS
                ),
                SerenityPreferencesServerRecoveryMigration(context)
            )
        )
    }

    private class SerenityPreferencesServerRecoveryMigration(
        private val context: Context
    ) : DataMigration<Preferences> {
        override suspend fun shouldMigrate(currentData: Preferences): Boolean {
            val hasCurrentServer = !currentData[KEY_SERVER].isNullOrBlank()
            val hasCurrentClient = !currentData[KEY_SERVER_CLIENT].isNullOrBlank() ||
                !currentData[KEY_LEGACY_SERVER_CLIENT].isNullOrBlank()
            val legacyDs = if (hasCurrentServer && hasCurrentClient) {
                null
            } else {
                runCatching { context.dataStore.data.first() }.getOrNull()
            }
            return legacyDs != null && (
                !legacyDs[KEY_SERVER].isNullOrBlank() ||
                    !legacyDs[KEY_LEGACY_SERVER_CLIENT].isNullOrBlank() ||
                    !legacyDs[KEY_SERVER_CLIENT].isNullOrBlank()
                )
        }

        override suspend fun migrate(currentData: Preferences): Preferences {
            val legacyDs = runCatching { context.dataStore.data.first() }.getOrNull() ?: return currentData
            val mutable = currentData.toMutablePreferences()
            legacyDs[KEY_SERVER]?.takeIf { it.isNotBlank() }?.let { mutable[KEY_SERVER] = it }
            (legacyDs[KEY_SERVER_CLIENT] ?: legacyDs[KEY_LEGACY_SERVER_CLIENT])
                ?.takeIf { it.isNotBlank() }
                ?.let { mutable[KEY_SERVER_CLIENT] = it }
            legacyDs[KEY_SERVER_PORT]?.takeIf { it.isNotBlank() }?.let { mutable[KEY_SERVER_PORT] = it }
            return mutable.toPreferences()
        }

        override suspend fun cleanUp() = Unit
    }

    private companion object {
        val KEY_SERVER_CLIENT = stringPreferencesKey("serverclient")
        val KEY_LEGACY_SERVER_CLIENT = stringPreferencesKey("server_client")
        val KEY_SERVER = stringPreferencesKey("server")
        val KEY_SERVER_PORT = stringPreferencesKey("serverport")
        val SERVER_KEYS = setOf("server_client", "serverclient", "server", "serverport")
    }
}
