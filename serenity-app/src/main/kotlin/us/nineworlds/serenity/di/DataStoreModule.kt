package us.nineworlds.serenity.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.preferencesDataStoreFile
import javax.inject.Singleton
import toothpick.config.Module

/**
 * Wires the app-scoped [DataStore<Preferences>] instance for the
 * `server_connection` preference file, including the official
 * [SharedPreferencesMigration] from the app's legacy default SharedPreferences.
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
        override fun get(): DataStore<Preferences> =
            PreferenceDataStoreFactory.create(
                produceFile = { context.preferencesDataStoreFile("server_connection") },
                migrations = listOf(
                    SharedPreferencesMigration(context, "${context.packageName}_preferences")
                )
            )
    }
}
