package app.tandemforactual.api.client

import app.tandemforactual.data.actual.OperationOutcome
import app.tandemforactual.data.actual.TEACHES_CATEGORIES
import app.tandemforactual.data.actual.TandemTransactionIds
import app.tandemforactual.data.actual.createInput
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.migration.dropImportTables
import app.tandemforactual.data.store.BudgetSyncProtocolException
import app.tandemforactual.data.store.bulkGroupOf
import app.tandemforactual.data.store.requireWritable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

suspend fun ActualDirectBudget.submit(
    operationId: String,
    transactionId: String,
    action: String,
    patch: JsonObject,
    baseSnapshot: JsonObject?,
    group: String? = null,
    learnCategories: Boolean = false,
) = locked {
    writeLock.requireWritable(groupId)
    operations.submit(operationId, transactionId, action, patch, baseSnapshot, group, learnCategories)
}

internal suspend fun ActualDirectBudget.outcome(operationId: String) = locked { operations.find(operationId) }

/** The transaction each of [tandemIds] was added as, leaving out those not in the budget. */
suspend fun ActualDirectBudget.transactionIds(tandemIds: Collection<String>): Map<String, String> =
    locked { TandemTransactionIds(db).rows(tandemIds) }

/**
 * Applies a transaction assigned to this budget's direct outbox. The caller must establish ownership of the
 * outbox before switching from the gateway.
 */
internal suspend fun ActualDirectBudget.submit(operation: OutboxOperationEntity): OperationOutcome {
    if (operation.budgetId != groupId || operation.recordType != "transaction") {
        throw BudgetSyncProtocolException("The operation does not belong to this direct transaction outbox")
    }
    val action =
        when (operation.action) {
            "CREATE" -> "create"
            "UPDATE" -> "update"
            "DELETE" -> "delete"
            else -> throw BudgetSyncProtocolException("This action is unavailable in the direct transaction outbox")
        }
    val sent = BudgetSyncJson.parseJsonObject(operation.patchJson)
    val patch = JsonObject(sent - TEACHES_CATEGORIES)
    val group = bulkGroupOf(operation.idempotencyKey)
    return submit(
        operation.operationId,
        operation.recordId,
        action,
        if (action == "create") createInput(patch) else patch,
        operation.baseSnapshotJson?.let(BudgetSyncJson::parseJsonObject),
        group,
        learnCategories = group == null && (sent[TEACHES_CATEGORIES] as? JsonPrimitive)?.booleanOrNull == true,
    )
}

/** A consistent copy of the budget's database, taken under the sync lock so no edit or sync is half written. */
suspend fun ActualDirectBudget.snapshot(
    files: ActualBudgetFiles,
    budgetId: String,
): ByteArray =
    locked {
        files.snapshot(budgetId) { path ->
            files.exportPlain(budgetId, db, path)
            dropImportTables(path)
        }
    }
