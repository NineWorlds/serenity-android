package us.nineworlds.serenity.di

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.trackselection.TrackSelector
import toothpick.config.Module
import us.nineworlds.serenity.data.playback.DataStorePlaybackPreferencesRepository
import us.nineworlds.serenity.data.playback.ExoPlayerPlaybackController
import us.nineworlds.serenity.data.playback.Media3DeviceCodecCapabilityResolver
import us.nineworlds.serenity.data.playback.Media3PlatformCodecCapabilities
import us.nineworlds.serenity.data.playback.PlatformCodecCapabilities
import us.nineworlds.serenity.data.playback.PlaybackRepositoryImpl
import us.nineworlds.serenity.data.playback.VideoQueueRepositoryImpl
import us.nineworlds.serenity.domain.repository.DeviceCodecCapabilityResolver
import us.nineworlds.serenity.domain.repository.PlaybackController
import us.nineworlds.serenity.domain.repository.PlaybackPreferencesRepository
import us.nineworlds.serenity.domain.repository.PlaybackRepository
import us.nineworlds.serenity.domain.repository.VideoQueueRepository
import us.nineworlds.serenity.injection.modules.providers.DataSourceFactoryProvider
import us.nineworlds.serenity.injection.modules.providers.DefaultMappingTrackSelectorProvider
import us.nineworlds.serenity.injection.modules.providers.HttpDataSourceFactoryProvider

/**
 * Wires playback domain repository contracts and Media3 infrastructure to their
 * implementations in [us.nineworlds.serenity.common.annotations.InjectionConstants.APPLICATION_SCOPE].
 */
@OptIn(UnstableApi::class)
class PlaybackModule : Module() {
    init {
        bind(HttpDataSource.Factory::class.java)
            .toProvider(HttpDataSourceFactoryProvider::class.java)
        bind(DataSource.Factory::class.java)
            .toProvider(DataSourceFactoryProvider::class.java)
        bind(TrackSelector::class.java)
            .toProvider(DefaultMappingTrackSelectorProvider::class.java)
        bind(PlatformCodecCapabilities::class.java)
            .to(Media3PlatformCodecCapabilities::class.java)
            .singleton()
        bind(DeviceCodecCapabilityResolver::class.java)
            .to(Media3DeviceCodecCapabilityResolver::class.java)
            .singleton()
        bind(PlaybackRepository::class.java)
            .to(PlaybackRepositoryImpl::class.java)
            .singleton()
        bind(PlaybackPreferencesRepository::class.java)
            .to(DataStorePlaybackPreferencesRepository::class.java)
            .singleton()
        bind(VideoQueueRepository::class.java)
            .to(VideoQueueRepositoryImpl::class.java)
            .singleton()
        bind(PlaybackController::class.java)
            .to(ExoPlayerPlaybackController::class.java)
    }
}
