package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.EARLY_PAYMENT_DAYS
import app.tandemforactual.data.actual.owedScheduleDate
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
): List<Pair<DueSchedule, Boolean>> {
    val open =
        repository.findRecords(budgetId, "schedule").mapNotNull { record ->
            val body = record.body() ?: return@mapNotNull null
            if ((body["completed"] as? JsonPrimitive)?.booleanOrNull == true) return@mapNotNull null
            val next = body.text("next_date")?.takeIf { it <= through } ?: return@mapNotNull null
            Triple(record.recordId, body, next)
        }
    val earliest = open.minOfOrNull { it.third } ?: return emptyList()
    val linked = repository.scheduleLinkedDates(budgetId, ActualDates.addDays(earliest, -EARLY_PAYMENT_DAYS))
    return open
        .mapNotNull { (id, body, stored) ->
            val next = body.owedDate(stored, linked[id].orEmpty(), from)?.takeIf { it in from..through } ?: return@mapNotNull null
            val name = body.text("name")?.takeIf { it.isNotBlank() } ?: "A scheduled payment"
            val amount = body["amount"]
            DueSchedule("$id@$next", id, name, next, (amount as? JsonPrimitive)?.longOrNull) to isIncome(amount)
        }.sortedBy { it.first.date }
}

/** The dates of the transactions dated [from] on that are linked to a schedule, by schedule id. */
suspend fun LocalBudgetRepository.scheduleLinkedDates(
    budgetId: String,
    from: String,
): Map<String, List<String>> =
    findRecords(budgetId, "transaction", fromDate = from)
        .mapNotNull { record ->
            val body = record.body() ?: return@mapNotNull null
            val schedule = body.text("schedule") ?: return@mapNotNull null
            body.text("date")?.let { schedule to it }
        }.groupBy({ it.first }, { it.second })

private fun JsonObject.owedDate(
    stored: String,
    linkedDates: List<String>,
    today: String,
): String? =
    owedScheduleDate(
        stored,
        this["date"]?.toString() ?: JsonPrimitive(stored).toString(),
        null,
        (this["posts_transaction"] as? JsonPrimitive)?.booleanOrNull == true,
        linkedDates,
        today,
    )

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

private fun isIncome(amount: JsonElement?): Boolean =
    when (amount) {
        is JsonPrimitive -> (amount.longOrNull ?: 0L) > 0L
        is JsonObject -> listOf("num1", "num2").all { ((amount[it] as? JsonPrimitive)?.longOrNull ?: 0L) > 0L }
        else -> false
    }
