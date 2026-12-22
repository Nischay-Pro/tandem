package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.Day
import app.tandemforactual.data.actual.daysInMonth
import app.tandemforactual.data.json.intOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** How often pay arrives; [SCHEDULE] follows the dates of an Actual schedule. */
enum class PayFrequency { WEEKLY, BIWEEKLY, SEMIMONTHLY, MONTHLY, IRREGULAR, SCHEDULE }

/**
 * When pay arrives. Weekly pay falls on [weekday] (1 is Monday, 7 Sunday), or on [nextPayday]'s weekday when none is
 * set; [nextPayday] anchors every-two-weeks and monthly pay. Twice-a-month pay falls on [payDays], where a day a month
 * doesn't have, such as the 31st, means its last day.
 */
data class PaySchedule(
    val frequency: PayFrequency,
    val nextPayday: String? = null,
    val takeHomeMinor: Long? = null,
    val scheduleId: String? = null,
    val payDays: List<Int> = DEFAULT_PAY_DAYS,
    val weekday: Int? = null,
) {
    fun toJson(): JsonObject =
        jsonOf(
            "frequency" to JsonPrimitive(frequency.name),
            "nextPayday" to nextPayday.json(),
            "takeHomeMinor" to takeHomeMinor.json(),
            "scheduleId" to scheduleId.json(),
            "weekday" to weekday.takeIf { frequency == PayFrequency.WEEKLY }.json(),
            "payDays" to if (frequency == PayFrequency.SEMIMONTHLY) JsonArray(payDays.map { JsonPrimitive(it) }) else JsonNull,
        )

    /** The weekday weekly pay falls on: the one chosen, else the next payday's. */
    val paydayWeekday: Int? get() = weekday ?: nextPayday?.let { Day.parse(it).weekday }

    /** The paydays from [from] through [through], both included, worked out from the frequency alone. */
    fun paydays(
        from: String,
        through: String,
    ): List<String> {
        val start = Day.parse(from)
        val end = Day.parse(through)
        val anchor = nextPayday?.let(Day::parse)
        val days =
            when (frequency) {
                PayFrequency.WEEKLY -> {
                    (weekday?.let { start.plus((it - start.weekday).mod(WEEK)) } ?: anchor)?.let { stepped(it, WEEK, start, end) }
                }

                PayFrequency.BIWEEKLY -> {
                    anchor?.let { stepped(it, 2 * WEEK, start, end) }
                }

                PayFrequency.SEMIMONTHLY -> {
                    monthly(start, end) { year, month -> payDays.map { minOf(it.toLong(), daysInMonth(year, month)) }.distinct().sorted() }
                }

                PayFrequency.MONTHLY -> {
                    anchor?.let {
                        monthly(
                            start,
                            end,
                        ) { year, month -> listOf(minOf(it.dayOfMonth, daysInMonth(year, month))) }
                    }
                }

                PayFrequency.IRREGULAR, PayFrequency.SCHEDULE -> {
                    null
                }
            }
        return days.orEmpty().map(Day::toString)
    }

    companion object {
        const val TYPE = "planning.pay_schedule"
        const val ID = "pay"
        private const val WEEK = 7L
        const val LAST_DAY = 31

        /** The 15th and the last day of the month. */
        val DEFAULT_PAY_DAYS = listOf(15, LAST_DAY)
        private val ISO_DATE = Regex("""\d{4}-\d{2}-\d{2}""")

        fun fromJson(body: JsonObject): PaySchedule? {
            val frequency = PayFrequency.entries.firstOrNull { it.name == body.text("frequency") } ?: return null
            return PaySchedule(
                frequency,
                body.text("nextPayday")?.takeIf(ISO_DATE::matches),
                body.long("takeHomeMinor"),
                body.text("scheduleId"),
                payDays(body),
                body.int("weekday")?.takeIf { it in 1..WEEK.toInt() },
            )
        }

        /** Two different days from 1 to 31 in order, or the default pair when the record holds anything else. */
        private fun payDays(body: JsonObject): List<Int> {
            val days = (body["payDays"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.intOrNull }
            return days.sorted().takeIf { valid(it) } ?: DEFAULT_PAY_DAYS
        }

        /** Whether [days] are two different days of the month. */
        fun valid(days: List<Int>): Boolean = days.size == 2 && days.distinct().size == 2 && days.all { it in 1..LAST_DAY }

        private fun stepped(
            anchor: Day,
            step: Long,
            start: Day,
            end: Day,
        ): List<Day> {
            val behind = (start.epoch - anchor.epoch).mod(step)
            val first = if (behind == 0L) start else start.plus(step - behind)
            return generateSequence(first) { it.plus(step) }.takeWhile { it <= end }.toList()
        }

        private fun monthly(
            start: Day,
            end: Day,
            days: (Long, Long) -> List<Long>,
        ): List<Day> {
            val months = (start.year * 12 + start.month - 1)..(end.year * 12 + end.month - 1)
            return months
                .flatMap { index ->
                    val year = index / 12
                    val month = index % 12 + 1
                    days(year, month).map { Day.of(year, month, it) }
                }.filter { it in start..end }
        }
    }
}

/** An Actual schedule as the planner sees it; [amountMinor] is negative for money going out. */
data class PlannedSchedule(
    val id: String,
    val name: String,
    val categoryId: String?,
    val amountMinor: Long,
    val nextDate: String,
    val dateValueJson: String,
)

/** One bill falling due, with [amountMinor] as a positive amount to cover. */
data class DueBill(
    val scheduleId: String,
    val name: String,
    val categoryId: String,
    val date: String,
    val amountMinor: Long,
)

/** What one category needs from a paycheck to cover [bills] once its own balance runs out. */
data class PaycheckShare(
    val categoryId: String,
    val amountMinor: Long,
    val bills: List<DueBill>,
)

/** The days from [start] up to, not including, [end], and what the pay at its start must cover. */
data class PayPeriod(
    val start: String,
    val end: String,
    val shares: List<PaycheckShare>,
) {
    val totalMinor: Long get() = shares.sumOf { it.amountMinor }
}

/** [current] runs from today to the next payday; [upcoming] holds each later paycheck in turn. */
data class PaycheckPlan(
    val current: PayPeriod,
    val upcoming: List<PayPeriod>,
    val uncategorizedBills: Int,
)

/**
 * Splits upcoming bills across paychecks so each is covered by the pay that arrives before it. Money already in a
 * category counts first; a payday-less income plans the next [IRREGULAR_DAYS] days as one stretch.
 */
object PaycheckPlanner {
    const val IRREGULAR_DAYS = 30L
    const val UPCOMING_PAYCHECKS = 3
    private const val LOOKAHEAD_DAYS = 130L

    /** The paydays after [today], from the schedule followed when there is one, otherwise from the frequency. */
    fun paydays(
        pay: PaySchedule,
        today: String,
        followed: PlannedSchedule?,
    ): List<String> {
        val from = Day.parse(today).plus(1).toString()
        val through = Day.parse(today).plus(LOOKAHEAD_DAYS).toString()
        if (pay.frequency != PayFrequency.SCHEDULE) return pay.paydays(from, through)
        followed ?: return emptyList()
        return CashFlow.upcomingDates(followed.dateValueJson, followed.nextDate, today, through).filter { it >= from }
    }

    fun plan(
        pay: PaySchedule,
        today: String,
        schedules: List<PlannedSchedule>,
        balances: Map<String, Long>,
    ): PaycheckPlan {
        val followed = schedules.firstOrNull { it.id == pay.scheduleId }
        val paydays = paydays(pay, today, followed).take(UPCOMING_PAYCHECKS + 1)
        val bounds = listOf(today) + paydays.ifEmpty { listOf(Day.parse(today).plus(IRREGULAR_DAYS).toString()) }
        val last = Day.parse(bounds.last()).plus(-1).toString()
        val outflows = schedules.filter { it.amountMinor < 0 && it.id != pay.scheduleId }
        val dated = outflows.map { it to CashFlow.upcomingDates(it.dateValueJson, it.nextDate, today, last) }
        val bills =
            dated.flatMap { (schedule, dates) ->
                schedule.categoryId
                    ?.let { category ->
                        dates.map { DueBill(schedule.id, schedule.name, category, it, -schedule.amountMinor) }
                    }.orEmpty()
            }
        val left = balances.mapValues { it.value.coerceAtLeast(0) }.toMutableMap()
        val periods =
            bounds.zipWithNext { start, end ->
                val due = bills.filter { it.date >= start && it.date < end }.sortedBy { it.date }
                val shares =
                    due.groupBy { it.categoryId }.mapNotNull { (category, owed) ->
                        val need = owed.sumOf { it.amountMinor }
                        val have = left[category] ?: 0
                        left[category] = (have - need).coerceAtLeast(0)
                        (need - have).takeIf { it > 0 }?.let { PaycheckShare(category, it, owed) }
                    }
                PayPeriod(start, end, shares)
            }
        return PaycheckPlan(
            periods.first(),
            periods.drop(1),
            dated.count { (schedule, dates) ->
                schedule.categoryId == null &&
                    dates.isNotEmpty()
            },
        )
    }

    /** What to add to each category now, earliest bill first, never more than [availableMinor] in all. */
    fun assignNow(
        period: PayPeriod,
        availableMinor: Long,
    ): List<Pair<String, Long>> {
        var left = availableMinor.coerceAtLeast(0)
        return period.shares.mapNotNull { share ->
            val added = minOf(share.amountMinor, left)
            left -= added
            (share.categoryId to added).takeIf { added > 0 }
        }
    }

    /** The months from [today]'s on, for a year, with an extra paycheck: a third when paid every two weeks or a fifth when paid weekly. */
    fun extraPaycheckMonths(
        pay: PaySchedule,
        today: String,
    ): List<String> {
        val usual =
            when (pay.frequency) {
                PayFrequency.WEEKLY -> 4
                PayFrequency.BIWEEKLY -> 2
                else -> return emptyList()
            }
        val start = Day.parse(today)
        val first = Day.of(start.year, start.month, 1)
        val end = Day.of(start.year + 1, start.month, 1).plus(-1)
        return pay
            .paydays(first.toString(), end.toString())
            .groupingBy(IsoText::month)
            .eachCount()
            .filter { it.value > usual }
            .keys
            .sorted()
    }
}
