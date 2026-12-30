package app.tandemforactual.ui.feature.sync

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.NETWORK_ERROR_CODE
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.session.SyncPresentationState
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.pendingTransactionWrite
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class PendingChangesOfflineTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val session = TandemMobileSession(TandemApiClient(), null, { 0L })
    private val state = AppState().apply { selectedBudgetId = "budget-1" }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private fun show(
        transactions: List<TransactionItem> = emptyList(),
        onSyncNow: () -> Unit = {},
    ) = composeTestRule.setContent {
        TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
            PendingChangesScreen(state, session, navigation, transactions, null, emptyList(), onSyncNow)
        }
    }

    @Test
    fun aSyncThatFailsSaysWhyBesideTheButton() {
        session.pendingWrites = listOf(pendingTransactionWrite())
        session.isServerReachable = true
        show {
            session.isServerReachable = false
            session.syncPresentation = SyncPresentationState().failed(REASON.asUiText(), NETWORK_ERROR_CODE)
        }
        composeTestRule.onNodeWithText(REASON).assertDoesNotExist()

        composeTestRule.onNodeWithText("Sync 1 change").performClick()

        composeTestRule.onNodeWithText(REASON).assertExists()
        composeTestRule.onNodeWithText("Try connecting again").assertExists()
        composeTestRule.onNodeWithText("1 change is saved on this device. It syncs when you reconnect.").assertExists()
    }

    @Test
    fun aSyncUnderWayHidesAnEarlierFailure() {
        session.pendingWrites = listOf(pendingTransactionWrite())
        session.syncPresentation = SyncPresentationState(isSyncing = true, error = REASON.asUiText())
        show()

        composeTestRule.onNodeWithText("Syncing…").assertExists()
        composeTestRule.onNodeWithText(REASON).assertDoesNotExist()
    }

    @Test
    fun anEmptyQueueOfflineIsNotCalledUpToDate() {
        session.isServerReachable = false
        show()

        composeTestRule.onNodeWithText("Nothing waiting to sync.").assertExists()
        composeTestRule.onNodeWithText("Every change on this device is in Actual.").assertDoesNotExist()
    }

    @Test
    fun changesOnlyTheCopyHoldsAreCountedInARowUnderTheListedOnes() {
        val write = pendingTransactionWrite()
        session.pendingWrites = listOf(write)
        session.unsentInCopy = mapOf("budget-1" to 2)
        session.notInCopy = mapOf("budget-1" to setOf(write.operationId))
        show()

        composeTestRule.onNodeWithText("3 WAITING TO SYNC").assertExists()
        composeTestRule.onNodeWithText("2 more changes saved on this device").assertExists()
    }

    private fun showCostco() {
        session.pendingWrites = listOf(pendingTransactionWrite())
        show(transactions = listOf(TransactionItem("Costco Gas", "Fuel", "Today", -4_000L, "", recordId = "transaction-1")))
    }

    @Test
    fun aPendingTransactionRowHidesThePayeeWhileNamesAreHidden() {
        state.privacyModeEnabled = true
        state.privacyMaskNames = true
        showCostco()

        composeTestRule.onAllNodesWithText("Costco Gas", useUnmergedTree = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText(MASKED_NAME, useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun aPendingTransactionRowNamesThePayeeWhileNamesAreShown() {
        showCostco()

        composeTestRule.onAllNodesWithText("Costco Gas", useUnmergedTree = true).assertCountEquals(1)
    }

    private companion object {
        const val REASON = "You’re offline."
    }
}
