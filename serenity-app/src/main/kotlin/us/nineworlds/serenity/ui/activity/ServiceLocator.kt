package us.nineworlds.serenity.ui.activity

import toothpick.Toothpick
import us.nineworlds.serenity.common.annotations.InjectionConstants
import us.nineworlds.serenity.common.domain.repository.PreferencesRepository
import us.nineworlds.serenity.common.domain.repository.ServerRepository
import us.nineworlds.serenity.common.rest.SerenityClient
import us.nineworlds.serenity.core.repository.LoginRepository
import us.nineworlds.serenity.core.repository.SearchRepository
import us.nineworlds.serenity.core.repository.SettingsRepository

/**
 * Thin accessor over the Toothpick application scope for Compose hosts that
 * are plain `ComponentActivity` subclasses (no `InjectingActivity` member
 * injection). Compose slices construct their ViewModel via constructor with
 * dependencies resolved here — keeping Toothpick as the single source of
 * truth without re-introducing member injection.
 */
internal object ServiceLocator {

    private val scope by lazy { Toothpick.openScope(InjectionConstants.APPLICATION_SCOPE) }

    val serverRepository: ServerRepository by lazy {
        scope.getInstance(ServerRepository::class.java)
    }

    val preferencesRepository: PreferencesRepository by lazy {
        scope.getInstance(PreferencesRepository::class.java)
    }

    val settingsRepository: SettingsRepository by lazy {
        scope.getInstance(SettingsRepository::class.java)
    }

    val searchRepository: SearchRepository by lazy {
        scope.getInstance(SearchRepository::class.java)
    }

    val loginRepository: LoginRepository by lazy {
        scope.getInstance(LoginRepository::class.java)
    }

    val serenityClient: SerenityClient by lazy {
        scope.getInstance(SerenityClient::class.java)
    }

    val categoryRepository: us.nineworlds.serenity.core.repository.CategoryRepository by lazy {
        scope.getInstance(us.nineworlds.serenity.core.repository.CategoryRepository::class.java)
    }

    val videoRepository: us.nineworlds.serenity.core.repository.VideoRepository by lazy {
        scope.getInstance(us.nineworlds.serenity.core.repository.VideoRepository::class.java)
    }

    val vpUtils: us.nineworlds.serenity.ui.util.VideoPlayerIntentUtils by lazy {
        scope.getInstance(us.nineworlds.serenity.ui.util.VideoPlayerIntentUtils::class.java)
    }

    val playbackRepository: us.nineworlds.serenity.domain.repository.PlaybackRepository by lazy {
        scope.getInstance(us.nineworlds.serenity.domain.repository.PlaybackRepository::class.java)
    }

    @Suppress("UNCHECKED_CAST")
    val videoQueue: java.util.LinkedList<us.nineworlds.serenity.core.model.VideoContentInfo> by lazy {
        scope.getInstance(
            java.util.LinkedList::class.java,
            us.nineworlds.serenity.injection.ForVideoQueue::class.java.name
        ) as java.util.LinkedList<us.nineworlds.serenity.core.model.VideoContentInfo>
    }
}
