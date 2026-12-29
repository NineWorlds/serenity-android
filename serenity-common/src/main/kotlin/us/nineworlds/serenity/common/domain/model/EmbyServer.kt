package us.nineworlds.serenity.common.domain.model

/**
 * Pure domain representation of a discovered Emby media server.
 *
 * Decouples the repository ring from the protocol-level [Server]
 * type used inside `:emby-lib` (G2 boundary: no module dependency).
 */
data class EmbyServer(
    val name: String,
    val ipAddress: String,
    val port: String,
)
