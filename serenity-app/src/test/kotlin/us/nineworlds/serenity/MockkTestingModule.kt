package us.nineworlds.serenity

import android.content.Context
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import io.mockk.mockk
import toothpick.config.Module
import us.nineworlds.serenity.common.rest.SerenityClient
import us.nineworlds.serenity.core.logger.Logger
import us.nineworlds.serenity.core.util.AndroidHelper
import us.nineworlds.serenity.domain.repository.DeviceCodecCapabilityResolver

class MockkTestingModule : Module() {
    companion object {
        val mockPlexAppFactory: SerenityClient = mockk()
        val mockLocalBroadcastManager: LocalBroadcastManager = mockk()
        var mockLogger: Logger = mockk()
        var mockAndroidHelper: AndroidHelper = mockk()
        var mockCodecCapabilityResolver: DeviceCodecCapabilityResolver = mockk()
    }

    init {
        bind(SerenityClient::class.java).toInstance(mockPlexAppFactory)
        bind(LocalBroadcastManager::class.java).toInstance(mockLocalBroadcastManager)
        bind(Logger::class.java).toInstance(mockLogger)
        bind(AndroidHelper::class.java).toInstance(mockAndroidHelper)
        bind(DeviceCodecCapabilityResolver::class.java).toInstance(mockCodecCapabilityResolver)
    }
}
