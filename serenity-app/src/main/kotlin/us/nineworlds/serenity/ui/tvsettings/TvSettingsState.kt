package us.nineworlds.serenity.ui.tvsettings

import us.nineworlds.serenity.common.mvi.MviEffect
import us.nineworlds.serenity.common.mvi.MviIntent
import us.nineworlds.serenity.common.mvi.MviViewState

/**
 * SPEC-002 Phase 6 (Slice 5) — MVI contract for the TV settings screen,
 * strangling legacy `LeanbackSettingsActivity`/`SettingsFragment` +
 * `res/xml/preferences.xml`.
 *
 * Persistence routes exclusively through `SettingsRepository` (DataStore-backed,
 * migrated from SharedPreferences) — the Task 6.7 invariant.
 */

/** A single settings row rendered in the detail pane. */
data class TvSettingsItem(
    val key: String,
    val title: String,
    val summary: String? = null,
    /** Toggle rows: current checked state. */
    val isChecked: Boolean = false,
    /** List rows: current value (index into [options]). */
    val value: String? = null,
    /** List rows: selectable options. */
    val options: List<String> = emptyList(),
)

/**
 * Immutable UI state for the settings screen (dual-pane list/detail).
 */
sealed interface TvSettingsState : MviViewState {

    data object Loading : TvSettingsState

    data class Ready(
        val items: List<TvSettingsItem>,
    ) : TvSettingsState
}

/**
 * User intents / view events.
 */
sealed interface TvSettingsIntent : MviIntent {

    /** Toggle a boolean preference. */
    data class Toggle(val key: String, val value: Boolean) : TvSettingsIntent

    /** Commit a list-preference selection. */
    data class SelectListOption(val key: String, val value: String) : TvSettingsIntent

    /** Open the manual-server entry screen. */
    data object OpenManualServer : TvSettingsIntent
}

/**
 * Single-fire side effects.
 */
sealed interface TvSettingsEffect : MviEffect {

    /** Route to the manual-server settings screen (Task 6.3/6.4 slice). */
    data object NavigateToManualServer : TvSettingsEffect
}
