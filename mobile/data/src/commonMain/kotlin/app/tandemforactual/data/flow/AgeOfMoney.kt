package app.tandemforactual.data.flow

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.ActualMonths
import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.formula.amount
import app.tandemforactual.data.formula.field
import app.tandemforactual.data.formula.flag
import kotlinx.serialization.json.JsonObject

/** Age of Money at the end of [month] (`yyyy-MM`), in whole days. */
data class AgeOfMoneyPoint(
    val month: String,
    val days: Int,
)

/**
 * How long money sat before it was spent. [days] is null when there isn't enough history: nothing spent yet, or recent
 * spending that recorded income doesn't cover. [trend] has the value at each month end that has one, oldest first.
 */
data class AgeOfMoney(
    val days: Int?,
    val trend: List<AgeOfMoneyPoint>,
)

private class AgeEntry(
    val date: String,
    val day: Long,
    val id: String,
    val amount: Long,
)

private class AgeBucket(
    val day: Long,
    var left: Long,
)

private class AgeSpend(
    val month: String,
    val amount: Long,
    val weight: Long,
    val covered: Boolean,
)

/** Age of Money averages over this many of the latest payments. */
internal const val SPEND_WINDOW = 10
private val ISO_DATE = Regex("""\d{4}-\d{2}-\d{2}""")
private val SKIPPED_FLAGS = listOf("isParent", "is_parent", "startingBalance", "starting_balance_flag")

/**
 * Age of Money from Actual's records, through [today]; transactions are added one at a time.
 *
 * Money in to on-budget accounts fills buckets in date order, refunds included; each outflow spends the oldest money
 * left first. A spent unit's age is the days from its inflow to the outflow, and the result is the amount-weighted average
 * over the last 10 outflows, rounded down. Off-budget accounts, transfers between on-budget accounts, starting balances
 * and split parents (their lines count instead) are left out. On the same day, money in comes before money out.
 */
class AgeOfMoneyReader(
    accounts: List<JsonObject>,
    payees: List<JsonObject>,
    private val today: String,
) {
    private val onBudget = accounts.filter { it.flag("offbudget") != true }.mapNotNullTo(HashSet<String?>()) { it.field("id") }
    private val transferTo = payees.associate { it.field("id") to it.field("transfer_acct") }
    private val entries = ArrayList<AgeEntry>()

    /** Takes in one transaction record; only what Age of Money needs of it is kept. */
    fun add(transaction: JsonObject) {
        ageEntry(transaction, onBudget, transferTo, today)?.let(entries::add)
    }

    /** The result with the value at each of the last [months] month ends. */
    fun finish(months: Int): AgeOfMoney {
        val sorted = entries.sortedWith(compareBy<AgeEntry>({ it.date }, { it.amount < 0L }, { it.id }, { it.amount }))
        val spends = ageSpends(sorted)
        val month = today.take(CivilCalendar.MONTH_TEXT_LENGTH)
        val trend =
            (months - 1 downTo 0).mapNotNull { back ->
                val end = ActualMonths.add(month, -back)
                ageOf(spends.filter { it.month <= end })?.let { AgeOfMoneyPoint(end, it) }
            }
        return AgeOfMoney(ageOf(spends), trend)
    }
}

private fun ageEntry(
    json: JsonObject,
    onBudget: Set<String?>,
    transferTo: Map<String?, String?>,
    today: String,
): AgeEntry? {
    val date = json.field("date")?.takeIf { ISO_DATE.matches(it) && it <= today } ?: return null
    val amount = json.amount("amount")?.toLong() ?: 0L
    val skipped =
        amount == 0L ||
            json.field("account") !in onBudget ||
            transferTo[json.field("payee")] in onBudget ||
            SKIPPED_FLAGS.any { json.flag(it) == true }
    return if (skipped) null else AgeEntry(date, ActualDates.dayNumber(ActualDates.toInt(date)), json.field("id").orEmpty(), amount)
}

private fun ageSpends(entries: List<AgeEntry>): List<AgeSpend> {
    val buckets = ArrayDeque<AgeBucket>()
    val spends = mutableListOf<AgeSpend>()
    entries.forEach { entry ->
        if (entry.amount > 0L) {
            buckets.addLast(AgeBucket(entry.day, entry.amount))
        } else {
            var owed = -entry.amount
            var weight = 0L
            while (owed > 0L && buckets.isNotEmpty()) {
                val bucket = buckets.first()
                val taken = minOf(owed, bucket.left)
                weight += taken * (entry.day - bucket.day)
                owed -= taken
                bucket.left -= taken
                if (bucket.left == 0L) buckets.removeFirst()
            }
            spends += AgeSpend(entry.date.take(CivilCalendar.MONTH_TEXT_LENGTH), -entry.amount, weight, owed == 0L)
        }
    }
    return spends
}

private fun ageOf(spends: List<AgeSpend>): Int? {
    val recent = spends.takeLast(SPEND_WINDOW)
    if (recent.isEmpty() || recent.any { !it.covered }) return null
    return (recent.sumOf { it.weight } / recent.sumOf { it.amount }).toInt()
}
