package us.nineworlds.serenity.ui.activity

import android.content.Intent
import android.os.Bundle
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
import us.nineworlds.serenity.activity.passworddialog.PasswordDialogEffect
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

    private val dialogViewModel: PasswordDialogViewModel by viewModels { viewModelFactory }

    private var pendingPasswordUser by mutableStateOf<SerenityUser?>(null)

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
                        showPasswordDialog(effect.user)
                    }

                    is AuthenticationEffect.ShowError -> {
                        Toast.makeText(this, effect.message, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .launchIn(lifecycleScope)

        dialogViewModel.effect
            .onEach { effect ->
                when (effect) {
                    is PasswordDialogEffect.Submit -> {
                        val user = pendingPasswordUser
                        pendingPasswordUser = null
                        if (user != null) {
                            viewModel.processIntent(AuthenticationIntent.SelectProfile(user, effect.password))
                        }
                    }

                    is PasswordDialogEffect.Dismiss -> {
                        pendingPasswordUser = null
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
                    viewModel.processIntent(AuthenticationIntent.SelectProfile(user))
                },
                onRetry = { viewModel.processIntent(AuthenticationIntent.Retry) },
                userImageUrlProvider = { user ->
                    viewModel.createUserImageUrl(user)
                }
            )

            val dialogUser = pendingPasswordUser
            if (dialogUser != null) {
                val dialogState by dialogViewModel.state.collectAsState()
                PasswordInputDialog(
                    state = dialogState,
                    onIntent = { intent ->
                        if (intent !is PasswordDialogIntent.Submit) {
                            dialogViewModel.processIntent(intent)
                        }
                    },
                    onSubmit = { password ->
                        pendingPasswordUser = null
                        viewModel.processIntent(AuthenticationIntent.SelectProfile(dialogUser, password))
                    },
                    onDismiss = { pendingPasswordUser = null }
                )
            }
        }
    }

    private fun showPasswordDialog(user: SerenityUser) {
        dialogViewModel.processIntent(PasswordDialogIntent.EditInput(""))
        pendingPasswordUser = user
    }
}
