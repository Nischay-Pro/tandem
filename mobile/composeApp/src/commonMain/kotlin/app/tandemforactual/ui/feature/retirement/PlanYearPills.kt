package app.tandemforactual.ui.feature.retirement

import androidx.compose.runtime.Composable
import app.tandemforactual.data.planning.AccountMovement
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.ui.core.format.CalendarDate
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatDate
import app.tandemforactual.ui.core.format.parseIsoDate
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.previousIsoDate
import app.tandemforactual.ui.core.format.transactionIsoDate
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_plan_year_dates
import app.tandemforactual.ui.generated.resources.retirement_year_last
import app.tandemforactual.ui.generated.resources.retirement_year_next
import app.tandemforactual.ui.generated.resources.retirement_year_this
import app.tandemforactual.ui.generated.resources.retirement_years_ago
import org.jetbrains.compose.resources.stringResource

/** Plan years with movements, as steps back from the one each plan is in on [today]: 0, then -1, -2 and so on. */
internal fun earlierPlanYearSteps(
    profiles: List<RetirementProfile>,
    movements: Map<String, List<AccountMovement>>,
    today: String,
): List<Int> {
    val steps =
        profiles.flatMap { profile ->
            val plan = RetirementPlans.byId(profile.planId)!!
            profile.accountIds.flatMap { movements[it].orEmpty() }.map { plan.planYear(it.date) - plan.planYear(today) }
        }
    return (steps + 0).filter { it <= 0 }.distinct().sortedDescending()
}

/** A year pill [step] plan years from each plan's current one: This year, Last year, Next year or 2 years ago. */
internal fun planYearPillLabel(step: Int): UiText =
    when (step) {
        0 -> uiText(Res.string.retirement_year_this)
        -1 -> uiText(Res.string.retirement_year_last)
        1 -> uiText(Res.string.retirement_year_next)
        else -> pluralUiText(Res.plurals.retirement_years_ago, -step, -step)
    }

/** The first and last day of [plan]'s [year]; the last is the day before the next plan year starts. */
internal fun planYearSpan(
    plan: RetirementPlan,
    year: Int,
): Pair<CalendarDate, CalendarDate> {
    val (startMonth, startDay) = plan.yearStart(year)
    val (nextMonth, nextDay) = plan.yearStart(year + 1)
    val (endYear, endMonth, endDay) = parseIsoDate(previousIsoDate(transactionIsoDate(year + 1, nextMonth, nextDay))!!)!!
    return CalendarDate(year, startMonth, startDay) to CalendarDate(endYear, endMonth, endDay)
}

/** [plan]'s [year] as its dates, such as 6 April 2026 – 5 April 2027, in the device's date format. */
@Composable
internal fun planYearDates(
    plan: RetirementPlan,
    year: Int,
): String {
    val (start, end) = planYearSpan(plan, year)
    return stringResource(Res.string.retirement_plan_year_dates, formatDate(start), formatDate(end))
}
