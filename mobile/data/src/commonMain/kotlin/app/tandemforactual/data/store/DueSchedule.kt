package app.tandemforactual.data.store

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** A schedule's next payment: [key] is the schedule id and date, so a moved or skipped one counts as new. */
data class DueSchedule(
    val key: String,
    val scheduleId: String,
    val name: String,
    val date: String,
    val amountMinor: Long?,
)

/** Open schedules whose next payment falls from [from] through [through], soonest first. */
suspend fun dueSchedules(
    repository: LocalBudgetRepository,
    budgetId: String,
    from: String,
    through: String,
): List<DueSchedule> = openSchedules(repository, budgetId, from, through).map { it.first }

/** [dueSchedules] that take money out: an income schedule, fixed or between two amounts, isn't a bill. */
suspend fun dueBills(
    repository: LocalBudgetRepository,
    budgetId: String,
    from: String,
    through: String,
): List<DueSchedule> = openSchedules(repository, budgetId, from, through).filterNot { it.second }.map { it.first }

private suspend fun openSchedules(
    repository: LocalBudgetRepository,
    budgetId: String,
    from: String,
    through: String,
): List<Pair<DueSchedule, Boolean>> =
    repository
        .findRecords(budgetId, "schedule")
        .mapNotNull { record ->
            val body = record.body() ?: return@mapNotNull null
            if ((body["completed"] as? JsonPrimitive)?.booleanOrNull == true) return@mapNotNull null
            val next = (body["next_date"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            if (next < from || next > through) return@mapNotNull null
            val name = (body["name"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: "A scheduled payment"
            val amount = body["amount"]
            val due = DueSchedule("${record.recordId}@$next", record.recordId, name, next, (amount as? JsonPrimitive)?.longOrNull)
            due to isIncome(amount)
        }.sortedBy { it.first.date }

private fun isIncome(amount: JsonElement?): Boolean =
    when (amount) {
        is JsonPrimitive -> (amount.longOrNull ?: 0L) > 0L
        is JsonObject -> listOf("num1", "num2").all { ((amount[it] as? JsonPrimitive)?.longOrNull ?: 0L) > 0L }
        else -> false
    }
