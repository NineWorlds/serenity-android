package us.nineworlds.serenity.di

import toothpick.config.Module
import us.nineworlds.serenity.data.playback.Media3DeviceCodecCapabilityResolver
import us.nineworlds.serenity.data.playback.Media3PlatformCodecCapabilities
import us.nineworlds.serenity.data.playback.PlatformCodecCapabilities
import us.nineworlds.serenity.data.playback.PlaybackRepositoryImpl
import us.nineworlds.serenity.domain.repository.DeviceCodecCapabilityResolver
import us.nineworlds.serenity.domain.repository.PlaybackRepository

/**
 * Wires playback domain repository contracts to their Media3/data implementations
 * in [us.nineworlds.serenity.common.annotations.InjectionConstants.APPLICATION_SCOPE].
 */
class PlaybackModule : Module() {
    init {
        bind(PlatformCodecCapabilities::class.java)
            .to(Media3PlatformCodecCapabilities::class.java)
            .singleton()
        bind(DeviceCodecCapabilityResolver::class.java)
            .to(Media3DeviceCodecCapabilityResolver::class.java)
            .singleton()
        bind(PlaybackRepository::class.java)
            .to(PlaybackRepositoryImpl::class.java)
            .singleton()
    }
}
