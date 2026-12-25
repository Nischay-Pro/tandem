package app.tandemforactual.ui.feature.accounts

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.WithNumberKeypad
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class LoanPaymentMessageTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L }))
    private val observing = databases.scope()
    private val loan = LiveAccountSummary("loan", "Car loan", -900_000, AccountKind.LOAN, offBudget = true)
    private val old = "Your edit was discarded.".asUiText()

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun aLoanPaymentOpensWithoutAnOlderMessageButKeepsItsOwn() {
        with(session.planning) { observing.observe(BUDGET) }
        runBlocking {
            session.planning.saveDebtTerms(BUDGET, DebtTerms("debt", "loan", 500, 25_000, kind = DebtKind.LOAN))
            withTimeout(5_000) { while (session.planning.debtTerms.isEmpty()) delay(10) }
        }
        session.reportTransactionWriteMessage(old)
        val state = AppState().apply { selectedBudgetId = BUDGET }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                WithNumberKeypad(null) { LoanCard(state, session, loan) }
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(old, session.transactionWriteMessage)

        composeTestRule.onNodeWithText("Record a payment").performClick()
        composeTestRule.waitForIdle()
        assertNull(session.transactionWriteMessage)

        session.reportTransactionWriteMessage(old)
        composeTestRule.waitForIdle()
        assertEquals(old, session.transactionWriteMessage)
    }
}
