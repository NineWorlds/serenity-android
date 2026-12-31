package us.nineworlds.serenity.domain.repository

interface DeviceCodecCapabilityResolver {
    fun normalizeVideoMimeType(codec: String?): String?
    fun normalizeAudioMimeType(codec: String?): String?
    fun preferredAudioMimeTypes(): List<String>
    fun isVideoSupported(codec: String?): Boolean
    fun resolveAudioSupport(availableCodecs: Collection<String?>): String?
    fun isAudioSupported(availableCodecs: Collection<String?>): Boolean = resolveAudioSupport(availableCodecs) != null
}
