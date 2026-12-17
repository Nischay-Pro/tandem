package app.tandemforactual.data.counting

/** A row as Actual's custom reports read it: [amountMinor] in the budget's currency and its [category] when it still exists. */
data class ReportedRow(
    val transaction: CountedTransaction,
    val amountMinor: Long,
    val offBudget: Boolean,
    val category: CountedCategory?,
) {
    val transfer: Boolean get() = transaction.transferAccountId != null
}

/** The rows a report reads, and the amounts among them left out for want of a rate, by currency. */
data class ReportedRows(
    val rows: List<ReportedRow>,
    val unconverted: Map<String, Long>,
)

/**
 * The rows among [ids] as Actual's custom reports read transactions: every split line and plain row in on- and
 * off-budget accounts, transfers and starting balances included, each in the budget's currency at its day's rate.
 * Which of them show is the report's own choice, not the budget sheet's.
 */
fun CountingBook.reportRows(
    ids: Set<String>,
    currency: CountingCurrency,
): ReportedRows {
    val money = MoneyTally(currency)
    val rows =
        transactions
            .filter { !it.isParent && it.id in ids }
            .mapNotNull { tx ->
                money.add(tx.amountMinor, currencyOf(tx.accountId), tx.date)?.let {
                    ReportedRow(tx, it, !onBudget(tx.accountId), tx.categoryId?.let(categories::get))
                }
            }
    return ReportedRows(rows, money.unconverted.toMap())
}
