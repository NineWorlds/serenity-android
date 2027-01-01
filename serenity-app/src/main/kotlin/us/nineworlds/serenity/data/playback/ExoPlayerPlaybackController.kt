package us.nineworlds.serenity.data.playback

import android.content.Context
import android.media.AudioManager
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.text.TextRenderer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import us.nineworlds.serenity.android.injection.ApplicationContext
import us.nineworlds.serenity.domain.model.PlaybackDebugInfo
import us.nineworlds.serenity.domain.model.TrackOption
import us.nineworlds.serenity.domain.repository.DeviceCodecCapabilityResolver
import us.nineworlds.serenity.domain.repository.PlaybackController
import us.nineworlds.serenity.domain.repository.PlaybackPosition
import us.nineworlds.serenity.domain.repository.PlaybackSurfaceHandle
import us.nineworlds.serenity.domain.repository.PlaybackTracks

internal data class ManagedMedia3Player(
    val player: Player,
    val disableTunneling: () -> Unit,
    val prepareStream: (streamUrl: String, initialPositionMs: Long) -> Unit,
    val selectAudioTrack: (groupIndex: Int, trackIndex: Int) -> Unit = { _, _ -> },
    val selectSubtitleTrack: (groupIndex: Int?, trackIndex: Int?) -> Unit = { _, _ -> }
)

class ExoPlayerPlaybackController internal constructor(
    private val playerFactory: (
        preferredAudioMimeTypes: List<String>,
        tunnelingEnabled: Boolean
    ) -> ManagedMedia3Player,
    private val codecCapabilityResolver: DeviceCodecCapabilityResolver,
    private val tunnelingEnabledByDefault: Boolean = false,
    pollingDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate
) : PlaybackController {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        dataSourceFactory: DataSource.Factory,
        codecCapabilityResolver: DeviceCodecCapabilityResolver
    ) : this(
        playerFactory = { preferredAudioMimeTypes, tunnelingEnabled ->
            buildDefaultMedia3Player(
                context = context,
                dataSourceFactory = dataSourceFactory,
                preferredAudioMimeTypes = preferredAudioMimeTypes,
                tunnelingEnabled = tunnelingEnabled
            )
        },
        codecCapabilityResolver = codecCapabilityResolver,
        tunnelingEnabledByDefault = false
    )

    private val _player = MutableStateFlow<Player?>(null)
    private val _position = MutableStateFlow(PlaybackPosition())
    private val _tracks = MutableStateFlow(PlaybackTracks())
    private val _isBuffering = MutableStateFlow(false)
    private val _debugInfo = MutableStateFlow(PlaybackDebugInfo())
    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 8)
    private val _completed = MutableSharedFlow<Unit>(extraBufferCapacity = 4)

    override val surfaceHandle: PlaybackSurfaceHandle = object : Media3PlayerProvider {
        override val player: StateFlow<Player?> = _player.asStateFlow()
    }
    override val position: StateFlow<PlaybackPosition> = _position.asStateFlow()
    override val tracks: StateFlow<PlaybackTracks> = _tracks.asStateFlow()
    override val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()
    override val debugInfo: StateFlow<PlaybackDebugInfo> = _debugInfo.asStateFlow()
    override val errors: Flow<String> = _errors.asSharedFlow()
    override val completed: Flow<Unit> = _completed.asSharedFlow()

    private var managedPlayer: ManagedMedia3Player? = null
    private var currentStreamUrl: String? = null
    private var tunnelingEnabled: Boolean = tunnelingEnabledByDefault
    private val pollingScope = CoroutineScope(SupervisorJob() + pollingDispatcher)
    private var pollingJob: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            val isTunnelingRecoverable =
                error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED
            val active = managedPlayer
            val streamUrl = currentStreamUrl
            if (tunnelingEnabled && isTunnelingRecoverable && active != null && streamUrl != null) {
                tunnelingEnabled = false
                val resumePositionMs = active.player.currentPosition.coerceAtLeast(0L)
                active.disableTunneling()
                _debugInfo.value = _debugInfo.value.copy(tunnelingEnabled = false)
                active.prepareStream(streamUrl, resumePositionMs)
                return
            }
            _isBuffering.value = false
            _errors.tryEmit(error.message ?: error.errorCodeName)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _isBuffering.value = playbackState == Player.STATE_BUFFERING
            _debugInfo.value = _debugInfo.value.copy(playbackState = mapPlaybackState(playbackState))
            if (playbackState == Player.STATE_ENDED) {
                _completed.tryEmit(Unit)
            }
        }

        @OptIn(UnstableApi::class)
        override fun onTracksChanged(tracks: Tracks) {
            val audioTracks = mutableListOf<TrackOption>()
            val subtitleTracks = mutableListOf<TrackOption>()
            var videoCodec: String? = null
            var audioCodec: String? = null
            var videoWidth = 0
            var videoHeight = 0
            var bitrateKbps = 0

            tracks.groups.forEachIndexed { groupIndex, group ->
                when (group.type) {
                    C.TRACK_TYPE_VIDEO -> {
                        for (trackIndex in 0 until group.length) {
                            if (group.isTrackSelected(trackIndex)) {
                                val format = group.getTrackFormat(trackIndex)
                                videoCodec = format.sampleMimeType
                                videoWidth = format.width.coerceAtLeast(0)
                                videoHeight = format.height.coerceAtLeast(0)
                                bitrateKbps = if (format.bitrate > 0) format.bitrate / 1000 else 0
                            }
                        }
                    }

                    C.TRACK_TYPE_AUDIO -> {
                        for (trackIndex in 0 until group.length) {
                            val format = group.getTrackFormat(trackIndex)
                            val selected = group.isTrackSelected(trackIndex)
                            if (selected) {
                                audioCodec = format.sampleMimeType
                            }
                            audioTracks.add(
                                TrackOption(
                                    id = format.id ?: "audio_${groupIndex}_$trackIndex",
                                    language = format.language.orEmpty(),
                                    label = format.label.orEmpty(),
                                    isSelected = selected,
                                    groupIndex = groupIndex,
                                    trackIndex = trackIndex
                                )
                            )
                        }
                    }

                    C.TRACK_TYPE_TEXT -> {
                        for (trackIndex in 0 until group.length) {
                            val format = group.getTrackFormat(trackIndex)
                            subtitleTracks.add(
                                TrackOption(
                                    id = format.id ?: "text_${groupIndex}_$trackIndex",
                                    language = format.language.orEmpty(),
                                    label = format.label.orEmpty(),
                                    isSelected = group.isTrackSelected(trackIndex),
                                    groupIndex = groupIndex,
                                    trackIndex = trackIndex
                                )
                            )
                        }
                    }
                }
            }

            _tracks.value = PlaybackTracks(
                audioTracks = audioTracks,
                subtitleTracks = subtitleTracks
            )
            _debugInfo.value = _debugInfo.value.copy(
                videoCodec = videoCodec,
                audioCodec = audioCodec,
                videoWidth = videoWidth,
                videoHeight = videoHeight,
                bitrateKbps = bitrateKbps,
                tunnelingEnabled = tunnelingEnabled
            )
        }
    }

    private fun mapPlaybackState(playbackState: Int): String = when (playbackState) {
        Player.STATE_IDLE -> "IDLE"
        Player.STATE_BUFFERING -> "BUFFERING"
        Player.STATE_READY -> "READY"
        Player.STATE_ENDED -> "ENDED"
        else -> "UNKNOWN"
    }

    override fun prepare(streamUrl: String, initialPositionMs: Long) {
        release()
        currentStreamUrl = streamUrl
        tunnelingEnabled = tunnelingEnabledByDefault
        val preferredAudioMimeTypes = codecCapabilityResolver.preferredAudioMimeTypes()
        val created = playerFactory(preferredAudioMimeTypes, tunnelingEnabled)
        managedPlayer = created
        created.player.addListener(playerListener)
        _player.value = created.player
        created.prepareStream(streamUrl, initialPositionMs)
        startPositionPolling()
    }

    private fun startPositionPolling() {
        pollingJob?.cancel()
        pollingJob = pollingScope.launch {
            while (isActive) {
                val activePlayer = managedPlayer?.player ?: break
                val currentPos = activePlayer.currentPosition.coerceAtLeast(0L)
                val duration = activePlayer.duration.coerceAtLeast(0L)
                _position.value = PlaybackPosition(
                    currentPositionMs = currentPos,
                    durationMs = duration
                )
                delay(POSITION_POLL_INTERVAL)
            }
        }
    }

    override fun play() {
        managedPlayer?.player?.play()
    }

    override fun pause() {
        managedPlayer?.player?.pause()
    }

    override fun seekTo(positionMs: Long) {
        managedPlayer?.player?.seekTo(positionMs.coerceAtLeast(0L))
    }

    override fun selectAudioTrack(track: TrackOption) {
        managedPlayer?.selectAudioTrack?.invoke(track.groupIndex, track.trackIndex)
    }

    override fun selectSubtitleTrack(track: TrackOption?) {
        managedPlayer?.selectSubtitleTrack?.invoke(track?.groupIndex, track?.trackIndex)
    }

    override fun stop() {
        managedPlayer?.player?.stop()
    }

    override fun release() {
        pollingJob?.cancel()
        pollingJob = null
        val active = managedPlayer ?: return
        managedPlayer = null
        active.player.removeListener(playerListener)
        active.player.release()
        _player.value = null
    }

    companion object {
        private val POSITION_POLL_INTERVAL = 1.seconds
        private const val MIN_BUFFER_MS = 30_000
        private const val MAX_BUFFER_MS = 60_000
        private const val BUFFER_FOR_PLAYBACK_MS = 5_000
        private const val BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 10_000
        private const val TARGET_BUFFER_BYTES = 64 * 1024 * 1024

        @OptIn(UnstableApi::class)
        internal fun buildTrackSelector(context: Context, preferredAudioMimeTypes: List<String>, tunnelingEnabled: Boolean): DefaultTrackSelector = DefaultTrackSelector(context).apply {
            val offloadMode = if (tunnelingEnabled) {
                TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
            } else {
                TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
            }
            val offloadPreferences = TrackSelectionParameters.AudioOffloadPreferences.Builder()
                .setAudioOffloadMode(offloadMode)
                .setIsSpeedChangeSupportRequired(false)
                .setIsGaplessSupportRequired(false)
                .build()
            val paramsBuilder = buildUponParameters()
                .setTunnelingEnabled(tunnelingEnabled)
                .setAudioOffloadPreferences(offloadPreferences)
                .setAllowAudioMixedDecoderSupportAdaptiveness(true)
                .setAllowAudioMixedSampleRateAdaptiveness(true)
                .setConstrainAudioChannelCountToDeviceCapabilities(true)
            if (preferredAudioMimeTypes.isNotEmpty()) {
                paramsBuilder.setPreferredAudioMimeTypes(*preferredAudioMimeTypes.toTypedArray())
            }
            setParameters(paramsBuilder.build())
        }

        @OptIn(UnstableApi::class, ExperimentalApi::class)
        internal fun buildRenderersFactory(context: Context): DefaultRenderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildTextRenderers(context: Context, output: TextOutput, outputLooper: Looper, extensionRendererMode: Int, out: ArrayList<Renderer>) {
                val textRenderer = TextRenderer(output, outputLooper)
                textRenderer.experimentalSetLegacyDecodingEnabled(true)
                out.add(textRenderer)
            }
        }.setEnableDecoderFallback(true)

        @OptIn(UnstableApi::class)
        internal fun buildDefaultMedia3Player(context: Context, dataSourceFactory: DataSource.Factory, preferredAudioMimeTypes: List<String>, tunnelingEnabled: Boolean): ManagedMedia3Player {
            val renderersFactory = buildRenderersFactory(context)
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    MIN_BUFFER_MS,
                    MAX_BUFFER_MS,
                    BUFFER_FOR_PLAYBACK_MS,
                    BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS
                )
                .setTargetBufferBytes(TARGET_BUFFER_BYTES)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()
            val trackSelector = buildTrackSelector(context, preferredAudioMimeTypes, tunnelingEnabled)

            val exoPlayer = ExoPlayer.Builder(context, renderersFactory)
                .setTrackSelector(trackSelector)
                .setLoadControl(loadControl)
                .setAudioAttributes(audioAttributes, true)
                .setUsePlatformDiagnostics(false)
                .build()

            if (tunnelingEnabled) {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                val audioSessionId = audioManager?.generateAudioSessionId() ?: C.AUDIO_SESSION_ID_UNSET
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != AudioManager.ERROR) {
                    exoPlayer.audioSessionId = audioSessionId
                }
            }

            val extractorsFactory = DefaultExtractorsFactory()
                .setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS)
                .setSubtitleParserFactory(SubtitleParser.Factory.UNSUPPORTED)
            val mediaSourceFactory = ProgressiveMediaSource.Factory(
                dataSourceFactory,
                extractorsFactory
            ).experimentalParseSubtitlesDuringExtraction(false)

            return ManagedMedia3Player(
                player = exoPlayer,
                disableTunneling = {
                    val offloadPreferences = TrackSelectionParameters.AudioOffloadPreferences.Builder()
                        .setAudioOffloadMode(
                            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
                        )
                        .build()
                    val updated = trackSelector.buildUponParameters()
                        .setTunnelingEnabled(false)
                        .setAudioOffloadPreferences(offloadPreferences)
                        .build()
                    trackSelector.setParameters(updated)
                },
                prepareStream = { url, initialPositionMs ->
                    val mediaSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(url))
                    exoPlayer.setMediaSource(mediaSource, initialPositionMs.coerceAtLeast(0L))
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                },
                selectAudioTrack = { groupIndex, trackIndex ->
                    val groups = exoPlayer.currentTracks.groups
                    if (groupIndex in groups.indices) {
                        val group = groups[groupIndex]
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                            .buildUpon()
                            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, trackIndex))
                            .build()
                    }
                },
                selectSubtitleTrack = { groupIndex, trackIndex ->
                    val builder = exoPlayer.trackSelectionParameters.buildUpon()
                    if (groupIndex == null || trackIndex == null) {
                        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    } else {
                        val groups = exoPlayer.currentTracks.groups
                        if (groupIndex in groups.indices) {
                            val group = groups[groupIndex]
                            builder
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, trackIndex))
                        }
                    }
                    exoPlayer.trackSelectionParameters = builder.build()
                }
            )
        }
    }
}
