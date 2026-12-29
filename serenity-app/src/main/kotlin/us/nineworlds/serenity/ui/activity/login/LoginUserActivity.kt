package us.nineworlds.serenity.ui.activity.login

import android.content.Intent
import android.os.Bundle
import android.preference.PreferenceManager
import android.view.LayoutInflater
import android.view.View.GONE
import android.view.View.VISIBLE
import android.view.Window
import android.widget.EditText
import androidx.annotation.VisibleForTesting
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import us.nineworlds.serenity.ui.dialogs.PasswordDialogIntent
import us.nineworlds.serenity.ui.dialogs.PasswordInputDialog
import us.nineworlds.serenity.ui.dialogs.PasswordDialogViewModel
import androidx.appcompat.app.AlertDialog
import com.google.android.flexbox.FlexDirection
import com.google.android.flexbox.FlexboxItemDecoration
import com.google.android.flexbox.FlexboxLayoutManager
import com.google.android.flexbox.JustifyContent
import javax.inject.Inject
import javax.inject.Provider
import moxy.ktx.moxyPresenter
import us.nineworlds.serenity.AndroidTV
import us.nineworlds.serenity.R
import us.nineworlds.serenity.common.Server
import us.nineworlds.serenity.common.rest.SerenityUser
import us.nineworlds.serenity.databinding.ActivityLoginUserBinding
import us.nineworlds.serenity.databinding.IncludeLoadingProgressBinding
import us.nineworlds.serenity.injection.InjectingMvpActivity

class LoginUserActivity :
    InjectingMvpActivity(),
    LoginUserContract.LoginUserView,
    OnUserSelectedListener {

    @VisibleForTesting
    internal val presenter by moxyPresenter { presenterProvider.get() }

    @Inject
    lateinit var presenterProvider: Provider<LoginUserPresenter>

    lateinit var adapter: LoginUserAdapter

    internal lateinit var binding: ActivityLoginUserBinding
    internal lateinit var progressBinding: IncludeLoadingProgressBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)

        binding = ActivityLoginUserBinding.inflate(layoutInflater)
        progressBinding = IncludeLoadingProgressBinding.bind(binding.root)

        setContentView(binding.root)

        setupProfileContainer()
        progressBinding.dataLoadingContainer.visibility = VISIBLE

        if (intent.hasExtra("server")) {
            val server: Server? = intent.getSerializableExtra("server") as Server
            server?.let { presenter.initPresenter(server) }
        }

        binding.retryButton.setOnClickListener {
            progressBinding.dataLoadingContainer.visibility = VISIBLE
            binding.retryButton.visibility = GONE
            presenter.retrieveAllUsers()
        }

        presenter.retrieveAllUsers()
    }

    override fun onResume() {
        super.onResume()

        binding.loginUserContainer.requestFocusFromTouch()
    }

    private fun setupProfileContainer() {
        val context = this
        binding.apply {
            loginUserContainer.visibility = GONE
            adapter = LoginUserAdapter(this@LoginUserActivity)
            loginUserContainer.adapter = adapter
            val layoutManager = FlexboxLayoutManager(context, FlexDirection.ROW)
            layoutManager.justifyContent = JustifyContent.CENTER
            loginUserContainer.layoutManager = layoutManager
            loginUserContainer.addItemDecoration(FlexboxItemDecoration(context))
        }
    }

    override fun displayUsers(serenityUser: List<SerenityUser>) {
        progressBinding.dataLoadingContainer.visibility = GONE
        binding.apply {
            retryButton.visibility = GONE
            loginUserContainer.visibility = VISIBLE
            adapter.loadUsers(serenityUser)
            loginUserContainer.requestFocusFromTouch()
        }
    }

    override fun launchNextScreen() {
        val intent = Intent(this, AndroidTV::class.java)
        startActivity(intent)
        finish()
    }

    override fun showError() {
        progressBinding.dataLoadingContainer.visibility = GONE
        binding.loginUserContainer.visibility = GONE
        binding.retryButton.visibility = VISIBLE
        binding.retryButton.requestFocus()
    }

    override fun onUserSelected(user: SerenityUser) {
        if (user.hasPassword()) {
            val prefs = PreferenceManager.getDefaultSharedPreferences(this)
            val password = prefs.getString("emby_${user.userId}_password", null)
            if (password == null) {
                showPasswordDialog(user)
            } else {
                presenter.loadUser(user, password)
            }
        } else {
            presenter.loadUser(user)
        }
    }

    /**
     * SPEC-002 Phase 7: legacy `AlertDialog` (dialog_password_input.xml)
     * replaced by the Compose [PasswordInputDialog]. One-shot in-memory
     * model; submit routes to [presenter.loadUser] exactly as the legacy
     * positive button did, and dismiss never exits the screen behind it.
     */
    private fun showPasswordDialog(user: SerenityUser) {
        val dialogViewModel = PasswordDialogViewModel()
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
                        presenter.loadUser(user, password)
                        dialogHost = false
                    },
                    onDismiss = { dialogHost = false },
                )
            }
        }
    }
}
