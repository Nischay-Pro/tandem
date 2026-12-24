package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.counting.ReportedRow
import app.tandemforactual.data.counting.reportRows
import app.tandemforactual.data.database.SearchableBudgetTransaction

/** Runs a report as it ran before its entries were added up as they arrived, to check the new run against. */
internal fun oldRun(
    report: CustomReport,
    transactions: List<SearchableBudgetTransaction>,
    book: CountingBook,
    currency: CountingCurrency,
    today: String,
    release: ActualRelease,
    extras: ReportExtras,
): CustomReportResult {
    val days = transactions.mapNotNull { tx -> tx.recordDate?.takeIf { it.length >= IsoText.DATE_LENGTH }?.let(IsoText::date) }
    val (from, to) = report.dates(today, days.minOrNull(), days.maxOrNull(), extras.weekStart)
    val counted = report.countedDates(from to to)
    val candidates = transactions.mapNotNull { tx -> oldReportDate(report, tx, counted)?.let { tx.recordId to (tx to it) } }.toMap()
    val reported = if (report.balanceType == ReportBalance.BUDGETED) null else book.reportRows(candidates.keys, currency)
    val ordered = reported?.rows?.sortedWith(oldQueryOrder(candidates.keys.withIndex().associate { it.value to it.index }))

    fun tally(shape: CustomReport): OldReportTally {
        val rules = ReportRowRules(shape, book, release, extras)
        val entries =
            ordered?.mapNotNull { row ->
                val (tx, date) = candidates.getValue(row.transaction.id)
                rules.entry(row, tx, date)
            } ?: rules.budgetEntries(from, to)
        return OldReportTally(shape, from to to, rules.items(entries.map { it.slot }), entries, extras.weekStart)
    }
    val groups =
        if (report.grouping == ReportGrouping.CATEGORY || report.grouping == ReportGrouping.CATEGORY_GROUP) {
            oldReportGroups(tally(report.copy(grouping = ReportGrouping.GROUP)), tally(report.copy(grouping = ReportGrouping.CATEGORY))) {
                book.categories[it]?.groupId
            }
        } else {
            null
        }
    return tally(report).result(reported?.unconverted.orEmpty()).copy(
        groups = groups,
        hidden = oldReportHidden(report.options, book),
        tagScope = if (report.grouping == ReportGrouping.TAG) ReportTagBuckets(extras.tags, report.tagIds).names else emptyList(),
    )
}

private fun oldReportHidden(
    options: ReportOptions,
    book: CountingBook,
) = ReportHidden(
    if (options.showHiddenCategories) {
        emptyList()
    } else {
        book.categories.values
            .filter { it.ownHidden }
            .map { it.id }
    },
    if (options.showOffBudget) {
        emptyList()
    } else {
        book.accounts.values
            .filter { it.offBudget }
            .map { it.id }
    },
)

private fun oldQueryOrder(position: Map<String, Int>): Comparator<ReportedRow> =
    compareBy<ReportedRow> { it.transaction.amountMinor < 0 }
        .thenByDescending { it.transaction.date }
        .thenBy { it.transaction.startingBalance }
        .thenBy { position[it.transaction.id] }

private fun oldReportDate(
    report: CustomReport,
    tx: SearchableBudgetTransaction,
    dates: ClosedRange<String>,
): String? {
    val date = tx.recordDate?.takeIf { it.length >= IsoText.DATE_LENGTH }?.let(IsoText::date) ?: return null
    val filters =
        listOf(report.accountIds to tx.accountId, report.categoryIds to tx.categoryId, report.payeeIds to tx.payeeId)
            .filter { it.first.isNotEmpty() }
            .map { (ids, id) -> id in ids }
    val matched = filters.isEmpty() || if (report.matchAny) filters.any { it } else filters.all { it }
    return date.takeIf { date in dates && matched }
}
