package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.planning.UndoneChange
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Undoing from the log's own earlier values once the entry, or what it named, has changed shape since. */
class UndoHarmTest {
    private var now = 1_800_000_000_000L

    private inner class Budget(
        val writer: ActualWriter,
    ) {
        val db = writer.db
        val history = ActualChangeHistory(writer)
        val checking = idOf("SELECT id FROM accounts WHERE name = 'Checking'")
        val savings = idOf("SELECT id FROM accounts WHERE name = 'Savings'")
        val groceries = idOf("SELECT id FROM categories WHERE name = 'Groceries'")
        val dining = category("Dining out")
        val market = payee("Corner Market")
        val bakery = payee("Hillside Bakery")

        fun idOf(
            sql: String,
            vararg args: Any?,
        ) = db.first(sql, *args)!!["id"] as String

        private fun category(name: String): String {
            val group = idOf("SELECT id FROM category_groups WHERE is_income = 0 AND tombstone = 0")
            val id = writer.insert("categories", mapOf("name" to name, "cat_group" to group))
            writer.insert("category_mapping", mapOf("id" to id, "transferId" to id))
            return id
        }

        private fun payee(name: String): String {
            val id = writer.insert("payees", mapOf("name" to name))
            writer.insert("payee_mapping", mapOf("id" to id, "targetId" to id))
            return id
        }

        fun entry(
            account: String = checking,
            amount: Long = -6_348,
            vararg more: Pair<String, Any?>,
        ): String {
            now += 1_000
            val row =
                mapOf(
                    "acct" to account,
                    "amount" to amount,
                    "date" to 20_261_101L,
                    "category" to groceries,
                    "description" to market,
                    "cleared" to 0L,
                    "reconciled" to 0L,
                    "sort_order" to 1L,
                ) + more
            return writer.batch { writer.insert("transactions", row) }
        }

        /** One change, as the history lists it. */
        fun change(block: ActualWriter.() -> Unit): ChangeSet {
            now += 1_000
            writer.batch { writer.block() }
            return history.recent().first()
        }

        fun edit(
            id: String,
            vararg fields: Pair<String, Any?>,
        ) = change { update("transactions", id, fields.toMap()) }

        fun split(id: String): Pair<ChangeSet, List<String>> {
            val half = (value(id, "amount") as Number).toLong() / 2
            val account = value(id, "acct") as String
            val lines = mutableListOf<String>()
            val set =
                change {
                    update("transactions", id, mapOf("isParent" to 1L, "category" to null))
                    repeat(2) {
                        val line =
                            mapOf(
                                "acct" to account,
                                "amount" to half,
                                "date" to (value(id, "date") as Number).toLong(),
                                "category" to groceries,
                                "cleared" to 0L,
                                "reconciled" to 0L,
                                "sort_order" to -it.toLong(),
                                "isChild" to 1L,
                                "parent_id" to id,
                            )
                        lines += insert("transactions", line)
                    }
                }
            return set to lines
        }

        fun line(
            parent: String,
            amount: Long,
            reconciled: Long,
        ) = mapOf(
            "acct" to value(parent, "acct"),
            "amount" to amount,
            "date" to (value(parent, "date") as Number).toLong(),
            "category" to groceries,
            "cleared" to reconciled,
            "reconciled" to reconciled,
            "sort_order" to -9L,
            "isChild" to 1L,
            "parent_id" to parent,
        )

        fun reconciledFlag(id: String) = (value(id, "reconciled") as Number).toLong()

        fun otherSide(id: String) = value(id, "transferred_id") as String?

        fun liveLines(parent: String) =
            db.query("SELECT id FROM transactions WHERE parent_id = ? AND tombstone = 0", parent).map { it["id"] as String }

        /** Gives [id] its other side in Savings, within the change [writer] is making. */
        fun link(
            writer: ActualWriter,
            id: String,
        ): String {
            val row =
                mapOf(
                    "acct" to savings,
                    "amount" to -amount(id),
                    "date" to (value(id, "date") as Number).toLong(),
                    "description" to transferPayee(checking),
                    "cleared" to 0L,
                    "reconciled" to 0L,
                    "sort_order" to 1L,
                    "transferred_id" to id,
                )
            val other = writer.insert("transactions", row)
            writer.update("transactions", id, mapOf("transferred_id" to other, "description" to transferPayee(savings), "category" to null))
            return other
        }

        fun assertBalanced(
            parent: String,
            case: String,
        ) {
            val lines = liveLines(parent)
            assertEquals(amount(parent), lines.sumOf { amount(it) }, case)
            (lines + parent).forEach { id ->
                val other = otherSide(id) ?: return@forEach
                assertEquals(0L, (value(other, "tombstone") as Number?)?.toLong() ?: 0L, case)
                assertEquals(id, otherSide(other), case)
                assertEquals(-amount(id), amount(other), case)
            }
        }

        private fun transferPayee(account: String) = idOf("SELECT id FROM payees WHERE transfer_acct = ?", account)

        /** Makes [id] a transfer to Savings, as Actual does when its payee becomes that account. */
        fun transfer(id: String): Pair<ChangeSet, String> {
            var other = ""
            val set = change { other = link(this, id) }
            return set to other
        }

        fun undo(set: ChangeSet = history.recent().first()): UndoResult {
            now += 1_000
            return history.undo(set)
        }

        fun value(
            id: String,
            column: String,
        ) = db.first("SELECT $column FROM transactions WHERE id = ?", id)?.get(column)

        fun amount(id: String) = (value(id, "amount") as Number).toLong()
    }

    private fun withBudget(block: Budget.() -> Unit) {
        val resource = checkNotNull(javaClass.getResource("/actual/parity-envelope/budget.zip")).readBytes()
        val file = File.createTempFile("undo-harm", ".sqlite").apply { writeBytes(ZipArchive.read(resource).getValue("db.sqlite")) }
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
    fun anAmountIsKeptOnceTheEntryWasSplit() =
        withBudget {
            val id = entry()
            val set = edit(id, "amount" to -7_598L, "notes" to "Birthday cake")
            val (_, lines) = split(id)

            assertEquals(UndoResult(1, 0, 0, kept = 1), undo(set))
            assertEquals(-7_598L, amount(id))
            assertEquals(-7_598L, lines.sumOf { amount(it) })
            assertNull(value(id, "notes"))
        }

    @Test
    fun anAmountIsKeptOnBothSidesOnceTheEntryWasMadeATransfer() =
        withBudget {
            val id = entry()
            val set = edit(id, "amount" to -7_598L, "date" to 20_261_105L)
            val (_, other) = transfer(id)

            assertEquals(UndoResult(0, 0, 0, kept = 2), undo(set))
            assertEquals(-7_598L, amount(id))
            assertEquals(7_598L, amount(other))
            assertEquals(20_261_105L, (value(id, "date") as Number).toLong())
        }

    @Test
    fun aLaterTransferKeepsItsPayeeAndNoCategoryButGivesBackNotes() =
        withBudget {
            val id = entry()
            val set = edit(id, "description" to bakery, "category" to dining, "notes" to "Gift")
            val (_, other) = transfer(id)

            val undone = undo(set)

            assertEquals(1, undone.reverted)
            assertNull(value(id, "notes"))
            assertNull(value(id, "category"))
            assertEquals(other, value(id, "transferred_id"))
        }

    @Test
    fun aLaterReconciledEntryKeepsItsFiguresButGivesBackNotesAndCategory() =
        withBudget {
            val id = entry()
            val set =
                edit(id, "amount" to -7_598L, "date" to 20_261_105L, "cleared" to 1L, "category" to dining, "notes" to "Gift")
            edit(id, "reconciled" to 1L)

            assertEquals(UndoResult(2, 0, 0, kept = 3), undo(set))
            assertEquals(-7_598L, amount(id))
            assertEquals(1L, (value(id, "cleared") as Number).toLong())
            assertEquals(groceries, value(id, "category"))
            assertNull(value(id, "notes"))
        }

    @Test
    fun aMoveIsKeptOnceTheEntryWasReconciled() =
        withBudget {
            val id = entry()
            val set = edit(id, "acct" to savings)
            edit(id, "reconciled" to 1L)

            assertEquals(UndoResult(0, 0, 0, kept = 1), undo(set))
            assertEquals(savings, value(id, "acct"))
        }

    @Test
    fun undoingTheChangeThatSplitTransferredOrReconciledStillWorks() =
        withBudget {
            val splitId = entry()
            val (splitting, lines) = split(splitId)
            undo(splitting)
            assertEquals(0L, (value(splitId, "isParent") as Number).toLong())
            assertEquals(groceries, value(splitId, "category"))
            lines.forEach { assertEquals(1L, (value(it, "tombstone") as Number).toLong()) }

            val transferId = entry()
            val (transferring, other) = transfer(transferId)
            undo(transferring)
            assertNull(value(transferId, "transferred_id"))
            assertEquals(market, value(transferId, "description"))
            assertEquals(groceries, value(transferId, "category"))
            assertEquals(1L, (value(other, "tombstone") as Number).toLong())

            val id = entry()
            assertEquals(UndoResult(2, 0), undo(edit(id, "cleared" to 1L, "reconciled" to 1L)))
            assertEquals(0L, (value(id, "cleared") as Number).toLong())
        }

    @Test
    fun undoingAnUnlockReconcilesTheEntryAgain() =
        withBudget {
            val id = entry(more = arrayOf("cleared" to 1L, "reconciled" to 1L))

            assertEquals(UndoResult(2, 0), undo(edit(id, "cleared" to 0L, "reconciled" to 0L)))
            assertEquals(1L, (value(id, "reconciled") as Number).toLong())
        }

    @Test
    fun anEditOfAWholeSplitIsStillUndone() =
        withBudget {
            val id = entry()
            val (_, lines) = split(id)
            val set =
                change {
                    update("transactions", id, mapOf("amount" to -8_000L, "date" to 20_261_105L))
                    update("transactions", lines[0], mapOf("amount" to -4_826L, "date" to 20_261_105L))
                    update("transactions", lines[1], mapOf("date" to 20_261_105L))
                }

            assertEquals(UndoResult(5, 0), undo(set))
            assertEquals(-6_348L, amount(id))
            assertEquals(-6_348L, lines.sumOf { amount(it) })
        }

    @Test
    fun anEditOfOneSplitLineAndItsTotalIsKeptOnceAnotherLineChanged() =
        withBudget {
            val id = entry()
            val (_, lines) = split(id)
            val set =
                change {
                    update("transactions", id, mapOf("amount" to -7_000L))
                    update("transactions", lines[0], mapOf("amount" to -3_826L))
                }
            change {
                update("transactions", id, mapOf("amount" to -7_500L))
                update("transactions", lines[1], mapOf("amount" to -3_674L))
            }

            assertEquals(UndoResult(0, 1, 0, kept = 1), undo(set))
            assertEquals(-7_500L, amount(id))
            assertEquals(-7_500L, lines.sumOf { amount(it) })
        }

    @Test
    fun anEditOfBothTransferSidesIsUndoneUnlessOneWasReconciledSince() =
        withBudget {
            val id = entry()
            val (_, other) = transfer(id)

            fun raise() =
                change {
                    update("transactions", id, mapOf("amount" to -9_000L))
                    update("transactions", other, mapOf("amount" to 9_000L))
                }
            assertEquals(UndoResult(2, 0), undo(raise()))
            assertEquals(6_348L, amount(other))

            val set = raise()
            edit(other, "reconciled" to 1L)

            assertEquals(UndoResult(0, 0, 0, kept = 2), undo(set))
            assertEquals(-9_000L, amount(id))
            assertEquals(9_000L, amount(other))
        }

    @Test
    fun aDeletedCategoryOrPayeeIsNotPutBack() =
        withBudget {
            val id = entry()
            val set = edit(id, "category" to dining, "description" to bakery)
            change {
                update("categories", groceries, mapOf("tombstone" to 1L))
                update("payees", market, mapOf("tombstone" to 1L))
            }

            assertEquals(UndoResult(0, 0, 0, kept = 2), undo(set))
            assertEquals(dining, value(id, "category"))
            assertEquals(bakery, value(id, "description"))
        }

    @Test
    fun aMergedCategoryOrPayeeIsStillPutBack() =
        withBudget {
            val id = entry()
            val set = edit(id, "category" to dining, "description" to bakery)
            val household = dining
            change {
                update("categories", groceries, mapOf("tombstone" to 1L))
                update("category_mapping", groceries, mapOf("transferId" to household))
                update("payees", market, mapOf("tombstone" to 1L))
                update("payee_mapping", market, mapOf("targetId" to bakery))
            }

            assertEquals(UndoResult(2, 0), undo(set))
            assertEquals(groceries, value(id, "category"))
            assertEquals(market, value(id, "description"))
        }

    @Test
    fun undoingTheDeleteThatClearedAPayeeBringsBothBack() =
        withBudget {
            val id = entry()
            val set =
                change {
                    update("payees", market, mapOf("tombstone" to 1L))
                    update("transactions", id, mapOf("description" to null))
                }

            assertEquals(UndoResult(2, 0), undo(set))
            assertEquals(market, value(id, "description"))
        }

    @Test
    fun undoingTheSplitOfADownloadedEntryCountsNothingBelowZero() =
        withBudget {
            val id = entry()
            db.execute("DELETE FROM messages_crdt WHERE row = ?", id)
            val (splitting, _) = split(id)

            assertEquals(UndoResult(3, 0, 0, 1), undo(splitting))
            assertEquals(0L, (value(id, "isParent") as Number).toLong())
        }

    private enum class LineEdit { ADD, REMOVE, CHANGE }

    private enum class Reconciled { NEVER, BEFORE, AFTER }

    /** A split of -63.48 whose second line, or the added one, may be a transfer to Savings. */
    private inner class Split(
        val budget: Budget,
        val transfers: Boolean,
    ) {
        val parent = budget.entry()
        val lines: List<String>

        init {
            val made = budget.split(parent).second
            lines = made
            budget.change {
                update("transactions", made[0], mapOf("amount" to -4_000L))
                update("transactions", made[1], mapOf("amount" to -2_348L))
            }
        }

        fun edit(kind: LineEdit): ChangeSet {
            if (transfers && kind != LineEdit.ADD) budget.transfer(lines[1])
            return budget.change {
                when (kind) {
                    LineEdit.ADD -> {
                        update("transactions", lines[0], mapOf("amount" to -3_000L))
                        val added = insert("transactions", budget.line(parent, -1_000, budget.reconciledFlag(parent)))
                        if (transfers) budget.link(this, added)
                    }

                    LineEdit.REMOVE -> {
                        update("transactions", lines[0], mapOf("amount" to -6_348L))
                        delete("transactions", lines[1])
                        budget.otherSide(lines[1])?.let { delete("transactions", it) }
                    }

                    LineEdit.CHANGE -> {
                        update("transactions", lines[0], mapOf("amount" to -3_000L))
                        update("transactions", lines[1], mapOf("amount" to -3_348L))
                        budget.otherSide(lines[1])?.let { update("transactions", it, mapOf("amount" to 3_348L)) }
                    }
                }
            }
        }

        fun reconcile() {
            val rows = budget.liveLines(parent) + parent
            budget.change { rows.forEach { update("transactions", it, mapOf("cleared" to 1L, "reconciled" to 1L)) } }
        }

        fun amounts() = budget.liveLines(parent).map { budget.amount(it) }.sorted()
    }

    @Test
    fun everyUndoOfAChangedSplitLeavesLinesAddingUpAndTransferSidesMatching() {
        LineEdit.entries.forEach { kind ->
            listOf(false, true).forEach { transfers ->
                Reconciled.entries.forEach { reconciled ->
                    withBudget {
                        val case = "$kind, transfer $transfers, reconciled $reconciled"
                        val split = Split(this, transfers)
                        if (reconciled == Reconciled.BEFORE) split.reconcile()
                        val before = split.amounts()
                        val set = split.edit(kind)
                        val after = split.amounts()
                        if (reconciled == Reconciled.AFTER) split.reconcile()

                        undo(set)

                        assertBalanced(split.parent, case)
                        assertEquals(if (reconciled == Reconciled.AFTER) after else before, split.amounts(), case)
                    }
                }
            }
        }
    }

    @Test
    fun anAmountDateOrAccountChangedOnAnAlreadyReconciledEntryIsPutBack() =
        withBudget {
            val id = entry(more = arrayOf("cleared" to 1L, "reconciled" to 1L))
            val set = edit(id, "amount" to -7_598L, "date" to 20_261_105L, "acct" to savings)

            assertEquals(UndoResult(3, 0), undo(set))
            assertEquals(-6_348L, amount(id))
            assertEquals(checking, value(id, "acct"))
        }

    @Test
    fun anEntryLaterSplitTransferredOrReconciledIsNotDeletedByUndoingItsCreation() =
        withBudget {
            fun created(): Pair<ChangeSet, String> {
                val id = entry()
                return history.recent().first() to id
            }

            val (splitSet, splitId) = created()
            split(splitId)
            val (transferSet, transferId) = created()
            val (_, other) = transfer(transferId)
            val (reconciledSet, reconciledId) = created()
            edit(reconciledId, "reconciled" to 1L)

            listOf(splitSet to splitId, transferSet to transferId, reconciledSet to reconciledId).forEach { (set, id) ->
                assertEquals(1, undo(set).kept)
                assertEquals(0L, (value(id, "tombstone") as Number?)?.toLong() ?: 0L)
            }
            assertEquals(transferId, value(other, "transferred_id"))
        }

    @Test
    fun undoingTheCreationOfAnUntouchedSplitOrTransferStillDeletesIt() =
        withBudget {
            val id = entry()
            val set = history.recent().first()

            assertEquals(UndoResult(1, 0), undo(set))
            assertEquals(1L, (value(id, "tombstone") as Number).toLong())
        }

    @Test
    fun aRemovedSplitIsNotBroughtBackOnceTheTotalWasEdited() =
        withBudget {
            val id = entry()
            val (_, lines) = split(id)
            val removal =
                change {
                    update("transactions", id, mapOf("isParent" to 0L, "category" to dining))
                    lines.forEach { delete("transactions", it) }
                }
            edit(id, "amount" to -7_000L)

            val undone = undo(removal)

            assertEquals(0, undone.reverted)
            assertEquals(0L, (value(id, "isParent") as Number).toLong())
            assertEquals(dining, value(id, "category"))
            lines.forEach { assertEquals(1L, (value(it, "tombstone") as Number).toLong()) }
        }

    @Test
    fun aRemovedTransferIsNotHalfRestoredOnceItsAccountIsDeleted() =
        withBudget {
            val id = entry()
            val (_, other) = transfer(id)
            val payee = value(id, "description") as String
            val removal =
                change {
                    update("transactions", id, mapOf("transferred_id" to null, "description" to market, "category" to groceries))
                    delete("transactions", other)
                }
            change {
                delete("accounts", savings)
                delete("payees", payee)
            }

            val undone = undo(removal)

            assertEquals(0, undone.reverted)
            assertNull(value(id, "transferred_id"))
            assertEquals(groceries, value(id, "category"))
            assertEquals(1L, (value(other, "tombstone") as Number).toLong())
        }

    @Test
    fun transferSidesWithTheirOwnDatesStillGetADateBack() =
        withBudget {
            val id = entry()
            val (_, other) = transfer(id)
            edit(other, "date" to 20_261_103L)
            val set = edit(id, "date" to 20_261_103L)

            assertEquals(UndoResult(1, 0), undo(set))
            assertEquals(20_261_101L, (value(id, "date") as Number).toLong())
        }

    @Test
    fun removingASplitOrATransferIsStillUndone() =
        withBudget {
            val splitId = entry()
            val (_, lines) = split(splitId)
            val transferId = entry()
            val (_, other) = transfer(transferId)

            listOf(lines + splitId, listOf(transferId, other)).forEach { rows ->
                val removal = change { rows.forEach { delete("transactions", it) } }

                assertEquals(UndoResult(rows.size, 0), undo(removal))
                rows.forEach { assertEquals(0L, (value(it, "tombstone") as Number).toLong()) }
            }
            assertBalanced(splitId, "split")
            assertEquals(other, value(transferId, "transferred_id"))
        }

    @Test
    fun aSplitAndATransferMadeByOneChangeAreStillDeletedByUndoingIt() =
        withBudget {
            val model = entry()
            var parent = ""
            val splitting =
                change {
                    parent = insert("transactions", line(model, -6_348, 0) - "isChild" - "parent_id" + ("isParent" to 1L))
                    insert("transactions", line(parent, -6_348, 0))
                }
            var side = ""
            var other = ""
            val transferring =
                change {
                    side = insert("transactions", line(model, -6_348, 0) - "isChild" - "parent_id")
                    other = link(this, side)
                }

            assertEquals(UndoResult(2, 0), undo(splitting))
            assertEquals(UndoResult(2, 0), undo(transferring))
            listOf(parent, side, other).forEach { assertEquals(1L, (value(it, "tombstone") as Number).toLong()) }
        }

    @Test
    fun bothSidesOfATransferAndOtherFieldsOfAReconciledEntryAreStillUndone() =
        withBudget {
            val id = entry()
            val (_, other) = transfer(id)
            val amounts =
                change {
                    update("transactions", id, mapOf("amount" to -7_000L))
                    update("transactions", other, mapOf("amount" to 7_000L))
                }
            val labels = edit(id, "notes" to "Weekly shop")
            change { listOf(id, other).forEach { update("transactions", it, mapOf("cleared" to 1L)) } }

            assertEquals(UndoResult(2, 0), undo(amounts))
            edit(id, "reconciled" to 1L)
            assertEquals(UndoResult(1, 0), undo(labels))
            assertEquals(6_348L, amount(other))
            assertNull(value(id, "notes"))
        }

    private fun Budget.live(
        table: String,
        id: String,
    ) = assertEquals(0L, (db.first("SELECT tombstone FROM $table WHERE id = ?", id)!!["tombstone"] as Number?)?.toLong() ?: 0L, table)

    private fun Budget.toBudget() =
        ActualBudgetReader(db)
            .read("2026-11-21")
            .records
            .first { it.type == "budget-month" && it.id == "2026-11" }
            .body["toBudget"]

    @Test
    fun anAddedAccountStaysWithItsReconciledStartingBalance() =
        withBudget {
            now += 1_000
            val account = ActualBudgetEdits(writer, { "2026-11-21" }).createAccount("Holiday fund", false, null, 500_000)
            val addition = history.recent().first()
            edit(idOf("SELECT id FROM transactions WHERE acct = ?", account), "reconciled" to 1L)
            val available = toBudget()

            val undone = undo(addition)

            assertTrue(undone.kept > 0)
            assertEquals(0, undone.unknown)
            live("accounts", account)
            live("payees", idOf("SELECT id FROM payees WHERE transfer_acct = ?", account))
            val balance = db.first("SELECT SUM(amount) AS total FROM transactions WHERE acct = ? AND tombstone = 0", account)
            assertEquals(500_000L, (balance!!["total"] as Number).toLong())
            assertEquals(available, toBudget())
        }

    @Test
    fun aKeptEntryKeepsWhatTheSameChangeAddedForIt() =
        withBudget {
            val added = mutableMapOf<String, String>()
            var id = ""
            val addition =
                change {
                    val group = insert("category_groups", mapOf("name" to "Celebrations", "is_income" to 0L))
                    val category = insert("categories", mapOf("name" to "Gifts", "cat_group" to group))
                    val payee = insert("payees", mapOf("name" to "Paper Lantern"))
                    val rule = insert("rules", mapOf("conditions" to "[]", "actions" to "[]", "tombstone" to 0L))
                    val schedule = insert("schedules", mapOf("rule" to rule))
                    val row = line(entry(), -6_348, 0) - "isChild" - "parent_id"
                    id = insert("transactions", row + mapOf("category" to category, "description" to payee, "schedule" to schedule))
                    added += mapOf("category_groups" to group, "categories" to category, "payees" to payee)
                    added += mapOf("rules" to rule, "schedules" to schedule)
                }
            edit(id, "reconciled" to 1L)

            undo(addition)

            added.forEach { (table, row) -> live(table, row) }
            live("transactions", id)
        }

    @Test
    fun anAddedPayeeStaysWhileTheEntryStillUsesIt() =
        withBudget {
            val id = entry()
            var added = ""
            val renaming =
                change {
                    added = insert("payees", mapOf("name" to "Riverside Grocer"))
                    insert("payee_mapping", mapOf("id" to added, "targetId" to added))
                    update("transactions", id, mapOf("description" to added))
                }
            change { delete("payees", market) }

            undo(renaming)

            assertEquals(added, value(id, "description"))
            live("payees", added)
        }

    @Test
    fun aDeletedEntryIsNotRestoredIntoADeletedAccount() =
        withBudget {
            val id = entry(account = savings)
            val removal = change { delete("transactions", id) }
            change { delete("accounts", savings) }

            assertEquals(UndoResult(0, 0, kept = 1), undo(removal))
            assertEquals(1L, (value(id, "tombstone") as Number).toLong())
        }

    @Test
    fun aTransferLinkIsNotRestoredOntoASideThatPointsElsewhere() =
        withBudget {
            val id = entry()
            val (_, other) = transfer(id)
            val unlinking =
                change { update("transactions", id, mapOf("transferred_id" to null, "description" to market, "category" to groceries)) }
            val elsewhere = entry(account = savings)
            edit(other, "transferred_id" to elsewhere)

            undo(unlinking)

            assertNull(value(id, "transferred_id"))
        }

    @Test
    fun anUndoSaysWhatItWroteAndWhatItTookBack() =
        withBudget {
            val set = edit(entry(), "notes" to "Birthday cake")

            val (after, upTo) = undo(set).wrote!!

            val mark = UndoneChange(set.id, after, upTo, partly = false, extension = false)
            assertTrue(mark.took(set))
            assertTrue(mark.wrote(history.recent().first()))
            assertTrue(!mark.wrote(set))
        }
}
