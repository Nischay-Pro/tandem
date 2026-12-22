package app.tandemforactual.ui.feature.budget

import app.tandemforactual.data.actual.GoalTemplate
import app.tandemforactual.data.actual.GoalTemplateLimit
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_template_describe_cap_day
import app.tandemforactual.ui.generated.resources.budget_template_describe_cap_day_keep
import app.tandemforactual.ui.generated.resources.budget_template_describe_cap_keep
import app.tandemforactual.ui.generated.resources.budget_template_describe_cap_week
import app.tandemforactual.ui.generated.resources.budget_template_describe_cap_week_keep
import app.tandemforactual.ui.generated.resources.budget_template_describe_limit
import app.tandemforactual.ui.generated.resources.budget_template_describe_other
import app.tandemforactual.ui.generated.resources.budget_template_describe_periodic_day
import app.tandemforactual.ui.generated.resources.budget_template_describe_periodic_days
import app.tandemforactual.ui.generated.resources.budget_template_describe_periodic_month
import app.tandemforactual.ui.generated.resources.budget_template_describe_periodic_months
import app.tandemforactual.ui.generated.resources.budget_template_describe_periodic_week
import app.tandemforactual.ui.generated.resources.budget_template_describe_periodic_weeks
import app.tandemforactual.ui.generated.resources.budget_template_describe_periodic_year
import app.tandemforactual.ui.generated.resources.budget_template_describe_periodic_years
import app.tandemforactual.ui.generated.resources.budget_template_describe_refill
import app.tandemforactual.ui.generated.resources.budget_template_describe_simple_monthly_cap
import app.tandemforactual.ui.generated.resources.budget_template_describe_simple_top_up
import app.tandemforactual.ui.generated.resources.budget_template_describe_weekly_average
import app.tandemforactual.ui.generated.resources.retirement_pensions_a_month

internal fun simpleWords(
    template: GoalTemplate,
    money: (Double) -> String,
): UiText {
    val cap = template.limit?.let { capWords(it, money) }
    val monthly = template.monthly
    return when {
        monthly != null && cap != null -> uiText(Res.string.budget_template_describe_simple_monthly_cap, money(monthly), cap)
        monthly != null -> uiText(Res.string.retirement_pensions_a_month, money(monthly))
        else -> uiText(Res.string.budget_template_describe_simple_top_up, cap ?: "".asUiText())
    }
}

private fun capWords(
    limit: GoalTemplateLimit,
    money: (Double) -> String,
): UiText {
    val amount = money(limit.amount)
    val resource =
        when (limit.period) {
            "weekly" -> if (limit.hold) Res.string.budget_template_describe_cap_week_keep else Res.string.budget_template_describe_cap_week
            "daily" -> if (limit.hold) Res.string.budget_template_describe_cap_day_keep else Res.string.budget_template_describe_cap_day
            else -> if (limit.hold) Res.string.budget_template_describe_cap_keep else null
        }
    return resource?.let { uiText(it, amount) } ?: amount.asUiText()
}

internal fun weeklyAverageWords(template: GoalTemplate): UiText =
    pluralUiText(Res.plurals.budget_template_describe_weekly_average, template.numWeeks, template.numWeeks)

/** The kinds only Actual's automations editor makes; one Tandem doesn't know says only where it was set. */
internal fun automationWords(
    template: GoalTemplate,
    money: (Double) -> String,
): UiText {
    val limit = template.limit
    return when {
        template.type == "limit" && limit != null -> uiText(Res.string.budget_template_describe_limit, capWords(limit, money))
        template.type == "refill" -> uiText(Res.string.budget_template_describe_refill)
        else -> uiText(Res.string.budget_template_describe_other)
    }
}

private val PERIODIC_WORDS =
    mapOf(
        "day" to (Res.string.budget_template_describe_periodic_day to Res.plurals.budget_template_describe_periodic_days),
        "week" to (Res.string.budget_template_describe_periodic_week to Res.plurals.budget_template_describe_periodic_weeks),
        "month" to (Res.string.budget_template_describe_periodic_month to Res.plurals.budget_template_describe_periodic_months),
        "year" to (Res.string.budget_template_describe_periodic_year to Res.plurals.budget_template_describe_periodic_years),
    )

internal fun periodicWords(
    template: GoalTemplate,
    money: (Double) -> String,
): UiText {
    if (template.starting.isEmpty() && template.period == "month" && template.periodCount == 1) {
        return uiText(Res.string.retirement_pensions_a_month, money(template.amount))
    }
    val (one, many) = PERIODIC_WORDS[template.period] ?: PERIODIC_WORDS.getValue("month")
    val count = template.periodCount
    return if (count == 1) {
        uiText(one, money(template.amount), displayTransactionDate(template.starting))
    } else {
        pluralUiText(many, count, money(template.amount), count, displayTransactionDate(template.starting))
    }
}
