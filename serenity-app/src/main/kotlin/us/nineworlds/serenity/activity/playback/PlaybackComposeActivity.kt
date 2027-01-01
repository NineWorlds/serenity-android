@file:Suppress("DataLayerInPresentation")

package us.nineworlds.serenity.activity.playback

import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import javax.inject.Inject
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import toothpick.Toothpick
import us.nineworlds.serenity.common.annotations.InjectionConstants
import us.nineworlds.serenity.data.playback.Media3PlayerProvider
import us.nineworlds.serenity.ui.theme.TvTheme

/**
 * Compose host for PlaybackScreen relocated to `activity/playback/` (SPEC-002 Phase 6 / SPEC-003 Phase 7).
 */
class PlaybackComposeActivity : ComponentActivity() {

    @Inject
    lateinit var viewModelFactory: ViewModelProvider.Factory

    private val viewModel: PlaybackViewModel by viewModels { viewModelFactory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Toothpick.inject(this, Toothpick.openScope(InjectionConstants.APPLICATION_SCOPE))

        val autoResume = intent.getBooleanExtra(EXTRA_AUTO_RESUME, false)

        observeState()
        observeEffects()
        registerBackPressHandler()

        window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))

        if (savedInstanceState == null) {
            viewModel.startFromQueue(autoResume = autoResume)
        }

        setContent {
            val state = viewModel.state.collectAsState()
            val playerProvider = viewModel.surfaceHandle as? Media3PlayerProvider
            val player = playerProvider?.player?.collectAsState()?.value
            TvTheme {
                PlaybackScreen(
                    state = state.value,
                    onIntent = viewModel::processIntent,
                    player = player
                )
            }
        }
    }

    private fun observeState() {
        viewModel.state
            .onEach { state ->
                val keepScreenOn = (state as? PlaybackState.Playing)?.isPlaying == true
                if (keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
            .launchIn(lifecycleScope)
    }

    private fun observeEffects() {
        viewModel.effect
            .onEach { effect ->
                when (effect) {
                    is PlaybackEffect.ShowError -> {
                        Toast.makeText(this, effect.message, Toast.LENGTH_LONG).show()
                    }

                    is PlaybackEffect.PlaybackEnded -> {
                        val positionMs = (viewModel.state.value as? PlaybackState.Playing)?.currentPosition ?: 0L
                        finishWithPlaybackResult(positionMs)
                    }
                }
            }
            .launchIn(lifecycleScope)
    }

    private fun registerBackPressHandler() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    val playing = viewModel.state.value as? PlaybackState.Playing
                    when {
                        playing == null -> finishWithPlaybackResult(0L)

                        playing.isAudioTrackDialogVisible -> {
                            viewModel.processIntent(PlaybackIntent.ShowAudioTrackDialog(false))
                        }

                        playing.isSubtitleTrackDialogVisible -> {
                            viewModel.processIntent(PlaybackIntent.ShowSubtitleTrackDialog(false))
                        }

                        playing.isHudVisible -> {
                            viewModel.processIntent(PlaybackIntent.ToggleHud(visible = false))
                        }

                        else -> {
                            viewModel.processIntent(PlaybackIntent.StopPlayback)
                        }
                    }
                }
            }
        )
    }

    private fun finishWithPlaybackResult(positionMs: Long) {
        setResult(RESULT_OK, Intent().putExtra(EXTRA_POSITION, positionMs))
        finish()
    }

    override fun onStart() {
        super.onStart()
        viewModel.processIntent(PlaybackIntent.OnForegrounded)
    }

    override fun onStop() {
        super.onStop()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (!isFinishing && !isChangingConfigurations) {
            viewModel.processIntent(PlaybackIntent.OnBackgrounded)
        }
    }

    @Suppress("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val playing = viewModel.state.value as? PlaybackState.Playing
            if (playing != null && handleKeyDown(event.keyCode, playing)) {
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun handleKeyDown(keyCode: Int, playing: PlaybackState.Playing): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_SPACE,
            KeyEvent.KEYCODE_P -> {
                viewModel.processIntent(PlaybackIntent.TogglePlayPause)
                return true
            }

            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                if (!playing.isPlaying) {
                    viewModel.processIntent(PlaybackIntent.TogglePlayPause)
                }
                return true
            }

            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                if (playing.isPlaying) {
                    viewModel.processIntent(PlaybackIntent.TogglePlayPause)
                }
                return true
            }

            KeyEvent.KEYCODE_BUTTON_A -> {
                if (!playing.isHudVisible &&
                    !playing.isAudioTrackDialogVisible &&
                    !playing.isSubtitleTrackDialogVisible
                ) {
                    viewModel.processIntent(PlaybackIntent.TogglePlayPause)
                    return true
                }
                return false
            }

            KeyEvent.KEYCODE_MEDIA_REWIND -> {
                viewModel.processIntent(PlaybackIntent.SeekBackward)
                return true
            }

            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                viewModel.processIntent(PlaybackIntent.SeekForward)
                return true
            }

            KeyEvent.KEYCODE_MEDIA_NEXT -> {
                viewModel.processIntent(PlaybackIntent.Next)
                return true
            }

            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                viewModel.processIntent(PlaybackIntent.Previous)
                return true
            }

            KeyEvent.KEYCODE_MEDIA_STOP -> {
                viewModel.processIntent(PlaybackIntent.StopPlayback)
                return true
            }

            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> {
                viewModel.processIntent(PlaybackIntent.SeekToPercentage(keyCode - KeyEvent.KEYCODE_0))
                return true
            }

            KeyEvent.KEYCODE_INFO,
            KeyEvent.KEYCODE_I,
            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_BUTTON_Y -> {
                viewModel.processIntent(PlaybackIntent.ToggleHud(visible = true))
                return true
            }
        }

        if (!playing.isHudVisible && keyCode in DPAD_HUD_REVEAL_KEYS) {
            viewModel.processIntent(PlaybackIntent.ToggleHud(visible = true))
            return true
        }
        if (playing.isHudVisible && keyCode in HUD_RESET_KEYS) {
            viewModel.processIntent(PlaybackIntent.ToggleHud(visible = true))
        }
        return false
    }

    private companion object {
        const val EXTRA_AUTO_RESUME = "autoResume"
        const val EXTRA_POSITION = "position"

        val DPAD_HUD_REVEAL_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT
        )
        val HUD_RESET_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT
        )
    }
}
