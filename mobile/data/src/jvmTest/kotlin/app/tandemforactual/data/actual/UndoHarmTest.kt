package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Undoing from the log's own earlier values once the entry, or what it named, has changed shape since. */
class UndoHarmTest : UndoHarmFixtures() {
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

            assertEquals(UndoResult(0, 0, 0, kept = 2, gone = 2), undo(set))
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
}
