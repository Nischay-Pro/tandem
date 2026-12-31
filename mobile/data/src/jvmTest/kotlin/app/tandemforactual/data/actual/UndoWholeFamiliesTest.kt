package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals

private typealias Step = ActualWriter.() -> Unit

/**
 * Actual's web app and API write a transfer or a split in several steps, so Change history lists each as its own entry.
 * Undoing any one of them must leave every transfer and split whole.
 */
class UndoWholeFamiliesTest : UndoHarmFixtures() {
    private fun Budget.payeeOf(account: String) = idOf("SELECT id FROM payees WHERE transfer_acct = ?", account)

    private fun Budget.row(
        account: String,
        amount: Long,
        vararg more: Pair<String, Any?>,
    ) = mapOf(
        "acct" to account,
        "amount" to amount,
        "date" to 20_261_228L,
        "cleared" to 0L,
        "reconciled" to 0L,
        "sort_order" to 1L,
    ) + more

    private fun Budget.fundAccount() = ActualBudgetEdits(writer, { "2026-12-28" }).createAccount("Holiday fund", false, null, 0)

    private fun Budget.rows() =
        db.query(
            "SELECT id, acct, amount, category, description, tombstone, isParent, isChild, parent_id, transferred_id " +
                "FROM transactions ORDER BY id",
        )

    private fun Budget.assertWhole(case: String) {
        val live = rows().filter { !truthy(it["tombstone"]) }
        val byId = live.associateBy { it["id"] as String }
        live.forEach { row ->
            val id = row["id"] as String
            val transferAccount = db.first("SELECT transfer_acct FROM payees WHERE id = ?", row["description"])?.get("transfer_acct")
            val partner = row["transferred_id"] as String?
            if (partner == null) {
                if (!truthy(row["isParent"])) assertEquals(null, transferAccount, "$case: transfer with one side")
            } else {
                val other = byId[partner]
                assertEquals(id, other?.get("transferred_id"), "$case: other side")
                assertEquals(-(row["amount"] as Long), other?.get("amount"), "$case: sides")
                assertEquals(transferAccount, other?.get("acct"), "$case: payee")
            }
            val lines = live.filter { it["parent_id"] == id && truthy(it["isChild"]) }
            if (truthy(row["isParent"])) {
                assertEquals(row["amount"], lines.sumOf { it["amount"] as Long }, "$case: total")
            }
            if (truthy(row["isChild"])) assertEquals(true, truthy(byId[row["parent_id"]]?.get("isParent")), "$case: orphan line")
        }
    }

    /** For each step: build the budget, apply them all, undo that one entry and check what is left. */
    private fun everyEntryLeavesFamiliesWhole(
        name: String,
        scenario: Budget.() -> List<Step>,
    ) {
        var index = 0
        var count = 1
        while (index < count) {
            withBudget {
                val steps = scenario()
                count = steps.size
                val entries = steps.map { step -> change(step) }
                assertWhole("$name before")
                val before = rows()

                val result = undo(entries[index])

                assertWhole("$name, undo of entry ${index + 1}")
                if (result.reverted == 0) assertEquals(before, rows(), "$name, entry ${index + 1} changed something")
            }
            index++
        }
    }

    /** Actual inserts the side you enter, then the other side and the links, then clears the category. */
    private fun Budget.addTransfer(
        first: String,
        second: String,
    ): List<Step> =
        listOf(
            {
                val entered = row(checking, -30_000, "description" to payeeOf(savings), "category" to groceries)
                insert("transactions", entered + ("id" to first))
            },
            {
                val other = row(savings, 30_000, "description" to payeeOf(checking), "transferred_id" to first)
                insert("transactions", other + ("id" to second))
                update("transactions", first, mapOf("transferred_id" to second))
            },
            {
                update("transactions", first, mapOf("category" to null))
                update("transactions", second, mapOf("category" to null))
            },
        )

    private fun Budget.existingTransfer(
        first: String,
        second: String,
    ) = addTransfer(first, second).forEach { step -> change(step) }

    @Test
    fun aTransferAddedInSteps() = everyEntryLeavesFamiliesWhole("added") { addTransfer("t-1", "t-2") }

    @Test
    fun aTransferWhoseAmountChanged() =
        everyEntryLeavesFamiliesWhole("amount") {
            existingTransfer("t-1", "t-2")
            listOf(
                { update("transactions", "t-1", mapOf("amount" to -45_000L)) },
                { update("transactions", "t-2", mapOf("amount" to 45_000L)) },
            )
        }

    @Test
    fun aTransferMovedToAnotherAccount() =
        everyEntryLeavesFamiliesWhole("account") {
            val fund = fundAccount()
            existingTransfer("t-1", "t-2")
            listOf(
                { update("transactions", "t-1", mapOf("description" to payeeOf(fund))) },
                { update("transactions", "t-2", mapOf("acct" to fund)) },
            )
        }

    @Test
    fun aTransferTurnedIntoAPurchase() =
        everyEntryLeavesFamiliesWhole("purchase") {
            existingTransfer("t-1", "t-2")
            listOf(
                { update("transactions", "t-1", mapOf("description" to market)) },
                {
                    delete("transactions", "t-2")
                    update("transactions", "t-1", mapOf("transferred_id" to null))
                },
            )
        }

    @Test
    fun aPurchaseTurnedIntoATransfer() =
        everyEntryLeavesFamiliesWhole("became transfer") {
            val purchase = entry()
            listOf(
                { update("transactions", purchase, mapOf("description" to payeeOf(savings))) },
                {
                    val other = row(savings, 6_348, "description" to payeeOf(checking), "transferred_id" to purchase)
                    insert("transactions", other + ("id" to "t-2"))
                    update("transactions", purchase, mapOf("transferred_id" to "t-2"))
                },
                { update("transactions", purchase, mapOf("category" to null)) },
            )
        }

    @Test
    fun aDeletedTransfer() =
        everyEntryLeavesFamiliesWhole("deleted") {
            existingTransfer("t-1", "t-2")
            listOf(
                { delete("transactions", "t-1") },
                {
                    delete("transactions", "t-2")
                    update("transactions", "t-1", mapOf("transferred_id" to null))
                },
            )
        }

    private fun Budget.line(
        id: String,
        amount: Long,
        parent: String = "p-1",
    ): Step =
        {
            val line = row(checking, amount, "category" to groceries, "isChild" to 1L, "parent_id" to parent)
            insert("transactions", line + ("id" to id))
        }

    private fun Budget.parent() = row(checking, -8_640, "description" to market, "isParent" to 1L) + ("id" to "p-1")

    @Test
    fun aSplitAddedInSteps() =
        everyEntryLeavesFamiliesWhole("split") {
            val first = line("l-1", -6_140)
            val second = line("l-2", -2_500)
            listOf(
                { insert("transactions", parent()) },
                {
                    first()
                    second()
                },
            )
        }

    @Test
    fun aPurchaseSplitLater() =
        everyEntryLeavesFamiliesWhole("split later") {
            val purchase = entry(amount = -8_640)
            listOf(
                { update("transactions", purchase, mapOf("isParent" to 1L, "category" to null)) },
                {
                    listOf("l-1" to -6_140L, "l-2" to -2_500L).forEach { (id, amount) ->
                        val line = row(checking, amount, "category" to groceries, "isChild" to 1L, "parent_id" to purchase)
                        insert("transactions", line + ("id" to id))
                    }
                },
            )
        }

    @Test
    fun aSplitWhoseAmountsChanged() =
        everyEntryLeavesFamiliesWhole("split amounts") {
            change { insert("transactions", parent()) }
            change(line("l-1", -6_140))
            change(line("l-2", -2_500))
            listOf(
                { update("transactions", "l-2", mapOf("amount" to -3_500L)) },
                { update("transactions", "p-1", mapOf("amount" to -9_640L)) },
            )
        }

    @Test
    fun aDeletedSplit() =
        everyEntryLeavesFamiliesWhole("split deleted") {
            change { insert("transactions", parent()) }
            change(line("l-1", -6_140))
            change(line("l-2", -2_500))
            listOf(
                { delete("transactions", "p-1") },
                {
                    delete("transactions", "l-1")
                    delete("transactions", "l-2")
                },
            )
        }

    /** Deletes [id] as Tandem does, then undoes that entry as Change history and the delete notice both do. */
    private fun Budget.deleteComesBack(
        id: String,
        case: String,
    ) {
        val before = rows()
        now += 1_000
        ActualTransactions(writer).batchUpdate(deleted = listOf(id))

        val result = undo()

        assertEquals(0, result.kept, case)
        assertEquals(before, rows(), case)
    }

    @Test
    fun aDeletedTransferThatNeverHadItsOtherSideComesBack() =
        withBudget {
            val imported = entry(more = arrayOf("description" to payeeOf(savings), "category" to null))

            deleteComesBack(imported, "one side")
        }

    @Test
    fun aDeletedSplitThatHadNoLinesComesBack() =
        withBudget {
            change { insert("transactions", parent()) }

            deleteComesBack("p-1", "no lines")
        }

    @Test
    fun aDeletedSplitWhoseLinesNeverAddedUpComesBack() =
        withBudget {
            change { insert("transactions", parent()) }
            change(line("l-1", -6_140))

            deleteComesBack("p-1", "total")
        }

    /** The API's other order: the link goes first, then each side in its own entry. */
    @Test
    fun aDeletedTransferUnlinkedFirst() =
        everyEntryLeavesFamiliesWhole("unlinked first") {
            existingTransfer("t-1", "t-2")
            listOf(
                {
                    delete("transactions", "t-2")
                    update("transactions", "t-1", mapOf("transferred_id" to null))
                },
                { delete("transactions", "t-1") },
            )
        }

    @Test
    fun aSideThatLostItsLinkLongAgoComesBack() =
        withBudget {
            existingTransfer("t-1", "t-2")
            change {
                delete("transactions", "t-2")
                update("transactions", "t-1", mapOf("transferred_id" to null))
            }
            now += 172_800_000

            deleteComesBack("t-1", "long ago")
        }

    @Test
    fun aSplitWhoseLinesWereJustDeletedStaysDeleted() =
        everyEntryLeavesFamiliesWhole("lines first") {
            change { insert("transactions", parent()) }
            change(line("l-1", -6_140))
            change(line("l-2", -2_500))
            listOf(
                {
                    delete("transactions", "l-1")
                    delete("transactions", "l-2")
                },
                { delete("transactions", "p-1") },
            )
        }

    @Test
    fun anAmountEditOfATransferIsUndoneWithNothingLeft() =
        withBudget {
            val transfer = mapOf("account" to checking, "amount" to -30_000L, "date" to "2026-12-28", "payee" to payeeOf(savings))
            now += 1_000
            val id = ActualTransactions(writer).batchUpdate(added = listOf(transfer)).first()
            val before = rows()
            now += 1_000
            ActualTransactions(writer).batchUpdate(updated = listOf(mapOf("id" to id, "amount" to -45_000L)))

            val result = undo()

            assertEquals(0, result.kept)
            assertEquals(before, rows())
        }

    /** Each account's balance and each split's total against its lines. */
    private fun Budget.figures() =
        db.query(
            "SELECT acct AS name, SUM(amount) AS total, 0 AS lines FROM transactions t WHERE tombstone = 0 AND isParent = 0 " +
                "AND (isChild = 0 OR parent_id IN (SELECT id FROM transactions WHERE tombstone = 0)) GROUP BY acct " +
                "UNION ALL SELECT p.id, p.amount, COALESCE(SUM(l.amount), 0) FROM transactions p " +
                "LEFT JOIN transactions l ON l.parent_id = p.id AND l.tombstone = 0 WHERE p.isParent = 1 AND p.tombstone = 0 " +
                "GROUP BY p.id ORDER BY 1",
        )

    private fun Budget.split(
        parent: String,
        vararg lines: Pair<String, Long>,
    ) {
        change { insert("transactions", row(checking, lines.sumOf { it.second }, "isParent" to 1L) + ("id" to parent)) }
        lines.forEach { (id, amount) -> change(line(id, amount, parent)) }
    }

    private fun Budget.standingSplit() = split("p-1", "l-1" to -6_140L, "l-2" to -2_500L)

    private fun amountOf(
        id: String,
        amount: Long,
    ): Step = { update("transactions", id, mapOf("amount" to amount)) }

    private fun removal(vararg ids: String): Step = { ids.forEach { delete("transactions", it) } }

    /** Undoing the deletion is refused, or leaves every balance and split total as it was before all the entries. */
    private fun Budget.undoTheDeletion(
        name: String,
        scenario: Budget.() -> List<Step>,
    ) {
        val steps = scenario()
        val original = figures()
        val deletion = steps.map { step -> change(step) }.single { set -> set.rows.any { it.deleted } }
        val before = rows()

        undo(deletion)

        if (rows() != before) assertEquals(original, figures(), name)
    }

    @Test
    fun aDeletionBesideOtherChangesNeverMovesAFigure() {
        val variants: Map<String, Budget.() -> List<Step>> =
            mapOf(
                "line added, another removed" to {
                    standingSplit()
                    listOf(line("l-3", -2_500), removal("l-2"))
                },
                "line removed, another added" to {
                    standingSplit()
                    listOf(removal("l-2"), line("l-3", -2_500))
                },
                "a line raised to the total, another removed" to {
                    standingSplit()
                    listOf(amountOf("l-1", -8_640), removal("l-2"))
                },
                "total lowered to one line, the other removed" to {
                    standingSplit()
                    listOf(amountOf("p-1", -6_140), removal("l-2"))
                },
                "line moved, another removed" to {
                    standingSplit()
                    split("p-2", "l-4" to -1_200L)
                    listOf({ update("transactions", "l-2", mapOf("parent_id" to "p-2")) }, removal("l-1"))
                },
                "line moved, its old split removed" to {
                    standingSplit()
                    split("p-2", "l-4" to -1_200L)
                    listOf({ update("transactions", "l-2", mapOf("parent_id" to "p-2")) }, removal("p-1", "l-1"))
                },
                "other side changed, a side removed" to {
                    existingTransfer("t-1", "t-2")
                    listOf(amountOf("t-2", 45_000), removal("t-1"))
                },
            )
        variants.forEach { (name, scenario) -> withBudget { undoTheDeletion(name, scenario) } }
    }

    /** The split didn't add up already when the line was deleted, so it may come back, to exactly what stood then. */
    @Test
    fun aLineDeletedFromASplitAlreadyOffBringsBackNoMoreThanStoodThen() =
        listOf(amountOf("l-1", -7_140), amountOf("p-1", -9_640)).forEach { edit ->
            withBudget {
                standingSplit()
                change(edit)
                val stood = figures()
                val deletion = change(removal("l-2"))
                val before = rows()

                undo(deletion)

                if (rows() != before) assertEquals(stood, figures())
            }
        }

    /** As a large import leaves the log: many writes on other rows, each tied to another split. */
    private fun Budget.importElsewhere(set: ChangeSet) =
        db.execute(
            "WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 50000) " +
                "INSERT INTO messages_crdt (timestamp, dataset, row, column, value) " +
                "SELECT ? || printf('-%04X-aaaaaaaaaaaaaaaa', i), 'transactions', 'imported-' || i, 'parent_id', 'S:bill-' || i FROM n",
            isoMillis(set.millis - 1_000),
        )

    @Test
    fun aLargeImportTheSameDayLoadsOnlyWhatConcernsTheSplit() =
        withBudget {
            standingSplit()
            change(line("l-3", -2_500))
            val deletion = change(removal("l-2"))
            importElsewhere(deletion)
            val before = rows()

            assertEquals(listOf("p-1"), db.writtenAround(deletion, setOf("p-1", "l-2")))
            undo(deletion)
            assertEquals(before, rows())
        }

    /** The log knows it was one transaction, and its parts came in a later entry. */
    @Test
    fun undoingASplitWhosePartsAreStillThereIsRefused() =
        withBudget {
            val purchase = entry(amount = -8_640, more = arrayOf("isParent" to 0L))
            val split = edit(purchase, "isParent" to 1L, "category" to null)
            change {
                line("l-1", -6_140, purchase)()
                line("l-2", -2_500, purchase)()
            }
            val before = rows()
            val messages = db.first("SELECT COUNT(*) AS n FROM messages_crdt")

            val result = undo(split)

            // Both values are known and kept for harm: the parts would be left without a split.
            assertEquals(UndoResult(0, 0, kept = 2), result)
            assertEquals(before, rows())
            assertEquals(messages, db.first("SELECT COUNT(*) AS n FROM messages_crdt"))
        }
}
