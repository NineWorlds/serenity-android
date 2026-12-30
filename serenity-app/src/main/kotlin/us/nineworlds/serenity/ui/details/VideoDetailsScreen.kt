package us.nineworlds.serenity.ui.details

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.CompactCard
import androidx.tv.material3.Surface
import androidx.tv.material3.Text as TvText
import coil.compose.AsyncImage
import coil.request.ImageRequest
import us.nineworlds.serenity.core.model.SeriesContentInfo
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.ui.theme.TvTheme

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
    onFocusEpisode: (VideoContentInfo) -> Unit = {},
) {
    TvTheme {
        Surface(
            modifier = modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colorResource(android.R.color.background_dark)),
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
                            onFocusEpisode = onFocusEpisode,
                        )
                    }
                }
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
    onFocusEpisode: (VideoContentInfo) -> Unit,
) {
    val initialFocusRequester = remember { FocusRequester() }
    val isWindowFocused = LocalWindowInfo.current.isWindowFocused
    val info = content.videoInfo
    val posterUrl = (info as? SeriesContentInfo)?.thumbNailURL?.ifBlank { null }
        ?: info?.getImageURL()?.ifBlank { null }

    LaunchedEffect(info, content.seasons, isWindowFocused) {
        if (isWindowFocused) {
            withFrameNanos { }
            runCatching { initialFocusRequester.requestFocus() }
        }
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 48.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.Top,
            ) {
                posterUrl?.let { url ->
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(url)
                            .crossfade(true)
                            .build(),
                        contentDescription = info?.getTitle(),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(120.dp)
                            .height(180.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                ) {
                    TvText(
                        text = info?.getTitle().orEmpty(),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    TvText(
                        text = info?.getSummary().orEmpty(),
                        fontSize = 14.sp,
                        color = Color.LightGray,
                        maxLines = if (content.focusedEpisode != null) 2 else 3,
                        overflow = TextOverflow.Ellipsis,
                    )

                    content.focusedEpisode?.let { focusedEp ->
                        Spacer(modifier = Modifier.height(10.dp))
                        TvText(
                            text = formatFocusedEpisodeHeader(focusedEp),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val epSummary = focusedEp.getSummary().orEmpty()
                        if (epSummary.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            TvText(
                                text = epSummary,
                                fontSize = 14.sp,
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        val videoInfo = info as? VideoContentInfo
                        videoInfo?.let { video ->
                            Button(
                                onClick = { onPlayVideo(video, false) },
                                modifier = Modifier.focusRequester(initialFocusRequester),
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

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {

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
                itemsIndexed(content.seasons) { seasonIndex, season ->
                    val episodes = content.seasonEpisodes[season.getTitle().orEmpty()].orEmpty()
                    Column {
                        TvText(
                            text = season.getTitle().orEmpty(),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        val rowModifier = if (seasonIndex == 0 && info !is VideoContentInfo) {
                            Modifier.focusRestorer(initialFocusRequester)
                        } else {
                            Modifier.focusRestorer()
                        }
                        LazyRow(
                            modifier = rowModifier,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            itemsIndexed(
                                items = episodes,
                                key = { index, ep -> ep.id() ?: index },
                            ) { episodeIndex, episode ->
                                val epModifier = if (seasonIndex == 0 && episodeIndex == 0 && info !is VideoContentInfo) {
                                    Modifier.focusRequester(initialFocusRequester)
                                } else {
                                    Modifier
                                }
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
                                    title = {
                                        TvText(
                                            text = episode.getTitle().orEmpty(),
                                            modifier = Modifier.padding(8.dp),
                                        )
                                    },
                                    border = CardDefaults.border(
                                        focusedBorder = Border(
                                            border = BorderStroke(3.dp, Color.White),
                                            shape = RoundedCornerShape(8.dp),
                                        ),
                                    ),
                                    modifier = epModifier
                                        .width(160.dp)
                                        .height(100.dp)
                                        .onFocusChanged {
                                            if (it.isFocused) onFocusEpisode(episode)
                                        },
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
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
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
                                    title = {
                                        TvText(
                                            text = similarVideo.getTitle().orEmpty(),
                                            modifier = Modifier.padding(8.dp),
                                        )
                                    },
                                    border = CardDefaults.border(
                                        focusedBorder = Border(
                                            border = BorderStroke(3.dp, Color.White),
                                            shape = RoundedCornerShape(8.dp),
                                        ),
                                    ),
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
}

private fun formatFocusedEpisodeHeader(episode: VideoContentInfo): String {
    val seasonPart = if (episode.seasonNumber > 0) "Season ${episode.seasonNumber}" else null
    val epPart = if (episode.episodeNumber > 0) "Episode ${episode.episodeNumber}" else null
    val prefix = listOfNotNull(seasonPart, epPart).joinToString(" • ")
    val title = episode.getTitle().orEmpty()
    return when {
        prefix.isNotBlank() && title.isNotBlank() -> "$prefix — $title"
        prefix.isNotBlank() -> prefix
        else -> title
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
