package app.tandemforactual.data.counting

/** Where an account's balance sits in net worth; the "What counts in totals" options switch whole classes on or off. */
enum class AccountClass { EVERYDAY, INVESTMENT, RETIREMENT, CRYPTO, DEBT }

/** An account as counting sees it. [currency] is null when it's the budget's own currency. */
data class CountedAccount(
    val id: String,
    val offBudget: Boolean,
    val closed: Boolean,
    val accountClass: AccountClass,
    val currency: String?,
)

/**
 * A category as counting sees it: [income] covers its own flag and membership in an income group, [hidden] its own
 * flag and its group's, and [ownHidden] its own flag alone.
 */
data class CountedCategory(
    val id: String,
    val income: Boolean,
    val hidden: Boolean,
    val startingBalances: Boolean,
    val groupId: String? = null,
    val ownHidden: Boolean = false,
)

/**
 * One transaction row. A split's parent and its lines both come in; only the lines count. [transferAccountId] is the
 * account on the other side of a transfer, and [startingBalance] marks Actual's starting-balance rows.
 */
data class CountedTransaction(
    val id: String,
    val accountId: String?,
    val date: String,
    val amountMinor: Long,
    val categoryId: String?,
    val transferAccountId: String?,
    val isParent: Boolean,
    val startingBalance: Boolean,
    val payeeId: String? = null,
    /** The top-level transaction for a split line, or null for a plain transaction. */
    val parentId: String? = null,
)

/** Everything the counting rules read, keyed by id, with every category group and payee id for reports' empty rows. */
data class CountingBook(
    val accounts: Map<String, CountedAccount>,
    val categories: Map<String, CountedCategory>,
    val transactions: List<CountedTransaction>,
    val groupIds: List<String> = emptyList(),
    val payeeIds: List<String> = emptyList(),
) {
    internal fun onBudget(accountId: String?): Boolean = accountId?.let(accounts::get)?.offBudget != true

    internal fun currencyOf(accountId: String?): String? = accountId?.let(accounts::get)?.currency
}
