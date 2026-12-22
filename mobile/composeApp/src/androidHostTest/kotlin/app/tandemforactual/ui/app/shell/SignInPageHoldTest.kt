package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.ActualLoginMethodOption
import app.tandemforactual.api.client.ActualLoginMethods
import app.tandemforactual.ui.core.session.FIRST_SERVER
import app.tandemforactual.ui.core.session.SECOND_SERVER
import app.tandemforactual.ui.core.session.SavedServerRig
import app.tandemforactual.ui.core.session.beginAddingServer
import app.tandemforactual.ui.core.session.finishAddingServer
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.onboarding.SignInScreen
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SignInPageHoldTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val session = SavedServerRig().session
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    @Test
    fun theOtherServersAddressStaysUntilTheSignInPageHasGone() {
        var pageShows by mutableStateOf(true)
        composeTestRule.setContent { if (pageShows) ReleaseSignInPage(session) }

        val added = runBlocking { session.holdSignInPage(true, { it }) { true } }

        assertTrue(added)
        assertNull(serverAddressToPutBack(AppRoute.SWITCH_BUDGET, SECOND_SERVER, session))
        pageShows = false
        composeTestRule.waitForIdle()
        assertFalse(session.isFinishingSignIn)
        assertEquals(FIRST_SERVER, serverAddressToPutBack(AppRoute.SWITCH_BUDGET, SECOND_SERVER, session))
    }

    @Test
    fun aSignInThatFailsOrFinishesElsewhereHoldsNothing() =
        runBlocking {
            session.holdSignInPage(true, { it }) {
                assertTrue(isFinishingSignIn)
                false
            }
            assertFalse(session.isFinishingSignIn)

            assertFailsWith<IllegalStateException> { session.holdSignInPage(true, { true }) { error("lost") } }
            assertFalse(session.isFinishingSignIn)

            session.holdSignInPage(false, { it }) { true }
            assertFalse(session.isFinishingSignIn)
        }

    @Test
    fun aFinishedSignInKeepsThePageAsItWasInsteadOfOfferingToStartAgain() {
        val state =
            AppState().apply {
                serverUrl = SECOND_SERVER
                selectedBudgetId = "open"
                hasCompletedSyncOnboarding = true
            }
        runBlocking { session.beginAddingServer() }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SignInScreen(state, session, navigation, {}, {}) { null }
            }
        }
        composeTestRule.waitUntil(WAIT_MILLIS) { session.actualLoginMethods != null }
        session.actualLoginMethods =
            ActualLoginMethods(
                apiKeys = false,
                bootstrapped = true,
                loginMethod = "openid",
                availableLoginMethods = listOf(ActualLoginMethodOption("openid", "OpenID", true)),
            )
        composeTestRule.onNodeWithText("Continue with OpenID").assertExists()

        runBlocking {
            session.holdSignInPage(true, { it }) {
                finishAddingServer()
                true
            }
        }

        composeTestRule.onNodeWithText("Signing in").assertExists()
        composeTestRule.onNodeWithText("02 / 04").assertExists()
        composeTestRule.onNodeWithText("Continue with OpenID").assertDoesNotExist()
        composeTestRule.onNodeWithText("Checking sign-in options…").assertDoesNotExist()
    }

    private companion object {
        const val WAIT_MILLIS = 5_000L
    }
}
