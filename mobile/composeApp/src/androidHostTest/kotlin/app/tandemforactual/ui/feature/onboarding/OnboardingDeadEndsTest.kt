package app.tandemforactual.ui.feature.onboarding

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.PresentedCertificate
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TrustedCertificates
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.clearActualLoginMethodState
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OnboardingDeadEndsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @After
    fun forgetTrust() = TrustedCertificates.restore(null)

    private var serverAnswers = false

    private val loginMethodsClient =
        TandemApiClient(
            http =
                HttpClient(
                    MockEngine { request ->
                        val body =
                            when (request.url.encodedPath) {
                                "/account/needs-bootstrap" -> NEEDS_BOOTSTRAP
                                "/account/login-methods" -> LOGIN_METHODS
                                else -> null
                            }
                        val status =
                            when {
                                !serverAnswers -> HttpStatusCode.ServiceUnavailable
                                body == null -> HttpStatusCode.NotFound
                                else -> HttpStatusCode.OK
                            }
                        respond(body.orEmpty(), status, headersOf(HttpHeaders.ContentType, "application/json"))
                    },
                ),
        )

    private fun showSignIn(session: TandemMobileSession) {
        val state = AppState().apply { serverUrl = "https://budget.home" }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SignInScreen(state, session, noOpNavigation(), {}, {}) { PresentedCertificate("budget.home", "AA:BB") }
            }
        }
        composeTestRule.waitUntil(5_000) { session.signInError != null }
    }

    @Test
    fun trustingTheCertificateFinishesCheckingSignInOptions() {
        val session = TandemMobileSession(loginMethodsClient, null, { 0L })
        showSignIn(session)
        serverAnswers = true
        composeTestRule
            .onNodeWithText("Trust this certificate for this server")
            .performScrollTo()
            .performClick()
        composeTestRule.waitUntil(5_000) { session.actualLoginMethods != null }
        composeTestRule.waitForIdle()
        assertTrue(TrustedCertificates.trusts("budget.home", "AA:BB"))
        assertNull(session.signInError)
        composeTestRule.onNodeWithText("Actual password").assertExists()
        composeTestRule.onNodeWithText("Checking sign-in options…").assertDoesNotExist()
        composeTestRule.onNodeWithText("Trust this certificate for this server").assertDoesNotExist()
    }

    @Test
    fun signInOptionsLeftUncheckedOfferTryAgain() {
        val session = TandemMobileSession(loginMethodsClient, null, { 0L })
        showSignIn(session)
        session.clearActualLoginMethodState()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Checking sign-in options…").assertDoesNotExist()
        composeTestRule.onNodeWithText("Couldn’t check sign-in options. Check the address and try again.").assertExists()
        serverAnswers = true
        composeTestRule
            .onNodeWithText("Try again")
            .performScrollTo()
            .performClick()
        composeTestRule.waitUntil(5_000) { session.actualLoginMethods != null }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Actual password").assertExists()
    }

    private fun signedInWithoutBudgets(): TandemMobileSession {
        val apiClient = TandemApiClient()
        runBlocking {
            apiClient.restoreStoredSession(
                """{"serverUrl":"https://budget.home","token":"t","deviceId":"d","principalId":"p","budgetIds":[]}""",
            )
        }
        return TandemMobileSession(apiClient, null, { 0L }).apply { budgetCatalogLoaded = true }
    }

    private fun showChooser(
        state: AppState,
        session: TandemMobileSession,
        onOpen: (BudgetCatalogItem) -> Unit = {},
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                BudgetChooserScreen(state, session, noOpNavigation(), {}, {}, onOpen)
            }
        }
    }

    @Test
    fun aServerWithNoBudgetsOffersToStartOne() {
        val session = signedInWithoutBudgets()
        var opened: BudgetCatalogItem? = null
        showChooser(AppState(), session) { opened = it }
        composeTestRule.onNodeWithText("No budgets available").assertExists()
        composeTestRule
            .onNodeWithText("New budget")
            .performScrollTo()
            .performClick()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("Our budget")
        composeTestRule.onNodeWithText("Create").performClick()
        composeTestRule.waitUntil(5_000) {
            composeTestRule
                .onAllNodesWithText("Couldn’t create the budget. Check your connection and try again.")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertNull(opened)
    }

    @Test
    fun aReadOnlyServerWithNoBudgetsDoesNotOfferToStartOne() {
        val state = AppState().apply { lockEditing = true }
        showChooser(state, signedInWithoutBudgets())
        composeTestRule.onNodeWithText("No budgets available").assertExists()
        composeTestRule.onNodeWithText("New budget").assertDoesNotExist()
    }

    private fun noOpNavigation() =
        AppNavigation(
            open = {},
            reset = {},
            replaceTop = {},
            newTransaction = {},
            selectTab = {},
            back = {},
            backToList = {},
        )

    private companion object {
        const val NEEDS_BOOTSTRAP = """{"status":"ok","data":{"bootstrapped":true,"loginMethod":"password"}}"""
        const val LOGIN_METHODS = """{"status":"ok","methods":[{"method":"password","displayName":"Password","active":1}]}"""
    }
}
