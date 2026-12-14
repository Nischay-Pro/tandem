package app.tandemforactual.data.actual

import kotlin.math.max

/** The per-line processors of Actual's `CategoryTemplateContext` (`runSimple`, `runPeriodic`, `runBy`, …). */
internal class GoalTemplateRunners(
    private val budget: GoalTemplateBudget,
    private val category: GoalCategory,
    private val fromLastMonth: Long,
    private val limitAmount: Long,
) {
    fun run(
        template: GoalTemplate,
        availStart: Long,
    ): Long =
        when (template.type) {
            "simple" -> template.monthly?.let(budget::integer) ?: (limitAmount - fromLastMonth)
            "refill" -> limitAmount - fromLastMonth
            "copy" -> budget.value(ActualMonths.add(budget.month, -template.lookBack), "budget-${category.id}")
            "periodic" -> periodic(template)
            "spend" -> spend(template)
            "percentage" -> percentage(template, availStart)
            "average" -> average(template, categoryAverage(template.numMonths).toDouble(), 1)
            "weeklyAverage" -> weeklyAverage(template)
            else -> 0L
        }

    private fun periodic(template: GoalTemplate): Long {
        val amount = budget.integer(template.amount)
        val count = template.periodCount.toLong()
        val shift: (String) -> String =
            when (template.period) {
                "day" -> { date -> GoalMonths.addDays(date, minOf(count, MAX_PERIOD_DAYS)) }
                "week" -> { date -> GoalMonths.addDays(date, minOf(count * DAYS_PER_WEEK, MAX_PERIOD_DAYS)) }
                "month" -> { date -> ActualMonths.add(date, minOf(count, MAX_PERIOD_MONTHS).toInt()) }
                "year" -> { date -> ActualMonths.add(date, minOf(count * MONTHS_PER_YEAR, MAX_PERIOD_MONTHS).toInt()) }
                else -> throw GoalTemplateException("Unrecognized periodic period: ${template.period}")
            }
        var date = template.starting.ifEmpty { "${budget.month}-01" }
        while (budget.month > date) date = shift(date)
        if (GoalMonths.months(budget.month, date) < 0) return 0
        val nextMonth = ActualMonths.add(budget.month, 1)
        var toBudget = 0L
        while (date < nextMonth) {
            toBudget += amount
            date = shift(date)
        }
        return toBudget
    }

    private fun repeatMonths(template: GoalTemplate): Int? =
        (if (template.annual == true) (template.repeat ?: 1) * MONTHS_PER_YEAR else template.repeat)?.takeIf { it != 0 }

    private fun spend(template: GoalTemplate): Long {
        var fromMonth = template.from.orEmpty()
        var toMonth = template.month
        val repeat = repeatMonths(template)
        while (repeat != null && GoalMonths.months(toMonth, budget.month) < 0) {
            toMonth = ActualMonths.add(toMonth, repeat)
            fromMonth = ActualMonths.add(fromMonth, repeat)
        }
        var alreadyBudgeted = fromLastMonth
        var cursor = fromMonth
        var first = true
        while (GoalMonths.months(budget.month, cursor) > 0) {
            if (first) {
                alreadyBudgeted = budget.value(cursor, "leftover-${category.id}") - budget.value(cursor, "sum-amount-${category.id}")
                first = false
            } else {
                alreadyBudgeted += budget.value(cursor, "budget-${category.id}")
            }
            cursor = ActualMonths.add(cursor, 1)
        }
        val numMonths = GoalMonths.months(toMonth, budget.month)
        if (numMonths < 0) return 0
        return keepSetAside(jsMathRound((budget.integer(template.amount) - alreadyBudgeted).toDouble() / (numMonths + 1)).toLong())
    }

    /** Money already set aside beyond a `by` or `spend` target stays in the category. */
    private fun keepSetAside(amount: Long): Long =
        when (budget.legacy?.negativeTargets) {
            true -> amount
            else -> max(0L, amount)
        }

    private fun percentage(
        template: GoalTemplate,
        availStart: Long,
    ): Long {
        val month = if (template.previous) ActualMonths.add(budget.month, -1) else budget.month
        val name = template.category.lowercase()
        val income =
            when (name) {
                "all income" -> {
                    budget.value(month, "total-income")
                }

                "available funds" -> {
                    availStart
                }

                else -> {
                    val source = incomeCategories(budget.db).first { it.id == template.category || it.name.lowercase() == name }
                    budget.value(month, "sum-amount-${source.id}")
                }
            }
        return max(0L, jsMathRound(income * (template.percent / PERCENT)).toLong())
    }

    /** `runAverage`: a monthly average once, or a weekly one once per [occurrences] of its weekday in the month. */
    private fun average(
        template: GoalTemplate,
        spent: Double,
        occurrences: Int,
    ): Long {
        var average = kotlin.math.abs(spent)
        val adjustment = template.adjustment
        if (adjustment != null && template.adjustmentType == "percent") average *= 1 + adjustment / PERCENT
        if (adjustment != null && template.adjustmentType == "fixed") average += budget.integer(adjustment)
        return jsMathRound(average * occurrences).toLong()
    }

    private fun weeklyAverage(template: GoalTemplate): Long {
        val weekday = TEMPLATE_WEEKDAYS.indexOf(template.weekday)
        val start = GoalMonths.day("${budget.month}-01")
        val offset = (weekday - start.weekday % DAYS_PER_WEEK + DAYS_PER_WEEK) % DAYS_PER_WEEK
        val occurrences = if (offset < GoalMonths.days(budget.month) - FULL_WEEKS_DAYS) 5 else 4
        return average(template, categoryWeeklyAverage(template.numWeeks), occurrences)
    }

    /**
     * `getCategoryWeeklyAverage`: the category's spending over the [numWeeks] whole weeks before the month starts (or
     * before today, if sooner), skipping weeks before its first transaction.
     */
    private fun categoryWeeklyAverage(numWeeks: Int): Double {
        val monthStart = "${budget.month}-01"
        val endExclusive = if (monthStart < budget.today) monthStart else budget.today
        val end = GoalMonths.addDays(endExclusive, -1)
        val first =
            budget.db
                .first(
                    "SELECT MIN(t.date) AS date FROM v_transactions_internal_alive t LEFT JOIN accounts a ON a.id = t.account " +
                        "WHERE t.category = ? AND t.date <= ? AND a.offbudget = 0",
                    category.id,
                    ActualMonths.dateInt(end),
                )?.get("date")
                ?.let { ActualMonths.dateString((it as Number).toLong()) }
        if (first == null || first > end) return 0.0
        val weeks = minOf(numWeeks.toLong(), (GoalMonths.daysBetween(end, first) + DAYS_PER_WEEK) / DAYS_PER_WEEK)
        val total =
            budget.db
                .first(
                    "SELECT SUM(t.amount) AS amount FROM v_transactions_internal_alive t LEFT JOIN accounts a ON a.id = t.account " +
                        "WHERE t.category = ? AND t.date >= ? AND t.date <= ? AND a.offbudget = 0",
                    category.id,
                    ActualMonths.dateInt(GoalMonths.addDays(end, -(weeks * DAYS_PER_WEEK - 1))),
                    ActualMonths.dateInt(end),
                )?.get("amount") as Number?
        return (total?.toDouble() ?: 0.0) / weeks
    }

    /** `getCategoryAverage`: up to [maxMonths] months back from last month, not before the category's first activity. */
    private fun categoryAverage(maxMonths: Int): Long {
        val previous = ActualMonths.add(budget.month, -1)
        val first = if (previous >= budget.currentMonth) ActualMonths.add(budget.currentMonth, -1) else previous
        val end = ActualMonths.dbMonth(first)
        val activity =
            budget.db
                .first(
                    "SELECT MIN(month) AS month FROM (SELECT month FROM ${budget.table} WHERE category = ? AND month <= ? " +
                        "UNION ALL SELECT CAST(t.date / 100 AS INTEGER) AS month FROM v_transactions_internal_alive t " +
                        "LEFT JOIN accounts a ON a.id = t.account WHERE t.category = ? AND CAST(t.date / 100 AS INTEGER) <= ? " +
                        "AND a.offbudget = 0)",
                    category.id,
                    end,
                    category.id,
                    end,
                )?.get("month")
                ?.let { ActualMonths.fromDateInt((it as Number).toLong() * 100) }
        val months = mutableListOf<String>()
        var month = first
        while (months.size < maxMonths && (activity == null || month >= activity)) {
            months += month
            month = ActualMonths.add(month, -1)
        }
        if (months.isEmpty()) return 0
        return jsMathRound(months.sumOf { budget.value(it, "sum-amount-${category.id}") }.toDouble() / months.size).toLong()
    }

    /** `runBy`: every `by` template at once, spread over the nearest target month. */
    fun by(templates: List<GoalTemplate>): Long {
        val windows =
            templates.map { template ->
                var target = template.month
                val period = repeatMonths(template)
                while (period != null && GoalMonths.months(target, budget.month) < 0) target = ActualMonths.add(target, period)
                GoalMonths.months(target, budget.month) to period
            }
        val shortest = windows.minOf { it.first }
        val needed =
            templates.zip(windows).sumOf { (template, window) ->
                val (months, period) = window
                val amount = budget.integer(template.amount).toDouble()
                when {
                    months > shortest && period != null -> {
                        jsMathRound(amount / period * (period - months + shortest).coerceAtLeast(0)).toLong()
                    }

                    months > shortest -> {
                        jsMathRound(amount / (months + 1) * (shortest + 1)).toLong()
                    }

                    else -> {
                        amount.toLong()
                    }
                }
            }
        return keepSetAside(jsMathRound((needed - fromLastMonth).toDouble() / (shortest + 1)).toLong())
    }

    private companion object {
        const val FULL_WEEKS_DAYS = 28L
        const val DAYS_PER_WEEK = 7L
        const val MONTHS_PER_YEAR = 12
        const val MAX_PERIOD_MONTHS = 12_000L
        const val MAX_PERIOD_DAYS = 366_000L
        const val PERCENT = 100.0
    }
}

internal fun incomeCategories(db: ActualDatabase): List<GoalCategory> =
    db
        .query("SELECT * FROM categories WHERE tombstone = 0 ORDER BY sort_order, id")
        .filter { truthy(it["is_income"]) }
        .map { GoalCategory(it["id"] as String, it["name"] as String, true) }
