package us.nineworlds.serenity.ui.activity

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import us.nineworlds.serenity.ui.details.VideoDetailsEffect
import us.nineworlds.serenity.ui.details.VideoDetailsIntent
import us.nineworlds.serenity.ui.details.VideoDetailsScreen
import us.nineworlds.serenity.ui.details.VideoDetailsViewModel

/**
 * Compose host for VideoDetailsScreen (SPEC-004 Phase 2).
 * Replaces legacy `DetailsActivity.kt`.
 */
class VideoDetailsComposeActivity : ComponentActivity() {

    private val videoRepository = ServiceLocator.videoRepository
    private val vpUtils = ServiceLocator.vpUtils

    private val viewModel by lazy {
        VideoDetailsViewModel(
            videoRepository = videoRepository,
            scope = lifecycleScope
        )
    }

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
