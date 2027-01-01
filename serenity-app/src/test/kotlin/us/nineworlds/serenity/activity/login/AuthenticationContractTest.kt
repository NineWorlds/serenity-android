package us.nineworlds.serenity.activity.login

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import us.nineworlds.serenity.activity.login.AuthenticationEffect
import us.nineworlds.serenity.activity.login.AuthenticationIntent
import us.nineworlds.serenity.activity.login.AuthenticationState
import us.nineworlds.serenity.activity.login.AuthenticationViewModel
import us.nineworlds.serenity.common.Server
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.repository.Result
import us.nineworlds.serenity.common.rest.SerenityUser
import us.nineworlds.serenity.core.repository.LoginRepository

@OptIn(ExperimentalCoroutinesApi::class)
class AuthenticationContractTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    private val mockRepository: LoginRepository = mockk {
        coEvery { loadAllUsers() } returns Result.Success(emptyList())
        coEvery { getSavedPassword(any()) } returns null
        every { updateBaseUrl(any()) } returns Unit
        every { createUserImageUrl(any(), any(), any()) } returns ""
    }

    private lateinit var viewModel: MviPresenter<AuthenticationIntent, AuthenticationState, AuthenticationEffect>

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        viewModel = AuthenticationViewModel(
            repository = mockRepository
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun mockUser(id: String, password: Boolean = false): SerenityUser = mockk {
        every { userId } returns id
        every { userName } returns "User$id"
        every { hasPassword() } returns password
    }

    @Test
    fun `loadProfiles loads users and updates state to Content`() = runTest {
        val user1 = mockUser("1")
        val user2 = mockUser("2")
        val users = listOf(user1, user2)

        coEvery { mockRepository.loadAllUsers() } returns Result.Success(users)

        viewModel.processIntent(AuthenticationIntent.LoadProfiles)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertThat(state).isInstanceOf(AuthenticationState.Content::class)
        val contentState = state as AuthenticationState.Content
        assertThat(contentState.profiles).isEqualTo(users)
    }

    @Test
    fun `selectProfile without password authenticates successfully and emits NavigateToMain`() = runTest {
        val user = mockUser("1")

        coEvery { mockRepository.authenticateUser(user, null) } returns Result.Success(user)

        viewModel.effect.test {
            viewModel.processIntent(AuthenticationIntent.SelectProfile(user))
            testDispatcher.scheduler.advanceUntilIdle()

            val effect = awaitItem()
            assertThat(effect).isEqualTo(AuthenticationEffect.NavigateToMain)
        }
    }

    @Test
    fun `selectProfile with authentication failure updates state to Error`() = runTest {
        val user = mockUser("1")

        coEvery { mockRepository.authenticateUser(user, null) } returns Result.Error(Exception("Auth failed"))

        viewModel.processIntent(AuthenticationIntent.SelectProfile(user))
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertThat(state).isInstanceOf(AuthenticationState.Error::class)
    }

    @Test
    fun `loadProfiles failure updates state to Error with repository message`() = runTest {
        coEvery { mockRepository.loadAllUsers() } returns Result.Error(Exception("Network down"))

        viewModel.processIntent(AuthenticationIntent.LoadProfiles)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertThat(state).isInstanceOf(AuthenticationState.Error::class)
        assertThat((state as AuthenticationState.Error).message).isEqualTo("Network down")
    }

    @Test
    fun `loadProfiles failure with null exception message falls back to default message`() = runTest {
        coEvery { mockRepository.loadAllUsers() } returns Result.Error(Exception(null as String?))

        viewModel.processIntent(AuthenticationIntent.LoadProfiles)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertThat(state).isInstanceOf(AuthenticationState.Error::class)
        assertThat((state as AuthenticationState.Error).message).isEqualTo("Failed to load profiles")
    }

    @Test
    fun `Retry reloads profiles`() = runTest {
        coEvery { mockRepository.loadAllUsers() } returns Result.Success(emptyList())

        viewModel.processIntent(AuthenticationIntent.Retry)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.state.value).isInstanceOf(AuthenticationState.Content::class)
        coVerify(exactly = 1) { mockRepository.loadAllUsers() }
    }

    @Test
    fun `Init with server and client updates base url then loads profiles`() = runTest {
        val server: Server = mockk {
            every { ipAddress } returns "192.168.1.10"
            every { port } returns "8096"
        }
        coEvery { mockRepository.loadAllUsers() } returns Result.Success(emptyList())

        viewModel.processIntent(AuthenticationIntent.Init(server))
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 1) { mockRepository.updateBaseUrl(server) }
        assertThat(viewModel.state.value).isInstanceOf(AuthenticationState.Content::class)
    }

    @Test
    fun `Init with null server skips base url update but still loads profiles`() = runTest {
        coEvery { mockRepository.loadAllUsers() } returns Result.Success(emptyList())

        viewModel.processIntent(AuthenticationIntent.Init(server = null))
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 0) { mockRepository.updateBaseUrl(any()) }
        assertThat(viewModel.state.value).isInstanceOf(AuthenticationState.Content::class)
    }

    @Test
    fun `selectProfile with null password message falls back to default authentication message`() = runTest {
        val user = mockUser("1")

        coEvery { mockRepository.authenticateUser(user, null) } returns Result.Error(Exception(null as String?))

        viewModel.processIntent(AuthenticationIntent.SelectProfile(user))
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertThat(state).isInstanceOf(AuthenticationState.Error::class)
        assertThat((state as AuthenticationState.Error).message).isEqualTo("Authentication failed")
    }

    @Test
    fun `selectProfile from non-Content state transitions to Loading`() = runTest {
        val user = mockUser("1")
        coEvery { mockRepository.authenticateUser(user, null) } returns Result.Success(user)

        // Force the state away from Content: failed initial load leaves Error state.
        coEvery { mockRepository.loadAllUsers() } returns Result.Error(Exception("Network down"))
        viewModel.processIntent(AuthenticationIntent.LoadProfiles)
        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.state.value).isInstanceOf(AuthenticationState.Error::class)

        viewModel.effect.test {
            viewModel.processIntent(AuthenticationIntent.SelectProfile(user))
            testDispatcher.scheduler.advanceUntilIdle()

            // Non-Content branch maps to Loading; successful authentication emits
            // NavigateToMain without touching state, so the state stays Loading.
            assertThat(viewModel.state.value).isEqualTo(AuthenticationState.Loading)
            assertThat(awaitItem()).isEqualTo(AuthenticationEffect.NavigateToMain)
        }
    }

    @Test
    fun `selectProfile with user requiring password prompts for password when password missing`() = runTest {
        val user = mockUser("1", password = true)

        viewModel.effect.test {
            viewModel.processIntent(AuthenticationIntent.SelectProfile(user, password = null))
            testDispatcher.scheduler.advanceUntilIdle()

            val effect = awaitItem()
            assertThat(effect).isEqualTo(AuthenticationEffect.PromptPassword(user))
        }
    }

    @Test
    fun `selectProfile with user requiring password authenticates with saved password without prompting`() = runTest {
        val user = mockUser("1", password = true)
        coEvery { mockRepository.getSavedPassword("1") } returns "saved-secret"
        coEvery { mockRepository.authenticateUser(user, "saved-secret") } returns Result.Success(user)

        viewModel.effect.test {
            viewModel.processIntent(AuthenticationIntent.SelectProfile(user, password = null))
            testDispatcher.scheduler.advanceUntilIdle()

            val effect = awaitItem()
            assertThat(effect).isEqualTo(AuthenticationEffect.NavigateToMain)
        }
        coVerify(exactly = 1) { mockRepository.authenticateUser(user, "saved-secret") }
    }
}
