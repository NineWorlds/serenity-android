package us.nineworlds.serenity.domain.model

data class StreamSource(val url: String, val isTranscoding: Boolean, val reason: String = "")
