package app.tandemforactual.data.actual

import app.tandemforactual.data.queued.QueuedBudgetEdit
import app.tandemforactual.data.queued.QueuedEditKind
import app.tandemforactual.data.queued.TransactionLookups
import app.tandemforactual.data.queued.queuedMonths
import app.tandemforactual.data.queued.total
import app.tandemforactual.data.queued.transactionActivity
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Every figure of every month, read while transaction changes wait with the synced months walked, matches the months
 * Actual's sheet works out once it has them: balances, rollover, overspending, To Budget and the totals.
 */
class WaitingTransactionParityTest {
    @Test
    fun aNewExpenseInAnEarlierMonthCarriesItsOverspendingIntoLaterMonths() =
        agrees("parity-envelope") { expense("2026-09-10", "Groceries", -500_000) }

    @Test
    fun anOverspendingCategoryThatRollsOverKeepsItsDebtAndLeavesToBudgetAlone() =
        agrees("parity-envelope", before = { edits.setBudgetCarryover(id("categories", "Groceries"), "2026-09", true) }) {
            expense("2026-09-10", "Groceries", -500_000)
        }

    @Test
    fun incomeRaisesToBudgetFromItsMonthOn() = agrees("parity-envelope") { expense("2026-10-02", "Income", 250_000) }

    @Test
    fun aTrackingBudgetCountsIncomeAndSpendingButNotHiddenCategoriesInItsTotals() {
        agrees("parity-tracking") { expense("2026-10-02", "Income", 250_000) }
        agrees("parity-tracking") { expense("2026-09-10", "Groceries", -50_000) }
        agreesInHiddenGroceries("parity-tracking")
    }

    @Test
    fun aHiddenCategoryStillCountsInAnEnvelopeBudget() = agreesInHiddenGroceries("parity-envelope")

    private fun agreesInHiddenGroceries(name: String) =
        agrees(
            name,
            existing = { expense("2026-10-12", "Groceries", -12_345) },
            prepare = { edits.manageCategory(id("categories", "Groceries"), "hide", null, null) },
        ) { base -> update(base!!, buildJsonObject { put("amount", -90_000) }) }

    @Test
    fun anEditMovesAmountDateCategoryAndAccount() {
        for (patch in listOf(
            buildJsonObject { put("amount", -90_000) },
            buildJsonObject { put("date", "2026-09-03") },
            buildJsonObject { put("category", "Dining") },
            buildJsonObject { put("account", "Brokerage") },
        )) {
            agrees("parity-envelope", existing = { expense("2026-10-12", "Groceries", -12_345) }) { base ->
                update(base!!, patch)
            }
        }
    }

    @Test
    fun aDeleteTakesItsSpendingBack() =
        agrees("parity-envelope", existing = { expense("2026-10-12", "Groceries", -12_345) }) { base -> Change(base, null) }

    @Test
    fun aSplitCountsEachLineInItsCategory() =
        agrees("parity-envelope") {
            val split = expense("2026-10-12", "Groceries", -3_000).after!!
            val lines = listOf(line(-1_000, "Groceries"), line(-2_000, "Dining"))
            Change(null, JsonObject(split + ("category" to JsonNull) + ("subtransactions" to JsonArray(lines))))
        }

    @Test
    fun aTransferBetweenBudgetAccountsHasNoCategoryButOneOffBudgetKeepsIt() {
        agrees("parity-envelope") { transfer("Savings") }
        agrees("parity-envelope") { transfer("Brokerage") }
        agrees(
            "parity-envelope",
            existing = { transfer("Brokerage") },
        ) { base -> update(base!!, buildJsonObject { put("amount", -7_000) }) }
        agrees("parity-envelope", existing = { transfer("Brokerage") }) { base -> Change(base, null) }
    }

    @Test
    fun spendingInACategoryWaitingToBeDeletedCountsInItsTransferCategory() {
        val dining = "Dining"
        agrees(
            "parity-envelope",
            edits = { listOf(delete(id("categories", dining), id("categories", "Groceries"))) },
            after = { edits.deleteCategory(id("categories", dining), id("categories", "Groceries")) },
        ) { expense("2026-10-12", dining, -40_000) }
    }

    private class Change(
        val before: JsonObject?,
        val after: JsonObject?,
    )

    private fun BudgetEditsFixture.expense(
        date: String,
        category: String,
        amount: Long,
    ) = Change(
        null,
        buildJsonObject {
            put("id", "tandem:${UUID.randomUUID()}")
            put("account", id("accounts", "Checking"))
            put("amount", amount)
            put("date", date)
            put("payee", JsonNull)
            put("category", id("categories", category))
            put("notes", JsonNull)
            put("cleared", false)
        },
    )

    private fun BudgetEditsFixture.transfer(account: String): Change {
        val payee = one("SELECT id FROM payees WHERE transfer_acct = ?", id("accounts", account))!!["id"] as String
        val base = expense("2026-10-05", "Groceries", -20_000).after!!
        return Change(null, JsonObject(base + ("payee" to JsonPrimitive(payee))))
    }

    private fun BudgetEditsFixture.line(
        amount: Long,
        category: String,
    ) = buildJsonObject {
        put("amount", amount)
        put("category", id("categories", category))
    }

    private fun BudgetEditsFixture.update(
        base: JsonObject,
        patch: JsonObject,
    ): Change {
        val named =
            patch.mapValues { (field, value) ->
                when (field) {
                    "category" -> JsonPrimitive(id("categories", (value as JsonPrimitive).content))
                    "account" -> JsonPrimitive(id("accounts", (value as JsonPrimitive).content))
                    else -> value
                }
            }
        return Change(base, JsonObject(base + named))
    }

    private fun delete(
        id: String,
        target: String,
    ) = QueuedBudgetEdit(QueuedEditKind.DELETE_CATEGORY, id, target, null, "delete-$id")

    /**
     * Applies [existing] in Actual, reads the months, then waits [change] and [edits] on them; once Actual applies them
     * too every figure must read the same. [before] sets the budget up first, [prepare] once [existing] is in, and
     * [after] applies [edits] in Actual.
     */
    private fun agrees(
        name: String,
        before: BudgetEditsFixture.() -> Unit = {},
        existing: (BudgetEditsFixture.() -> Change)? = null,
        prepare: BudgetEditsFixture.() -> Unit = {},
        edits: BudgetEditsFixture.() -> List<QueuedBudgetEdit> = { emptyList() },
        after: BudgetEditsFixture.() -> Unit = {},
        change: BudgetEditsFixture.(JsonObject?) -> Change,
    ) {
        val f = editsFixture(name)
        f.before()
        val base = existing?.let { make -> f.submit(f.make()) }
        f.prepare()
        val synced = f.months()
        val waiting = f.change(base)
        val lookups = f.lookups(listOfNotNull(waiting.before, waiting.after))
        val activity = transactionActivity(waiting.before, waiting.after, lookups)
        val queued = f.edits()
        f.submit(waiting)
        f.after()
        val walked = queuedMonths(synced, queued, listOf(activity).total())
        val expected = figures(f.months())
        val actual = figures(walked)
        val differences = expected.keys.filter { expected[it] != actual[it] }.map { "$it: Actual ${expected[it]}, waiting ${actual[it]}" }
        assertTrue(differences.isEmpty(), "$name\n" + differences.joinToString("\n"))
        assertEquals(expected.keys, actual.keys)
    }

    /** Sends [change] to Actual and returns the transaction as Actual then holds it. */
    private fun BudgetEditsFixture.submit(change: Change): JsonObject? {
        val id = (change.after ?: change.before)!!.getValue("id").let { (it as JsonPrimitive).content }
        val action =
            when {
                change.before == null -> "create"
                change.after == null -> "delete"
                else -> "update"
            }
        val patch =
            when {
                change.after == null -> JsonObject(emptyMap())
                change.before == null -> createInput(change.after)
                else -> JsonObject(change.after.filter { (field, value) -> field in EDIT_FIELDS && change.before[field] != value })
            }
        val outcome = transactions.submit(UUID.randomUUID().toString(), id, action, patch, change.before)
        assertEquals(OperationStatus.COMMITTED, outcome.status, "${outcome.errorCode} ${outcome.conflictType}")
        return ActualBudgetReader(db).transaction(id)
    }

    private fun BudgetEditsFixture.months(): List<Pair<String, JsonObject>> =
        ActualBudgetReader(db)
            .read(EDITS_TODAY)
            .records
            .filter { it.type == "budget-month" }
            .map { it.id to it.body }

    private fun BudgetEditsFixture.lookups(transactions: List<JsonObject>): TransactionLookups {
        val reader = ActualBudgetReader(db)
        val partners =
            transactions
                .mapNotNull { (it["transferId"] as? JsonPrimitive)?.takeIf { id -> id.isString }?.content }
                .mapNotNull { id -> reader.transaction(id)?.let { id to it } }
                .toMap()
        val transferAccounts =
            db
                .query("SELECT id, transfer_acct FROM payees WHERE transfer_acct IS NOT NULL AND tombstone = 0")
                .associate { it["id"] as String to it["transfer_acct"] as String }
        val offBudget = db.query("SELECT id FROM accounts WHERE offbudget = 1").mapTo(HashSet()) { it["id"] as String }
        return TransactionLookups(offBudget, transferAccounts, partners)
    }

    private fun figures(months: List<Pair<String, JsonObject>>): Map<String, Long?> =
        months
            .flatMap { (id, month) ->
                SUMMARY.map { "$id $it" to month.number(it) } +
                    month.categories().flatMap { category ->
                        val categoryId = (category.getValue("id") as JsonPrimitive).content
                        listOf(
                            "$id $categoryId budgeted" to category.number("budgeted"),
                            "$id $categoryId activity" to
                                (category.number("spent") ?: category.number("received") ?: category.number("activity")),
                            "$id $categoryId balance" to category.number("balance"),
                        )
                    }
            }.toMap()

    private fun JsonObject.categories(): List<JsonObject> =
        getValue("categoryGroups").jsonArray.flatMap { it.jsonObject.getValue("categories").jsonArray }.map { it.jsonObject }

    private fun JsonObject.number(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull

    private companion object {
        val SUMMARY =
            listOf(
                "toBudget",
                "incomeAvailable",
                "lastMonthOverspent",
                "forNextMonth",
                "heldByHand",
                "totalBudgeted",
                "totalSpent",
                "totalBalance",
                "totalIncome",
            )
    }
}
