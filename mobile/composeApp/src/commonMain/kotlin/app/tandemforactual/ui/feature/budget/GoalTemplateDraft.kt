package app.tandemforactual.ui.feature.budget

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import app.tandemforactual.data.actual.GoalTemplate
import app.tandemforactual.data.actual.GoalTemplateLimit
import app.tandemforactual.data.actual.goalTemplateLine
import app.tandemforactual.data.actual.goalTemplatesFromNote
import app.tandemforactual.ui.core.state.readSaved
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_template_kind_average
import app.tandemforactual.ui.generated.resources.budget_template_kind_by_date
import app.tandemforactual.ui.generated.resources.budget_template_kind_cap
import app.tandemforactual.ui.generated.resources.budget_template_kind_fixed
import app.tandemforactual.ui.generated.resources.budget_template_kind_goal
import app.tandemforactual.ui.generated.resources.budget_template_kind_percent
import app.tandemforactual.ui.generated.resources.budget_template_kind_remainder
import app.tandemforactual.ui.generated.resources.budget_template_kind_schedule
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
            GoalTemplateKind.FIXED -> fixedTemplate(priority)
            GoalTemplateKind.BY_DATE -> byDateTemplate(priority)
            GoalTemplateKind.PERCENT -> percentTemplate(priority)
            GoalTemplateKind.AVERAGE -> averageTemplate(priority)
            GoalTemplateKind.SCHEDULE -> scheduleTemplate(priority)
            GoalTemplateKind.CAP -> capTemplate(priority)
            GoalTemplateKind.REMAINDER -> remainderTemplate()
            GoalTemplateKind.GOAL -> goalTemplate()
        }
    }

    private fun fixedTemplate(priority: Int): GoalTemplate? {
        val monthly = number(amount) ?: return null
        val limit = cap.ifBlank { null }?.let { GoalTemplateLimit(number(it) ?: return null) }
        return GoalTemplate("simple", priority = priority, monthly = monthly, limit = limit)
    }

    private fun byDateTemplate(priority: Int): GoalTemplate? {
        val target = number(amount) ?: return null
        return GoalTemplate("by", priority = priority, amount = target, month = month.trim(), annual = if (repeatYearly) true else null)
    }

    private fun percentTemplate(priority: Int): GoalTemplate? {
        val share = number(percent) ?: return null
        return GoalTemplate("percentage", priority = priority, percent = share, previous = previous, category = source)
    }

    private fun averageTemplate(priority: Int): GoalTemplate? {
        val adjustment = adjustPercent.ifBlank { null }?.let { signed(it) ?: return null }
        return GoalTemplate(
            "average",
            priority = priority,
            numMonths = months,
            adjustment = adjustment,
            adjustmentType = adjustment?.let { "percent" },
        )
    }

    private fun scheduleTemplate(priority: Int): GoalTemplate? {
        val name = schedule.ifBlank { return null }
        return GoalTemplate("schedule", priority = priority, name = name, full = full)
    }

    private fun capTemplate(priority: Int): GoalTemplate? {
        val limit = limit(cap) ?: return null
        return GoalTemplate("simple", priority = priority, limit = limit)
    }

    private fun remainderTemplate(): GoalTemplate? {
        val share = weight.trim().toIntOrNull()?.takeIf { it > 0 } ?: return null
        return GoalTemplate("remainder", priority = null, weight = share)
    }

    private fun goalTemplate(): GoalTemplate? {
        val target = number(amount) ?: return null
        return GoalTemplate("goal", directive = "goal", priority = null, amount = target)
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

/** The editor's fields as plain values, so a half-typed template outlives the app's process. */
internal val GoalTemplateDraftSaver: Saver<MutableState<GoalTemplateDraft>, Any> =
    Saver(
        save = { state ->
            with(state.value) {
                listOf(
                    kind.name,
                    amount,
                    cap,
                    month,
                    repeatYearly,
                    percent,
                    source,
                    previous,
                    months,
                    adjustPercent,
                    schedule,
                    full,
                    period,
                    weekStart,
                    hold,
                    weight,
                    priority,
                )
            }
        },
        restore = { saved ->
            readSaved(saved) {
                val kindName = string()
                val kind = GoalTemplateKind.entries.firstOrNull { it.name == kindName }
                val draft =
                    GoalTemplateDraft(
                        kind = kind ?: GoalTemplateKind.FIXED,
                        amount = string(),
                        cap = string(),
                        month = string(),
                        repeatYearly = bool(),
                        percent = string(),
                        source = string(),
                        previous = bool(),
                        months = int(),
                        adjustPercent = string(),
                        schedule = string(),
                        full = bool(),
                        period = string(),
                        weekStart = string(),
                        hold = bool(),
                        weight = string(),
                        priority = string(),
                    )
                kind?.let { mutableStateOf(draft) }
            }
        },
    )
