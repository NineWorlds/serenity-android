package us.nineworlds.serenity.ui.login

import us.nineworlds.serenity.common.Server
import us.nineworlds.serenity.common.mvi.MviEffect
import us.nineworlds.serenity.common.mvi.MviIntent
import us.nineworlds.serenity.common.mvi.MviViewState
import us.nineworlds.serenity.common.rest.SerenityUser

/**
 * SPEC-005 Phase 2 (Slice AuthenticationScreen) — MVI contract for AuthenticationScreen,
 * strangling legacy LoginUserActivity.kt + LoginUserPresenter.kt + LoginUserContract.kt.
 */

sealed interface AuthenticationState : MviViewState {

    data object Loading : AuthenticationState

    data class Content(
        val profiles: List<SerenityUser> = emptyList(),
        val selectedProfile: SerenityUser? = null,
        val isAuthenticating: Boolean = false,
    ) : AuthenticationState

    data class Error(val message: String) : AuthenticationState
}

sealed interface AuthenticationIntent : MviIntent {

    data class Init(val server: Server?) : AuthenticationIntent

    data object LoadProfiles : AuthenticationIntent

    data class SelectProfile(
        val user: SerenityUser,
        val password: String? = null,
    ) : AuthenticationIntent

    data object Retry : AuthenticationIntent
}

sealed interface AuthenticationEffect : MviEffect {

    data object NavigateToMain : AuthenticationEffect

    data class PromptPassword(val user: SerenityUser) : AuthenticationEffect

    data class ShowError(val message: String) : AuthenticationEffect
}
