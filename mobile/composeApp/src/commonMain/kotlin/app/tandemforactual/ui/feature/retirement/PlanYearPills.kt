package app.tandemforactual.ui.feature.retirement

import app.tandemforactual.data.planning.AccountMovement
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText

/** Plan years with movements, as steps back from the one each plan is in on [today]: 0, then -1, -2 and so on. */
internal fun earlierPlanYearSteps(
    profiles: List<RetirementProfile>,
    movements: Map<String, List<AccountMovement>>,
    today: String,
): List<Int> {
    val steps =
        profiles.flatMap { profile ->
            val plan = RetirementPlans.byId(profile.planId)!!
            movements[profile.accountId].orEmpty().map { plan.planYear(it.date) - plan.planYear(today) }
        }
    return (steps + 0).filter { it <= 0 }.distinct().sortedDescending()
}

/** A year pill: the plans' own label, such as FY 2026–27, when their years all start on the same day, else the calendar year. */
internal fun planYearPillLabel(
    plans: List<RetirementPlan>,
    today: String,
    step: Int,
): UiText {
    val plan = plans.distinctBy { it.yearStartMonth to it.yearStartDay }.singleOrNull()
    return plan?.let { planYearLabel(it, it.planYear(today) + step) } ?: (today.take(4).toInt() + step).toString().asUiText()
}
