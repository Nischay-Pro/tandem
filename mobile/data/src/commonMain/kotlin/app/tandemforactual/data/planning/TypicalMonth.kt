package app.tandemforactual.data.planning

import app.tandemforactual.data.counting.CountedFlows

/** Money in and out over one month. */
data class MonthMoney(
    val incomeMinor: Long,
    val spendingMinor: Long,
)

/** Where a month's figures come from. */
enum class TypicalMonthSource {
    /** The chosen month is over, so its own figures are used. */
    CHOSEN_MONTH,

    /** The chosen month isn't over, so recent full months are averaged. */
    RECENT_FULL_MONTHS,

    /** The chosen month isn't over and there are no full months yet, so spending so far is used. */
    MONTH_SO_FAR,
}

data class TypicalMonth(
    val money: MonthMoney,
    val source: TypicalMonthSource,
    val fullMonths: Int,
    /** Amounts in the months used that were left out for want of an exchange rate, by currency. */
    val unconverted: Map<String, Long>,
)

/** A typical month of income and spending for planning, so a half-finished month isn't treated as a whole one. */
object TypicalMonths {
    /**
     * [chosenMonthId]'s money when it's over, else the average of up to [months] full months before [todayMonthId] since
     * [firstMonthId], the first month with any money in or out. [flows] counts a month, as Actual's budget sheet does.
     */
    fun of(
        flows: (String) -> CountedFlows,
        firstMonthId: String?,
        chosenMonthId: String,
        todayMonthId: String,
        months: Int = 3,
    ): TypicalMonth {
        if (chosenMonthId < todayMonthId) return typical(listOf(flows(chosenMonthId)), TypicalMonthSource.CHOSEN_MONTH, 0)
        val full =
            (1..months)
                .map { SpendingInsights.shiftMonth(todayMonthId, -it) }
                .filter { firstMonthId != null && it >= firstMonthId }
        if (full.isEmpty()) return typical(listOf(flows(chosenMonthId)), TypicalMonthSource.MONTH_SO_FAR, 0)
        return typical(full.map(flows), TypicalMonthSource.RECENT_FULL_MONTHS, full.size)
    }

    private fun typical(
        counted: List<CountedFlows>,
        source: TypicalMonthSource,
        fullMonths: Int,
    ): TypicalMonth {
        val unconverted = counted.flatMap { it.unconverted.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
        return TypicalMonth(
            MonthMoney(
                (counted.sumOf { it.incomeMinor } / counted.size).coerceAtLeast(0),
                (counted.sumOf { it.spendingMinor } / counted.size).coerceAtLeast(0),
            ),
            source,
            fullMonths,
            unconverted,
        )
    }
}
