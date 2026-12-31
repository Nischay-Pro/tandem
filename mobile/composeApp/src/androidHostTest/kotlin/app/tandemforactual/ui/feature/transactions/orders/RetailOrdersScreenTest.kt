package app.tandemforactual.ui.feature.transactions.orders

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.orders.RetailCharge
import app.tandemforactual.data.orders.RetailItem
import app.tandemforactual.data.orders.RetailOrder
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.app.routes.CategoryPickerModel
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.importRetailOrders
import app.tandemforactual.ui.core.session.planning.retailOrderList
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retail_orders_already_split
import app.tandemforactual.ui.generated.resources.session_budget_data_unavailable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Imported orders wait for the person: confident ones confirm in one tap, others after a choice, each with one undo. */
@RunWith(RobolectricTestRunner::class)
class RetailOrdersScreenTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val confirmRelease = CompletableDeferred<Unit>()

    @Test
    fun confirmingSplitsTheTransactionByItemAndTagsItWithTheOrder() {
        val database = databases.open()
        val repository = LocalBudgetRepository(database) { 100L }
        val session = TandemMobileSession(TandemApiClient(), database, { 100L })
        runBlocking {
            repository.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, records())
            assertNotNull(session.importRetailOrders(BUDGET, orders(), "2026-11-10"))
        }
        val state = AppState().apply { selectedBudgetId = BUDGET }
        val model = CategoryPickerModel(emptyList(), emptyList(), emptyList(), emptyList())
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                RetailOrdersScreen(state, session, Unit) { model }
            }
        }
        waitForText("Ready to confirm")
        waitForText("Choose a transaction")
        waitForText("Not matched yet")

        composeTestRule.onNodeWithText("Confirm all matches").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice != null }
        val split = runBlocking { queuedPatches(repository) }.getValue("t1")
        assertEquals("order:A", split.getValue("notes").jsonPrimitive.content)
        assertEquals(JsonNull, split["category"])
        assertEquals(listOf(-1_599L, -1_000L), (split.getValue("subtransactions") as JsonArray).map { line -> line.amount() })
        waitForGone("Ready to confirm")

        runBlocking { checkNotNull(session.transactions.undoNotice?.undo).invoke() }
        composeTestRule.waitUntil(5_000) { runBlocking { queuedPatches(repository) }.isEmpty() }
        waitForText("Ready to confirm")

        composeTestRule.onNodeWithText("Cable", substring = true).performScrollTo().performClick()
        composeTestRule.waitUntil(
            5_000,
        ) { composeTestRule.onAllNodes(hasText("Visa", substring = true)).fetchSemanticsNodes().size == 2 }
        composeTestRule.onAllNodesWithText("Visa", substring = true)[0].performClick()
        waitForText("Confirm match")
        composeTestRule.onNodeWithText("Confirm match").performClick()
        composeTestRule.waitUntil(5_000) { runBlocking { queuedPatches(repository) }.isNotEmpty() }
        val single = runBlocking { queuedPatches(repository) }.values.single()
        assertEquals("order:B", single.getValue("notes").jsonPrimitive.content)
        assertEquals(null, single["subtransactions"])
        waitForGone("Choose a transaction")

        composeTestRule.onNodeWithContentDescription("Set aside Gift").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000) { runBlocking { session.retailOrderList(BUDGET).first() }.any { it.dismissed == setOf("C") } }
        waitForGone("Not matched yet")
        composeTestRule.onNodeWithContentDescription("Bring back Gift").performScrollTo().performClick()
        waitForText("Not matched yet")
    }

    @Test
    fun confirmAllOnAReopenedPageRunsOnceWithOneUndoForEveryOrder() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath("orders.db").apply { parentFile?.mkdirs() }
        val database = databases.openFile(context, file.absolutePath)
        val repository = LocalBudgetRepository(database) { 100L }
        val session = TandemMobileSession(TandemApiClient(), database, { 100L })
        val headphones = order("D", "2026-11-07", -3_200L, RetailItem("Headphones", 2_400L), RetailItem("Batteries", 800L))
        runBlocking {
            val records = records() + transaction("t4", "2026-11-08", -3_200L)
            repository.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, records)
            assertNotNull(session.importRetailOrders(BUDGET, orders() + headphones, "2026-11-10"))
        }
        val state = AppState().apply { selectedBudgetId = BUDGET }
        val model = CategoryPickerModel(emptyList(), emptyList(), emptyList(), emptyList())
        var shown by mutableStateOf(true)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                if (shown) RetailOrdersScreen(state, session, Unit) { model }
            }
        }
        waitForText("Ready to confirm")
        val held = CompletableDeferred<Unit>()
        databases.scope().launch {
            database.useWriterConnection { connection ->
                connection.immediateTransaction {
                    held.complete(Unit)
                    confirmRelease.await()
                }
            }
        }
        runBlocking { held.await() }

        composeTestRule.onNodeWithText("Confirm all matches").performScrollTo().performClick()
        composeTestRule.runOnIdle { shown = false }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { shown = true }
        waitForText("Confirm all matches")
        composeTestRule
            .onNodeWithText("Confirm all matches")
            .performScrollTo()
            .assertIsNotEnabled()
            .performClick()
        confirmRelease.complete(Unit)
        waitForGone("Ready to confirm")
        composeTestRule.waitUntil(5_000) {
            session.runningWork.keys.value
                .isEmpty()
        }

        assertEquals(setOf("t1", "t4"), runBlocking { queuedPatches(repository) }.keys)
        assertEquals(1, session.transactions.undoNotices.size)
        runBlocking { checkNotNull(session.transactions.undoNotice?.undo).invoke() }
        composeTestRule.waitUntil(5_000) { runBlocking { queuedPatches(repository) }.isEmpty() }
    }

    @Test
    fun aSingleConfirmOvertakenByConfirmAllSaysTheTransactionWasSplit() {
        val (session, repository) = confirmOneDuringConfirmAll()
        confirmRelease.complete(Unit)

        val told = uiText(Res.string.retail_orders_already_split)
        composeTestRule.waitUntil(5_000) { session.transactions.undoNotices.any { it.message == told } }
        val split = runBlocking { queuedPatches(repository) }.getValue("t1").getValue("subtransactions") as JsonArray
        assertEquals(listOf(JsonNull, JsonNull), split.map { it.jsonObject["category"] })
    }

    @Test
    fun aSingleConfirmRefusedAfterTheStorageWasSwitchedSaysSo() {
        val (session, _) = confirmOneDuringConfirmAll()
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { session.budgetStorage = session.BudgetStorage(databases.open(), "other") }
        confirmRelease.complete(Unit)

        val told = uiText(Res.string.session_budget_data_unavailable)
        composeTestRule.waitUntil(5_000) { session.transactions.undoNotices.any { it.message == told } }
    }

    /** Confirm all is tapped and held at its write, then the first order is confirmed from its sheet. */
    private fun confirmOneDuringConfirmAll(): Pair<TandemMobileSession, LocalBudgetRepository> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath("orders.db").apply { parentFile?.mkdirs() }
        val database = databases.openFile(context, file.absolutePath)
        val repository = LocalBudgetRepository(database) { 100L }
        val session = TandemMobileSession(TandemApiClient(), database, { 100L })
        runBlocking {
            repository.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, records())
            assertNotNull(session.importRetailOrders(BUDGET, orders(), "2026-11-10"))
        }
        val state = AppState().apply { selectedBudgetId = BUDGET }
        val books = SelectorItem("books", "Books")
        val model = CategoryPickerModel(emptyList(), listOf(books), emptyList(), emptyList())
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                RetailOrdersScreen(state, session, Unit) { model }
            }
        }
        waitForText("Ready to confirm")
        val held = CompletableDeferred<Unit>()
        databases.scope().launch {
            database.useWriterConnection { connection ->
                connection.immediateTransaction {
                    held.complete(Unit)
                    confirmRelease.await()
                }
            }
        }
        runBlocking { held.await() }

        composeTestRule.onNodeWithText("Confirm all matches").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Book", substring = true).performScrollTo().performClick()
        waitForText("Confirm match")
        composeTestRule.onAllNodesWithText("Keeps the transaction’s category", substring = true)[0].performClick()
        waitForText("Books")
        composeTestRule.onNodeWithText("Books").performClick()
        waitForGone("Books")
        composeTestRule.onNodeWithText("Confirm match").performClick()
        return session to repository
    }

    private fun waitForText(text: String) =
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForGone(text: String) =
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty() }

    private fun JsonElement.amount(): Long =
        jsonObject
            .getValue("amount")
            .jsonPrimitive.content
            .toLong()

    private suspend fun queuedPatches(repository: LocalBudgetRepository): Map<String, JsonObject> =
        repository
            .readPendingWrites(BUDGET)
            .filter { it.status == "queued" }
            .associate { it.recordId to Json.parseToJsonElement(it.patchJson).jsonObject }

    private fun orders() =
        listOf(
            order("A", "2026-11-02", -2_599L, RetailItem("Book", 1_599L), RetailItem("Pen", 1_000L)),
            order("B", "2026-11-04", -1_000L, RetailItem("Cable", 1_000L)),
            order("C", "2026-11-04", -5_000L, RetailItem("Gift", 5_000L)),
        )

    private fun order(
        id: String,
        date: String,
        amount: Long,
        vararg items: RetailItem,
    ) = RetailOrder(id, "Amazon", date, listOf(RetailCharge(id, date, amount, items.toList())), null, false, emptySet())

    private fun records() =
        listOf(
            record("payee", "p1", """{"id":"p1","name":"Amazon"}"""),
            record("account", "visa", """{"id":"visa","name":"Visa"}"""),
            transaction("t1", "2026-11-03", -2_599L),
            transaction("t2", "2026-11-05", -1_000L),
            transaction("t3", "2026-11-06", -1_000L),
        )

    private fun record(
        type: String,
        id: String,
        body: String,
    ) = RemoteBudgetRecord(BUDGET, type, id, "revision-$id", body, "generation-1")

    private fun transaction(
        id: String,
        date: String,
        amount: Long,
    ) = RemoteBudgetRecord(
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = id,
        revision = "revision-$id",
        bodyJson = """{"id":"$id","date":"$date","account":"visa","amount":$amount,"payee":"p1","cleared":false}""",
        generation = "generation-1",
        recordDate = date,
        accountId = "visa",
        payeeId = "p1",
        amountMinor = amount,
        budgetMonth = date.take(7),
    )
}
