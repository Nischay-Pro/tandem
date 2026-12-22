package app.tandemforactual.ui.feature.budget

import app.tandemforactual.data.actual.GoalTemplate
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_template_describe_average
import app.tandemforactual.ui.generated.resources.budget_template_describe_by
import app.tandemforactual.ui.generated.resources.budget_template_describe_copy
import app.tandemforactual.ui.generated.resources.budget_template_describe_error
import app.tandemforactual.ui.generated.resources.budget_template_describe_goal
import app.tandemforactual.ui.generated.resources.budget_template_describe_minus
import app.tandemforactual.ui.generated.resources.budget_template_describe_other
import app.tandemforactual.ui.generated.resources.budget_template_describe_percent
import app.tandemforactual.ui.generated.resources.budget_template_describe_percent_last_month
import app.tandemforactual.ui.generated.resources.budget_template_describe_plus
import app.tandemforactual.ui.generated.resources.budget_template_describe_priority
import app.tandemforactual.ui.generated.resources.budget_template_describe_remainder
import app.tandemforactual.ui.generated.resources.budget_template_describe_remainder_weight
import app.tandemforactual.ui.generated.resources.budget_template_describe_repeat_month
import app.tandemforactual.ui.generated.resources.budget_template_describe_repeat_months
import app.tandemforactual.ui.generated.resources.budget_template_describe_repeat_year
import app.tandemforactual.ui.generated.resources.budget_template_describe_repeat_years
import app.tandemforactual.ui.generated.resources.budget_template_describe_schedule
import app.tandemforactual.ui.generated.resources.budget_template_describe_schedule_full
import app.tandemforactual.ui.generated.resources.budget_template_describe_spend
import kotlin.math.abs
import kotlin.math.roundToLong

/** A template in plain words; [money] formats an amount written in the note, in the budget's major units. */
internal fun describeGoalTemplate(
    template: GoalTemplate,
    money: (Double) -> String,
): UiText {
    val text = typeWords(template, money)
    val priority = template.priority?.takeIf { it > 0 && template.type != "error" }
    return if (priority != null) uiText(Res.string.budget_template_describe_priority, text, priority) else text
}

private fun typeWords(
    template: GoalTemplate,
    money: (Double) -> String,
): UiText =
    when (template.type) {
        "simple" -> simpleWords(template, money)
        "periodic" -> periodicWords(template, money)
        "by" -> repeatWords(template, byWords(template, money))
        "spend" -> repeatWords(template, spendWords(template, money))
        "percentage" -> percentWords(template)
        "schedule" -> adjustmentWords(template, money, scheduleWords(template))
        "average" -> adjustmentWords(template, money, averageWords(template))
        "copy" -> pluralUiText(Res.plurals.budget_template_describe_copy, template.lookBack, template.lookBack)
        "remainder" -> remainderWords(template)
        "goal" -> uiText(Res.string.budget_template_describe_goal, money(template.amount))
        "error" -> uiText(Res.string.budget_template_describe_error, template.line.trim())
        else -> uiText(Res.string.budget_template_describe_other)
    }

private fun percentWords(template: GoalTemplate): UiText {
    val resource =
        if (template.previous) Res.string.budget_template_describe_percent_last_month else Res.string.budget_template_describe_percent
    return uiText(resource, plain(template.percent), template.category)
}

private fun scheduleWords(template: GoalTemplate): UiText {
    val resource = if (template.full) Res.string.budget_template_describe_schedule_full else Res.string.budget_template_describe_schedule
    return uiText(resource, template.name.orEmpty())
}

private fun byWords(
    template: GoalTemplate,
    money: (Double) -> String,
): UiText = uiText(Res.string.budget_template_describe_by, money(template.amount), reportMonthLabel(template.month))

private fun spendWords(
    template: GoalTemplate,
    money: (Double) -> String,
): UiText =
    uiText(
        Res.string.budget_template_describe_spend,
        money(template.amount),
        reportMonthLabel(template.month),
        reportMonthLabel(template.from.orEmpty()),
    )

private fun averageWords(template: GoalTemplate): UiText =
    pluralUiText(Res.plurals.budget_template_describe_average, template.numMonths, template.numMonths)

private fun remainderWords(template: GoalTemplate): UiText =
    if (template.weight != 1) {
        uiText(Res.string.budget_template_describe_remainder_weight, template.weight)
    } else {
        uiText(Res.string.budget_template_describe_remainder)
    }

private fun repeatWords(
    template: GoalTemplate,
    text: UiText,
): UiText {
    val annual = template.annual ?: return text
    val repeat = template.repeat ?: 1
    return when {
        repeat == 1 && annual -> uiText(Res.string.budget_template_describe_repeat_year, text)
        repeat == 1 -> uiText(Res.string.budget_template_describe_repeat_month, text)
        annual -> pluralUiText(Res.plurals.budget_template_describe_repeat_years, repeat, text, repeat)
        else -> pluralUiText(Res.plurals.budget_template_describe_repeat_months, repeat, text, repeat)
    }
}

private fun adjustmentWords(
    template: GoalTemplate,
    money: (Double) -> String,
    text: UiText,
): UiText {
    val adjustment = template.adjustment ?: return text
    val change = if (template.adjustmentType == "percent") "${plain(abs(adjustment))}%" else money(abs(adjustment))
    val resource = if (adjustment >= 0) Res.string.budget_template_describe_plus else Res.string.budget_template_describe_minus
    return uiText(resource, text, change)
}

private fun plain(value: Double): String = if (value == value.roundToLong().toDouble()) value.roundToLong().toString() else value.toString()
