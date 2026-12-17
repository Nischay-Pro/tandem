package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualMonths
import app.tandemforactual.data.actual.jsMathRound
import app.tandemforactual.data.calendar.CivilCalendar
import kotlin.math.abs
import kotlin.math.pow

/**
 * Actual's crossover maths: each month's savings pay the safe withdrawal rate over 12. The projection carries on from the
 * last month with the expected contribution added and the estimated return, or the savings' own growth, applied, against
 * flat expenses from the history, until the income reaches the adjusted expenses or 600 months pass.
 */
internal fun crossoverProjection(
    meta: CrossoverCardMeta,
    history: CrossoverHistory,
    today: String,
): CrossoverCardData {
    val monthlyRate = meta.safeWithdrawalRate / CivilCalendar.MONTHS_PER_YEAR
    val points =
        history.months.indices
            .map { i ->
                val balance = history.balances[i]
                CrossoverPoint(history.months[i], jsMathRound(balance * monthlyRate).toLong(), history.expenses[i], balance, null, false)
            }.toMutableList()
    val monthlyReturn =
        meta.estimatedReturn?.let { (1.0 + it).pow(1.0 / CivilCalendar.MONTHS_PER_YEAR) - 1.0 } ?: historicalReturn(history.balances)
    val crossover = project(meta, history, monthlyReturn, monthlyRate, points)
    return CrossoverCardData(points, crossover, crossover?.let { yearsUntil(it, today) }, emptySet())
}

/** The savings' monthly growth from the first month with a balance to the last, or null with only one month to go on. */
internal fun historicalReturn(balances: List<Long>): Double? {
    if (balances.size < 2) return null
    val starting = balances.firstOrNull { it != 0L } ?: 0L
    val final = balances.last()
    return if (starting > 0L && final > 0L) (final.toDouble() / starting).pow(1.0 / (balances.size - 1)) - 1.0 else 0.0
}

private fun project(
    meta: CrossoverCardMeta,
    history: CrossoverHistory,
    monthlyReturn: Double?,
    monthlyRate: Double,
    points: MutableList<CrossoverPoint>,
): String? {
    val expenses = maxOf(0.0, flatExpense(meta.projection, history.expenses.map(Long::toDouble)))
    val adjusted = jsMathRound(expenses * meta.expenseAdjustmentFactor)
    var balance = history.balances.last().toDouble()
    var month = history.months.last()
    repeat(MAX_PROJECTION_MONTHS) {
        month = ActualMonths.add(month, 1)
        balance += meta.expectedContribution ?: 0.0
        balance *= 1.0 + (monthlyReturn ?: 0.0)
        val income = jsMathRound(balance * monthlyRate)
        points +=
            CrossoverPoint(month, income.toLong(), jsMathRound(expenses).toLong(), jsMathRound(balance).toLong(), adjusted.toLong(), true)
        if (income >= adjusted) return month
    }
    return null
}

/** The flat monthly expenses a projection uses: the median after dropping outliers (Hampel), the plain median, or the mean. */
internal fun flatExpense(
    projection: CrossoverProjection?,
    expenses: List<Double>,
): Double =
    when (projection) {
        CrossoverProjection.HAMPEL -> hampelMedian(expenses)
        CrossoverProjection.MEDIAN -> median(expenses)
        CrossoverProjection.MEAN -> expenses.average()
        null -> 0.0
    }

private fun median(values: List<Double>): Double {
    val sorted = values.sorted()
    val mid = sorted.size / 2
    return when {
        sorted.isEmpty() -> 0.0
        sorted.size % 2 == 0 -> (sorted[mid - 1] + sorted[mid]) / 2
        else -> sorted[mid]
    }
}

private fun hampelMedian(values: List<Double>): Double {
    val middle = median(values)
    val reach = MAD_SCALE * median(values.map { abs(it - middle) }) * HAMPEL_THRESHOLD
    return median(values.filter { it >= middle - reach && it <= middle + reach })
}

/** Whole months from this month to the crossover, less the part of this month already gone, in years, as Actual counts them. */
private fun yearsUntil(
    crossover: String,
    today: String,
): Double {
    val calendarMonths = ActualMonths.rangeInclusive(today.take(CivilCalendar.MONTH_TEXT_LENGTH), crossover).size - 1
    return maxOf(0, calendarMonths - 1).toDouble() / CivilCalendar.MONTHS_PER_YEAR
}

private const val MAX_PROJECTION_MONTHS = 600
private const val HAMPEL_THRESHOLD = 3
private const val MAD_SCALE = 1.4826
