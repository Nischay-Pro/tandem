package app.tandemforactual.data.counting

import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.IsoText
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/** Actual's records as the app keeps them. */
data class CountingSources(
    val transactions: List<JsonObject>,
    val categories: List<JsonObject>,
    val groups: List<JsonObject>,
    val payees: List<JsonObject>,
    val accounts: List<JsonObject>,
)

/**
 * [sources] read into a [CountingBook]. A flag counts whichever way it was written: true or false, 1 or 0, a string of
 * either, under its snake_case or camelCase key. [accountClasses] and [currencies] are Tandem's own account settings; an
 * account without a class is [AccountClass.EVERYDAY], and one without a currency is in the budget's currency.
 */
fun countingBook(
    sources: CountingSources,
    accountClasses: Map<String, AccountClass>,
    currencies: Map<String, String>,
): CountingBook =
    bookOf(
        sources,
        accountClasses,
        currencies,
        JsonTransactionReader(sources.payees)
            .also { reader ->
                sources.transactions.forEach(reader::add)
            }.finish(),
    )

/** [rows] as the device stores them, read with the records in [sources]; its own transactions are not read. */
fun countingBook(
    rows: List<SearchableBudgetTransaction>,
    sources: CountingSources,
    accountClasses: Map<String, AccountClass>,
    currencies: Map<String, String>,
): CountingBook = bookOf(sources, accountClasses, currencies, rows.mapNotNull(RowReader(sources.payees)::read))

/** The sources' records read with [transactions], already read one at a time, from the database or by a [JsonTransactionReader]. */
fun countingBook(
    sources: CountingSources,
    accountClasses: Map<String, AccountClass>,
    currencies: Map<String, String>,
    transactions: List<CountedTransaction>,
): CountingBook = bookOf(sources, accountClasses, currencies, transactions)

private fun bookOf(
    sources: CountingSources,
    accountClasses: Map<String, AccountClass>,
    currencies: Map<String, String>,
    transactions: List<CountedTransaction>,
): CountingBook {
    val incomeGroups = sources.groups.filter { it.truthy(INCOME_KEYS) }.mapNotNullTo(HashSet()) { it.text("id") }
    val hiddenGroups = sources.groups.filter { it.truthy("hidden") }.mapNotNullTo(HashSet()) { it.text("id") }
    val categories = sources.categories.mapNotNull { countedCategory(it, incomeGroups, hiddenGroups) }
    val accounts =
        sources.accounts.mapNotNull { json ->
            json.text("id")?.let { id ->
                CountedAccount(
                    id,
                    json.truthy(OFF_BUDGET_KEYS),
                    json.truthy("closed"),
                    accountClasses[id] ?: AccountClass.EVERYDAY,
                    currencies[id],
                )
            }
        }
    val accountJson = sources.accounts.associateBy { it.text("id") }
    val accountOrder =
        compareBy<CountedAccount>({ accountJson[it.id]?.number("sort_order") ?: 0.0 }, { accountJson[it.id]?.text("name").orEmpty() })
    return CountingBook(
        accounts.sortedWith(accountOrder).associateBy { it.id },
        categories.associateBy { it.id },
        transactions,
        sources.groups.mapNotNull { it.text("id") },
        sources.payees.sortedWith(payeeOrder(accountJson)).mapNotNull { it.text("id") },
    )
}

/**
 * Actual's payee list order: plain payees before transfer ones, then by name with ASCII case ignored, as SQLite's
 * `NOCASE`, then on-budget accounts first and by the account's place.
 */
private fun payeeOrder(accounts: Map<String?, JsonObject>): Comparator<JsonObject> {
    fun account(payee: JsonObject) = payee.text(TRANSFER_ACCOUNT_KEYS)?.let(accounts::get)
    return compareBy(
        { it.text(TRANSFER_ACCOUNT_KEYS) != null },
        {
            it
                .text("name")
                .orEmpty()
                .map { c -> if (c in 'A'..'Z') c + ('a' - 'A') else c }
                .joinToString("")
        },
        { account(it)?.truthy(OFF_BUDGET_KEYS) == true },
        { account(it)?.number("sort_order") ?: 0.0 },
        { it.text("id") },
    )
}

private fun JsonObject.number(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull

private fun countedCategory(
    json: JsonObject,
    incomeGroups: Set<String>,
    hiddenGroups: Set<String>,
): CountedCategory? {
    val id = json.text("id") ?: return null
    val group = json.text(GROUP_KEYS)
    val income = json.truthy(INCOME_KEYS) || group in incomeGroups
    val startingBalances = income && json.text("name").equals(STARTING_BALANCES_CATEGORY, ignoreCase = true)
    val ownHidden = json.truthy("hidden")
    return CountedCategory(id, income, ownHidden || group in hiddenGroups, startingBalances, group, ownHidden)
}

internal class RowReader(
    payees: List<JsonObject>,
) {
    private val payees = payees.mapNotNull { payee -> payee.text("id")?.let { it to payee } }.toMap()

    fun read(row: SearchableBudgetTransaction): CountedTransaction? =
        read(row.recordId, row.recordDate, row.accountId, row.categoryId, row.payeeId, row.amountMinor, row.isParent, row.parentId)

    fun read(
        id: String,
        recordDate: String?,
        accountId: String?,
        categoryId: String?,
        payeeId: String?,
        amountMinor: Long?,
        isParent: Boolean,
        parentId: String? = null,
    ): CountedTransaction? {
        val date = recordDate?.takeIf { it.length >= IsoText.DATE_LENGTH } ?: return null
        val amount = amountMinor ?: return null
        val payee = payeeId?.let(payees::get)
        return CountedTransaction(
            id = id,
            accountId = accountId,
            date = IsoText.date(date),
            amountMinor = amount,
            categoryId = categoryId,
            transferAccountId = payee?.text(TRANSFER_ACCOUNT_KEYS),
            isParent = isParent,
            startingBalance = payee.isStartingBalance(),
            payeeId = payeeId,
            parentId = parentId,
        )
    }
}
