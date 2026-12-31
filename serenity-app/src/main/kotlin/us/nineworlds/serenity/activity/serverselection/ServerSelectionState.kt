package us.nineworlds.serenity.activity.serverselection

import us.nineworlds.serenity.common.domain.model.EmbyServer
import us.nineworlds.serenity.common.domain.model.ServerConnection
import us.nineworlds.serenity.common.mvi.MviEffect
import us.nineworlds.serenity.common.mvi.MviIntent
import us.nineworlds.serenity.common.mvi.MviViewState

/**
 * SPEC-002 Phase 5 (Slice 4) — MVI contract for the server-selection screen,
 * strangling legacy `ServerSelectionActivity.kt` (199 lines).
 *
 * Repository-driven: discovery streams from [us.nineworlds.serenity.common.domain.repository.ServerRepository],
 * the persisted connection from [us.nineworlds.serenity.common.domain.repository.PreferencesRepository]
 * (typed [ServerConnection] replaces the legacy `StringPreference` triad).
 */

/**
 * Immutable UI state for the server-selection screen.
 */
sealed interface ServerSelectionState : MviViewState {

    /** Repositories have not emitted yet. */
    data object Loading : ServerSelectionState

    data class Ready(val servers: List<EmbyServer>, val selected: EmbyServer?, val savedConnection: ServerConnection?, val isDiscovering: Boolean) : ServerSelectionState

    /** Discovery failed; [ServerSelectionIntent.Retry] re-enters discovery and clears this state on success. */
    data class Error(val exception: Exception) : ServerSelectionState
}

/**
 * User intents / view events.
 */
sealed interface ServerSelectionIntent : MviIntent {

    /** Focus selection by list index. */
    data class Select(val index: Int) : ServerSelectionIntent

    /** Connect to the currently selected (or saved) server. */
    data object Connect : ServerSelectionIntent

    /** Manual re-scan when discovery came up empty. */
    data object Retry : ServerSelectionIntent
}

/**
 * Single-fire side effects.
 */
sealed interface ServerSelectionEffect : MviEffect {

    /** Hand the typed connection to the host for server navigation. */
    data class NavigateToServer(val connection: ServerConnection) : ServerSelectionEffect
}
