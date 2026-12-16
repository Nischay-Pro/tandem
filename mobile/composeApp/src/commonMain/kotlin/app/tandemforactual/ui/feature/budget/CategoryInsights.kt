package app.tandemforactual.ui.feature.budget

import app.tandemforactual.ui.core.PERCENT
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.daysInMonth
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_last_month_less
import app.tandemforactual.ui.generated.resources.budget_last_month_more
import app.tandemforactual.ui.generated.resources.budget_last_month_same
import app.tandemforactual.ui.generated.resources.budget_last_month_spent
import app.tandemforactual.ui.generated.resources.budget_over_budget
import app.tandemforactual.ui.generated.resources.budget_pace_ahead
import app.tandemforactual.ui.generated.resources.budget_pace_left_per_day
import app.tandemforactual.ui.generated.resources.budget_pace_left_today
import app.tandemforactual.ui.generated.resources.budget_pace_more_than_available
import app.tandemforactual.ui.generated.resources.budget_pace_on_track
import kotlin.math.roundToLong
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

/** [partMinor] as a whole percent of [wholeMinor], unclamped and rounded down so it reads 100 only once reached. */
internal fun wholePercentOf(
    partMinor: Long,
    wholeMinor: Long,
): Long {
    val part = partMinor.coerceAtLeast(0L)
    return when {
        wholeMinor > 0L -> part / wholeMinor * PERCENT + part % wholeMinor * PERCENT / wholeMinor
        part > 0L -> PERCENT.toLong()
        else -> 0L
    }
}

/** Share of a category's money spent as a whole percent, past 100 when overspent. */
internal fun categorySpentPercent(
    balanceMinor: Long,
    activityMinor: Long,
): Long = wholePercentOf(categorySpentMinor(activityMinor), categoryFundsMinor(balanceMinor, activityMinor))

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

internal fun categoryPaceDetail(
    pace: CategoryPace,
    format: (Long) -> String,
): UiText =
    when {
        pace.status == CategoryPaceStatus.OVER -> uiText(Res.string.budget_pace_more_than_available, format(-pace.remainingMinor))
        pace.daysLeft == 0 -> uiText(Res.string.budget_pace_left_today, format(pace.remainingMinor))
        else -> uiText(Res.string.budget_pace_left_per_day, format(pace.remainingMinor), format(perDayMinor(pace)))
    }

/** What's left spread over the rest of the month, counting today, to the nearest cent. */
private fun perDayMinor(pace: CategoryPace): Long = (pace.remainingMinor.toDouble() / (pace.daysLeft + 1)).roundToLong()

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

/** Offer to plan last month's spending for a spending category that has no plan yet this month or later. */
internal fun canQuickAssign(
    isIncome: Boolean,
    readOnly: Boolean,
    assignedMinor: Long,
    lastMonthSpentMinor: Long,
    monthIsCurrentOrLater: Boolean,
): Boolean = !isIncome && !readOnly && assignedMinor == 0L && lastMonthSpentMinor > 0 && monthIsCurrentOrLater
