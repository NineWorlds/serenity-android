package us.nineworlds.serenity.activity.search

import us.nineworlds.serenity.common.mvi.MviEffect
import us.nineworlds.serenity.common.mvi.MviIntent
import us.nineworlds.serenity.common.mvi.MviViewState
import us.nineworlds.serenity.core.model.VideoContentInfo

/**
 * SPEC-003 Phase 2 (Slice 1) — MVI contract for the search screen,
 * strangling legacy `SearchActivity.java` + `MovieSearchFragment.java` +
 * `CardPresenter.kt`.
 *
 * Repository-driven: queries resolve via [us.nineworlds.serenity.core.repository.SearchRepository]
 * (replacing the legacy `MovieSearchIntentService` Handler/Messenger transport).
 */

/**
 * Debounce window for keystroke-driven searches (ms). Exposed as a constant
 * so contract tests can advance the virtual clock deterministically.
 */
const val SEARCH_DEBOUNCE_MS: Long = 300L

/**
 * Immutable UI state for the search screen.
 */
sealed interface SearchState : MviViewState {

    /** Initial state — no query typed yet. */
    data object Idle : SearchState

    /** A search is in flight. */
    data object Searching : SearchState

    /** The search returned results. */
    data class Results(val items: List<VideoContentInfo>) : SearchState

    /** The search returned an empty result set. */
    data object NoResults : SearchState
}

/**
 * User intents / view events.
 */
sealed interface SearchIntent : MviIntent {

    /** Search-box text changed; triggers a debounced repository query. */
    data class Query(val text: String) : SearchIntent

    /** Explicit search submission (IME search action or Enter); runs immediately. */
    data class Submit(val text: String) : SearchIntent

    /** D-pad selection of a result row item. */
    data class Select(val index: Int) : SearchIntent
}

/**
 * Single-fire side effects.
 */
sealed interface SearchEffect : MviEffect {

    /** Repository failure surfaced to the user. */
    data class ErrorMessage(val message: String) : SearchEffect

    /** Open the detail screen for the selected result. */
    data class NavigateToDetail(val item: VideoContentInfo) : SearchEffect
}
