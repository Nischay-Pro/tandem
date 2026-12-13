package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.actual.RULES_SET_CATEGORY
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import kotlin.uuid.Uuid
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val BUDGET_MONTH_LENGTH = "yyyy-MM".length

/** Account and applicable transaction fields after filtering and validation. */
internal data class ValidatedNewTransactionTarget(
    val account: BudgetRecordEntity,
    val categoryId: String?,
    val splitLines: List<Pair<Long, String>>?,
)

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
        newTransactionPatch(target.account, amount, date, payeeId, requestedCategoryId, notes)
            .withSplit(split)
            .let { if (rulesSetCategory) JsonObject(it + (RULES_SET_CATEGORY to JsonPrimitive(true))) else it }
    val optimistic =
        newTransactionOptimistic(
            transactionId,
            target.account,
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

private fun newTransactionPatch(
    account: BudgetRecordEntity,
    amount: Long,
    date: String,
    payeeId: String?,
    requestedCategoryId: String?,
    notes: String,
): JsonObject =
    buildJsonObject {
        put("account", account.recordId)
        put("amount", amount)
        put("date", date)
        put("payee", payeeId?.let(::JsonPrimitive) ?: JsonNull)
        put("category", requestedCategoryId?.let(::JsonPrimitive) ?: JsonNull)
        put("notes", notes)
        put("cleared", false)
    }

private fun newTransactionOptimistic(
    transactionId: String,
    account: BudgetRecordEntity,
    amount: Long,
    date: String,
    payeeId: String?,
    categoryId: String?,
    notes: String,
): JsonObject =
    buildJsonObject {
        put("id", transactionId)
        put("account", account.recordId)
        put("amount", amount)
        put("date", date)
        put("payee", payeeId?.let(::JsonPrimitive) ?: JsonNull)
        put("category", categoryId?.let(::JsonPrimitive) ?: JsonNull)
        put("notes", notes)
        put("cleared", false)
        put("reconciled", JsonNull)
        put("importedId", JsonNull)
        put("importedPayee", JsonNull)
        put("startingBalance", JsonNull)
        put("schedule", JsonNull)
        put("transferId", JsonNull)
        put("isParent", false)
        put("isChild", false)
        put("parentId", JsonNull)
        put("subtransactions", JsonArray(emptyList()))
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
        recordType = "transaction",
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
                budgetMonth = date.take(BUDGET_MONTH_LENGTH),
            ),
    )

/** A split's lines as the outbox sends them: each an amount and a category. */
private fun splitLinesJson(lines: List<Pair<Long, String>>): JsonArray =
    JsonArray(
        lines.map { (amount, category) ->
            buildJsonObject {
                put("amount", amount)
                put("category", category)
            }
        },
    )

private fun JsonObject.withSplit(split: JsonArray?): JsonObject =
    if (split ==
        null
    ) {
        this
    } else {
        JsonObject(this + ("subtransactions" to split))
    }
