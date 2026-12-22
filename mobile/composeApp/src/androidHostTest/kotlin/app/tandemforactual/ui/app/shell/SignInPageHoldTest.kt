package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import app.tandemforactual.ui.core.session.startActualOpenIdSignIn
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.onboarding.SignInScreen
import io.ktor.client.engine.mock.toByteArray
import java.net.URI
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

    private val rig = SavedServerRig()
    private val session = rig.session
    private val returnAddress = Regex(""""returnUrl":"([^"]+)"""")
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    @Test
    fun theOtherServersAddressStaysUntilTheSignInPageHasGone() {
        var pageShows by mutableStateOf(true)
        composeTestRule.setContent { if (pageShows) ReleaseSignInPage(session) }
        composeTestRule.waitForIdle()

        val added = runBlocking { session.holdSignInPage({ it }) { true } }

        assertTrue(added)
        assertNull(serverAddressToPutBack(AppRoute.SWITCH_BUDGET, SECOND_SERVER, session))
        pageShows = false
        composeTestRule.waitForIdle()
        assertFalse(session.isFinishingSignIn)
        assertEquals(FIRST_SERVER, serverAddressToPutBack(AppRoute.SWITCH_BUDGET, SECOND_SERVER, session))
    }

    @Test
    fun aSignInThatFailsHoldsNothing() {
        composeTestRule.setContent { ReleaseSignInPage(session) }
        composeTestRule.waitForIdle()

        runBlocking {
            session.holdSignInPage({ it }) {
                assertTrue(isFinishingSignIn)
                false
            }
            assertFalse(session.isFinishingSignIn)

            assertFailsWith<IllegalStateException> { session.holdSignInPage({ true }) { error("lost") } }
            assertFalse(session.isFinishingSignIn)
        }
    }

    @Test
    fun aPageStillClosingDoesntReleaseTheOneOpenedAfterIt() {
        var oldShows by mutableStateOf(true)
        composeTestRule.setContent {
            if (oldShows) ReleaseSignInPage(session)
            ReleaseSignInPage(session)
        }
        composeTestRule.waitForIdle()
        runBlocking { session.holdSignInPage({ it }) { true } }

        oldShows = false
        composeTestRule.waitForIdle()

        assertTrue(session.isFinishingSignIn)
    }

    @Test
    fun anAnswerThatComesBehindTheLockScreenHoldsNothing() {
        val shell =
            AppShellState(
                mutableStateListOf(
                    AppRouteEntry(AppRoute.SWITCH_BUDGET, 0),
                    AppRouteEntry(AppRoute.SERVER_ADDRESS, 1),
                    AppRouteEntry(AppRoute.SIGN_IN, 2),
                ),
                mutableStateOf(3L),
                mutableStateOf(""),
                mutableStateOf(false),
            )
        shell.sessionRestoreComplete = true
        val leaving = navigation.copy(backToList = { shell.backStack.removeRange(1, shell.backStack.size) })
        val state = AppState().apply { serverUrl = SECOND_SERVER }
        composeTestRule.setContent { OpenIdReturnEffect(state, shell, session, leaving) }
        val returnUrl =
            runBlocking {
                session.beginAddingServer()
                session.startActualOpenIdSignIn(SECOND_SERVER, "Phone")
                val sent = rig.requests.map { it.body.toByteArray().decodeToString() }
                sent.firstNotNullOf { returnAddress.find(it) }.groupValues[1]
            }

        URI("$returnUrl/openid-cb?token=new-token").toURL().openConnection().getHeaderField("Location")

        composeTestRule.waitUntil(WAIT_MILLIS) { shell.backStack.size == 1 }
        assertFalse(session.isFinishingSignIn)
        assertEquals(FIRST_SERVER, serverAddressToPutBack(AppRoute.SWITCH_BUDGET, state.serverUrl, session))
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
                ReleaseSignInPage(session)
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
            session.holdSignInPage({ it }) {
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
