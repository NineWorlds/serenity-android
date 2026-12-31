package us.nineworlds.serenity.activity.login

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.mockk.every
import io.mockk.mockk
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import us.nineworlds.serenity.activity.login.AuthenticationScreen
import us.nineworlds.serenity.activity.login.AuthenticationState
import us.nineworlds.serenity.common.rest.SerenityUser

@RunWith(RobolectricTestRunner::class)
class AuthenticationScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun mockUser(id: String, name: String): SerenityUser = mockk {
        every { userId } returns id
        every { userName } returns name
        every { hasPassword() } returns false
    }

    @Test
    fun `first profile card acquires focus when window gains focus`() {
        var windowFocused by mutableStateOf(false)
        val fakeWindowInfo = object : WindowInfo {
            override val isWindowFocused: Boolean
                get() = windowFocused
        }

        val profiles = listOf(
            mockUser("1", "Isabella"),
            mockUser("2", "kingargyle")
        )

        lateinit var focusManager: FocusManager

        composeTestRule.setContent {
            focusManager = LocalFocusManager.current
            CompositionLocalProvider(LocalWindowInfo provides fakeWindowInfo) {
                AuthenticationScreen(
                    state = AuthenticationState.Content(profiles = profiles),
                    onSelectProfile = {},
                    onRetry = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Simulate Android's window focus pass clearing premature focus before window focus arrives
        composeTestRule.runOnIdle {
            focusManager.clearFocus(force = true)
            windowFocused = true
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Isabella").assertIsFocused()
    }
}
