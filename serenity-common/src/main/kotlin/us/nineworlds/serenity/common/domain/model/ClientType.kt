package us.nineworlds.serenity.common.domain.model

/**
 * Media-server client type; drives port defaults and protocol selection.
 */
enum class ClientType {
    Emby,
    Plex;

    /** Domain rule: default port for this client type. */
    val defaultPort: String
        get() = when (this) {
            Emby -> "8096"
            Plex -> "32400"
        }
}
