package us.nineworlds.serenity.common.domain.model

/**
 * Typed replacement for the legacy `StringPreference` triad
 * (clientType / ipAddress / port stored as three separate strings).
 */
data class ServerConnection(
    val clientType: ClientType,
    val ipAddress: String,
    val port: String,
)
