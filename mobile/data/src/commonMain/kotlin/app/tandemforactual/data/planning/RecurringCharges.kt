package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.Day
import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlin.math.abs

/** How often a recurring charge comes, with the gap between charges it allows and how many fit in a year. */
enum class Cadence(
    val days: IntRange,
    val perYear: Int,
) {
    WEEKLY(days = 6..8, perYear = 52),
    MONTHLY(days = 26..35, perYear = 12),
    QUARTERLY(days = 84..98, perYear = 4),
    YEARLY(days = 350..380, perYear = 1),
}

/** A payee charged on a steady rhythm for a similar amount, like a streaming service or a gym. */
data class RecurringCharge(
    val payeeId: String,
    val cadence: Cadence,
    /** The latest charge, as a positive amount. */
    val amountMinor: Long,
    val lastDate: String,
    val nextDate: String,
    val charges: Int,
    /** The price went up within the last two charges, or null. */
    val priceRise: PriceRise?,
    /** No charge has come for well over one cycle, so it may have been cancelled. */
    val stopped: Boolean,
) {
    /** What it costs in an average month. */
    val monthlyMinor: Long get() = amountMinor * cadence.perYear / 12
}

/** A recurring charge that now costs [toMinor] where it cost [fromMinor], from the charge on [date]. */
data class PriceRise(
    val fromMinor: Long,
    val toMinor: Long,
    val date: String,
) {
    val percent: Long get() = (toMinor - fromMinor) * 100 / fromMinor
}

/** One spending row of a payee, kept as little as finding charges needs. */
data class ChargeRow(
    val payeeId: String,
    val date: String,
    val amountMinor: Long,
)

/** Finds subscriptions and other recurring charges in a budget's spending. */
object RecurringCharges {
    private const val MIN_CHARGES = 3

    /** At least two thirds of the gaps between charges must fit the cadence. */
    private const val THIRDS = 3
    private const val MIN_STEADY_THIRDS = 2

    /** A charge may fall to this share of the one before it, or rise to twice it, and still be the same subscription. */
    private const val MIN_STEP_PERCENT = 75
    private const val MAX_STEP_PERCENT = 200

    /** Smaller changes are exchange rates or rounding, not a new price. */
    private const val PRICE_CHANGE_PERCENT = 2

    fun find(
        records: List<SearchableBudgetTransaction>,
        today: String,
    ): List<RecurringCharge> =
        findInRows(
            records
                .filter { (it.amountMinor ?: 0) < 0 && it.transfer != true && !it.isParent && it.payeeId != null && it.recordDate != null }
                .map { ChargeRow(it.payeeId!!, it.recordDate!!, it.amountMinor!!) },
            today,
        )

    /** The recurring charges among [rows], which are only the spending rows of payees, newest first. */
    fun findInRows(
        rows: List<ChargeRow>,
        today: String,
    ): List<RecurringCharge> =
        rows
            .groupBy { it.payeeId }
            .mapNotNull { (payee, charges) -> charge(payee, charges.sortedBy { it.date }, today) }
            .sortedWith(compareBy<RecurringCharge> { it.stopped }.thenByDescending { it.monthlyMinor })

    private fun charge(
        payeeId: String,
        charges: List<ChargeRow>,
        today: String,
    ): RecurringCharge? {
        if (charges.size < MIN_CHARGES) return null
        val days = charges.map { Day.parse(it.date.take(10)) }
        val gaps = days.zipWithNext { a, b -> (b.epoch - a.epoch).toInt() }
        val typical = gaps.sorted()[gaps.size / 2]
        val cadence = Cadence.entries.firstOrNull { typical in it.days } ?: return null
        if (gaps.count { it in cadence.days } * THIRDS < gaps.size * MIN_STEADY_THIRDS) return null
        val amounts = charges.map { -it.amountMinor }
        if (amounts.zipWithNext().any { (a, b) ->
                b * WHOLE_PERCENT < a * MIN_STEP_PERCENT || b * WHOLE_PERCENT > a * MAX_STEP_PERCENT
            }
        ) {
            return null
        }
        val last = days.last()
        val next =
            when (cadence) {
                Cadence.WEEKLY -> last.plus(7).toString()
                Cadence.MONTHLY -> sameDayLater(last.toString(), 1)
                Cadence.QUARTERLY -> sameDayLater(last.toString(), 3)
                Cadence.YEARLY -> sameDayLater(last.toString(), 12)
            }
        return RecurringCharge(
            payeeId = payeeId,
            cadence = cadence,
            amountMinor = amounts.last(),
            lastDate = last.toString(),
            nextDate = next,
            charges = charges.size,
            priceRise = priceRise(amounts, days),
            stopped = Day.parse(today).epoch - last.epoch > typical * 3 / 2,
        )
    }

    /** The latest price change, when it was a rise and came with one of the last two charges. */
    private fun priceRise(
        amounts: List<Long>,
        days: List<Day>,
    ): PriceRise? {
        val change =
            amounts.indices.drop(1).lastOrNull {
                abs(amounts[it] - amounts[it - 1]) * WHOLE_PERCENT >=
                    amounts[it - 1] * PRICE_CHANGE_PERCENT
            }
        if (change == null || change < amounts.size - 2 || amounts[change] < amounts[change - 1]) return null
        return PriceRise(amounts[change - 1], amounts[change], days[change].toString())
    }

    /** The same day of the month [months] later, or that month's last day when it's shorter. */
    private fun sameDayLater(
        date: String,
        months: Int,
    ): String {
        val month = SpendingInsights.shiftMonth(date.take(7), months)
        val day = minOf(date.drop(8).toInt(), SpendingInsights.daysInMonth(month))
        return "$month-${day.toString().padStart(2, '0')}"
    }
}
