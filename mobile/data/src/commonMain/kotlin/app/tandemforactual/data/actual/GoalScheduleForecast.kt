package app.tandemforactual.data.actual

import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.json.intOrNull
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * Actual 26.12's `schedule-template.ts` (`runScheduleForecast`): `full` schedules are budgeted in the month they fall
 * due; the others share one contribution that keeps the category's balance from going negative over the next five
 * years of bills, counting what was already paid or spent.
 */
internal class GoalScheduleForecast(
    private val budget: GoalTemplateBudget,
    private val category: GoalCategory,
) {
    internal class Entry(
        val template: GoalTemplate,
        val scheduleId: String,
        val target: Long,
        val perOccurrence: Long,
        val nextDate: String,
        val storedNextDate: String?,
        val interval: Int,
        val frequency: String?,
        val months: Int,
        val completed: Boolean,
        private val config: RecurConfig?,
        private val date: String?,
    ) {
        val repeat get() = config != null
        val isPastDue get() = months < 0
        private val cache = HashMap<Pair<String, String>, List<String>>()

        /** `getOccurrencesBetween`: the schedule's dates in [start, end). */
        fun occurrences(
            start: String,
            end: String,
        ): List<String> =
            cache.getOrPut(start to end) {
                when (config) {
                    null -> listOfNotNull(date?.takeIf { it >= start && it < end })
                    else -> ActualRecurrence.occurrencesBetween(config, Day.parse(start), Day.parse(end), Int.MAX_VALUE).map(Day::toString)
                }
            }
    }

    /** The amount to add to this priority's budget, starting from [balance]. */
    fun run(
        templates: List<GoalTemplate>,
        balance: Long,
    ): Long {
        val entries = templates.filter { it.type == "schedule" }.mapNotNull(::entry)
        val fullEntries = entries.filter { (budget.tracking || it.template.full) && !it.isPastDue && !it.completed }
        val smoothEntries = if (budget.tracking) emptyList() else entries.filter { !it.template.full || it.completed }
        val full = fullEntries.sumOf { if (it.months == 0) it.target else 0L }
        if (smoothEntries.isEmpty()) return full
        val outflow = GoalScheduleOutflow(budget, category, smoothEntries, fullEntries).monthly()
        val steadyRate = max(0.0, ceil(smoothEntries.sumOf { monthlyRate(it) }))
        return full + solveForecast(balance.toDouble(), outflow, steadyRate).toLong()
    }

    /** `getMonthlyRate`: what a schedule costs a month in the long run. */
    private fun monthlyRate(entry: Entry): Double {
        if (!entry.repeat || entry.completed) return 0.0
        return when (entry.frequency) {
            "daily" -> {
                entry.perOccurrence * CivilCalendar.AVERAGE_DAYS_PER_YEAR / MONTHS_PER_YEAR / entry.interval
            }

            "weekly" -> {
                entry.perOccurrence * CivilCalendar.AVERAGE_DAYS_PER_YEAR / DAYS_PER_WEEK / MONTHS_PER_YEAR / entry.interval
            }

            else -> {
                val months = MONTHS_PER_YEAR * entry.interval
                val from = ActualMonths.add(entry.nextDate, 1)
                val count = entry.occurrences("$from-01", "${ActualMonths.add(from, months)}-01").size
                entry.perOccurrence.toDouble() * count / months
            }
        }
    }

    /** `createScheduleList` for one template; null for a schedule with no date to forecast. */
    private fun entry(template: GoalTemplate): Entry? {
        val row = checkNotNull(scheduleRow(template))
        val rule =
            ActualRules.load(budget.db.query("SELECT * FROM rules WHERE id = ?", row["rule"]), emptyMap()).firstOrNull()
                ?: throw GoalTemplateException("Schedule ${template.name} has no rule")
        val conditions = rule.getValue("conditions").jsonArray.map { it.jsonObject }
        val dateValue = conditions.firstOrNull { it.text("field") == "date" && it.text("op") in setOf("is", "isapprox") }?.get("value")
        val config = (dateValue as? JsonObject)?.takeIf { it["frequency"] != null }?.let { RecurConfig.parse(it, budget.db.rule) }
        val date = (dateValue as? JsonPrimitive)?.contentOrNull
        val nextDate =
            when (config) {
                null -> date
                else -> ActualRecurrence.nextDate(config, GoalMonths.day(budget.month))?.toString()
            } ?: return null
        val amount = scheduleAmount(template, conditions)
        val perOccurrence = (if (category.isIncome) 1 else -1) * ruleAmount(rule.text("id").orEmpty(), amount, nextDate)
        val months = GoalMonths.months(nextDate, budget.month)
        val completed = truthy(row["completed"])
        val monthly = if (config != null && !completed && months >= 0) monthlyTarget(config, months, perOccurrence) else perOccurrence
        return Entry(
            template = template,
            scheduleId = row["id"] as String,
            target = monthly,
            perOccurrence = perOccurrence,
            nextDate = nextDate,
            storedNextDate = (row["next_date"] as Number?)?.let { ActualMonths.dateString(it.toLong()) },
            interval = ((dateValue as? JsonObject)?.get("interval") as? JsonPrimitive)?.intOrNull?.takeIf { it != 0 } ?: 1,
            frequency = config?.let { dateValue.text("frequency") },
            months = months,
            completed = completed,
            config = config,
            date = date,
        )
    }

    /** The schedule and its stored next date, as the `v_schedules` view works it out. */
    private fun scheduleRow(template: GoalTemplate): Row? =
        budget.db.first(
            "SELECT s.id AS id, s.rule AS rule, s.completed AS completed, " +
                "CASE WHEN nd.local_next_date_ts = nd.base_next_date_ts THEN nd.local_next_date ELSE nd.base_next_date END AS next_date " +
                "FROM schedules s LEFT JOIN schedules_next_date nd ON nd.schedule_id = s.id " +
                "WHERE ${if (template.scheduleId != null) "s.id = ?" else "TRIM(s.name) = ?"} AND s.tombstone = 0",
            template.scheduleId ?: template.name?.trim(),
        )

    /** The amount condition with any adjustment; 0, unadjusted, for a schedule whose rule lost its amount. */
    private fun scheduleAmount(
        template: GoalTemplate,
        conditions: List<JsonObject>,
    ): Long {
        val condition =
            conditions.firstOrNull { it.text("field") == "amount" && it.text("op") in setOf("is", "isapprox", "isbetween") }
                ?: return 0
        val value = condition["value"]
        var amount =
            when (value) {
                is JsonObject -> jsMathRound(value.number("num1") + value.number("num2")) / 2
                else -> (value as? JsonPrimitive)?.doubleOrNull ?: 0.0
            }
        val adjustment = template.adjustment
        if (adjustment != null && template.adjustmentType == "percent") amount *= 1 + adjustment / PERCENT
        if (adjustment != null && template.adjustmentType == "fixed") amount += (if (amount < 0) -1 else 1) * budget.integer(adjustment)
        return jsMathRound(amount).toLong()
    }

    /** The schedule's rule run on a stand-in payment with no category; a split for this category counts only its own lines. */
    @Suppress("UNCHECKED_CAST")
    private fun ruleAmount(
        ruleId: String,
        amount: Long,
        date: String,
    ): Long {
        val transaction = linkedMapOf<String, Any?>("amount" to amount, "subtransactions" to emptyList<Any>(), "date" to date)
        val result = ActualRuleEngine(budget.db) { error("A goal template never creates payees") }.execRule(ruleId, transaction)
        val lines = (result?.get("subtransactions") as? List<Map<String, Any?>>).orEmpty().filter { it["category"] == category.id }
        if (lines.isNotEmpty()) return lines.sumOf { (it["amount"] as Number).toLong() }
        return (result?.get("amount") as? Number)?.toLong() ?: amount
    }

    /** A repeating schedule's total for every occurrence that falls before the month after its next one. */
    private fun monthlyTarget(
        config: RecurConfig,
        months: Int,
        target: Long,
    ): Long {
        val nextMonth = ActualMonths.add(budget.month, months + 1)
        var base = ActualRecurrence.nextDate(config, GoalMonths.day(budget.month), noSkipWeekend = true)
        var monthly = 0L
        while (base != null && ActualRecurrence.nextDate(config, base).toString() < nextMonth) {
            monthly -= target
            val current = base
            base = ActualRecurrence.nextDate(config, current.plus(1), noSkipWeekend = true)?.takeIf { it != current }
        }
        return -monthly
    }

    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.number(key: String) = (this[key] as? JsonPrimitive)?.doubleOrNull ?: 0.0

    private companion object {
        const val DAYS_PER_WEEK = 7
        const val MONTHS_PER_YEAR = 12
        const val PERCENT = 100.0
    }
}

/**
 * `solveForecast`: the smallest whole-cent contribution this month that, with the steady rate after it, never lets the
 * projected balance go negative: either using up a surplus, or catching up through a month whose bills reach the steady
 * rate, falling back to any month only when none does.
 */
internal fun solveForecast(
    startingBalance: Double,
    monthlyOutflow: LongArray,
    steadyRate: Double,
): Double {
    val months = monthlyOutflow.size
    val cumsum = DoubleArray(months)
    var total = 0.0
    monthlyOutflow.forEachIndexed { i, outflow ->
        total += outflow
        cumsum[i] = total
    }
    val ahead = DoubleArray(months) { cumsum[it] - steadyRate * (it + 1) }
    val surplus = startingBalance - max(0.0, ahead.max())
    var best = if (surplus > 0) max(0.0, steadyRate - surplus) else Double.POSITIVE_INFINITY
    val neededAfter = DoubleArray(months)
    var laterAhead = Double.NEGATIVE_INFINITY
    for (i in months - 1 downTo 0) {
        neededAfter[i] = max(0.0, laterAhead - ahead[i])
        laterAhead = max(laterAhead, ahead[i])
    }
    var fallback = Double.POSITIVE_INFINITY
    var coversSoFar = 0.0
    for (k in 0 until months) {
        coversSoFar = max(coversSoFar, ceil((cumsum[k] - startingBalance) / (k + 1)))
        val contribution = max(coversSoFar, ceil((cumsum[k] + neededAfter[k] - startingBalance) / (k + 1)))
        if (monthlyOutflow[k] >= steadyRate) best = minOf(best, contribution) else fallback = minOf(fallback, contribution)
    }
    return if (best < Double.POSITIVE_INFINITY) best else fallback
}

/** Index of the first date in ascending [dates] that is not before [day]. */
internal fun firstIndexFrom(
    dates: List<String>,
    day: String,
): Int {
    var low = 0
    var high = dates.size
    while (low < high) {
        val mid = (low + high) ushr 1
        if (dates[mid] < day) low = mid + 1 else high = mid
    }
    return low
}

/** The occurrence nearest [date] in ascending [dates]; on a tie, the later one. */
internal fun nearestOccurrence(
    dates: List<String>,
    date: String,
): String {
    val low = firstIndexFrom(dates, date)

    fun distance(index: Int) = abs(GoalMonths.daysBetween(date, dates[index]))
    return if (low == dates.size || (low > 0 && distance(low - 1) < distance(low))) dates[low - 1] else dates[low]
}
