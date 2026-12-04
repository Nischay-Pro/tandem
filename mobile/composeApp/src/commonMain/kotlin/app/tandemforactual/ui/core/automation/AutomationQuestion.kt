package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.dueSchedules
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.readBudgetDisplaySettings
import app.tandemforactual.ui.core.format.CalendarDate
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.formatShortDate
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_answer_bill
import app.tandemforactual.ui.generated.resources.automation_answer_bill_amount
import app.tandemforactual.ui.generated.resources.automation_answer_bills_more
import app.tandemforactual.ui.generated.resources.automation_answer_bills_more_amount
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
import app.tandemforactual.ui.generated.resources.session_save_in_month
import app.tandemforactual.ui.generated.resources.session_save_this_month
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/**
 * A budget question asked in someone's own words, as the on-device model understood it: what they want ([ask], one of
 * `left`, `spent`, `budgeted`, `balance`, `ready`, `overspent` or `bills`), about which category or account, and for
 * which month (`this`, `last` or `YYYY-MM`). The model only shapes the question; the answer comes from the device's copy.
 */
data class AutomationQuestion(
    val ask: String,
    val category: String? = null,
    val account: String? = null,
    val month: String? = null,
)

/** What Siri says back, read from this device's copy of [budgetId] only. */
suspend fun answerAutomationQuestion(
    database: TandemDatabase,
    budgetId: String,
    question: AutomationQuestion,
    todayIso: String,
): String {
    val month = questionMonth(question.month, todayIso)
    val period =
        if (month == todayIso.take(7)) {
            getString(Res.string.session_save_this_month)
        } else {
            getString(Res.string.session_save_in_month, reportMonthLabel(month))
        }
    val category = automationInput(question.category)
    val read = AutomationReadInput(category = category, month = month)
    return when (question.ask.trim().lowercase()) {
        "left" -> readAutomationBudget(database, budgetId, read, todayIso).leftToSpend(category).sentence
        "spent" -> spentAnswer(database, budgetId, read, todayIso, period)
        "budgeted" -> budgetedAnswer(database, budgetId, read, todayIso, period)
        "balance" -> balanceAnswer(database, budgetId, question.account, todayIso)
        "ready" -> readyAnswer(database, budgetId, read, todayIso, period)
        "overspent" -> overspentAnswer(database, budgetId, month, period)
        "bills" -> billsAnswer(database, budgetId, todayIso)
        else -> getString(Res.string.automation_answer_unknown)
    }
}

private suspend fun spentAnswer(
    database: TandemDatabase,
    budgetId: String,
    read: AutomationReadInput,
    todayIso: String,
    whenText: String,
): String {
    val numbers = readAutomationBudget(database, budgetId, read, todayIso)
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
): String {
    val numbers = readAutomationBudget(database, budgetId, read, todayIso)
    val amount = formatCurrency(numbers.budgetedMinor ?: 0L, numbers.displaySettings)
    return read.category?.let { getString(Res.string.automation_answer_budgeted_category, amount, it, whenText) }
        ?: getString(Res.string.automation_answer_budgeted, amount, whenText)
}

private suspend fun balanceAnswer(
    database: TandemDatabase,
    budgetId: String,
    account: String?,
    todayIso: String,
): String {
    val name = automationInput(account) ?: return getString(Res.string.automation_answer_which_account)
    return readAutomationBudget(database, budgetId, AutomationReadInput(account = name), todayIso).accountBalance(name).sentence
}

private suspend fun readyAnswer(
    database: TandemDatabase,
    budgetId: String,
    read: AutomationReadInput,
    todayIso: String,
    whenText: String,
): String {
    val numbers = readAutomationBudget(database, budgetId, read.copy(category = null), todayIso)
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
        LocalBudgetRepository(database) { 0L }.findRecord(budgetId, "budget-month", month)?.recordBody()
            ?: return getString(Res.string.automation_month_missing, reportMonthLabel(month))
    val over =
        (body["categoryGroups"] as? JsonArray)
            .orEmpty()
            .mapNotNull { it as? JsonObject }
            .flatMap { group -> (group["categories"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject } }
            .filter { (it.longValue("balance") ?: 0L) < 0 }
            .mapNotNull { it.stringValue("name") }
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
    val repository = LocalBudgetRepository(database) { 0L }
    val due = dueSchedules(repository, budgetId, todayIso, ActualDates.addDays(todayIso, BILL_DAYS))
    val settings = repository.readBudgetDisplaySettings(budgetId)
    if (due.isEmpty()) return getString(Res.string.automation_answer_no_bills)
    val first = due.first()
    val day = dayLabel(first.date)
    val amount = first.amountMinor?.let { formatCurrency(kotlin.math.abs(it), settings) }
    val more = due.size - 1
    return when {
        more > 0 && amount != null -> getPluralString(Res.plurals.automation_answer_bills_more_amount, more, first.name, amount, day, more)
        more > 0 -> getPluralString(Res.plurals.automation_answer_bills_more, more, first.name, day, more)
        amount != null -> getString(Res.string.automation_answer_bill_amount, first.name, amount, day)
        else -> getString(Res.string.automation_answer_bill, first.name, day)
    }
}

/** `this`, `last` or a `YYYY-MM` the model gave, as a budget month; anything else means this month. */
internal fun questionMonth(
    month: String?,
    todayIso: String,
): String {
    val current = todayIso.take(7)
    return when (val text = month?.trim()?.lowercase()) {
        null, "", "this" -> current
        "last" -> previousMonth(current)
        else -> text.takeIf { MONTH_TEXT.matches(it) && it <= current } ?: current
    }
}

private fun previousMonth(month: String): String {
    val year = month.take(4).toInt()
    val number = month.substring(5, 7).toInt()
    return if (number == 1) "${year - 1}-12" else "$year-${(number - 1).toString().padStart(2, '0')}"
}

private fun dayLabel(date: String): String =
    formatShortDate(CalendarDate(date.take(4).toInt(), date.substring(5, 7).toInt(), date.substring(8).toInt()))

private val MONTH_TEXT = Regex("^[0-9]{4}-(0[1-9]|1[0-2])$")
private const val BILL_DAYS = 7
