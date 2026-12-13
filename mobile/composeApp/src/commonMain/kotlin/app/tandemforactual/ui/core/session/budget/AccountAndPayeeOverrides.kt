package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.ACCOUNT_RECORD
import app.tandemforactual.ui.core.CLOSED_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.OFFBUDGET_FIELD
import app.tandemforactual.ui.core.PAYEE_RECORD
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.parseQueuePayload
import app.tandemforactual.ui.core.state.stringValue
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

internal fun BudgetEditQueue.accountNameOverridesFor(budgetId: String): Map<String, String> =
    budgetReorderQueue.moves
        .filter { it.budgetId == budgetId && it.kind == BudgetReorderKind.RENAME_ACCOUNT }
        .associate { it.itemId to (it.payloadJson?.let(::parseQueuePayload)?.stringValue(NAME_FIELD) ?: it.itemId) }

internal fun BudgetEditQueue.accountClosedOverridesFor(budgetId: String): Map<String, Boolean> =
    budgetReorderQueue.moves
        .filter { it.budgetId == budgetId && it.kind in setOf(BudgetReorderKind.CLOSE_ACCOUNT, BudgetReorderKind.REOPEN_ACCOUNT) }
        .associate { it.itemId to (it.kind == BudgetReorderKind.CLOSE_ACCOUNT) }

internal fun BudgetEditQueue.accountRecordsWithPendingCreates(
    budgetId: String,
    records: List<BudgetRecordEntity>,
): List<BudgetRecordEntity> {
    val pending =
        budgetReorderQueue.moves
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

internal fun BudgetEditQueue.payeeRecordsWithPendingCreates(
    budgetId: String,
    records: List<BudgetRecordEntity>,
): List<BudgetRecordEntity> {
    val pending =
        budgetReorderQueue.moves
            .filter { it.budgetId == budgetId && it.kind == BudgetReorderKind.CREATE_PAYEE }
            .mapNotNull { move -> move.name?.let { pendingPayeeRecord(budgetId, move.itemId, it) } }
    val pendingIds = pending.mapTo(mutableSetOf()) { it.recordId }
    return records.filterNot { it.recordId in pendingIds } + pending
}

internal fun BudgetEditQueue.pendingPayeeRecord(
    budgetId: String,
    payeeId: String,
    name: String,
): BudgetRecordEntity =
    BudgetRecordEntity(
        budgetId = budgetId,
        recordType = PAYEE_RECORD,
        recordId = payeeId,
        remoteJson = null,
        remoteRevision = null,
        localJson =
            buildJsonObject {
                put(ID_FIELD, payeeId)
                put(NAME_FIELD, name)
            }.toString(),
        localDeleted = false,
        remoteDeleted = false,
        syncGeneration = "local-payee",
        recordDate = null,
        accountId = null,
        categoryId = null,
        payeeId = null,
        amountMinor = null,
        budgetMonth = null,
        displayName = name,
    )
