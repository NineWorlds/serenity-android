package us.nineworlds.serenity.activity.tvsettings

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import us.nineworlds.serenity.common.domain.model.ClientType
import us.nineworlds.serenity.common.domain.model.ServerConnection
import us.nineworlds.serenity.common.domain.model.ServerConnectionState
import us.nineworlds.serenity.common.domain.repository.PreferencesRepository
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.mvi.StateDelegate
import us.nineworlds.serenity.common.mvi.StateDelegateImpl

/**
 * SPEC-002 Phase 6 (Task 6.4) — MVI kernel for manual server entry,
 * strangling legacy `ManualServerSettingsFragment` + `ManualServerActivity`.
 *
 * Port defaults per client type (Emby 8096 / Plex 32400), mirroring the
 * legacy fragment's `onPreferenceChange` handlers. Persistence is
 * repository-only.
 *
 * SPEC-01 — implements the kernel presenter contract directly (one class per
 * feature owns state, intents, effects); [StateDelegateImpl] delegation
 * supplies the [MviPresenter] surface.
 */
class TvManualServerSettingsViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val scope: CoroutineScope,
    private val delegate: StateDelegate<TvManualServerSettingsState, TvManualServerSettingsEffect> =
        StateDelegateImpl(TvManualServerSettingsState.Loading)
) : MviPresenter<TvManualServerSettingsIntent, TvManualServerSettingsState, TvManualServerSettingsEffect>,
    StateDelegate<TvManualServerSettingsState, TvManualServerSettingsEffect> by delegate {

    init {
        scope.launch {
            val saved = (preferencesRepository.serverConnectionState.first() as? ServerConnectionState.Connected)?.connection
            updateState {
                TvManualServerSettingsState.Ready(
                    clientType = saved?.clientType ?: DEFAULT_CLIENT_TYPE,
                    ipAddress = saved?.ipAddress ?: "",
                    port = saved?.port ?: ""
                )
            }
        }
    }

    override fun processIntent(intent: TvManualServerSettingsIntent) {
        when (intent) {
            is TvManualServerSettingsIntent.EditAddress -> apply { it.copy(ipAddress = intent.ipAddress) }

            is TvManualServerSettingsIntent.EditPort -> apply { it.copy(port = intent.port) }

            is TvManualServerSettingsIntent.SelectClientType -> apply { ready ->
                ready.copy(
                    clientType = intent.clientType,
                    // Reset an untouched (default-of-previous-type) port to blank; the
                    // repository resolves the new type's default on connect.
                    port = if (ready.port == ready.clientType.defaultPort || ready.port.isBlank()) {
                        ""
                    } else {
                        ready.port
                    }
                )
            }

            is TvManualServerSettingsIntent.Connect -> scope.launch { connect() }
        }
    }

    private suspend fun connect() {
        val ready = currentState as? TvManualServerSettingsState.Ready ?: return
        // Port defaulting is a repository-internal domain rule — submit blank as-is.
        val port = ready.port
        val connection = ServerConnection(
            clientType = ready.clientType,
            ipAddress = ready.ipAddress,
            port = port
        )
        preferencesRepository.setServerConnection(ServerConnectionState.Connected(connection))
        emitEffect(TvManualServerSettingsEffect.NavigateBack)
    }

    private fun apply(transform: (TvManualServerSettingsState.Ready) -> TvManualServerSettingsState.Ready) {
        val ready = currentState as? TvManualServerSettingsState.Ready ?: return
        updateState { transform(ready) }
    }

    companion object {
        private val DEFAULT_CLIENT_TYPE = ClientType.Emby
    }
}
