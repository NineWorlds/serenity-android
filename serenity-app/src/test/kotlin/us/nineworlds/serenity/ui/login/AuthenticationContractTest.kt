package us.nineworlds.serenity.ui.login

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import io.mockk.coEvery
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
import us.nineworlds.serenity.common.repository.Result
import us.nineworlds.serenity.common.rest.SerenityClient
import us.nineworlds.serenity.common.rest.SerenityUser
import us.nineworlds.serenity.core.repository.LoginRepository

@OptIn(ExperimentalCoroutinesApi::class)
class AuthenticationContractTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    private val mockRepository: LoginRepository = mockk(relaxed = true)
    private val mockClient: SerenityClient = mockk(relaxed = true)

    private lateinit var viewModel: AuthenticationViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        viewModel = AuthenticationViewModel(
            repository = mockRepository,
            client = mockClient,
            scope = testScope,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `loadProfiles loads users and updates state to Content`() = runTest {
        val user1: SerenityUser = mockk(relaxed = true) {
            every { userId } returns "1"
            every { userName } returns "User1"
        }
        val user2: SerenityUser = mockk(relaxed = true) {
            every { userId } returns "2"
            every { userName } returns "User2"
        }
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
        val user: SerenityUser = mockk(relaxed = true) {
            every { hasPassword() } returns false
            every { userId } returns "1"
        }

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
        val user: SerenityUser = mockk(relaxed = true) {
            every { hasPassword() } returns false
        }

        coEvery { mockRepository.authenticateUser(user, null) } returns Result.Error(Exception("Auth failed"))

        viewModel.processIntent(AuthenticationIntent.SelectProfile(user))
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertThat(state).isInstanceOf(AuthenticationState.Error::class)
    }

    @Test
    fun `selectProfile with user requiring password prompts for password when password missing`() = runTest {
        val user: SerenityUser = mockk(relaxed = true) {
            every { hasPassword() } returns true
        }

        viewModel.effect.test {
            viewModel.processIntent(AuthenticationIntent.SelectProfile(user, password = null))
            testDispatcher.scheduler.advanceUntilIdle()

            val effect = awaitItem()
            assertThat(effect).isEqualTo(AuthenticationEffect.PromptPassword(user))
        }
    }
}
