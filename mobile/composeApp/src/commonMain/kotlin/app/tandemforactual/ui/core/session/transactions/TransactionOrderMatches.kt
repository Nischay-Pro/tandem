package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.orders.OrderApplication
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.IS_PARENT_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.SUBTRANSACTIONS_FIELD
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.toProjection
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_bulk_orders_matched
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * Writes confirmed order matches into their transactions as one action with one undo, through the outbox: each
 * transaction's notes get the order tags, and its items become split lines or, for one item, its category.
 */
internal suspend fun TransactionController.applyOrderMatches(
    budgetId: String,
    applications: List<OrderApplication>,
): Boolean {
    if (!canWriteBulk()) return false
    val byTransaction = applications.groupBy { it.transactionId }
    return runBulkBatches(budgetId, byTransaction.keys.toList(), uiText(Res.string.session_bulk_orders_matched)) { selection, _ ->
        val now = host.nowEpochMillis()
        val mine = selection.requested.flatMap { byTransaction[it].orEmpty() }
        val writes = mine.mapNotNull { selection.orderWrite(budgetId, it, now) }
        BulkBatch(writes, mine.size - writes.size)
    }
}

internal suspend fun TransactionController.isSplit(
    budgetId: String,
    transactionId: String,
): Boolean =
    readBulkSelection(budgetId, listOf(transactionId))
        ?.records
        ?.get(transactionId)
        ?.currentBody()
        ?.hasSplitLines() == true

private fun JsonObject.hasSplitLines(): Boolean = (this[SUBTRANSACTIONS_FIELD] as? JsonArray).orEmpty().isNotEmpty()

/** The write for one match, or null when its transaction is a split already or can't change now. */
private fun BulkSelection.orderWrite(
    budgetId: String,
    application: OrderApplication,
    now: Long,
): BulkWrite? {
    val target = targets.firstOrNull { it.id == application.transactionId } ?: return null
    if (target.parent != null || target.body.hasSplitLines()) return null
    val write = updateWrite(budgetId, application.transactionId, orderFields(application), now) ?: return null
    if (application.lines.isEmpty()) return write
    val optimistic =
        write.request.optimisticJson?.let { json ->
            JsonObject(Json.parseToJsonElement(json).jsonObject + (IS_PARENT_FIELD to JsonPrimitive(true)))
        }
    val request = write.request.copy(optimisticJson = optimistic?.toString(), optimisticProjection = optimistic?.toProjection())
    return BulkWrite(request)
}

private fun orderFields(application: OrderApplication): JsonObject =
    buildJsonObject {
        put(NOTES_FIELD, application.notes)
        when {
            application.lines.isNotEmpty() -> {
                put(CATEGORY_FIELD, JsonNull)
                put(
                    SUBTRANSACTIONS_FIELD,
                    JsonArray(
                        application.lines.map { line ->
                            buildJsonObject {
                                put(AMOUNT_FIELD, line.amountMinor)
                                put(CATEGORY_FIELD, line.categoryId)
                                put(NOTES_FIELD, line.notes)
                            }
                        },
                    ),
                )
            }

            application.categoryId != null -> {
                put(CATEGORY_FIELD, application.categoryId)
            }
        }
    }
