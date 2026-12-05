package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.Day
import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

/** The lowest balance a projected line reaches, and the day it gets there. */
data class ProjectedLow(
    val minor: Long,
    val date: String,
)

/** Money in and out that no schedule covers: its average month, how far months stray from it, and how many months that is from. */
data class UnscheduledFlow(
    val monthlyMinor: Long,
    val spreadMinor: Long,
    val months: Int,
)

/**
 * Balances projected forward, sampled on the day offsets in [days]. [optimistic] and [pessimistic] are the 90th and 10th
 * percentile outcomes when unscheduled months vary the way recent ones did.
 */
data class BalanceProjection(
    val days: List<Int>,
    val expected: List<Long>,
    val optimistic: List<Long>,
    val pessimistic: List<Long>,
    val expectedLow: ProjectedLow,
    val pessimisticLow: ProjectedLow,
)

object BalanceProjections {
    const val DAYS_PER_MONTH = 30.436875
    private const val PERCENTILE_90_Z = 1.2816
    private const val TARGET_POINTS = 120

    /** The number of days in a horizon of [months] months. */
    fun daysIn(months: Int): Int = (months * DAYS_PER_MONTH).roundToInt()

    /** Days between drawn points, so long horizons stay around [TARGET_POINTS] points. */
    fun stepFor(days: Int): Int = (days / TARGET_POINTS).coerceAtLeast(1)

    /**
     * The net change of [accountIds] in each of the last [months] full months before [today], oldest first, counting only
     * months since the first transaction. Amounts go through [convert]; ones it can't convert are left out.
     */
    fun monthlyNets(
        records: List<SearchableBudgetTransaction>,
        accountIds: Set<String>,
        skippedCategoryIds: Set<String>,
        today: String,
        months: Int,
        convert: (accountId: String, amountMinor: Long) -> Long?,
    ): List<Long> {
        val counted =
            records.filter { record ->
                !record.isParent &&
                    record.accountId in accountIds &&
                    record.amountMinor != null &&
                    (record.recordDate?.length ?: 0) >= 10 &&
                    record.categoryId !in skippedCategoryIds
            }
        val first = counted.minOfOrNull { it.recordDate!!.take(7) } ?: return emptyList()
        val wanted =
            (months downTo 1)
                .map { SpendingInsights.shiftMonth(today.take(7), -it) }
                .filter { it >= first }
        val byMonth = counted.groupBy { it.recordDate!!.take(7) }
        return wanted.map { month ->
            byMonth[month].orEmpty().sumOf { convert(it.accountId!!, it.amountMinor!!) ?: 0L }
        }
    }

    /** The part of each month's net change that [scheduledMonthlyMinor] doesn't explain, and how much it varies. */
    fun unscheduled(
        monthlyNets: List<Long>,
        scheduledMonthlyMinor: Long,
    ): UnscheduledFlow {
        if (monthlyNets.isEmpty()) return UnscheduledFlow(0, 0, 0)
        val mean = monthlyNets.average()
        val spread =
            if (monthlyNets.size < 2) {
                0.0
            } else {
                sqrt(monthlyNets.sumOf { (it - mean) * (it - mean) } / (monthlyNets.size - 1))
            }
        return UnscheduledFlow((mean - scheduledMonthlyMinor).roundToLong(), spread.roundToLong(), monthlyNets.size)
    }

    /**
     * Starts at [startMinor] on [today], applies each dated amount in [events] on its day and spreads [flow]'s average evenly
     * over the days. The optimistic and pessimistic lines widen with the square root of time, as monthly surprises add up.
     */
    fun project(
        startMinor: Long,
        today: String,
        days: Int,
        events: List<Pair<String, Long>>,
        flow: UnscheduledFlow,
    ): BalanceProjection {
        val start = Day.parse(today)
        val byDay = events.groupBy({ Day.parse(it.first).epoch - start.epoch }, { it.second })
        val step = stepFor(days)
        val sampled = mutableListOf<Int>()
        val expected = mutableListOf<Long>()
        val optimistic = mutableListOf<Long>()
        val pessimistic = mutableListOf<Long>()
        var scheduled = startMinor
        var expectedLow = Low(startMinor, 0)
        var pessimisticLow = Low(startMinor, 0)
        for (day in 0..days) {
            scheduled += byDay[day.toLong()]?.sum() ?: 0
            val months = day / DAYS_PER_MONTH
            val middle = scheduled + (flow.monthlyMinor * months).roundToLong()
            val band = (PERCENTILE_90_Z * flow.spreadMinor * sqrt(months)).roundToLong()
            if (middle < expectedLow.minor) expectedLow = Low(middle, day)
            if (middle - band < pessimisticLow.minor) pessimisticLow = Low(middle - band, day)
            if (day % step == 0 || day == days) {
                sampled += day
                expected += middle
                optimistic += middle + band
                pessimistic += middle - band
            }
        }
        return BalanceProjection(sampled, expected, optimistic, pessimistic, expectedLow.on(start), pessimisticLow.on(start))
    }

    private class Low(
        val minor: Long,
        val day: Int,
    ) {
        fun on(start: Day) = ProjectedLow(minor, start.plus(day.toLong()).toString())
    }
}
