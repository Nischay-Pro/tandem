package app.tandemforactual.data.store

import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.json.longOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What a home-screen widget shows for the selected budget; amounts are null when unknown or hidden, and [budgetName] when
 * the budget has no name. For a tracking budget, [readyToAssignMinor] is what was saved this month.
 */
data class BudgetWidgetSummary(
    val budgetName: String?,
    val readyToAssignMinor: Long?,
    val spentMinor: Long?,
    val amountsHidden: Boolean,
    val displaySettings: BudgetDisplaySettings?,
    val locked: Boolean = false,
    val tracking: Boolean = false,
)

private val WIDGET_CLOSING_PREFERENCES = listOf("biometricLockEnabled", "selectedBudgetEncrypted")

internal class WidgetBudget(
    val id: String,
    val name: String?,
    val closed: Boolean,
    val amountsHidden: Boolean,
    val locked: Boolean,
)

/** The open budget as widgets see it: closed while app lock or encryption protects it, and amounts hidden then or in privacy mode. */
internal fun widgetBudget(preferences: Map<String, String>): WidgetBudget? {
    val id = sharedBudgetId(preferences) ?: return null
    val name = preferences["selectedBudget"]?.takeIf(String::isNotBlank)
    val closed = WIDGET_CLOSING_PREFERENCES.any { preferences[it] == "true" }
    val locked = preferences["selectedBudgetEncrypted"] == "true"
    return WidgetBudget(id, name, closed, amountsHidden = closed || preferences["privacyModeEnabled"] == "true", locked = locked)
}

/** Ready to assign and net spending this month from an Actual budget month record; refunds beyond spending count as zero. */
fun budgetMonthTotals(budgetMonthJson: String): Pair<Long?, Long?> = budgetMonth(budgetMonthJson)?.let(::monthTotals) ?: (null to null)

private fun monthTotals(month: JsonObject): Pair<Long?, Long?> =
    month.long("toBudget") to month.long("totalSpent")?.let { (-it).coerceAtLeast(0) }

/** A tracking month's savings, Actual's `real-saved`: income received less net spending. */
fun trackingSavedMinor(budgetMonthJson: String): Long? = budgetMonth(budgetMonthJson)?.let(::savedMinor)

private fun savedMinor(month: JsonObject): Long? {
    val income = month.long("totalIncome") ?: return null
    val spent = month.long("totalSpent") ?: return null
    return income + spent
}

private fun budgetMonth(json: String): JsonObject? = runCatching { Json.parseToJsonElement(json) as? JsonObject }.getOrNull()

private fun JsonObject.long(name: String): Long? = (this[name] as? JsonPrimitive)?.longOrNull

/**
 * Null when no budget is open. Amounts are for the month of [todayIso], with budget edits still waiting to sync, and stay
 * hidden while app lock, privacy mode or encryption protects the budget.
 */
suspend fun budgetWidgetSummary(
    repository: LocalBudgetRepository,
    preferences: Map<String, String>,
    todayIso: String,
): BudgetWidgetSummary? {
    val budget = widgetBudget(preferences) ?: return null
    if (budget.amountsHidden) {
        return BudgetWidgetSummary(budget.name, null, null, amountsHidden = true, displaySettings = null, locked = budget.locked)
    }
    val month = repository.queuedBudgetMonth(budget.id, todayIso.take(CivilCalendar.MONTH_TEXT_LENGTH))
    val (ready, spent) = month?.let(::monthTotals) ?: (null to null)
    val settings = repository.readBudgetDisplaySettings(budget.id)
    val tracking = settings?.budgetType == "tracking"
    val headline = if (tracking) month?.let(::savedMinor) else ready
    return BudgetWidgetSummary(budget.name, headline, spent, amountsHidden = false, displaySettings = settings, tracking = tracking)
}
