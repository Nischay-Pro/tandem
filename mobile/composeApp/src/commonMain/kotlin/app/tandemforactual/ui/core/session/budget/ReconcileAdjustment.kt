package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.actual.RULES_SET_CATEGORY
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.RECONCILED_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.session.toProjection
import app.tandemforactual.ui.core.session.transactions.newTransactionOptimistic
import app.tandemforactual.ui.core.session.transactions.newTransactionPatch
import kotlin.uuid.Uuid
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The difference between the statement and the cleared balance, which the person chose to add as one transaction, and the
 * account's saved cleared balance it was worked out from.
 */
internal data class ReconcileAdjustment(
    val amountMinor: Long,
    val notes: String,
    val clearedBalanceMinor: Long?,
)

/**
 * The transaction Actual's reconcile creates for a difference: dated today, cleared, with no payee, and a category only
 * when a rule gives it one. It is reconciled with the ticked transactions, as Actual locks it once the balances match.
 */
internal fun BudgetEdits.reconcileAdjustmentWrite(
    budgetId: String,
    accountId: String,
    adjustment: ReconcileAdjustment,
): LocalWriteRequest {
    val operationId = Uuid.random().toString()
    val transactionId = "tandem:${Uuid.random()}"
    val today = host.currentDateIso()
    val locked = mapOf(CLEARED_FIELD to JsonPrimitive(true), RECONCILED_FIELD to JsonPrimitive(true))
    val patch = newTransactionPatch(accountId, adjustment.amountMinor, today, null, null, adjustment.notes)
    val created = newTransactionOptimistic(transactionId, accountId, adjustment.amountMinor, today, null, null, adjustment.notes)
    val optimistic = JsonObject(created + locked)
    return LocalWriteRequest(
        operationId = operationId,
        idempotencyKey = operationId,
        budgetId = budgetId,
        recordType = TRANSACTION_RECORD,
        recordId = transactionId,
        action = LocalWriteAction.CREATE,
        baseRevision = null,
        baseSnapshotJson = null,
        patchJson = JsonObject(patch + locked + (RULES_SET_CATEGORY to JsonPrimitive(true))).toString(),
        optimisticJson = optimistic.toString(),
        createdAtEpochMs = host.nowEpochMillis(),
        optimisticProjection = optimistic.toProjection(),
    )
}
