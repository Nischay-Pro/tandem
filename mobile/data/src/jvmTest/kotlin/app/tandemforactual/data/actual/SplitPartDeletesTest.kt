package app.tandemforactual.data.actual

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Removing a split's parts one at a time, which Actual keeps as a split until the last part goes. */
class SplitPartDeletesTest {
    private val fixture = editsFixture()
    private val operations = ActualTransactionOperations(fixture.edits.writer)
    private val reader = ActualBudgetReader(fixture.db)
    private val groceries = fixture.id("categories", "Groceries")

    @Test
    fun deletingAPartKeepsTheSplitWithTheAmountLeftToAssign() {
        val id = split(-600, -400)

        delete(partIds(id).last())

        assertEquals(JsonPrimitive(true), transaction(id)["isParent"])
        assertEquals(JsonPrimitive(-1000), transaction(id)["amount"])
        assertEquals(listOf(JsonPrimitive(-600)), parts(id).map { it["amount"] })
        assertEquals("""{"type":"SplitTransactionError","version":1,"difference":-400}""", error(id))
    }

    @Test
    fun deletingAPartThatHeldNothingLeavesNothingToAssign() {
        val id = split(-1000, 0)

        delete(partIds(id).last())

        assertEquals(JsonPrimitive(true), transaction(id)["isParent"])
        assertNull(error(id))
    }

    @Test
    fun deletingTheLastPartLeavesOneTransactionWithoutACategory() {
        val id = split(-600, -400)

        partIds(id).forEach(::delete)

        val left = transaction(id)
        assertEquals(JsonPrimitive(false), left["isParent"])
        assertEquals(JsonNull, left["category"])
        assertEquals(JsonPrimitive(-1000), left["amount"])
        assertEquals(emptyList(), parts(id))
        assertNull(error(id))
    }

    @Test
    fun givingTheOnePartLeftTheWholeAmountSettlesTheSplit() {
        val id = split(-600, -400)
        delete(partIds(id).last())

        resplit(id, buildJsonObject { put("subtransactions", JsonArray(listOf(part(-1000, partIds(id).single())))) })

        assertEquals(JsonPrimitive(true), transaction(id)["isParent"])
        assertEquals(listOf(JsonPrimitive(-1000)), parts(id).map { it["amount"] })
        assertNull(error(id))
    }

    @Test
    fun removingASplitWithAnAmountLeftToAssignLeavesNoTraceOfIt() {
        val id = split(-600, -400)
        delete(partIds(id).last())

        resplit(
            id,
            buildJsonObject {
                put("subtransactions", JsonArray(emptyList()))
                put("category", groceries)
            },
        )

        assertEquals(JsonPrimitive(false), transaction(id)["isParent"])
        assertNull(error(id))
    }

    @Test
    fun undoingTheLastPartsDeleteAfterTheLogWasResetMakesItASplitAgain() {
        val id = split(-1000)
        fixture.db.execute("DELETE FROM messages_crdt")
        delete(partIds(id).single())

        assertEquals(UndoResult(3, 0), undoLast())

        assertEquals(JsonPrimitive(true), transaction(id)["isParent"])
        assertEquals(listOf(JsonPrimitive(-1000)), parts(id).map { it["amount"] })
    }

    @Test
    fun undoingAPartsDeleteAfterTheLogWasResetLeavesNothingToAssign() {
        val id = split(-600, -400)
        fixture.db.execute("DELETE FROM messages_crdt")
        delete(partIds(id).last())

        assertEquals(UndoResult(2, 0), undoLast())

        assertEquals(listOf(JsonPrimitive(-600), JsonPrimitive(-400)), parts(id).map { it["amount"] })
        assertNull(error(id))
    }

    @Test
    fun movingAmountsBetweenPartsAfterTheLogWasResetCannotBeUndone() {
        val id = split(-600, -400)
        fixture.db.execute("DELETE FROM messages_crdt")
        val (first, second) = partIds(id)
        resplit(id, buildJsonObject { put("subtransactions", JsonArray(listOf(part(-700, first), part(-300, second)))) })

        assertFailsWith<ActualEditException> { undoLast() }

        assertEquals(JsonPrimitive(true), transaction(id)["isParent"])
        assertEquals(listOf(JsonPrimitive(-700), JsonPrimitive(-300)), parts(id).map { it["amount"] })
    }

    @Test
    fun aRemovedPartWhoseAmountWentToAnotherIsNotBroughtBackAfterTheLogWasReset() {
        val id = split(-600, -400)
        fixture.db.execute("DELETE FROM messages_crdt")
        resplit(id, buildJsonObject { put("subtransactions", JsonArray(listOf(part(-1000, partIds(id).first())))) })

        val refused = assertFailsWith<ActualEditException> { undoLast() }

        assertEquals("Undo can’t tell what some of these amounts were before this change. Edit the transaction instead.", refused.message)
        assertEquals(listOf(JsonPrimitive(-1000)), parts(id).map { it["amount"] })
    }

    private fun undoLast(): UndoResult {
        val history = ActualChangeHistory(fixture.edits.writer)
        return history.undo(history.recent(1).single())
    }

    private fun part(
        amount: Long,
        id: String? = null,
    ) = buildJsonObject {
        if (id != null) put("id", id)
        put("amount", amount)
        put("category", groceries)
    }

    private fun split(vararg amounts: Long): String {
        val id = UUID.randomUUID().toString()
        val patch =
            buildJsonObject {
                put("account", fixture.id("accounts", "Checking"))
                put("amount", amounts.sum())
                put("date", "2026-11-21")
                put("payee", JsonNull)
                put("category", JsonNull)
                put("notes", JsonNull)
                put("cleared", false)
                put("subtransactions", JsonArray(amounts.map { part(it) }))
            }
        submit(id, "create", patch, null)
        return id
    }

    private fun delete(id: String) = submit(id, "delete", JsonObject(emptyMap()), transaction(id))

    private fun resplit(
        id: String,
        patch: JsonObject,
    ) = submit(id, "update", patch, transaction(id))

    private fun submit(
        id: String,
        action: String,
        patch: JsonObject,
        base: JsonObject?,
    ) {
        val outcome = operations.submit(UUID.randomUUID().toString(), id, action, patch, base)
        assertEquals(OperationStatus.COMMITTED, outcome.status, outcome.toString())
    }

    private fun transaction(id: String): JsonObject = checkNotNull(reader.transaction(id))

    private fun parts(id: String): List<JsonObject> = (transaction(id)["subtransactions"] as JsonArray).map { it as JsonObject }

    private fun partIds(id: String): List<String> = parts(id).map { (it["id"] as JsonPrimitive).content }

    private fun error(id: String): String? = fixture.one("SELECT error FROM transactions WHERE id = ?", id)?.get("error") as String?
}
