package us.nineworlds.serenity.domain.model

data class PlaybackDebugInfo(
    val playbackState: String = "IDLE",
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val decoderName: String? = null,
    val droppedFrames: Int = 0,
    val bitrateKbps: Int = 0,
    val tunnelingEnabled: Boolean = false,
    val isTranscoding: Boolean = false,
    val originalVideoCodec: String? = null,
    val originalAudioCodec: String? = null
)
