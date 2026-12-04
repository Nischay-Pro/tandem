package app.tandemforactual.ui.feature.budget

import app.tandemforactual.data.actual.GoalTemplate
import app.tandemforactual.data.actual.GoalTemplateLimit
import app.tandemforactual.data.actual.goalTemplateLine
import app.tandemforactual.data.actual.goalTemplatesFromNote
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_template_describe_average
import app.tandemforactual.ui.generated.resources.budget_template_describe_by
import app.tandemforactual.ui.generated.resources.budget_template_describe_cap_day
import app.tandemforactual.ui.generated.resources.budget_template_describe_cap_day_keep
import app.tandemforactual.ui.generated.resources.budget_template_describe_cap_keep
import app.tandemforactual.ui.generated.resources.budget_template_describe_cap_week
import app.tandemforactual.ui.generated.resources.budget_template_describe_cap_week_keep
import app.tandemforactual.ui.generated.resources.budget_template_describe_copy
import app.tandemforactual.ui.generated.resources.budget_template_describe_error
import app.tandemforactual.ui.generated.resources.budget_template_describe_goal
import app.tandemforactual.ui.generated.resources.budget_template_describe_minus
import app.tandemforactual.ui.generated.resources.budget_template_describe_other
import app.tandemforactual.ui.generated.resources.budget_template_describe_percent
import app.tandemforactual.ui.generated.resources.budget_template_describe_percent_last_month
import app.tandemforactual.ui.generated.resources.budget_template_describe_periodic_day
import app.tandemforactual.ui.generated.resources.budget_template_describe_periodic_days
import app.tandemforactual.ui.generated.resources.budget_template_describe_periodic_month
import app.tandemforactual.ui.generated.resources.budget_template_describe_periodic_months
import app.tandemforactual.ui.generated.resources.budget_template_describe_periodic_week
import app.tandemforactual.ui.generated.resources.budget_template_describe_periodic_weeks
import app.tandemforactual.ui.generated.resources.budget_template_describe_periodic_year
import app.tandemforactual.ui.generated.resources.budget_template_describe_periodic_years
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
import app.tandemforactual.ui.generated.resources.budget_template_describe_simple_monthly_cap
import app.tandemforactual.ui.generated.resources.budget_template_describe_simple_top_up
import app.tandemforactual.ui.generated.resources.budget_template_describe_spend
import app.tandemforactual.ui.generated.resources.budget_template_kind_average
import app.tandemforactual.ui.generated.resources.budget_template_kind_by_date
import app.tandemforactual.ui.generated.resources.budget_template_kind_cap
import app.tandemforactual.ui.generated.resources.budget_template_kind_fixed
import app.tandemforactual.ui.generated.resources.budget_template_kind_goal
import app.tandemforactual.ui.generated.resources.budget_template_kind_percent
import app.tandemforactual.ui.generated.resources.budget_template_kind_remainder
import app.tandemforactual.ui.generated.resources.budget_template_kind_schedule
import app.tandemforactual.ui.generated.resources.retirement_pensions_a_month
import kotlin.math.abs
import kotlin.math.roundToLong
import org.jetbrains.compose.resources.StringResource

/** The kinds of template the editor builds, each written in Actual's note syntax. */
internal enum class GoalTemplateKind(
    val label: StringResource,
) {
    FIXED(Res.string.budget_template_kind_fixed),
    BY_DATE(Res.string.budget_template_kind_by_date),
    PERCENT(Res.string.budget_template_kind_percent),
    AVERAGE(Res.string.budget_template_kind_average),
    SCHEDULE(Res.string.budget_template_kind_schedule),
    CAP(Res.string.budget_template_kind_cap),
    REMAINDER(Res.string.budget_template_kind_remainder),
    GOAL(Res.string.budget_template_kind_goal),
}

/** What the editor's fields hold; [template] is null until the fields describe a whole template. */
internal data class GoalTemplateDraft(
    val kind: GoalTemplateKind = GoalTemplateKind.FIXED,
    val amount: String = "",
    val cap: String = "",
    val month: String = "",
    val repeatYearly: Boolean = false,
    val percent: String = "",
    val source: String = "all income",
    val previous: Boolean = false,
    val months: Int = 3,
    val adjustPercent: String = "",
    val schedule: String = "",
    val full: Boolean = false,
    val period: String = "monthly",
    val weekStart: String = "",
    val hold: Boolean = false,
    val weight: String = "1",
    val priority: String = "",
) {
    fun template(): GoalTemplate? {
        val priority =
            priority
                .trim()
                .ifEmpty { "0" }
                .toIntOrNull()
                ?.takeIf { it >= 0 } ?: return null
        return when (kind) {
            GoalTemplateKind.FIXED -> {
                GoalTemplate(
                    "simple",
                    priority = priority,
                    monthly = number(amount) ?: return null,
                    limit = cap.ifBlank { null }?.let { GoalTemplateLimit(number(it) ?: return null) },
                )
            }

            GoalTemplateKind.BY_DATE -> {
                GoalTemplate(
                    "by",
                    priority = priority,
                    amount = number(amount) ?: return null,
                    month = month.trim(),
                    annual = if (repeatYearly) true else null,
                )
            }

            GoalTemplateKind.PERCENT -> {
                GoalTemplate(
                    "percentage",
                    priority = priority,
                    percent = number(percent) ?: return null,
                    previous = previous,
                    category = source,
                )
            }

            GoalTemplateKind.AVERAGE -> {
                val adjustment = adjustPercent.ifBlank { null }?.let { signed(it) ?: return null }
                GoalTemplate(
                    "average",
                    priority = priority,
                    numMonths = months,
                    adjustment = adjustment,
                    adjustmentType = adjustment?.let { "percent" },
                )
            }

            GoalTemplateKind.SCHEDULE -> {
                GoalTemplate("schedule", priority = priority, name = schedule.ifBlank { return null }, full = full)
            }

            GoalTemplateKind.CAP -> {
                GoalTemplate("simple", priority = priority, limit = limit(cap) ?: return null)
            }

            GoalTemplateKind.REMAINDER -> {
                GoalTemplate(
                    "remainder",
                    priority = null,
                    weight =
                        weight.trim().toIntOrNull()?.takeIf { it > 0 } ?: return null,
                )
            }

            GoalTemplateKind.GOAL -> {
                GoalTemplate("goal", directive = "goal", priority = null, amount = number(amount) ?: return null)
            }
        }
    }

    private fun limit(text: String): GoalTemplateLimit? =
        GoalTemplateLimit(number(text) ?: return null, hold, period, weekStart.trim().takeIf { period == "weekly" })

    /** The note line for this draft, only when Actual's grammar reads it back as the same kind of template. */
    fun line(): String? {
        val line = template()?.let(::goalTemplateLine) ?: return null
        return line.takeIf { goalTemplatesFromNote(it).singleOrNull()?.type?.let { type -> type != "error" } == true }
    }
}

private val THOUSANDS_GROUPED = Regex("""^\d{1,3}(,\d{3})+$""")

private fun number(text: String): Double? = signed(text)?.takeIf { it >= 0 }

private fun signed(text: String): Double? {
    val trimmed = text.trim()
    val sign = if (trimmed.startsWith('-') || trimmed.startsWith('+')) trimmed.substring(0, 1) else ""
    val body = trimmed.substring(sign.length)
    val hasComma = ',' in body
    val hasDot = '.' in body
    val normalized =
        when {
            hasComma && hasDot -> {
                if (body.lastIndexOf(',') < body.lastIndexOf('.')) {
                    body.replace(",", "")
                } else {
                    body.replace(".", "").replace(',', '.')
                }
            }

            hasComma -> {
                if (THOUSANDS_GROUPED.matches(body)) body.replace(",", "") else body.replace(',', '.')
            }

            else -> {
                body
            }
        }
    return (sign + normalized).toDoubleOrNull()?.takeIf { it.isFinite() }
}

/** A template in plain words; [money] formats an amount written in the note, in the budget's major units. */
internal fun describeGoalTemplate(
    template: GoalTemplate,
    money: (Double) -> String,
): UiText {
    val text =
        when (template.type) {
            "simple" -> simpleWords(template, money)
            "periodic" -> periodicWords(template, money)
            "by" -> repeatWords(template, uiText(Res.string.budget_template_describe_by, money(template.amount), template.month))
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
    val priority = template.priority?.takeIf { it > 0 && template.type != "error" }
    return if (priority != null) uiText(Res.string.budget_template_describe_priority, text, priority) else text
}

private fun simpleWords(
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

private val PERIODIC_WORDS =
    mapOf(
        "day" to (Res.string.budget_template_describe_periodic_day to Res.plurals.budget_template_describe_periodic_days),
        "week" to (Res.string.budget_template_describe_periodic_week to Res.plurals.budget_template_describe_periodic_weeks),
        "month" to (Res.string.budget_template_describe_periodic_month to Res.plurals.budget_template_describe_periodic_months),
        "year" to (Res.string.budget_template_describe_periodic_year to Res.plurals.budget_template_describe_periodic_years),
    )

private fun periodicWords(
    template: GoalTemplate,
    money: (Double) -> String,
): UiText {
    val (one, many) = PERIODIC_WORDS[template.period] ?: PERIODIC_WORDS.getValue("month")
    val count = template.periodCount
    return if (count == 1) {
        uiText(one, money(template.amount), template.starting)
    } else {
        pluralUiText(many, count, money(template.amount), count, template.starting)
    }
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

private fun spendWords(
    template: GoalTemplate,
    money: (Double) -> String,
): UiText = uiText(Res.string.budget_template_describe_spend, money(template.amount), template.month, template.from.orEmpty())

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
