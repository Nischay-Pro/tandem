package app.tandemforactual.ui.core.state

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.CUSTOM_UPCOMING_LENGTH_FIELD
import app.tandemforactual.data.actual.RULE_UNREADABLE_FIELD
import app.tandemforactual.data.actual.upcomingScheduleDates
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.ACCOUNT_ID_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.AMOUNT_OP_FIELD
import app.tandemforactual.ui.core.AMOUNT_RANGE_MINOR_FIELD
import app.tandemforactual.ui.core.COMPLETED_COLUMN
import app.tandemforactual.ui.core.COMPLETE_ACTION
import app.tandemforactual.ui.core.CONDITIONS_FIELD
import app.tandemforactual.ui.core.CREATE_ACTION
import app.tandemforactual.ui.core.DATED_SCHEDULE_ACTIONS
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.EDIT_ACTION
import app.tandemforactual.ui.core.EXPECTED_NEXT_DATE_FIELD
import app.tandemforactual.ui.core.FIELDS_FIELD
import app.tandemforactual.ui.core.FREQUENCY_FIELD
import app.tandemforactual.ui.core.IS_BETWEEN_OPERATOR
import app.tandemforactual.ui.core.IS_OPERATOR
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.NUM1_FIELD
import app.tandemforactual.ui.core.NUM2_FIELD
import app.tandemforactual.ui.core.OP_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.PAYEE_ID_FIELD
import app.tandemforactual.ui.core.POSTS_TRANSACTION_FIELD
import app.tandemforactual.ui.core.POST_ACTION
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.RESTART_ACTION
import app.tandemforactual.ui.core.RESTORE_ACTION
import app.tandemforactual.ui.core.RULE_FIELD_KEY
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.SKIP_ACTION
import app.tandemforactual.ui.core.START_FIELD
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.session.waitsForNewerChoice
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

internal fun liveScheduleSummaries(
    scheduleRecords: List<BudgetRecordEntity>,
    payeeRecords: List<BudgetRecordEntity>,
    accountRecords: List<BudgetRecordEntity>,
    ruleRecords: List<BudgetRecordEntity>,
    pendingActions: List<OutboxOperationEntity> = emptyList(),
    unnamed: String,
): List<LiveScheduleSummary> =
    allScheduleSummaries(scheduleRecords, payeeRecords, accountRecords, ruleRecords, pendingActions, unnamed)
        .filterNot(LiveScheduleSummary::completed)

/** [liveScheduleSummaries] with the completed ones too. */
internal fun allScheduleSummaries(
    scheduleRecords: List<BudgetRecordEntity>,
    payeeRecords: List<BudgetRecordEntity>,
    accountRecords: List<BudgetRecordEntity>,
    ruleRecords: List<BudgetRecordEntity>,
    pendingActions: List<OutboxOperationEntity>,
    unnamed: String,
): List<LiveScheduleSummary> {
    val payees = payeeRecords.mapNotNull { it.recordName()?.let { name -> it.recordId to name } }.toMap()
    val accounts = accountRecords.mapNotNull { it.recordName()?.let { name -> it.recordId to name } }.toMap()
    val transferAccounts =
        payeeRecords
            .mapNotNull { payee -> payee.recordBody()?.stringValue(TRANSFER_ACCT_COLUMN)?.let { payee.recordId to it } }
            .toMap()
    val dateOps = ruleDateOps(ruleRecords)
    val baseSchedules =
        scheduleRecords
            .mapNotNull { record -> baseScheduleSummary(record, payees, accounts, unnamed) }
            .associateBy(LiveScheduleSummary::id)
    val projectedSchedules = baseSchedules.toMutableMap()
    pendingActions
        .filter {
            it.action == CREATE_ACTION && it.status in setOf(QUEUED_STATUS, SENDING_STATUS, UNCERTAIN_STATUS) &&
                it.recordId !in baseSchedules
        }.forEach { action ->
            queuedScheduleSummary(action, payees, accounts, unnamed)?.let { projectedSchedules[action.recordId] = it }
        }
    pendingActions
        .filter { it.action == EDIT_ACTION && it.recordId in projectedSchedules && !it.waitsForNewerChoice() }
        .sortedWith(compareBy(OutboxOperationEntity::createdAtEpochMs, OutboxOperationEntity::operationId))
        .forEach { action ->
            val fields =
                runCatching {
                    Json.parseToJsonElement(action.patchJson).jsonObject[FIELDS_FIELD]?.jsonObject
                }.getOrNull() ?: return@forEach
            val previous = projectedSchedules[action.recordId] ?: return@forEach
            projectedSchedules[action.recordId] = previous.withQueuedEdit(fields, accounts)
        }
    val locallyDeletedScheduleIds = locallyDeletedScheduleIds(pendingActions)
    return projectedSchedules.values
        .filterNot { it.id in locallyDeletedScheduleIds }
        .map {
            it.copy(
                transferAccountId = it.payeeId?.let(transferAccounts::get),
                dateOp = it.ruleId?.let(dateOps::get) ?: it.dateOp,
            )
        }.withQueuedCompletion(pendingActions)
        .withQueuedDateMoves(pendingActions)
        .sortedBy(LiveScheduleSummary::nextDate)
}

private fun List<LiveScheduleSummary>.withQueuedCompletion(pendingActions: List<OutboxOperationEntity>): List<LiveScheduleSummary> {
    val queued = pendingActions.lastOnTheWay(COMPLETE_ACTION, RESTART_ACTION)
    return map { schedule -> queued[schedule.id]?.let { schedule.copy(completed = it == COMPLETE_ACTION) } ?: schedule }
}

/** Each schedule's next date once the posts, skips and their undos still on their way to Actual have run, in order. */
private fun List<LiveScheduleSummary>.withQueuedDateMoves(pendingActions: List<OutboxOperationEntity>): List<LiveScheduleSummary> {
    val moves =
        pendingActions
            .filter { it.action in DATED_SCHEDULE_ACTIONS && it.status in setOf(QUEUED_STATUS, SENDING_STATUS, UNCERTAIN_STATUS) }
            .sortedWith(compareBy(OutboxOperationEntity::createdAtEpochMs, OutboxOperationEntity::operationId))
            .groupBy(OutboxOperationEntity::recordId)
    return map { schedule -> moves[schedule.id]?.fold(schedule, LiveScheduleSummary::afterQueued) ?: schedule }
}

private fun LiveScheduleSummary.afterQueued(action: OutboxOperationEntity): LiveScheduleSummary =
    if (action.action == POST_ACTION || action.action == SKIP_ACTION) {
        val next = upcomingScheduleDates(dateValueJson, ActualDates.addDays(nextDate, 1), 1).firstOrNull()
        when {
            next != null -> copy(nextDate = next)
            action.action == POST_ACTION -> copy(completed = true)
            else -> this
        }
    } else {
        Json
            .parseToJsonElement(action.patchJson)
            .jsonObject
            .stringValue(EXPECTED_NEXT_DATE_FIELD)
            ?.let { copy(nextDate = it) } ?: this
    }

/**
 * Schedules whose last delete or restore still on its way to Actual is a delete. A restore queued by Undo takes one back,
 * even while the delete is being sent.
 */
private fun locallyDeletedScheduleIds(pendingActions: List<OutboxOperationEntity>): Set<String> =
    pendingActions
        .lastOnTheWay(DELETE_ACTION, RESTORE_ACTION)
        .filterValues { it == DELETE_ACTION }
        .keys

/** The last of [actions] still on its way to Actual for each schedule, by schedule id. */
private fun List<OutboxOperationEntity>.lastOnTheWay(vararg actions: String): Map<String, String> =
    filter { it.action in actions && it.status in setOf(QUEUED_STATUS, SENDING_STATUS, UNCERTAIN_STATUS) }
        .associate { it.recordId to it.action }

/** The comparison each rule's date condition uses, by rule id. */
private fun ruleDateOps(ruleRecords: List<BudgetRecordEntity>): Map<String, String> =
    ruleRecords
        .mapNotNull { record ->
            val conditions = record.recordBody()?.get(CONDITIONS_FIELD) as? JsonArray ?: return@mapNotNull null
            val date = conditions.mapNotNull { it as? JsonObject }.firstOrNull { it.stringValue(RULE_FIELD_KEY) == DATE_FIELD }
            date?.stringValue(OP_FIELD)?.let { record.recordId to it }
        }.toMap()

private fun baseScheduleSummary(
    record: BudgetRecordEntity,
    payees: Map<String, String>,
    accounts: Map<String, String>,
    unnamed: String,
): LiveScheduleSummary? {
    val body = record.recordBody() ?: return null
    val nextDate = body.stringValue("next_date") ?: return null
    val payeeId = body.stringValue(PAYEE_FIELD)
    val accountId = body.stringValue(ACCOUNT_FIELD)
    val amountElement = body[AMOUNT_FIELD]
    val amountObject = amountElement as? JsonObject
    val dateObject = body[DATE_FIELD] as? JsonObject
    val amountRange = amountObject?.minorAmountRange()
    return LiveScheduleSummary(
        id = record.recordId,
        name = body.stringValue(NAME_FIELD) ?: payeeId?.let(payees::get) ?: unnamed,
        nextDate = nextDate,
        dateValueJson = body[DATE_FIELD]?.toString() ?: JsonPrimitive(nextDate).toString(),
        accountId = accountId,
        accountName = accountId?.let(accounts::get),
        payeeId = payeeId,
        amountMinor = if (amountRange == null) body.longValue(AMOUNT_FIELD) else null,
        amountRangeMinor = amountRange,
        amountOp = body.stringValue(AMOUNT_OP_FIELD) ?: IS_OPERATOR,
        canSkip = dateObject?.stringValue(FREQUENCY_FIELD) != null,
        ruleId = body.stringValue("rule"),
        postsTransaction = body.booleanValue("posts_transaction") == true,
        customUpcomingLength = body.stringValue(CUSTOM_UPCOMING_LENGTH_FIELD),
        ruleUnreadable = body.booleanValue(RULE_UNREADABLE_FIELD) == true,
        completed = body.booleanValue(COMPLETED_COLUMN) == true,
    )
}

/** This schedule as an edit queued with [fields] leaves it. */
internal fun LiveScheduleSummary.withQueuedEdit(
    fields: JsonObject,
    accounts: Map<String, String>,
): LiveScheduleSummary {
    val dateValue = fields[DATE_FIELD] ?: JsonPrimitive(nextDate)
    val dateObject = dateValue as? JsonObject
    val editedNextDate = dateObject?.stringValue(START_FIELD) ?: dateValue.dateText(nextDate)
    val amountRange = (fields[AMOUNT_RANGE_MINOR_FIELD] as? JsonObject)?.minorAmountRange()
    val isAmountRange = fields.stringValue(AMOUNT_OP_FIELD) == IS_BETWEEN_OPERATOR || AMOUNT_RANGE_MINOR_FIELD in fields
    val editedAccountId = fields.stringValue(ACCOUNT_ID_FIELD) ?: accountId
    return copy(
        name = fields.stringValue(NAME_FIELD) ?: name,
        nextDate = editedNextDate,
        dateValueJson = dateValue.toString(),
        accountId = editedAccountId,
        accountName = editedAccountId?.let { accounts[it] ?: it },
        payeeId = fields.stringValue(PAYEE_ID_FIELD) ?: payeeId,
        amountMinor =
            if (isAmountRange) {
                null
            } else {
                fields.longValue(AMOUNT_MINOR_FIELD) ?: amountMinor
            },
        amountRangeMinor = if (isAmountRange) amountRange else null,
        amountOp = fields.stringValue(AMOUNT_OP_FIELD) ?: amountOp,
        canSkip = dateObject?.stringValue(FREQUENCY_FIELD) != null,
        postsTransaction = fields.booleanValue(POSTS_TRANSACTION_FIELD) ?: postsTransaction,
    )
}

private fun JsonObject.minorAmountRange(): Pair<Long, Long>? {
    val first = longValue(NUM1_FIELD)
    val second = longValue(NUM2_FIELD)
    return if (first != null && second != null) first to second else null
}

private fun JsonElement.dateText(fallback: String): String = (this as? JsonPrimitive)?.contentOrNull ?: fallback
