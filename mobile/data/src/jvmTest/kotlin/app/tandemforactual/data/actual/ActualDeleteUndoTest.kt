package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class ActualDeleteUndoTest {
    private val month = "2026-11"
    private val categoryChanged = "This category changed after it was deleted, so undo can’t bring it back exactly"
    private val scheduleChanged = "This schedule changed after it was deleted, so undo can’t bring it back exactly"

    @Test
    fun undoingADeleteThatMovedBudgetsAndMappingsPutsEverythingBack() {
        for (name in listOf("parity-envelope", "parity-tracking")) {
            val f = editsFixture(name)
            val group = f.spendingGroup()
            val flights = f.edits.createCategory(group, "Flights")
            val hotels = f.edits.createCategory(group, "Hotels")
            val trips = f.edits.createCategory(group, "Trips")
            f.edits.setBudgetAmount(flights, month, 700)
            f.edits.setBudgetAmount(trips, month, 10_500)
            f.edits.deleteCategory(hotels, flights)
            val before = f.state(flights, trips)

            val deletion = checkNotNull(f.edits.deleteCategory(flights, trips))
            assertEquals(11_200L, f.category(month, trips).value("budgeted"))
            assertEquals(trips, f.mapping(hotels))
            assertEquals(trips, f.mapping(flights))
            f.edits.restoreCategory(deletion)

            assertEquals(before, f.state(flights, trips))
            assertEquals(700L, f.category(month, flights).value("budgeted"))
            assertEquals(10_500L, f.category(month, trips).value("budgeted"))
            f.rejects(categoryChanged) { restoreCategory(deletion) }
        }
    }

    @Test
    fun undoingAnIncomeDeletePointsItsTransactionsBack() {
        val f = editsFixture()
        val salary = f.id("categories", "Income")
        val bonus = f.edits.createCategory(f.id("category_groups", "Income"), "Bonus")
        val before = f.state(bonus, salary)

        val deletion = checkNotNull(f.edits.deleteCategory(bonus, salary))
        assertEquals(salary, f.mapping(bonus))
        f.edits.restoreCategory(deletion)

        assertEquals(before, f.state(bonus, salary))
    }

    @Test
    fun undoingADeleteWithoutATransferBringsTheCategoryBackOnceItsNameIsFree() {
        val f = editsFixture()
        val group = f.edits.createCategoryGroup("Travel", false)
        val flights = f.edits.createCategory(group, "Flights")
        val before = f.state(flights)
        assertEquals(null, f.edits.deleteCategory("missing", null))
        val deletion = checkNotNull(f.edits.deleteCategory(flights, null))
        val again = f.edits.createCategory(group, " flights ")

        f.rejects("A category with this name already exists in that group") { restoreCategory(deletion) }
        f.edits.deleteCategory(again, null)
        f.edits.restoreCategory(deletion)

        assertEquals(before, f.state(flights))
    }

    @Test
    fun undoChangesNothingWhenWhatTheDeleteWroteChangedSince() {
        val f = editsFixture()
        val group = f.spendingGroup()
        val dining = f.id("categories", "Dining")
        val trips = f.edits.createCategory(group, "Trips")
        f.edits.setBudgetAmount(trips, month, 500)
        val deletion = checkNotNull(f.edits.deleteCategory(trips, dining))
        f.edits.setBudgetAmount(dining, month, 1)

        f.rejects(categoryChanged) { restoreCategory(deletion) }
        f.rejects(categoryChanged) { restoreCategory(deletion.copy(categoryId = "missing")) }
        f.rejects(categoryChanged) { restoreCategory(CategoryDeletion("missing", "9", "9")) }
        assertEquals(1L, f.one("SELECT tombstone FROM categories WHERE id = ?", trips)!!["tombstone"])
        assertEquals(dining, f.mapping(trips))
    }

    @Test
    fun undoChangesNothingWhenTheDeletedAmountsOrGroupChangedSince() {
        val f = editsFixture()
        val group = f.edits.createCategoryGroup("Travel", false)
        val fares = f.edits.createCategory(group, "Fares")
        val trips = f.edits.createCategory(group, "Trips")
        f.edits.setBudgetAmount(trips, month, 500)
        val moved = checkNotNull(f.edits.deleteCategory(trips, fares))
        f.edits.writer.update(f.edits.budgetTable(), f.budgetRow(trips), mapOf("amount" to 1L))
        f.rejects(categoryChanged) { restoreCategory(moved) }

        val hotels = f.edits.createCategory(group, "Hotels")
        val gone = checkNotNull(f.edits.deleteCategory(hotels, null))
        f.edits.writer.delete("category_groups", group)
        f.rejects(categoryChanged) { restoreCategory(gone) }
    }

    @Test
    fun anOlderBudgetFromAnotherDeviceThatArrivesAfterTheDeleteRefusesUndo() {
        val f = editsFixture()
        val (flights, trips, deletion) = f.deleteIntoTrips()

        f.arriveLate(
            deletion,
            CrdtMessage(
                f.justBefore(deletion, f.budgetRow(flights)),
                f.edits.budgetTable(),
                f.budgetRow(flights),
                "amount",
                CrdtValue.of(900L),
            ),
        )
        assertEquals(900L, f.one("SELECT amount FROM ${f.edits.budgetTable()} WHERE id = ?", f.budgetRow(flights))!!["amount"])

        f.rejects(categoryChanged) { restoreCategory(deletion) }
        f.assertStillDeleted(flights, trips)
    }

    @Test
    fun anOlderDeleteFromAnotherDeviceThatMovedMoneyIntoTheCategoryRefusesUndo() {
        val f = editsFixture()
        val (flights, trips, deletion) = f.deleteIntoTrips()
        val other = f.id("categories", "Dining")
        val at = f.justBefore(deletion, f.budgetRow(flights))

        f.arriveLate(
            deletion,
            CrdtMessage(at, f.edits.budgetTable(), f.budgetRow(flights), "amount", CrdtValue.of(1_000L)),
            CrdtMessage(at.copy(node = "fffffffffffffffe"), "category_mapping", other, "transferId", CrdtValue.of(flights)),
            CrdtMessage(at.copy(node = "fffffffffffffffd"), "categories", other, "tombstone", CrdtValue.of(1L)),
        )

        f.rejects(categoryChanged) { restoreCategory(deletion) }
        f.assertStillDeleted(flights, trips)
    }

    @Test
    fun anOlderWriteToTheDestinationThatArrivesAfterTheDeleteRefusesUndo() {
        val f = editsFixture()
        val (flights, trips, deletion) = f.deleteIntoTrips()
        val at = f.justBefore(deletion, f.budgetRow(trips))

        f.arriveLate(deletion, CrdtMessage(at, f.edits.budgetTable(), f.budgetRow(trips), "amount", CrdtValue.of(10_500L)))

        f.rejects(categoryChanged) { restoreCategory(deletion) }
        f.assertStillDeleted(flights, trips)
    }

    @Test
    fun aLateWriteThatEmptiesTheCategoryCanNotPassForNothingHavingBeenMoved() {
        val f = editsFixture()
        val group = f.spendingGroup()
        val flights = f.edits.createCategory(group, "Flights")
        val trips = f.edits.createCategory(group, "Trips")
        f.edits.setBudgetAmount(trips, month, 10_500)
        f.edits.setBudgetAmount(flights, month, 700)
        f.forgetAmountWrites(f.budgetRow(trips))
        f.edits.writer.update("notes", flights, mapOf("note" to "Booked"))
        val deletion = checkNotNull(f.edits.deleteCategory(flights, trips))
        val at = f.justBefore(deletion, f.budgetRow(flights))

        f.arriveLate(deletion, CrdtMessage(at, f.edits.budgetTable(), f.budgetRow(flights), "amount", CrdtValue.of(0L)))
        assertEquals(0L, f.one("SELECT amount FROM ${f.edits.budgetTable()} WHERE id = ?", f.budgetRow(flights))!!["amount"])

        f.rejects(categoryChanged) { restoreCategory(deletion) }
        f.assertStillDeleted(flights, trips)
    }

    @Test
    fun aDestinationAmountMissingFromTheLogIsOnlyLeftAloneWhenNothingWasAddedToIt() {
        val f = editsFixture()
        val group = f.spendingGroup()
        val flights = f.edits.createCategory(group, "Flights")
        val trips = f.edits.createCategory(group, "Trips")
        f.edits.setBudgetAmount(trips, month, 10_500)
        val before = f.state(flights, trips)
        f.forgetAmountWrites(f.budgetRow(trips))
        f.edits.restoreCategory(checkNotNull(f.edits.deleteCategory(flights, trips)))
        assertEquals(before, f.state(flights, trips))

        f.edits.setBudgetAmount(flights, month, 700)
        val moved = checkNotNull(f.edits.deleteCategory(flights, trips))
        f.forgetAmountWrites(f.budgetRow(trips), before = moved.after)
        f.rejects(categoryChanged) { restoreCategory(moved) }

        f.db.execute(
            "INSERT INTO messages_crdt (id, timestamp, dataset, row, column, value) VALUES (-1, ?, ?, ?, 'amount', 'S:x')",
            checkNotNull(ActualTimestamp.parse(moved.after)).copy(node = "0000000000000000").toString(),
            f.edits.budgetTable(),
            f.budgetRow(trips),
        )
        f.rejects(categoryChanged) { restoreCategory(moved) }
    }

    @Test
    fun undoOnlyTakesBackWhatTheDeleteWrote() {
        val f = editsFixture()
        val group = f.spendingGroup()
        val trips = f.edits.createCategory(group, "Trips")
        val start = "${f.edits.writer.clock.clock.timestamp}"
        f.edits.writer.update("notes", trips, mapOf("note" to "Booked"))
        val deletion = checkNotNull(f.edits.deleteCategory(trips, null))

        f.rejects(categoryChanged) { restoreCategory(deletion.copy(after = start)) }
        f.edits.restoreCategory(deletion)
        assertEquals(0L, f.one("SELECT tombstone FROM categories WHERE id = ?", trips)!!["tombstone"])
    }

    @Test
    fun aMappingThatPointedElsewhereGoesBackWhereTheLogSaysOrUndoIsRefused() {
        val f = editsFixture()
        val group = f.spendingGroup()
        val dining = f.id("categories", "Dining")
        val rent = f.id("categories", "Rent")
        val odd = f.edits.createCategory(group, "Odd")
        f.edits.writer.update("category_mapping", odd, mapOf("transferId" to rent))
        val logged = checkNotNull(f.edits.deleteCategory(odd, dining))
        assertEquals(dining, f.mapping(odd))
        f.edits.restoreCategory(logged)
        assertEquals(rent, f.mapping(odd))

        val power = f.id("categories", "Electricity")
        f.db.execute("UPDATE category_mapping SET transferId = ? WHERE id = ?", rent, power)
        f.db.execute("DELETE FROM messages_crdt WHERE dataset = 'category_mapping' AND row = ?", power)
        val unlogged = checkNotNull(f.edits.deleteCategory(power, dining))
        f.rejects(categoryChanged) { restoreCategory(unlogged) }
    }

    @Test
    fun undoingAScheduleDeleteBringsBackTheScheduleAndItsRule() {
        val f = editsFixture()
        val schedules = f.edits.schedules
        val id = f.one("SELECT id FROM schedules WHERE tombstone = 0 AND completed = 0")!!["id"] as String
        schedules.rename(id, "Undo test rent")
        val ruleId = f.one("SELECT rule FROM schedules WHERE id = ?", id)!!["rule"] as String
        val before = f.scheduleRows(id, ruleId)
        assertEquals(SCHEDULE_RESTORE_CHANGED, assertFailsWith<ActualEditException> { schedules.restore(id) }.code)
        f.rejects("Schedule does not exist in this budget") { schedules.restore("missing") }

        schedules.delete(id)
        schedules.restore(id)
        assertEquals(before, f.scheduleRows(id, ruleId))

        schedules.delete(id)
        schedules.create(
            "other",
            buildJsonObject {
                put("name", "Undo test rent")
                put("accountId", f.id("accounts", "Savings"))
                put("amountOp", "is")
                put("amountMinor", -100)
                put("date", "2026-11-21")
            },
        )
        val taken = assertFailsWith<ActualEditException> { schedules.restore(id) }
        assertEquals("A schedule with this name already exists" to SCHEDULE_RESTORE_NAME_TAKEN, taken.message to taken.code)
    }

    @Test
    fun aScheduleWhoseRuleWasNotDeletedWithItIsNotBroughtBack() {
        val f = editsFixture()
        val id = f.one("SELECT id FROM schedules WHERE tombstone = 0")!!["id"] as String
        f.edits.writer.delete("schedules", id)
        f.rejects(scheduleChanged) { schedules.restore(id) }
    }

    private fun BudgetEditsFixture.budgetRow(category: String) =
        one("SELECT id FROM ${edits.budgetTable()} WHERE category = ? AND month = ?", category, 202611L)!!["id"] as String

    /** Deletes Flights, budgeted 700, into Trips, budgeted 10,500, with a later write in between so others can slot in. */
    private fun BudgetEditsFixture.deleteIntoTrips(): Triple<String, String, CategoryDeletion> {
        val group = spendingGroup()
        val flights = edits.createCategory(group, "Flights")
        val trips = edits.createCategory(group, "Trips")
        edits.setBudgetAmount(trips, month, 10_500)
        edits.setBudgetAmount(flights, month, 700)
        edits.writer.update("notes", flights, mapOf("note" to "Booked"))
        return Triple(flights, trips, checkNotNull(edits.deleteCategory(flights, trips)))
    }

    /** A time another device could have stamped: after [row]'s last amount write, before the delete started. */
    private fun BudgetEditsFixture.justBefore(
        deletion: CategoryDeletion,
        row: String,
    ): ActualTimestamp {
        val last =
            one(
                "SELECT timestamp FROM messages_crdt WHERE dataset = ? AND row = ? AND column = 'amount' AND timestamp <= ? ORDER BY timestamp DESC LIMIT 1",
                edits.budgetTable(),
                row,
                deletion.after,
            )!!["timestamp"] as String
        val previous = checkNotNull(ActualTimestamp.parse(last))
        val stamped = previous.copy(node = "ffffffffffffffff")
        check(stamped.toString() < deletion.after)
        return stamped
    }

    private fun BudgetEditsFixture.arriveLate(
        deletion: CategoryDeletion,
        vararg messages: CrdtMessage,
    ) {
        check(messages.all { it.timestamp.toString() < deletion.after })
        edits.writer.store.apply(messages.toList(), edits.writer.clock, deferUnknownSchema = false)
    }

    private fun BudgetEditsFixture.forgetAmountWrites(
        row: String,
        before: String = "9",
    ) = db.execute("DELETE FROM messages_crdt WHERE row = ? AND column = 'amount' AND timestamp <= ?", row, before)

    private fun BudgetEditsFixture.assertStillDeleted(
        category: String,
        destination: String,
    ) {
        assertEquals(1L, one("SELECT tombstone FROM categories WHERE id = ?", category)!!["tombstone"])
        assertEquals(destination, mapping(category))
        assertEquals(11_200L, one("SELECT amount FROM ${edits.budgetTable()} WHERE id = ?", budgetRow(destination))!!["amount"])
    }

    private fun BudgetEditsFixture.spendingGroup() =
        one("SELECT id FROM category_groups WHERE is_income = 0 AND hidden = 0 AND tombstone = 0 ORDER BY sort_order, id")!!["id"] as String

    private fun BudgetEditsFixture.mapping(id: String) = one("SELECT transferId FROM category_mapping WHERE id = ?", id)!!["transferId"]

    private fun BudgetEditsFixture.state(vararg ids: String) =
        ids.associateWith { id ->
            listOf(
                listOfNotNull(one("SELECT tombstone, cat_group, name, sort_order, hidden, is_income FROM categories WHERE id = ?", id)),
                db.query("SELECT id, transferId FROM category_mapping WHERE transferId = ? OR id = ? ORDER BY id", id, id),
                db.query("SELECT month, amount FROM ${edits.budgetTable()} WHERE category = ? AND amount != 0 ORDER BY month", id),
            )
        }

    private fun BudgetEditsFixture.scheduleRows(
        id: String,
        ruleId: String,
    ) = listOf(one("SELECT * FROM schedules WHERE id = ?", id), one("SELECT * FROM rules WHERE id = ?", ruleId))
}
