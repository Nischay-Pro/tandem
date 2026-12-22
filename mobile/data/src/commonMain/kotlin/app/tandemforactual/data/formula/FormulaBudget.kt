package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.TRANSACTION_SORT_ORDER_FIELD
import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.counting.countingBook
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray

/**
 * The budget records a formula card reads, as Tandem stores them. [waitingTransfers] says for each transaction with an
 * unsent change whether it will be a transfer once Actual has it.
 */
class FormulaBudget(
    transactions: List<JsonObject>,
    categories: List<JsonObject>,
    categoryGroups: List<JsonObject>,
    payees: List<JsonObject>,
    accounts: List<JsonObject>,
    budgetMonths: List<JsonObject>,
    internal val today: String,
    private val waitingTransfers: Map<String, Boolean> = emptyMap(),
) {
    internal val categories = categories
    internal val accounts = accounts
    internal val monthRecords = budgetMonths
    internal val payees = payees
    internal val groupNames = categoryGroups.associate { it.field("id") to it.field("name") }
    private val groupOf = categories.associate { it.field("id") to it.field("group_id") }
    private val payeeNames = payees.associate { it.field("id") to it.field("name") }
    private val categoryNames = categories.associate { it.field("id") to it.field("name") }
    private val accountById = accounts.associateBy { it.field("id") }
    private val countingSources = CountingSources(transactions, categories, categoryGroups, payees, accounts)

    /** This budget read for the counting module, with Tandem's account [currencies]. */
    fun forCounting(currencies: Map<String, String>): CountingBook = countingBook(countingSources, emptyMap(), currencies)

    /** Transactions as Actual's queries count them: split lines in place of the transaction they split. */
    internal val transactions: List<ReportTransaction> =
        transactions.filter { !(it.flag("isParent") ?: it.flag("is_parent") ?: false) }.map(::reportTransaction)

    /** Every transaction linked to a schedule, split parents and lines included: its id, schedule and date. */
    internal val scheduled: List<Triple<String?, String, String>> =
        transactions.mapNotNull { row -> row.field("schedule")?.let { Triple(row.field("id"), it, row.field("date").orEmpty()) } }

    /** Each month's sheet cells by category: budgeted, spent, leftover, whether it carries over, and its template goal. */
    private val months: Map<String, Map<String, Map<String, Any?>>> =
        budgetMonths.associate { month ->
            month.field("month").orEmpty() to
                month["categoryGroups"]
                    .let { it as? JsonArray }
                    .orEmpty()
                    .flatMap { (it as JsonObject)["categories"]?.jsonArray.orEmpty() }
                    .associate { cell ->
                        val category = cell as JsonObject
                        category.field("id").orEmpty() to
                            mapOf(
                                "budget" to category.amount("budgeted"),
                                "spent" to (category.amount("spent") ?: category.amount("received")),
                                "leftover" to category.amount("balance"),
                                "carryover" to category.flag("carryover"),
                                "goal" to category.amount("goal"),
                            )
                    }
        }

    /** A transaction record as Actual's report filters read it. */
    internal fun reportTransaction(json: JsonObject): ReportTransaction {
        val category = json.field("category")
        val account = json.field("account")
        val group = groupOf[category]
        val transferId = json.field("transferId") ?: json.field("transfer_id")
        return ReportTransaction(
            account = account,
            amount = json.amount("amount")?.toLong() ?: 0L,
            date = json.field("date").orEmpty(),
            payee = json.field("payee"),
            category = category,
            categoryGroup = group,
            notes = json.field("notes"),
            importedPayee = json.field("importedPayee") ?: json.field("imported_payee"),
            cleared = json.flag("cleared") == true,
            reconciled = json.flag("reconciled") == true,
            transfer = waitingTransfers[json.field("id")] ?: (transferId != null),
            parent = false,
            accountOffBudget = accountById[account]?.flag("offbudget"),
            names =
                mapOf(
                    "account" to accountById[account]?.field("name"),
                    "payee" to payeeNames[json.field("payee")],
                    "category" to categoryNames[category],
                    "category_group" to groupNames[group],
                ),
            id = json.field("id"),
            transferId = transferId,
            sortOrder = json.amount(TRANSACTION_SORT_ORDER_FIELD) ?: 0.0,
            startingBalance = json.flag("startingBalance") == true,
        )
    }

    private val transferAccountOf = transferAccountsByPayee(payees)

    /** The account a transfer payee moves money to, or null for any other payee. */
    internal fun transferAccount(payee: String?): JsonObject? = accountById[transferAccountOf[payee]]

    /** One card's named queries over this budget, as its formula reads them. */
    fun card(queries: JsonObject?): FormulaData = FormulaCardData(this, queries ?: JsonObject(emptyMap()))

    internal fun monthCell(
        month: String,
        category: String,
        cell: String,
    ): Any? = months[month]?.get(category)?.get(cell)
}

internal fun JsonObject.field(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.flag(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

internal fun JsonObject.amount(key: String): Double? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
