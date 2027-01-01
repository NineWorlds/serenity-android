@file:OptIn(UnstableApi::class)

package us.nineworlds.serenity.activity.playback

import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.compose.ContentFrame
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import us.nineworlds.serenity.ui.androidtv.PreviewVideoContentInfo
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
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("playback_root_black_bg"),
    ) {
        when (state) {
            is PlaybackState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    TvLoadingIndicator(color = Color.White)
                }
            }

            is PlaybackState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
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
    val subtitleButtonFocusRequester = remember { FocusRequester() }
    val audioButtonFocusRequester = remember { FocusRequester() }

    LaunchedEffect(state.isHudVisible) {
        if (state.isHudVisible) {
            try {
                playButtonFocusRequester.requestFocus()
            } catch (ignored: Exception) {
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (player != null) {
            val subtitleViewRef = remember { mutableStateOf<SubtitleView?>(null) }

            DisposableEffect(player) {
                val listener = object : Player.Listener {
                    override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
                        subtitleViewRef.value?.setCues(cueGroup.cues)
                    }
                }
                player.addListener(listener)
                subtitleViewRef.value?.setCues(player.currentCues.cues)
                onDispose {
                    player.removeListener(listener)
                    subtitleViewRef.value?.setCues(emptyList())
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                ContentFrame(
                    player = player,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
                AndroidView(
                    factory = { context ->
                        SubtitleView(context).also { view ->
                            subtitleViewRef.value = view
                            view.setCues(player.currentCues.cues)
                        }
                    },
                    update = { view ->
                        subtitleViewRef.value = view
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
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
                    .padding(horizontal = 32.dp, vertical = 24.dp),
            ) {
                // Zone 1: Top Info Bar
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.5f))
                        .padding(16.dp),
                ) {
                    Text(
                        text = formatPlaybackTitle(state.video),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    state.video.getSummary()?.let { summary ->
                        Text(
                            text = summary,
                            fontSize = 14.sp,
                            color = Color.LightGray,
                            maxLines = 3,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }

                // Zone 2: Center 5-Icon Transport Row
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(Color.Black.copy(alpha = 0.4f))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlaybackIconButton(
                        onClick = { onIntent(PlaybackIntent.Previous) },
                        text = "|◄",
                        enabled = state.hasPrevious,
                        modifier = Modifier.testTag("previous_button"),
                    )
                    PlaybackIconButton(
                        onClick = { onIntent(PlaybackIntent.SeekBackward) },
                        text = "◄◄",
                        modifier = Modifier.testTag("seek_back_button"),
                    )
                    PlaybackIconButton(
                        onClick = { onIntent(PlaybackIntent.TogglePlayPause) },
                        text = if (state.isPlaying) "❚❚" else "►",
                        modifier = Modifier
                            .focusRequester(playButtonFocusRequester)
                            .testTag("play_pause_button"),
                    )
                    PlaybackIconButton(
                        onClick = { onIntent(PlaybackIntent.SeekForward) },
                        text = "►►",
                        modifier = Modifier.testTag("seek_forward_button"),
                    )
                    PlaybackIconButton(
                        onClick = { onIntent(PlaybackIntent.Next) },
                        text = "►|",
                        enabled = state.hasNext,
                        modifier = Modifier.testTag("next_button"),
                    )
                }

                // Zone 3: Bottom Controls & Time Row
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                ) {
                    // Inline Time & Scrubber Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = formatTime(state.currentPosition),
                            color = Color.White,
                            fontSize = 14.sp,
                        )
                        PlaybackScrubberBar(
                            positionMs = state.currentPosition,
                            durationMs = state.duration,
                            onIntent = onIntent,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = formatTime(state.duration),
                            color = Color.White,
                            fontSize = 14.sp,
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Bottom-Right Controls Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlaybackIconButton(
                            onClick = { onIntent(PlaybackIntent.ToggleDebugView) },
                            text = "[Debug]",
                            modifier = Modifier.testTag("debug_toggle_button"),
                        )
                        PlaybackIconButton(
                            onClick = { onIntent(PlaybackIntent.ShowSubtitleTrackDialog(true)) },
                            text = "[CC]",
                            modifier = Modifier
                                .focusRequester(subtitleButtonFocusRequester)
                                .testTag("subtitle_track_button"),
                        )
                        PlaybackIconButton(
                            onClick = { onIntent(PlaybackIntent.ShowAudioTrackDialog(true)) },
                            text = "[Audio]",
                            modifier = Modifier
                                .focusRequester(audioButtonFocusRequester)
                                .testTag("audio_track_button"),
                        )
                    }
                }
            }
        }

        if (state.isAudioTrackDialogVisible) {
            CompactTrackPicker(
                title = "Select Audio Track",
                tracks = state.availableAudioTracks,
                selectedTrack = state.selectedAudioTrack,
                onSelectTrack = { onIntent(PlaybackIntent.SelectAudioTrack(it)) },
                onDismiss = { onIntent(PlaybackIntent.ShowAudioTrackDialog(false)) },
                testTagStr = "compact_audio_picker",
                triggerFocusRequester = audioButtonFocusRequester,
            )
        }

        if (state.isSubtitleTrackDialogVisible) {
            CompactTrackPicker(
                title = "Select Subtitle Track",
                tracks = state.availableSubtitleTracks,
                selectedTrack = state.selectedSubtitleTrack,
                onSelectTrack = { onIntent(PlaybackIntent.SelectSubtitleTrack(it)) },
                onDismiss = { onIntent(PlaybackIntent.ShowSubtitleTrackDialog(false)) },
                onClearSelection = { onIntent(PlaybackIntent.SelectSubtitleTrack(null)) },
                testTagStr = "compact_cc_picker",
                triggerFocusRequester = subtitleButtonFocusRequester,
            )
        }

        if (state.isDebugViewVisible) {
            PlaybackDebugOverlay(
                debugInfo = state.debugInfo,
                modifier = Modifier.align(Alignment.TopStart),
            )
        }

        if (state.isBuffering) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("playback_buffering_indicator"),
                contentAlignment = Alignment.Center,
            ) {
                TvLoadingIndicator(color = Color.White)
            }
        }
    }
}

@Composable
fun CompactTrackPicker(
    title: String,
    tracks: List<TrackOption>,
    selectedTrack: TrackOption?,
    onSelectTrack: (TrackOption) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onClearSelection: (() -> Unit)? = null,
    testTagStr: String = "compact_track_picker",
    triggerFocusRequester: FocusRequester? = null,
) {
    val firstItemFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        try {
            firstItemFocusRequester.requestFocus()
        } catch (_: Exception) {
        }
    }

    fun dismissAndRestoreFocus() {
        onDismiss()
        try {
            triggerFocusRequester?.requestFocus()
        } catch (_: Exception) {
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
            .testTag(testTagStr)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && (event.key == Key.Back || event.key == Key.Escape)) {
                    dismissAndRestoreFocus()
                    true
                } else false
            },
        contentAlignment = Alignment.BottomEnd,
    ) {
        Surface(
            modifier = Modifier
                .padding(end = 32.dp, bottom = 80.dp)
                .width(280.dp),
            colors = androidx.tv.material3.SurfaceDefaults.colors(
                containerColor = Color(0xFF1E1E1E),
            ),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
                TrackPickerItemList(
                    tracks = tracks,
                    selectedTrack = selectedTrack,
                    onSelectTrack = onSelectTrack,
                    onClearSelection = onClearSelection,
                    firstItemFocusRequester = firstItemFocusRequester,
                    triggerFocusRequester = triggerFocusRequester,
                )
            }
        }
    }
}

@Composable
fun PlaybackDebugOverlay(
    debugInfo: us.nineworlds.serenity.domain.model.PlaybackDebugInfo,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .padding(16.dp)
            .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
            .padding(8.dp)
            .testTag("playback_debug_overlay"),
    ) {
        Column {
            val playMode = if (debugInfo.isTranscoding) "Transcoding" else "Direct Play"
            Text(
                text = "Mode: $playMode",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            if (debugInfo.videoWidth > 0 && debugInfo.videoHeight > 0) {
                Text(
                    text = "Resolution: ${debugInfo.videoWidth}x${debugInfo.videoHeight}",
                    color = Color.White,
                    fontSize = 12.sp,
                )
            }
            debugInfo.videoCodec?.let { codec ->
                val orig = debugInfo.originalVideoCodec
                val codecStr = if (!orig.isNullOrBlank() && orig != codec) "$orig -> $codec" else codec
                Text(text = "Video Codec: $codecStr", color = Color.White, fontSize = 12.sp)
            }
            debugInfo.audioCodec?.let { codec ->
                val orig = debugInfo.originalAudioCodec
                val codecStr = if (!orig.isNullOrBlank() && orig != codec) "$orig -> $codec" else codec
                Text(text = "Audio Codec: $codecStr", color = Color.White, fontSize = 12.sp)
            }
            if (debugInfo.bitrateKbps > 0) {
                Text(text = "Bitrate: ${debugInfo.bitrateKbps} kbps", color = Color.White, fontSize = 12.sp)
            }
            debugInfo.decoderName?.let { decoder ->
                Text(text = "Decoder: $decoder", color = Color.White, fontSize = 12.sp)
            }
            if (debugInfo.droppedFrames > 0) {
                Text(text = "Dropped Frames: ${debugInfo.droppedFrames}", color = Color.White, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun TrackPickerItemList(
    tracks: List<TrackOption>,
    selectedTrack: TrackOption?,
    onSelectTrack: (TrackOption) -> Unit,
    onClearSelection: (() -> Unit)?,
    firstItemFocusRequester: FocusRequester,
    triggerFocusRequester: FocusRequester?,
) {
    LazyColumn(modifier = Modifier.height(200.dp)) {
        if (onClearSelection != null) {
            item(key = "track_item_off") {
                val isOffSelected = selectedTrack == null
                Button(
                    onClick = {
                        onClearSelection()
                        try { triggerFocusRequester?.requestFocus() } catch (_: Exception) {}
                    },
                    modifier = Modifier
                        .testTag("track_item_off")
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                        .focusRequester(firstItemFocusRequester),
                ) {
                    Text(
                        text = "Off ${if (isOffSelected) "✓" else ""}",
                        fontSize = 14.sp,
                        color = if (isOffSelected) Color.Green else Color.White,
                    )
                }
            }
        }
        items(tracks) { track ->
            val isSelected = selectedTrack?.id == track.id
            val itemModifier = if (onClearSelection == null && tracks.firstOrNull() == track) {
                Modifier
                    .testTag("track_item_${track.id}")
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .focusRequester(firstItemFocusRequester)
            } else {
                Modifier
                    .testTag("track_item_${track.id}")
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
            }
            Button(
                onClick = {
                    onSelectTrack(track)
                    try { triggerFocusRequester?.requestFocus() } catch (_: Exception) {}
                },
                modifier = itemModifier,
            ) {
                Text(
                    text = "${track.label} ${if (isSelected) "✓" else ""}",
                    fontSize = 14.sp,
                    color = if (isSelected) Color.Green else Color.White,
                )
            }
        }
    }
}

@Composable
fun PlaybackScrubberBar(
    positionMs: Long,
    durationMs: Long,
    onIntent: (PlaybackIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isFocused by remember { mutableStateOf(false) }
    val progress = if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val holoBlue = Color(0xFF0099CC)

    Surface(
        onClick = {},
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(4.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = holoBlue.copy(alpha = 0.2f),
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(border = BorderStroke(2.dp, holoBlue), shape = RoundedCornerShape(4.dp))
        ),
        modifier = modifier
            .testTag("playback_scrubber")
            .onFocusChanged { isFocused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && (event.key == Key.DirectionLeft || event.key == Key.DirectionRight)) {
                    val intent = if (event.key == Key.DirectionLeft) PlaybackIntent.SeekBackward else PlaybackIntent.SeekForward
                    onIntent(intent)
                    true
                } else false
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp, horizontal = 4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(Color.DarkGray, RoundedCornerShape(3.dp)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = progress.coerceAtLeast(0.01f))
                    .height(6.dp)
                    .background(if (isFocused) holoBlue else holoBlue.copy(alpha = 0.8f), RoundedCornerShape(3.dp)),
            )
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

private fun formatPlaybackTitle(video: us.nineworlds.serenity.core.model.VideoContentInfo): String {
    val seriesName = video.seriesName
    val title = video.getTitle().orEmpty()
    return if (!seriesName.isNullOrBlank()) {
        "$seriesName\n$title"
    } else {
        title
    }
}

@Composable
private fun PlaybackIconButton(
    onClick: () -> Unit,
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.padding(horizontal = 4.dp),
    ) {
        Text(
            text = text,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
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
                    videoTitle = "Dulcinea",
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

@Preview(name = "PlaybackScreen — Compact Track Picker", device = Devices.TV_1080p)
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

@Preview(name = "PlaybackScreen — Persistent Debug Overlay", device = Devices.TV_1080p)
@Composable
private fun PlaybackScreenDebugOverlayPreview() {
    TvTheme {
        PlaybackScreen(
            state = PlaybackState.Playing(
                video = PreviewVideoContentInfo(videoTitle = "Interstellar"),
                currentPosition = 1_800_000L,
                duration = 10_140_000L,
                isPlaying = true,
                isHudVisible = false,
                isDebugViewVisible = true,
                debugInfo = us.nineworlds.serenity.domain.model.PlaybackDebugInfo(
                    playbackState = "READY",
                    videoCodec = "h264",
                    audioCodec = "aac",
                    videoWidth = 1920,
                    videoHeight = 1080,
                    bitrateKbps = 12000,
                    isTranscoding = false,
                ),
            ),
            onIntent = {},
        )
    }
}

@Preview(name = "PlaybackScreen — Buffering", device = Devices.TV_1080p)
@Composable
private fun PlaybackScreenBufferingPreview() {
    TvTheme {
        PlaybackScreen(
            state = PlaybackState.Playing(
                video = PreviewVideoContentInfo(videoTitle = "Interstellar"),
                currentPosition = 1_800_000L,
                duration = 10_140_000L,
                isPlaying = true,
                isHudVisible = false,
                isBuffering = true,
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
