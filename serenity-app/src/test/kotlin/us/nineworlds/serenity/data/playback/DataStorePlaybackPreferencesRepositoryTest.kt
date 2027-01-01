package us.nineworlds.serenity.data.playback

import assertk.assertThat
import assertk.assertions.isEqualTo
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.mockk
import kotlin.time.Duration.Companion.seconds
import org.junit.After
import org.junit.Test
import toothpick.Toothpick
import us.nineworlds.serenity.core.repository.SettingsRepository
import us.nineworlds.serenity.domain.repository.PlaybackPreferencesRepository

class DataStorePlaybackPreferencesRepositoryTest {

    private val settingsRepository: SettingsRepository = mockk()

    @After
    fun tearDown() {
        clearAllMocks()
        Toothpick.reset()
    }

    @Test
    fun `hudAutoHideTimeout returns 5 seconds when osd_display_time is null`() {
        every { settingsRepository.getString("osd_display_time", null) } returns null

        val repository: PlaybackPreferencesRepository =
            DataStorePlaybackPreferencesRepository(settingsRepository)

        assertThat(repository.hudAutoHideTimeout()).isEqualTo(5.seconds)
    }

    @Test
    fun `hudAutoHideTimeout parses configured osd_display_time milliseconds`() {
        every { settingsRepository.getString("osd_display_time", null) } returns "8000"

        val repository: PlaybackPreferencesRepository =
            DataStorePlaybackPreferencesRepository(settingsRepository)

        assertThat(repository.hudAutoHideTimeout()).isEqualTo(8.seconds)
    }

    @Test
    fun `skipBackwardMs returns 10_000L by default and parses configured skip_backward_time`() {
        every { settingsRepository.getString("skip_backward_time", null) } returnsMany listOf(null, "15000", "invalid")

        val repository: PlaybackPreferencesRepository =
            DataStorePlaybackPreferencesRepository(settingsRepository)

        assertThat(repository.skipBackwardMs()).isEqualTo(10_000L)
        assertThat(repository.skipBackwardMs()).isEqualTo(15_000L)
        assertThat(repository.skipBackwardMs()).isEqualTo(10_000L)
    }

    @Test
    fun `skipForwardMs returns 30_000L by default and parses configured skip_forward_time`() {
        every { settingsRepository.getString("skip_forward_time", null) } returnsMany listOf(null, "45000", "-1")

        val repository: PlaybackPreferencesRepository =
            DataStorePlaybackPreferencesRepository(settingsRepository)

        assertThat(repository.skipForwardMs()).isEqualTo(30_000L)
        assertThat(repository.skipForwardMs()).isEqualTo(45_000L)
        assertThat(repository.skipForwardMs()).isEqualTo(30_000L)
    }

    @Test
    fun `isAutomaticSubtitleSelectionEnabled reads boolean preference with false default`() {
        every { settingsRepository.getBoolean("automatic_subtitle_selection", false) } returnsMany listOf(false, true)

        val repository: PlaybackPreferencesRepository =
            DataStorePlaybackPreferencesRepository(settingsRepository)

        assertThat(repository.isAutomaticSubtitleSelectionEnabled()).isEqualTo(false)
        assertThat(repository.isAutomaticSubtitleSelectionEnabled()).isEqualTo(true)
    }

    @Test
    fun `preferredSubtitleLanguage reads string preference with null default and ignores blanks`() {
        every { settingsRepository.getString("preferred_subtitle_language", null) } returnsMany listOf(null, "   ", "en")

        val repository: PlaybackPreferencesRepository =
            DataStorePlaybackPreferencesRepository(settingsRepository)

        assertThat(repository.preferredSubtitleLanguage()).isEqualTo(null)
        assertThat(repository.preferredSubtitleLanguage()).isEqualTo(null)
        assertThat(repository.preferredSubtitleLanguage()).isEqualTo("en")
    }
}
