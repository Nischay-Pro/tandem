package app.tandemforactual.data.counting

/** How each row of the book counts, by id, whatever its currency; rows that count nowhere are left out. */
fun CountingBook.flowKinds(options: CountingOptions): Map<String, FlowKind> =
    transactions
        .filter { isFlow(it, ALL_DAYS) }
        .mapNotNull { tx -> flowKind(tx, tx.categoryId?.let(categories::get), options)?.let { tx.id to it } }
        .toMap()

/** The earliest day a row that could count falls on, or null when the book has none. */
fun CountingBook.firstFlowDate(): String? = transactions.filter { isFlow(it, ALL_DAYS) }.minOfOrNull { it.date }

/** [Counting.rows] on any day for only the transactions [ids] names, so the amounts left out for want of a rate are theirs alone. */
fun CountingBook.rowsOf(
    ids: Set<String>,
    currency: CountingCurrency,
    options: CountingOptions,
): CountedRows = Counting.rows(copy(transactions = transactions.filter { it.id in ids }), ALL_DAYS, currency, options)

/** The uncategorized outflows among these rows: never spending, but counted so the person can be told about them. */
fun CountedRows.uncategorizedOutflow(): UncategorizedOutflow {
    val out = rows.filter { it.kind == FlowKind.UNCATEGORIZED_OUT }
    return UncategorizedOutflow(out.size, -out.sumOf { it.amountMinor })
}
