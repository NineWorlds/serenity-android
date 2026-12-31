package us.nineworlds.serenity.ui.activity

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import toothpick.Toothpick
import us.nineworlds.serenity.common.annotations.InjectionConstants
import us.nineworlds.serenity.activity.videodetails.VideoDetailsEffect
import us.nineworlds.serenity.activity.videodetails.VideoDetailsIntent
import us.nineworlds.serenity.activity.videodetails.VideoDetailsScreen
import us.nineworlds.serenity.activity.videodetails.VideoDetailsViewModel

/**
 * Compose host for VideoDetailsScreen (SPEC-004 Phase 2).
 * Replaces legacy `DetailsActivity.kt`.
 */
class VideoDetailsComposeActivity : ComponentActivity() {

    private val vpUtils = ServiceLocator.vpUtils

    private val viewModelFactory: ViewModelProvider.Factory by lazy {
        Toothpick.openScope(InjectionConstants.APPLICATION_SCOPE)
            .getInstance(ViewModelProvider.Factory::class.java)
    }

    private val viewModel: VideoDetailsViewModel by viewModels { viewModelFactory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val itemId = intent.getStringExtra("itemId").orEmpty()
        val videoType = intent.getStringExtra("videoType") ?: "movies"

        viewModel.effect
            .onEach { effect ->
                when (effect) {
                    is VideoDetailsEffect.PlayVideoEffect -> {
                        vpUtils.playVideo(this, effect.video, effect.position > 0)
                    }

                    is VideoDetailsEffect.AddedToQueueEffect -> {
                        Toast.makeText(this, "Added to queue", Toast.LENGTH_SHORT).show()
                    }

                    is VideoDetailsEffect.ShowError -> {
                        Toast.makeText(this, effect.message, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .launchIn(lifecycleScope)

        if (savedInstanceState == null && itemId.isNotEmpty()) {
            viewModel.processIntent(VideoDetailsIntent.LoadDetails(itemId = itemId, itemType = videoType))
        }

        setContent {
            val state = viewModel.state.collectAsState()
            VideoDetailsScreen(
                state = state.value,
                onPlayVideo = { video, resume ->
                    viewModel.processIntent(VideoDetailsIntent.PlayVideo(video, resumeFromPosition = resume))
                },
                onSelectEpisode = { episode ->
                    viewModel.processIntent(VideoDetailsIntent.SelectEpisode(episode))
                },
                onFocusEpisode = { episode ->
                    viewModel.processIntent(VideoDetailsIntent.FocusEpisode(episode))
                },
                onAddToQueue = { video ->
                    viewModel.processIntent(VideoDetailsIntent.AddToQueue(video))
                },
                onRetry = {
                    viewModel.processIntent(VideoDetailsIntent.Retry)
                }
            )
        }
    }
}
