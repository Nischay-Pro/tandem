package app.tandemforactual.ui.feature.transactions

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.record
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertNull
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

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun aSplitShowsTheAccountAPartMovesMoneyToAndTheAmountLeftToAssign() {
        val state =
            AppState().apply {
                selectedBudgetId = "budget"
                selectedTransactionRecordId = "parent"
                selectedTransactionIsLive = true
                selectedTransactionAmountMinor = -5_000L
            }
        val split =
            parent.copy(
                remoteJson =
                    """{"id":"parent","amount":-5000,"isParent":true,"subtransactions":[""" +
                        """{"id":"c1","amount":-3000,"category":"food"},{"id":"c2","amount":-1500,"payee":"to-savings"}]}""",
            )
        val session =
            TandemMobileSession(TandemApiClient(), null, { 0L }).apply {
                transactionRecords = listOf(split)
                accountRecords = listOf(record("account", "savings", "Rainy day", """{"id":"savings","name":"Rainy day"}"""))
                payeeRecords = listOf(record("payee", "to-savings", json = """{"id":"to-savings","transfer_acct":"savings"}"""))
            }
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionDetailScreen(state, session, navigation, merchantIconMatcher = null)
            }
        }

        composeTestRule.onNodeWithText("Rainy day", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("Transfer", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("Left to split", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText(state.formatCurrency(-500), useUnmergedTree = true).assertExists()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun openingOnePartShowsTheWholeSplit() {
        val state =
            AppState().apply {
                selectedBudgetId = "budget"
                selectedTransactionRecordId = "c1"
                selectedTransactionIsLive = true
                selectedTransactionAmountMinor = -3_000L
                selectedTransactionCategoryId = "food"
                selectedTransactionIsTransfer = true
            }
        val session = TandemMobileSession(TandemApiClient(), null, { 0L }).apply { transactionRecords = listOf(parent) }
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionDetailScreen(state, session, navigation, merchantIconMatcher = null)
            }
        }

        composeTestRule.onNodeWithText(state.formatCurrency(-5_000), useUnmergedTree = true).assertExists()
        composeTestRule.onAllNodesWithText("Split", useUnmergedTree = true).assertCountEquals(2)
        assertEquals("parent", state.selectedTransactionRecordId)
        assertEquals("", state.selectedTransactionCategoryId)
        assertEquals(false, state.selectedTransactionIsTransfer)
        assertNull(state.transactionSplit)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun addAgainKeepsEveryPartAndDeleteAsksFirst() {
        val state =
            AppState().apply {
                selectedBudgetId = "budget"
                selectedTransactionRecordId = "parent"
                selectedTransactionIsLive = true
                selectedTransactionAmountMinor = -5_000L
                selectedTransactionAccountId = "checking"
            }
        val session = TandemMobileSession(TandemApiClient(), null, { 0L }).apply { transactionRecords = listOf(parent) }
        val opened = mutableListOf<String?>()
        val navigation =
            AppNavigation(
                open = {},
                reset = {},
                replaceTop = {},
                newTransaction = { opened += it },
                selectTab = {},
                back = {},
                backToList = {},
            )
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionDetailScreen(state, session, navigation, merchantIconMatcher = null)
            }
        }

        composeTestRule.onNodeWithText("Add again").performScrollTo().performClick()
        assertEquals(listOf<String?>("checking"), opened)
        assertEquals(listOf("food", "home"), state.transactionSplit?.lines?.map { it.categoryId })
        assertEquals(listOf(null, null), state.transactionSplit?.lines?.map { it.id })
        assertEquals("", state.newTransactionCategoryId)

        composeTestRule.onNodeWithText("Delete").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Are you sure you want to delete the transaction?").assertIsDisplayed()
        composeTestRule.onNode(hasText("Cancel") and hasAnyAncestor(isDialog())).performClick()
        composeTestRule.onNode(isDialog()).assertDoesNotExist()
    }
}
