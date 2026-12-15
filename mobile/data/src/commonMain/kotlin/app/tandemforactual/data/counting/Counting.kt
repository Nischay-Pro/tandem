package app.tandemforactual.data.counting

/**
 * The one place totals are counted, by Actual's rules.
 *
 * Spending follows Actual's budget sheet: categorized rows in on-budget accounts, refunds netted in their category,
 * hidden categories and categorized transfers to off-budget accounts included. Uncategorized outflows are reported apart,
 * never as spending. Income is income categories (their own flag or an income group) plus uncategorized deposits, never
 * Starting Balances. Transfers between on-budget accounts never count, and a split counts by its lines, not its parent.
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
        val tally = FlowTally(book, MoneyTally(currency))
        book.transactions
            .filter { book.isFlow(it, window) }
            .forEach { tx -> flowKind(tx, tx.categoryId?.let(book.categories::get), options)?.let { tally.add(tx, it) } }
        return tally.flows(window)
    }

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
}

/** Each account's balance in its own currency, and the on-budget and net worth totals in the budget's currency. */
data class CountedBalances(
    val byAccount: Map<String, Long>,
    val onBudget: CountedMoney,
    val netWorth: CountedMoney,
)
