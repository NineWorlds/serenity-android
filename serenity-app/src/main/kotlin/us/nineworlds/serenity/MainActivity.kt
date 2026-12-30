package us.nineworlds.serenity

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import us.nineworlds.serenity.common.rest.Types
import us.nineworlds.serenity.ui.activity.AuthenticationComposeActivity
import us.nineworlds.serenity.ui.activity.SearchComposeActivity
import us.nineworlds.serenity.ui.activity.ServiceLocator
import us.nineworlds.serenity.ui.activity.VideoDetailsComposeActivity
import us.nineworlds.serenity.ui.browse.BrowseEffect
import us.nineworlds.serenity.ui.browse.BrowseIntent
import us.nineworlds.serenity.ui.browse.BrowseViewModel
import us.nineworlds.serenity.ui.browse.ImmersiveBrowseScreen

open class MainActivity : ComponentActivity() {

    private val viewModel by lazy {
        BrowseViewModel(
            categoryRepository = ServiceLocator.categoryRepository,
            scope = lifecycleScope
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        viewModel.effect
            .onEach { effect ->
                when (effect) {
                    is BrowseEffect.NavigateToDetail -> {
                        val videoType = when (effect.item.getType()) {
                            Types.SERIES, Types.SEASON -> "tvshows"
                            else -> "movies"
                        }
                        val intent = Intent(this, VideoDetailsComposeActivity::class.java).apply {
                            putExtra("itemId", effect.item.id())
                            putExtra("videoType", videoType)
                        }
                        startActivity(intent)
                    }

                    is BrowseEffect.ShowError -> {
                        Toast.makeText(this, effect.message, Toast.LENGTH_SHORT).show()
                    }

                    is BrowseEffect.HeroMetadataSelected -> Unit
                }
            }
            .launchIn(lifecycleScope)

        setContent {
            val state = viewModel.state.collectAsState()
            ImmersiveBrowseScreen(
                state = state.value,
                onSelectMenuItem = { item -> viewModel.processIntent(BrowseIntent.SelectMenuItem(item)) },
                onFocusItem = { item -> viewModel.processIntent(BrowseIntent.FocusItem(item)) },
                onSelectItem = { item -> viewModel.processIntent(BrowseIntent.SelectItem(item)) },
                onRetry = { viewModel.processIntent(BrowseIntent.Retry) },
                onSelectUser = {
                    startActivity(Intent(this, AuthenticationComposeActivity::class.java))
                    finish()
                }
            )
        }
    }

    override fun onSearchRequested(): Boolean {
        startActivity(Intent(this, SearchComposeActivity::class.java))
        return true
    }

    companion object {
        const val MAIN_MENU_PREFERENCE_RESULT_CODE = 100
    }
}
