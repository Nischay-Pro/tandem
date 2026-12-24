package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.ACCOUNT_RECORD
import app.tandemforactual.ui.core.CLOSED_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.OFFBUDGET_FIELD
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.parseQueuePayload
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** The budget's accounts as every screen lists and counts them: queued creates added, queued renames, closes and reopens applied. */
internal fun BudgetEditQueue.accountRecordsWithQueuedEdits(
    budgetId: String,
    records: List<BudgetRecordEntity>,
): List<BudgetRecordEntity> = queuedAccountRecords(budgetId, records, budgetReorderQueue.moves)

internal fun queuedAccountRecords(
    budgetId: String,
    records: List<BudgetRecordEntity>,
    moves: List<QueuedBudgetReorder>,
): List<BudgetRecordEntity> {
    val closed =
        moves
            .filter { it.budgetId == budgetId && it.kind in setOf(BudgetReorderKind.CLOSE_ACCOUNT, BudgetReorderKind.REOPEN_ACCOUNT) }
            .associate { it.itemId to (it.kind == BudgetReorderKind.CLOSE_ACCOUNT) }
    val renamed =
        moves
            .filter { it.budgetId == budgetId && it.kind == BudgetReorderKind.RENAME_ACCOUNT }
            .mapNotNull { move ->
                move.payloadJson
                    ?.let(::parseQueuePayload)
                    ?.stringValue(NAME_FIELD)
                    ?.let { move.itemId to it }
            }.toMap()
    return withPendingAccountCreates(budgetId, records, moves).map { record ->
        val named = renamed[record.recordId]?.let { record.withName(it) } ?: record
        closed[record.recordId]?.let { named.withClosed(it) } ?: named
    }
}

private fun BudgetRecordEntity.withClosed(closed: Boolean): BudgetRecordEntity {
    val body = recordBody() ?: return this
    return copy(localJson = JsonObject(body + (CLOSED_FIELD to JsonPrimitive(closed))).toString())
}

internal fun BudgetRecordEntity.withName(name: String): BudgetRecordEntity =
    copy(localJson = recordBody()?.let { JsonObject(it + (NAME_FIELD to JsonPrimitive(name))).toString() } ?: localJson, displayName = name)

internal fun withPendingAccountCreates(
    budgetId: String,
    records: List<BudgetRecordEntity>,
    moves: List<QueuedBudgetReorder>,
): List<BudgetRecordEntity> {
    val pending =
        moves
            .filter { it.budgetId == budgetId && it.kind == BudgetReorderKind.CREATE_ACCOUNT }
            .mapNotNull { move ->
                val payload = move.payloadJson?.let(::parseQueuePayload) ?: return@mapNotNull null
                val name = payload.stringValue(NAME_FIELD) ?: move.name ?: return@mapNotNull null
                BudgetRecordEntity(
                    budgetId = budgetId,
                    recordType = ACCOUNT_RECORD,
                    recordId = move.itemId,
                    remoteJson = null,
                    remoteRevision = null,
                    localJson =
                        buildJsonObject {
                            put(ID_FIELD, move.itemId)
                            put(NAME_FIELD, name)
                            put(OFFBUDGET_FIELD, payload[OFFBUDGET_FIELD]?.jsonPrimitive?.booleanOrNull ?: false)
                            put(CLOSED_FIELD, false)
                        }.toString(),
                    localDeleted = false,
                    remoteDeleted = false,
                    syncGeneration = "local-account",
                    recordDate = null,
                    accountId = null,
                    categoryId = null,
                    payeeId = null,
                    amountMinor = null,
                    budgetMonth = null,
                    displayName = name,
                )
            }
    val pendingIds = pending.mapTo(mutableSetOf()) { it.recordId }
    return records.filterNot { it.recordId in pendingIds } + pending
}
