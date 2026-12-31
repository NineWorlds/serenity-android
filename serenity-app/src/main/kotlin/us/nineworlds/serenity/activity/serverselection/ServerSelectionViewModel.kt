package us.nineworlds.serenity.activity.serverselection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import toothpick.InjectConstructor
import us.nineworlds.serenity.common.domain.model.ClientType
import us.nineworlds.serenity.common.domain.model.EmbyServer
import us.nineworlds.serenity.common.domain.model.ServerConnection
import us.nineworlds.serenity.common.domain.model.ServerConnectionState
import us.nineworlds.serenity.common.domain.repository.PreferencesRepository
import us.nineworlds.serenity.common.domain.repository.ServerRepository
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.mvi.StateDelegate
import us.nineworlds.serenity.common.mvi.StateDelegateImpl
import us.nineworlds.serenity.common.repository.Result

/**
 * SPEC-002 Phase 5 (Slice 4) — MVI kernel for server selection, strangling
 * legacy `ServerSelectionActivity.kt` (199 lines).
 *
 * Repository-driven: servers stream from [ServerRepository.servers] (which
 * hides discovery + EventBus bridging); the connection state from
 * [PreferencesRepository.serverConnectionState] (sealed, replacing the legacy
 * default-valued `ServerConnection` exposure). Saved connection wins the
 * initial selection tie-break; first server otherwise.
 *
 * SPEC-01 — implements the kernel presenter contract directly (one class per
 * feature owns state, intents, effects); [StateDelegateImpl] delegation
 * supplies the [MviPresenter] surface.
 */
@InjectConstructor
class ServerSelectionViewModel(
    private val serverRepository: ServerRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel(),
    MviPresenter<ServerSelectionIntent, ServerSelectionState, ServerSelectionEffect>,
    StateDelegate<ServerSelectionState, ServerSelectionEffect> by StateDelegateImpl(ServerSelectionState.Loading) {

    init {
        viewModelScope.launch {
            combine(
                serverRepository.servers,
                preferencesRepository.serverConnectionState,
                serverRepository.isDiscovering
            ) { servers, savedState, isDiscovering ->
                combineState(servers, savedState, isDiscovering)
            }.collect { ready ->
                updateState { ready }
            }
        }
    }

    /** Exposes the saved connection for the host's fast-path navigation. */
    fun savedConnection(): ServerConnection? =
        (preferencesRepository.serverConnectionState.value as? ServerConnectionState.Connected)?.connection

    override fun processIntent(intent: ServerSelectionIntent) {
        when (intent) {
            is ServerSelectionIntent.Select -> select(intent.index)
            is ServerSelectionIntent.Connect -> connect()
            is ServerSelectionIntent.Retry -> viewModelScope.launch { retryDiscovery() }
        }
    }

    /**
     * Presenter coroutine boundary: maps the repository [Result] into state,
     * folds any thrown failure into [ServerSelectionState.Error], and always
     * rethrows [CancellationException] so structured cancellation propagates.
     */
    private suspend fun retryDiscovery() {
        try {
            mapResult(serverRepository.refresh())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            updateState { ServerSelectionState.Error(e) }
        }
    }

    private fun mapResult(result: Result<Unit>) {
        when (result) {
            is Result.Success -> Unit
            is Result.Error -> updateState { ServerSelectionState.Error(result.exception) }
        }
    }

    private fun combineState(servers: List<EmbyServer>, savedState: ServerConnectionState, isDiscovering: Boolean): ServerSelectionState.Ready {
        val previous = currentState as? ServerSelectionState.Ready
        val savedConnection = (savedState as? ServerConnectionState.Connected)?.connection
        val selected = previous?.selected
            ?: servers.firstOrNull { savedConnection?.ipAddress == it.ipAddress && savedConnection.port == it.port }
            ?: servers.firstOrNull()
        return ServerSelectionState.Ready(
            servers = servers,
            selected = selected,
            savedConnection = savedConnection,
            isDiscovering = isDiscovering
        )
    }

    private fun select(index: Int) {
        val ready = currentState as? ServerSelectionState.Ready ?: return
        if (index !in ready.servers.indices) return
        updateState {
            ready.copy(selected = ready.servers[index])
        }
    }

    private fun connect() {
        val ready = currentState as? ServerSelectionState.Ready ?: return
        val selected = ready.selected ?: return
        val connection = ServerConnection(
            clientType = ClientType.Emby,
            ipAddress = selected.ipAddress,
            port = selected.port
        )
        viewModelScope.launch {
            preferencesRepository.setServerConnection(ServerConnectionState.Connected(connection))
            emitEffect(ServerSelectionEffect.NavigateToServer(connection))
        }
    }
}
