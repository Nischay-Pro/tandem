package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class AttentionCountTest {
    private fun record(
        type: String,
        id: String,
        json: String,
    ): RemoteBudgetRecord {
        val body = Json.parseToJsonElement(json) as JsonObject

        fun text(name: String) = (body[name] as? JsonPrimitive)?.takeIf { it.isString }?.content
        return RemoteBudgetRecord(
            "budget",
            type,
            id,
            "r-$id",
            json,
            "g",
            recordDate = text("date"),
            accountId = text("account"),
            categoryId = text("category"),
            amountMinor = (body["amount"] as? JsonPrimitive)?.content?.toLongOrNull(),
        )
    }

    @Test
    fun countsUncategorizedSpendingAndTransactionsToApproveOnce() =
        runBlocking {
            val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val repository = LocalBudgetRepository(database) { 1L }
                repository.applyFullSnapshot(
                    budgetId = "budget",
                    generation = "g",
                    cursor = "1",
                    expectedCheckpoint = null,
                    records =
                        listOf(
                            record("account", "checking", """{"id":"checking","offbudget":false}"""),
                            record("account", "brokerage", """{"id":"brokerage","offbudget":true}"""),
                            record("transaction", "loose", """{"date":"2026-11-01","account":"checking","amount":-100}"""),
                            record(
                                "transaction",
                                "sorted",
                                """{"date":"2026-11-01","account":"checking","category":"food","amount":-100}""",
                            ),
                            record("transaction", "invest", """{"date":"2026-11-01","account":"brokerage","amount":-100}"""),
                            record(
                                "transaction",
                                "bank",
                                """{"date":"2026-11-02","account":"checking","category":"food","notes":"Rent #unreviewed","amount":-5}""",
                            ),
                            record(
                                "transaction",
                                "both",
                                """{"date":"2026-11-02","account":"checking","notes":"#unreviewed","amount":-5}""",
                            ),
                            record(
                                "transaction",
                                "escaped",
                                """{"date":"2026-11-02","account":"checking","category":"food","notes":"##unreviewed","amount":-5}""",
                            ),
                            record(
                                "transaction",
                                "held",
                                """{"date":"2026-11-02","account":"brokerage","notes":"#Unreviewed #unreviewed","amount":-5}""",
                            ),
                        ),
                )
                assertEquals(4, attentionCount(repository, "budget"))
                assertEquals(setOf("bank", "both"), repository.observeUnreviewedTransactionIds("budget", "checking").first())
                assertEquals(setOf("bank", "both", "held"), repository.observeUnreviewedTransactionIds("budget", accountId = null).first())
            } finally {
                database.close()
            }
        }
}
