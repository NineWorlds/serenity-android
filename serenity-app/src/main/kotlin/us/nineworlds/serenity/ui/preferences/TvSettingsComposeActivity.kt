package us.nineworlds.serenity.ui.preferences

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import toothpick.Toothpick
import us.nineworlds.serenity.activity.tvsettings.TvManualServerSettingsEffect
import us.nineworlds.serenity.activity.tvsettings.TvManualServerSettingsIntent
import us.nineworlds.serenity.activity.tvsettings.TvManualServerSettingsScreen
import us.nineworlds.serenity.activity.tvsettings.TvManualServerSettingsViewModel
import us.nineworlds.serenity.activity.tvsettings.TvSettingsEffect
import us.nineworlds.serenity.activity.tvsettings.TvSettingsIntent
import us.nineworlds.serenity.activity.tvsettings.TvSettingsScreen
import us.nineworlds.serenity.activity.tvsettings.TvSettingsViewModel
import us.nineworlds.serenity.common.annotations.InjectionConstants

/**
 * Compose host for the TV settings slice (SPEC-002 Phase 6).
 *
 * One activity serves both screens (Task 6.5): the dual-pane settings and
 * the manual-server entry form, switched by an internal `showManual` flag —
 * mirroring the legacy navigation
 * `LeanbackSettingsActivity → ManualServerActivity` without the extra
 * activity. All persistence flows through `SettingsRepository` /
 * `PreferencesRepository` (Task 6.7 invariant); the host never touches
 * SharedPreferences or StringPreference.
 */
class TvSettingsComposeActivity : ComponentActivity() {

    private val viewModelFactory: ViewModelProvider.Factory by lazy {
        Toothpick.openScope(InjectionConstants.APPLICATION_SCOPE)
            .getInstance(ViewModelProvider.Factory::class.java)
    }

    private val settingsViewModel: TvSettingsViewModel by viewModels { viewModelFactory }

    private val manualServerViewModel: TvManualServerSettingsViewModel by viewModels { viewModelFactory }

    private var showManualServer = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        settingsViewModel.effect
            .onEach { effect ->
                when (effect) {
                    is TvSettingsEffect.NavigateToManualServer -> {
                        showManualServer = true
                        renderContent()
                    }
                }
            }
            .launchIn(lifecycleScope)

        manualServerViewModel.effect
            .onEach { effect ->
                when (effect) {
                    is TvManualServerSettingsEffect.NavigateBack -> {
                        showManualServer = false
                        renderContent()
                    }
                }
            }
            .launchIn(lifecycleScope)

        renderContent()
    }

    private fun renderContent() {
        setContent {
            if (showManualServer) {
                val state = manualServerViewModel.state.collectAsState()
                TvManualServerSettingsScreen(
                    state = state.value,
                    onEditAddress = { address ->
                        manualServerViewModel.processIntent(TvManualServerSettingsIntent.EditAddress(address))
                    },
                    onEditPort = { port ->
                        manualServerViewModel.processIntent(TvManualServerSettingsIntent.EditPort(port))
                    },
                    onSelectClientType = { type ->
                        manualServerViewModel.processIntent(TvManualServerSettingsIntent.SelectClientType(type))
                    },
                    onConnect = { manualServerViewModel.processIntent(TvManualServerSettingsIntent.Connect) }
                )
            } else {
                val state = settingsViewModel.state.collectAsState()
                TvSettingsScreen(
                    state = state.value,
                    onToggle = { key, value ->
                        settingsViewModel.processIntent(TvSettingsIntent.Toggle(key, value))
                    },
                    onSelectListOption = { key, value ->
                        settingsViewModel.processIntent(TvSettingsIntent.SelectListOption(key, value))
                    },
                    onOpenManualServer = { settingsViewModel.processIntent(TvSettingsIntent.OpenManualServer) }
                )
            }
        }
    }
}
