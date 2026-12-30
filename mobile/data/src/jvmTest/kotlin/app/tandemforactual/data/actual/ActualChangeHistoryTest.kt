package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ActualChangeHistoryTest {
    private var now = 1_800_000_000_000L

    private fun writer(): ActualWriter {
        val resource = checkNotNull(javaClass.getResource("/actual/import-parity/budget.zip")).readBytes()
        val file = File.createTempFile("history", ".sqlite").apply { writeBytes(ZipArchive.read(resource).getValue("db.sqlite")) }
        file.deleteOnExit()
        val store = ActualMessageStore(ActualDatabase(BundledSQLiteDriver().open(file.path)))
        return ActualWriter(store, store.loadClock(), { now }) { UUID.randomUUID().toString() }
    }

    private fun ActualWriter.value(
        table: String,
        id: String,
        column: String,
    ) = db.first("SELECT $column FROM $table WHERE id = ?", id)?.get(column)

    @Test
    fun readsEditsAsChangeSetsAndUndoesThem() {
        val writer = writer()
        val history = ActualChangeHistory(writer)
        val payee =
            writer.batch {
                writer.insert("payees", mapOf("name" to "Cafe")).also {
                    writer.insert("payee_mapping", mapOf("id" to it, "targetId" to it))
                }
            }
        val account = writer.db.first("SELECT id FROM accounts WHERE tombstone = 0")!!["id"] as String
        now += 1_000
        val transaction =
            writer.insert(
                "transactions",
                mapOf("acct" to account, "amount" to -500L, "date" to 20261101L, "notes" to null, "description" to payee),
            )
        now += 1_000
        writer.batch {
            writer.update("payees", payee, mapOf("name" to "Corner Cafe"))
            writer.update("transactions", transaction, mapOf("amount" to -750L, "notes" to "lunch"))
        }

        val recent = history.recent()
        val edit = recent.first()
        assertEquals(2, edit.rows.size)
        assertEquals(
            FieldChange("name", CrdtValue.Text("Cafe"), CrdtValue.Text("Corner Cafe"), edit.rows[0].fields[0].timestamp),
            edit.rows[0].fields[0],
        )
        assertFalse(edit.rows[0].created)
        assertEquals("Corner Cafe", edit.rows[0].current["name"])
        assertFalse(RowChange("notes", "n", listOf(FieldChange("note", null, CrdtValue.Text("x"), "t"))).created)
        assertFalse(RowChange("payees", "p", listOf(FieldChange("name", null, CrdtValue.Text("x"), "t"))).created)
        assertFalse(RowChange("transactions", "t", listOf(FieldChange("amount", null, CrdtValue.Number(1.0), "t"))).created)
        assertTrue(recent[2].rows.first { it.dataset == "payees" }.created)
        assertFalse(recent[2].rows.first { it.dataset == "payees" }.deleted)

        assertEquals(UndoResult(3, 0), history.undo(edit))
        assertEquals("Cafe", writer.value("payees", payee, "name"))
        assertEquals(-500L, writer.value("transactions", transaction, "amount"))
        assertNull(writer.value("transactions", transaction, "notes"))
        assertEquals(UndoResult(0, 3), history.undo(edit))

        now += 1_000
        assertEquals(UndoResult(0, 0, kept = 1), history.undo(recent[2]))
        writer.batch { writer.delete("transactions", transaction) }
        now += 1_000
        assertEquals(UndoResult(1, 0), history.undo(recent[2]))
        assertEquals(1L, writer.value("payees", payee, "tombstone"))
        assertTrue(
            history
                .recent()
                .first()
                .rows
                .single()
                .deleted,
        )
        assertEquals(UndoResult(0, 1), history.undo(recent[2]))
        assertEquals(1, history.recent(limit = 1).size)
    }

    /** Gives [first] and [second] the accounts, amounts and payees of one transfer between two accounts. */
    private fun makeTransferSides(
        writer: ActualWriter,
        first: String,
        second: String,
    ) {
        val (from, to) =
            listOf("Current account", "Savings").map { name ->
                val account = writer.insert("accounts", mapOf("name" to name, "offbudget" to 0L))
                account to writer.insert("payees", mapOf("name" to "", "transfer_acct" to account))
            }
        val amount = (writer.value("transactions", first, "amount") as Number).toLong()
        writer.update("transactions", first, mapOf("acct" to from.first, "description" to to.second))
        val other =
            mapOf(
                "acct" to to.first,
                "description" to from.second,
                "amount" to -amount,
                "transferred_id" to first,
                "tombstone" to 0L,
            )
        writer.update("transactions", second, other)
    }

    private fun ActualWriter.uncategorizedTransaction(date: Long): String {
        val account = db.first("SELECT id FROM accounts WHERE tombstone = 0")!!["id"] as String
        val created =
            mapOf("acct" to account, "amount" to -6_348L, "date" to date, "cleared" to 1L, "reconciled" to 0L, "sort_order" to 1_000L)
        return insert("transactions", created)
    }

    private fun ActualWriter.sentLast(
        id: String,
        column: String,
    ) = db
        .first(
            "SELECT value FROM messages_crdt WHERE dataset = 'transactions' AND row = ? AND column = ? ORDER BY timestamp DESC LIMIT 1",
            id,
            column,
        )?.get("value")

    private fun checkEmptiedAgain(
        writer: ActualWriter,
        ids: List<String>,
        undone: UndoResult,
        reverted: Int,
    ) {
        assertEquals(UndoResult(reverted, 0), undone)
        ids.forEach { id ->
            listOf("category", "description", "notes").forEach { column ->
                assertNull(writer.value("transactions", id, column), column)
                assertEquals("0:", writer.sentLast(id, column), column)
            }
        }
    }

    @Test
    fun undoingARuleThatSetCategoryPayeeAndNotesOnUncategorizedEntriesEmptiesThemAgain() {
        val writer = writer()
        val history = ActualChangeHistory(writer)
        val payee = writer.insert("payees", mapOf("name" to "Trader Joe's"))
        val category = writer.db.first("SELECT id FROM categories WHERE tombstone = 0")!!["id"] as String
        val ids = (1..5).map { writer.uncategorizedTransaction(20_261_100L + it) }
        now += 1_000
        writer.batch {
            ids.forEach { writer.update("transactions", it, mapOf("category" to category, "description" to payee, "notes" to "Groceries")) }
        }

        val undone = history.undo(history.recent().first())

        checkEmptiedAgain(writer, ids, undone, reverted = 15)
    }

    @Test
    fun undoingABulkEditThatSetACategoryEmptiesItAgain() {
        val writer = writer()
        val history = ActualChangeHistory(writer)
        val category = writer.db.first("SELECT id FROM categories WHERE tombstone = 0")!!["id"] as String
        val ids = (1..3).map { writer.uncategorizedTransaction(20_261_100L + it) }
        now += 1_000
        writer.batch { ids.forEach { writer.update("transactions", it, mapOf("category" to category)) } }

        val undone = history.undo(history.recent().first())

        assertEquals(UndoResult(3, 0), undone)
        ids.forEach { assertNull(writer.value("transactions", it, "category")) }
        ids.forEach { assertEquals("0:", writer.sentLast(it, "category")) }
    }

    @Test
    fun undoingASingleEditThatSetANoteAndPayeeEmptiesThemAgain() {
        val writer = writer()
        val history = ActualChangeHistory(writer)
        val payee = writer.insert("payees", mapOf("name" to "Apotheke am Markt"))
        val id = writer.uncategorizedTransaction(20_261_104L)
        now += 1_000
        writer.update("transactions", id, mapOf("description" to payee, "notes" to "Cold medicine"))

        val undone = history.undo(history.recent().first())

        assertEquals(UndoResult(2, 0), undone)
        assertNull(writer.value("transactions", id, "description"))
        assertNull(writer.value("transactions", id, "notes"))
        assertEquals("0:", writer.sentLast(id, "description"))
        assertEquals("0:", writer.sentLast(id, "notes"))
    }

    @Test
    fun undoingAnImportThatFilledAnExistingEntryEmptiesTheFilledColumnsAgain() {
        val writer = writer()
        val history = ActualChangeHistory(writer)
        val payee = writer.insert("payees", mapOf("name" to "Joint checking transfer"))
        val id = writer.uncategorizedTransaction(20_261_105L)
        now += 1_000
        writer.batch {
            writer.update(
                "transactions",
                id,
                mapOf("description" to payee, "imported_description" to "ACH CREDIT JOINT", "notes" to "Rent share"),
            )
        }

        val undone = history.undo(history.recent().first())

        assertEquals(UndoResult(3, 0), undone)
        listOf("description", "imported_description", "notes").forEach { column ->
            assertNull(writer.value("transactions", id, column), column)
            assertEquals("0:", writer.sentLast(id, column), column)
        }
    }

    @Test
    fun anEmptyColumnOfAnEntryFromTheDownloadedBudgetStaysAsTheEditLeftItBecauseNothingSaysWhatItWas() {
        val writer = writer()
        val history = ActualChangeHistory(writer)
        val transaction = writer.db.first("SELECT id FROM transactions WHERE tombstone = 0")!!["id"] as String
        now += 1_000
        writer.update("transactions", transaction, mapOf("notes" to "Added later"))

        assertEquals(UndoResult(0, 0, 0, 1), history.undo(history.recent().first()))
        assertEquals("Added later", writer.value("transactions", transaction, "notes"))
    }

    @Test
    fun aLogThatLostTheCreationNeverEmptiesAColumnItCannotProveWasEmpty() {
        listOf("category" to "cat-x", "description" to "payee-x", "notes" to "Weekly shop", "parent_id" to "p-x")
            .forEach { (column, original) ->
                val writer = writer()
                val history = ActualChangeHistory(writer)
                val id = writer.uncategorizedTransaction(20_261_100L)
                writer.db.execute("UPDATE transactions SET $column = ? WHERE id = ?", original, id)
                writer.db.execute("DELETE FROM messages_crdt WHERE row = ?", id)
                now += 1_000
                writer.update("transactions", id, mapOf("cleared" to 1L))
                now += 1_000
                writer.update("transactions", id, mapOf(column to "replaced"))

                val undone = history.undo(history.recent().first())

                assertEquals(UndoResult(0, 0, 0, 1), undone, column)
                assertEquals("replaced", writer.value("transactions", id, column), column)
            }
    }

    @Test
    fun aChangedTransferLinkOfALogThatLostTheCreationIsRefusedAndStays() {
        val writer = writer()
        val history = ActualChangeHistory(writer)
        val id = writer.uncategorizedTransaction(20_261_100L)
        writer.db.execute("UPDATE transactions SET transferred_id = 't-x' WHERE id = ?", id)
        writer.db.execute("DELETE FROM messages_crdt WHERE row = ?", id)
        now += 1_000
        writer.update("transactions", id, mapOf("cleared" to 1L))
        now += 1_000
        writer.update("transactions", id, mapOf("transferred_id" to "replaced"))

        assertFailsWith<ActualEditException> { history.undo(history.recent().first()) }
        assertEquals("replaced", writer.value("transactions", id, "transferred_id"))
    }

    @Test
    fun acctDateAndAmountFromThreeSeparateEditsAreNotACreation() {
        val writer = writer()
        val history = ActualChangeHistory(writer)
        val id = writer.uncategorizedTransaction(20_261_100L)
        writer.db.execute("DELETE FROM messages_crdt WHERE row = ?", id)
        listOf("acct" to "account-1", "date" to 20_261_101L, "amount" to -6_348L).forEach { (column, value) ->
            now += 1_000
            writer.update("transactions", id, mapOf(column to value))
        }
        now += 1_000
        writer.update("transactions", id, mapOf("notes" to "Added later"))

        assertEquals(UndoResult(0, 0, 0, 1), history.undo(history.recent().first()))
        assertEquals("Added later", writer.value("transactions", id, "notes"))
    }

    @Test
    fun oneEditOfAcctDateAndAmountAfterAResetIsNotACreation() {
        val writer = writer()
        val history = ActualChangeHistory(writer)
        val id = writer.uncategorizedTransaction(20_261_100L)
        writer.db.execute("DELETE FROM messages_crdt WHERE row = ?", id)
        now += 1_000
        writer.update("transactions", id, mapOf("acct" to "account-1", "date" to 20_261_101L, "amount" to -6_348L))
        now += 1_000
        writer.update("transactions", id, mapOf("notes" to "Added later"))

        assertEquals(UndoResult(0, 0, 0, 1), history.undo(history.recent().first()))
        assertEquals("Added later", writer.value("transactions", id, "notes"))
    }

    @Test
    fun aLaterChangeToAnotherFieldNeverBlocksUndoingTheNote() {
        val writer = writer()
        val history = ActualChangeHistory(writer)
        val id = writer.uncategorizedTransaction(20_261_100L)
        now += 1_000
        writer.update("transactions", id, mapOf("notes" to "#groceries"))
        val tagged = history.recent().first()
        now += 1_000
        writer.update("transactions", id, mapOf("cleared" to 0L))

        assertEquals(UndoResult(1, 0), history.undo(tagged))
        assertNull(writer.value("transactions", id, "notes"))
    }

    @Test
    fun aRowCreatedOnAnotherDeviceStillStartsEmptyWhenItsCreationIsInTheLog() {
        val writer = writer()
        val history = ActualChangeHistory(writer)
        val id = writer.uncategorizedTransaction(20_261_100L)
        writer.db.execute(
            "UPDATE messages_crdt SET timestamp = '1970-01-01T00:00:00.000Z-' || printf('%04X', id) || '-00000000deadbeef' WHERE row = ?",
            id,
        )
        now += 1_000
        writer.update("transactions", id, mapOf("notes" to "Added later"))

        assertEquals(UndoResult(1, 0), history.undo(history.recent().first()))
        assertNull(writer.value("transactions", id, "notes"))
    }

    @Test
    fun undoingARuleStaysEmptyEvenWhileTheRuleStillMatchesTheEntriesPayee() {
        val writer = writer()
        val history = ActualChangeHistory(writer)
        val payee = writer.insert("payees", mapOf("name" to "Trader Joe's"))
        val category = writer.db.first("SELECT id FROM categories WHERE tombstone = 0")!!["id"] as String
        writer.insert(
            "rules",
            mapOf(
                "stage" to null,
                "conditions_op" to "and",
                "conditions" to """[{"op":"is","field":"payee","value":"$payee","type":"id"}]""",
                "actions" to """[{"op":"set","field":"category","value":"$category","type":"id"}]""",
            ),
        )
        val ids = (1..2).map { writer.uncategorizedTransaction(20_261_100L + it) }
        now += 1_000
        writer.batch { ids.forEach { writer.update("transactions", it, mapOf("category" to category, "description" to payee)) } }

        val undone = history.undo(history.recent().first())

        assertEquals(UndoResult(4, 0), undone)
        ids.forEach {
            assertNull(writer.value("transactions", it, "category"))
            assertNull(writer.value("transactions", it, "description"))
        }
    }

    @Test
    fun undoingAnEditToARowDeletedSinceLeavesItDeletedAndSaysSo() {
        val writer = writer()
        val history = ActualChangeHistory(writer)
        val payee = writer.insert("payees", mapOf("name" to "Cafe"))
        now += 1_000
        writer.update("payees", payee, mapOf("name" to "Corner Cafe"))
        val rename = history.recent().first()
        now += 1_000
        writer.delete("payees", payee)

        assertEquals(UndoResult(0, 0, 1), history.undo(rename))
        assertEquals("Corner Cafe", writer.value("payees", payee, "name"))
        assertEquals(1L, writer.value("payees", payee, "tombstone"))
    }

    @Test
    fun aNewTagIsReadAsCreated() {
        assertTrue(RowChange("tags", "t", listOf(FieldChange("tag", null, CrdtValue.Text("zztest"), "t"))).created)
        assertFalse(RowChange("tags", "t", listOf(FieldChange("color", null, CrdtValue.Text("#FF0000"), "t"))).created)
    }

    @Test
    fun undoingEditsToRowsFromTheDownloadedBudgetRevertsThemInsteadOfDeleting() {
        val writer = writer()
        val history = ActualChangeHistory(writer)
        val payee = writer.db.first("SELECT id FROM payees WHERE tombstone = 0 AND name IS NOT NULL")!!["id"] as String
        val transaction = writer.db.first("SELECT id, acct FROM transactions WHERE tombstone = 0")!!
        val otherAccount = "another-account"
        val category = writer.db.first("SELECT id FROM categories WHERE tombstone = 0")!!["id"] as String

        now += 1_000
        writer.batch {
            writer.update("payees", payee, mapOf("name" to "Renamed"))
            writer.update("transactions", transaction["id"] as String, mapOf("acct" to otherAccount))
        }
        val moved = history.recent().first()
        assertTrue(moved.rows.none { it.created })
        assertEquals(UndoResult(0, 1, unknown = 1), history.undo(moved))
        assertEquals(0L, writer.value("payees", payee, "tombstone"))
        assertEquals(0L, writer.value("transactions", transaction["id"] as String, "tombstone"))

        now += 1_000
        writer.insert("zero_budgets", mapOf("id" to "202611-$category", "month" to 202611L, "category" to category, "amount" to 5_000L))
        assertEquals(UndoResult(1, 2), history.undo(history.recent().first()))
        assertEquals(0L, writer.value("zero_budgets", "202611-$category", "amount"))

        now += 1_000
        writer.delete("payees", payee)
        assertEquals(UndoResult(1, 0), history.undo(history.recent().first()))
        assertEquals(0L, writer.value("payees", payee, "tombstone"))

        writer.db.execute(
            "INSERT INTO messages_crdt (timestamp, dataset, row, column, value) VALUES (?, 'payees', ?, 'favorite', 'X:unreadable')",
            "1970-01-01T00:00:00.000Z-0000-0000000000000001",
            payee,
        )
        now += 1_000
        writer.update("payees", payee, mapOf("favorite" to 1L))
        assertEquals(UndoResult(0, 1), history.undo(history.recent().first()))
    }

    @Test
    fun undoingAnEditThatWritesOneCellTwiceRestoresTheValueFromBeforeTheEdit() {
        val writer = writer()
        val history = ActualChangeHistory(writer)
        val payee = writer.insert("payees", mapOf("name" to "Cafe"))
        now += 1_000
        writer.batch {
            writer.update("payees", payee, mapOf("name" to "Diner"))
            writer.update("payees", payee, mapOf("name" to "Corner Cafe"))
        }

        val edit = history.recent().first()
        val field =
            edit.rows
                .single()
                .fields
                .single()
        assertEquals(CrdtValue.Text("Cafe"), field.before)
        assertEquals(CrdtValue.Text("Corner Cafe"), field.after)
        assertEquals(UndoResult(1, 0), history.undo(edit))
        assertEquals("Cafe", writer.value("payees", payee, "name"))
    }

    @Test
    fun undoingAnEditThatRewritesEveryRuleColumnRevertsInsteadOfDeleting() {
        val writer = writer()
        val history = ActualChangeHistory(writer)
        writer.db.execute(
            "INSERT INTO rules (id, stage, conditions, actions, conditions_op, tombstone) VALUES ('old', NULL, '[]', '[]', 'and', 0)",
        )
        val rule = mapOf("stage" to null, "conditions_op" to "and", "conditions" to "[{}]", "actions" to "[{}]")
        now += 1_000
        writer.update("rules", "old", rule)
        val edit = history.recent().first()
        assertFalse(edit.rows.single().created)
        assertEquals(UndoResult(0, 4), history.undo(edit))
        assertEquals(0L, writer.value("rules", "old", "tombstone"))

        now += 1_000
        val created = writer.insert("rules", rule + ("tombstone" to 0L))
        assertTrue(
            history
                .recent()
                .first()
                .rows
                .single()
                .created,
        )
        assertEquals(UndoResult(1, 0), history.undo(history.recent().first()))
        assertEquals(1L, writer.value("rules", created, "tombstone"))
    }

    @Test
    fun refusesToUndoATransferChangeWhoseEarlierLinkIsUnknown() {
        val writer = writer()
        val history = ActualChangeHistory(writer)
        val (first, second) =
            writer.db
                .query("SELECT id FROM transactions WHERE tombstone = 0 LIMIT 2")
                .map { it["id"] as String }
        now += 1_000
        writer.batch {
            writer.delete("transactions", first)
            writer.delete("transactions", second)
            writer.update("transactions", first, mapOf("transferred_id" to null))
        }
        assertFailsWith<ActualEditException> { history.undo(history.recent().first()) }
        assertEquals(1L, writer.value("transactions", first, "tombstone"))

        now += 1_000
        writer.update("transactions", first, mapOf("transferred_id" to second, "tombstone" to 0L))
        makeTransferSides(writer, first, second)
        now += 1_000
        writer.update("transactions", first, mapOf("transferred_id" to null))
        assertEquals(UndoResult(1, 0), history.undo(history.recent().first()))
        assertEquals(second, writer.value("transactions", first, "transferred_id"))
    }

    @Test
    fun anEditLargerThanTheScanWindowIsStillListed() {
        val writer = writer()
        val history = ActualChangeHistory(writer)
        writer.insert("payees", mapOf("name" to "Earlier"))
        now += 1_000
        writer.batch { (1..50).forEach { writer.insert("payees", mapOf("name" to "Shop $it")) } }

        val edit = history.recent(limit = 1).single()
        assertEquals(50, edit.rows.size)
        assertEquals(now, edit.millis)
        assertEquals(2, history.recent(limit = 2).size)
    }

    @Test
    fun aBatchLargerThanOneMillisecondsCounterStillSaves() {
        val writer = writer()
        writer.clock.clock.timestamp =
            writer.clock.clock.timestamp
                .copy(millis = now, counter = ActualTimestamp.MAX_COUNTER - 2)
        val ids = writer.batch { (1..5).map { writer.insert("payees", mapOf("name" to "Shop $it")) } }
        assertEquals(5, writer.db.query("SELECT id FROM payees WHERE name LIKE 'Shop %'").size)
        assertEquals(now + 1, writer.clock.clock.timestamp.millis)
        assertEquals(
            ids.toSet(),
            writer.db
                .query("SELECT id FROM payees WHERE name LIKE 'Shop %'")
                .map { it["id"] }
                .toSet(),
        )
    }

    @Test
    fun keepsAnEditTogetherWhenTheClockTicksDuringIt() {
        val ticking = writer()
        val ticks = ActualWriter(ticking.store, ticking.clock, { now++ }) { UUID.randomUUID().toString() }
        val payee = ticks.insert("payees", mapOf("name" to "Cafe", "favorite" to 0L))
        ticks.atOneMoment {
            ticks.update("payees", payee, mapOf("name" to "Corner Cafe"))
            ticks.atOneMoment { ticks.update("payees", payee, mapOf("favorite" to 1L)) }
        }
        val edit = ActualChangeHistory(ticks).recent().first()
        assertEquals(
            listOf("name", "favorite"),
            edit.rows
                .single()
                .fields
                .map { it.column },
        )
        assertEquals(2, ActualChangeHistory(ticks).undo(edit).reverted)
    }

    @Test
    fun aRowIsRestoredOnlyWhenItsDeleteIsTakenBack() {
        fun tombstone(
            before: Double?,
            after: Double,
        ) = RowChange(
            "transactions",
            "t",
            listOf(FieldChange("tombstone", before?.let { CrdtValue.Number(it) }, CrdtValue.Number(after), "ts")),
        )

        assertTrue(tombstone(1.0, 0.0).restored)
        assertFalse(tombstone(0.0, 1.0).restored)
        assertFalse(tombstone(null, 0.0).restored)
        assertFalse(
            RowChange("transactions", "t", listOf(FieldChange("notes", CrdtValue.Number(1.0), CrdtValue.Number(0.0), "ts"))).restored,
        )
    }
}
