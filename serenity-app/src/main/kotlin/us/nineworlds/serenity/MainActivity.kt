package us.nineworlds.serenity

import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import java.util.TimeZone
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import toothpick.Toothpick
import us.nineworlds.serenity.activity.browse.BrowseEffect
import us.nineworlds.serenity.activity.browse.BrowseIntent
import us.nineworlds.serenity.activity.browse.BrowseViewModel
import us.nineworlds.serenity.activity.browse.ImmersiveBrowseScreen
import us.nineworlds.serenity.activity.tvclock.TvClockIntent
import us.nineworlds.serenity.activity.tvclock.TvClockViewModel
import us.nineworlds.serenity.common.annotations.InjectionConstants
import us.nineworlds.serenity.common.rest.Types
import us.nineworlds.serenity.ui.activity.AuthenticationComposeActivity
import us.nineworlds.serenity.ui.activity.SearchComposeActivity
import us.nineworlds.serenity.ui.activity.VideoDetailsComposeActivity
import us.nineworlds.serenity.ui.preferences.TvSettingsComposeActivity

open class MainActivity : ComponentActivity() {

    private val viewModelFactory: ViewModelProvider.Factory by lazy {
        Toothpick.openScope(InjectionConstants.APPLICATION_SCOPE)
            .getInstance(ViewModelProvider.Factory::class.java)
    }

    private val viewModel: BrowseViewModel by viewModels { viewModelFactory }

    private val clockViewModel: TvClockViewModel by viewModels { viewModelFactory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    val now = System.currentTimeMillis()
                    clockViewModel.processIntent(
                        TvClockIntent.SetFormat(DateFormat.is24HourFormat(this@MainActivity))
                    )
                    clockViewModel.processIntent(
                        TvClockIntent.SetTimeZone(TimeZone.getDefault().id)
                    )
                    clockViewModel.processIntent(TvClockIntent.Tick(now))
                    delay((MILLIS_PER_MINUTE - (now % MILLIS_PER_MINUTE)).milliseconds)
                }
            }
        }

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

                    is BrowseEffect.NavigateToSearch -> {
                        startActivity(Intent(this, SearchComposeActivity::class.java))
                    }

                    is BrowseEffect.NavigateToSettings -> {
                        startActivity(Intent(this, TvSettingsComposeActivity::class.java))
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
            val clockState = clockViewModel.state.collectAsState()
            ImmersiveBrowseScreen(
                state = state.value,
                onSelectMenuItem = { item -> viewModel.processIntent(BrowseIntent.SelectMenuItem(item)) },
                onFocusItem = { item -> viewModel.processIntent(BrowseIntent.FocusItem(item)) },
                onSelectItem = { item -> viewModel.processIntent(BrowseIntent.SelectItem(item)) },
                onRetry = { viewModel.processIntent(BrowseIntent.Retry) },
                onSelectUser = {
                    startActivity(Intent(this, AuthenticationComposeActivity::class.java))
                    finish()
                },
                onLoadMoreCategory = { categoryId ->
                    viewModel.processIntent(BrowseIntent.LoadMoreCategory(categoryId))
                },
                clockState = clockState.value
            )
        }
    }

    override fun onSearchRequested(): Boolean {
        startActivity(Intent(this, SearchComposeActivity::class.java))
        return true
    }

    companion object {
        const val MAIN_MENU_PREFERENCE_RESULT_CODE = 100
        private const val MILLIS_PER_MINUTE = 60_000L
    }
}
