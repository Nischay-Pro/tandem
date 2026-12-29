package app.tandemforactual.data.actual

import kotlin.math.abs
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** A recurring payment found in the history, offered as a new schedule the way Actual's "Find schedules" does. */
data class DiscoveredSchedule(
    val accountId: String,
    val payeeId: String,
    val amountMinor: Long,
    val exactAmount: Boolean,
    val dateJson: String,
    val exactDate: Boolean,
)

/** Recurring payments in the budget that have no schedule yet, as of [today]. */
fun discoverSchedules(
    db: ActualDatabase,
    today: String,
): List<DiscoveredSchedule> = ActualScheduleDiscovery(db, Day.parse(today)).find()

/**
 * `schedule/discover` (`find-schedules.ts`): for each open account, tries weekly, fortnightly and monthly patterns around
 * its latest transaction, keeps the best-ranked pattern per payee, then moves each start back while older payments
 * still match.
 */
internal class ActualScheduleDiscovery(
    private val db: ActualDatabase,
    private val today: Day,
) {
    private class Candidate(
        val rank: Double,
        val amount: Long,
        val account: String,
        val payee: String?,
        val config: JsonObject,
        val exactDate: Boolean,
        val exactAmount: Boolean,
    )

    private class Payment(
        val date: Day,
        val amount: Long,
        val payee: String?,
    )

    private class Occurrence(
        val date: Day,
        val payments: List<Payment>,
    )

    fun find(): List<DiscoveredSchedule> {
        val accounts = db.query("SELECT id FROM accounts WHERE tombstone = 0 AND (closed IS NULL OR closed = 0) ORDER BY sort_order, id")
        val candidates =
            accounts.flatMap { row ->
                val account = row["id"] as String
                val latest =
                    db
                        .first(
                            "SELECT date FROM v_transactions WHERE account = ? AND parent_id IS NULL ORDER BY date DESC LIMIT 1",
                            account,
                        )?.get("date") as Number?
                latest?.let { patterns(Day.parse(ActualMonths.dateString(it.toLong())), account) }.orEmpty()
            }
        return candidates
            .filter { it.payee != null }
            .groupBy { it.payee }
            .values
            .map { group -> group.sortedByDescending { it.rank }.first() }
            .map { winner ->
                val config = startDate(winner)
                DiscoveredSchedule(
                    winner.account,
                    winner.payee!!,
                    winner.amount,
                    winner.exactAmount,
                    stringifyJson(config),
                    winner.exactDate,
                )
            }
    }

    private fun patterns(
        latest: Day,
        account: String,
    ): List<Candidate> {
        val weekday = WEEKDAYS[today.weekday - 1]
        val monthly = { start: Day ->
            if (start.dayOfMonth >
                LAST_DAY_IN_EVERY_MONTH
            ) {
                null
            } else {
                config("start" to start, "frequency" to "monthly")
            }
        }
        val lastDay = { start: Day -> config("frequency" to "monthly", "patterns" to listOf(-1), "start" to start, day = true) }
        val firstThird = nthWeekdays(FIRST_AND_THIRD, weekday)
        val secondFourth = nthWeekdays(SECOND_AND_FOURTH, weekday)
        return search(latest.plus(-WEEKLY_LOOKBACK_DAYS), TWO_WEEKS, account) { config("frequency" to "weekly", "start" to it) } +
            search(latest.plus(-FORTNIGHTLY_LOOKBACK_DAYS), TWO_WEEKS, account) {
                config("frequency" to "weekly", "interval" to 2, "start" to it)
            } +
            search(addMonths(latest, -MONTHLY_LOOKBACK_MONTHS), TWO_MONTHS_OF_DAYS, account, monthly) +
            search(addMonths(latest, -LAST_DAY_LOOKBACK_MONTHS), 1, account, lastDay) +
            search(addMonths(latest, -MONTHLY_LOOKBACK_MONTHS), 1, account, lastDay) +
            search(latest.plus(-NTH_WEEKDAY_LOOKBACK_DAYS), TWO_WEEKS, account, firstThird) +
            search(addMonths(latest, -SECOND_FOURTH_LOOKBACK_MONTHS), TWO_WEEKS, account, secondFourth)
    }

    private fun search(
        baseStart: Day,
        days: Int,
        account: String,
        configFor: (Day) -> JsonObject?,
    ): List<Candidate> =
        (0 until days).flatMap { offset ->
            val config = configFor(baseStart.plus(offset.toLong())) ?: return@flatMap emptyList()
            val dates =
                ActualRecurrence.upcoming(
                    RecurConfig.parse(config, db.rule),
                    Day.parse(config.value("start") as String),
                    OCCURRENCES_MATCHED,
                )
            match(dates.map { Occurrence(it, payments(it, account)) }, config, account)
        }

    /** `getTransactions`: unscheduled, non-transfer payments in [account] within two days of [date]. */
    private fun payments(
        date: Day,
        account: String,
    ): List<Payment> =
        db
            .query(
                "SELECT t.date, t.amount, t.payee FROM v_transactions t LEFT JOIN payees p ON p.id = t.payee " +
                    "WHERE t.account = ? AND t.schedule IS NULL AND t.is_child = 0 AND p.transfer_acct IS NULL " +
                    "AND t.date >= ? AND t.date <= ? ORDER BY t.date, t.sort_order, t.id",
                account,
                ActualMonths.dateInt(date.plus(-PAYMENT_WINDOW_DAYS).toString()),
                ActualMonths.dateInt(date.plus(PAYMENT_WINDOW_DAYS).toString()),
            ).map {
                val day = Day.parse(ActualMonths.dateString((it["date"] as Number).toLong()))
                Payment(day, (it["amount"] as Number).toLong(), it["payee"] as String?)
            }

    /** `matchSchedules`: each payment on the latest date that recurs, by payee and approximate amount, on every earlier one. */
    private fun match(
        all: List<Occurrence>,
        config: JsonObject,
        account: String,
    ): List<Candidate> {
        val reversed = all.reversed()
        val base = reversed.first()
        val earlier = reversed.drop(1)
        return base.payments.mapNotNull { payment ->
            val threshold = approximateAmountThreshold(payment.amount)
            val found =
                earlier.map { occurrence ->
                    occurrence.payments
                        .firstOrNull { abs(it.amount - payment.amount) <= threshold }
                        ?.takeIf { it.payee == payment.payee }
                        ?.let { it to rank(occurrence.date, it.date) }
                }
            if (found.any { it == null }) return@mapNotNull null
            val rank = found.sumOf { it!!.second } + rank(base.date, payment.date)
            Candidate(
                rank = rank,
                amount = payment.amount,
                account = account,
                payee = payment.payee,
                config = config,
                exactDate = rank == all.size.toDouble(),
                exactAmount = found.all { it!!.first.amount == payment.amount },
            )
        }
    }

    /** `findStartDate`: moves the start back one interval at a time while a payment still matches its first date. */
    private fun startDate(candidate: Candidate): JsonObject {
        var config = candidate.config
        while (true) {
            val interval = (config["interval"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 1L
            val start = Day.parse(config.value("start") as String)
            val earlier = if (config.value("frequency") == "weekly") start.plus(-DAYS_PER_WEEK * interval) else addMonths(start, -interval)
            val moved = JsonObject(config + ("start" to JsonPrimitive(earlier.toString())))
            val first = ActualRecurrence.upcoming(RecurConfig.parse(moved, db.rule), earlier, 1).firstOrNull() ?: return config
            if (first >= start || !matches(candidate, first)) return config
            config = moved
        }
    }

    private fun matches(
        candidate: Candidate,
        date: Day,
    ): Boolean {
        val spread = if (candidate.exactAmount) 0L else approximateAmountThreshold(candidate.amount)
        val days = if (candidate.exactDate) 0L else PAYMENT_WINDOW_DAYS
        return db.first(
            "SELECT 1 AS found FROM v_transactions WHERE is_parent = 0 AND account = ? AND payee = ? " +
                "AND amount >= ? AND amount <= ? AND date >= ? AND date <= ?",
            candidate.account,
            candidate.payee,
            candidate.amount - spread,
            candidate.amount + spread,
            ActualMonths.dateInt(date.plus(-days).toString()),
            ActualMonths.dateInt(date.plus(days).toString()),
        ) != null
    }
}

private val WEEKDAYS = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")

/** An amount within this share either way still counts as the same payment. */
private const val APPROX_SHARE = 0.075
private const val PAYMENT_WINDOW_DAYS = 2L
private const val OCCURRENCES_MATCHED = 3
private const val LAST_DAY_IN_EVERY_MONTH = 28
private const val DAYS_PER_WEEK = 7L
private const val MONTHS_PER_YEAR = 12L
private const val TWO_WEEKS = 14
private const val TWO_MONTHS_OF_DAYS = 62
private const val WEEKLY_LOOKBACK_DAYS = 28L
private const val FORTNIGHTLY_LOOKBACK_DAYS = 49L
private const val NTH_WEEKDAY_LOOKBACK_DAYS = 56L
private const val LAST_DAY_LOOKBACK_MONTHS = 3L
private const val MONTHLY_LOOKBACK_MONTHS = 4L
private const val SECOND_FOURTH_LOOKBACK_MONTHS = 8L
private val FIRST_AND_THIRD = listOf(1, 3)
private val SECOND_AND_FOURTH = listOf(2, 4)

internal fun approximateAmountThreshold(amount: Long) = jsMathRound(abs(amount) * APPROX_SHARE).toLong()

private fun rank(
    a: Day,
    b: Day,
) = 1.0 / (abs(a.epoch - b.epoch) + 1)

private fun config(
    vararg entries: Pair<String, Any>,
    day: Boolean = false,
): JsonObject =
    JsonObject(
        entries.associate { (key, value) ->
            key to
                when (value) {
                    is Day -> JsonPrimitive(value.toString())
                    is Int -> JsonPrimitive(value)
                    is List<*> -> JsonArray(value.map { pattern(if (day) "day" else "", it as Int) })
                    else -> JsonPrimitive(value.toString())
                }
        },
    )

private fun pattern(
    type: String,
    value: Int,
) = JsonObject(linkedMapOf("type" to JsonPrimitive(type), "value" to JsonPrimitive(value)))

private fun JsonObject.withWeekday(weekday: String): JsonObject {
    val patterns = (this["patterns"] as JsonArray).map { JsonObject((it as JsonObject) + ("type" to JsonPrimitive(weekday))) }
    return JsonObject(this + ("patterns" to JsonArray(patterns)))
}

private fun addMonths(
    day: Day,
    months: Long,
): Day {
    val index = day.year * MONTHS_PER_YEAR + (day.month - 1) + months
    val year = index.floorDiv(MONTHS_PER_YEAR)
    val month = index.mod(MONTHS_PER_YEAR) + 1
    return Day.of(year, month, minOf(day.dayOfMonth, daysInMonth(year, month)))
}

/** Actual looks for today's weekday here, not the start's. */
private fun nthWeekdays(
    nths: List<Int>,
    weekday: String,
): (Day) -> JsonObject? = { start -> config("start" to start, "frequency" to "monthly", "patterns" to nths).withWeekday(weekday) }
