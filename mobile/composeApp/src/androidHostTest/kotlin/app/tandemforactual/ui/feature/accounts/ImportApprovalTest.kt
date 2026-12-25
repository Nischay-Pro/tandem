package app.tandemforactual.ui.feature.accounts

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** To approve lists the account's transactions tagged `#unreviewed`; approving takes the tag off, with one undo. */
@RunWith(RobolectricTestRunner::class)
class ImportApprovalTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    @Test
    fun approvingOneOrAllTakesTheTagOutOfTheNotesAndUndoPutsItBack() {
        val database = databases.open()
        val repository = LocalBudgetRepository(database) { 100L }
        runBlocking { repository.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, records()) }
        val session = TandemMobileSession(TandemApiClient(), database, { 100L })
        val state = AppState().apply { selectedBudgetId = BUDGET }
        val items =
            listOf(
                TransactionItem("Corner Café", "", "Nov 1", -450L, "C", recordId = "t1"),
                TransactionItem("Bakery", "", "Nov 1", -300L, "B", recordId = "t2"),
                TransactionItem("Rent", "", "Nov 1", -90_000L, "R", recordId = "t3"),
            )
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val review = rememberToApprove(state, session, "checking")
                ImportApprovalCard(review, items.filter { it.recordId in review.waiting }, state, navigation(), session)
            }
        }
        waitForText("2 waiting, not in the register yet")
        composeTestRule.onNodeWithText("Rent").assertDoesNotExist()

        composeTestRule.onAllNodesWithText("Approve")[0].performClick()
        waitForText("1 waiting, not in the register yet")
        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice != null }
        assertEquals(mapOf("t1" to "Coffee"), runBlocking { queuedNotes(repository) })

        runBlocking { checkNotNull(session.transactions.undoNotice?.undo).invoke() }
        waitForText("2 waiting, not in the register yet")
        assertEquals(emptyMap(), runBlocking { queuedNotes(repository) })

        composeTestRule.onNodeWithText("Approve all").performClick()
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasText("Approve all")).fetchSemanticsNodes().isEmpty() }
        assertEquals(mapOf("t1" to "Coffee", "t2" to ""), runBlocking { queuedNotes(repository) })
    }

    @Test
    fun rejectingTheLastWaitingTransactionStillDeletesItWithUndo() {
        val database = databases.open()
        val repository = LocalBudgetRepository(database) { 100L }
        runBlocking { repository.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, records().take(1) + records().drop(3)) }
        val session = TandemMobileSession(TandemApiClient(), database, { 100L })
        val state = AppState().apply { selectedBudgetId = BUDGET }
        val items = listOf(TransactionItem("Corner Café", "", "Nov 1", -450L, "C", recordId = "t1"))
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val review = rememberToApprove(state, session, "checking")
                ImportApprovalCard(review, items.filter { it.recordId in review.waiting }, state, navigation(), session)
            }
        }
        waitForText("1 waiting, not in the register yet")

        composeTestRule.onNodeWithText("Reject").performClick()
        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice != null }

        val deleted = runBlocking { repository.readPendingWrites(BUDGET).filter { it.recordId == "t1" } }
        assertTrue(deleted.any { it.action == LocalWriteAction.DELETE.name })
    }

    private fun waitForText(text: String) =
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private suspend fun queuedNotes(repository: LocalBudgetRepository): Map<String, String> =
        repository.readPendingWrites(BUDGET).filter { it.status == "queued" }.associate { write ->
            write.recordId to
                Json
                    .parseToJsonElement(write.patchJson)
                    .jsonObject
                    .getValue("notes")
                    .jsonPrimitive
                    .content
        }

    private fun navigation() =
        AppNavigation(
            {},
            reset = {},
            replaceTop = {},
            newTransaction = {},
            selectTab = {},
            back = {},
            backToList = {},
        )

    private fun records() =
        listOf(
            record("t1", "checking", "Coffee #unreviewed"),
            record("t2", "checking", "#unreviewed"),
            record("t3", "checking", "Rent ##unreviewed"),
            record("t4", "savings", "#unreviewed"),
        )

    private fun record(
        id: String,
        accountId: String,
        notes: String,
    ) = RemoteBudgetRecord(
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = id,
        revision = "revision-$id",
        bodyJson = """{"id":"$id","date":"2026-11-01","account":"$accountId","amount":-100,"notes":"$notes","cleared":false}""",
        generation = "generation-1",
        recordDate = "2026-11-01",
        accountId = accountId,
        amountMinor = -100L,
        budgetMonth = "2026-11",
    )
}
