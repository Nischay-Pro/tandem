package app.tandemforactual.data.store

import app.tandemforactual.data.actual.approximateAmountThreshold
import app.tandemforactual.data.database.BudgetRecordEntity
import kotlin.math.abs
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The ids of the transactions dated [from] through [through] that a schedule accounts for: those linked to one, and
 * those that pay a repeating schedule's payee about its amount, as a bill entered by hand or imported does.
 */
suspend fun LocalBudgetRepository.scheduledTransactionIds(
    budgetId: String,
    from: String,
    through: String,
): Set<String> {
    requireIdentifier(budgetId, "budgetId")
    val bills = repeatingBills(budgetId)
    return database
        .budgetUsageDao()
        .findScheduleCandidates(budgetId, from, through, bills.keys)
        .filter { paid ->
            val amount = paid.amountMinor
            paid.linked ||
                (amount != null && bills[paid.payeeId].orEmpty().any { abs(amount - it.amount) <= approximateAmountThreshold(it.amount) })
        }.map { it.recordId }
        .toSet()
}

/** The open repeating schedules that take money out, by payee. */
private suspend fun LocalBudgetRepository.repeatingBills(budgetId: String): Map<String, List<ForecastSchedule>> {
    val schedules = findRecords(budgetId, "schedule").mapNotNull { it.bodyWithId() }
    val ruleIds = schedules.mapNotNull { (it["rule"] as? JsonPrimitive)?.content }
    val rules = findRecordsByIds(budgetId, "rule", ruleIds).mapNotNull { it.bodyWithId() }
    return forecastSchedules(schedules, rules)
        .filter { it.amount < 0L && (it.date as? JsonObject)?.containsKey("frequency") == true }
        .mapNotNull { schedule -> schedule.payee?.let { it to schedule } }
        .groupBy({ it.first }, { it.second })
}

private fun BudgetRecordEntity.bodyWithId(): JsonObject? = body()?.let { JsonObject(it + ("id" to JsonPrimitive(recordId))) }
