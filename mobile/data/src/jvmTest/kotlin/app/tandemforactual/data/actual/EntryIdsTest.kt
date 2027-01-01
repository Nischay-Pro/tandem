package app.tandemforactual.data.actual

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The rows that come with an entry: the same however often it is sent, and never an earlier row's. */
class EntryIdsTest {
    private class Budget(
        val fixture: BudgetEditsFixture = editsFixture(),
    ) {
        val db = fixture.db
        val operations = fixture.transactions
        val reader = ActualBudgetReader(db)
        val history = ActualChangeHistory(fixture.writer)
        val checking = fixture.id("accounts", "Checking")
        val savings = fixture.id("accounts", "Savings")
        val groceries = fixture.id("categories", "Groceries")
        val toSavings = transferPayee(savings)

        fun transferPayee(account: String) = db.first("SELECT id FROM payees WHERE transfer_acct = ?", account)!!["id"] as String

        fun submit(
            id: String,
            action: String,
            patch: JsonObject,
            operationId: String = uuid(),
            base: JsonObject? = reader.transaction(id),
        ) = assertEquals(OperationStatus.COMMITTED, operations.submit(operationId, id, action, patch, base).status)

        fun create(
            id: String,
            payee: String? = null,
            vararg lines: Long,
            operationId: String = uuid(),
        ) = submit(
            id,
            "create",
            buildJsonObject {
                put("account", checking)
                put("amount", AMOUNT)
                put("date", "2026-11-21")
                put("payee", payee)
                put("category", if (payee == null) groceries else null)
                put("notes", JsonNull)
                put("cleared", false)
                if (lines.isNotEmpty()) put("subtransactions", JsonArray(lines.map { line(it) }))
            },
            operationId,
        )

        fun line(
            amount: Long,
            id: String? = null,
        ) = buildJsonObject {
            id?.let { put("id", it) }
            put("amount", amount)
            put("category", groceries)
        }

        fun resplit(
            id: String,
            lines: List<JsonElement>,
            operationId: String = uuid(),
            base: JsonObject? = reader.transaction(id),
        ) = submit(id, "update", JsonObject(mapOf("subtransactions" to JsonArray(lines))), operationId, base)

        fun payee(
            id: String,
            payee: String?,
            operationId: String = uuid(),
            base: JsonObject? = reader.transaction(id),
        ) = submit(id, "update", buildJsonObject { put("payee", payee) }, operationId, base)

        /** Every transaction row but where it sorts, which is when it was written. */
        fun rows(): List<String> =
            db
                .query(
                    "SELECT id, acct, amount, description, transferred_id, parent_id, tombstone FROM transactions ORDER BY id",
                ).map { it.toString() }

        private val downloaded = db.query("SELECT id FROM transactions").map { it["id"] }.toSet()

        /** The amounts of the entries saved since the budget was downloaded. */
        fun live(): List<Long> =
            db
                .query("SELECT id, amount FROM transactions WHERE tombstone = 0")
                .filter { it["id"] !in downloaded }
                .map { (it["amount"] as Number).toLong() }
                .sorted()

        fun lineIds(id: String) = reader.transaction(id)!!.splitLineIds()

        fun other(id: String) = (reader.transaction(id)!!["transferId"] as JsonPrimitive).content

        /** The device lost what it knew about sent operations, as a fresh copy has. */
        fun forgetOperations() = db.execute("DELETE FROM tandem_operations")
    }

    /** [send] on two copies of one budget, as a device and the copy it downloaded again send the same thing. */
    private fun assertSameRows(send: Budget.() -> Unit) {
        val rows = List(2) { Budget().also(send).rows() }
        assertEquals(rows[0], rows[1])
    }

    @Test
    fun anEntrySentTwiceWritesTheSameRows() {
        val id = uuid()
        assertSameRows { create(id, toSavings, operationId = id) }
        assertSameRows { create(id, null, -1000, -234, operationId = id) }
    }

    @Test
    fun anEditSentTwiceWritesTheSameRows() {
        val (id, first, second) = List(3) { uuid() }
        assertSameRows {
            create(id, null, -1000, -234, operationId = id)
            val kept = lineIds(id)
            resplit(id, listOf(line(-1000, kept[0]), line(-200, kept[1]), line(-34)), first)
        }
        assertSameRows {
            create(id, operationId = id)
            payee(id, toSavings, second)
        }
    }

    @Test
    fun aTransferLineOfActualsOwnSplitSentTwiceWritesTheSameRows() {
        val (id, edit) = List(2) { uuid() }
        assertSameRows {
            create(id, null, -1000, -234, operationId = id)
            payee(lineIds(id)[0], toSavings, edit)
            assertEquals(listOf(AMOUNT, -1000, -234, 1000), live())
        }
    }

    @Test
    fun aPostedTransferAndANewPayeeSentTwiceWriteTheSameRows() {
        val (schedule, posted, entry) = List(3) { uuid() }
        assertSameRows {
            val transfer = toSavings
            fixture.edits.schedules.create(
                schedule,
                buildJsonObject {
                    put("accountId", checking)
                    put("payeeId", transfer)
                    put("amountOp", "is")
                    put("amountMinor", AMOUNT)
                    put("date", "2026-12-01")
                },
            )
            fixture.edits.schedules.post(schedule, "2026-12-01", 0, posted, "2026-12-01")
            assertEquals(listOf(AMOUNT, -AMOUNT), live())
        }
        val payees =
            List(2) {
                Budget().run {
                    submit(
                        entry,
                        "create",
                        buildJsonObject {
                            put("account", checking)
                            put("amount", AMOUNT)
                            put("date", "2026-11-21")
                            put("payee", JsonNull)
                            put("payee_name", "Hillside Bakery")
                            put("category", groceries)
                            put("notes", JsonNull)
                            put("cleared", false)
                        },
                        entry,
                    )
                    reader.transaction(entry)!!["payee"]
                }
            }
        assertTrue(payees[0] != JsonNull)
        assertEquals(payees[0], payees[1])
    }

    @Test
    fun twoEntriesWithTheSameContentKeepTheirOwnRows() =
        with(Budget()) {
            val (first, second) = List(2) { uuid() }
            create(first, toSavings)
            create(second, toSavings)
            assertTrue(other(first) != other(second))
            assertEquals(listOf(AMOUNT, AMOUNT, -AMOUNT, -AMOUNT), live())
        }

    @Test
    fun aRemovedLineStaysRemovedWhenLinesAreAddedAgain() =
        with(Budget()) {
            val id = uuid()
            create(id, null, -1234)
            val first = line(-1000, lineIds(id)[0])
            val before = reader.transaction(id)
            val add = uuid()
            resplit(id, listOf(first, line(-234)), add)
            val removed = lineIds(id)[1]
            resplit(id, listOf(line(-1234, lineIds(id)[0])))
            resplit(id, listOf(first, line(-234)))
            assertTrue(removed !in lineIds(id))
            assertEquals(listOf(AMOUNT, -1000, -234), live())

            // The edit that first added a line, sent again by a device that no longer knows it did.
            resplit(id, listOf(line(-1234, lineIds(id)[0])))
            forgetOperations()
            resplit(id, listOf(first, line(-234)), add, before)
            assertTrue(removed !in lineIds(id))
            assertEquals(listOf(AMOUNT, -1000, -234), live())
        }

    @Test
    fun aTransferMovedToAnotherAccountTurnedBackAndForthKeepsOnePair() =
        with(Budget()) {
            val third = db.first("SELECT id FROM accounts WHERE id NOT IN (?, ?) AND tombstone = 0", checking, savings)!!["id"] as String
            val id = uuid()
            create(id)
            val plain = reader.transaction(id)
            val turn = uuid()
            payee(id, toSavings, turn)
            val first = other(id)
            payee(id, transferPayee(third))
            assertEquals(first, other(id))
            payee(id, null)
            assertEquals(listOf(AMOUNT), live())
            payee(id, toSavings)
            assertTrue(other(id) != first)
            assertEquals(listOf(AMOUNT, -AMOUNT), live())

            // The edit that first made it a transfer, sent again by a device that no longer knows it did.
            payee(id, null)
            forgetOperations()
            payee(id, toSavings, turn, plain)
            assertTrue(other(id) != first)
            assertEquals(listOf(AMOUNT, -AMOUNT), live())
        }

    @Test
    fun undoAndRedoKeepTheSameRows() =
        with(Budget()) {
            val (transfer, split) = List(2) { uuid() }
            listOf<() -> Unit>({ create(transfer, toSavings) }, { create(split, null, -1000, -234) }).forEach { save ->
                val before = live()
                save()
                val after = live()
                val rows = rows()
                history.undo(history.recent().first())
                assertEquals(before, live())
                history.undo(history.recent().first())
                assertEquals(after, live())
                assertEquals(rows, rows())
            }
        }

    private companion object {
        const val AMOUNT = -1234L

        fun uuid() = UUID.randomUUID().toString()
    }
}
