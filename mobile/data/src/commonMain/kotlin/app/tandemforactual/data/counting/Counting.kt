package app.tandemforactual.data.counting

/**
 * The one place totals are counted, by Actual's rules.
 *
 * Spending follows Actual's budget sheet: categorized rows in on-budget accounts, refunds netted in their category,
 * hidden categories and categorized transfers to off-budget accounts included. Uncategorized outflows are reported apart,
 * never as spending. Income is income categories (their own flag or an income group) plus uncategorized deposits, never
 * Starting Balances. Transfers between on-budget accounts never count, and a split counts by its lines, not its parent.
 * Rows come through Actual's transaction view, which already moves a deleted category's rows to the category they were
 * transferred to; a row still pointing at a category that no longer exists counts nowhere, as on Actual's budget sheet.
 *
 * Balances and net worth count every row up to the day; closed accounts count for past days but not for today's totals.
 */
object Counting {
    fun flows(
        book: CountingBook,
        window: CountingWindow,
        currency: CountingCurrency,
        options: CountingOptions,
    ): CountedFlows {
        val counted = rows(book, window, currency, options)
        val tally = FlowTally(counted)
        counted.rows.forEach(tally::add)
        return tally.flows(window)
    }

    /** Each row that counts in [window], with how it counts, in the budget's currency. Rows without a rate are left out. */
    fun rows(
        book: CountingBook,
        window: CountingWindow,
        currency: CountingCurrency,
        options: CountingOptions,
    ): CountedRows {
        val money = MoneyTally(currency)
        val rows =
            book.transactions
                .filter { book.isFlow(it, window) }
                .mapNotNull { tx ->
                    val kind = flowKind(tx, tx.categoryId?.let(book.categories::get), options) ?: return@mapNotNull null
                    money.add(tx.amountMinor, book.currencyOf(tx.accountId), tx.date)?.let { CountedRow(tx, kind, it) }
                }
        return CountedRows(rows, money.unconverted.toMap(), money.approximate)
    }

    /**
     * Whether [tx] still needs a category, as Actual's Uncategorized view decides: a plain row or split line in an
     * on-budget account with no category, other than a transfer between on-budget accounts or a starting balance.
     */
    fun needsCategory(
        book: CountingBook,
        tx: CountedTransaction,
    ): Boolean = tx.categoryId == null && !tx.startingBalance && book.isFlow(tx, ALL_DAYS)

    /** Balances at the end of [through]; [today] decides whether closed accounts still count. */
    fun balances(
        book: CountingBook,
        through: String,
        today: String,
        currency: CountingCurrency,
        options: CountingOptions,
    ): CountedBalances {
        val sums =
            book.transactions
                .filter { !it.isParent && it.date <= through }
                .mapNotNull { tx -> tx.accountId?.let { it to tx.amountMinor } }
                .groupBy({ it.first }, { it.second })
                .mapValues { (_, amounts) -> amounts.sum() }
        val byAccount = book.accounts.keys.associateWith { sums[it] ?: 0L }
        val counted = book.accounts.values.filter { through < today || !it.closed }

        fun total(accounts: List<CountedAccount>) = currency.total(accounts.map { byAccount.getValue(it.id) to it.currency }, through)

        return CountedBalances(
            byAccount,
            total(counted.filter { !it.offBudget }),
            total(counted.filter { options.inNetWorth(it.accountClass) }),
        )
    }

    /** Net worth at the end of each day in [ends], oldest first, split into assets and debts; [today] as for [balances]. */
    fun netWorthHistory(
        book: CountingBook,
        ends: List<String>,
        today: String,
        currency: CountingCurrency,
        options: CountingOptions,
    ): List<CountedNetWorth> = book.netWorthHistory(ends, today, currency, options)

    /** [accountIds]' balances from [balances] added up in the budget's currency at the rate on [onOrBefore]. */
    fun accountsTotal(
        book: CountingBook,
        balances: CountedBalances,
        accountIds: Collection<String>,
        onOrBefore: String,
        currency: CountingCurrency,
    ): CountedMoney =
        currency.total(
            accountIds.mapNotNull { id -> book.accounts[id]?.let { (balances.byAccount[id] ?: 0L) to it.currency } },
            onOrBefore,
        )
}

/** Each account's balance in its own currency, and the on-budget and net worth totals in the budget's currency. */
data class CountedBalances(
    val byAccount: Map<String, Long>,
    val onBudget: CountedMoney,
    val netWorth: CountedMoney,
)
