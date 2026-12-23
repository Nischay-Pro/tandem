package app.tandemforactual.data.actual

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A transaction naming a category deleted into another one ends in the one it went to, as Actual's category mapping has it. */
class MovedCategoryTransactionsTest {
    @Test
    fun anEnvelopeBudgetFollowsDeletedCategories() = followsDeletedCategories("parity-envelope")

    @Test
    fun aTrackingBudgetFollowsDeletedCategories() = followsDeletedCategories("parity-tracking")

    private fun followsDeletedCategories(name: String) {
        val f = editsFixture(name)
        val groceries = f.id("categories", "Groceries")
        val account = f.one("SELECT id FROM accounts WHERE tombstone = 0 AND offbudget = 0 ORDER BY sort_order")!!["id"] as String
        val group = f.edits.createCategoryGroup("Moved", false)
        val first = f.edits.createCategory(group, "First")
        val second = f.edits.createCategory(group, "Second")
        val third = f.edits.createCategory(group, "Third")
        val fourth = f.edits.createCategory(group, "Fourth")
        val create =
            buildJsonObject {
                put("account", account)
                put("amount", -1234)
                put("date", "2026-11-21")
                put("payee", JsonNull)
                put("category", JsonNull)
                put("notes", JsonNull)
                put("cleared", false)
            }

        fun submit(patch: JsonObject) =
            f.transactions.submit(UUID.randomUUID().toString(), UUID.randomUUID().toString(), "create", patch, null)

        fun line(
            amount: Long,
            category: String,
        ) = buildJsonObject {
            put("amount", amount)
            put("category", category)
        }

        f.edits.deleteCategory(first, second)
        f.edits.deleteCategory(second, groceries)
        f.edits.deleteCategory(fourth, third)
        f.edits.deleteCategory(third, null)

        fun inGroceries() = f.db.query("SELECT id FROM transactions WHERE category = ? AND tombstone = 0", groceries).size
        val before = inGroceries()
        val expense = submit(JsonObject(create + ("category" to JsonPrimitive(first))))
        assertEquals(OperationStatus.COMMITTED, expense.status)
        val split =
            submit(JsonObject(create + ("subtransactions" to JsonArray(listOf(line(-1000, groceries), line(-234, first))))))
        assertEquals(OperationStatus.COMMITTED, split.status)

        assertEquals(before + 3, inGroceries())
        assertEquals(0, f.db.query("SELECT id FROM transactions WHERE category IN (?, ?)", first, second).size)

        assertFailsWith<InvalidTransactionRequestException> {
            submit(JsonObject(create + ("subtransactions" to JsonArray(listOf(JsonPrimitive("odd"))))))
        }
        assertEquals("category-not-found", submit(JsonObject(create + ("category" to JsonPrimitive(third)))).errorCode)
        assertEquals("category-not-found", submit(JsonObject(create + ("category" to JsonPrimitive(fourth)))).errorCode)
        assertEquals("category-not-found", submit(JsonObject(create + ("category" to JsonPrimitive("missing")))).errorCode)
    }
}
