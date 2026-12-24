package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.EARLY_PAYMENT_DAYS
import app.tandemforactual.data.actual.owedScheduleDate
import app.tandemforactual.data.actual.scheduledAmount
import app.tandemforactual.data.json.longOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * A schedule's next payment: [key] is the schedule id and date, so a moved or skipped one counts as new. A range's
 * amount is its rounded midpoint, as Actual's `getScheduledAmount` gives it.
 */
data class DueSchedule(
    val key: String,
    val scheduleId: String,
    val name: String,
    val date: String,
    val amountMinor: Long?,
    /** Both ends, as Actual keeps them, when the schedule's amount is a range. */
    val rangeMinor: Pair<Long, Long>? = null,
    /** The schedule's amount is only roughly what will be paid. */
    val approximate: Boolean = false,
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
    val ruleIds = open.mapNotNull { it.second.text("rule") }
    val dateOps = repository.scheduleDateOps(budgetId, ruleIds)
    val approximate = repository.scheduleApproximateAmounts(budgetId, ruleIds)
    return open
        .mapNotNull { (id, body, stored) ->
            val next =
                body.owedDate(stored, dateOps[body.text("rule")], linked[id].orEmpty(), from)?.takeIf { it in from..through }
                    ?: return@mapNotNull null
            val name = body.text("name")?.takeIf { it.isNotBlank() } ?: "A scheduled payment"
            val amount = body["amount"]
            val amountMinor = (amount as? JsonObject)?.let(::scheduledAmount) ?: (amount as? JsonPrimitive)?.longOrNull
            val range = (amount as? JsonObject)?.let(::amountRange)
            DueSchedule("$id@$next", id, name, next, amountMinor, range, body.text("rule") in approximate) to isIncome(amount)
        }.sortedBy { it.first.date }
}

/** The ids of the schedule rules whose amount condition says "about" rather than exactly. */
suspend fun LocalBudgetRepository.scheduleApproximateAmounts(
    budgetId: String,
    ruleIds: Collection<String>,
): Set<String> =
    findRecordsByIds(budgetId, "rule", ruleIds)
        .filter { record ->
            val conditions = record.body()?.get("conditions") as? JsonArray ?: return@filter false
            conditions.mapNotNull { it as? JsonObject }.any { it.text("field") == "amount" && it.text("op") == "isapprox" }
        }.map { it.recordId }
        .toSet()

private fun amountRange(amount: JsonObject): Pair<Long, Long>? {
    val low = (amount["num1"] as? JsonPrimitive)?.longOrNull
    val high = (amount["num2"] as? JsonPrimitive)?.longOrNull
    return if (low != null && high != null) low to high else null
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

/**
 * The comparison each schedule rule's date condition uses, by rule id: `is` needs the exact date, while Actual's
 * default `isapprox` also counts a payment up to two days early.
 */
suspend fun LocalBudgetRepository.scheduleDateOps(
    budgetId: String,
    ruleIds: Collection<String>,
): Map<String, String> =
    findRecordsByIds(budgetId, "rule", ruleIds)
        .mapNotNull { record ->
            val conditions = record.body()?.get("conditions") as? JsonArray ?: return@mapNotNull null
            val date = conditions.mapNotNull { it as? JsonObject }.firstOrNull { it.text("field") == "date" }
            date?.text("op")?.let { record.recordId to it }
        }.toMap()

private fun JsonObject.owedDate(
    stored: String,
    dateOp: String?,
    linkedDates: List<String>,
    today: String,
): String? =
    owedScheduleDate(
        stored,
        this["date"]?.toString() ?: JsonPrimitive(stored).toString(),
        dateOp,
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
