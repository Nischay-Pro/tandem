package app.tandemforactual.data.queued

import app.tandemforactual.data.actual.MovedMoney
import app.tandemforactual.data.json.longOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A queued template's, auto-assign's or move undo's category amounts, in the order queued. */
fun JsonObject.queuedAssignments(): List<Pair<String, Long>> =
    objects(ASSIGNMENTS_FIELD).mapNotNull { item ->
        val categoryId = item.raw(CATEGORY_ID_FIELD) ?: return@mapNotNull null
        val amountMinor = (item[AMOUNT_MINOR_FIELD] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null
        categoryId to amountMinor
    }

/** The categories a queued Copy last month writes: the shown ones that had a budget row last month when it was queued. */
internal fun JsonObject.queuedCopiedCategories(): List<String> =
    (this[CATEGORY_IDS_FIELD] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

/**
 * The move a queued Move money undoes, or null for a plain move; its money flows back from `to` to `from`. A side with no
 * assigned amount to restore is To budget.
 */
fun JsonObject.queuedUndoneMove(): MovedMoney? {
    val restore = queuedAssignments().toMap().takeIf { it.isNotEmpty() } ?: return null
    val returnedFrom = raw(FROM_CATEGORY_ID_FIELD) ?: return null
    val returnedTo = raw(TO_CATEGORY_ID_FIELD) ?: return null
    val amount = (this[AMOUNT_MINOR_FIELD] as? JsonPrimitive)?.longOrNull ?: return null
    return MovedMoney(returnedTo, returnedFrom, amount, restore[returnedTo] ?: 0L, restore[returnedFrom] ?: 0L, raw(NOTE_AMOUNT_FIELD))
}
