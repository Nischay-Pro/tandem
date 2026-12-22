package app.tandemforactual.data.counting

/**
 * What the accounts that count in net worth held at the end of [through], in the budget's currency, as Actual's net
 * worth report splits it: each account with money in it is an asset, each one owing money a debt, kept positive.
 */
data class CountedNetWorth(
    val through: String,
    val assets: CountedMoney,
    val debts: CountedMoney,
) {
    val netMinor: Long get() = assets.totalMinor - debts.totalMinor

    /** The currencies left out of both sides for want of a rate. */
    val missingRates: Set<String> get() = assets.unconverted.keys + debts.unconverted.keys
}

/** Each day in [ends], oldest first, walking the rows once in date order. */
internal fun CountingBook.netWorthHistory(
    ends: List<String>,
    today: String,
    currency: CountingCurrency,
    options: CountingOptions,
): List<CountedNetWorth> {
    val rows = transactions.filter { !it.isParent && it.accountId in accounts }.sortedBy { it.date }
    val running = HashMap<String, Long>()
    var next = 0
    return ends.distinct().sorted().map { through ->
        while (next < rows.size && rows[next].date <= through) {
            val row = rows[next++]
            val id = row.accountId.orEmpty()
            running[id] = (running[id] ?: 0L) + row.amountMinor
        }
        netWorthOf(running, through, today, currency, options)
    }
}

/** What the counted accounts hold and owe with [balances] by account, at [through]'s rates; [today] as for balances. */
internal fun CountingBook.netWorthOf(
    balances: Map<String, Long>,
    through: String,
    today: String,
    currency: CountingCurrency,
    options: CountingOptions,
): CountedNetWorth {
    val assets = MoneyTally(currency)
    val debts = MoneyTally(currency)
    accounts.values
        .filter { (through < today || !it.closed) && options.inNetWorth(it.accountClass) }
        .forEach { account ->
            val balance = balances[account.id] ?: 0L
            if (balance > 0L) assets.add(balance, account.currency, through)
            if (balance < 0L) debts.add(-balance, account.currency, through)
        }
    return CountedNetWorth(through, assets.money(), debts.money())
}
