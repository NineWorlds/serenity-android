package us.nineworlds.serenity.activity.tvsettings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import toothpick.InjectConstructor
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.mvi.StateDelegate
import us.nineworlds.serenity.common.mvi.StateDelegateImpl
import us.nineworlds.serenity.core.repository.SettingsRepository

/**
 * SPEC-002 Phase 6 (Task 6.2) — MVI kernel for TV settings, strangling legacy
 * `SettingsFragment` (Leanback preference dual-pane).
 *
 * All reads/writes go through [SettingsRepository]; state re-reads from the
 * repository after each save so the round-trip is the tested invariant.
 *
 * SPEC-01 — implements the kernel presenter contract directly (one class per
 * feature owns state, intents, effects); [StateDelegateImpl] delegation
 * supplies the [MviPresenter] surface.
 */
@InjectConstructor
class TvSettingsViewModel(
    private val settingsRepository: SettingsRepository
) : ViewModel(),
    MviPresenter<TvSettingsIntent, TvSettingsState, TvSettingsEffect>,
    StateDelegate<TvSettingsState, TvSettingsEffect> by StateDelegateImpl(TvSettingsState.Loading) {

    init {
        viewModelScope.launch { load() }
    }

    override fun processIntent(intent: TvSettingsIntent) {
        when (intent) {
            is TvSettingsIntent.Toggle -> {
                viewModelScope.launch { settingsRepository.setBoolean(intent.key, intent.value) }
                applyItem(intent.key) { it.copy(isChecked = intent.value) }
            }

            is TvSettingsIntent.SelectListOption -> {
                viewModelScope.launch { settingsRepository.setString(intent.key, intent.value) }
                applyItem(intent.key) { it.copy(value = intent.value) }
            }

            is TvSettingsIntent.OpenManualServer -> viewModelScope.launch {
                emitEffect(TvSettingsEffect.NavigateToManualServer)
            }
        }
    }

    private fun applyItem(key: String, transform: (TvSettingsItem) -> TvSettingsItem) {
        val ready = currentState as? TvSettingsState.Ready ?: return
        updateState {
            ready.copy(items = ready.items.map { if (it.key == key) transform(it) else it })
        }
    }

    private suspend fun load() {
        updateState { TvSettingsState.Ready(items = buildItems()) }
    }

    private fun buildItems(): List<TvSettingsItem> = listOf(
        TvSettingsItem(
            key = "serenity_category_filter",
            title = "Starting category filter",
            summary = "Select the starting category filter.",
            value = settingsRepository.getString("serenity_category_filter", "all"),
            options = listOf("all", "movies", "tvshows", "music")
        ),
        TvSettingsItem(
            key = "serenity_series_category_filter",
            title = "Series starting category filter",
            summary = "Select the starting category filter for series.",
            value = settingsRepository.getString("serenity_series_category_filter", "all"),
            options = listOf("all", "tvshows")
        ),
        TvSettingsItem(
            key = "overscan_compensation",
            title = "Overscan compensation",
            summary = "Adjust the picture so nothing is cut off.",
            isChecked = settingsRepository.getBoolean("overscan_compensation", false)
        ),
        TvSettingsItem(
            key = "androidtv_recommendation_ondeck",
            title = "On deck recommendations",
            summary = "Contribute on deck movies and episodes.",
            isChecked = settingsRepository.getBoolean("androidtv_recommendation_ondeck", false)
        ),
        TvSettingsItem(
            key = "external_player",
            title = "External player",
            summary = "Use an external media player.",
            isChecked = settingsRepository.getBoolean("external_player", false)
        ),
        TvSettingsItem(
            key = "animation_background_mainmenu_fadein",
            title = "Fade in main menu background",
            summary = "Fade in the main menu background art.",
            isChecked = settingsRepository.getBoolean("animation_background_mainmenu_fadein", true)
        ),
        TvSettingsItem(
            key = "server_client",
            title = "Manual server settings",
            summary = "Enter a server address manually."
        )
    )
}
