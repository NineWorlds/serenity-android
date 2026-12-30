package us.nineworlds.serenity.ui.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.CompactCard
import androidx.tv.material3.Surface
import androidx.tv.material3.Text as TvText
import coil.compose.AsyncImage
import coil.request.ImageRequest
import us.nineworlds.serenity.core.model.VideoContentInfo

/**
 * SPEC-004 Phase 2 (Slice 1) — VideoDetailsScreen Compose implementation (tv.material3)
 * strangling legacy `DetailsActivity.kt` + `DetailsFragment.kt` + `DetailsMVPPresenter.kt`.
 */
@Composable
fun VideoDetailsScreen(
    state: VideoDetailsState,
    onPlayVideo: (VideoContentInfo, Boolean) -> Unit,
    onSelectEpisode: (VideoContentInfo) -> Unit,
    onAddToQueue: (VideoContentInfo) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
    ) {
        when (state) {
            is VideoDetailsState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = Color.White)
                }
            }

            is VideoDetailsState.Error -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        TvText(text = state.message, color = Color.Red, fontSize = 20.sp)
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = onRetry) {
                            TvText(text = "Retry")
                        }
                    }
                }
            }

            is VideoDetailsState.Content -> {
                VideoDetailsContentScreen(
                    content = state,
                    onPlayVideo = onPlayVideo,
                    onSelectEpisode = onSelectEpisode,
                    onAddToQueue = onAddToQueue,
                )
            }
        }
    }
}

@Composable
private fun VideoDetailsContentScreen(
    content: VideoDetailsState.Content,
    onPlayVideo: (VideoContentInfo, Boolean) -> Unit,
    onSelectEpisode: (VideoContentInfo) -> Unit,
    onAddToQueue: (VideoContentInfo) -> Unit,
) {
    val playFocusRequester = remember { FocusRequester() }
    val info = content.videoInfo

    LaunchedEffect(Unit) {
        playFocusRequester.requestFocus()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        info?.getBackgroundURL()?.let { bgUrl ->
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(bgUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.5f),
                                Color.Black.copy(alpha = 0.95f),
                            ),
                        ),
                    ),
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 48.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    info?.getImageURL()?.let { posterUrl ->
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(posterUrl)
                                .crossfade(true)
                                .build(),
                            contentDescription = info.getTitle(),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(200.dp)
                                .height(300.dp),
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                    ) {
                        TvText(
                            text = info?.getTitle().orEmpty(),
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        TvText(
                            text = info?.getSummary().orEmpty(),
                            fontSize = 16.sp,
                            color = Color.LightGray,
                            maxLines = 4,
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            val videoInfo = info as? VideoContentInfo
                            videoInfo?.let { video ->
                                Button(
                                    onClick = { onPlayVideo(video, false) },
                                    modifier = Modifier.focusRequester(playFocusRequester),
                                ) {
                                    TvText(text = "Play")
                                }

                                if (content.resumePosition > 0) {
                                    Button(
                                        onClick = { onPlayVideo(video, true) },
                                    ) {
                                        TvText(text = "Resume")
                                    }
                                }

                                Button(
                                    onClick = { onAddToQueue(video) },
                                ) {
                                    TvText(text = "Add to Queue")
                                }
                            }
                        }
                    }
                }
            }

            if (content.cast.isNotEmpty()) {
                item {
                    Column {
                        TvText(
                            text = "Cast",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        LazyRow(
                            modifier = Modifier.focusRestorer(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(content.cast) { actor ->
                                Surface(
                                    onClick = {},
                                    modifier = Modifier.padding(vertical = 4.dp),
                                ) {
                                    TvText(
                                        text = actor,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (content.seasons.isNotEmpty()) {
                items(content.seasons) { season ->
                    val episodes = content.seasonEpisodes[season.getTitle().orEmpty()].orEmpty()
                    Column {
                        TvText(
                            text = season.getTitle().orEmpty(),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        LazyRow(
                            modifier = Modifier.focusRestorer(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            items(episodes) { episode ->
                                CompactCard(
                                    onClick = { onSelectEpisode(episode) },
                                    image = {
                                        AsyncImage(
                                            model = episode.getImageURL(),
                                            contentDescription = episode.getTitle(),
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    },
                                    title = { TvText(episode.getTitle().orEmpty()) },
                                    modifier = Modifier
                                        .width(160.dp)
                                        .height(100.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (content.similarItems.isNotEmpty()) {
                item {
                    Column {
                        TvText(
                            text = "Similar Movies",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        LazyRow(
                            modifier = Modifier.focusRestorer(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            items(content.similarItems) { similarVideo ->
                                CompactCard(
                                    onClick = { onPlayVideo(similarVideo, false) },
                                    image = {
                                        AsyncImage(
                                            model = similarVideo.getImageURL(),
                                            contentDescription = similarVideo.getTitle(),
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    },
                                    title = { TvText(similarVideo.getTitle().orEmpty()) },
                                    modifier = Modifier
                                        .width(140.dp)
                                        .height(210.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "VideoDetailsScreen Preview")
@Composable
fun VideoDetailsScreenPreview() {
    VideoDetailsScreen(
        state = VideoDetailsState.Content(
            cast = listOf("Actor A", "Actor B"),
        ),
        onPlayVideo = { _, _ -> },
        onSelectEpisode = {},
        onAddToQueue = {},
        onRetry = {},
    )
}
