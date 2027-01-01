package app.tandemforactual.data.actual

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

/** The rows a statement import adds: the same however often it is sent, and new ones for each new import. */
class ImportIdsTest {
    private class Budget {
        val fixture = editsFixture()
        val db = fixture.db
        val checking = fixture.id("accounts", "Checking")
        val transferToSavings =
            db.first("SELECT name FROM accounts WHERE id = ?", fixture.id("accounts", "Savings"))!!["name"] as String

        private val downloaded = db.query("SELECT id FROM transactions").map { it["id"] }.toSet()

        val rows =
            listOf(
                ImportRow("2026-11-02", -450, "Hillside Bakery"),
                ImportRow("2026-11-02", -450, "Hillside Bakery"),
                ImportRow("2026-11-03", -8_900, "Corner Garage"),
            )

        fun import(
            operationId: String = uuid(),
            statement: List<ImportRow> = rows,
        ): ImportResult = fixture.writer.sentAs(operationId) { fixture.edits.importTransactions(checking, statement, reviewed = true) }

        /** Every transaction row but where it sorts, which is when it was written. */
        fun written(): List<String> =
            db
                .query("SELECT id, acct, amount, description, transferred_id, tombstone FROM transactions ORDER BY id")
                .filter { it["id"] !in downloaded }
                .map { it.toString() }

        fun live(): List<Long> =
            db
                .query("SELECT id, amount FROM transactions WHERE tombstone = 0")
                .filter { it["id"] !in downloaded }
                .map { (it["amount"] as Number).toLong() }
                .sorted()

        fun payees(name: String) = db.query("SELECT id FROM payees WHERE name = ? AND tombstone = 0", name).map { it["id"] }

        fun delete(ids: List<String>) = ActualTransactions(fixture.writer).batchUpdate(deleted = ids)
    }

    @Test
    fun anImportSentTwiceWritesTheSameRowsAndPayees() {
        val id = uuid()
        val budgets =
            List(2) {
                Budget().apply {
                    import(id, rows + ImportRow("2026-11-04", -2_000, transferToSavings))
                }
            }
        assertEquals(budgets[0].written(), budgets[1].written())
        assertEquals(listOf(-8_900L, -450, -450), budgets[0].live().filter { it in setOf(-8_900L, -450L) })
        assertEquals(budgets[0].payees("Corner Garage"), budgets[1].payees("Corner Garage"))
    }

    @Test
    fun anImportSentAgainToACopyThatHasItAddsNothing() =
        with(Budget()) {
            val id = uuid()
            val added = import(id).added
            assertEquals(emptyList(), import(id).added)
            assertEquals(listOf(-8_900L, -450, -450), live())
            delete(added)
            assertEquals(emptyList(), import(id).added)
            assertEquals(emptyList(), live())
        }

    @Test
    fun aFileImportedTwiceOnPurposeIsAddedTwice() =
        with(Budget()) {
            import()
            assertEquals(rows.size, import().added.size)
            assertEquals(listOf(-8_900L, -8_900, -450, -450, -450, -450), live())
            assertEquals(1, payees("Corner Garage").size)
        }

    @Test
    fun anUndoneImportCanBeImportedAgain() =
        with(Budget()) {
            val first = import().added
            delete(first)
            val second = import().added
            assertEquals(emptyList(), second.filter { it in first })
            assertEquals(listOf(-8_900L, -450, -450), live())
        }

    @Test
    fun aNewPayeeSentTwiceIsOnePayee() {
        val id = uuid()
        val made = List(2) { Budget().fixture.run { writer.sentAs(id) { edits.createPayee("Riverside Pharmacy") } } }
        assertEquals(made[0], made[1])
    }

    private companion object {
        fun uuid() = UUID.randomUUID().toString()
    }
}
