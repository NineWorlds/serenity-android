@file:Suppress("DataLayerInPresentation")

package us.nineworlds.serenity.activity.playback

import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import java.util.LinkedList
import javax.inject.Inject
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import toothpick.Toothpick
import us.nineworlds.serenity.common.annotations.InjectionConstants
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.data.playback.Media3PlayerProvider
import us.nineworlds.serenity.domain.repository.PlaybackController
import us.nineworlds.serenity.injection.ForVideoQueue

/**
 * Compose host for PlaybackScreen relocated to `activity/playback/` (SPEC-002 Phase 6).
 */
class PlaybackComposeActivity : ComponentActivity() {

    @Inject
    lateinit var viewModelFactory: ViewModelProvider.Factory

    @Inject
    lateinit var playbackController: PlaybackController

    @Inject
    @field:ForVideoQueue
    lateinit var videoQueue: LinkedList<VideoContentInfo>

    private val viewModel: PlaybackViewModel by viewModels { viewModelFactory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Toothpick.inject(this, Toothpick.openScope(InjectionConstants.APPLICATION_SCOPE))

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

        observeEffects()
        observeController()

        if (savedInstanceState == null) {
            viewModel.processIntent(
                PlaybackIntent.PreparePlayback(
                    video = video,
                    initialPosition = initialPosition
                )
            )
            val streamUrl = video.directPlayUrl
            if (!streamUrl.isNullOrBlank()) {
                playbackController.prepare(streamUrl, initialPosition)
            }
        }

        setContent {
            val state = viewModel.state.collectAsState()
            val playerProvider = playbackController.surfaceHandle as? Media3PlayerProvider
            val player = playerProvider?.player?.collectAsState()?.value
            PlaybackScreen(
                state = state.value,
                onIntent = viewModel::processIntent,
                player = player
            )
        }
    }

    private fun observeEffects() {
        viewModel.effect
            .onEach { effect ->
                when (effect) {
                    is PlaybackEffect.SeekPlayerTo -> playbackController.seekTo(effect.positionMs)

                    is PlaybackEffect.SetPlayerPlayWhenReady -> {
                        if (effect.playWhenReady) {
                            playbackController.play()
                        } else {
                            playbackController.pause()
                        }
                    }

                    is PlaybackEffect.ApplyTrackSelection -> {
                        effect.audioTrack?.let { playbackController.selectAudioTrack(it) }
                        playbackController.selectSubtitleTrack(effect.subtitleTrack)
                    }

                    is PlaybackEffect.ShowError -> {
                        Toast.makeText(this, effect.message, Toast.LENGTH_LONG).show()
                    }

                    is PlaybackEffect.PlaybackEnded -> finish()
                }
            }
            .launchIn(lifecycleScope)
    }

    private fun observeController() {
        playbackController.position
            .onEach { pos ->
                if (pos.durationMs > 0L || pos.currentPositionMs > 0L) {
                    viewModel.processIntent(
                        PlaybackIntent.UpdatePosition(
                            positionMs = pos.currentPositionMs,
                            durationMs = pos.durationMs
                        )
                    )
                }
            }
            .launchIn(lifecycleScope)

        playbackController.tracks
            .onEach { tracks ->
                if (tracks.audioTracks.isNotEmpty() || tracks.subtitleTracks.isNotEmpty()) {
                    viewModel.processIntent(
                        PlaybackIntent.UpdateTracks(
                            audioTracks = tracks.audioTracks,
                            subtitleTracks = tracks.subtitleTracks
                        )
                    )
                }
            }
            .launchIn(lifecycleScope)

        playbackController.completed
            .onEach { viewModel.processIntent(PlaybackIntent.StopPlayback) }
            .launchIn(lifecycleScope)

        playbackController.errors
            .onEach { message ->
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
            .launchIn(lifecycleScope)
    }

    @Suppress("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val playing = viewModel.state.value as? PlaybackState.Playing
            if (playing != null) {
                if (!playing.isHudVisible && event.keyCode in HUD_REVEAL_KEYS) {
                    viewModel.processIntent(PlaybackIntent.ToggleHud(visible = true))
                    return true
                }
                if (playing.isHudVisible) {
                    if (event.keyCode == KeyEvent.KEYCODE_BACK &&
                        !playing.isAudioTrackDialogVisible &&
                        !playing.isSubtitleTrackDialogVisible
                    ) {
                        viewModel.processIntent(PlaybackIntent.ToggleHud(visible = false))
                        return true
                    }
                    if (event.keyCode in HUD_RESET_KEYS) {
                        viewModel.processIntent(PlaybackIntent.ToggleHud(visible = true))
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStop() {
        super.onStop()
        playbackController.pause()
    }

    override fun onDestroy() {
        playbackController.release()
        super.onDestroy()
    }

    private companion object {
        val HUD_REVEAL_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE,
            KeyEvent.KEYCODE_INFO,
            KeyEvent.KEYCODE_MENU
        )
        val HUD_RESET_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT
        )
    }
}
