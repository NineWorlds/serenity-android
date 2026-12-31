package us.nineworlds.serenity.common.domain.model

/**
 * Sealed connection state — the typed replacement for default-valued
 * `ServerConnection` exposure. [None] is the only unset representation.
 */
sealed interface ServerConnectionState {

    /** No server connection has been configured. */
    data object None : ServerConnectionState

    /** A concrete server connection is configured. */
    data class Connected(val connection: ServerConnection) : ServerConnectionState
}
