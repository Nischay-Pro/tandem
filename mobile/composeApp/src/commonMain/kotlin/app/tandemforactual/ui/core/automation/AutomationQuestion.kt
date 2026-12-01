package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.dueSchedules
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.readBudgetDisplaySettings
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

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
    val period = if (month == todayIso.take(7)) "this month" else "in ${monthLabel(month)}"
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
        else -> UNKNOWN_QUESTION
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
    return read.category?.let { "You spent $amount on $it $whenText." } ?: "You spent $amount $whenText."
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
    return read.category?.let { "$amount is budgeted for $it $whenText." } ?: "$amount is budgeted $whenText."
}

private suspend fun balanceAnswer(
    database: TandemDatabase,
    budgetId: String,
    account: String?,
    todayIso: String,
): String {
    val name = automationInput(account) ?: return "Which account? Ask about one by name, such as your checking account."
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
    val ready = numbers.toBudgetMinor ?: return "This budget tracks spending, so there’s nothing to assign."
    val amount = formatCurrency(kotlin.math.abs(ready), numbers.displaySettings)
    return if (ready < 0) "You’ve assigned $amount more than you have $whenText." else "$amount is ready to assign $whenText."
}

private suspend fun overspentAnswer(
    database: TandemDatabase,
    budgetId: String,
    month: String,
    whenText: String,
): String {
    val body =
        LocalBudgetRepository(database) { 0L }.findRecord(budgetId, "budget-month", month)?.recordBody()
            ?: return "This device has no budget for ${monthLabel(month)} yet. Open Tandem to sync it."
    val over =
        (body["categoryGroups"] as? JsonArray)
            .orEmpty()
            .mapNotNull { it as? JsonObject }
            .flatMap { group -> (group["categories"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject } }
            .filter { (it.longValue("balance") ?: 0L) < 0 }
            .mapNotNull { it.stringValue("name") }
    return when (over.size) {
        0 -> "Nothing is over budget $whenText."
        1 -> "${over.single()} is over budget $whenText."
        else -> "${over.dropLast(1).joinToString(", ")} and ${over.last()} are over budget $whenText."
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
    if (due.isEmpty()) return "Nothing is due in the next week."
    val first = due.first()
    val amount = first.amountMinor?.let { " for ${formatCurrency(kotlin.math.abs(it), settings)}" }.orEmpty()
    val more = if (due.size > 1) " and ${due.size - 1} more" else ""
    return "${first.name}$amount on ${dayLabel(first.date)}$more ${if (due.size > 1) "are" else "is"} due this week."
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

private fun monthLabel(month: String): String = "${MONTH_NAMES[month.substring(5, 7).toInt() - 1]} ${month.take(4)}"

private fun dayLabel(date: String): String = "${date.substring(8).toInt()} ${MONTH_NAMES[date.substring(5, 7).toInt() - 1].take(3)}"

private val MONTH_TEXT = Regex("^[0-9]{4}-(0[1-9]|1[0-2])$")
private val MONTH_NAMES =
    listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
private const val BILL_DAYS = 7

internal const val UNKNOWN_QUESTION =
    "Tandem can answer what’s left, spent or budgeted, account balances, what’s ready to assign, what’s over budget and " +
        "which bills are due."
