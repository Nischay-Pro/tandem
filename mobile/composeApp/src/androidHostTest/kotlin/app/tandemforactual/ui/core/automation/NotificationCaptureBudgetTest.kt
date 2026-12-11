package app.tandemforactual.ui.core.automation

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.inbox.InboxFile
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.observeUnreviewedTransactionIds
import app.tandemforactual.data.store.readPendingWrites
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class NotificationCaptureBudgetTest {
    private val inbox = MemoryInboxFile()

    @Test
    fun aPaymentIsHeldUnderToApproveInTheAccountItsDigitsNameAndQueuedOnce() =
        withBudgets { budget, main ->
            val captured = assertNotNull(capture(budget, main, UPI_SENT))
            assertTrue(captured.added.held)
            assertEquals(setOf(captured.added.transactionId), held(budget))
            val patch = Json.parseToJsonElement(pending(budget).single().patchJson).jsonObject
            assertEquals(JsonPrimitive(-25_000), patch["amount"])
            assertEquals(JsonPrimitive("hdfc"), patch["account"])
            assertEquals("Notification", automatedTransactionSources(budget, BUDGET)[captured.added.transactionId])

            rememberCapturedPayment(main, captured, NOW)
            assertNull(capture(budget, main, "Paid ₹250 to Swiggy using UPI", NOW + 60_000))
            assertNull(capture(budget, main, UPI_SENT, NOW + 20 * 60_000))
            assertEquals(1, pending(budget).size)
        }

    @Test
    fun withoutAnAccountMatchThePaymentGoesToTheAccountNewTransactionsStartIn() =
        withBudgets { budget, main ->
            AppPreferencesStore(main).putValue("lastTransactionAccountId", "savings")
            val captured = assertNotNull(capture(budget, main, "₹1,200.00 credited to your account"))
            val patch = Json.parseToJsonElement(pending(budget).single().patchJson).jsonObject
            assertEquals(JsonPrimitive(120_000), patch["amount"])
            assertEquals(JsonPrimitive("savings"), patch["account"])
            assertTrue(captured.added.held)
            assertNull(capture(budget, main, "Your statement is ready"))
        }

    @Test
    fun aLockedEncryptedBudgetGetsASealedPaymentThatIsHeldAtUnlock() =
        withBudgets { vault, main ->
            openSealedInbox(vault, main, inbox, BUDGET, PASSWORD, TODAY)
            val sealed = assertNotNull(sealNotificationPayment(main, inbox, BUDGET, UPI_SENT, TODAY, NOW))
            assertTrue(sealed.added.sealed)
            assertTrue(sealed.added.held)
            assertFalse(inbox.lines.joinToString().contains("SWIGGY"))
            rememberCapturedPayment(main, sealed, NOW)
            assertNull(sealNotificationPayment(main, inbox, BUDGET, UPI_SENT, TODAY, NOW + 1_000))

            assertEquals(1, openSealedInbox(vault, main, inbox, BUDGET, PASSWORD, TODAY).added)
            assertEquals(setOf(sealed.added.transactionId), held(vault))
            val patch = Json.parseToJsonElement(pending(vault).single().patchJson).jsonObject
            assertEquals(JsonPrimitive("checking"), patch["account"])
        }

    private suspend fun capture(
        budget: TandemDatabase,
        main: TandemDatabase,
        text: String,
        now: Long = NOW,
    ) = captureNotificationPayment(budget, main, null, BUDGET, text, TODAY, now)

    private suspend fun held(database: TandemDatabase) =
        LocalBudgetRepository(database) { NOW }.observeUnreviewedTransactionIds(BUDGET, accountId = null).first()

    private suspend fun pending(database: TandemDatabase) = LocalBudgetRepository(database) { NOW }.readPendingWrites(BUDGET)

    private fun withBudgets(block: suspend (budget: TandemDatabase, main: TandemDatabase) -> Unit) =
        runBlocking {
            val budget = database()
            val main = database()
            try {
                LocalBudgetRepository(budget) { NOW }.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, records())
                block(budget, main)
                assertFalse(AppPreferencesStore(main).read().values.any { it.contains("SWIGGY") || it.contains("Sent Rs") })
            } finally {
                budget.close()
                main.close()
            }
        }

    private fun database(): TandemDatabase =
        Room
            .inMemoryDatabaseBuilder<TandemDatabase>()
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()

    private fun records() =
        listOf(
            record("account", "checking", """{"id":"checking","name":"Checking","offbudget":false,"closed":false}"""),
            record("account", "hdfc", """{"id":"hdfc","name":"HDFC 1234","offbudget":false,"closed":false}"""),
            record("account", "savings", """{"id":"savings","name":"Savings","offbudget":false,"closed":false}"""),
        )

    private fun record(
        type: String,
        id: String,
        body: String,
    ) = RemoteBudgetRecord(
        budgetId = BUDGET,
        recordType = type,
        recordId = id,
        revision = "revision-1",
        bodyJson = body,
        generation = "generation-1",
        recordDate = null,
        accountId = null,
        amountMinor = null,
        budgetMonth = null,
    )

    private class MemoryInboxFile : InboxFile {
        val lines = mutableListOf<String>()

        override suspend fun append(line: String) {
            lines += line
        }

        override suspend fun lines(): List<String> = lines.toList()

        override suspend fun clear() {
            lines.clear()
        }
    }

    private companion object {
        const val BUDGET = "budget-1"
        const val TODAY = "2026-11-26"
        const val NOW = 1_795_000_000_000L
        const val PASSWORD = "correct horse"
        const val UPI_SENT = "Sent Rs.250.00 From HDFC Bank A/C *1234 To SWIGGY On 28/11/26 Ref 433212345678 Not You? Call 18002586161"
    }
}
