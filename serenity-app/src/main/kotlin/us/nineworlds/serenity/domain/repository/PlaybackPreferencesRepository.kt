package us.nineworlds.serenity.domain.repository

import kotlin.time.Duration

interface PlaybackPreferencesRepository {

    fun hudAutoHideTimeout(): Duration

    fun skipBackwardMs(): Long

    fun skipForwardMs(): Long

    fun isAutomaticSubtitleSelectionEnabled(): Boolean

    fun preferredSubtitleLanguage(): String?
}
