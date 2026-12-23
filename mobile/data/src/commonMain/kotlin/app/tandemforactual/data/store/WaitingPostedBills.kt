package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualRecurrence
import app.tandemforactual.data.actual.Day
import app.tandemforactual.data.actual.SCHEDULE_POST_DATE_FIELD
import app.tandemforactual.data.actual.SCHEDULE_POST_TRANSACTION_ID_FIELD
import app.tandemforactual.data.actual.UnsupportedRuleException
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.field
import app.tandemforactual.data.formula.transferAccountsByPayee
import app.tandemforactual.data.queued.isOffBudget
import app.tandemforactual.data.queued.parseObject
import app.tandemforactual.data.queued.text
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** What a bill waiting to be posted adds: [transactions] it creates, the bill's own first, and the [schedule] as posting leaves it. */
internal class PostedBillPlan(
    val transactions: List<JsonObject>,
    val schedule: JsonObject?,
)

/**
 * The bills waiting to be posted, by the operation that posts each: the transactions posting creates on the schedule's
 * account, with its payee and amount, dated as the post dates them, and with the category and split the budget's rules
 * give them, and a transfer's other side too. A post counts while it waits to be sent or while the months last read are
 * older than its commit. It stops counting once the synced months hold its transaction, or when it was stopped,
 * rejected, sent with no answer or undone by an unpost that waits behind it. Rules Tandem can't run here, such as
 * formulas, leave the transaction as the schedule has it.
 */
internal suspend fun LocalBudgetRepository.postedBillPlans(
    budgetId: String,
    syncedAtEpochMs: Long?,
    today: Day,
): Map<String, PostedBillPlan> {
    val all = database.outboxDao().findCountableForBudget(budgetId, SCHEDULE_ACTION_RECORD_TYPE)
    val undone =
        all.filter {
            it.action == UNPOST_ACTION && (
                it.status in
                    setOf(
                        "queued",
                        "sending",
                    ) || it.countsAsPosted(syncedAtEpochMs)
            )
        }
    val posts =
        all.filter { post ->
            post.action == POST_ACTION && post.countsAsPosted(syncedAtEpochMs) &&
                undone.none { it.recordId == post.recordId && it.createdAtEpochMs >= post.createdAtEpochMs }
        }
    if (posts.isEmpty()) return emptyMap()
    val requests =
        posts
            .sortedWith(compareBy({ it.createdAtEpochMs }, { it.operationId }))
            .mapNotNull { post -> postRequest(post)?.let { post.operationId to it } }
            .distinctBy { (_, request) -> request.scheduleId to request.dueDate }
    val held = findHeldTransactionIds(budgetId, requests.map { it.second.transactionId })
    val waiting = requests.filter { it.second.transactionId !in held }
    if (waiting.isEmpty()) return emptyMap()
    val bodies =
        listOf("schedule", "rule", "category", "payee", "account").map { type ->
            findRecords(budgetId, type).mapNotNull { it.syncedBody() }
        }
    val bills = PostedBills(bodies[0], bodies[1], bodies[2], bodies[3], bodies[4])
    return waiting
        .mapNotNull { (operationId, request) ->
            bills.plan(request.scheduleId, request.transactionId, request.date, request.dueDate, today)?.let { operationId to it }
        }.toMap()
}

/** The first transaction each [postedBillPlans] plan creates, which is the bill itself. */
internal suspend fun LocalBudgetRepository.postedBillTransactions(
    budgetId: String,
    syncedAtEpochMs: Long?,
): Map<String, JsonObject> = postedBillPlans(budgetId, syncedAtEpochMs, Day.parse(today())).mapValues { it.value.transactions.first() }

/** The transactions posting each open bill among [schedules] creates, with the budget's [rules] run on them. */
internal class PostedBills(
    private val schedules: List<JsonObject>,
    rules: List<JsonObject>,
    categories: List<JsonObject>,
    private val payees: List<JsonObject>,
    private val accounts: List<JsonObject>,
) {
    private val open = forecastSchedules(schedules, rules).associateBy { it.id }
    private val simulated by lazy {
        ForecastRules(rules, schedules, FormulaBudget(emptyList(), categories, emptyList(), payees, accounts, emptyList(), ""))
    }
    private val scheduleBodies = schedules.associateBy { it.field("id") }
    private val transferAccounts = transferAccountsByPayee(payees)
    private val offBudget = accounts.filter { it.isOffBudget() }.mapNotNullTo(HashSet()) { it.field("id") }

    /** What posting [scheduleId] on [date] adds as [transactionId]; null when the bill is not open or has no account. */
    fun transaction(
        scheduleId: String,
        transactionId: String,
        date: String,
    ): JsonObject? = plan(scheduleId, transactionId, date, date, Day(0))?.transactions?.first()

    /**
     * The plan for posting [scheduleId] on [date], which was due on [dueDate]. A bill posted before [today] reaches
     * its date moves the schedule on to its following date, as Actual does, or completes it when it has none.
     */
    fun plan(
        scheduleId: String,
        transactionId: String,
        date: String,
        dueDate: String,
        today: Day,
    ): PostedBillPlan? {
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
        val ruled =
            try {
                simulated.run(bill)
            } catch (_: UnsupportedRuleException) {
                bill
            }
        val source = ruled.asTransaction()
        val target = transferAccounts[ruled["payee"] as String?]
        val partner = target?.takeIf { it != schedule.account }?.let { partnerOf(source, it, schedule.amount) }
        val sameSide = partner != null && (target in offBudget) == (schedule.account in offBudget)
        val linked = if (partner == null) source else JsonObject(source + ("transferId" to partner.getValue("id")) + clearedIf(sameSide))
        return PostedBillPlan(
            listOfNotNull(linked, partner?.let { JsonObject(it + clearedIf(sameSide)) }),
            advanced(schedule, dueDate, today),
        )
    }

    private fun clearedIf(sameSide: Boolean): Map<String, JsonElement> = if (sameSide) mapOf("category" to JsonNull) else emptyMap()

    private fun partnerOf(
        source: JsonObject,
        target: String,
        amount: Long,
    ): JsonObject {
        val payee = transferAccounts.entries.firstOrNull { it.value == source.field("account") }?.key
        return buildJsonObject {
            put("id", source.field("id") + "-transfer")
            put("account", target)
            put("payee", payee)
            put("amount", -amount)
            put("date", source.field("date"))
            put("cleared", false)
            put("reconciled", false)
            put("schedule", source.field("schedule"))
            put("transferId", source.field("id"))
            put("isParent", false)
            put("subtransactions", JsonArray(emptyList()))
        }
    }

    private fun advanced(
        schedule: ForecastSchedule,
        dueDate: String,
        today: Day,
    ): JsonObject? {
        val next = Day.parse(dueDate)
        if (next <= today) return null
        val body = scheduleBodies.getValue(schedule.id)
        val following = ActualRecurrence.nextDateAfter(schedule.date, next)?.takeIf { it > next }
        return JsonObject(
            body +
                if (following !=
                    null
                ) {
                    mapOf("next_date" to JsonPrimitive(following.toString()))
                } else {
                    mapOf("completed" to JsonPrimitive(true))
                },
        )
    }
}

private class PostRequest(
    val scheduleId: String,
    val transactionId: String,
    val date: String,
    val dueDate: String,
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
    val dueDate = payload.text("expectedNextDate")
    val date = fields.text(SCHEDULE_POST_DATE_FIELD) ?: dueDate ?: return null
    return PostRequest(post.recordId, transactionId, date, dueDate ?: date)
}

/** This record as the synced months hold it, so a waiting overlay of a post never feeds the next plan. */
private fun BudgetRecordEntity.syncedBody(): JsonObject? = (remoteJson ?: localJson)?.let(::parseObject)

/** The ids among [ids] whose records the synced months hold, live or deleted. */
private suspend fun LocalBudgetRepository.findHeldTransactionIds(
    budgetId: String,
    ids: List<String>,
): Set<String> =
    ids
        .distinct()
        .chunked(QUERY_ID_CHUNK)
        .flatMap { database.budgetRecordDao().findByIds(budgetId, TRANSACTION_RECORD_TYPE, it) }
        .filter { it.remoteJson != null || it.remoteDeleted }
        .mapTo(HashSet()) { it.recordId }

private fun Map<String, Any?>.asTransaction(): JsonObject {
    val lines = (this["subtransactions"] as? List<*>).orEmpty().map { (it as Map<*, *>).asLine() }
    val extras =
        mapOf(
            "isParent" to JsonPrimitive(this["is_parent"] == true),
            "subtransactions" to JsonArray(lines),
            "cleared" to JsonPrimitive(false),
            "reconciled" to JsonPrimitive(false),
            "notes" to JsonPrimitive(this["notes"] as? String),
            "schedule" to JsonPrimitive(this["schedule"] as? String),
            "id" to JsonPrimitive(this["id"] as? String),
        )
    return JsonObject(asLine() + extras)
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
private const val UNPOST_ACTION = "unpost"
