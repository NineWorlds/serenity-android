package us.nineworlds.serenity.ui.activity

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import us.nineworlds.serenity.AndroidTV
import us.nineworlds.serenity.common.domain.model.ClientType
import us.nineworlds.serenity.common.domain.model.ServerConnection
import us.nineworlds.serenity.common.domain.model.ServerConnectionState
import us.nineworlds.serenity.emby.server.EmbyServer
import us.nineworlds.serenity.ui.serverselection.ServerSelectionEffect
import us.nineworlds.serenity.ui.serverselection.ServerSelectionIntent
import us.nineworlds.serenity.ui.serverselection.ServerSelectionScreen
import us.nineworlds.serenity.ui.serverselection.ServerSelectionViewModel
import us.nineworlds.serenity.ui.theme.TvTheme
import us.nineworlds.serenity.activity.tvsettings.TvManualServerSettingsEffect
import us.nineworlds.serenity.activity.tvsettings.TvManualServerSettingsIntent
import us.nineworlds.serenity.activity.tvsettings.TvManualServerSettingsScreen
import us.nineworlds.serenity.activity.tvsettings.TvManualServerSettingsViewModel

/**
 * Compose host for the server-selection slice (SPEC-002 Phase 5).
 *
 * Routing responsibilities:
 *  - LEANBACK_LAUNCHER entry point replacing legacy `ServerSelectionActivity`.
 *  - Saved-connection shortcut: if a server IP is already persisted in
 *    `PreferencesRepository`, routes straight to login / home.
 *  - Triggers initial server discovery on startup when no saved server exists.
 *  - Hosts inline manual server entry (`TvManualServerSettingsScreen`).
 *  - Passes the selected `EmbyServer` via Intent extra `"server"` when routing
 *    to [AuthenticationComposeActivity].
 */
class ServerSelectionComposeActivity : ComponentActivity() {

    private val serverRepository = ServiceLocator.serverRepository
    private val preferencesRepository = ServiceLocator.preferencesRepository

    private val viewModel by lazy {
        ServerSelectionViewModel(
            serverRepository = serverRepository,
            preferencesRepository = preferencesRepository,
            scope = lifecycleScope
        )
    }

    private val manualServerViewModel by lazy {
        TvManualServerSettingsViewModel(
            preferencesRepository = preferencesRepository,
            scope = lifecycleScope
        )
    }

    private var showManualServer by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        lifecycleScope.launch {
            val saved = (preferencesRepository.serverConnectionState.value as? ServerConnectionState.Connected)?.connection
            if (saved != null && saved.ipAddress.isNotBlank()) {
                navigateToServer(saved)
            } else {
                viewModel.processIntent(ServerSelectionIntent.Retry)
            }
        }

        viewModel.effect
            .onEach { effect ->
                when (effect) {
                    is ServerSelectionEffect.NavigateToServer -> navigateToServer(effect.connection)
                }
            }
            .launchIn(lifecycleScope)

        manualServerViewModel.effect
            .onEach { effect ->
                when (effect) {
                    is TvManualServerSettingsEffect.NavigateBack -> {
                        showManualServer = false
                        val saved = (preferencesRepository.serverConnectionState.value as? ServerConnectionState.Connected)?.connection
                        if (saved != null && saved.ipAddress.isNotBlank()) {
                            navigateToServer(saved)
                        }
                    }
                }
            }
            .launchIn(lifecycleScope)

        setContent {
            if (showManualServer) {
                BackHandler { showManualServer = false }
                val manualState = manualServerViewModel.state.collectAsState()
                TvTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colorResource(android.R.color.background_dark))
                    ) {
                        TvManualServerSettingsScreen(
                            state = manualState.value,
                            onEditAddress = { address ->
                                manualServerViewModel.processIntent(
                                    TvManualServerSettingsIntent.EditAddress(address)
                                )
                            },
                            onEditPort = { port ->
                                manualServerViewModel.processIntent(
                                    TvManualServerSettingsIntent.EditPort(port)
                                )
                            },
                            onSelectClientType = { type ->
                                manualServerViewModel.processIntent(
                                    TvManualServerSettingsIntent.SelectClientType(type)
                                )
                            },
                            onConnect = {
                                manualServerViewModel.processIntent(TvManualServerSettingsIntent.Connect)
                            }
                        )
                    }
                }
            } else {
                val state = viewModel.state.collectAsState()
                ServerSelectionScreen(
                    state = state.value,
                    onSelect = { index -> viewModel.processIntent(ServerSelectionIntent.Select(index)) },
                    onConnect = { viewModel.processIntent(ServerSelectionIntent.Connect) },
                    onRetry = { viewModel.processIntent(ServerSelectionIntent.Retry) },
                    onManualEntry = { showManualServer = true }
                )
            }
        }
    }

    private fun navigateToServer(connection: ServerConnection) {
        val intent = when (connection.clientType) {
            ClientType.Emby -> {
                val server = EmbyServer().apply {
                    ipAddress = connection.ipAddress
                    port = connection.port
                    serverName = "Emby Server"
                    setDiscoveryProtocol("Emby")
                }
                Intent(this, AuthenticationComposeActivity::class.java).apply {
                    putExtra("server", server)
                }
            }

            ClientType.Plex -> Intent(this, AndroidTV::class.java)
        }
        startActivity(intent)
        finish()
    }
}
