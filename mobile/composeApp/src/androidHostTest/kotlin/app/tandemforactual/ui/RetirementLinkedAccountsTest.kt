package app.tandemforactual.ui

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.retirement.RetirementSetupScreen
import kotlin.test.Test
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RetirementLinkedAccountsTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
    private val observing = databases.scope()
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private var backs = 0
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = { backs++ }, backToList = {})
    private val accounts =
        listOf(
            LiveAccountSummary("fid", "Fidelity", 100_000, AccountKind.OTHER, true),
            LiveAccountSummary("van", "Vanguard", 200_000, AccountKind.OTHER, true),
        )

    @Test
    fun setupLinksSeveralAccountsToOnePlan() {
        val profile = RetirementProfile(K401.id, accountIds = listOf("fid"))
        with(session.planning) { observing.observe(BUDGET) }
        runBlocking {
            session.planning.saveRetirementSetup(BUDGET, listOf("US"), listOf(profile), null)
            withTimeout(5_000) { while (session.planning.retirementProfiles != listOf(profile)) delay(10) }
        }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                RetirementSetupScreen(state, navigation, session, accounts)
            }
        }

        composeTestRule.onNodeWithText("Continue").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Pick every account that holds it, such as one at each bank.").performScrollTo().assertExists()
        composeTestRule.onNodeWithText("Fidelity").performScrollTo().assertIsOn()
        composeTestRule.onNodeWithText("Not in Actual").assertIsOff()
        composeTestRule.onNodeWithText("Vanguard").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Vanguard").assertIsOn()
        composeTestRule.onNodeWithText("Fidelity").assertIsOn()
        composeTestRule.onNodeWithText("Continue").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Finish").performClick()

        composeTestRule.waitUntil(5_000) { backs == 1 }
        composeTestRule.waitUntil(5_000) {
            session.planning.retirementProfiles
                .singleOrNull()
                ?.accountIds == listOf("fid", "van")
        }
    }

    private companion object {
        const val BUDGET = "budget-1"
    }
}
