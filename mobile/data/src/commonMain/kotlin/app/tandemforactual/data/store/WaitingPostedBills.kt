package app.tandemforactual.data.store

import app.tandemforactual.data.actual.SCHEDULE_POST_DATE_FIELD
import app.tandemforactual.data.actual.SCHEDULE_POST_TRANSACTION_ID_FIELD
import app.tandemforactual.data.actual.UnsupportedRuleException
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.queued.parseObject
import app.tandemforactual.data.queued.text
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The transactions bills waiting to be posted will create, by the operation that posts them: on the schedule's account,
 * with its payee and amount, dated as the post dates them, and with the category and split the budget's rules give
 * them. A post counts while it waits to be sent or while the months last read are older than its commit; a transaction
 * the synced months already hold, whatever its state, is not counted again, nor is a post that was stopped, rejected
 * or sent with no answer. Rules Tandem can't run here, such as formulas, leave the transaction as the schedule has it.
 */
internal suspend fun LocalBudgetRepository.postedBillTransactions(
    budgetId: String,
    syncedAtEpochMs: Long?,
): Map<String, JsonObject> {
    val posts =
        database
            .outboxDao()
            .findCountableForBudget(budgetId, SCHEDULE_ACTION_RECORD_TYPE)
            .filter { it.action == POST_ACTION && it.countsAsPosted(syncedAtEpochMs) }
    if (posts.isEmpty()) return emptyMap()
    val requests = posts.mapNotNull { post -> postRequest(post)?.let { post.operationId to it } }
    val held = findTransactionIds(budgetId, requests.map { it.second.transactionId })
    val waiting = requests.filter { it.second.transactionId !in held }
    if (waiting.isEmpty()) return emptyMap()
    val bodies =
        listOf("schedule", "rule", "category", "payee", "account").map { type ->
            findRecords(budgetId, type).mapNotNull { it.body() }
        }
    val bills = PostedBills(bodies[0], bodies[1], bodies[2], bodies[3], bodies[4])
    return waiting
        .mapNotNull { (operationId, request) ->
            bills.transaction(request.scheduleId, request.transactionId, request.date)?.let { operationId to it }
        }.toMap()
}

/** The transactions posting each open bill among [schedules] creates, with the budget's [rules] run on them. */
internal class PostedBills(
    schedules: List<JsonObject>,
    rules: List<JsonObject>,
    categories: List<JsonObject>,
    payees: List<JsonObject>,
    accounts: List<JsonObject>,
) {
    private val open = forecastSchedules(schedules, rules).associateBy { it.id }
    private val simulated by lazy {
        ForecastRules(rules, schedules, FormulaBudget(emptyList(), categories, emptyList(), payees, accounts, emptyList(), ""))
    }

    /** What posting [scheduleId] on [date] adds as [transactionId]; null when the bill is not open or has no account. */
    fun transaction(
        scheduleId: String,
        transactionId: String,
        date: String,
    ): JsonObject? {
        val schedule = open[scheduleId]?.takeIf { it.account != UNASSIGNED_ACCOUNT } ?: return null
        val bill =
            mapOf(
                "id" to transactionId,
                "account" to schedule.account,
                "amount" to schedule.amount,
                "payee" to schedule.payee,
                "date" to date,
                "schedule" to schedule.id,
                "cleared" to false,
            )
        return try {
            simulated.run(bill)
        } catch (_: UnsupportedRuleException) {
            bill
        }.asTransaction()
    }
}

private class PostRequest(
    val scheduleId: String,
    val transactionId: String,
    val date: String,
)

private fun OutboxOperationEntity.countsAsPosted(syncedAtEpochMs: Long?): Boolean =
    when (status) {
        "queued", "sending" -> true
        "committed" -> syncedAtEpochMs == null || updatedAtEpochMs > syncedAtEpochMs
        else -> false
    }

private fun postRequest(post: OutboxOperationEntity): PostRequest? {
    val payload = parseObject(post.patchJson) ?: return null
    val fields = payload["fields"] as? JsonObject ?: return null
    val transactionId = fields.text(SCHEDULE_POST_TRANSACTION_ID_FIELD) ?: return null
    val date = fields.text(SCHEDULE_POST_DATE_FIELD) ?: payload.text("expectedNextDate") ?: return null
    return PostRequest(post.recordId, transactionId, date)
}

private suspend fun LocalBudgetRepository.findTransactionIds(
    budgetId: String,
    ids: List<String>,
): Set<String> =
    ids
        .distinct()
        .chunked(QUERY_ID_CHUNK)
        .flatMap { database.budgetRecordDao().findByIds(budgetId, TRANSACTION_RECORD_TYPE, it) }
        .mapTo(HashSet()) { it.recordId }

private fun Map<String, Any?>.asTransaction(): JsonObject {
    val lines = (this["subtransactions"] as? List<*>).orEmpty().map { (it as Map<*, *>).asLine() }
    return JsonObject(asLine() + ("isParent" to JsonPrimitive(this["is_parent"] == true)) + ("subtransactions" to JsonArray(lines)))
}

private fun Map<*, *>.asLine(): JsonObject {
    val line = this
    return buildJsonObject {
        put("account", line["account"] as? String)
        put("payee", line["payee"] as? String)
        put("category", line["category"] as? String)
        put("amount", line["amount"] as? Number)
        put("date", line["date"] as? String)
    }
}

private const val POST_ACTION = "post"
