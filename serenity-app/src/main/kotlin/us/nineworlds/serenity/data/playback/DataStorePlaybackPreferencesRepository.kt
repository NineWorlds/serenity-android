package us.nineworlds.serenity.data.playback

import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import us.nineworlds.serenity.core.repository.SettingsRepository
import us.nineworlds.serenity.domain.repository.PlaybackPreferencesRepository

class DataStorePlaybackPreferencesRepository @Inject constructor(private val settingsRepository: SettingsRepository) : PlaybackPreferencesRepository {

    override fun hudAutoHideTimeout(): Duration = parsePositiveLong(KEY_OSD_DISPLAY_TIME, DEFAULT_OSD_DISPLAY_TIME_MS).milliseconds

    override fun skipBackwardMs(): Long = parsePositiveLong(KEY_SKIP_BACKWARD_TIME, DEFAULT_SKIP_BACKWARD_MS)

    override fun skipForwardMs(): Long = parsePositiveLong(KEY_SKIP_FORWARD_TIME, DEFAULT_SKIP_FORWARD_MS)

    override fun isAutomaticSubtitleSelectionEnabled(): Boolean = settingsRepository.getBoolean(KEY_AUTOMATIC_SUBTITLE_SELECTION, false)

    override fun preferredSubtitleLanguage(): String? = settingsRepository.getString(KEY_PREFERRED_SUBTITLE_LANGUAGE, null)?.takeIf { it.isNotBlank() }

    private fun parsePositiveLong(key: String, defaultValue: Long): Long {
        val parsed = settingsRepository.getString(key, null)?.toLongOrNull()
        return if (parsed != null && parsed > 0L) parsed else defaultValue
    }

    private companion object {
        const val KEY_OSD_DISPLAY_TIME = "osd_display_time"
        const val KEY_SKIP_BACKWARD_TIME = "skip_backward_time"
        const val KEY_SKIP_FORWARD_TIME = "skip_forward_time"
        const val KEY_AUTOMATIC_SUBTITLE_SELECTION = "automatic_subtitle_selection"
        const val KEY_PREFERRED_SUBTITLE_LANGUAGE = "preferred_subtitle_language"

        const val DEFAULT_OSD_DISPLAY_TIME_MS = 5_000L
        const val DEFAULT_SKIP_BACKWARD_MS = 10_000L
        const val DEFAULT_SKIP_FORWARD_MS = 30_000L
    }
}
