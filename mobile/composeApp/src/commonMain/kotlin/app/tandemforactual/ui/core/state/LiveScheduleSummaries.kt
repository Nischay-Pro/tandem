package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

internal fun liveScheduleSummaries(
    scheduleRecords: List<BudgetRecordEntity>,
    payeeRecords: List<BudgetRecordEntity>,
    accountRecords: List<BudgetRecordEntity>,
    pendingActions: List<OutboxOperationEntity> = emptyList(),
    unnamed: String,
): List<LiveScheduleSummary> {
    val payees = payeeRecords.mapNotNull { it.recordName()?.let { name -> it.recordId to name } }.toMap()
    val accounts = accountRecords.mapNotNull { it.recordName()?.let { name -> it.recordId to name } }.toMap()
    val transferAccounts =
        payeeRecords
            .mapNotNull { payee -> payee.recordBody()?.stringValue("transfer_acct")?.let { payee.recordId to it } }
            .toMap()
    val baseSchedules =
        scheduleRecords
            .mapNotNull { record -> baseScheduleSummary(record, payees, accounts, unnamed) }
            .associateBy(LiveScheduleSummary::id)
    val projectedSchedules = baseSchedules.toMutableMap()
    pendingActions
        .filter { it.action == "create" && it.status in setOf("queued", "sending", "uncertain") && it.recordId !in baseSchedules }
        .forEach { action -> queuedScheduleSummary(action, payees, accounts, unnamed)?.let { projectedSchedules[action.recordId] = it } }
    pendingActions
        .filter { it.action == "edit" && it.recordId in projectedSchedules }
        .sortedWith(compareBy(OutboxOperationEntity::createdAtEpochMs, OutboxOperationEntity::operationId))
        .forEach { action ->
            val fields =
                runCatching {
                    Json.parseToJsonElement(action.patchJson).jsonObject["fields"]?.jsonObject
                }.getOrNull() ?: return@forEach
            val previous = projectedSchedules[action.recordId] ?: return@forEach
            projectedSchedules[action.recordId] = previous.withQueuedEdit(fields, accounts)
        }
    val locallyDeletedScheduleIds =
        pendingActions
            .filter { it.action == "delete" && it.status in setOf("queued", "sending", "uncertain") }
            .mapTo(mutableSetOf(), OutboxOperationEntity::recordId)
    return projectedSchedules.values
        .filterNot { it.id in locallyDeletedScheduleIds }
        .map { it.copy(transferAccountId = it.payeeId?.let(transferAccounts::get)) }
        .sortedBy(LiveScheduleSummary::nextDate)
}

private fun baseScheduleSummary(
    record: BudgetRecordEntity,
    payees: Map<String, String>,
    accounts: Map<String, String>,
    unnamed: String,
): LiveScheduleSummary? {
    val body = record.recordBody() ?: return null
    if (body.booleanValue("completed") == true) return null
    val nextDate = body.stringValue("next_date") ?: return null
    val payeeId = body.stringValue("payee")
    val accountId = body.stringValue("account")
    val amountElement = body["amount"]
    val amountObject = amountElement as? JsonObject
    val dateObject = body["date"] as? JsonObject
    val amountRange = amountObject?.minorAmountRange()
    return LiveScheduleSummary(
        id = record.recordId,
        name = body.stringValue("name") ?: payeeId?.let(payees::get) ?: unnamed,
        nextDate = nextDate,
        dateValueJson = body["date"]?.toString() ?: JsonPrimitive(nextDate).toString(),
        accountId = accountId,
        accountName = accountId?.let(accounts::get),
        payeeId = payeeId,
        amountMinor = if (amountRange == null) body.longValue("amount") else null,
        amountRangeMinor = amountRange,
        amountOp = body.stringValue("amountOp") ?: "is",
        canSkip = dateObject?.stringValue("frequency") != null,
        ruleId = body.stringValue("rule"),
        postsTransaction = body.booleanValue("posts_transaction") == true,
    )
}

private fun LiveScheduleSummary.withQueuedEdit(
    fields: JsonObject,
    accounts: Map<String, String>,
): LiveScheduleSummary {
    val dateValue = fields["date"] ?: JsonPrimitive(nextDate)
    val dateObject = dateValue as? JsonObject
    val editedNextDate = dateObject?.stringValue("start") ?: dateValue.dateText(nextDate)
    val amountRange = (fields["amountRangeMinor"] as? JsonObject)?.minorAmountRange()
    val isAmountRange = fields.stringValue("amountOp") == "isbetween" || "amountRangeMinor" in fields
    val editedAccountId = fields.stringValue("accountId") ?: accountId
    return copy(
        name = fields.stringValue("name") ?: name,
        nextDate = editedNextDate,
        dateValueJson = dateValue.toString(),
        accountId = editedAccountId,
        accountName = editedAccountId?.let { accounts[it] ?: it },
        payeeId = fields.stringValue("payeeId") ?: payeeId,
        amountMinor =
            if (isAmountRange) {
                null
            } else {
                fields.longValue("amountMinor") ?: amountMinor
            },
        amountRangeMinor = if (isAmountRange) amountRange else null,
        amountOp = fields.stringValue("amountOp") ?: amountOp,
        canSkip = dateObject?.stringValue("frequency") != null,
        postsTransaction = fields.booleanValue("postsTransaction") ?: postsTransaction,
    )
}

private fun JsonObject.minorAmountRange(): Pair<Long, Long>? {
    val first = longValue("num1")
    val second = longValue("num2")
    return if (first != null && second != null) first to second else null
}

private fun JsonElement.dateText(fallback: String): String = (this as? JsonPrimitive)?.contentOrNull ?: fallback
