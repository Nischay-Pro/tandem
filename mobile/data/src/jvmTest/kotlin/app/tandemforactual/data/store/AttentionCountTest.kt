package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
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
    fun countsUncategorizedSpendingAndImportsAwaitingApprovalOnce() =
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
                                """{"date":"2026-11-02","account":"checking","category":"food","importedId":"b-1","amount":-5}""",
                            ),
                            record("transaction", "both", """{"date":"2026-11-02","account":"checking","importedId":"b-2","amount":-5}"""),
                            record(
                                "transaction",
                                "let-in",
                                """{"date":"2026-11-02","account":"checking","category":"food","importedId":"b-3","amount":-5}""",
                            ),
                        ),
                )
                assertEquals(2, attentionCount(repository, emptyMap(), "budget"))
                val reviewing =
                    mapOf(
                        importReviewKey("budget", "checking") to "let-in",
                        importReviewKey("budget", "brokerage") to IMPORT_REVIEW_OFF,
                    )
                assertEquals(3, attentionCount(repository, reviewing, "budget"))
                val held = reviewing + (automationReviewKey("budget") to encodeHeldTransactions(setOf("sorted", "loose", "gone")))
                assertEquals(4, attentionCount(repository, held, "budget"))
                assertEquals(setOf("gone", "loose", "sorted"), decodeHeldTransactions("gone,loose,,sorted"))
                assertEquals(emptySet(), decodeHeldTransactions(null))
            } finally {
                database.close()
            }
        }
}
