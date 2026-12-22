package app.tandemforactual.ui.feature.transactions

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetChange
import app.tandemforactual.data.store.BudgetChangePage
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.applyChangePage
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.seedCachedBudget
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TransactionDeletedInActualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database: TandemDatabase = newDatabase()
    private val repository = LocalBudgetRepository(database) { 1_000L }

    @After
    fun closeDatabase() = database.close()

    private fun seed(withPendingWrite: Boolean) =
        runBlocking { seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite) }

    private fun deleteInActual() =
        runBlocking {
            repository.applyChangePage(
                BudgetChangePage(
                    budgetId = "budget-1",
                    generation = "generation-1",
                    fromCursor = "cursor-1",
                    nextCursor = "cursor-2",
                    changes = listOf(BudgetChange.Delete("budget-1", "transaction", "txn-1", revision = null)),
                ),
            )
        }

    @Test
    fun openDetailsSayTheTransactionIsGone() {
        seed(withPendingWrite = false)
        val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
        val state =
            AppState().apply {
                selectedBudgetId = "budget-1"
                selectedTransactionRecordId = "txn-1"
                selectedTransactionIsLive = true
                selectedTransactionAmountMinor = 1_000L
            }
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionDetailScreen(state, session, navigation, merchantIconMatcher = null)
            }
        }
        composeTestRule.onNode(hasContentDescription("Synced to Actual")).assertExists()

        deleteInActual()
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("No longer in Actual").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNode(hasContentDescription("Synced to Actual")).assertDoesNotExist()
        composeTestRule.onNode(hasText("Edit", substring = true) and hasText("transaction", substring = true)).assertDoesNotExist()
        composeTestRule.onNodeWithText("Add again").assertDoesNotExist()
    }

    @Test
    fun anEditStillWaitingKeepsTheDetails() {
        seed(withPendingWrite = true)
        deleteInActual()

        assertFalse(runBlocking { repository.isDeletedInActual("budget-1", "txn-1") })
    }

    @Test
    fun onlyARecordActualDeletedCounts() =
        runBlocking {
            seed(withPendingWrite = false)
            assertFalse(repository.isDeletedInActual("budget-1", "txn-1"))
            assertFalse(repository.isDeletedInActual("budget-1", "never-synced"))
            deleteInActual()
            assertTrue(repository.isDeletedInActual("budget-1", "txn-1"))

            val dao = database.budgetRecordDao()
            val deleted = checkNotNull(dao.find("budget-1", "transaction", "txn-1"))
            dao.put(deleted.copy(localDeleted = true))
            assertEquals(false, repository.isDeletedInActual("budget-1", "txn-1"))
        }
}
