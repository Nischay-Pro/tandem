package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Undoing an edit of an entry that came with the download, whose log holds nothing before the edit. */
class OwnEditsUndoTest {
    private var now = 1_800_000_000_000L

    private inner class Budget(
        val writer: ActualWriter,
    ) {
        val db = writer.db
        val operations = ActualTransactionOperations(writer)
        val history = ActualChangeHistory(writer)
        val sent = mutableMapOf<String, OwnEdit>()
        val checking = idOf("SELECT id FROM accounts WHERE name = 'Checking'")
        val savings = idOf("SELECT id FROM accounts WHERE name = 'Savings'")
        val groceries = category("Groceries")
        val dining = category("Dining out")
        val market = payee("Corner Market")
        val bakery = payee("Hillside Bakery")

        private fun idOf(sql: String) = db.first(sql)!!["id"] as String

        private fun category(name: String): String {
            val group = idOf("SELECT id FROM category_groups WHERE is_income = 0 AND tombstone = 0")
            val existing = db.first("SELECT id FROM categories WHERE name = ? AND tombstone = 0", name)?.get("id") as String?
            val id = existing ?: writer.insert("categories", mapOf("name" to name, "cat_group" to group))
            if (existing == null) writer.insert("category_mapping", mapOf("id" to id, "transferId" to id))
            return id
        }

        private fun payee(name: String): String {
            val id = writer.insert("payees", mapOf("name" to name))
            writer.insert("payee_mapping", mapOf("id" to id, "targetId" to id))
            return id
        }

        /** An entry as a download leaves it: the row, and nothing about it in the change log. */
        fun downloaded(
            category: String? = null,
            payee: String? = null,
            notes: String? = null,
        ): String {
            val id = UUID.randomUUID().toString()
            db.execute(
                "INSERT INTO transactions (id, acct, amount, date, category, description, notes, cleared, reconciled, sort_order) " +
                    "VALUES (?, ?, -6348, 20261101, ?, ?, ?, 0, 0, 1)",
                id,
                checking,
                category,
                payee,
                notes,
            )
            return id
        }

        fun body(id: String) = checkNotNull(ActualBudgetReader(db).transaction(id))

        fun submit(
            id: String,
            vararg fields: Pair<String, Any?>,
            group: String? = null,
            base: JsonObject = body(id),
            wait: Long = 1_000,
        ): OperationStatus {
            now += wait
            val patch = JsonObject(fields.toMap().mapValues { element(it.value) })
            val operation = UUID.randomUUID().toString()
            sent[operation] = OwnEdit(operation, patch, base)
            return operations.submit(operation, id, "update", patch, base, group).status
        }

        /** A later write that leaves the edited cells alone, as another screen or device makes it. */
        fun later(
            table: String,
            id: String,
            vararg fields: Pair<String, Any?>,
        ) {
            now += 1_000
            writer.update(table, id, fields.toMap())
        }

        fun latest() = history.recent().first()

        fun edits(set: ChangeSet) = set.ownOperationIds(db).mapNotNull(sent::get)

        fun undo(set: ChangeSet = latest()) = history.undo(set, edits(set))

        fun value(
            id: String,
            column: String,
        ) = db.first("SELECT $column FROM transactions WHERE id = ?", id)?.get(column)
    }

    private fun element(value: Any?): JsonElement =
        when (value) {
            null -> JsonNull
            is Boolean -> JsonPrimitive(value)
            is Number -> JsonPrimitive(value)
            else -> JsonPrimitive(value.toString())
        }

    private fun withBudget(block: Budget.() -> Unit) {
        val resource = checkNotNull(javaClass.getResource("/actual/parity-envelope/budget.zip")).readBytes()
        val file = File.createTempFile("own-edits", ".sqlite").apply { writeBytes(ZipArchive.read(resource).getValue("db.sqlite")) }
        val db = ActualDatabase(BundledSQLiteDriver().open(file.path))
        try {
            val store = ActualMessageStore(db)
            Budget(ActualWriter(store, store.loadClock(), { now }) { UUID.randomUUID().toString() }).block()
        } finally {
            db.close()
            file.delete()
        }
    }

    @Test
    fun aSingleEditGoesBackToWhatTheEntryWasBefore() =
        withBudget {
            val id = downloaded(category = groceries, payee = market, notes = "Weekly shop")
            submit(id, "category" to dining, "payee" to bakery, "notes" to "Birthday cake")

            assertEquals(UndoResult(3, 0), undo())
            assertEquals(groceries, value(id, "category"))
            assertEquals(market, value(id, "description"))
            assertEquals("Weekly shop", value(id, "notes"))
        }

    @Test
    fun aBulkEditRestoresEveryEntryAndWhatWasEmptyBefore() =
        withBudget {
            val ids = (1..3).map { downloaded() }
            ids.forEach { submit(it, "category" to dining, "payee" to bakery, "notes" to "#groceries", group = "rule-apply") }
            val set = latest()

            assertEquals(ids.toSet(), set.rows.map { it.row }.toSet())
            assertEquals(UndoResult(9, 0), undo(set))
            ids.forEach {
                assertNull(value(it, "category"))
                assertNull(value(it, "description"))
                assertNull(value(it, "notes"))
            }
        }

    @Test
    fun anAmountDateClearedAndAccountGoBackToTheirOldValues() =
        withBudget {
            val id = downloaded(category = groceries)
            submit(id, "amount" to -7_598, "date" to "2026-12-31", "cleared" to true, "account" to savings)

            assertEquals(UndoResult(4, 0), undo())
            assertEquals(-6_348L, (value(id, "amount") as Number).toLong())
            assertEquals(20_261_101L, (value(id, "date") as Number).toLong())
            assertEquals(0L, (value(id, "cleared") as Number).toLong())
            assertEquals(checking, value(id, "acct"))
        }

    @Test
    fun clearingAFieldIsUndoneToo() =
        withBudget {
            val id = downloaded(category = groceries, payee = market, notes = "Weekly shop")
            submit(id, "category" to null, "payee" to null, "notes" to null)

            assertEquals(UndoResult(3, 0), undo())
            assertEquals(groceries, value(id, "category"))
            assertEquals(market, value(id, "description"))
            assertEquals("Weekly shop", value(id, "notes"))
        }

    @Test
    fun undoingTwiceChangesNothingTheSecondTime() =
        withBudget {
            val id = downloaded(category = groceries)
            submit(id, "category" to dining)
            val set = latest()
            now += 1_000
            undo(set)
            now += 1_000

            assertEquals(UndoResult(0, 1), undo(set))
            assertEquals(groceries, value(id, "category"))

            assertEquals(UndoResult(1, 0), undo())
            assertEquals(dining, value(id, "category"))
        }

    @Test
    fun aLaterChangeIsLeftAsItIs() =
        withBudget {
            val id = downloaded(category = groceries)
            submit(id, "category" to dining)
            val set = latest()
            now += 1_000
            writer.update("transactions", id, mapOf("category" to null))

            assertEquals(UndoResult(0, 1), undo(set))
            assertNull(value(id, "category"))
        }

    @Test
    fun anEditIsNotUsedForALaterChangeOnceTheLogLostIt() =
        withBudget {
            val id = downloaded(category = groceries)
            submit(id, "category" to dining)
            db.execute("DELETE FROM messages_crdt WHERE row = ?", id)
            now += 1_000
            writer.update("transactions", id, mapOf("category" to dining))

            assertEquals(emptyList(), latest().ownOperationIds(db))
            assertEquals(UndoResult(0, 0, 0, 1), history.undo(latest(), sent.values.toList()))
            assertEquals(dining, value(id, "category"))
        }

    @Test
    fun aChangeAnotherDeviceWroteAtTheSameMomentIsNotTakenForThisDevicesEdit() =
        withBudget {
            val id = downloaded(category = groceries)
            submit(id, "category" to dining)
            db.execute("UPDATE messages_crdt SET timestamp = replace(timestamp, ?, '00000000deadbeef') WHERE row = ?", latest().node, id)

            assertEquals(UndoResult(0, 0, 0, 1), history.undo(latest(), sent.values.toList()))
            assertEquals(dining, value(id, "category"))
        }

    @Test
    fun anEditStillWaitingToBeSentSaysNothingAboutAnEarlierChange() =
        withBudget {
            val id = downloaded()
            now += 1_000
            writer.update("transactions", id, mapOf("category" to dining))
            val waiting =
                OwnEdit(
                    "waiting",
                    JsonObject(mapOf("category" to element(dining))),
                    JsonObject(
                        mapOf("category" to element(groceries)),
                    ),
                )

            assertEquals(UndoResult(0, 0, 0, 1), history.undo(latest(), listOf(waiting)))
            assertEquals(dining, value(id, "category"))
        }

    @Test
    fun anEditThatFoundItsValueAlreadyThereIsNotUsed() =
        withBudget {
            val id = downloaded(category = groceries)
            val before = body(id)
            now += 1_000
            writer.update("transactions", id, mapOf("category" to dining))

            assertEquals(OperationStatus.COMMITTED, submit(id, "category" to dining, base = before))
            assertEquals(UndoResult(0, 0, 0, 1), undo())
            assertEquals(dining, value(id, "category"))
        }

    @Test
    fun aSplitAndItsLinesAreReportedAsNotKnown() =
        withBudget {
            val id = downloaded(category = groceries)
            val line = downloaded(category = groceries)
            db.execute("UPDATE transactions SET isParent = 1, category = NULL WHERE id = ?", id)
            db.execute("UPDATE transactions SET isChild = 1, parent_id = ? WHERE id = ?", id, line)

            submit(line, "category" to dining)
            assertEquals(UndoResult(0, 0, 0, 1), undo())
            assertEquals(dining, value(line, "category"))

            submit(id, "notes" to "Anniversary dinner")
            assertEquals(UndoResult(0, 0, 0, 1), undo())
            assertEquals("Anniversary dinner", value(id, "notes"))
        }

    @Test
    fun reconciledAndTransferBasesAndSplitEditsAreNotUsed() =
        withBudget {
            val id = downloaded(category = groceries)
            submit(id, "category" to dining)
            val (operation, edit) = sent.entries.single()
            val base = checkNotNull(edit.base)
            val refused =
                listOf(
                    OwnEdit(operation, edit.patch, null),
                    OwnEdit(operation, edit.patch, JsonObject(mapOf("id" to element(id)))),
                    OwnEdit(operation, edit.patch, JsonObject(base + ("reconciled" to element(true)))),
                    OwnEdit(operation, edit.patch, JsonObject(base + ("transferId" to element("transfer-1")))),
                    OwnEdit(operation, JsonObject(edit.patch + ("subtransactions" to JsonNull)), base),
                    OwnEdit(operation, JsonObject(mapOf("category" to element(groceries))), base),
                )

            refused.forEach { assertEquals(UndoResult(0, 0, 0, 1), history.undo(latest(), listOf(it))) }
            assertEquals(dining, value(id, "category"))
        }

    @Test
    fun aPairWithOneUnknownHalfStaysAsItWasWrittenAndSaysSo() =
        withBudget {
            val id = downloaded()
            now += 1_000
            writer.update("transactions", id, mapOf("cleared" to 1L, "reconciled" to 1L))

            assertEquals(UndoResult(0, 0, 0, 2), undo())
            assertEquals(1L, (value(id, "cleared") as Number).toLong())
            assertEquals(1L, (value(id, "reconciled") as Number).toLong())
        }

    @Test
    fun aMoveOffBudgetKeepsItsClearedCategoryAndAccountTogether() =
        withBudget {
            val id = downloaded(category = groceries)
            db.execute("UPDATE accounts SET offbudget = 1 WHERE id = ?", savings)
            submit(id, "account" to savings)

            assertEquals(UndoResult(0, 0, 0, 2), undo())
            assertEquals(savings, value(id, "acct"))
            assertNull(value(id, "category"))
        }

    @Test
    fun anEntryReconciledSinceKeepsWhatTheEditWrote() =
        withBudget {
            val id = downloaded(category = groceries)
            submit(id, "cleared" to true)
            val set = latest()
            later("transactions", id, "reconciled" to 1L)

            assertEquals(UndoResult(0, 0, 0, kept = 1), undo(set))
            assertEquals(1L, (value(id, "cleared") as Number).toLong())
        }

    @Test
    fun anEntryMadeATransferSinceKeepsItsAmount() =
        withBudget {
            val id = downloaded(category = groceries)
            submit(id, "amount" to -7_598)
            val set = latest()
            val other = downloaded()
            db.execute("UPDATE transactions SET amount = 7598, transferred_id = ? WHERE id = ?", id, other)
            later("transactions", id, "transferred_id" to other)

            assertEquals(UndoResult(0, 0, 0, kept = 1), undo(set))
            assertEquals(-7_598L, (value(id, "amount") as Number).toLong())
        }

    @Test
    fun anEntrySplitSinceKeepsItsAmount() =
        withBudget {
            val id = downloaded(category = groceries)
            submit(id, "amount" to -7_598)
            val set = latest()
            val line = downloaded()
            db.execute("UPDATE transactions SET amount = -7598, isChild = 1, parent_id = ? WHERE id = ?", id, line)
            later("transactions", id, "isParent" to 1L)

            assertEquals(UndoResult(0, 0, 0, kept = 1), undo(set))
            assertEquals(-7_598L, (value(id, "amount") as Number).toLong())
        }

    @Test
    fun anEntryDeletedSinceIsReportedAsGone() =
        withBudget {
            val id = downloaded(category = groceries)
            submit(id, "category" to dining)
            val set = latest()
            later("transactions", id, "tombstone" to 1L)

            assertEquals(UndoResult(0, 0, 1), undo(set))
            assertEquals(dining, value(id, "category"))
        }

    @Test
    fun twoEditsShownAsOneChangeNeverGoBackToTheMiddleValue() =
        withBudget {
            val id = downloaded(category = groceries)
            submit(id, "category" to dining)
            submit(id, "category" to null, wait = 0)

            assertEquals(UndoResult(0, 0, 0, 1), undo())
            assertNull(value(id, "category"))
        }

    @Test
    fun aFieldTheEditDidNotAskToChangeIsNotTakenFromItsBase() =
        withBudget {
            val id = downloaded()
            db.execute("UPDATE accounts SET offbudget = 1 WHERE id = ?", savings)
            submit(id, "account" to savings, "category" to null)

            assertEquals(UndoResult(0, 0, 0, 2), undo())
            assertEquals(savings, value(id, "acct"))
        }

    @Test
    fun aMoveIsNotUndoneIntoAnAccountDeletedSince() =
        withBudget {
            val id = downloaded(category = groceries)
            submit(id, "account" to savings)
            val set = latest()
            later("accounts", checking, "tombstone" to 1L)

            assertEquals(UndoResult(0, 0, 0, kept = 1, gone = 1), undo(set))
            assertEquals(savings, value(id, "acct"))
        }

    @Test
    fun theLogsEarlierAccountIsNotRestoredOnceThatAccountIsDeleted() =
        withBudget {
            val id = downloaded(category = groceries)
            later("transactions", id, "acct" to checking)
            later("transactions", id, "acct" to savings)
            val set = latest()
            later("accounts", checking, "tombstone" to 1L)

            assertEquals(UndoResult(0, 0, 0, kept = 1, gone = 1), undo(set))
            assertEquals(savings, value(id, "acct"))
        }

    @Test
    fun aScheduleLinkIsUndoneUnlessTheEarlierScheduleIsDeleted() =
        withBudget {
            val rent = writer.insert("schedules", mapOf("name" to "Rent"))
            val gym = writer.insert("schedules", mapOf("name" to "Gym membership"))
            val unlinked = downloaded()
            submit(unlinked, "schedule" to rent)

            assertEquals(UndoResult(1, 0), undo())
            assertNull(value(unlinked, "schedule"))

            val relinked = downloaded()
            db.execute("UPDATE transactions SET schedule = ? WHERE id = ?", gym, relinked)
            submit(relinked, "schedule" to rent)
            val set = latest()
            later("schedules", gym, "tombstone" to 1L)

            assertEquals(UndoResult(0, 0, 0, kept = 1, gone = 1), undo(set))
            assertEquals(rent, value(relinked, "schedule"))
        }

    @Test
    fun anEntryMadeATransferSinceStillGivesBackItsNotes() =
        withBudget {
            val id = downloaded(category = groceries, notes = "Weekly shop")
            submit(id, "notes" to "Gift")
            val set = latest()
            later("transactions", id, "transferred_id" to "counterpart")

            assertEquals(UndoResult(1, 0), undo(set))
            assertEquals("Weekly shop", value(id, "notes"))
        }

    @Test
    fun aCategoryDeletedSinceIsNotPutBackFromAnOwnEdit() =
        withBudget {
            val id = downloaded(category = groceries)
            submit(id, "category" to dining)
            val set = latest()
            later("categories", groceries, "tombstone" to 1L)

            assertEquals(UndoResult(0, 0, 0, kept = 1, gone = 1), undo(set))
            assertEquals(dining, value(id, "category"))
        }
}
