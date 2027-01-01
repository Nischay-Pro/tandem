package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.createBudgetCategory
import app.tandemforactual.api.client.createBudgetCategoryGroup
import app.tandemforactual.api.client.signInWithPassword
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.replaceBudgetMutationQueue
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.SKIP_ACTION
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.SplitDeleteFlowTest.FilesOnDisk
import app.tandemforactual.ui.core.session.SplitDeleteFlowTest.PlainActualServer
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetMutationItem
import app.tandemforactual.ui.core.session.encodeBudgetReorderQueueMetadata
import app.tandemforactual.ui.core.session.enqueue
import app.tandemforactual.ui.core.session.pendingTransactionWrite
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val URL = "https://budget.example"
private const val BUDGET_ID = "budget-1"
private const val STALE = "Couldn’t check for newer changes."

/**
 * Change history with a server that is slow, silent or gone, and with changes not sent yet. The window is tall enough
 * for the list to compose every row.
 */
@Config(qualifiers = "w411dp-h2000dp")
@RunWith(RobolectricTestRunner::class)
class ChangeHistoryOfflineTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val server = PlainActualServer()
    private val state = AppState().apply { selectedBudgetId = BUDGET_ID }
    private var homeGroup = ""
    private val database by lazy { databases.open() }
    private var opened: AppRoute? = null
    private val navigation =
        AppNavigation(open = { opened = it }, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private fun show(
        session: TandemMobileSession,
        maskNames: Boolean = false,
        transactions: List<TransactionItem> = emptyList(),
        schedules: List<LiveScheduleSummary> = emptyList(),
        fontScale: Float = 1f,
    ) {
        val sources = WaitingRowSources(navigation, transactions, null, schedules)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(
                    LocalMaskNames provides maskNames,
                    LocalDensity provides Density(LocalDensity.current.density, fontScale),
                ) { ChangeHistoryScreen(state, session, sources) }
            }
        }
    }

    private fun shown(text: String) = composeTestRule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().size

    private fun waitFor(text: String) = composeTestRule.waitUntil(10_000) { shown(text) > 0 }

    /** A device with a copy of the budget, and another one to change it on the server. */
    private fun devices(): Pair<TandemMobileSession, suspend (String) -> Unit> =
        runBlocking {
            val tablet = TandemApiClient(http = server.http, budgetFiles = FilesOnDisk())
            tablet.signInWithPassword(URL, "test", "Tablet")
            val group = tablet.createBudgetCategoryGroup(BUDGET_ID, "Home", false, null, "group")
            homeGroup = group
            tablet.createBudgetCategory(BUDGET_ID, group, "Groceries", null, "groceries")
            val phone = TandemApiClient(http = server.http, budgetFiles = FilesOnDisk())
            phone.signInWithPassword(URL, "test", "Phone")
            val session = databases.track(TandemMobileSession(phone, database, { System.currentTimeMillis() }))
            session.insights.fetchNewerChanges(BUDGET_ID, null)
            session to { name: String -> tablet.createBudgetCategory(BUDGET_ID, group, name, null, name).let {} }
        }

    @Test
    fun whatTheDeviceHoldsShowsWhileTheServerIsSilentAndNewerChangesFollow() {
        val (session, addOnServer) = devices()
        runBlocking { addOnServer("Utilities") }
        val gate = CompletableDeferred<Unit>()
        server.hold = gate
        show(session)

        waitFor("Groceries")
        assertEquals(0, shown("Utilities"))
        assertEquals(0, shown(STALE))

        gate.complete(Unit)
        waitFor("Utilities")
        assertEquals(0, shown(STALE))
    }

    @Test
    fun anUnreachableServerLeavesTheDevicesChangesWithAHint() {
        val (session, _) = devices()
        server.down = true
        show(session)

        waitFor(STALE)
        waitFor("Groceries")
    }

    @Test
    fun aWaitingChangeSentWhileThePageIsOpenMovesIntoTheHistory() {
        val (session, _) = devices()
        session.pendingWrites = listOf(pendingTransactionWrite(action = "CREATE"))
        val transaction = TransactionItem("Corner Bakery", "Food", "Today", -450L, "", recordId = "transaction-1")
        show(session, transactions = listOf(transaction))
        waitFor("Groceries")
        waitFor("Corner Bakery")
        assertEquals(0, shown("Utilities"))

        // What sending does: the budget's copy holds the change, then it leaves the queue.
        runBlocking { session.apiClient.createBudgetCategory(BUDGET_ID, homeGroup, "Utilities", null, "utilities") }
        session.pendingWrites = emptyList()

        waitFor("Utilities")
        composeTestRule.waitUntil(10_000) { shown("Corner Bakery") == 0 }
    }

    @Test
    fun aBulkChangeStaysInOneListOrTheOtherWhileItIsSent() {
        val (session, _) = devices()
        val outbox = database.outboxDao()
        val (first, second) =
            listOf("operation-1", "operation-2").map {
                pendingTransactionWrite().copy(operationId = it, recordId = it, idempotencyKey = "bulk:group-1:$it")
            }

        fun queue(vararg writes: OutboxOperationEntity) {
            runBlocking { writes.forEach { outbox.put(it) } }
            session.pendingWrites = writes.filter { it.status != "committed" }
        }

        // Each category stands for what a send saves to the budget's copy.
        fun save(name: String) = runBlocking { session.apiClient.createBudgetCategory(BUDGET_ID, homeGroup, name, null, name) }
        queue(first, second)
        show(session)
        waitFor("Groceries")
        waitFor("2 transactions")

        save("Utilities")
        queue(first.copy(status = "sending"), second)
        waitFor("Utilities")
        assertEquals(1, shown("2 transactions"))

        // The connection drops with the first one saved, so only the second is still counted.
        queue(first.copy(serverOperationId = first.operationId), second)
        waitFor("1 transaction")

        save("Insurance")
        queue(first.copy(status = "committed"), second.copy(status = "committed"))
        waitFor("Insurance")
        composeTestRule.waitUntil(10_000) { shown("Waiting to send") == 0 }
    }

    @Test
    fun aQueueNotReadYetIsNeverShownAsAnEmptyHistory() {
        val session =
            runBlocking {
                val phone = TandemApiClient(http = server.http, budgetFiles = FilesOnDisk())
                phone.signInWithPassword(URL, "test", "Phone")
                val hidden =
                    QueuedBudgetReorder(
                        budgetId = BUDGET_ID,
                        scopeId = "group-everyday",
                        kind = BudgetReorderKind.HIDE_CATEGORY,
                        itemId = "category-groceries",
                        targetId = null,
                        desiredOrder = emptyList(),
                        encryptionPassword = null,
                        operationId = "hide-groceries",
                    )
                val metadata = encodeBudgetReorderQueueMetadata(BudgetReorderQueueState().enqueue(hidden))
                LocalBudgetRepository(database) { 1_000L }.replaceBudgetMutationQueue(listOf(budgetMutationItem(hidden)), metadata)
                val session = databases.track(TandemMobileSession(phone, database, { System.currentTimeMillis() }))
                session.insights.fetchNewerChanges(BUDGET_ID, null)
                // Holds the read of the stored queue back.
                session.budgetQueue.budgetQueueRestoreMutex.lock()
                session
            }
        show(session)
        composeTestRule.waitForIdle()
        assertEquals(0, shown("No changes yet"))
        assertEquals(0, shown("Waiting to send"))

        session.budgetQueue.budgetQueueRestoreMutex.unlock()

        waitFor("Waiting to send")
    }

    private fun waiting(maskNames: Boolean): TandemMobileSession {
        val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L }))
        session.pendingWrites =
            listOf(
                pendingTransactionWrite(action = "CREATE"),
                pendingTransactionWrite(action = SKIP_ACTION).copy(
                    operationId = "operation-2",
                    recordType = SCHEDULE_ACTION_RECORD,
                    recordId = "schedule-1",
                ),
                pendingTransactionWrite().copy(operationId = "operation-3", idempotencyKey = "bulk:group-1:operation-3"),
            )
        state.privacyModeEnabled = maskNames
        state.privacyMaskNames = maskNames
        val transaction = TransactionItem("Corner Bakery", "Food", "Today", -450L, "", recordId = "transaction-1")
        val schedule =
            LiveScheduleSummary("schedule-1", "Phone plan", "2026-12-01", "", null, null, null, -1_599L, null, "is", true)
        show(session, maskNames, listOf(transaction), listOf(schedule))
        return session
    }

    @Test
    fun singleChangesNotSentYetAreListedAndOpenTheirDetails() {
        waiting(maskNames = false)

        waitFor("Waiting to send")
        assertEquals(1, shown("Corner Bakery"))
        assertEquals(1, shown("Phone plan"))
        composeTestRule.onNodeWithText("Corner Bakery").performClick()
        composeTestRule.runOnIdle {
            assertEquals(AppRoute.UNCERTAIN_WRITE, opened)
            assertEquals("operation-1", state.selectedConflictOperationId)
        }
    }

    @Test
    fun theBulkUndoButtonKeepsToTheCardsInsetAtLargeText() {
        val (session, _) = devices()
        val write = pendingTransactionWrite().copy(idempotencyKey = "bulk:group-1:operation-1")
        runBlocking { database.outboxDao().put(write) }
        session.pendingWrites = listOf(write)
        show(session, fontScale = 2f)
        waitFor("Undo this change")

        val title = composeTestRule.onNodeWithText("Waiting to send").getUnclippedBoundsInRoot()
        val page = composeTestRule.onRoot().getUnclippedBoundsInRoot()
        val button = composeTestRule.onNodeWithText("Undo this change").getUnclippedBoundsInRoot()
        assertEquals(title.left.value, button.left.value, 1f)
        assertEquals(button.left.value, (page.right - button.right).value, 1f)
        val layouts = mutableListOf<TextLayoutResult>()
        composeTestRule
            .onNodeWithText("Undo this change", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val label = layouts.single()
        assertFalse(label.didOverflowHeight || label.isLineEllipsized(label.lineCount - 1))
    }

    @Test
    fun hiddenNamesStayHiddenInTheWaitingChanges() {
        waiting(maskNames = true)

        waitFor("Waiting to send")
        assertEquals(0, shown("Corner Bakery"))
        assertEquals(0, shown("Phone plan"))
    }

    @Test
    fun aFilterKeepsOnlyItsOwnWaitingChanges() {
        waiting(maskNames = false)
        waitFor("Phone plan")

        composeTestRule.onNodeWithText("Payees and rules").performClick()

        composeTestRule.waitUntil(5_000) { shown("Corner Bakery") == 0 }
        assertEquals(1, shown("Phone plan"))
    }
}
