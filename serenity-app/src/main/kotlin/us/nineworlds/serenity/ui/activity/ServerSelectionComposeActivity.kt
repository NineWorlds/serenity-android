package us.nineworlds.serenity.ui.activity

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import us.nineworlds.serenity.AndroidTV
import us.nineworlds.serenity.ui.activity.login.LoginUserActivity
import us.nineworlds.serenity.ui.serverselection.ServerSelectionEffect
import us.nineworlds.serenity.ui.serverselection.ServerSelectionIntent
import us.nineworlds.serenity.ui.serverselection.ServerSelectionScreen
import us.nineworlds.serenity.ui.serverselection.ServerSelectionState
import us.nineworlds.serenity.ui.serverselection.ServerSelectionViewModel

/**
 * Compose host for the server-selection slice (SPEC-002 Phase 5).
 *
 * Routing responsibilities:
 *  - LEANBACK_LAUNCHER entry point after `ServerSelectionActivity` is purged.
 *  - Saved-connection shortcut: a configured connection routes straight to
 *    the server home (legacy `AndroidTV`), mirroring the legacy `onCreate`
 *    early-return.
 *  - Effect handling: [ServerSelectionEffect.NavigateToServer] routes to
 *    [LoginUserActivity] (Emby) or the server home (Plex) — same branches as
 *    legacy `startNextActivity`.
 *
 * Dependencies arrive via constructor injection from the Toothpick
 * application scope (repositories are bound in `SerenityModule`); the
 * activity never touches `StringPreference` (Task 5.6 — the repository owns
 * prefs).
 */
class ServerSelectionComposeActivity : ComponentActivity() {

    private val serverRepository = ServiceLocator.serverRepository
    private val preferencesRepository = ServiceLocator.preferencesRepository

    private val viewModel = ServerSelectionViewModel(
        serverRepository = serverRepository,
        preferencesRepository = preferencesRepository,
        scope = lifecycleScope,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        viewModel.effect
            .onEach { effect ->
                when (effect) {
                    is ServerSelectionEffect.NavigateToServer -> navigateToServer(effect)
                }
            }
            .launchIn(lifecycleScope)

        setContent {
            val state = viewModel.state.collectAsState()
            ServerSelectionScreen(
                state = state.value,
                onSelect = { index -> viewModel.processIntent(ServerSelectionIntent.Select(index)) },
                onConnect = { viewModel.processIntent(ServerSelectionIntent.Connect) },
                onRetry = { viewModel.processIntent(ServerSelectionIntent.Retry) },
            )
        }
    }

    private fun navigateToServer(effect: ServerSelectionEffect.NavigateToServer) {
        val intent = when (effect.connection.clientType) {
            us.nineworlds.serenity.common.domain.model.ClientType.Emby ->
                Intent(this, LoginUserActivity::class.java)
            us.nineworlds.serenity.common.domain.model.ClientType.Plex ->
                Intent(this, AndroidTV::class.java)
        }
        startActivity(intent)
        finish()
    }
}
