package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.database.BudgetRecordEntity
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
        .associate { it.itemId to (it.payloadJson?.let(::parseQueuePayload)?.stringValue("name") ?: it.itemId) }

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
                val name = payload.stringValue("name") ?: move.name ?: return@mapNotNull null
                BudgetRecordEntity(
                    budgetId = budgetId,
                    recordType = "account",
                    recordId = move.itemId,
                    remoteJson = null,
                    remoteRevision = null,
                    localJson =
                        buildJsonObject {
                            put("id", move.itemId)
                            put("name", name)
                            put("offbudget", payload["offbudget"]?.jsonPrimitive?.booleanOrNull ?: false)
                            put("closed", false)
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
        recordType = "payee",
        recordId = payeeId,
        remoteJson = null,
        remoteRevision = null,
        localJson =
            buildJsonObject {
                put("id", payeeId)
                put("name", name)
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
