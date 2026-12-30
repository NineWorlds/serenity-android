package us.nineworlds.serenity.ui.login

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import us.nineworlds.serenity.common.Server
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.mvi.StateDelegate
import us.nineworlds.serenity.common.mvi.StateDelegateImpl
import us.nineworlds.serenity.common.repository.Result.Error
import us.nineworlds.serenity.common.repository.Result.Success
import us.nineworlds.serenity.common.rest.SerenityClient
import us.nineworlds.serenity.common.rest.SerenityUser
import us.nineworlds.serenity.core.repository.LoginRepository

/**
 * SPEC-005 Phase 2 (Slice AuthenticationScreen) — MVI kernel for authentication screen,
 * strangling legacy `LoginUserActivity.kt` + `LoginUserPresenter.kt` + `LoginUserContract.kt`.
 *
 * SPEC-01 — implements the kernel presenter contract directly (one class per
 * feature owns state, intents, effects); [StateDelegateImpl] delegation
 * supplies the [MviPresenter] surface.
 */
class AuthenticationViewModel(
    private val repository: LoginRepository,
    private val client: SerenityClient? = null,
    private val scope: CoroutineScope,
    private val delegate: StateDelegate<AuthenticationState, AuthenticationEffect> =
        StateDelegateImpl(AuthenticationState.Loading),
) : MviPresenter<AuthenticationIntent, AuthenticationState, AuthenticationEffect>,
    StateDelegate<AuthenticationState, AuthenticationEffect> by delegate {

    override fun processIntent(intent: AuthenticationIntent) {
        when (intent) {
            is AuthenticationIntent.Init -> initServer(intent.server)
            is AuthenticationIntent.LoadProfiles -> retrieveAllUsers()
            is AuthenticationIntent.SelectProfile -> selectProfile(intent.user, intent.password)
            is AuthenticationIntent.Retry -> retrieveAllUsers()
        }
    }

    private fun initServer(server: Server?) {
        if (server != null && client != null) {
            val port = server.port ?: "8096"
            client.updateBaseUrl("http://${server.ipAddress}:$port/")
        }
        retrieveAllUsers()
    }

    private fun retrieveAllUsers() {
        updateState { AuthenticationState.Loading }
        scope.launch {
            when (val result = repository.loadAllUsers()) {
                is Success<List<SerenityUser>> -> {
                    updateState { AuthenticationState.Content(profiles = result.data) }
                }
                is Error -> {
                    updateState {
                        AuthenticationState.Error(result.exception.message ?: "Failed to load profiles")
                    }
                }
            }
        }
    }

    private fun selectProfile(user: SerenityUser, password: String?) {
        if (user.hasPassword() && password == null) {
            emitEffect(AuthenticationEffect.PromptPassword(user))
            return
        }

        updateState {
            if (currentState is AuthenticationState.Content) {
                (currentState as AuthenticationState.Content).copy(
                    selectedProfile = user,
                    isAuthenticating = true,
                )
            } else {
                AuthenticationState.Loading
            }
        }

        scope.launch {
            when (val result = repository.authenticateUser(user, password)) {
                is Success<SerenityUser> -> {
                    emitEffect(AuthenticationEffect.NavigateToMain)
                }
                is Error -> {
                    updateState {
                        AuthenticationState.Error(result.exception.message ?: "Authentication failed")
                    }
                }
            }
        }
    }
}
