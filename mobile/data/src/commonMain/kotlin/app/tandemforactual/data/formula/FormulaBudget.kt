package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.ACCOUNT_GROUP_FIELD
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.actual.TRANSACTION_SORT_ORDER_FIELD
import app.tandemforactual.data.counting.CountedTransaction
import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.counting.JsonTransactionReader
import app.tandemforactual.data.counting.countingBook
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray

/**
 * The budget records a formula card reads, as Tandem stores them. Transactions are kept only as the compact rows the
 * cards read, never as JSON.
 */
class FormulaBudget internal constructor(
    internal val tables: FormulaTables,
    budgetMonths: List<JsonObject>,
    internal val today: String,
    internal val transactions: List<ReportTransaction>,
    internal val scheduled: List<Triple<String?, String, String>>,
    private val counted: List<CountedTransaction>,
    internal val release: ActualRelease,
) {
    internal val categories = tables.categories
    internal val accounts = tables.accounts
    internal val monthRecords = budgetMonths
    internal val payees = tables.payees
    internal val groupNames = tables.groupNames
    internal val accountGroupNames = tables.accountGroupNames

    /** This budget read for the counting module, with Tandem's account [currencies]. */
    fun forCounting(currencies: Map<String, String>): CountingBook = countingBook(tables.sources, emptyMap(), currencies, counted)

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
    internal fun reportTransaction(json: JsonObject): ReportTransaction =
        tables.reportTransaction(json, tables.waitingTransfers[json.field("id")])

    /** The account a transfer payee moves money to, or null for any other payee. */
    internal fun transferAccount(payee: String?): JsonObject? = tables.transferAccount(payee)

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

private val NAME_KEYS = listOf("account", "payee", "category", "category_group", ACCOUNT_GROUP_FIELD)

/** A transaction's account, payee, category and group names, looked up when a filter asks and kept as five references. */
internal class RowNames(
    private val account: String?,
    private val payee: String?,
    private val category: String?,
    private val group: String?,
    private val accountGroup: String?,
) : AbstractMap<String, String?>() {
    override val size: Int get() = NAME_KEYS.size

    override val entries: Set<Map.Entry<String, String?>>
        get() = NAME_KEYS.associateWith { get(it) }.entries

    override fun containsKey(key: String): Boolean = key in NAME_KEYS

    override fun get(key: String): String? =
        when (key) {
            "account" -> account
            "payee" -> payee
            "category" -> category
            "category_group" -> group
            ACCOUNT_GROUP_FIELD -> accountGroup
            else -> null
        }
}

/**
 * The records transactions are read against: names, groups, accounts and transfer payees. [waitingTransfers] says for
 * each transaction with an unsent change whether it will be a transfer once Actual has it.
 */
internal class FormulaTables(
    categories: List<JsonObject>,
    private val categoryGroups: List<JsonObject>,
    payees: List<JsonObject>,
    accounts: List<JsonObject>,
    accountGroups: List<JsonObject>,
    val waitingTransfers: MutableMap<String, Boolean> = HashMap(),
) {
    val categories = categories
    val accounts = accounts
    val payees = payees
    val sources = CountingSources(emptyList(), categories, categoryGroups, payees, accounts)
    val groupNames = categoryGroups.associate { it.field("id") to it.field("name") }
    private val groupOf = categories.associate { it.field("id") to it.field("group_id") }
    private val payeeNames = payees.associate { it.field("id") to it.field("name") }
    private val categoryNames = categories.associate { it.field("id") to it.field("name") }
    private val accountById = accounts.associateBy { it.field("id") }
    private val transferAccountOf = transferAccountsByPayee(payees)
    val accountGroupNames = accountGroups.associate { it.field("id") to it.field("name") }
    private val shared = HashMap<String, String>()

    /** [text] as one string shared by every row that holds it. */
    private fun share(text: String?): String? = text?.let { value -> shared.getOrPut(value) { value } }

    fun transferAccount(payee: String?): JsonObject? = accountById[transferAccountOf[payee]]

    /** [json] as Actual's report filters read a transaction; [waitingTransfer] is its unsent transfer state, when it has one. */
    fun reportTransaction(
        json: JsonObject,
        waitingTransfer: Boolean?,
    ): ReportTransaction {
        val category = share(json.field("category"))
        val account = share(json.field("account"))
        val payee = share(json.field("payee"))
        val group = groupOf[category]
        val transferId = share(json.field("transferId") ?: json.field("transfer_id"))
        val accountGroup = accountById[account]?.field("account_group_id")
        return ReportTransaction(
            account = account,
            amount = json.amount("amount")?.toLong() ?: 0L,
            date = share(json.field("date").orEmpty()).orEmpty(),
            payee = payee,
            category = category,
            categoryGroup = group,
            notes = json.field("notes"),
            importedPayee = json.field("importedPayee") ?: json.field("imported_payee"),
            cleared = json.flag("cleared") == true,
            reconciled = json.flag("reconciled") == true,
            transfer = waitingTransfer ?: (transferId != null),
            parent = false,
            accountOffBudget = accountById[account]?.flag("offbudget"),
            names =
                RowNames(
                    accountById[account]?.field("name"),
                    payeeNames[payee],
                    categoryNames[category],
                    groupNames[group],
                    accountGroupNames[accountGroup],
                ),
            id = json.field("id"),
            transferId = transferId,
            sortOrder = json.amount(TRANSACTION_SORT_ORDER_FIELD) ?: 0.0,
            startingBalance = json.flag("startingBalance") == true,
            accountGroup = accountGroup,
        )
    }
}

/** Reads a budget's transactions one record at a time, so no JSON is kept; [finish] gives the budget. */
internal class FormulaBudgetReader(
    categories: List<JsonObject>,
    categoryGroups: List<JsonObject>,
    payees: List<JsonObject>,
    accounts: List<JsonObject>,
    accountGroups: List<JsonObject>,
    private val budgetMonths: List<JsonObject>,
    private val today: String,
    private val release: ActualRelease,
) {
    private val tables = FormulaTables(categories, categoryGroups, payees, accounts, accountGroups)
    private val counting = JsonTransactionReader(payees)
    private val rows = ArrayList<ReportTransaction>()
    private val scheduled = ArrayList<Triple<String?, String, String>>()
    private val splitNotes = HashMap<String?, String?>()
    private val parts = ArrayList<Pair<Int, String>>()

    /** [waitingTransfer] is the unsent transfer state of a transaction with a change waiting to sync. */
    fun add(
        json: JsonObject,
        waitingTransfer: Boolean?,
    ) {
        counting.add(json)
        json.field("schedule")?.let { scheduled += Triple(json.field("id"), it, json.field("date").orEmpty()) }
        json.field("id")?.let { id -> waitingTransfer?.let { tables.waitingTransfers[id] = it } }
        if (json.flag("isParent") ?: json.flag("is_parent") ?: false) {
            if (release.splitNoteFilters) splitNotes[json.field("id")] = json.field("notes")
            return
        }
        if (release.splitNoteFilters) (json.field("parentId") ?: json.field("parent_id"))?.let { parts += rows.size to it }
        rows += tables.reportTransaction(json, waitingTransfer)
    }

    fun finish(): FormulaBudget {
        parts.forEach { (row, split) -> rows[row] = rows[row].copy(parentNotes = splitNotes[split].orEmpty()) }
        return FormulaBudget(tables, budgetMonths, today, rows, scheduled, counting.finish(), release)
    }
}

/** A budget from [transactions] and its other records, each transaction read once and dropped. */
fun FormulaBudget(
    transactions: List<JsonObject>,
    categories: List<JsonObject>,
    categoryGroups: List<JsonObject>,
    payees: List<JsonObject>,
    accounts: List<JsonObject>,
    budgetMonths: List<JsonObject>,
    today: String,
    waitingTransfers: Map<String, Boolean> = emptyMap(),
    release: ActualRelease = ActualRelease.newest,
    accountGroups: List<JsonObject> = emptyList(),
): FormulaBudget {
    val reader = FormulaBudgetReader(categories, categoryGroups, payees, accounts, accountGroups, budgetMonths, today, release)
    transactions.forEach { reader.add(it, waitingTransfers[it.field("id")]) }
    return reader.finish()
}
