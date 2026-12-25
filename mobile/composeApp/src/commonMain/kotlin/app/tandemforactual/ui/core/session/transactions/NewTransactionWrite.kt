package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.actual.RULES_SET_CATEGORY
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.IMPORTED_ID_FIELD
import app.tandemforactual.ui.core.IMPORTED_PAYEE_FIELD
import app.tandemforactual.ui.core.IS_CHILD_FIELD
import app.tandemforactual.ui.core.IS_PARENT_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PARENT_ID_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.RECONCILED_FIELD
import app.tandemforactual.ui.core.SCHEDULE_FIELD
import app.tandemforactual.ui.core.STARTING_BALANCE_FIELD
import app.tandemforactual.ui.core.SUBTRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.TRANSFER_ID_FIELD
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.state.NewSplitPart
import kotlin.uuid.Uuid
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal fun TransactionController.prepareNewTransactionWriteRequest(
    budgetId: String,
    transactionId: String,
    target: ValidatedNewTransactionTarget,
    amount: Long,
    date: String,
    payeeId: String?,
    notes: String,
    rulesSetCategory: Boolean,
): LocalWriteRequest {
    val operationId = Uuid.random().toString()
    val split = target.splitLines?.let(::splitLinesJson)
    val requestedCategoryId = target.categoryId.takeIf { split == null }
    val patch =
        newTransactionPatch(target.account.recordId, amount, date, payeeId, requestedCategoryId, notes)
            .withSplit(split)
            .let { if (rulesSetCategory) JsonObject(it + (RULES_SET_CATEGORY to JsonPrimitive(true))) else it }
    val optimistic =
        newTransactionOptimistic(
            transactionId,
            target.account.recordId,
            amount,
            date,
            payeeId,
            requestedCategoryId,
            notes,
        ).withSplit(split)
    return newTransactionWriteRequest(
        operationId,
        budgetId,
        transactionId,
        target.account,
        amount,
        date,
        payeeId,
        requestedCategoryId,
        patch,
        optimistic,
    )
}

internal fun newTransactionPatch(
    accountId: String,
    amount: Long,
    date: String,
    payeeId: String?,
    requestedCategoryId: String?,
    notes: String,
): JsonObject =
    buildJsonObject {
        put(ACCOUNT_FIELD, accountId)
        put(AMOUNT_FIELD, amount)
        put(DATE_FIELD, date)
        put(PAYEE_FIELD, payeeId?.let(::JsonPrimitive) ?: JsonNull)
        put(CATEGORY_FIELD, requestedCategoryId?.let(::JsonPrimitive) ?: JsonNull)
        put(NOTES_FIELD, notes)
        put(CLEARED_FIELD, false)
    }

internal fun newTransactionOptimistic(
    transactionId: String,
    accountId: String,
    amount: Long,
    date: String,
    payeeId: String?,
    categoryId: String?,
    notes: String,
): JsonObject =
    buildJsonObject {
        put(ID_FIELD, transactionId)
        put(ACCOUNT_FIELD, accountId)
        put(AMOUNT_FIELD, amount)
        put(DATE_FIELD, date)
        put(PAYEE_FIELD, payeeId?.let(::JsonPrimitive) ?: JsonNull)
        put(CATEGORY_FIELD, categoryId?.let(::JsonPrimitive) ?: JsonNull)
        put(NOTES_FIELD, notes)
        put(CLEARED_FIELD, false)
        put(RECONCILED_FIELD, JsonNull)
        put(IMPORTED_ID_FIELD, JsonNull)
        put(IMPORTED_PAYEE_FIELD, JsonNull)
        put(STARTING_BALANCE_FIELD, JsonNull)
        put(SCHEDULE_FIELD, JsonNull)
        put(TRANSFER_ID_FIELD, JsonNull)
        put(IS_PARENT_FIELD, false)
        put(IS_CHILD_FIELD, false)
        put(PARENT_ID_FIELD, JsonNull)
        put(SUBTRANSACTIONS_FIELD, JsonArray(emptyList()))
    }

private fun TransactionController.newTransactionWriteRequest(
    operationId: String,
    budgetId: String,
    transactionId: String,
    account: BudgetRecordEntity,
    amount: Long,
    date: String,
    payeeId: String?,
    requestedCategoryId: String?,
    patch: JsonObject,
    optimistic: JsonObject,
): LocalWriteRequest =
    LocalWriteRequest(
        operationId = operationId,
        idempotencyKey = operationId,
        budgetId = budgetId,
        recordType = TRANSACTION_RECORD,
        recordId = transactionId,
        action = LocalWriteAction.CREATE,
        baseRevision = null,
        baseSnapshotJson = null,
        patchJson = patch.toString(),
        optimisticJson = optimistic.toString(),
        createdAtEpochMs = host.nowEpochMillis(),
        optimisticProjection =
            LocalRecordProjection(
                recordDate = date,
                accountId = account.recordId,
                categoryId = requestedCategoryId,
                payeeId = payeeId,
                amountMinor = amount,
                budgetMonth = monthIdOf(date),
            ),
    )

/** A split's lines as the outbox sends them: each an amount and a category, with any notes and own payee. */
private fun splitLinesJson(lines: List<NewSplitPart>): JsonArray =
    JsonArray(
        lines.map { line ->
            buildJsonObject {
                put(AMOUNT_FIELD, line.amountMinor)
                put(CATEGORY_FIELD, line.categoryId.takeIf(String::isNotBlank))
                line.notes.takeIf(String::isNotBlank)?.let { put(NOTES_FIELD, it) }
                line.payeeId?.let { put(PAYEE_FIELD, it) }
            }
        },
    )

private fun JsonObject.withSplit(split: JsonArray?): JsonObject =
    if (split ==
        null
    ) {
        this
    } else {
        JsonObject(this + (SUBTRANSACTIONS_FIELD to split))
    }
