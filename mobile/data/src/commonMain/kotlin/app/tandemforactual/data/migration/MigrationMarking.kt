package app.tandemforactual.data.migration

import app.tandemforactual.data.counting.STARTING_BALANCE_PAYEE
import kotlin.math.abs

/** The income category Actual's YNAB importers put every inflow in, and the name of its income group. */
const val IMPORT_INCOME_CATEGORY = "Income"

private const val YNAB_INFLOW_GROUP = "inflow"
private val YNAB_INFLOW_CATEGORIES = setOf("ready to assign", "to be budgeted")

/** What YNAB puts before the other account's name in a transfer's payee. */
const val YNAB_TRANSFER_PREFIX = "Transfer : "
private const val KEY_SEPARATOR = "\u001F"

/** The categories each app files under income itself; its export names only the category, not the group. */
private val DEFAULT_INCOME_CATEGORIES =
    mapOf(
        MigrationSource.MINT to
            setOf("bonus", "interest income", "paycheck", "reimbursement", "rental income", "returned purchase"),
        MigrationSource.MONARCH to setOf("paychecks", "interest", "business income", "other income"),
    )

internal fun isIncomeCategory(
    source: MigrationSource,
    category: String?,
): Boolean {
    val name = category?.trim()?.lowercase() ?: return false
    val income = IMPORT_INCOME_CATEGORY.lowercase()
    return name == income ||
        name.substringBefore(':', "").trim() == income ||
        name in DEFAULT_INCOME_CATEGORIES[source].orEmpty()
}

internal fun isYnabInflow(category: String?): Boolean {
    val name = category?.lowercase() ?: return false
    val group = name.substringBefore(':', "").trim()
    return name.substringAfter(':').trim() in YNAB_INFLOW_CATEGORIES && (group.isEmpty() || group == YNAB_INFLOW_GROUP)
}

internal fun isOpeningBalancePayee(payee: String?): Boolean = payee.equals(STARTING_BALANCE_PAYEE, ignoreCase = true)

internal data class TransferSide(
    val account: String,
    val key: String,
)

/** A YNAB register has one line per side; the key is the same for both, and [prepareCommit] pairs them in order. */
internal fun ynabTransfer(
    account: String,
    payee: String?,
    date: String,
    amount: Long,
): TransferSide? {
    val other =
        payee
            ?.takeIf { it.startsWith(YNAB_TRANSFER_PREFIX, ignoreCase = true) }
            ?.substring(YNAB_TRANSFER_PREFIX.length)
            ?.trim()
    if (other.isNullOrEmpty() || amount == 0L) return null
    val accounts = if (amount < 0) listOf(account, other) else listOf(other, account)
    val key = (listOf(date, abs(amount).toString()) + accounts.map { it.lowercase() }).joinToString(KEY_SEPARATOR)
    return TransferSide(other, key)
}
