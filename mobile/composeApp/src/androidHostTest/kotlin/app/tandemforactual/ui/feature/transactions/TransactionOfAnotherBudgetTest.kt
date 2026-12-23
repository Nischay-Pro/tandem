package app.tandemforactual.ui.feature.transactions

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.seedCachedBudget
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TransactionOfAnotherBudgetTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database: TandemDatabase = newDatabase()

    @After
    fun closeDatabase() = database.close()

    @Test
    fun aTransactionThisBudgetDoesNotHoldOffersNoEditOrDelete() {
        runBlocking {
            seedCachedBudget(
                LocalBudgetRepository(database) { 1_000L },
                AppPreferencesStore(database),
                withPendingWrite = false,
            )
        }
        val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
        val state =
            AppState().apply {
                selectedBudgetId = "budget-1"
                selectedTransactionRecordId = "txn-of-another-budget"
                selectedTransactionIsLive = true
                selectedTransactionAmountMinor = 777L
                selectedTransactionAccountName = "Deleted account"
            }
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionDetailScreen(state, session, navigation, merchantIconMatcher = null)
            }
        }

        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("Transaction unavailable").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Add again").assertDoesNotExist()
        composeTestRule.onNodeWithText("Make this a schedule").assertDoesNotExist()
        composeTestRule.onNodeWithText("Delete").assertDoesNotExist()
    }
}
