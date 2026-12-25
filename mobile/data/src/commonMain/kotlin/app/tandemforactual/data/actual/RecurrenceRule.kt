package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private val WEEKDAYS = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")

private const val DAILY = "daily"

private const val WEEKLY = "weekly"

private const val MONTHLY = "monthly"

private const val YEARLY = "yearly"

private const val DAY_PATTERN = "day"

private val FREQUENCIES = setOf(DAILY, WEEKLY, MONTHLY, YEARLY)

/**
 * [json] read as a [RecurConfig] when [RecurConfig.parse] and [RecurrenceRule.of] can both read it: a known frequency,
 * real start and end dates, and patterns with a number and, for a monthly rule, `day` or a weekday. Otherwise null.
 */
internal fun readableRecurConfig(json: JsonObject): RecurConfig? {
    fun text(key: String) = (json[key] as? JsonPrimitive)?.contentOrNull
    val frequency = text("frequency")
    val dated = text("start")?.let(::isIsoDate) == true && (text("endMode") != "on_date" || text("endDate")?.let(::isIsoDate) != false)
    val patterns = (json["patterns"] as? JsonArray).orEmpty()
    val readable = frequency in FREQUENCIES && dated && patterns.all { readablePattern(it, frequency == MONTHLY) }
    return if (readable) RecurConfig.parseRecord(json) else null
}

private fun readablePattern(
    pattern: JsonElement,
    monthly: Boolean,
): Boolean {
    val fields = pattern as? JsonObject ?: return false
    val type = (fields["type"] as? JsonPrimitive)?.content ?: return false
    if ((fields["value"] as? JsonPrimitive)?.content?.toIntOrNull() == null) return false
    return !monthly || type == DAY_PATTERN || WEEKDAYS.any { it.take(2) == type.take(2).lowercase() }
}

/**
 * One `@rschedule/core` recurrence rule of a [RecurConfig]: a monthly config with both day and weekday patterns becomes
 * two rules whose occurrences are joined.
 */
internal class RecurrenceRule private constructor(
    val config: RecurConfig,
    private val days: List<Int> = emptyList(),
    private val weekdays: List<Pair<Int, Int>> = emptyList(),
    private val lastDayMonths: Set<Int> = emptySet(),
) {
    fun occurrences(from: Day): Sequence<Day> =
        sequence {
            var produced = 0
            var period = if (config.count == null) periodOf(from) else 0L
            var empty = 0
            while (empty < MAX_EMPTY_PERIODS) {
                val days = candidates(period++).filter { it >= config.start }
                empty = if (days.isEmpty()) empty + 1 else 0
                for (day in days) {
                    if (config.end != null && day > config.end) return@sequence
                    if (day >= from) yield(day)
                    produced++
                    if (config.count != null && produced >= config.count) return@sequence
                }
            }
        }

    /** The final occurrence of a rule that ends, searching back from its end date. */
    fun last(): Day? {
        if (config.count != null) return occurrences(config.start).lastOrNull()
        val end = config.end ?: return null
        return generateSequence(periodOf(end)) { it - 1 }
            .takeWhile { it >= 0 }
            .firstNotNullOfOrNull { period -> candidates(period).filter { it >= config.start && it <= end }.maxOrNull() }
    }

    /** The period [day] falls in, so a search can start there instead of at the schedule's first period. */
    private fun periodOf(day: Day): Long {
        val start = config.start
        val units =
            when (config.frequency) {
                DAILY -> day.epoch - start.epoch
                WEEKLY -> (day.epoch - start.epoch).floorDiv(DAYS_PER_WEEK)
                MONTHLY -> monthIndex(day.year, day.month) - monthIndex(start.year, start.month)
                else -> day.year - start.year
            }
        return maxOf(0L, units.floorDiv(config.interval.toLong()))
    }

    private fun candidates(period: Long): List<Day> {
        val start = config.start
        val step = period * config.interval
        return when (config.frequency) {
            DAILY -> listOf(start.plus(step))
            WEEKLY -> listOf(start.plus(step * DAYS_PER_WEEK))
            YEARLY -> yearlyCandidates(start.year + step)
            else -> monthlyCandidates(monthIndex(start.year, start.month) + step)
        }
    }

    private fun yearlyCandidates(year: Long): List<Day> {
        val start = config.start
        val exact = dayIfInMonth(year, start.month, start.dayOfMonth)
        val clamped = config.shortMonths == ShortMonths.LAST_DAY && start.month == FEBRUARY && start.dayOfMonth == LEAP_DAY
        return listOfNotNull(exact, if (clamped) Day.of(year, FEBRUARY, daysInMonth(year, FEBRUARY)) else null).distinct()
    }

    private fun monthlyCandidates(index: Long): List<Day> {
        val year = index.floorDiv(MONTHS_PER_YEAR)
        val month = index.mod(MONTHS_PER_YEAR) + 1
        val last = daysInMonth(year, month)
        return when {
            days.isNotEmpty() -> {
                val exact = days.mapNotNull { value -> dayIfInMonth(year, month, if (value > 0) value.toLong() else last + value + 1) }
                if (month.toInt() in lastDayMonths) exact + Day.of(year, month, last) else exact
            }

            weekdays.isNotEmpty() -> {
                weekdays.mapNotNull { (weekday, nth) -> nthWeekday(year, month, weekday, nth) }
            }

            else -> {
                listOfNotNull(dayIfInMonth(year, month, config.start.dayOfMonth))
            }
        }.distinct().sorted()
    }

    private fun unbounded() = RecurrenceRule(config.copy(count = null), days, weekdays, lastDayMonths)

    private fun bounded(end: Day) = RecurrenceRule(config.copy(count = null, end = end), days, weekdays, lastDayMonths)

    companion object {
        const val WEEKEND_PAD = 3L
        private const val MAX_EMPTY_PERIODS = 5_000
        private const val DAYS_PER_WEEK = 7L
        private const val MONTHS_PER_YEAR = 12L
        private const val FEBRUARY = 2L
        private const val LEAP_DAY = 29L
        private const val FIRST_SHORT_DAY = 29
        private const val LONGEST_MONTH = 31
        private const val LAST_DAY_OF_MONTH = -1
        private val THIRTY_DAY_MONTHS = setOf(2, 4, 6, 9, 11)
        private val FEBRUARY_ONLY = setOf(2)

        fun of(config: RecurConfig): List<RecurrenceRule> {
            if (config.frequency !in FREQUENCIES) error("Invalid recurring date config")
            val rules = patternRules(config)
            val count = config.count
            val end = if (config.shortMonths == ShortMonths.LAST_DAY && count != null && rules.size > 1) combinedEnd(rules, count) else null
            return if (end == null) rules else rules.map { it.bounded(end) }
        }

        /** The date of the [count]th occurrence of [rules] taken together, which is where each of them has to stop. */
        private fun combinedEnd(
            rules: List<RecurrenceRule>,
            count: Int,
        ): Day? =
            rules
                .flatMap {
                    it
                        .unbounded()
                        .occurrences(it.config.start)
                        .take(count)
                        .toList()
                }.distinct()
                .sorted()
                .take(count)
                .lastOrNull()

        private fun patternRules(config: RecurConfig): List<RecurrenceRule> =
            when {
                config.frequency != MONTHLY -> listOf(RecurrenceRule(config))
                config.patterns.isEmpty() -> listOf(bareMonthlyRule(config))
                else -> patternedMonthlyRules(config)
            }

        /** A monthly rule with no patterns repeats the start's day, which a short month takes the last day for from 27.1. */
        private fun bareMonthlyRule(config: RecurConfig): RecurrenceRule {
            val start = config.start.dayOfMonth.toInt()
            return if (config.shortMonths == ShortMonths.LAST_DAY && start >= FIRST_SHORT_DAY) {
                RecurrenceRule(config, days = listOf(start), lastDayMonths = lastDayMonths(listOf(start)))
            } else {
                RecurrenceRule(config)
            }
        }

        private fun patternedMonthlyRules(config: RecurConfig): List<RecurrenceRule> {
            val clamps = config.shortMonths == ShortMonths.LAST_DAY
            val days = config.patterns.filter { it.first == DAY_PATTERN }.map { it.second }
            val names = config.patterns.filter { it.first != DAY_PATTERN }.map { (type, nth) -> weekdayNumber(type) to nth }
            return listOfNotNull(
                days.takeIf { it.isNotEmpty() }?.let {
                    RecurrenceRule(config, days = it, lastDayMonths = if (clamps) lastDayMonths(it) else emptySet())
                },
                names.takeIf { it.isNotEmpty() }?.let { RecurrenceRule(config, weekdays = it) },
            )
        }

        /** The months whose last day also counts: those too short for a day of [days], unless the last day is asked for already. */
        private fun lastDayMonths(days: List<Int>): Set<Int> =
            if (LAST_DAY_OF_MONTH in days) {
                emptySet()
            } else {
                days.filter { it >= FIRST_SHORT_DAY }.flatMap { if (it == LONGEST_MONTH) THIRTY_DAY_MONTHS else FEBRUARY_ONLY }.toSet()
            }

        /** 1 = Monday … 7 = Sunday, matched on the first two letters like `@rschedule/core`. */
        private fun weekdayNumber(type: String): Int {
            val code = type.take(2).lowercase()
            return WEEKDAYS.indexOfFirst { it.take(2) == code }.takeIf { it >= 0 }?.plus(1) ?: error("Invalid recurring date config")
        }

        private fun monthIndex(
            year: Long,
            month: Long,
        ): Long = year * MONTHS_PER_YEAR + (month - 1)

        private fun dayIfInMonth(
            year: Long,
            month: Long,
            day: Long,
        ): Day? = if (day in 1..daysInMonth(year, month)) Day.of(year, month, day) else null

        /** The [nth] [weekday] of the month, counted from its end when negative. */
        private fun nthWeekday(
            year: Long,
            month: Long,
            weekday: Int,
            nth: Int,
        ): Day? {
            val first = Day.of(year, month, 1)
            val matching = (0 until daysInMonth(year, month)).map { first.plus(it) }.filter { it.weekday == weekday }
            return when {
                nth > 0 -> matching.getOrNull(nth - 1)
                nth < 0 -> matching.getOrNull(matching.size + nth)
                else -> null
            }
        }
    }
}
