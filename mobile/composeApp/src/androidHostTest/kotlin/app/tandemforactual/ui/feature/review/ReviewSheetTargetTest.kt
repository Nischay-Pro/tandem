package app.tandemforactual.ui.feature.review

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.BudgetSyncCheckpoint
import app.tandemforactual.data.store.FullSnapshotResult
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.readPendingWritesFor
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.awaitWithMainLooper
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_bulk_skipped_all
import app.tandemforactual.ui.generated.resources.session_bulk_transaction_count
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val BUDGET = "budget-1"
private const val MID_FLIGHT_MILLIS = 50L
private const val LANDED_MILLIS = 1_000L

/** A sync or a second tap under the review: a choice, and its undo, stay with their own transaction and field. */
@RunWith(RobolectricTestRunner::class)
class ReviewSheetTargetTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val repository = LocalBudgetRepository(database) { 100L }
    private val session by lazy { databases.track(TandemMobileSession(TandemApiClient(), database, { 100L })) }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private val month =
        LiveBudgetMonthSummary(
            0,
            0,
            0,
            0,
            listOf(LiveCategoryGroupSummary("g", "Everyday", listOf(LiveCategorySummary("food", "Groceries", 0, 0, 0)))),
        )

    private val corner = item("t1", -1_250L, "Corner Shop").copy(payeeId = "p1")
    private val books = item("t2", -2_300L, "Book Nook").copy(payeeId = "p2")
    private val items = mutableStateOf(listOf(corner, books))

    @Test
    fun aPickForATransactionThatIsGoneSavesNothing() {
        show()
        openSheet()
        sync(listOf(books))

        pick()

        assertNothingSaved()
    }

    @Test
    fun aPickForATransactionCategorizedElsewhereSavesNothing() {
        show()
        openSheet()
        sync(listOf(corner.copy(categoryId = "food"), books))

        pick()

        assertNothingSaved()
    }

    @Test
    fun aPickKeepsTheAmountASyncBrought() {
        show()
        openSheet()
        runBlocking { save("cursor-2", "t1" to Entry(-1_499L), "t2" to Entry(-2_300L, "p2")) }
        runBlocking { session.loadLocalRecords(BUDGET) }
        sync(listOf(corner.copy(amountMinorUnits = -1_499L), books))

        pick()
        composeTestRule.awaitWithMainLooper { session.transactions.undoNotice?.undo != null }

        val write = writes().single()
        assertEquals("t1", write.recordId)
        assertEquals(-1_499L, record("t1")?.amountMinor, write.patchJson)
    }

    @Test
    fun aCardSwipedAwayAsASyncTakesItDoesNotSkipTheNextOne() {
        show(reduceMotion = false)
        composeTestRule.mainClock.autoAdvance = false
        // The merged node is the whole card, so the swipe goes far enough to decide.
        composeTestRule.onNode(hasText("Corner Shop", substring = true)).performTouchInput { swipeLeft() }
        composeTestRule.mainClock.advanceTimeBy(MID_FLIGHT_MILLIS)
        sync(listOf(books))
        composeTestRule.mainClock.advanceTimeBy(LANDED_MILLIS)
        composeTestRule.mainClock.autoAdvance = true

        composeTestRule.onNode(hasText("Book Nook", substring = true), useUnmergedTree = true).assertExists()
    }

    @Test
    fun aDoubleTapOnRevisitSkippedLeavesTheCardItRevealsAlone() {
        show()
        composeTestRule.onNode(button("Skip for now")).performClick()
        composeTestRule.onNode(button("Skip for now")).performClick()
        composeTestRule.mainClock.advanceTimeBy(LANDED_MILLIS)
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.onNode(button("Revisit 2 skipped")).performClick()
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeByFrame()

        composeTestRule.onNode(button("Categorize")).performClick()
        composeTestRule.mainClock.advanceTimeBy(MID_FLIGHT_MILLIS)

        composeTestRule.onNode(isDialog()).assertDoesNotExist()
        composeTestRule.mainClock.advanceTimeBy(LANDED_MILLIS)
        composeTestRule.mainClock.autoAdvance = true
        openSheet()
    }

    @Test
    fun undoClearsOnlyTheCategoryAndKeepsWhatASyncChanged() {
        categorizeFirst()
        syncAfterSending(Entry(-1_499L, "p3", "food"))

        undo()
        composeTestRule.awaitWithMainLooper { writes().isNotEmpty() }

        val write = writes().single()
        assertEquals(setOf("category"), Json.parseToJsonElement(write.patchJson).jsonObject.keys, write.patchJson)
        val record = checkNotNull(record("t1"))
        assertEquals(null, record.categoryId)
        assertEquals(-1_499L, record.amountMinor)
        assertEquals("p3", record.payeeId)
    }

    @Test
    fun undoLeavesACategoryChangedElsewhere() {
        categorizeFirst()
        syncAfterSending(Entry(-1_250L, "p1", "rent"))

        undo()

        assertLeftAlone()
        assertEquals("rent", record("t1")?.categoryId)
    }

    @Test
    fun undoOfATransactionDeletedSinceChangesNothing() {
        categorizeFirst()
        syncAfterSending(null)

        undo()

        assertLeftAlone()
    }

    private fun categorizeFirst() {
        show()
        openSheet()
        pick()
        composeTestRule.awaitWithMainLooper { session.transactions.undoNotice?.undo != null }
    }

    /** The category has reached Actual, and the next sync brings [first] back as it is by then; null when it was deleted. */
    private fun syncAfterSending(first: Entry?) {
        runBlocking {
            repository.discardWrite(writes().single().operationId)
            save("cursor-2", "t1" to first, "t2" to Entry(-2_300L, "p2"))
            session.loadLocalRecords(BUDGET)
        }
    }

    private fun undo() {
        val notice = checkNotNull(session.transactions.undoNotice)
        composeTestRule.runOnIdle { CoroutineScope(Dispatchers.Main).launch { session.transactions.runUndo(notice) } }
        composeTestRule.waitForIdle()
    }

    private fun assertLeftAlone() {
        composeTestRule.awaitWithMainLooper { session.transactions.undoNotice?.message == skipped() }
        assertTrue(writes().isEmpty(), writes().joinToString { it.patchJson })
    }

    private fun record(id: String) = runBlocking { repository.findRecord(BUDGET, "transaction", id) }

    private fun skipped() = uiText(Res.string.session_bulk_skipped_all, pluralUiText(Res.plurals.session_bulk_transaction_count, 1, "1"))

    private fun button(label: String) = hasText(label) and hasClickAction()

    private fun openSheet() {
        composeTestRule.onNode(button("Categorize")).performClick()
        composeTestRule.onNode(isDialog()).assertExists()
    }

    private fun pick() {
        composeTestRule.onNode(button("Groceries") and !hasSetTextAction()).performClick()
        composeTestRule.waitForIdle()
    }

    private fun sync(now: List<TransactionItem>) {
        composeTestRule.runOnUiThread { items.value = now }
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeByFrame()
    }

    private fun writes() =
        runBlocking { repository.readPendingWritesFor(BUDGET, "transaction", listOf("t1", "t2")) }.filter { it.status == "queued" }

    private fun assertNothingSaved() {
        composeTestRule.onNode(isDialog()).assertDoesNotExist()
        assertTrue(writes().isEmpty(), writes().joinToString { it.recordId })
        assertEquals(skipped(), session.transactions.undoNotice?.message)
        composeTestRule.onNode(hasText("Book Nook", substring = true), useUnmergedTree = true).assertExists()
    }

    private fun show(reduceMotion: Boolean = true) {
        runBlocking {
            save("cursor-1", "t1" to Entry(-1_250L), "t2" to Entry(-2_300L, "p2"))
            session.loadLocalRecords(BUDGET)
        }
        val state = AppState().apply { selectedBudgetId = BUDGET }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = reduceMotion) {
                TransactionReviewScreen(state, navigation, session, items.value, month)
            }
        }
        composeTestRule.waitForIdle()
    }

    private var synced: BudgetSyncCheckpoint? = null

    private class Entry(
        val amount: Long,
        val payee: String = "p1",
        val category: String? = null,
    )

    private suspend fun save(
        cursor: String,
        vararg entries: Pair<String, Entry?>,
    ) {
        val records =
            entries.mapNotNull { (id, entry) ->
                entry?.let {
                    val category = it.category?.let { name -> ""","category":"$name"""" }.orEmpty()
                    val body =
                        """{"id":"$id","account":"checking","date":"2026-11-19","amount":${it.amount},"payee":"${it.payee}"$category}"""
                    record("transaction", id, cursor, body)
                }
            } + record("account", "checking", cursor, """{"id":"checking","name":"Checking","offbudget":false}""") +
                record("payee", "p1", cursor, """{"id":"p1","name":"Corner Shop"}""") +
                record("payee", "p2", cursor, """{"id":"p2","name":"Book Nook"}""") +
                record("payee", "p3", cursor, """{"id":"p3","name":"Corner Bakery"}""") +
                record("category", "food", cursor, """{"id":"food","name":"Groceries"}""") +
                record("category", "rent", cursor, """{"id":"rent","name":"Rent"}""")
        val applied = repository.applyFullSnapshot(BUDGET, "generation-1", cursor, synced, records)
        assertEquals(FullSnapshotResult.APPLIED, applied)
        synced = BudgetSyncCheckpoint("generation-1", cursor)
    }

    private fun item(
        id: String,
        amount: Long,
        payee: String,
    ) = TransactionItem(payee, "", "Nov 19", amount, "C", recordId = id, accountId = "checking", dateIso = "2026-11-19")

    private fun record(
        type: String,
        id: String,
        revision: String,
        body: String,
    ): RemoteBudgetRecord {
        val fields = Json.parseToJsonElement(body).jsonObject

        fun field(name: String) = fields[name]?.jsonPrimitive?.content
        return RemoteBudgetRecord(
            budgetId = BUDGET,
            recordType = type,
            recordId = id,
            revision = revision,
            bodyJson = body,
            generation = "generation-1",
            recordDate = field("date"),
            accountId = field("account"),
            categoryId = field("category"),
            payeeId = field("payee"),
            amountMinor = field("amount")?.toLong(),
        )
    }
}
