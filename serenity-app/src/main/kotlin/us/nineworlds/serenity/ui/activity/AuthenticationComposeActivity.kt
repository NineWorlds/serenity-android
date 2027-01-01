package us.nineworlds.serenity.ui.activity

import android.content.Intent
import android.os.Bundle
import android.preference.PreferenceManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import toothpick.Toothpick
import us.nineworlds.serenity.AndroidTV
import us.nineworlds.serenity.activity.login.AuthenticationEffect
import us.nineworlds.serenity.activity.login.AuthenticationIntent
import us.nineworlds.serenity.activity.login.AuthenticationScreen
import us.nineworlds.serenity.activity.login.AuthenticationViewModel
import us.nineworlds.serenity.activity.passworddialog.PasswordDialogIntent
import us.nineworlds.serenity.activity.passworddialog.PasswordDialogViewModel
import us.nineworlds.serenity.activity.passworddialog.PasswordInputDialog
import us.nineworlds.serenity.common.Server
import us.nineworlds.serenity.common.annotations.InjectionConstants
import us.nineworlds.serenity.common.rest.SerenityUser

/**
 * Compose host for the authentication slice (SPEC-005 Phase 2).
 * Replaces legacy LoginUserActivity.
 */
class AuthenticationComposeActivity : ComponentActivity() {

    private val viewModelFactory: ViewModelProvider.Factory by lazy {
        Toothpick.openScope(InjectionConstants.APPLICATION_SCOPE)
            .getInstance(ViewModelProvider.Factory::class.java)
    }

    private val viewModel: AuthenticationViewModel by viewModels { viewModelFactory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        @Suppress("DEPRECATION")
        val server: Server? = if (intent.hasExtra("server")) {
            intent.getSerializableExtra("server") as? Server
        } else {
            null
        }

        viewModel.effect
            .onEach { effect ->
                when (effect) {
                    is AuthenticationEffect.NavigateToMain -> {
                        val intent = Intent(this, AndroidTV::class.java)
                        startActivity(intent)
                        finish()
                    }

                    is AuthenticationEffect.PromptPassword -> {
                        promptPassword(effect.user)
                    }

                    is AuthenticationEffect.ShowError -> {
                        Toast.makeText(this, effect.message, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .launchIn(lifecycleScope)

        viewModel.processIntent(AuthenticationIntent.Init(server))

        setContent {
            val state = viewModel.state.collectAsState()
            AuthenticationScreen(
                state = state.value,
                onSelectProfile = { user ->
                    if (user.hasPassword()) {
                        @Suppress("DEPRECATION")
                        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
                        val password = prefs.getString("emby_${user.userId}_password", null)
                        if (password == null) {
                            promptPassword(user)
                        } else {
                            viewModel.processIntent(AuthenticationIntent.SelectProfile(user, password))
                        }
                    } else {
                        viewModel.processIntent(AuthenticationIntent.SelectProfile(user))
                    }
                },
                onRetry = { viewModel.processIntent(AuthenticationIntent.Retry) },
                userImageUrlProvider = { user ->
                    viewModel.createUserImageUrl(user)
                }
            )
        }
    }

    private fun promptPassword(user: SerenityUser) {
        val dialogViewModel: PasswordDialogViewModel by viewModels { viewModelFactory }
        var dialogHost by mutableStateOf(true)

        setContent {
            if (dialogHost) {
                val state by dialogViewModel.state.collectAsState()
                PasswordInputDialog(
                    state = state,
                    onIntent = { intent ->
                        when (intent) {
                            is PasswordDialogIntent.EditInput -> dialogViewModel.processIntent(intent)
                            is PasswordDialogIntent.Submit -> dialogViewModel.processIntent(intent)
                            is PasswordDialogIntent.Dismiss -> dialogHost = false
                        }
                    },
                    onSubmit = { password ->
                        viewModel.processIntent(AuthenticationIntent.SelectProfile(user, password))
                        dialogHost = false
                    },
                    onDismiss = { dialogHost = false }
                )
            }
        }
    }
}
