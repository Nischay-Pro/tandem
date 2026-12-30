package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import java.util.UUID
import kotlin.test.assertEquals

/** A budget with an entry to change and undo, shared by the tests of what undo must not damage. */
abstract class UndoHarmFixtures {
    protected var now = 1_800_000_000_000L

    protected inner class Budget(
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

    protected fun withBudget(block: Budget.() -> Unit) {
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
}
