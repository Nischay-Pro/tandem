package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.CountingPlan
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.QuestionPeriod
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.lastQuestionMonth
import app.tandemforactual.data.store.questionPeriod
import app.tandemforactual.data.store.readBudgetDisplaySettings
import app.tandemforactual.data.store.upcomingBills
import app.tandemforactual.ui.core.BALANCE_FIELD
import app.tandemforactual.ui.core.BUDGETED_FIELD
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CATEGORY_GROUPS_FIELD
import app.tandemforactual.ui.core.DAY_START
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.MONTH_START
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.SPENT_FIELD
import app.tandemforactual.ui.core.format.CalendarDate
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.formatShortDate
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.format.yearOf
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_answer_bill_amount_on
import app.tandemforactual.ui.generated.resources.automation_answer_bill_on
import app.tandemforactual.ui.generated.resources.automation_answer_bills_list
import app.tandemforactual.ui.generated.resources.automation_answer_bills_more
import app.tandemforactual.ui.generated.resources.automation_answer_bills_one
import app.tandemforactual.ui.generated.resources.automation_answer_budgeted
import app.tandemforactual.ui.generated.resources.automation_answer_budgeted_category
import app.tandemforactual.ui.generated.resources.automation_answer_many_over
import app.tandemforactual.ui.generated.resources.automation_answer_no_bills
import app.tandemforactual.ui.generated.resources.automation_answer_none_over
import app.tandemforactual.ui.generated.resources.automation_answer_one_over
import app.tandemforactual.ui.generated.resources.automation_answer_over_assigned
import app.tandemforactual.ui.generated.resources.automation_answer_ready
import app.tandemforactual.ui.generated.resources.automation_answer_spent
import app.tandemforactual.ui.generated.resources.automation_answer_spent_category
import app.tandemforactual.ui.generated.resources.automation_answer_tracking
import app.tandemforactual.ui.generated.resources.automation_answer_unknown
import app.tandemforactual.ui.generated.resources.automation_answer_which_account
import app.tandemforactual.ui.generated.resources.automation_month_missing
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/**
 * A budget question asked in someone's own words, as the on-device model understood it: what they want ([ask], one of
 * `left`, `spent`, `budgeted`, `balance`, `ready`, `overspent`, `bills`, `average` or `top`), about which category or
 * account, over which [period] (see [questionPeriod]) and, for `average`, against how many earlier months. The model
 * only shapes the question; the answer comes from the device's copy.
 */
data class AutomationQuestion(
    val ask: String,
    val category: String? = null,
    val account: String? = null,
    val period: String? = null,
    val averageMonths: Int? = null,
)

/** What Siri says back, read from this device's copy of [budgetId] only, with spending counted under [plan]. */
suspend fun answerAutomationQuestion(
    database: TandemDatabase,
    budgetId: String,
    question: AutomationQuestion,
    todayIso: String,
    plan: CountingPlan,
): AutomationAnswer {
    val period = questionPeriod(question.period, todayIso, plan.monthStart)
    val ranged = period !is QuestionPeriod.Month
    val single = lastQuestionMonth(period, todayIso, plan.monthStart)
    val month = single.budgetMonth
    val whenText = periodLabel(single)
    val category = automationInput(question.category)
    val read = AutomationReadInput(category = category, month = month)
    val ask = question.ask.trim().lowercase()
    if (ranged && ask in RANGED_ASKS) return rangedAnswer(database, budgetId, ask, question, todayIso, plan)
    val sentence =
        when (ask) {
            "left" -> readAutomationBudget(database, budgetId, read, todayIso, plan).leftToSpend(category).sentence

            SPENT_FIELD -> spentAnswer(database, budgetId, read, todayIso, whenText, plan)

            BUDGETED_FIELD -> budgetedAnswer(database, budgetId, read, todayIso, whenText, plan)

            BALANCE_FIELD -> balanceAnswer(database, budgetId, question.account, todayIso, plan)

            "ready" -> readyAnswer(database, budgetId, read, todayIso, whenText, plan)

            "overspent" -> overspentAnswer(database, budgetId, month, whenText)

            "bills" -> billsAnswer(database, budgetId, todayIso)

            "average" -> return automationAverage(
                database,
                budgetId,
                category,
                question.period,
                question.averageMonths,
                todayIso,
                plan,
            ).answer

            "top" -> return automationTopCategories(database, budgetId, question.period, null, todayIso, plan).answer

            else -> getString(Res.string.automation_answer_unknown)
        }
    return AutomationAnswer(sentence, sentence)
}

private suspend fun rangedAnswer(
    database: TandemDatabase,
    budgetId: String,
    ask: String,
    question: AutomationQuestion,
    todayIso: String,
    plan: CountingPlan,
): AutomationAnswer {
    if (ask == "overspent") return automationOverBudget(database, budgetId, question.period, todayIso, plan).answer
    val spending = automationPeriodSpending(database, budgetId, question.category, question.period, todayIso, plan)
    if (ask == SPENT_FIELD) return spending.answer
    val amount = formatCurrency(spending.total.budgetedMinor, spending.displaySettings)
    val sentence =
        spending.category?.let { getString(Res.string.automation_answer_budgeted_category, amount, it, spending.periodLabel) }
            ?: getString(Res.string.automation_answer_budgeted, amount, spending.periodLabel)
    return AutomationAnswer(spending.answer.text, sentence)
}

private suspend fun spentAnswer(
    database: TandemDatabase,
    budgetId: String,
    read: AutomationReadInput,
    todayIso: String,
    whenText: String,
    plan: CountingPlan,
): String {
    val numbers = readAutomationBudget(database, budgetId, read, todayIso, plan)
    val amount = formatCurrency(numbers.spentMinor ?: 0L, numbers.displaySettings)
    return read.category?.let { getString(Res.string.automation_answer_spent_category, amount, it, whenText) }
        ?: getString(Res.string.automation_answer_spent, amount, whenText)
}

private suspend fun budgetedAnswer(
    database: TandemDatabase,
    budgetId: String,
    read: AutomationReadInput,
    todayIso: String,
    whenText: String,
    plan: CountingPlan,
): String {
    val numbers = readAutomationBudget(database, budgetId, read, todayIso, plan)
    val amount = formatCurrency(numbers.budgetedMinor ?: 0L, numbers.displaySettings)
    return read.category?.let { getString(Res.string.automation_answer_budgeted_category, amount, it, whenText) }
        ?: getString(Res.string.automation_answer_budgeted, amount, whenText)
}

private suspend fun balanceAnswer(
    database: TandemDatabase,
    budgetId: String,
    account: String?,
    todayIso: String,
    plan: CountingPlan,
): String {
    val name = automationInput(account) ?: return getString(Res.string.automation_answer_which_account)
    return readAutomationBudget(database, budgetId, AutomationReadInput(account = name), todayIso, plan).accountBalance(name).sentence
}

private suspend fun readyAnswer(
    database: TandemDatabase,
    budgetId: String,
    read: AutomationReadInput,
    todayIso: String,
    whenText: String,
    plan: CountingPlan,
): String {
    val numbers = readAutomationBudget(database, budgetId, read.copy(category = null), todayIso, plan)
    val ready = numbers.toBudgetMinor ?: return getString(Res.string.automation_answer_tracking)
    val amount = formatCurrency(kotlin.math.abs(ready), numbers.displaySettings)
    return getString(if (ready < 0) Res.string.automation_answer_over_assigned else Res.string.automation_answer_ready, amount, whenText)
}

private suspend fun overspentAnswer(
    database: TandemDatabase,
    budgetId: String,
    month: String,
    whenText: String,
): String {
    val body =
        LocalBudgetRepository(database, writeLock = ReadingOnly) { 0L }.findRecord(budgetId, BUDGET_MONTH_RECORD, month)?.recordBody()
            ?: return getString(Res.string.automation_month_missing, reportMonthLabel(month))
    val over =
        (body[CATEGORY_GROUPS_FIELD] as? JsonArray)
            .orEmpty()
            .mapNotNull { it as? JsonObject }
            .flatMap { group -> (group[CATEGORIES_FIELD] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject } }
            .filter { (it.longValue(BALANCE_FIELD) ?: 0L) < 0 }
            .mapNotNull { it.stringValue(NAME_FIELD) }
    return when (over.size) {
        0 -> getString(Res.string.automation_answer_none_over, whenText)
        1 -> getString(Res.string.automation_answer_one_over, over.single(), whenText)
        else -> getString(Res.string.automation_answer_many_over, over.dropLast(1).joinToString(", "), over.last(), whenText)
    }
}

private suspend fun billsAnswer(
    database: TandemDatabase,
    budgetId: String,
    todayIso: String,
): String {
    val repository = LocalBudgetRepository(database, writeLock = ReadingOnly) { 0L }
    val due = upcomingBills(repository, budgetId, todayIso)
    val settings = repository.readBudgetDisplaySettings(budgetId)
    if (due.isEmpty()) return getString(Res.string.automation_answer_no_bills)
    val named =
        due.take(ANSWER_BILLS).map { bill ->
            val day = dayLabel(bill.date)
            val amount = bill.amountMinor?.let { formatCurrency(kotlin.math.abs(it), settings) }
            if (amount == null) {
                getString(Res.string.automation_answer_bill_on, bill.name, day)
            } else {
                getString(Res.string.automation_answer_bill_amount_on, bill.name, amount, day)
            }
        }
    val more = due.size - named.size
    return when {
        more > 0 -> getPluralString(Res.plurals.automation_answer_bills_more, more, named.joinToString(", "), more)
        named.size == 1 -> getString(Res.string.automation_answer_bills_one, named.single())
        else -> getString(Res.string.automation_answer_bills_list, named.dropLast(1).joinToString(", "), named.last())
    }
}

private fun dayLabel(date: String): String =
    formatShortDate(
        CalendarDate(yearOf(date).toInt(), date.substring(MONTH_START, MONTH_LENGTH).toInt(), date.substring(DAY_START).toInt()),
    )

private val RANGED_ASKS = setOf(SPENT_FIELD, BUDGETED_FIELD, "overspent")
private const val ANSWER_BILLS = 3
