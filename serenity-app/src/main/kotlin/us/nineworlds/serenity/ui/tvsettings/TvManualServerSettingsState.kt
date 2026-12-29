package us.nineworlds.serenity.ui.tvsettings

import us.nineworlds.serenity.common.domain.model.ClientType
import us.nineworlds.serenity.common.mvi.MviEffect
import us.nineworlds.serenity.common.mvi.MviIntent
import us.nineworlds.serenity.common.mvi.MviViewState

/**
 * SPEC-002 Phase 6 (Slice 5b) — MVI contract for manual server entry,
 * strangling legacy `ManualServerActivity` + `ManualServerSettingsFragment` +
 * `res/xml/manual_server_preferences.xml`.
 *
 * Persists exclusively through `PreferencesRepository` (typed
 * [ServerConnection] replaces the legacy `StringPreference` triad), per the
 * Task 6.7 invariant. Port defaults mirror the legacy
 * `ManualServerSettingsFragment`: Emby 8096, Plex 32400.
 */
sealed interface TvManualServerSettingsState : MviViewState {

    data object Loading : TvManualServerSettingsState

    data class Ready(
        val clientType: ClientType,
        val ipAddress: String,
        val port: String,
    ) : TvManualServerSettingsState
}

sealed interface TvManualServerSettingsIntent : MviIntent {

    /** Server hostname or IP entered by the user. */
    data class EditAddress(val ipAddress: String) : TvManualServerSettingsIntent

    /** Port entered by the user (blank → default per client type on save). */
    data class EditPort(val port: String) : TvManualServerSettingsIntent

    /** Switch Emby/Plex; resets an untouched port to the new default. */
    data class SelectClientType(val clientType: ClientType) : TvManualServerSettingsIntent

    /** Persist the typed connection and navigate back. */
    data object Connect : TvManualServerSettingsIntent
}

sealed interface TvManualServerSettingsEffect : MviEffect {

    /** Connection saved; host pops back to the previous screen. */
    data object NavigateBack : TvManualServerSettingsEffect
}
