package app.tandemforactual.ui.feature.insights

import app.tandemforactual.ui.core.importing.isoDayNumber
import kotlin.math.abs

/** One purchase of the year, as far as telling a regular bill from a chosen one needs. */
internal data class YearReviewPaidPurchase(
    val id: String,
    val payeeId: String?,
    val date: String,
    val amountMinor: Long,
)

/**
 * The ids of the purchases that are regular bills: those a schedule accounts for; those of a payee paid a similar amount,
 * once or twice a month, in at least three months and two thirds of the months since it first appeared; and similar
 * amounts paid a quarter, half a year or a year apart, for which the year [earlier] counts too. With fewer than three
 * months of purchases no monthly bill can be told apart.
 */
internal fun yearReviewRegularBills(
    purchases: List<YearReviewPaidPurchase>,
    scheduledIds: Set<String>,
    earlier: List<YearReviewPaidPurchase> = emptyList(),
): Set<String> {
    val scheduled = purchases.filter { it.id in scheduledIds }.map { it.id }
    val months = purchases.map { it.month }.distinct()
    val byPayee = purchases.filter { it.payeeId != null }.groupBy { it.payeeId }
    val monthly = if (months.size < MIN_BILL_MONTHS) emptyList() else byPayee.values.flatMap { recurringIds(it, months) }
    val before = earlier.groupBy { it.payeeId }
    val periodic = byPayee.flatMap { (payee, paid) -> periodicIds(paid, before[payee].orEmpty()) }
    return (scheduled + monthly + periodic).toSet()
}

private fun recurringIds(
    paid: List<YearReviewPaidPurchase>,
    months: List<String>,
): List<String> {
    val similar = similarAmounts(paid)
    val timesPaid = paid.groupingBy { it.month }.eachCount()
    val matching = similar.map { it.month }.distinct().count { timesPaid.getValue(it) <= MAX_PAYMENTS_A_MONTH }
    val first = paid.minOf { it.month }
    val since = months.count { it >= first }
    val regular = matching >= MIN_BILL_MONTHS && matching * MOST_DENOMINATOR >= since * MOST_NUMERATOR
    return if (regular) similar.map { it.id } else emptyList()
}

/**
 * The bills paid less often than monthly: at least three similar amounts evenly a quarter or half a year apart, or
 * two a year apart from a payee paid nothing else. Any other similar payment in between breaks the rhythm.
 */
private fun periodicIds(
    thisYear: List<YearReviewPaidPurchase>,
    earlier: List<YearReviewPaidPurchase>,
): List<String> {
    val paid = earlier + thisYear
    val similar = similarAmounts(paid)
    if (similar.size * MOST_DENOMINATOR < paid.size * MOST_NUMERATOR) return emptyList()
    val gaps = similar.mapNotNull { isoDayNumber(it.date) }.sorted().zipWithNext { from, to -> to - from }
    val yearly = gaps.isNotEmpty() && similar.size == paid.size && gaps.all { it in YEAR_APART }
    val often = similar.size >= MIN_PERIODIC_PAYMENTS && PERIODS.any { period -> gaps.all { it in period } }
    return if (yearly || often) thisYear.filter { it in similar }.map { it.id } else emptyList()
}

private fun similarAmounts(paid: List<YearReviewPaidPurchase>): List<YearReviewPaidPurchase> {
    val typical = paid.map { it.amountMinor }.sorted()[(paid.size - 1) / 2]
    return paid.filter { abs(it.amountMinor - typical) <= typical * AMOUNT_TOLERANCE }
}

private val YearReviewPaidPurchase.month: String get() = date.take(MONTH_PREFIX)

private const val MIN_BILL_MONTHS = 3
private const val MAX_PAYMENTS_A_MONTH = 2
private const val AMOUNT_TOLERANCE = 0.25
private const val MOST_NUMERATOR = 2
private const val MOST_DENOMINATOR = 3
private const val MONTH_PREFIX = 7
private const val MIN_PERIODIC_PAYMENTS = 3
private val YEAR_APART = 345..385

/** A quarter, half a year and a year, in days, with room for weekends and month lengths. */
private val PERIODS = listOf(81..101, 167..197, YEAR_APART)

/** The places the page shows, and whether regular bills were left out of them. */
internal data class YearReviewPlaces(
    val payees: List<YearReviewPayee>,
    val billsLeftOut: Boolean,
)

/**
 * [payees], largest first, without what went on regular bills. When fewer than three places are left, the page stays
 * as it would be with the bills in.
 */
internal fun yearReviewPlaces(
    payees: List<YearReviewPayee>,
    billsByPayee: Map<String, Long>,
    limit: Int,
): YearReviewPlaces {
    val chosen =
        payees
            .map { it.copy(spendingMinor = it.spendingMinor - (billsByPayee[it.id] ?: 0L)) }
            .filter { it.spendingMinor > 0L }
            .sortedWith(compareByDescending<YearReviewPayee> { it.spendingMinor }.thenBy { it.name.lowercase() })
    val leftOut = chosen.size >= MIN_PLACES && payees.any { (billsByPayee[it.id] ?: 0L) > 0L }
    return YearReviewPlaces(if (leftOut) chosen.take(limit) else payees.take(limit), leftOut)
}

private const val MIN_PLACES = 3
