package us.nineworlds.serenity.activity.playback

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Button
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import us.nineworlds.serenity.ui.androidtv.PreviewVideoContentInfo
import us.nineworlds.serenity.ui.androidtv.TvLinearProgressBar
import us.nineworlds.serenity.ui.androidtv.TvLoadingIndicator
import us.nineworlds.serenity.ui.theme.TvTheme

/**
 * Task 3.3 — Compose TV PlaybackScreen (§4.2#5) with Media3 PlayerSurface,
 * D-pad transport controls and Audio/Subtitle track selection modals.
 */
@Composable
fun PlaybackScreen(
    state: PlaybackState,
    onIntent: (PlaybackIntent) -> Unit,
    modifier: Modifier = Modifier,
    player: Player? = null,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
    ) {
        when (state) {
            is PlaybackState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    TvLoadingIndicator(color = Color.White)
                }
            }

            is PlaybackState.Error -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = state.message,
                            color = Color.Red,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { onIntent(PlaybackIntent.Retry) },
                            modifier = Modifier.testTag("retry_button"),
                        ) {
                            Text(text = "Retry")
                        }
                    }
                }
            }

            is PlaybackState.Playing -> {
                PlayingContent(
                    state = state,
                    onIntent = onIntent,
                    player = player,
                )
            }
        }
    }
}

@Composable
private fun PlayingContent(
    state: PlaybackState.Playing,
    onIntent: (PlaybackIntent) -> Unit,
    player: Player?,
) {
    val playButtonFocusRequester = remember { FocusRequester() }

    LaunchedEffect(state.isHudVisible) {
        if (state.isHudVisible) {
            try {
                playButtonFocusRequester.requestFocus()
            } catch (ignored: Exception) {
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (player != null) {
            AndroidView(
                factory = { context ->
                    PlayerView(context).apply {
                        useController = false
                        this.player = player
                    }
                },
                update = { view ->
                    view.player = player
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            )
        }

        AnimatedVisibility(
            visible = state.isHudVisible,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(24.dp),
            ) {
                // Top Info Bar
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth(),
                ) {
                    Text(
                        text = state.video.getTitle().orEmpty(),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    state.video.getSummary()?.let { summary ->
                        Text(
                            text = summary,
                            fontSize = 16.sp,
                            color = Color.LightGray,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }

                // Bottom Transport Controls
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                ) {
                    // Progress Bar
                    val progress = if (state.duration > 0) {
                        (state.currentPosition.toFloat() / state.duration.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    TvLinearProgressBar(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        color = Color.Red,
                        trackColor = Color.DarkGray,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = formatTime(state.currentPosition),
                            color = Color.White,
                            fontSize = 14.sp,
                        )
                        Text(
                            text = formatTime(state.duration),
                            color = Color.White,
                            fontSize = 14.sp,
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Buttons Row
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Button(
                            onClick = { onIntent(PlaybackIntent.SeekBy(-10000L)) },
                            modifier = Modifier
                                .testTag("seek_back_button")
                                .padding(horizontal = 8.dp),
                        ) {
                            Text(text = "-10s")
                        }

                        Button(
                            onClick = { onIntent(PlaybackIntent.TogglePlayPause) },
                            modifier = Modifier
                                .focusRequester(playButtonFocusRequester)
                                .testTag("play_pause_button")
                                .padding(horizontal = 8.dp),
                        ) {
                            Text(text = if (state.isPlaying) "Pause" else "Play")
                        }

                        Button(
                            onClick = { onIntent(PlaybackIntent.SeekBy(30000L)) },
                            modifier = Modifier
                                .testTag("seek_forward_button")
                                .padding(horizontal = 8.dp),
                        ) {
                            Text(text = "+30s")
                        }

                        Button(
                            onClick = { onIntent(PlaybackIntent.ShowAudioTrackDialog(true)) },
                            modifier = Modifier
                                .testTag("audio_track_button")
                                .padding(horizontal = 8.dp),
                        ) {
                            Text(
                                text = state.selectedAudioTrack?.label?.ifEmpty { "Audio" } ?: "Audio",
                            )
                        }

                        Button(
                            onClick = { onIntent(PlaybackIntent.ShowSubtitleTrackDialog(true)) },
                            modifier = Modifier
                                .testTag("subtitle_track_button")
                                .padding(horizontal = 8.dp),
                        ) {
                            Text(
                                text = state.selectedSubtitleTrack?.label?.ifEmpty { "Subtitles" } ?: "Subtitles: Off",
                            )
                        }
                    }
                }
            }
        }

        if (state.isAudioTrackDialogVisible) {
            TrackSelectionModal(
                title = "Select Audio Track",
                tracks = state.availableAudioTracks,
                selectedTrack = state.selectedAudioTrack,
                onSelectTrack = { onIntent(PlaybackIntent.SelectAudioTrack(it)) },
                onDismiss = { onIntent(PlaybackIntent.ShowAudioTrackDialog(false)) },
            )
        }

        if (state.isSubtitleTrackDialogVisible) {
            TrackSelectionModal(
                title = "Select Subtitle Track",
                tracks = state.availableSubtitleTracks,
                selectedTrack = state.selectedSubtitleTrack,
                onSelectTrack = { onIntent(PlaybackIntent.SelectSubtitleTrack(it)) },
                onDismiss = { onIntent(PlaybackIntent.ShowSubtitleTrackDialog(false)) },
                onClearSelection = { onIntent(PlaybackIntent.SelectSubtitleTrack(null)) },
            )
        }
    }
}

@Composable
fun TrackSelectionModal(
    title: String,
    tracks: List<TrackOption>,
    selectedTrack: TrackOption?,
    onSelectTrack: (TrackOption) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onClearSelection: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.8f)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .width(400.dp)
                .padding(24.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
                LazyColumn(modifier = Modifier.height(250.dp)) {
                    if (onClearSelection != null) {
                        item(key = "track_item_off") {
                            val isOffSelected = selectedTrack == null
                            Button(
                                onClick = onClearSelection,
                                modifier = Modifier
                                    .testTag("track_item_off")
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                            ) {
                                Text(
                                    text = "Off ${if (isOffSelected) "✓" else ""}",
                                    color = if (isOffSelected) Color.Green else Color.White,
                                )
                            }
                        }
                    }
                    items(tracks) { track ->
                        val isSelected = selectedTrack?.id == track.id
                        Button(
                            onClick = { onSelectTrack(track) },
                            modifier = Modifier
                                .testTag("track_item_${track.id}")
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                        ) {
                            Text(
                                text = "${track.label} ${if (isSelected) "✓" else ""}",
                                color = if (isSelected) Color.Green else Color.White,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .testTag("close_modal_button")
                        .align(Alignment.End),
                ) {
                    Text(text = "Close")
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3600
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}

@Preview(name = "PlaybackScreen — Playing HUD", device = Devices.TV_1080p)
@Composable
private fun PlaybackScreenPlayingPreview() {
    val audioTracks = listOf(
        TrackOption(id = "a1", language = "en", label = "English 5.1 (AC3)", isSelected = true),
        TrackOption(id = "a2", language = "es", label = "Spanish Stereo"),
    )
    val subtitleTracks = listOf(
        TrackOption(id = "s1", language = "en", label = "English (SDH)", isSelected = true),
    )
    TvTheme {
        PlaybackScreen(
            state = PlaybackState.Playing(
                video = PreviewVideoContentInfo(
                    videoTitle = "Interstellar",
                    videoSummary = "A team of explorers travel through a wormhole in space in an attempt to ensure humanity's survival.",
                ),
                currentPosition = 3_420_000L,
                duration = 10_140_000L,
                isPlaying = true,
                isHudVisible = true,
                availableAudioTracks = audioTracks,
                selectedAudioTrack = audioTracks.first(),
                availableSubtitleTracks = subtitleTracks,
                selectedSubtitleTrack = subtitleTracks.first(),
            ),
            onIntent = {},
        )
    }
}

@Preview(name = "PlaybackScreen — Audio Track Modal", device = Devices.TV_1080p)
@Composable
private fun PlaybackScreenTrackDialogPreview() {
    val audioTracks = listOf(
        TrackOption(id = "a1", language = "en", label = "English 5.1 (AC3)", isSelected = true),
        TrackOption(id = "a2", language = "en", label = "English Commentary"),
        TrackOption(id = "a3", language = "fr", label = "French 5.1"),
    )
    TvTheme {
        PlaybackScreen(
            state = PlaybackState.Playing(
                video = PreviewVideoContentInfo(videoTitle = "Interstellar"),
                currentPosition = 1_800_000L,
                duration = 10_140_000L,
                isPlaying = false,
                isHudVisible = true,
                availableAudioTracks = audioTracks,
                selectedAudioTrack = audioTracks.first(),
                isAudioTrackDialogVisible = true,
            ),
            onIntent = {},
        )
    }
}

@Preview(name = "PlaybackScreen — Error", device = Devices.TV_1080p)
@Composable
private fun PlaybackScreenErrorPreview() {
    TvTheme {
        PlaybackScreen(
            state = PlaybackState.Error("Unable to connect to media stream"),
            onIntent = {},
        )
    }
}

@Preview(name = "PlaybackScreen — Loading", device = Devices.TV_1080p)
@Composable
private fun PlaybackScreenLoadingPreview() {
    TvTheme {
        PlaybackScreen(
            state = PlaybackState.Loading,
            onIntent = {},
        )
    }
}
