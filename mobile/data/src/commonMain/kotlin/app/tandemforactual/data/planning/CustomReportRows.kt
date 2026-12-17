package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.counting.CountedCategory
import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.ReportedRow
import app.tandemforactual.data.database.SearchableBudgetTransaction

/** A row of a report before it's added up: a group id, or one of Actual's own rows. */
internal data class ReportSlot(
    val key: String?,
    val special: ReportSpecialRow? = null,
)

/** One transaction in a report: its row, its (period) date, its amount in the budget's currency and whether it's a deposit. */
internal data class ReportEntry(
    val slot: ReportSlot,
    val date: String,
    val amountMinor: Long,
    val deposit: Boolean,
)

/**
 * Actual's custom report rules for which rows show and where each lands: the show options drop hidden categories (and
 * every row with no category), off-budget accounts and uncategorized rows; by category, a categorized row in an
 * on-budget account counts in its category, and the rest under "Off budget", "Transfers" or "Uncategorized".
 */
internal class ReportRowRules(
    private val report: CustomReport,
    private val book: CountingBook,
    private val release: ActualRelease,
) {
    private val options = report.options

    fun entry(
        row: ReportedRow,
        tx: SearchableBudgetTransaction,
        date: String,
    ): ReportEntry? {
        if (row.transaction.amountMinor == 0L || !shows(row)) return null
        return slotOf(row, tx)?.let { ReportEntry(it, date, row.amountMinor, row.transaction.amountMinor > 0) }
    }

    private fun shows(row: ReportedRow): Boolean =
        (options.showHiddenCategories || row.category?.hidden == false) &&
            (options.showOffBudget || !row.offBudget) &&
            (options.showUncategorized || row.category != null || row.offBudget)

    private fun slotOf(
        row: ReportedRow,
        tx: SearchableBudgetTransaction,
    ): ReportSlot? {
        val budgeted = row.category?.takeUnless { row.offBudget }
        return when (report.grouping) {
            ReportGrouping.CATEGORY -> {
                when {
                    budgeted != null -> ReportSlot(budgeted.id)
                    row.offBudget -> ReportSlot(null, ReportSpecialRow.OFF_BUDGET)
                    row.transfer -> ReportSlot(null, ReportSpecialRow.TRANSFERS)
                    else -> ReportSlot(null, ReportSpecialRow.UNCATEGORIZED)
                }
            }

            ReportGrouping.GROUP -> {
                when (budgeted) {
                    null -> ReportSlot(null, ReportSpecialRow.UNCATEGORIZED_AND_OFF_BUDGET)
                    else -> budgeted.groupId?.let(::ReportSlot)
                }
            }

            ReportGrouping.PAYEE -> {
                tx.payeeId?.let(::ReportSlot)
            }

            ReportGrouping.ACCOUNT -> {
                tx.accountId?.let(::ReportSlot)
            }
        }
    }

    /**
     * Every row the report can show, in Actual's order. From Actual 26.12 a category or group report lists only the
     * categories and own rows its options and category filter allow; before, it listed them all, empty or not.
     */
    fun items(): List<ReportSlot> =
        when (report.grouping) {
            ReportGrouping.CATEGORY -> eligible().map { ReportSlot(it.id) } + specials().map { ReportSlot(null, it) }
            ReportGrouping.GROUP -> groups()
            ReportGrouping.PAYEE -> book.payeeIds.map(::ReportSlot)
            ReportGrouping.ACCOUNT -> book.accounts.keys.map(::ReportSlot)
        }

    private fun eligible(): List<CountedCategory> {
        val all = book.categories.values.toList()
        if (!release.reportRowsFollowOptions) return all
        return all.filter { (options.showHiddenCategories || !it.hidden) && (report.categoryIds.isEmpty() || it.id in report.categoryIds) }
    }

    private fun specials(): List<ReportSpecialRow> {
        val all = listOf(ReportSpecialRow.UNCATEGORIZED, ReportSpecialRow.OFF_BUDGET, ReportSpecialRow.TRANSFERS)
        if (!release.reportRowsFollowOptions) return all
        val uncategorized = report.categoryIds.isEmpty()
        return all.filter {
            when (it) {
                ReportSpecialRow.OFF_BUDGET -> options.showOffBudget && (uncategorized || eligible().isNotEmpty())
                else -> options.showUncategorized && uncategorized
            }
        }
    }

    private fun groups(): List<ReportSlot> {
        val withRows = eligible().mapNotNullTo(HashSet()) { it.groupId }
        val groups = book.groupIds.filter { !release.reportRowsFollowOptions || it in withRows }
        val own = listOf(ReportSlot(null, ReportSpecialRow.UNCATEGORIZED_AND_OFF_BUDGET)).takeIf { specials().isNotEmpty() }
        return groups.map(::ReportSlot) + own.orEmpty()
    }
}

/** Adds a report's entries up into its rows and totals as Actual's custom report spreadsheet does. */
internal class ReportTally(
    private val report: CustomReport,
    private val from: String,
    private val to: String,
    items: List<ReportSlot>,
    entries: List<ReportEntry>,
) {
    private val balance = report.balanceType
    private val bySlot = entries.groupBy { it.slot }
    private val items = items.distinct()
    private val counted = this.items.flatMap { bySlot[it].orEmpty() }
    private val intervals = ReportIntervals.between(report.interval, from, to)
    private val months =
        generateSequence(IsoText.month(from)) { SpendingInsights.shiftMonth(it, 1) }
            .takeWhile { it <= IsoText.month(to) }
            .take(MAX_MONTHS)
            .toList()

    fun result(unconverted: Map<String, Long>): CustomReportResult {
        val rows =
            items
                .mapNotNull { row(it, bySlot[it].orEmpty()) }
                .sortedWith(if (balance.paymentSide) compareBy { it.totalMinor } else compareByDescending { it.totalMinor })
        val byMonth = counted.groupBy { IsoText.month(it.date) }
        val bucketed =
            if (report.interval == ReportInterval.NONE) {
                months.map { figure(byMonth[it].orEmpty()) }
            } else {
                perInterval(counted)
            }
        return CustomReportResult(
            from,
            to,
            rows,
            months.map { it to figure(byMonth[it].orEmpty()) },
            if (balance.linear) figure(counted) else bucketed.sum(),
            rows.sumOf { it.count },
            intervals,
            perInterval(counted),
            unconverted,
        )
    }

    private fun row(
        slot: ReportSlot,
        list: List<ReportEntry>,
    ): ReportRow? {
        val assets = list.filter { it.deposit }.sumOf { it.amountMinor }
        val debts = list.filterNot { it.deposit }.sumOf { it.amountMinor }
        val total = balance.figure(assets, debts)
        val shown = if (balance == ReportBalance.NET) assets != 0L || debts != 0L else total != 0L
        if (!shown && !report.options.showEmpty) return null
        val count = list.count { balance.counts(it.deposit) }
        return ReportRow(slot.key, total, count, perInterval(list), slot.special)
    }

    private fun perInterval(list: List<ReportEntry>): List<Long> {
        val byKey = list.groupBy { ReportIntervals.keyOf(report.interval, it.date) }
        return intervals.map { figure(byKey[it].orEmpty()) }
    }

    private fun figure(list: List<ReportEntry>): Long =
        balance.figure(list.filter { it.deposit }.sumOf { it.amountMinor }, list.filterNot { it.deposit }.sumOf { it.amountMinor })

    private companion object {
        const val MAX_MONTHS = 240
    }
}

/** Payment and net payment are negative figures, listed from the largest payment, as Actual sorts them. */
private val ReportBalance.paymentSide: Boolean
    get() = this == ReportBalance.PAYMENT || this == ReportBalance.NET_PAYMENT

/** Whether a total is the sum of its parts; net payment and net deposit are added up interval by interval instead. */
private val ReportBalance.linear: Boolean
    get() = this != ReportBalance.NET_PAYMENT && this != ReportBalance.NET_DEPOSIT

private fun ReportBalance.figure(
    assets: Long,
    debts: Long,
): Long =
    when (this) {
        ReportBalance.PAYMENT -> debts
        ReportBalance.DEPOSIT -> assets
        ReportBalance.NET -> assets + debts
        ReportBalance.NET_PAYMENT -> minOf(assets + debts, 0L)
        ReportBalance.NET_DEPOSIT -> maxOf(assets + debts, 0L)
    }

private fun ReportBalance.counts(deposit: Boolean): Boolean =
    when (this) {
        ReportBalance.PAYMENT -> !deposit
        ReportBalance.DEPOSIT -> deposit
        else -> true
    }
