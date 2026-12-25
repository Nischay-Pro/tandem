package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.counting.CountedCategory
import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.ReportedRow
import app.tandemforactual.data.database.SearchableBudgetTransaction

/** A row of a report before it's added up: a group id, or one of Actual's own rows, with a by-tag row's tag names. */
internal data class ReportSlot(
    val key: String?,
    val special: ReportSpecialRow? = null,
    val tags: List<String> = emptyList(),
)

/** One transaction or budget amount in a report: its row, its (period) date, its amount in the budget's currency and whether it's a deposit. */
internal data class ReportEntry(
    val slot: ReportSlot,
    val date: String,
    val amountMinor: Long,
    val deposit: Boolean,
)

/**
 * Actual's custom report rules for which rows show and where each lands: the show options drop hidden categories,
 * off-budget accounts and uncategorized rows; by category, a categorized row in an on-budget account counts in its
 * category, and the rest under "Off budget", "Transfers" or "Uncategorized"; by tag, in the bucket its notes name.
 */
internal class ReportRowRules(
    private val report: CustomReport,
    private val book: CountingBook,
    private val release: ActualRelease,
    extras: ReportExtras,
) {
    private val options = report.options
    private val tags = ReportTagBuckets(extras.tags, report.tagIds)
    private val budgets = extras.budgets

    /**
     * The categories a category filter limits the rows to. With "any", another filter can match money in any category,
     * so Actual lets every category show.
     */
    private val categoryFilter =
        report.categoryIds.takeUnless { report.matchAny && (report.accountIds.isNotEmpty() || report.payeeIds.isNotEmpty()) }.orEmpty()

    fun entry(
        row: ReportedRow,
        tx: SearchableBudgetTransaction,
        date: String,
    ): ReportEntry? {
        if (row.transaction.amountMinor == 0L || !shows(row)) return null
        return slotOf(row, tx)?.let { ReportEntry(it, date, row.amountMinor, row.transaction.amountMinor > 0) }
    }

    /**
     * Actual's budgeted amounts for "Budgeted": each expense category's amount in every month from [from]'s to [to]'s,
     * on the month's first day, leaving out categories the filter or hidden option drops.
     */
    fun budgetEntries(
        from: String,
        to: String,
    ): List<ReportEntry> {
        val months =
            generateSequence(IsoText.month(from)) { SpendingInsights.shiftMonth(it, 1) }.takeWhile { it <= IsoText.month(to) }.toList()
        val categories =
            book.categories.values.filter {
                !it.income && (report.categoryIds.isEmpty() || it.id in report.categoryIds) &&
                    (options.showHiddenCategories || !it.hidden)
            }
        return months.flatMap { month ->
            categories.mapNotNull { category ->
                val amount = budgets.budgeted[month]?.get(category.id) ?: 0L
                val slot = categorySlot(category)?.takeIf { amount != 0L }
                slot?.let { ReportEntry(it, "$month-01", amount, amount > 0) }
            }
        }
    }

    private fun shows(row: ReportedRow): Boolean =
        (options.showHiddenCategories || row.category?.hidden != true) &&
            (options.showOffBudget || !row.offBudget) &&
            (options.showUncategorized || row.category != null || row.offBudget)

    private val byGroup = report.grouping == ReportGrouping.GROUP || report.grouping == ReportGrouping.CATEGORY_GROUP

    private fun categorySlot(category: CountedCategory): ReportSlot? =
        if (byGroup) category.groupId?.let(::ReportSlot) else ReportSlot(category.id)

    private fun slotOf(
        row: ReportedRow,
        tx: SearchableBudgetTransaction,
    ): ReportSlot? {
        val budgeted = row.category?.takeUnless { row.offBudget }
        return when (report.grouping) {
            ReportGrouping.CATEGORY, ReportGrouping.INTERVAL -> {
                when {
                    budgeted != null -> ReportSlot(budgeted.id)
                    row.offBudget -> ReportSlot(null, ReportSpecialRow.OFF_BUDGET)
                    row.transfer -> ReportSlot(null, ReportSpecialRow.TRANSFERS)
                    else -> ReportSlot(null, ReportSpecialRow.UNCATEGORIZED)
                }
            }

            ReportGrouping.GROUP, ReportGrouping.CATEGORY_GROUP -> {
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

            ReportGrouping.TAG -> {
                tags.slotOf(tx.notes)
            }
        }
    }

    /**
     * Every row the report can show, in Actual's order: the budget's, then by tag the buckets of [slots], the rows that
     * had entries, in the order Actual meets them. From Actual 26.12 a category or group report lists only the
     * categories and own rows its options and category filter allow; before, it listed them all, empty or not.
     */
    fun items(slots: Collection<ReportSlot>): List<ReportSlot> =
        when (report.grouping) {
            ReportGrouping.CATEGORY, ReportGrouping.INTERVAL -> {
                eligible().map { ReportSlot(it.id) } +
                    specials().map { ReportSlot(null, it) }
            }

            ReportGrouping.GROUP, ReportGrouping.CATEGORY_GROUP -> {
                groups()
            }

            ReportGrouping.PAYEE -> {
                book.payeeIds.map(::ReportSlot)
            }

            ReportGrouping.ACCOUNT -> {
                book.accounts.keys.map(::ReportSlot)
            }

            ReportGrouping.TAG -> {
                (tags.everyTag().takeIf { options.showEmpty }.orEmpty() + slots).distinct()
            }
        }

    private fun eligible(): List<CountedCategory> {
        val all =
            book.categories.values
                .toList()
                .inOrder(budgets.categoryOrder) { it.id }
        if (!release.reportRowsFollowOptions) return all
        return all.filter { (options.showHiddenCategories || !it.hidden) && (categoryFilter.isEmpty() || it.id in categoryFilter) }
    }

    private fun specials(): List<ReportSpecialRow> {
        val all = listOf(ReportSpecialRow.UNCATEGORIZED, ReportSpecialRow.OFF_BUDGET, ReportSpecialRow.TRANSFERS)
        if (!release.reportRowsFollowOptions) return all
        val uncategorized = categoryFilter.isEmpty()
        return all.filter {
            when (it) {
                ReportSpecialRow.OFF_BUDGET -> options.showOffBudget && (uncategorized || eligible().isNotEmpty())
                else -> options.showUncategorized && uncategorized
            }
        }
    }

    private fun groups(): List<ReportSlot> {
        val withRows = eligible().mapNotNullTo(HashSet()) { it.groupId }
        val groups = book.groupIds.inOrder(budgets.groupOrder) { it }.filter { !release.reportRowsFollowOptions || it in withRows }
        val own = listOf(ReportSlot(null, ReportSpecialRow.UNCATEGORIZED_AND_OFF_BUDGET)).takeIf { specials().isNotEmpty() }
        return groups.map(::ReportSlot) + own.orEmpty()
    }
}
