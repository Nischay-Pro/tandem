package app.tandemforactual.ui.feature.insights

import app.tandemforactual.data.counting.CountedRow
import app.tandemforactual.data.counting.Counting
import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.counting.FlowKind
import app.tandemforactual.ui.core.DAYS_PER_WEEK
import app.tandemforactual.ui.core.format.daysInMonth
import app.tandemforactual.ui.core.format.previousIsoDate
import app.tandemforactual.ui.core.format.transactionIsoDate
import app.tandemforactual.ui.core.importing.isoDayNumber
import app.tandemforactual.ui.core.state.AppCounting
import app.tandemforactual.ui.core.state.RecordNames

/** One month in the annual review, counted using Tandem's Actual-compatible report rules. */
internal data class YearReviewMonth(
    val month: Int,
    val spendingMinor: Long,
    val purchaseCount: Int,
    val incomeMinor: Long,
    val incomeEntryCount: Int,
)

/** A category's net spending in the selected year. */
internal data class YearReviewCategory(
    val id: String,
    val name: String,
    val spendingMinor: Long,
)

/** A category's count of positive-net purchases with a single unambiguous category. */
internal data class YearReviewCategoryPurchaseCount(
    val id: String,
    val name: String,
    val purchaseCount: Int,
)

/** A payee's outgoing spending in the selected year, excluding transfers and net of refunds. */
internal data class YearReviewPayee(
    val id: String,
    val name: String,
    val spendingMinor: Long,
    /** Where most of it went, for the colour it shares with that category. */
    val categoryId: String? = null,
)

/** A purchase and the day with the most outgoing purchase activity. */
internal data class YearReviewPurchase(
    val payee: String,
    val category: String,
    val date: String,
    val amountMinor: Long,
    val multipleCategories: Boolean,
    val multiplePayees: Boolean,
    /** The transaction's id, the parent's for a split one. */
    val id: String = "",
    /** Set apart from the year's regular bills. */
    val oneOff: Boolean = false,
)

internal data class YearReviewBusiestDay(
    val date: String,
    val amountMinor: Long,
    val purchaseCount: Int,
)

internal data class YearReviewDaySpending(
    val date: String,
    val amountMinor: Long,
)

internal data class YearReviewComparison(
    val spendingMinor: Long,
)

private data class PreviousYearData(
    val comparison: YearReviewComparison?,
    val missingRateCurrencies: Set<String>,
    val rows: List<CountedRow>,
)

/** The annual totals used by the local Year in review screen. */
internal data class YearReviewFigures(
    val year: Int,
    val throughDate: String,
    val incomeMinor: Long,
    val spendingMinor: Long,
    val purchaseCount: Int,
    val purchaseDayCount: Int,
    val months: List<YearReviewMonth>,
    val categories: List<YearReviewCategory>,
    val allCategorySpending: List<YearReviewCategory>,
    val categoryPurchaseCounts: List<YearReviewCategoryPurchaseCount>,
    val debtBalanceReductionMinor: Long?,
    val payees: List<YearReviewPayee>,
    /** Every purchase the review may name as the largest, in the order it offers them. */
    val largestPurchases: List<YearReviewPurchase>,
    val smallestPurchase: YearReviewPurchase?,
    val mostExpensiveDay: YearReviewDaySpending?,
    val leastExpensiveDay: YearReviewDaySpending?,
    /** Purchases on each day of the week, Monday first. */
    val weekdayPurchaseCounts: List<Int>,
    val busiestDay: YearReviewBusiestDay?,
    val previousYear: YearReviewComparison?,
    val netWorthChangeMinor: Long?,
    val accountClassChanges: List<YearReviewAccountClassChange>,
    val unconvertedTransactionCurrencies: Set<String>,
    val missingRateCurrencies: Set<String>,
    /** Null when a card's balance can't be converted. */
    val cardChange: YearReviewCardChange? = null,
    /** Over every credit card, however it is classed; null when a balance can't be told. */
    val cardDebtGrew: Boolean? = null,
    /** Spending against the budget, or null when the two can't be compared. */
    val budget: YearReviewBudgetPerformance? = null,
    val billsLeftOutOfPayees: Boolean = false,
    val habits: YearReviewHabits = YearReviewHabits(),
) {
    val netAfterSpendingMinor: Long get() = incomeMinor - spendingMinor

    val biggestPurchase: YearReviewPurchase? get() = largestPurchases.firstOrNull()

    val mostTransactionsWeekdayCount: Int get() = weekdayPurchaseCounts.maxOrNull() ?: 0

    /** ISO weekday number, with Monday = 1 and Sunday = 7; the earliest of those tied. */
    val mostTransactionsWeekday: Int?
        get() = mostTransactionsWeekdayCount.takeIf { it > 0 }?.let { weekdayPurchaseCounts.indexOf(it) + 1 }

    val hasCountedActivity: Boolean
        get() {
            val hasNetWorthMovement = netWorthChangeMinor?.let { it != 0L } == true
            return incomeMinor != 0L || spendingMinor != 0L || purchaseCount != 0 || hasNetWorthMovement ||
                accountClassChanges.any { it.changeMinor != 0L } || debtBalanceReductionMinor != null
        }
}

/** Builds one year of figures from the same local counting used by Reports and Insights. */
internal fun AppCounting.yearReviewFigures(
    year: Int,
    today: String,
    names: RecordNames,
    cardIds: Set<String> = emptySet(),
    scheduledIds: Set<String> = emptySet(),
    budgetedByMonth: Map<Int, Long> = emptyMap(),
    /** Purchases that name no place; every total still counts them. */
    hidden: Set<String> = emptySet(),
): YearReviewFigures {
    val yearText = year.toString().padStart(4, '0')
    val end = yearWindow(year, today)
    val window = CountingWindow("$yearText-01-01", end, soFar = yearText == today.take(4) && end < "$yearText-12-31")
    val counted = rows(window)
    val totals = aggregateYearRows(counted.rows, names)
    val previousYear = previousYearData(year, today)
    val earlier = aggregateYearRows(previousYear?.rows.orEmpty(), names).paidPurchases()
    val bills = yearReviewRegularBills(totals.paidPurchases(), scheduledIds, earlier)
    val places = yearReviewPlaces(totals.payees(names, hidden), totals.spentByPayee(bills - hidden), TOP_YEAR_REVIEW_ROWS)
    val yearFlows = flows(window)
    val openingDate = previousIsoDate("$yearText-01-01") ?: "$yearText-01-01"
    val balances = addedBalancesAsOpening(openingDate, end)
    val netWorth = Counting.netWorthHistory(balances.book, listOf(openingDate, end), today, currency, options)
    val cards = balances.cardChange(cardIds, openingDate, end, today)
    // Paying a loan down isn't owing less when the cards took on as much or more, or when they can't be told.
    val debtReduction =
        balances
            .debtBalanceReductionMinor(openingDate, end, today)
            ?.takeIf { cards != null && cards.owedChangeMinor < it }

    return YearReviewFigures(
        year = year,
        throughDate = end,
        incomeMinor = yearFlows.incomeMinor,
        spendingMinor = yearFlows.spendingMinor,
        purchaseCount = totals.purchaseCount,
        purchaseDayCount = totals.purchaseDayCount,
        months = totals.months(),
        categories = yearCategories(yearFlows.spendingByCategory, names).take(TOP_YEAR_REVIEW_ROWS),
        allCategorySpending = yearCategories(yearFlows.spendingByCategory, names),
        categoryPurchaseCounts = totals.categoryPurchaseCounts(),
        debtBalanceReductionMinor = debtReduction,
        payees = places.payees,
        largestPurchases = totals.largestPurchases(bills),
        habits = yearReviewHabits(totals.paidPurchases()),
        billsLeftOutOfPayees = places.billsLeftOut,
        smallestPurchase = totals.smallestPurchase,
        mostExpensiveDay = totals.mostExpensiveDay(),
        leastExpensiveDay = totals.leastExpensiveDay(),
        weekdayPurchaseCounts = totals.weekdayPurchaseCounts(),
        busiestDay = totals.busiestDay(),
        previousYear = previousYear?.comparison?.takeIf { counted.unconverted.isEmpty() },
        netWorthChangeMinor = netWorth.yearChange(),
        accountClassChanges = balances.accountClassChanges(openingDate, end, today),
        unconvertedTransactionCurrencies = counted.unconverted.keys,
        missingRateCurrencies =
            counted.unconverted.keys +
                netWorth.flatMap { it.missingRates } +
                (previousYear?.missingRateCurrencies ?: emptySet()),
        cardChange = cards,
        cardDebtGrew = balances.cardDebtGrew(cardIds, openingDate, end, today),
        // Budget months are calendar months, and a total with amounts left out would flatter the budget.
        budget =
            yearReviewBudgetPerformance(budgetedByMonth, totals.monthSpending.asList())
                ?.takeIf { monthStart.isCalendar && counted.unconverted.isEmpty() },
    )
}

private class YearReviewRowTotals(
    private val names: RecordNames,
) {
    val monthSpending = LongArray(MONTHS_IN_YEAR)
    val monthIncome = LongArray(MONTHS_IN_YEAR)
    private val incomeEntriesByMonth = Array(MONTHS_IN_YEAR) { mutableMapOf<String, Long>() }
    private val spendingByDay = mutableMapOf<String, MutableMap<String, Long>>()
    val purchases = mutableMapOf<String, PurchaseTotals>()
    val purchaseOrder = compareByDescending<YearReviewPurchase> { it.amountMinor }.thenBy { it.date }
    private val smallestPurchaseOrder =
        compareBy<YearReviewPurchase> { it.amountMinor }
            .thenBy { it.date }
            .thenBy { it.payee.lowercase() }
            .thenBy { it.category.lowercase() }

    val purchaseCount: Int get() = purchases.values.count { it.amountMinor > 0L }
    val purchaseDayCount: Int get() = spendingByDay.values.count { transactions -> transactions.values.any { it > 0L } }

    fun monthPurchaseCount(month: Int): Int =
        purchases.values.count { it.amountMinor > 0L && it.date.substring(startIndex = 5, endIndex = 7).toIntOrNull() == month }

    fun monthIncomeEntryCount(index: Int): Int = incomeEntriesByMonth[index].values.count { it > 0L }

    fun categoryPurchaseCounts(): List<YearReviewCategoryPurchaseCount> =
        purchases.values
            .asSequence()
            .filter { it.amountMinor > 0L && it.categoryIds.size == 1 && names.categories.containsKey(it.categoryIds.single()) }
            .groupingBy { it.categoryIds.single() }
            .eachCount()
            .map { (categoryId, count) -> YearReviewCategoryPurchaseCount(categoryId, names.category(categoryId), count) }
            .sortedWith(compareByDescending<YearReviewCategoryPurchaseCount> { it.purchaseCount }.thenBy { it.name.lowercase() })

    val smallestPurchase: YearReviewPurchase?
        get() =
            purchases.values
                .asSequence()
                .filter { it.amountMinor > 0L }
                .map(::purchase)
                .minWithOrNull(smallestPurchaseOrder)

    fun mostExpensiveDay(): YearReviewDaySpending? =
        spendingByDay
            .entries
            .mapNotNull { (date, transactions) ->
                val amount = transactions.values.sum()
                val purchaseCount = transactions.values.count { it > 0L }
                YearReviewDaySpending(date, amount).takeIf { purchaseCount > 0 && amount > 0L }
            }.maxWithOrNull(compareBy<YearReviewDaySpending> { it.amountMinor }.thenByDescending { it.date })

    fun leastExpensiveDay(): YearReviewDaySpending? =
        spendingByDay
            .entries
            .mapNotNull { (date, transactions) ->
                val amount = transactions.values.sum()
                val purchaseCount = transactions.values.count { it > 0L }
                YearReviewDaySpending(date, amount).takeIf { purchaseCount > 0 && amount > 0L }
            }.minWithOrNull(compareBy<YearReviewDaySpending> { it.amountMinor }.thenBy { it.date })

    fun weekdayPurchaseCounts(): List<Int> {
        val counts = IntArray(DAYS_PER_WEEK)
        purchases.values
            .filter { it.amountMinor > 0L }
            .mapNotNull { isoDayNumber(it.date) }
            .forEach { counts[(it + EPOCH_WEEKDAY_INDEX).mod(DAYS_PER_WEEK)]++ }
        return counts.toList()
    }

    fun add(row: CountedRow) {
        val month =
            row.transaction.date
                .substring(5, 7)
                .toIntOrNull()
                ?.minus(1) ?: return
        if (month !in monthSpending.indices) return
        if (row.kind == FlowKind.INCOME || row.kind == FlowKind.UNCATEGORIZED_IN) {
            monthIncome[month] += row.amountMinor
            val key = row.transaction.parentId ?: row.transaction.id
            val incomeEntries = incomeEntriesByMonth[month]
            incomeEntries[key] = (incomeEntries[key] ?: 0L) + row.amountMinor
        }
        if (row.kind != FlowKind.SPENDING) return
        monthSpending[month] -= row.amountMinor
        if (row.transaction.transferAccountId != null) return
        val day = row.transaction.date
        val key = row.transaction.parentId ?: row.transaction.id
        val dailyPurchases = spendingByDay.getOrPut(day) { mutableMapOf() }
        dailyPurchases[key] = (dailyPurchases[key] ?: 0L) - row.amountMinor
        val purchase = purchases.getOrPut(key) { PurchaseTotals(day) }
        purchase.amountMinor -= row.amountMinor
        row.transaction.payeeId?.let { id ->
            purchase.payeeIds.add(id)
            purchase.spentByPayee[id] = (purchase.spentByPayee[id] ?: 0L) - row.amountMinor
        }
        row.transaction.categoryId?.let(purchase.categoryIds::add)
    }

    fun payees(
        names: RecordNames,
        without: Set<String>,
    ): List<YearReviewPayee> {
        val counted = purchases.filterKeys { it !in without }.values
        val payeeSpending =
            counted
                .flatMap { it.spentByPayee.entries }
                .groupBy({ it.key }, { it.value })
                .mapValues { (_, amounts) -> amounts.sum() }
        // Each payee's category with the most spent in it, from the purchases that have one of each.
        val categories =
            counted
                .filter { it.amountMinor > 0L && it.payeeIds.size == 1 && it.categoryIds.size == 1 }
                .groupBy { it.payeeIds.single() }
                .mapValues { (_, paid) ->
                    paid
                        .groupBy { it.categoryIds.single() }
                        .maxBy { (_, inCategory) -> inCategory.sumOf { it.amountMinor } }
                        .key
                }
        return payeeSpending
            .filterValues { it > 0L }
            .map { (id, amount) ->
                YearReviewPayee(id, names.payees[id] ?: names.fallbacks.deletedPayee, amount, categories[id])
            }.sortedWith(compareByDescending<YearReviewPayee> { it.spendingMinor }.thenBy { it.name.lowercase() })
    }

    fun busiestDay(): YearReviewBusiestDay? =
        spendingByDay
            .entries
            .mapNotNull { (date, transactions) ->
                val amount = transactions.values.sum()
                val purchases = transactions.values.count { it > 0L }
                YearReviewBusiestDay(date, amount, purchases).takeIf { purchases > 0 && amount > 0L }
            }.maxWithOrNull(compareBy<YearReviewBusiestDay> { it.amountMinor }.thenByDescending { it.date })

    fun purchase(totals: PurchaseTotals): YearReviewPurchase =
        YearReviewPurchase(
            payee = purchasePayee(totals.payeeIds),
            category =
                totals.categoryIds.singleOrNull()?.let(names::category)
                    ?: names.fallbacks.deletedCategory,
            date = totals.date,
            amountMinor = totals.amountMinor,
            multipleCategories = totals.categoryIds.size > 1,
            multiplePayees = totals.payeeIds.size > 1,
        )

    private fun purchasePayee(payeeIds: Set<String>): String =
        when {
            payeeIds.isEmpty() -> names.fallbacks.noPayee
            payeeIds.size > 1 -> names.fallbacks.noPayee
            else -> payeeIds.single().let { names.payees[it] ?: names.fallbacks.deletedPayee }
        }

    class PurchaseTotals(
        val date: String,
    ) {
        val payeeIds = mutableSetOf<String>()
        val categoryIds = mutableSetOf<String>()
        val spentByPayee = mutableMapOf<String, Long>()
        var amountMinor = 0L
    }
}

private fun YearReviewRowTotals.months(): List<YearReviewMonth> =
    monthSpending.mapIndexed { index, amount ->
        YearReviewMonth(
            month = index + 1,
            spendingMinor = amount,
            purchaseCount = monthPurchaseCount(index + 1),
            incomeMinor = monthIncome[index],
            incomeEntryCount = monthIncomeEntryCount(index),
        )
    }

private fun YearReviewRowTotals.paidPurchases(): List<YearReviewPaidPurchase> =
    purchases
        .filterValues { it.amountMinor > 0L }
        .map { (id, totals) -> YearReviewPaidPurchase(id, totals.payeeIds.singleOrNull(), totals.date, totals.amountMinor) }

private fun YearReviewRowTotals.spentByPayee(purchaseIds: Set<String>): Map<String, Long> =
    paidPurchases()
        .filter { it.id in purchaseIds && it.payeeId != null }
        .groupBy { it.payeeId.orEmpty() }
        .mapValues { (_, paid) -> paid.sumOf { it.amountMinor } }

/** The largest first, with the regular [bills] after everything else. */
private fun YearReviewRowTotals.largestPurchases(bills: Set<String>): List<YearReviewPurchase> =
    purchases
        .filterValues { it.amountMinor > 0L }
        .map { (id, totals) -> purchase(totals).copy(id = id, oneOff = bills.isNotEmpty() && id !in bills) }
        .sortedWith(compareBy<YearReviewPurchase> { it.id in bills }.then(purchaseOrder))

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

private fun AppCounting.previousYearData(
    year: Int,
    today: String,
): PreviousYearData? {
    if (year <= 1) return null
    val previousYear = year - 1
    val previousText = previousYear.toString().padStart(ISO_YEAR_WIDTH, '0')
    val previousEnd = if (year == today.take(4).toIntOrNull()) sameDateInPreviousYear(year, today) else "$previousText-12-31"
    val endMonth = previousEnd.substring(5, 7).toInt()
    val monthEnd = transactionIsoDate(previousYear, endMonth, daysInMonth(previousYear, endMonth))
    val previousRows = rows(CountingWindow("$previousText-01-01", monthEnd, soFar = false))
    val comparison =
        if (coversEveryMonth(previousRows.rows, endMonth) && previousRows.unconverted.isEmpty()) {
            val compared = previousRows.rows.filter { it.kind == FlowKind.SPENDING && it.transaction.date <= previousEnd }
            YearReviewComparison(compared.sumOf { -it.amountMinor })
        } else {
            null
        }
    return PreviousYearData(comparison, previousRows.unconverted.keys, previousRows.rows)
}

/** A year only compares with one that was already being recorded in January and in every month up to the last one compared. */
private fun coversEveryMonth(
    rows: List<CountedRow>,
    endMonth: Int,
): Boolean {
    val recorded =
        rows
            .filter { it.kind != FlowKind.UNCATEGORIZED_OUT }
            .mapNotNullTo(mutableSetOf()) {
                it.transaction.date
                    .substring(5, 7)
                    .toIntOrNull()
            }
    return (1..endMonth).all { it in recorded }
}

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

/** 1 January 1970 was a Thursday, the fourth day of a week starting on Monday. */
private const val EPOCH_WEEKDAY_INDEX = 3
private const val TOP_YEAR_REVIEW_ROWS = 5
