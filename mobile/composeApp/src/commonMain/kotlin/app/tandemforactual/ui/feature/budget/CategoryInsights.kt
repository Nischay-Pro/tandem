package app.tandemforactual.ui.feature.budget

import app.tandemforactual.data.planning.CashFlow
import app.tandemforactual.ui.core.ACTIVITY_FIELD
import app.tandemforactual.ui.core.ASSIGNED_FIELD
import app.tandemforactual.ui.core.BUDGETED_FIELD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CATEGORY_GROUPS_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.SPENT_FIELD
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.daysInMonth
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_last_month_less
import app.tandemforactual.ui.generated.resources.budget_last_month_more
import app.tandemforactual.ui.generated.resources.budget_last_month_same
import app.tandemforactual.ui.generated.resources.budget_last_month_spent
import app.tandemforactual.ui.generated.resources.budget_over_budget
import app.tandemforactual.ui.generated.resources.budget_pace_ahead
import app.tandemforactual.ui.generated.resources.budget_pace_left_per_day
import app.tandemforactual.ui.generated.resources.budget_pace_left_today
import app.tandemforactual.ui.generated.resources.budget_pace_more_than_assigned
import app.tandemforactual.ui.generated.resources.budget_pace_on_track
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import org.jetbrains.compose.resources.StringResource

internal enum class CategoryPaceStatus(
    val title: StringResource,
) {
    ON_TRACK(Res.string.budget_pace_on_track),
    AHEAD(Res.string.budget_pace_ahead),
    OVER(Res.string.budget_over_budget),
}

internal data class CategoryPace(
    val status: CategoryPaceStatus,
    val spentMinor: Long,
    val remainingMinor: Long,
    val daysLeft: Int,
)

private const val AHEAD_TOLERANCE = 1.1

/** Money a category had for the month: the assigned amount plus anything carried in from last month. */
internal fun categoryFundsMinor(
    balanceMinor: Long,
    activityMinor: Long,
): Long = balanceMinor - activityMinor

/** Net spending in a category; refunds offset it and never count as spending. */
internal fun categorySpentMinor(activityMinor: Long): Long = (-activityMinor).coerceAtLeast(0)

/** The month's activity as shown beside a category: what income received, or the net spent. */
internal fun categoryActivityShownMinor(
    activityMinor: Long,
    isIncome: Boolean,
): Long = if (isIncome) kotlin.math.abs(activityMinor) else categorySpentMinor(activityMinor)

/** Share of an income category's expected money received so far. */
internal fun incomeProgress(
    receivedMinor: Long,
    expectedMinor: Long,
): Float =
    when {
        expectedMinor > 0L -> (receivedMinor.toDouble() / expectedMinor.toDouble()).toFloat().coerceIn(0f, 1f)
        receivedMinor > 0L -> 1f
        else -> 0f
    }

/** Share of a category's money already spent, for its progress bar. */
internal fun categoryProgress(
    balanceMinor: Long,
    activityMinor: Long,
): Float {
    val funds = categoryFundsMinor(balanceMinor, activityMinor)
    val spent = categorySpentMinor(activityMinor)
    return when {
        funds > 0L -> (spent.toDouble() / funds.toDouble()).toFloat().coerceIn(0f, 1f)
        spent > 0L -> 1f
        else -> 0f
    }
}

/** How spending compares with an even spread of the category's money through the month. */
internal fun categoryPace(
    fundsMinor: Long,
    activityMinor: Long,
    dayOfMonth: Int,
    daysInMonth: Int,
): CategoryPace? {
    if (fundsMinor <= 0 || daysInMonth <= 0 || dayOfMonth !in 1..daysInMonth) return null
    val spent = categorySpentMinor(activityMinor)
    val expected = fundsMinor.toDouble() * dayOfMonth / daysInMonth
    val status =
        when {
            spent > fundsMinor -> CategoryPaceStatus.OVER
            spent > expected * AHEAD_TOLERANCE -> CategoryPaceStatus.AHEAD
            else -> CategoryPaceStatus.ON_TRACK
        }
    return CategoryPace(status, spent, fundsMinor - spent, daysInMonth - dayOfMonth)
}

/** Money spent in one category in an Actual budget month record, or null when the category isn't there. */
internal fun categorySpendingInMonth(
    budgetMonthJson: String?,
    categoryId: String,
): Long? {
    val category = monthCategory(budgetMonthJson, categoryId) ?: return null
    val activity =
        (category[SPENT_FIELD] as? JsonPrimitive)?.longOrNull ?: (category[ACTIVITY_FIELD] as? JsonPrimitive)?.longOrNull ?: return null
    return (-activity).coerceAtLeast(0)
}

/** What one category was assigned in an Actual budget month record, or null when the category isn't there. */
internal fun categoryAssignedInMonth(
    budgetMonthJson: String?,
    categoryId: String,
): Long? {
    val category = monthCategory(budgetMonthJson, categoryId) ?: return null
    return (category[BUDGETED_FIELD] as? JsonPrimitive)?.longOrNull ?: (category[ASSIGNED_FIELD] as? JsonPrimitive)?.longOrNull
}

private fun monthCategory(
    budgetMonthJson: String?,
    categoryId: String,
): JsonObject? {
    val month = budgetMonthJson?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: return null
    return (month[CATEGORY_GROUPS_FIELD] as? JsonArray)
        .orEmpty()
        .mapNotNull { it as? JsonObject }
        .flatMap { (it[CATEGORIES_FIELD] as? JsonArray).orEmpty().mapNotNull { category -> category as? JsonObject } }
        .firstOrNull { (it[ID_FIELD] as? JsonPrimitive)?.contentOrNull == categoryId }
}

internal fun previousMonthId(monthId: String): String? {
    val year = monthId.substringBefore('-').toIntOrNull() ?: return null
    val month = monthId.substringAfter('-', "").toIntOrNull()?.takeIf { it in 1..12 } ?: return null
    return if (month == 1) "${(year - 1).toString().padStart(4, '0')}-12" else "$year-${(month - 1).toString().padStart(2, '0')}"
}

internal fun categoryPaceDetail(
    pace: CategoryPace,
    format: (Long) -> String,
): UiText =
    when {
        pace.status == CategoryPaceStatus.OVER -> uiText(Res.string.budget_pace_more_than_assigned, format(-pace.remainingMinor))
        pace.daysLeft == 0 -> uiText(Res.string.budget_pace_left_today, format(pace.remainingMinor))
        else -> uiText(Res.string.budget_pace_left_per_day, format(pace.remainingMinor), format(pace.remainingMinor / (pace.daysLeft + 1)))
    }

/** Last month's spending, compared with this month once this month is over. */
internal fun lastMonthSpendingDetail(
    lastMonthMinor: Long,
    thisMonthMinor: Long,
    thisMonthComplete: Boolean,
    format: (Long) -> String,
): UiText {
    val spent = format(lastMonthMinor)
    if (!thisMonthComplete) return uiText(Res.string.budget_last_month_spent, spent)
    val difference = thisMonthMinor - lastMonthMinor
    return when {
        difference > 0 -> uiText(Res.string.budget_last_month_more, spent, format(difference))
        difference < 0 -> uiText(Res.string.budget_last_month_less, spent, format(-difference))
        else -> uiText(Res.string.budget_last_month_same, spent)
    }
}

internal data class StillToSpend(
    val totalMinor: Long,
    val perDayMinor: Long,
)

/** What's left in expense categories this month, ignoring overspent ones, spread over the remaining days including today. */
internal fun stillToSpend(
    groups: List<LiveCategoryGroupSummary>,
    dayOfMonth: Int,
    daysInMonth: Int,
): StillToSpend? {
    if (daysInMonth <= 0 || dayOfMonth !in 1..daysInMonth) return null
    val total = groups.filterNot { it.isIncome }.flatMap { it.categories }.sumOf { it.balanceMinor.coerceAtLeast(0) }
    return StillToSpend(total, total / (daysInMonth - dayOfMonth + 1))
}

internal data class BillsStillDue(
    val totalMinor: Long,
    val overdueMinor: Long,
)

/**
 * Scheduled payments still due from [today] to the end of its month, which what's left to spend has to cover, counted
 * the way cash flow counts them: an overdue schedule's missed payment once today, then each occurrence after. A schedule
 * with an amount range counts its larger payment. [BillsStillDue.overdueMinor] is the part already overdue.
 */
internal fun billsStillDue(
    schedules: List<LiveScheduleSummary>,
    today: String,
): BillsStillDue {
    val monthEnd = "${today.take(7)}-${daysInMonth(today.take(4).toInt(), today.substring(5, 7).toInt())}"
    val bills =
        schedules.map { schedule ->
            val amount = schedule.amountMinor ?: schedule.amountRangeMinor?.let { (low, high) -> minOf(low, high) } ?: 0
            val payment = -amount.coerceAtMost(0)
            val dates = CashFlow.upcomingDates(schedule.dateValueJson, schedule.nextDate, today, monthEnd)
            payment * dates.size to if (CashFlow.isOverdue(schedule.nextDate, today)) payment else 0L
        }
    return BillsStillDue(bills.sumOf { it.first }, bills.sumOf { it.second })
}

/** Offer to plan last month's spending for a spending category that has no plan yet this month or later. */
internal fun canQuickAssign(
    isIncome: Boolean,
    readOnly: Boolean,
    assignedMinor: Long,
    lastMonthSpentMinor: Long,
    monthIsCurrentOrLater: Boolean,
): Boolean = !isIncome && !readOnly && assignedMinor == 0L && lastMonthSpentMinor > 0 && monthIsCurrentOrLater
