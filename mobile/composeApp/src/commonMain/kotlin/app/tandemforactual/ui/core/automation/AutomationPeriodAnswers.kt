package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.CountingPlan
import app.tandemforactual.data.store.AverageComparison
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.PeriodCategory
import app.tandemforactual.data.store.PeriodMonth
import app.tandemforactual.data.store.PeriodOverBudget
import app.tandemforactual.data.store.PeriodSpending
import app.tandemforactual.data.store.PeriodTotal
import app.tandemforactual.data.store.QuestionPeriod
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.data.store.StoredCounting
import app.tandemforactual.data.store.averageComparison
import app.tandemforactual.data.store.findPeriodCategory
import app.tandemforactual.data.store.lastQuestionMonth
import app.tandemforactual.data.store.monthsBefore
import app.tandemforactual.data.store.overBudgetCategories
import app.tandemforactual.data.store.periodTotal
import app.tandemforactual.data.store.questionPeriod
import app.tandemforactual.data.store.readBudgetDisplaySettings
import app.tandemforactual.data.store.readPeriodMonths
import app.tandemforactual.data.store.storedCounting
import app.tandemforactual.data.store.topSpending
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.storedCategoryDeletes
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_answer_many_over
import app.tandemforactual.ui.generated.resources.automation_answer_none_over
import app.tandemforactual.ui.generated.resources.automation_answer_one_over
import app.tandemforactual.ui.generated.resources.automation_answer_spent
import app.tandemforactual.ui.generated.resources.automation_answer_spent_category
import app.tandemforactual.ui.generated.resources.automation_category_unknown
import app.tandemforactual.ui.generated.resources.automation_month_missing
import app.tandemforactual.ui.generated.resources.automation_period_compare_less
import app.tandemforactual.ui.generated.resources.automation_period_compare_missing
import app.tandemforactual.ui.generated.resources.automation_period_compare_more
import app.tandemforactual.ui.generated.resources.automation_period_compare_same
import app.tandemforactual.ui.generated.resources.automation_period_compare_total_less
import app.tandemforactual.ui.generated.resources.automation_period_compare_total_more
import app.tandemforactual.ui.generated.resources.automation_period_compare_total_same
import app.tandemforactual.ui.generated.resources.automation_period_many_over
import app.tandemforactual.ui.generated.resources.automation_period_missing
import app.tandemforactual.ui.generated.resources.automation_period_none_over
import app.tandemforactual.ui.generated.resources.automation_period_one_over
import app.tandemforactual.ui.generated.resources.automation_period_over_months
import app.tandemforactual.ui.generated.resources.automation_period_recent
import app.tandemforactual.ui.generated.resources.automation_period_text_compare
import app.tandemforactual.ui.generated.resources.automation_period_text_compare_total
import app.tandemforactual.ui.generated.resources.automation_period_text_item
import app.tandemforactual.ui.generated.resources.automation_period_text_spending
import app.tandemforactual.ui.generated.resources.automation_period_text_spending_category
import app.tandemforactual.ui.generated.resources.automation_period_this_year
import app.tandemforactual.ui.generated.resources.automation_period_top_none
import app.tandemforactual.ui.generated.resources.automation_period_top_one
import app.tandemforactual.ui.generated.resources.automation_period_top_three
import app.tandemforactual.ui.generated.resources.automation_period_top_two
import app.tandemforactual.ui.generated.resources.automation_period_year
import app.tandemforactual.ui.generated.resources.session_save_in_month
import app.tandemforactual.ui.generated.resources.session_save_this_month
import kotlin.math.abs
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/** A short [text] to show and a [sentence] for Siri or an assistant to say. */
data class AutomationAnswer(
    val text: String,
    val sentence: String,
)

/** Figures in minor units; [text] turns one into plain decimal text with a dot, such as "-12.40". */
sealed interface AutomationPeriodResult {
    val displaySettings: BudgetDisplaySettings?
    val answer: AutomationAnswer

    fun text(minor: Long): String = automationDecimal(minor, displaySettings?.currencyFractionDigits ?: 2)
}

data class AutomationPeriodSpending(
    val total: PeriodTotal,
    val category: String?,
    val periodLabel: String,
    override val displaySettings: BudgetDisplaySettings?,
    override val answer: AutomationAnswer,
) : AutomationPeriodResult

data class AutomationAverage(
    val comparison: AverageComparison,
    override val displaySettings: BudgetDisplaySettings?,
    override val answer: AutomationAnswer,
) : AutomationPeriodResult

data class AutomationTopCategories(
    val categories: List<PeriodSpending>,
    override val displaySettings: BudgetDisplaySettings?,
    override val answer: AutomationAnswer,
) : AutomationPeriodResult

data class AutomationOverBudget(
    val categories: List<PeriodOverBudget>,
    override val displaySettings: BudgetDisplaySettings?,
    override val answer: AutomationAnswer,
) : AutomationPeriodResult

/** What was spent and budgeted over [period] (see [questionPeriod]), in [category] or across the budget. */
suspend fun automationPeriodSpending(
    database: TandemDatabase,
    budgetId: String,
    category: String?,
    period: String?,
    todayIso: String,
    plan: CountingPlan,
): AutomationPeriodSpending {
    val read = periodRead(database, budgetId, questionPeriod(period, todayIso, plan.monthStart), PeriodCounting(plan, todayIso))
    val named = read.category(category)
    val total = periodTotal(read.months, named?.id)
    val spent = read.money(total.spentMinor)
    val budgeted = read.money(total.budgetedMinor)
    val answer =
        if (named == null) {
            AutomationAnswer(
                getString(Res.string.automation_period_text_spending, spent, budgeted),
                getString(Res.string.automation_answer_spent, spent, read.label),
            )
        } else {
            AutomationAnswer(
                getString(Res.string.automation_period_text_spending_category, named.name, spent, budgeted),
                getString(Res.string.automation_answer_spent_category, spent, named.name, read.label),
            )
        }
    return AutomationPeriodSpending(total, named?.name, read.label, read.settings, answer)
}

/** One month's spending (the last month of [period]) against the average of the [averageMonths] before it. */
suspend fun automationAverage(
    database: TandemDatabase,
    budgetId: String,
    category: String?,
    period: String?,
    averageMonths: Int?,
    todayIso: String,
    plan: CountingPlan,
): AutomationAverage {
    val single = lastQuestionMonth(questionPeriod(period, todayIso, plan.monthStart), todayIso, plan.monthStart)
    val month = single.month
    val counting = PeriodCounting(plan, todayIso)
    val read =
        periodRead(database, budgetId, single, counting) {
            uiText(Res.string.automation_month_missing, reportMonthLabel(single.budgetMonth))
        }
    val count = (averageMonths ?: DEFAULT_AVERAGE_MONTHS).coerceIn(1, MAX_AVERAGE_MONTHS)
    val before = monthsBefore(month, count)
    val earlier = readPeriodMonths(read.repository, budgetId, before, before, read.counting, todayIso)
    val named = read.category(category, earlier)
    val comparison =
        averageComparison(read.months.single(), earlier, named?.id)
            ?: throw AutomationException(AutomationErrorCode.NOT_ON_DEVICE, uiText(Res.string.automation_period_compare_missing))
    return AutomationAverage(comparison, read.settings, averageAnswer(read, named?.name, comparison))
}

private suspend fun averageAnswer(
    read: PeriodRead,
    category: String?,
    comparison: AverageComparison,
): AutomationAnswer {
    val spent = read.money(comparison.spentMinor)
    val average = read.money(comparison.averageMinor)
    val difference = read.money(abs(comparison.differenceMinor))
    val months = comparison.months
    val sentence =
        when {
            category == null && comparison.differenceMinor == 0L -> {
                getPluralString(Res.plurals.automation_period_compare_total_same, months, spent, read.label, months)
            }

            category == null -> {
                val words =
                    if (comparison.differenceMinor > 0) {
                        Res.plurals.automation_period_compare_total_more
                    } else {
                        Res.plurals.automation_period_compare_total_less
                    }
                getPluralString(words, months, spent, read.label, difference, months, average)
            }

            comparison.differenceMinor == 0L -> {
                getPluralString(Res.plurals.automation_period_compare_same, months, spent, category, read.label, months)
            }

            else -> {
                val words =
                    if (comparison.differenceMinor >
                        0
                    ) {
                        Res.plurals.automation_period_compare_more
                    } else {
                        Res.plurals.automation_period_compare_less
                    }
                getPluralString(words, months, spent, category, read.label, difference, months, average)
            }
        }
    val text =
        category?.let { getString(Res.string.automation_period_text_compare, it, spent, average) }
            ?: getString(Res.string.automation_period_text_compare_total, spent, average)
    return AutomationAnswer(text, sentence)
}

/** The categories that took the most spending over [period], biggest first; the sentence names at most three. */
suspend fun automationTopCategories(
    database: TandemDatabase,
    budgetId: String,
    period: String?,
    limit: Int?,
    todayIso: String,
    plan: CountingPlan,
): AutomationTopCategories {
    val read = periodRead(database, budgetId, questionPeriod(period, todayIso, plan.monthStart), PeriodCounting(plan, todayIso))
    val top = topSpending(read.months, (limit ?: SPOKEN_TOP).coerceIn(1, MAX_TOP))
    val named = top.take(SPOKEN_TOP).flatMap { listOf(it.name, read.money(it.spentMinor)) }
    val sentence =
        when (named.size / 2) {
            0 -> getString(Res.string.automation_period_top_none, read.label)
            1 -> getString(Res.string.automation_period_top_one, named[0], named[1], read.label)
            2 -> getString(Res.string.automation_period_top_two, named[0], named[1], named[2], named[3], read.label)
            else -> getString(Res.string.automation_period_top_three, *named.toTypedArray(), read.label)
        }
    val items = top.map { getString(Res.string.automation_period_text_item, it.name, read.money(it.spentMinor)) }
    return AutomationTopCategories(top, read.settings, AutomationAnswer(items.joinToString(", ").ifEmpty { sentence }, sentence))
}

/** Categories that ended any month of [period] over budget; names only, no amounts in the answer. */
suspend fun automationOverBudget(
    database: TandemDatabase,
    budgetId: String,
    period: String?,
    todayIso: String,
    plan: CountingPlan,
): AutomationOverBudget {
    val resolved = questionPeriod(period, todayIso, plan.monthStart)
    val read = periodRead(database, budgetId, resolved, PeriodCounting(plan, todayIso))
    val over = overBudgetCategories(read.months)
    val names = over.map { it.name }
    val ongoing = resolved is QuestionPeriod.Month && resolved.current
    val sentence =
        when {
            names.isEmpty() && ongoing -> getString(Res.string.automation_answer_none_over, read.label)
            names.isEmpty() -> getString(Res.string.automation_period_none_over, read.label)
            names.size == 1 && ongoing -> getString(Res.string.automation_answer_one_over, names.single(), read.label)
            names.size == 1 -> getString(Res.string.automation_period_one_over, names.single(), read.label)
            ongoing -> getString(Res.string.automation_answer_many_over, names.dropLast(1).joinToString(", "), names.last(), read.label)
            else -> getString(Res.string.automation_period_many_over, names.dropLast(1).joinToString(", "), names.last(), read.label)
        }
    val text =
        if (resolved is QuestionPeriod.Month) {
            names.joinToString(", ")
        } else {
            over.map { getPluralString(Res.plurals.automation_period_over_months, it.months, it.name, it.months) }.joinToString(", ")
        }
    return AutomationOverBudget(over, read.settings, AutomationAnswer(text.ifEmpty { sentence }, sentence))
}

/** How a period reads in a sentence, such as "this month", "in October 2026", "in the last 3 months" or "this year". */
internal suspend fun periodLabel(period: QuestionPeriod): String =
    when (period) {
        is QuestionPeriod.Month -> {
            if (period.current) {
                getString(Res.string.session_save_this_month)
            } else {
                getString(Res.string.session_save_in_month, reportMonthLabel(period.month))
            }
        }

        is QuestionPeriod.Recent -> {
            getPluralString(Res.plurals.automation_period_recent, period.months.size, period.months.size)
        }

        is QuestionPeriod.Year -> {
            if (period.current) {
                getString(Res.string.automation_period_this_year)
            } else {
                getString(Res.string.automation_period_year, period.year.toString())
            }
        }
    }

/** What a period's spending is counted under, up to [todayIso]. */
private class PeriodCounting(
    val plan: CountingPlan,
    val todayIso: String,
)

private class PeriodRead(
    val repository: LocalBudgetRepository,
    val counting: StoredCounting,
    val months: List<PeriodMonth>,
    val settings: BudgetDisplaySettings?,
    val label: String,
) {
    fun money(minor: Long): String = formatCurrency(minor, settings)

    fun category(
        text: String?,
        more: List<PeriodMonth> = emptyList(),
    ): PeriodCategory? =
        automationInput(text)?.let {
            findPeriodCategory(more + months, it)
                ?: throw AutomationException(AutomationErrorCode.CATEGORY, uiText(Res.string.automation_category_unknown, it))
        }
}

private suspend fun periodRead(
    database: TandemDatabase,
    budgetId: String,
    period: QuestionPeriod,
    counted: PeriodCounting,
    missing: () -> UiText = { uiText(Res.string.automation_period_missing) },
): PeriodRead {
    val repository = LocalBudgetRepository(database, writeLock = ReadingOnly) { 0L }
    val counting = storedCounting(repository, budgetId, counted.plan, repository.storedCategoryDeletes(budgetId))
    val months = readPeriodMonths(repository, budgetId, period.months, period.budgetMonths, counting, counted.todayIso)
    if (months.isEmpty()) throw AutomationException(AutomationErrorCode.NOT_ON_DEVICE, missing())
    return PeriodRead(repository, counting, months, repository.readBudgetDisplaySettings(budgetId), periodLabel(period))
}

private const val DEFAULT_AVERAGE_MONTHS = 3
private const val MAX_AVERAGE_MONTHS = 24
private const val SPOKEN_TOP = 3
private const val MAX_TOP = 10
