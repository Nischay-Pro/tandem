package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Edits made two hours ago and applied now, after another device changed the same budget in between. */
class NewerChangesTest {
    private val f = editsFixture()
    private val log = ActualBudgetEditLog(f.edits.writer)
    private val now = System.currentTimeMillis()
    private val made = EditMoment(now - 2 * HOUR, seenThrough = logged())
    private val groceries = f.id("categories", "Groceries")
    private val dining = f.id("categories", "Dining")

    private var writes = 0

    private fun logged() = f.one("SELECT max(id) AS id FROM messages_crdt")!!["id"] as Long

    private fun otherDevice(
        dataset: String,
        row: String,
        column: String,
        value: Any?,
        at: Long = now - HOUR,
    ) {
        val message = CrdtMessage(ActualTimestamp(at, writes++, "00000000000000bb"), dataset, row, column, CrdtValue.of(value))
        val writer = f.edits.writer
        writer.store.apply(listOf(message), writer.clock, deferUnknownSchema = false)
    }

    private fun assignElsewhere(
        category: String,
        amount: Long,
        month: String = MONTH,
        at: Long = now - HOUR,
    ) {
        val id = f.one("SELECT id FROM zero_budgets WHERE month = ? AND category = ?", ActualMonths.dbMonth(month), category)!!["id"]
        otherDevice("zero_budgets", id as String, "amount", amount, at)
    }

    private fun assigned(
        category: String,
        month: String = MONTH,
    ) = f.edits.getBudget(month, category)

    private fun note(id: String) = f.one("SELECT note FROM notes WHERE id = ?", id)?.get("note")

    private fun send(
        id: String = "op",
        moment: EditMoment = made,
        edit: ActualBudgetEdits.() -> Unit,
    ) = log.applyOnce(EditOnce(id, { "" }, { }), moment) { f.edits.edit() }

    /** The edit is refused, and neither the budget, the log nor the clock keeps anything of it. */
    private fun asks(edit: ActualBudgetEdits.() -> Unit) {
        val before = logged()
        val clock = f.edits.writer.clock.clock.timestamp
        assertEquals(CHANGED_ON_ANOTHER_DEVICE, assertFailsWith<ActualEditException> { send(edit = edit) }.code)
        assertEquals(before, logged())
        assertEquals(clock, f.edits.writer.clock.clock.timestamp)
        assertNull(log.find("op"))
    }

    @Test
    fun anAmountAnotherDeviceChangedSinceIsKept() {
        assignElsewhere(groceries, 30_000)
        asks { setBudgetAmount(groceries, MONTH, 20_000) }
        assertEquals(30_000L, assigned(groceries))

        send { setBudgetAmount(dining, MONTH, 20_000) }
        assertEquals(20_000L, assigned(dining))
    }

    @Test
    fun theSameValueAnEarlierChangeOrOneAlreadySeenNeverAsks() {
        assignElsewhere(groceries, 20_000)
        send("same") { setBudgetAmount(groceries, MONTH, 20_000) }

        assignElsewhere(dining, 1_000, at = now - 3 * HOUR)
        send("earlier") { setBudgetAmount(dining, MONTH, 2_000) }

        assignElsewhere(groceries, 5_000, at = now)
        send("seen", EditMoment(now - 2 * HOUR, seenThrough = logged())) { setBudgetAmount(groceries, MONTH, 6_000) }
        assertEquals(6_000L, assigned(groceries))
    }

    @Test
    fun ownChangesNeverAsk() {
        send("first") { setBudgetAmount(groceries, MONTH, 20_000) }
        send("second") { setBudgetAmount(groceries, MONTH, 25_000) }
        assertEquals(25_000L, assigned(groceries))
    }

    @Test
    fun aMoveAndItsUndoAskOnceEitherSideChanged() {
        assignElsewhere(groceries, 90_000, at = now - 3 * HOUR)
        val from = assigned(groceries)
        val to = assigned(dining)
        assignElsewhere(groceries, from + 7_000)
        asks { moveMoney(MONTH, groceries, dining, 100) }
        asks { undoMoveMoney(MONTH, MovedMoney(groceries, dining, 100, from, to)) }
        assertEquals(from + 7_000, assigned(groceries))
        assertEquals(to, assigned(dining))
    }

    @Test
    fun copyingAMonthAndDeletingIntoACategoryAskWhenTheirAmountsChanged() {
        assignElsewhere(groceries, 90_000)
        asks { copyBudgetMonth(MONTH) }
        asks { deleteCategory(dining, groceries) }
        assertEquals(90_000L, assigned(groceries))
        assertEquals(dining, f.id("categories", "Dining"))
    }

    @Test
    fun aNoteAsksUnlessItKeepsWhatTheOtherDeviceWrote() {
        send("mine") { setCategoryNote(groceries, "Weekly") }
        val wrote = f.edits.writer.clock.clock.timestamp.millis
        otherDevice("notes", groceries, "note", "Monthly", at = wrote + 2)
        val sinceThen = EditMoment(wrote + 1, seenThrough = 0)
        Thread.sleep(5)
        val refused = assertFailsWith<ActualEditException> { send(moment = sinceThen) { setCategoryNote(groceries, "Weekly shop") } }
        assertEquals(CHANGED_ON_ANOTHER_DEVICE, refused.code)
        assertEquals("Monthly", note(groceries))
        send("kept", sinceThen) { setCategoryNote(groceries, "Monthly\nand weekly") }
        assertEquals("Monthly\nand weekly", note(groceries))
    }

    @Test
    fun aMoveKeepsTheLinesAnotherDeviceAddedToTheMonthsNote() {
        assignElsewhere(groceries, 90_000, at = now - 3 * HOUR)
        val month = ActualNoteIds.month(MONTH)
        otherDevice("notes", month, "note", "Their move")
        send("move") { moveMoney(MONTH, groceries, dining, 100) }
        assertTrue((note(month) as String).startsWith("Their move\n- Reassigned"))
        val moved = MovedMoney(groceries, dining, 100, assigned(groceries) + 100, assigned(dining) - 100)
        send("undo") { undoMoveMoney(MONTH, moved) }
        assertEquals("Their move", note(month))
    }

    @Test
    fun anOlderScheduleEditAsksOnlyAboutTheDetailItChanges() {
        val schedule = f.one("SELECT id, rule FROM schedules WHERE tombstone = 0")!!
        val id = schedule["id"] as String
        val rule = schedule["rule"] as String

        fun conditions() = f.one("SELECT conditions FROM rules WHERE id = ?", rule)!!["conditions"] as String
        val amount =
            buildJsonObject {
                put("amountOp", "is")
                put("amountMinor", -170_000)
            }
        otherDevice("rules", rule, "conditions", conditions().replace("-150000", "-160000"))
        asks { schedules.edit(id, amount) }
        assertTrue("-160000" in conditions())

        send("name") { schedules.edit(id, buildJsonObject { put("name", "Flat") }) }
        assertEquals("Flat", f.one("SELECT name FROM schedules WHERE id = ?", id)!!["name"])
        assertTrue("-160000" in conditions())

        otherDevice("schedules", id, "name", "House", at = now + HOUR)
        val late = EditMoment(now, seenThrough = 0)
        assertFailsWith<ActualEditException> { send(moment = late) { schedules.rename(id, "Home") } }
    }

    @Test
    fun aDeleteAsksWhenAnotherDeviceChangedAnythingAboutTheRow() {
        val schedule = f.one("SELECT id, rule FROM schedules WHERE tombstone = 0")!!
        val id = schedule["id"] as String
        otherDevice("schedules", id, "completed", 0L)
        otherDevice("categories", dining, "sort_order", 5L)
        otherDevice("categories", dining, "goal_def", "[]")
        otherDevice("categories", dining, "cleanup_def", "[]")
        otherDevice("rules", schedule["rule"] as String, "stage", "pre")
        asks { schedules.delete(id) }
        assertEquals(0L, f.one("SELECT tombstone FROM schedules WHERE id = ?", id)!!["tombstone"])
        send("delete dining") { deleteCategory(dining, null) }

        otherDevice("categories", groceries, "name", "Food")
        asks { deleteCategory(groceries, null) }
        send("chosen", EditMoment(System.currentTimeMillis(), logged())) { deleteCategory(groceries, null) }
        assertEquals(1L, f.one("SELECT tombstone FROM categories WHERE id = ?", groceries)!!["tombstone"])
    }

    @Test
    fun closingAnAccountIgnoresWhatABankSyncWroteToIt() {
        val savings = f.id("accounts", "Savings")
        f.db.execute("UPDATE accounts SET bank = 'b1' WHERE id = ?", savings)
        otherDevice("accounts", savings, "balance_current", 5_000L)
        otherDevice("accounts", savings, "last_sync", "1790000000000")
        otherDevice("accounts", savings, "bank_sync_status", "ok")
        send { closeAccount(savings, f.id("accounts", "Checking"), groceries) }
        assertEquals(1L, f.one("SELECT closed FROM accounts WHERE id = ?", savings)!!["closed"])

        val wallet = f.edits.createAccount("Wallet", false, null)
        otherDevice("accounts", wallet, "balance_current", 0L)
        send("empty") { closeAccount(wallet, null, null) }
        assertEquals(1L, f.one("SELECT tombstone FROM accounts WHERE id = ?", wallet)!!["tombstone"])
    }

    @Test
    fun anEditHeldBehindAChosenOneIsNotAskedAboutAgain() {
        assignElsewhere(groceries, 30_000)
        send("chosen", EditMoment(System.currentTimeMillis(), logged())) { setBudgetAmount(groceries, MONTH, 20_000) }
        send("held") { setBudgetAmount(groceries, MONTH, 25_000) }
        assertEquals(25_000L, assigned(groceries))

        assignElsewhere(dining, 1_000)
        send("same value") { setBudgetAmount(dining, MONTH, 1_000) }
        asks { setBudgetAmount(dining, MONTH, 2_000) }
    }

    @Test
    fun aScheduleEditWritesOnlyWhatItChanges() {
        val id = f.one("SELECT id FROM schedules WHERE tombstone = 0")!!["id"] as String

        fun written(change: ActualScheduleEdits.() -> Unit): Set<Any?> {
            val before = logged()
            f.edits.schedules.change()
            return f.db
                .query("SELECT DISTINCT column FROM messages_crdt WHERE id > ?", before)
                .map { it["column"] }
                .toSet()
        }
        assertEquals(setOf<Any?>("name"), written { edit(id, buildJsonObject { put("name", "Flat") }) })
        assertEquals(emptySet(), written { edit(id, buildJsonObject { put("name", "Flat") }) })
        assertEquals(setOf<Any?>("posts_transaction"), written { edit(id, buildJsonObject { put("postsTransaction", true) }) })
        assertEquals(
            setOf<Any?>("conditions"),
            written {
                edit(
                    id,
                    buildJsonObject {
                        put("amountOp", "is")
                        put("amountMinor", -170_000)
                    },
                )
            },
        )
        assertEquals(setOf<Any?>("actions"), written { edit(id, buildJsonObject { put("categoryId", groceries) }) })
    }

    @Test
    fun arrivalsTellWhichMessagesWereHereByATime() {
        val store = crdtDb()
        try {
            val arrivals = MessageArrivals(store.db)
            arrivals.note(1_000)
            assertEquals(0L, arrivals.momentOf(5_000).seenThrough)

            val clock = store.loadClock()
            store.apply(listOf(msg(10, "payees", "name", CrdtValue.Text("One"))), clock, true)
            arrivals.note(2_000)
            arrivals.note(3_000)
            store.apply(listOf(msg(20, "payees", "name", CrdtValue.Text("Two"))), clock, true)
            arrivals.note(4_000)

            assertEquals(listOf(0L, 1L, 1L, 2L), listOf(1_999L, 2_000L, 3_999L, 4_000L).map { arrivals.momentOf(it).seenThrough })
        } finally {
            store.db.close()
        }
    }

    private companion object {
        const val HOUR = 3_600_000L
        const val MONTH = "2026-11"
    }
}
