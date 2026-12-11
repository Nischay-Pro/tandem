package app.tandemforactual.ui.feature.accounts

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.ForeignFeeSplit
import app.tandemforactual.data.planning.ForeignTransactionFee
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.newPlanningTestDatabase
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class AccountForeignFeeSectionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database = newPlanningTestDatabase()
    private val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
    private val observing = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val state =
        AppState().apply {
            selectedBudgetId = BUDGET
            budgetDisplaySettings = BudgetDisplaySettings("USD", "$", 2, "comma-dot", false, null, false)
        }
    private val card = LiveAccountSummary("visa", "Travel card", -12_000L, AccountKind.CREDIT_CARD, offBudget = false)
    private val month =
        LiveBudgetMonthSummary(
            null,
            null,
            null,
            null,
            listOf(
                LiveCategoryGroupSummary("bills", "Bills", listOf(LiveCategorySummary("fees", "Bank fees", 0, 0, 0))),
                LiveCategoryGroupSummary("income", "Income", listOf(LiveCategorySummary("salary", "Salary", 0, 0, 0)), isIncome = true),
            ),
        )

    @AfterTest
    fun close() {
        observing.cancel()
        database.close()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun theCardsFeeIsEditedAndSavedWithUndo() {
        with(session.planning) { observing.observe(BUDGET) }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AccountForeignFeeSection(card, null, month, state, session)
            }
        }

        composeTestRule.onNodeWithText("Foreign transaction fee").assertExists()
        composeTestRule.onNodeWithText("Not set. Add what this account charges for purchases in another currency.").assertExists()
        composeTestRule.onNodeWithText("Fee and how it’s recorded").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription("Percent of each purchase").performTextReplacement("101")
        composeTestRule.onNodeWithText("Save fee").performClick()
        composeTestRule.onNodeWithText("Enter a percent from 0 to 100, such as 3 or 2.75.").performScrollTo().assertExists()

        composeTestRule.onNodeWithContentDescription("Percent of each purchase").performTextReplacement("2.5")
        composeTestRule.onNodeWithContentDescription("Flat fee per purchase in USD").performTextReplacement("0.50")
        composeTestRule.onNodeWithText("Own line").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Fee category").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, composeTestRule.onAllNodesWithText("Salary").fetchSemanticsNodes().size)
        composeTestRule.onNodeWithText("Bank fees").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Save fee").performClick()

        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice != null }
        val saved = ForeignTransactionFee("visa", 250, 50L, ForeignFeeSplit.SEPARATE, "fees")
        composeTestRule.waitUntil(5_000) { session.planning.foreignTransactionFees["visa"] == saved }
        composeTestRule.onNodeWithText("2.5% + $0.50 · Own line · Bank fees").assertExists()
    }

    private companion object {
        const val BUDGET = "budget-1"
    }
}
