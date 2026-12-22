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
 * Balances and net worth count every row whatever its date, as Actual's account list does; balances through a past day
 * count rows up to it, and closed accounts count for past days but not for today's totals.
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

    /**
     * Each account's balance as Actual's account list shows it: every row counts, whatever its date, so a payment dated
     * next week already comes off. Closed accounts are left out of the totals, and rates are [today]'s.
     */
    fun balances(
        book: CountingBook,
        today: String,
        currency: CountingCurrency,
        options: CountingOptions,
    ): CountedBalances = tally(book, null, today, currency, options)

    /** Balances at the end of [through]; [today] decides whether closed accounts still count. */
    fun balancesThrough(
        book: CountingBook,
        through: String,
        today: String,
        currency: CountingCurrency,
        options: CountingOptions,
    ): CountedBalances = tally(book, through, today, currency, options)

    /** Net worth as [balances] counts it, every row whatever its date, split into assets and debts. */
    fun netWorth(
        book: CountingBook,
        today: String,
        currency: CountingCurrency,
        options: CountingOptions,
    ): CountedNetWorth = book.netWorthOf(book.accountSums(null), today, today, currency, options)

    /**
     * Where Actual's forecast starts: the on-budget money at the end of [today], and each later on-budget row on its
     * own date, in the budget's currency at [today]'s rate; later rows without a rate are left out.
     */
    fun forecastStart(
        book: CountingBook,
        today: String,
        currency: CountingCurrency,
        options: CountingOptions,
    ): CountedForecastStart {
        val posted =
            book.transactions
                .filter { !it.isParent && it.date > today }
                .mapNotNull { tx ->
                    val account = tx.accountId?.let(book.accounts::get)?.takeIf { !it.offBudget && !it.closed }
                    account?.let { currency.convert(tx.amountMinor, it.currency, today) }?.let { tx.date to it }
                }
        return CountedForecastStart(balancesThrough(book, today, today, currency, options).onBudget, posted)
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

    private fun tally(
        book: CountingBook,
        through: String?,
        today: String,
        currency: CountingCurrency,
        options: CountingOptions,
    ): CountedBalances {
        val day = through ?: today
        val sums = book.accountSums(through)
        val byAccount = book.accounts.keys.associateWith { sums[it] ?: 0L }
        val counted = book.accounts.values.filter { day < today || !it.closed }

        fun total(accounts: List<CountedAccount>) = currency.total(accounts.map { byAccount.getValue(it.id) to it.currency }, day)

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

/** The on-budget money a forecast starts from and the later-dated rows it adds on their days, as (date, amount). */
data class CountedForecastStart(
    val balance: CountedMoney,
    val posted: List<Pair<String, Long>>,
)

/** Each account's rows added up, through [through] or across every date when it is null; split parents are left out. */
internal fun CountingBook.accountSums(through: String?): Map<String, Long> =
    transactions
        .filter { !it.isParent && (through == null || it.date <= through) }
        .mapNotNull { tx -> tx.accountId?.let { it to tx.amountMinor } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, amounts) -> amounts.sum() }
