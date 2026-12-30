package app.tandemforactual.ui.feature.sync

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.BulkTransactionEdit
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.applyBulkEdit
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_history_undo_done
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val BUDGET_ID = "budget-1"

@RunWith(RobolectricTestRunner::class)
class WaitingUndoDialogTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val repository = LocalBudgetRepository(database) { 100L }
    private val session = TandemMobileSession(TandemApiClient(), database, { 100L })
    private val state = AppState().apply { selectedBudgetId = BUDGET_ID }

    private fun entry(id: String) =
        RemoteBudgetRecord(
            budgetId = BUDGET_ID,
            recordType = "transaction",
            recordId = id,
            revision = "revision-$id",
            bodyJson = """{"id":"$id","date":"2026-11-01","account":"checking","amount":-1250,"cleared":false}""",
            generation = "generation-1",
            recordDate = "2026-11-01",
            accountId = "checking",
            amountMinor = -1250L,
            budgetMonth = "2026-11",
        )

    private fun queued() = runBlocking { repository.readPendingWrites(BUDGET_ID).filter { it.status == "queued" } }

    private fun waitFor(text: String) =
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun undoInTheDialogTakesTheWaitingChangesOutOfTheQueue() {
        runBlocking {
            repository.applyFullSnapshot(BUDGET_ID, "generation-1", "cursor-1", null, listOf(entry("lunch"), entry("fuel")))
            session.transactions.applyBulkEdit(BUDGET_ID, listOf("lunch", "fuel"), BulkTransactionEdit.SetCleared(true))
        }
        assertEquals(2, queued().size)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { ChangeHistoryScreen(state, session) }
        }
        waitFor("2 transactions")

        composeTestRule.onNodeWithText("Undo this change").performScrollTo().performClick()
        composeTestRule.onNode(hasText("Undo") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()

        composeTestRule.waitUntil(5_000) { queued().isEmpty() }
        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice?.message == uiText(Res.string.sync_history_undo_done) }
    }
}
