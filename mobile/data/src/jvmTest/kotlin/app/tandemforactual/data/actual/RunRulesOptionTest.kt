package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class RunRulesOptionTest {
    @Test
    fun addTransactionsAndReconcileSkipRulesWhenDisabled() {
        val f = editsFixture()
        val checking = f.edits.createAccount("Checking", false, null, 0L)
        createKeepmeRule(f.edits)
        val tx = ActualTransactions(f.edits.writer)
        val addedIds =
            tx.addTransactions(
                accountId = checking,
                transactions =
                    listOf(
                        mapOf(
                            "date" to "2026-11-20",
                            "amount" to -1500L,
                            "payee_name" to "Cafe",
                            "notes" to "keepme direct",
                        ),
                    ),
                runTransfers = false,
                runRules = false,
            )
        assertEquals(1, addedIds.size)
        assertEquals("keepme direct", f.one("SELECT notes FROM transactions WHERE id = ?", addedIds.single())!!["notes"])

        val importer = ActualImport(f.edits.writer)
        val result =
            importer.reconcile(
                accountId = checking,
                rows = listOf(ImportRow(date = "2026-11-21", amount = -2500L, payeeName = "Shop", notes = "keepme import")),
                runRules = false,
            )
        assertEquals(1, result.added.size)
        assertEquals("keepme import", f.one("SELECT notes FROM transactions WHERE id = ?", result.added.single())!!["notes"])
    }

    private fun createKeepmeRule(edits: ActualBudgetEdits) {
        edits.createRule(
            buildJsonObject {
                put("stage", "pre")
                put("conditionsOp", "and")
                put(
                    "conditions",
                    JsonArray(
                        listOf(
                            buildJsonObject {
                                put("field", "notes")
                                put("op", "contains")
                                put("value", "keepme")
                            },
                        ),
                    ),
                )
                put(
                    "actions",
                    JsonArray(
                        listOf(
                            buildJsonObject {
                                put("field", "notes")
                                put("op", "set")
                                put("value", "OVERWRITTEN")
                            },
                        ),
                    ),
                )
            },
        )
    }
}
