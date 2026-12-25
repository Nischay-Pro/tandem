package app.tandemforactual.ui.feature.transactions

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetChange
import app.tandemforactual.data.store.BudgetChangePage
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.applyChangePage
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.seedCachedBudget
import app.tandemforactual.ui.core.session.staleOrPostedBillMessage
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_transaction_stale_edit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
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

    private fun showDetails() {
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
    }

    private fun awaitDeleted() =
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("No longer in Actual").fetchSemanticsNodes().isNotEmpty()
        }

    @Test
    fun openDetailsSayTheTransactionIsGone() {
        showDetails()

        deleteInActual()
        awaitDeleted()

        composeTestRule.onNode(hasContentDescription("Synced to Actual")).assertDoesNotExist()
        composeTestRule.onNode(hasText("Edit", substring = true) and hasText("transaction", substring = true)).assertDoesNotExist()
        composeTestRule.onNodeWithText("Add again").assertDoesNotExist()
    }

    private fun showRestoredDetail(
        budgetId: String,
        recordId: String = "",
        onBack: () -> Unit = {},
    ) {
        val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
        val state =
            AppState().apply {
                selectedBudgetId = budgetId
                selectedTransactionRecordId = recordId
                selectedTransactionIsLive = recordId.isNotBlank()
                selectedTransactionAmountMinor = if (recordId.isBlank()) null else 1_000L
            }
        val navigation =
            AppNavigation(
                open = {},
                reset = {},
                replaceTop = {},
                newTransaction = {},
                selectTab = {},
                back = {},
                backToList = onBack,
            )
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionDetailScreen(state, session, navigation, merchantIconMatcher = null)
            }
        }
    }

    @Test
    fun aClearedSelectionWithAnOpenBudgetIsNeutralAndLeadsBackToTheList() {
        var backToList = 0
        showRestoredDetail("budget-1", onBack = { backToList++ })

        composeTestRule.onNodeWithText("Transaction unavailable").assertExists()
        composeTestRule.onNodeWithText("No longer in Actual").assertDoesNotExist()
        composeTestRule.onNodeWithText("Choose budget").assertDoesNotExist()
        composeTestRule.onNodeWithText("Back").performClick()

        assertEquals(1, backToList)
    }

    @Test
    fun noBudgetOpenOffersChooseBudget() {
        showRestoredDetail("")

        composeTestRule.onNodeWithText("Transaction unavailable").assertExists()
        composeTestRule.onNodeWithText("Choose budget").assertExists()
        composeTestRule.onNodeWithText("Back").assertDoesNotExist()
    }

    @Test
    fun aMissingEntryIsNeverCalledDeletedAndLeadsBackToTheList() {
        seed(withPendingWrite = false)
        var backToList = 0
        showRestoredDetail("budget-1", "txn-9", onBack = { backToList++ })
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("Transaction unavailable").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithText("No longer in Actual").assertDoesNotExist()
        composeTestRule.onNodeWithText("Back").performClick()

        assertEquals(1, backToList)
    }

    @Test
    fun anEntryDeletedInActualSaysSoAndLeadsBack() {
        seed(withPendingWrite = false)
        deleteInActual()
        var backToList = 0
        showRestoredDetail("budget-1", "txn-1", onBack = { backToList++ })
        awaitDeleted()

        composeTestRule.onNodeWithText("Back").performClick()

        assertEquals(1, backToList)
    }

    @Test
    fun savingAnEditOfAnEntryDeletedElsewhereSaysItWasDeletedNotThatItIsOutOfDate() {
        seed(withPendingWrite = false)
        deleteInActual()

        val message =
            runBlocking {
                repository.staleOrPostedBillMessage("budget-1", "txn-1", uiText(Res.string.session_transaction_stale_edit))
            }

        val text = runBlocking { message.load(maskNames = false) }
        assertEquals("This transaction was deleted, so it can’t be opened or edited any more.", text)
    }

    @Test
    fun aDeleteMadeBesideTheOpenDetailsShowsOnceActualHasIt() {
        showDetails()
        val dao = database.budgetRecordDao()

        runBlocking {
            dao.put(checkNotNull(dao.find("budget-1", "transaction", "txn-1")).copy(localDeleted = true))
            delay(500)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("No longer in Actual").assertDoesNotExist()

        deleteInActual()
        runBlocking { dao.clearLocalOverlay("budget-1", "transaction", "txn-1") }
        awaitDeleted()
    }

    @Test
    fun anEditStillWaitingKeepsTheDetails() {
        seed(withPendingWrite = true)
        deleteInActual()

        assertFalse(stored().deletedInActual)
    }

    @Test
    fun onlyARecordActualDeletedCounts() {
        seed(withPendingWrite = false)
        assertFalse(stored().deletedInActual)

        deleteInActual()

        assertTrue(stored().deletedInActual)
        assertFalse(stored().copy(localDeleted = true).deletedInActual)
    }

    private fun stored(): BudgetRecordEntity = runBlocking { checkNotNull(repository.findRecord("budget-1", "transaction", "txn-1")) }
}
