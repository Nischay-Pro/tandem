package app.tandemforactual.ui.core.automation

import app.tandemforactual.ui.newPlanningTestDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AutomationLogTest {
    @Test
    fun entriesAnEarlierVersionLoggedTakeTheirTransactionsOwnIds(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val log = AutomationLog(database, "budget")
                log.adoptTransactionIds { error("nothing to ask about") }
                val entry = AutomatedWrite("tandem:00000000-0000-4000-8000-000000000001", "op-1", "sms-1", "Tasker", 1_000L)
                val unknown = AutomatedWrite("tandem:00000000-0000-4000-8000-000000000002", "op-2", null, "Watch", 1_000L)
                log.add(entry)
                log.add(unknown)

                log.adoptTransactionIds { emptyMap() }
                assertEquals(listOf(entry, unknown), log.entries())
                log.adoptTransactionIds { mapOf(entry.transactionId to "row-1") }

                assertEquals(listOf(entry.copy(transactionId = "row-1"), unknown), log.entries())
                assertEquals("row-1", log.repeatOf("sms-1", 1_000L)?.transactionId)
            } finally {
                database.close()
            }
        }
}
