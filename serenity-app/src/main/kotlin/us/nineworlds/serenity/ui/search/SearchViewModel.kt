package us.nineworlds.serenity.ui.search

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.mvi.StateDelegate
import us.nineworlds.serenity.common.mvi.StateDelegateImpl
import us.nineworlds.serenity.common.repository.Result.Error
import us.nineworlds.serenity.common.repository.Result.Success
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.core.repository.SearchRepository

/**
 * SPEC-003 Phase 2 (Slice 1) — MVI kernel for the search screen, strangling
 * legacy `SearchActivity.java` + `MovieSearchFragment.java` + `CardPresenter.kt`.
 *
 * Repository-driven: typed queries debounce through [SearchRepository.search]
 * (replacing the legacy `MovieSearchIntentService` Handler/Messenger transport);
 * selection emits a navigation effect instead of the legacy Activity result
 * hand-off.
 *
 * SPEC-01 — implements the kernel presenter contract directly (one class per
 * feature owns state, intents, effects); [StateDelegateImpl] delegation
 * supplies the [MviPresenter] surface.
 */
@OptIn(FlowPreview::class)
class SearchViewModel(
    private val searchRepository: SearchRepository,
    private val scope: CoroutineScope,
    private val delegate: StateDelegate<SearchState, SearchEffect> =
        StateDelegateImpl(SearchState.Idle)
) : MviPresenter<SearchIntent, SearchState, SearchEffect>,
    StateDelegate<SearchState, SearchEffect> by delegate {

    private val queryFlow = MutableStateFlow("")
    private var lastResults: List<VideoContentInfo> = emptyList()

    init {
        queryFlow
            .debounce(SEARCH_DEBOUNCE_MS)
            .onEach { query ->
                if (query.isBlank()) {
                    lastResults = emptyList()
                    updateState { SearchState.Idle }
                } else {
                    executeSearch(query)
                }
            }
            .launchIn(scope)
    }

    override fun processIntent(intent: SearchIntent) {
        when (intent) {
            is SearchIntent.Query -> queryFlow.value = intent.text

            is SearchIntent.Submit -> {
                val trimmed = intent.text.trim()
                if (trimmed.isNotEmpty()) {
                    executeSearch(trimmed)
                }
            }

            is SearchIntent.Select -> select(intent.index)
        }
    }

    private fun executeSearch(query: String) {
        updateState { SearchState.Searching }
        scope.launch {
            when (val result = searchRepository.search(query)) {
                is Success -> {
                    lastResults = result.data
                    updateState {
                        if (result.data.isEmpty()) {
                            SearchState.NoResults
                        } else {
                            SearchState.Results(result.data)
                        }
                    }
                }

                is Error -> {
                    updateState { SearchState.NoResults }
                    emitEffect(SearchEffect.ErrorMessage(result.exception.message ?: "Search failed"))
                }
            }
        }
    }

    private fun select(index: Int) {
        val item = lastResults.getOrNull(index) ?: return
        emitEffect(SearchEffect.NavigateToDetail(item))
    }
}
