package app.tandemforactual.ui

import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.BulkTransactionEdit
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.claimNextWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.applyBulkEdit
import app.tandemforactual.ui.core.session.transactions.undoTransactionDeletes
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.activity.ActivityBulkSection
import app.tandemforactual.ui.feature.activity.ReconciledDeleteDialog
import app.tandemforactual.ui.feature.activity.components.ActivityBulkAction
import app.tandemforactual.ui.feature.activity.components.ActivitySelectionState
import app.tandemforactual.ui.feature.activity.components.request
import app.tandemforactual.ui.feature.transactions.DeleteTransactionButton
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_bulk_delete_rest_left
import app.tandemforactual.ui.generated.resources.session_transactions_deleted
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val BUDGET = "budget-1"
private const val LIMIT = 60_000L
private val ALL = linkedSetOf("groceries", "rent", "fuel")

/** A confirmed delete or bulk change runs to its end and can be undone, though the page that started it was left. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeletesOutliveTheirScreenTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val repository = LocalBudgetRepository(database) { 100L }
    private val release = CountDownLatch(1)

    @Volatile
    private var holding = false

    @Volatile
    private var held = false

    @Volatile
    private var failing = false

    private var here by mutableStateOf(true)
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private val selection = ActivitySelectionState()

    // Every write reads the clock, so holding it stops a write in the middle, off the main thread only.
    private val session by lazy {
        val clock = {
            if (holding && Looper.myLooper() != Looper.getMainLooper()) {
                held = true
                release.await(LIMIT, TimeUnit.MILLISECONDS)
                if (failing) {
                    failing = false
                    holding = false
                    throw IOException("The device couldn't write")
                }
            }
            100L
        }
        databases.track(TandemMobileSession(TandemApiClient(), database, clock))
    }

    @Test
    fun aConfirmedBulkDeleteFinishesAfterLeavingAndUndoBringsEverythingBack() {
        seed()
        showSelection()

        confirmTheDeleteAndLeave { selection.askToDelete() }

        awaitNotice()
        assertEquals(ALL, deleted())
        undo()
        assertEquals(emptySet(), deleted())
    }

    @Test
    fun aBulkDeleteThatStopsPartWaySaysTheRestAreStillThere() {
        seed(sending = "rent")
        showSelection()

        confirmTheDeleteAndLeave { selection.askToDelete() }

        awaitNotice()
        assertEquals(setOf("groceries"), deleted())
        val one = pluralUiText(Res.plurals.session_transactions_deleted, 1, formatInteger(1))
        assertEquals(uiText(Res.string.session_bulk_delete_rest_left, one), session.transactions.undoNotice?.message)
    }

    @Test
    fun aBulkDeleteThatFailsAfterLeavingSaysSoWhereverThePersonIs() {
        seed()
        selection.startSelecting("rent")
        show { ActivityBulkSection(state, session, selection, isLiveBudget = true) {} }
        failing = true

        confirmTheDeleteAndLeave { selection.askToDelete() }

        awaitNotice()
        val notice = checkNotNull(session.transactions.undoNotice)
        assertEquals(InlineMessageKind.ERROR, notice.kind)
        assertEquals(session.transactionWriteMessage, notice.message)
        assertEquals(emptySet(), deleted())
    }

    @Test
    fun aBulkCategoryChangeFinishesAfterLeaving() {
        seed()
        showSelection()
        composeTestRule.waitForIdle()

        holding = true
        composeTestRule.runOnUiThread { selection.request(ActivityBulkAction.Edit(BulkTransactionEdit.SetCategory("food")), emptyList()) }
        leaveAndLetTheWriteGoOn()

        awaitNotice()
        assertEquals(ALL, writes().map { it.recordId }.toSet())
    }

    @Test
    fun aReconciledRowsDeleteFinishesAfterLeaving() {
        seed()
        show { ReconciledDeleteDialog(session, BUDGET, selection) }
        composeTestRule.runOnUiThread { selection.row.deleteOne("rent", reconciled = true) {} }
        val confirm = awaitConfirm()

        holding = true
        composeTestRule.onNode(confirm).performClick()
        leaveAndLetTheWriteGoOn()

        awaitNotice()
        assertEquals(setOf("rent"), deleted())
    }

    @Test
    fun deletingFromTheTransactionPageStillReportsBackAfterTheButtonIsGone() {
        seed()
        var reported = false
        show { DeleteTransactionButton(state, session, "rent", reconciled = false) { reported = true } }
        composeTestRule.onNode(hasText("Delete") and hasClickAction()).performClick()
        val confirm = awaitConfirm()

        holding = true
        composeTestRule.onNode(confirm).performClick()
        leaveAndLetTheWriteGoOn()

        composeTestRule.awaitWithMainLooper { reported }
        assertNotNull(session.transactions.undoNotice)
        assertEquals(setOf("rent"), deleted())
    }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                if (here) content()
            }
        }
    }

    private fun showSelection() {
        ALL.forEach(selection::startSelecting)
        show { ActivityBulkSection(state, session, selection, isLiveBudget = true) {} }
    }

    private fun awaitConfirm() =
        (hasText("Delete") and hasClickAction() and hasAnyAncestor(isDialog()) and isEnabled()).also { confirm ->
            composeTestRule.awaitWithMainLooper { composeTestRule.onAllNodes(confirm).fetchSemanticsNodes().isNotEmpty() }
        }

    private fun confirmTheDeleteAndLeave(ask: () -> Unit) {
        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread { ask() }
        val confirm = awaitConfirm()
        holding = true
        composeTestRule.onNode(confirm).performClick()
        leaveAndLetTheWriteGoOn()
    }

    private fun leaveAndLetTheWriteGoOn() {
        composeTestRule.awaitWithMainLooper { held }
        composeTestRule.runOnUiThread { here = false }
        composeTestRule.waitForIdle()
        holding = false
        release.countDown()
    }

    private fun awaitNotice() = composeTestRule.awaitWithMainLooper { session.transactions.undoNotice != null }

    private fun undo() = runBlocking { session.transactions.undoTransactionDeletes(checkNotNull(session.transactions.undoNotice)) }

    private fun writes(): List<OutboxOperationEntity> =
        runBlocking { repository.readPendingWrites(BUDGET).filter { it.status == "queued" } }

    private fun deleted() = writes().filter { it.action == "DELETE" }.mapTo(mutableSetOf()) { it.recordId }

    /** Three synced transactions; [sending] also has an edit on its way, so it can't be deleted now. */
    private fun seed(sending: String? = null) =
        runBlocking {
            repository.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, ALL.map(::record))
            if (sending != null) {
                session.transactions.applyBulkEdit(BUDGET, listOf(sending), BulkTransactionEdit.SetCleared(true))
                assertNotNull(repository.claimNextWrite(BUDGET))
                session.transactions.undoNotices.forEach { session.transactions.dismissUndoNotice(it.id) }
            }
            assertNull(session.transactions.undoNotice)
        }

    private fun record(id: String) =
        RemoteBudgetRecord(
            budgetId = BUDGET,
            recordType = "transaction",
            recordId = id,
            revision = "revision-$id",
            bodyJson = """{"id":"$id","date":"2026-11-01","account":"checking","amount":-4200,"cleared":false}""",
            generation = "generation-1",
            recordDate = "2026-11-01",
            accountId = "checking",
            amountMinor = -4_200,
            budgetMonth = "2026-11",
        )
}
