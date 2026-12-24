package app.tandemforactual.data.counting

import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.data.planning.IsoText
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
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
): CountingBook = bookOf(sources, accountClasses, currencies, sources.transactions.mapNotNull(TransactionReader(sources)::read))

/** [rows] as the device stores them, read with the records in [sources]; its own transactions are not read. */
fun countingBook(
    rows: List<SearchableBudgetTransaction>,
    sources: CountingSources,
    accountClasses: Map<String, AccountClass>,
    currencies: Map<String, String>,
): CountingBook = bookOf(sources, accountClasses, currencies, rows.mapNotNull(TransactionReader(sources)::read))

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

private class TransactionReader(
    sources: CountingSources,
) {
    private val payees = sources.payees.mapNotNull { payee -> payee.text("id")?.let { it to payee } }.toMap()
    private val accountOf =
        sources.transactions
            .mapNotNull { tx ->
                tx.text("id")?.let { id -> tx.text("account")?.let { id to it } }
            }.toMap()

    fun read(json: JsonObject): CountedTransaction? {
        val id = json.text("id") ?: return null
        val date = json.text("date")?.takeIf { it.length >= IsoText.DATE_LENGTH } ?: return null
        val amount = (json["amount"] as? JsonPrimitive)?.longOrNull ?: return null
        val payee = json.text("payee")?.let(payees::get)
        return CountedTransaction(
            id = id,
            accountId = json.text("account"),
            date = IsoText.date(date),
            amountMinor = amount,
            categoryId = json.text("category"),
            transferAccountId = payee?.text(TRANSFER_ACCOUNT_KEYS) ?: json.text(TRANSFER_ID_KEYS)?.let(accountOf::get),
            isParent = json.truthy(PARENT_KEYS),
            startingBalance = json.truthy(STARTING_BALANCE_KEYS) || payee.isStartingBalance(),
            payeeId = json.text("payee"),
        )
    }

    fun read(row: SearchableBudgetTransaction): CountedTransaction? {
        val date = row.recordDate?.takeIf { it.length >= IsoText.DATE_LENGTH } ?: return null
        val amount = row.amountMinor ?: return null
        val payee = row.payeeId?.let(payees::get)
        return CountedTransaction(
            id = row.recordId,
            accountId = row.accountId,
            date = IsoText.date(date),
            amountMinor = amount,
            categoryId = row.categoryId,
            transferAccountId = payee?.text(TRANSFER_ACCOUNT_KEYS),
            isParent = row.isParent,
            startingBalance = payee.isStartingBalance(),
            payeeId = row.payeeId,
        )
    }

    private fun JsonObject?.isStartingBalance(): Boolean = this?.text("name").equals(STARTING_BALANCE_PAYEE, ignoreCase = true)
}

private fun JsonObject.text(key: String): String? = text(listOf(key))

private fun JsonObject.text(keys: List<String>): String? = keys.firstNotNullOfOrNull { (this[it] as? JsonPrimitive)?.contentOrNull }

private fun JsonObject.truthy(key: String): Boolean = truthy(listOf(key))

private fun JsonObject.truthy(keys: List<String>): Boolean {
    val value = keys.firstNotNullOfOrNull { key -> (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull } } ?: return false
    return value.booleanOrNull ?: value.doubleOrNull?.let { it != 0.0 } ?: false
}
