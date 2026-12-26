package app.tandemforactual.ui.feature.insights

import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.data.counting.CountedRow
import app.tandemforactual.data.counting.Counting
import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.counting.FlowKind
import app.tandemforactual.ui.core.format.daysInMonth
import app.tandemforactual.ui.core.format.previousIsoDate
import app.tandemforactual.ui.core.format.transactionIsoDate
import app.tandemforactual.ui.core.state.AppCounting
import app.tandemforactual.ui.core.state.RecordNames
import kotlin.math.roundToInt

/** One month in the annual review, counted using Tandem's Actual-compatible report rules. */
internal data class YearReviewMonth(
    val month: Int,
    val spendingMinor: Long,
)

/** A category's net spending in the selected year. */
internal data class YearReviewCategory(
    val id: String,
    val name: String,
    val spendingMinor: Long,
)

/** A payee's outgoing spending in the selected year, excluding transfers and net of refunds. */
internal data class YearReviewPayee(
    val id: String,
    val name: String,
    val spendingMinor: Long,
)

/** A purchase and the day with the most outgoing purchase activity. */
internal data class YearReviewPurchase(
    val payee: String,
    val category: String,
    val date: String,
    val amountMinor: Long,
)

internal data class YearReviewBusiestDay(
    val date: String,
    val amountMinor: Long,
    val purchaseCount: Int,
)

/** A Tandem account class's signed ledger movement during the selected year. */
internal data class YearReviewAccountClassChange(
    val accountClass: AccountClass,
    val changeMinor: Long,
)

internal data class YearReviewComparison(
    val spendingMinor: Long,
)

private data class PreviousYearData(
    val comparison: YearReviewComparison?,
    val missingRateCurrencies: Set<String>,
)

/** The annual totals used by the local Year in review screen. */
internal data class YearReviewFigures(
    val year: Int,
    val throughDate: String,
    val incomeMinor: Long,
    val spendingMinor: Long,
    val purchaseCount: Int,
    val months: List<YearReviewMonth>,
    val categories: List<YearReviewCategory>,
    val payees: List<YearReviewPayee>,
    val biggestPurchase: YearReviewPurchase?,
    val busiestDay: YearReviewBusiestDay?,
    val previousYear: YearReviewComparison?,
    val netWorthChangeMinor: Long?,
    val accountClassChanges: List<YearReviewAccountClassChange>,
    val missingRateCurrencies: Set<String>,
) {
    val netAfterSpendingMinor: Long get() = incomeMinor - spendingMinor

    val savingsRatePercent: Int?
        get() = if (incomeMinor > 0L) ((netAfterSpendingMinor * 100.0) / incomeMinor).roundToInt() else null

    val hasCountedActivity: Boolean
        get() {
            val hasNetWorthMovement = netWorthChangeMinor?.let { it != 0L } == true
            return incomeMinor != 0L || spendingMinor != 0L || purchaseCount != 0 || hasNetWorthMovement ||
                accountClassChanges.any { it.changeMinor != 0L }
        }
}

/** Builds one year of figures from the same local counting used by Reports and Insights. */
internal fun AppCounting.yearReviewFigures(
    year: Int,
    today: String,
    names: RecordNames,
): YearReviewFigures {
    val yearText = year.toString().padStart(4, '0')
    val end = yearWindow(year, today)
    val window = CountingWindow("$yearText-01-01", end, soFar = yearText == today.take(4) && end < "$yearText-12-31")
    val counted = rows(window)
    val totals = aggregateYearRows(counted.rows, names)
    val yearFlows = flows(window)
    val previousYear = previousYearData(year, today)
    val openingDate = previousIsoDate("$yearText-01-01") ?: "$yearText-01-01"
    val netWorth = Counting.netWorthHistory(book, listOf(openingDate, end), today, currency, options)
    val netWorthChange =
        netWorth
            .takeIf { it.size >= 2 && it.all { point -> point.missingRates.isEmpty() } }
            ?.let { it.last().netMinor - it.first().netMinor }

    return YearReviewFigures(
        year = year,
        throughDate = end,
        incomeMinor = yearFlows.incomeMinor,
        spendingMinor = yearFlows.spendingMinor,
        purchaseCount = totals.purchaseCount,
        months = totals.monthSpending.mapIndexed { index, amount -> YearReviewMonth(index + 1, amount) },
        categories = yearCategories(yearFlows.spendingByCategory, names),
        payees = totals.payees(names),
        biggestPurchase = totals.biggestPurchase,
        busiestDay = totals.busiestDay(),
        previousYear = previousYear?.comparison,
        netWorthChangeMinor = netWorthChange,
        accountClassChanges = accountClassChanges(openingDate, end, today),
        missingRateCurrencies =
            counted.unconverted.keys +
                netWorth.flatMap { it.missingRates } +
                (previousYear?.missingRateCurrencies ?: emptySet()),
    )
}

private class YearReviewRowTotals(
    private val names: RecordNames,
) {
    val monthSpending = LongArray(MONTHS_IN_YEAR)
    private val payeeSpending = mutableMapOf<String, Long>()
    private val spendingByDay = mutableMapOf<String, Pair<Long, Int>>()
    var purchaseCount = 0
        private set
    var biggestPurchase: YearReviewPurchase? = null
        private set
    private val purchaseOrder = compareByDescending<YearReviewPurchase> { it.amountMinor }.thenBy { it.date }

    fun add(row: CountedRow) {
        val month =
            row.transaction.date
                .substring(5, 7)
                .toIntOrNull()
                ?.minus(1) ?: return
        if (month !in monthSpending.indices || row.kind != FlowKind.SPENDING) return
        monthSpending[month] -= row.amountMinor
        if (row.transaction.transferAccountId != null) return
        row.transaction.payeeId?.let { id -> payeeSpending[id] = (payeeSpending[id] ?: 0L) - row.amountMinor }
        val day = row.transaction.date
        val current = spendingByDay[day] ?: (0L to 0)
        spendingByDay[day] = (current.first - row.amountMinor) to (current.second + if (row.amountMinor < 0L) 1 else 0)
        if (row.amountMinor < 0L) addPurchase(row, day)
    }

    fun payees(names: RecordNames): List<YearReviewPayee> =
        payeeSpending
            .filterValues { it > 0L }
            .map { (id, amount) -> YearReviewPayee(id, names.payees[id] ?: names.fallbacks.deletedPayee, amount) }
            .sortedWith(compareByDescending<YearReviewPayee> { it.spendingMinor }.thenBy { it.name.lowercase() })
            .take(TOP_YEAR_REVIEW_ROWS)

    fun busiestDay(): YearReviewBusiestDay? =
        spendingByDay
            .entries
            .filter { it.value.second > 0 && it.value.first > 0L }
            .maxWithOrNull(compareBy<Map.Entry<String, Pair<Long, Int>>> { it.value.first }.thenByDescending { it.key })
            ?.let { (date, activity) -> YearReviewBusiestDay(date, activity.first, activity.second) }

    private fun addPurchase(
        row: CountedRow,
        day: String,
    ) {
        val amount = -row.amountMinor
        purchaseCount++
        val candidate =
            YearReviewPurchase(
                row.transaction.payeeId?.let(names.payees::get) ?: names.fallbacks.noPayee,
                names.category(row.transaction.categoryId),
                day,
                amount,
            )
        val previous = biggestPurchase
        if (previous == null || purchaseOrder.compare(candidate, previous) < 0) {
            biggestPurchase = candidate
        }
    }
}

private fun aggregateYearRows(
    rows: List<CountedRow>,
    names: RecordNames,
): YearReviewRowTotals {
    val totals = YearReviewRowTotals(names)
    rows.forEach(totals::add)
    return totals
}

private fun yearCategories(
    spendingByCategory: Map<String, Long>,
    names: RecordNames,
): List<YearReviewCategory> =
    spendingByCategory
        .filterValues { it > 0L }
        .map { (id, amount) -> YearReviewCategory(id, names.category(id), amount) }
        .sortedWith(compareByDescending<YearReviewCategory> { it.spendingMinor }.thenBy { it.name.lowercase() })
        .take(TOP_YEAR_REVIEW_ROWS)

private fun AppCounting.previousYearData(
    year: Int,
    today: String,
): PreviousYearData? {
    if (year <= 1) return null
    val previousYear = year - 1
    val previousText = previousYear.toString().padStart(4, '0')
    val previousEnd = if (year == today.take(4).toIntOrNull()) sameDateInPreviousYear(year, today) else "$previousText-12-31"
    val previousRows = rows(CountingWindow("$previousText-01-01", previousEnd, soFar = previousEnd < "$previousText-12-31"))
    val comparison =
        if (rowsContainReportActivity(previousRows.rows)) {
            YearReviewComparison(previousRows.rows.filter { it.kind == FlowKind.SPENDING }.sumOf { -it.amountMinor })
        } else {
            null
        }
    return PreviousYearData(
        comparison,
        previousRows.unconverted.keys,
    )
}

private fun AppCounting.accountClassChanges(
    openingDate: String,
    endDate: String,
    today: String,
): List<YearReviewAccountClassChange> {
    val openingBalances = Counting.balancesThrough(book, openingDate, today, currency, options)
    val closingBalances = Counting.balancesThrough(book, endDate, today, currency, options)
    return listOf(AccountClass.INVESTMENT, AccountClass.RETIREMENT, AccountClass.CRYPTO, AccountClass.DEBT)
        .mapNotNull { accountClass ->
            if (!isCountedInNetWorth(accountClass)) return@mapNotNull null
            val classAccounts = book.accounts.values.filter { it.accountClass == accountClass }
            val openingIds = classAccounts.filter { openingDate < today || !it.closed }.map { it.id }
            val closingIds = classAccounts.filter { endDate < today || !it.closed }.map { it.id }
            if (openingIds.isEmpty() || closingIds.isEmpty()) return@mapNotNull null
            val opening = Counting.accountsTotal(book, openingBalances, openingIds, openingDate, currency)
            val closing = Counting.accountsTotal(book, closingBalances, closingIds, endDate, currency)
            if (!opening.complete || !closing.complete) {
                null
            } else {
                YearReviewAccountClassChange(accountClass, closing.totalMinor - opening.totalMinor)
            }
        }
}

private fun AppCounting.isCountedInNetWorth(accountClass: AccountClass): Boolean =
    when (accountClass) {
        AccountClass.EVERYDAY -> true
        AccountClass.INVESTMENT -> options.investmentsInNetWorth
        AccountClass.RETIREMENT -> options.retirementInNetWorth
        AccountClass.CRYPTO -> options.cryptoInNetWorth
        AccountClass.DEBT -> options.debtsInNetWorth
    }

private fun rowsContainReportActivity(rows: List<CountedRow>): Boolean = rows.any { it.kind != FlowKind.UNCATEGORIZED_OUT }

private fun yearWindow(
    year: Int,
    today: String,
): String {
    val yearText = year.toString().padStart(ISO_YEAR_WIDTH, '0')
    val yearEnd = "$yearText-12-31"
    return if (yearText == today.take(ISO_YEAR_WIDTH)) minOf(today, yearEnd) else yearEnd
}

private const val ISO_YEAR_WIDTH = 4

/** The matching date last year, clamped for dates such as February 29. */
private fun sameDateInPreviousYear(
    year: Int,
    today: String,
): String {
    val previousYear = year - 1
    val month = today.substring(5, 7).toIntOrNull()?.coerceIn(1, 12) ?: 1
    val day = today.substring(8, 10).toIntOrNull()?.coerceIn(1, 31) ?: 1
    return transactionIsoDate(previousYear, month, minOf(day, daysInMonth(previousYear, month)))
}

private const val MONTHS_IN_YEAR = 12
private const val TOP_YEAR_REVIEW_ROWS = 5
