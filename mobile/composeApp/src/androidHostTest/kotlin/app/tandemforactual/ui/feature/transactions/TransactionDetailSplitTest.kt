package app.tandemforactual.ui.feature.transactions

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class TransactionDetailSplitTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val parent =
        BudgetRecordEntity(
            budgetId = "budget",
            recordType = "transaction",
            recordId = "parent",
            remoteJson =
                """{"id":"parent","amount":-5000,"isParent":true,"subtransactions":[""" +
                    """{"id":"c1","amount":-3000,"category":"food"},{"id":"c2","amount":-2000,"category":"home"}]}""",
            remoteRevision = "revision",
            localJson = null,
            localDeleted = false,
            remoteDeleted = false,
            syncGeneration = "generation",
            recordDate = "2026-11-24",
            accountId = "checking",
            categoryId = null,
            payeeId = null,
            amountMinor = -5000,
            budgetMonth = null,
            isParent = true,
        )

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun aSplitReadsSplitForItsCategoryAndShowsSignedPartAmounts() {
        val state =
            AppState().apply {
                selectedBudgetId = "budget"
                selectedTransactionRecordId = "parent"
                selectedTransactionIsLive = true
                selectedTransactionAmountMinor = -5_000L
            }
        val session = TandemMobileSession(TandemApiClient(), null, { 0L }).apply { transactionRecords = listOf(parent) }
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionDetailScreen(state, session, navigation, merchantIconMatcher = null)
            }
        }

        composeTestRule.onAllNodesWithText("Split", useUnmergedTree = true).assertCountEquals(2)
        composeTestRule.onNodeWithText(state.formatCurrency(-3_000), useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText(state.formatCurrency(-2_000), useUnmergedTree = true).assertExists()
    }
}
