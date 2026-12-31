package us.nineworlds.serenity.ui.activity

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import toothpick.Toothpick
import us.nineworlds.serenity.common.annotations.InjectionConstants
import us.nineworlds.serenity.common.rest.Types
import us.nineworlds.serenity.activity.search.SearchEffect
import us.nineworlds.serenity.activity.search.SearchIntent
import us.nineworlds.serenity.activity.search.SearchScreen
import us.nineworlds.serenity.activity.search.SearchViewModel

/**
 * Compose host for the search slice (SPEC-003 Phase 2).
 *
 * Routing responsibilities:
 *  - Entry point for `AndroidTV.onSearchRequested` (replacing the purged
 *    legacy `SearchActivity`).
 *  - Effect handling: [SearchEffect.NavigateToDetail] routes to the detail
 *    screen with the selected item's id (legacy behavior: the search result
 *    hand-off went through the MovieDetailsActivity intent extras).
 *  - [SearchEffect.ErrorMessage] is surfaced as a toast — same as the legacy
 *    fragment's error dialog.
 *
 * Dependencies arrive via constructor injection from the Toothpick
 * application scope through [ToothpickViewModelFactory] (same pattern as
 * [us.nineworlds.serenity.activity.serverselection.ServerSelectionComposeActivity]).
 */
class SearchComposeActivity : ComponentActivity() {

    private val viewModelFactory: ViewModelProvider.Factory by lazy {
        Toothpick.openScope(InjectionConstants.APPLICATION_SCOPE)
            .getInstance(ViewModelProvider.Factory::class.java)
    }

    private val viewModel: SearchViewModel by viewModels { viewModelFactory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        viewModel.effect
            .onEach { effect ->
                when (effect) {
                    is SearchEffect.NavigateToDetail -> navigateToDetail(effect)
                    is SearchEffect.ErrorMessage -> showError(effect)
                }
            }
            .launchIn(lifecycleScope)

        setContent {
            val state = viewModel.state.collectAsState()
            SearchScreen(
                state = state.value,
                onQueryChanged = { query -> viewModel.processIntent(SearchIntent.Query(query)) },
                onSelect = { index -> viewModel.processIntent(SearchIntent.Select(index)) },
                onSubmit = { query -> viewModel.processIntent(SearchIntent.Submit(query)) }
            )
        }
    }

    override fun onSearchRequested(): Boolean {
        startActivity(Intent(this, SearchComposeActivity::class.java))
        return true
    }

    private fun navigateToDetail(effect: SearchEffect.NavigateToDetail) {
        val videoType = when (effect.item.getType()) {
            Types.SERIES, Types.SEASON -> "tvshows"
            else -> "movies"
        }
        val intent = Intent(this, VideoDetailsComposeActivity::class.java)
        intent.putExtra("itemId", effect.item.id())
        intent.putExtra("videoType", videoType)
        startActivity(intent)
    }

    private fun showError(effect: SearchEffect.ErrorMessage) {
        Toast.makeText(this, effect.message, Toast.LENGTH_SHORT).show()
    }
}
