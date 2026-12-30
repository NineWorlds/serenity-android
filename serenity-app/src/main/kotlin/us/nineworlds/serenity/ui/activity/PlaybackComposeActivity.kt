package us.nineworlds.serenity.ui.activity

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import us.nineworlds.serenity.ui.playback.PlaybackEffect
import us.nineworlds.serenity.ui.playback.PlaybackIntent
import us.nineworlds.serenity.ui.playback.PlaybackScreen
import us.nineworlds.serenity.ui.playback.PlaybackViewModel
import us.nineworlds.serenity.ui.playback.TrackOption

/**
 * Compose host for PlaybackScreen (SPEC-004 Phase 3).
 * Replaces legacy `ExoplayerVideoActivity.kt`.
 */
class PlaybackComposeActivity : ComponentActivity() {

    private val playbackRepository = ServiceLocator.playbackRepository
    private val videoQueue = ServiceLocator.videoQueue

    private val viewModel by lazy {
        PlaybackViewModel(
            playbackRepository = playbackRepository,
            scope = lifecycleScope
        )
    }

    private var player: ExoPlayer? = null

    private val playerListener = object : Player.Listener {
        override fun onTracksChanged(tracks: Tracks) {
            val audioTracks = extractTracks(tracks, C.TRACK_TYPE_AUDIO)
            val subtitleTracks = extractTracks(tracks, C.TRACK_TYPE_TEXT)
            viewModel.processIntent(
                PlaybackIntent.UpdateTracks(
                    audioTracks = audioTracks,
                    subtitleTracks = subtitleTracks
                )
            )
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                viewModel.processIntent(PlaybackIntent.StopPlayback)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val video = videoQueue.poll()
        if (video == null) {
            finish()
            return
        }

        val autoResume = intent.getBooleanExtra("autoResume", false)
        val initialPosition = if (autoResume) {
            video.resumeOffset.toLong().coerceAtLeast(0L)
        } else {
            0L
        }

        val exoPlayer = ExoPlayer.Builder(this).build().also { created ->
            created.addListener(playerListener)
            player = created
        }

        observeEffects(exoPlayer)
        startPositionPolling(exoPlayer)

        if (savedInstanceState == null) {
            startPlayback(exoPlayer, video, initialPosition)
        }

        setContent {
            val state = viewModel.state.collectAsState()
            PlaybackScreen(
                state = state.value,
                onIntent = viewModel::processIntent,
                player = exoPlayer
            )
        }
    }

    private fun observeEffects(exoPlayer: ExoPlayer) {
        viewModel.effect
            .onEach { effect ->
                when (effect) {
                    is PlaybackEffect.SeekPlayerTo -> exoPlayer.seekTo(effect.positionMs)
                    is PlaybackEffect.SetPlayerPlayWhenReady -> exoPlayer.playWhenReady = effect.playWhenReady
                    is PlaybackEffect.ApplyTrackSelection -> applyTrackSelection(exoPlayer, effect)
                    is PlaybackEffect.ShowError -> Toast.makeText(this, effect.message, Toast.LENGTH_LONG).show()
                    is PlaybackEffect.PlaybackEnded -> finish()
                }
            }
            .launchIn(lifecycleScope)
    }

    private fun startPositionPolling(exoPlayer: ExoPlayer) {
        lifecycleScope.launch {
            while (isActive) {
                val duration = exoPlayer.duration.coerceAtLeast(0L)
                val position = exoPlayer.currentPosition.coerceAtLeast(0L)
                if (duration > 0L) {
                    viewModel.processIntent(
                        PlaybackIntent.UpdatePosition(
                            positionMs = position,
                            durationMs = duration
                        )
                    )
                }
                delay(POSITION_POLL_INTERVAL)
            }
        }
    }

    private fun startPlayback(exoPlayer: ExoPlayer, video: us.nineworlds.serenity.core.model.VideoContentInfo, initialPosition: Long) {
        viewModel.processIntent(
            PlaybackIntent.PreparePlayback(
                video = video,
                initialPosition = initialPosition
            )
        )
        val streamUrl = video.directPlayUrl
        if (!streamUrl.isNullOrBlank()) {
            exoPlayer.setMediaItem(MediaItem.fromUri(streamUrl))
            if (initialPosition > 0L) {
                exoPlayer.seekTo(initialPosition)
            }
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }
    }

    override fun onStop() {
        super.onStop()
        player?.playWhenReady = false
    }

    override fun onDestroy() {
        player?.removeListener(playerListener)
        player?.release()
        player = null
        super.onDestroy()
    }

    private fun extractTracks(tracks: Tracks, trackType: Int): List<TrackOption> {
        val options = mutableListOf<TrackOption>()
        tracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type == trackType) {
                for (trackIndex in 0 until group.length) {
                    val format = group.getTrackFormat(trackIndex)
                    options.add(
                        TrackOption(
                            id = format.id ?: "$groupIndex:$trackIndex",
                            language = format.language.orEmpty(),
                            label = format.label ?: format.language.orEmpty(),
                            isSelected = group.isTrackSelected(trackIndex),
                            groupIndex = groupIndex,
                            trackIndex = trackIndex
                        )
                    )
                }
            }
        }
        return options
    }

    private fun applyTrackSelection(exoPlayer: ExoPlayer, effect: PlaybackEffect.ApplyTrackSelection) {
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
        val groups = exoPlayer.currentTracks.groups

        effect.audioTrack?.let { audio ->
            groups.getOrNull(audio.groupIndex)?.let { group ->
                builder.setOverrideForType(
                    TrackSelectionOverride(group.mediaTrackGroup, audio.trackIndex)
                )
            }
        }

        if (effect.subtitleTrack == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            groups.getOrNull(effect.subtitleTrack.groupIndex)?.let { group ->
                builder.setOverrideForType(
                    TrackSelectionOverride(group.mediaTrackGroup, effect.subtitleTrack.trackIndex)
                )
            }
        }

        exoPlayer.trackSelectionParameters = builder.build()
    }

    private companion object {
        val POSITION_POLL_INTERVAL = 1.seconds
    }
}
