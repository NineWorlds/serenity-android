package us.nineworlds.serenity.activity.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import toothpick.InjectConstructor
import us.nineworlds.serenity.common.Server
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.mvi.StateDelegate
import us.nineworlds.serenity.common.mvi.StateDelegateImpl
import us.nineworlds.serenity.common.repository.Result.Error
import us.nineworlds.serenity.common.repository.Result.Success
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
@InjectConstructor
class AuthenticationViewModel(private val repository: LoginRepository) :
    ViewModel(),
    MviPresenter<AuthenticationIntent, AuthenticationState, AuthenticationEffect>,
    StateDelegate<AuthenticationState, AuthenticationEffect> by StateDelegateImpl(AuthenticationState.Loading) {

    override fun processIntent(intent: AuthenticationIntent) {
        when (intent) {
            is AuthenticationIntent.Init -> initServer(intent.server)
            is AuthenticationIntent.LoadProfiles -> retrieveAllUsers()
            is AuthenticationIntent.SelectProfile -> selectProfile(intent.user, intent.password)
            is AuthenticationIntent.Retry -> retrieveAllUsers()
        }
    }

    private fun initServer(server: Server?) {
        if (server != null) {
            repository.updateBaseUrl(server)
        }
        retrieveAllUsers()
    }

    private fun retrieveAllUsers() {
        updateState { AuthenticationState.Loading }
        viewModelScope.launch {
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
        viewModelScope.launch {
            val effectivePassword = if (user.hasPassword() && password == null) {
                val savedPassword = repository.getSavedPassword(user.userId)
                if (savedPassword.isNullOrBlank()) {
                    emitEffect(AuthenticationEffect.PromptPassword(user))
                    return@launch
                }
                savedPassword
            } else {
                password
            }

            updateState {
                if (currentState is AuthenticationState.Content) {
                    (currentState as AuthenticationState.Content).copy(
                        selectedProfile = user,
                        isAuthenticating = true
                    )
                } else {
                    AuthenticationState.Loading
                }
            }

            when (val result = repository.authenticateUser(user, effectivePassword)) {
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

    fun createUserImageUrl(user: SerenityUser, width: Int = 150, height: Int = 150): String = repository.createUserImageUrl(user, width, height)
}
