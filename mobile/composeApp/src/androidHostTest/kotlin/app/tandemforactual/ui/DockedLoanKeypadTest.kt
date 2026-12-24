@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.accounts.AccountDetailScreen
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val PORTRAIT = "en-rUS-w411dp-h923dp"
private const val LANDSCAPE = "en-rUS-w923dp-h411dp"

/** The real loan page: its extra payment field types on a keypad docked at the foot of the page. */
@RunWith(RobolectricTestRunner::class)
class DockedLoanKeypadTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val session = TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L })
    private val observing = databases.scope()
    private val state = AppState().apply { selectedBudgetId = BUDGET }

    @After
    fun stopSessionWork() = runBlocking { session.stopWork() }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
        composeTestRule.waitForIdle()
    }

    private fun loanPage() {
        val loan = LiveAccountSummary("loan", "Car loan", -1_084_995, AccountKind.LOAN, false)
        with(session.planning) { observing.observe(BUDGET) }
        runBlocking {
            session.planning.saveDebtTerms(BUDGET, DebtTerms("t", "loan", 525, 25_075, dueDay = 9, kind = DebtKind.LOAN))
            withTimeout(5_000) { while (session.planning.debtTerms.isEmpty()) delay(10) }
        }
        state.selectedAccountId = "loan"
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        val month = LiveBudgetMonthSummary(null, null, null, null, emptyList())
        show { AccountDetailScreen(state, navigation, listOf(loan), session, null, true, month) }
    }

    private fun assertLoanKeypadIsDocked(height: Int) {
        composeTestRule.pressNumber("Extra each month", "1")
        composeTestRule.mainClock.advanceTimeBy(1_500)
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()
        val keypad = composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).getUnclippedBoundsInRoot()
        assertTrue(
            keypad.bottom >= (height - 2).dp || keypad.left > 0.dp,
            "the keypad sits at the foot of the page or beside it: $keypad of $height",
        )
    }

    @Test
    @Config(qualifiers = PORTRAIT, fontScale = 2f)
    fun theLoanKeypadIsDockedAtTheFootAtBigText() {
        loanPage()
        assertLoanKeypadIsDocked(923)
        composeTestRule.assertFieldAndKeypadTogether("Extra each month", 411, 923)
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun theLoanKeypadIsDockedAtTheFootOfAPhone() {
        loanPage()
        assertLoanKeypadIsDocked(923)
        composeTestRule.assertFieldAndKeypadTogether("Extra each month", 411, 923)
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theLoanKeypadIsDockedAtTheFootOfALandscapePhone() {
        loanPage()
        assertLoanKeypadIsDocked(411)
        composeTestRule.assertFieldAndKeypadTogether("Extra each month", 923, 411)
    }
}
