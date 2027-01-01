package us.nineworlds.serenity.data.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.test.core.app.ApplicationProvider
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.mockk
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import toothpick.Toothpick
import us.nineworlds.serenity.domain.model.TrackOption
import us.nineworlds.serenity.domain.repository.DeviceCodecCapabilityResolver

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
class ExoPlayerPlaybackControllerMedia3Test {

    private val codecCapabilityResolver: DeviceCodecCapabilityResolver = mockk()

    @After
    fun tearDown() {
        clearAllMocks()
        Toothpick.reset()
    }

    @Test
    fun `buildTrackSelector configures preferred audio mime types and offload when tunneling is disabled`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val selector = ExoPlayerPlaybackController.buildTrackSelector(
            context = context,
            preferredAudioMimeTypes = listOf("audio/eac3", "audio/mp4a-latm"),
            tunnelingEnabled = false
        )

        assertThat(selector.parameters.tunnelingEnabled).isFalse()
        assertThat(selector.parameters.audioOffloadPreferences.audioOffloadMode)
            .isEqualTo(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED)
        assertThat(selector.parameters.preferredAudioMimeTypes)
            .containsExactly("audio/eac3", "audio/mp4a-latm")
    }

    @Test
    fun `buildTrackSelector disables audio offload when tunneling is enabled`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val selector = ExoPlayerPlaybackController.buildTrackSelector(
            context = context,
            preferredAudioMimeTypes = emptyList(),
            tunnelingEnabled = true
        )

        assertThat(selector.parameters.tunnelingEnabled).isTrue()
        assertThat(selector.parameters.audioOffloadPreferences.audioOffloadMode)
            .isEqualTo(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED)
    }

    @Test
    fun `inject constructor prepares and releases real Media3 ExoPlayer and delegates track selection`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dataSourceFactory: DataSource.Factory = DefaultDataSource.Factory(context)
        every { codecCapabilityResolver.preferredAudioMimeTypes() } returns listOf("audio/mp4a-latm")

        val controller = ExoPlayerPlaybackController(
            context = context,
            dataSourceFactory = dataSourceFactory,
            codecCapabilityResolver = codecCapabilityResolver
        )
        val provider = controller.surfaceHandle as Media3PlayerProvider

        controller.prepare("https://example.com/Videos/42/stream.mkv", 5_000L)

        val player = provider.player.value
        assertThat(player).isNotNull()

        controller.selectSubtitleTrack(null)
        assertThat(player!!.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)).isTrue()

        controller.selectSubtitleTrack(TrackOption(id = "sub-0", groupIndex = 0, trackIndex = 0))
        controller.selectAudioTrack(TrackOption(id = "aud-0", groupIndex = 0, trackIndex = 0))
        controller.play()
        controller.pause()
        controller.seekTo(10_000L)
        controller.stop()
        controller.release()

        assertThat(provider.player.value).isNull()
    }

    @Test
    fun `buildDefaultMedia3Player with tunneling enabled supports disableTunneling fallback`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dataSourceFactory: DataSource.Factory = DefaultDataSource.Factory(context)

        val managed = ExoPlayerPlaybackController.buildDefaultMedia3Player(
            context = context,
            dataSourceFactory = dataSourceFactory,
            preferredAudioMimeTypes = listOf("audio/mp4a-latm"),
            tunnelingEnabled = true
        )

        managed.disableTunneling()
        managed.prepareStream("https://example.com/Videos/42/stream.mkv", 0L)
        managed.player.release()
    }
}
