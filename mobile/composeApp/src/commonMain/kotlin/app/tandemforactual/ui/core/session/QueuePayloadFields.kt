package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.StatementImportItem
import app.tandemforactual.data.actual.MovedMoney
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.ACCOUNT_ID_FIELD
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.ASSIGNMENTS_FIELD
import app.tandemforactual.ui.core.CATEGORY_IDS_FIELD
import app.tandemforactual.ui.core.CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.FROM_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.IMPORTED_ID_FIELD
import app.tandemforactual.ui.core.MATCH_ID_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.NOTE_AMOUNT_FIELD
import app.tandemforactual.ui.core.PAYEE_NAME_FIELD
import app.tandemforactual.ui.core.SKIPPED_CATEGORY_IDS_FIELD
import app.tandemforactual.ui.core.TARGET_ACCOUNT_ID_FIELD
import app.tandemforactual.ui.core.TO_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.TRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSFER_ACCOUNT_ID_FIELD
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

internal fun JsonObject.requiredAssignments(): List<Pair<String, Long>> =
    (this[ASSIGNMENTS_FIELD] as? JsonArray)
        ?.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val categoryId = item.stringValue(CATEGORY_ID_FIELD) ?: return@mapNotNull null
            val amountMinor = item[AMOUNT_MINOR_FIELD]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            categoryId to amountMinor
        }.orEmpty()

/**
 * The move a queued Move money undoes, or null for a plain move; its money flows back from `to` to `from`. A side with no
 * assigned amount to restore is To budget.
 */
internal fun JsonObject.undoneMove(): MovedMoney? {
    val restore = requiredAssignments().toMap()
    val returnedFrom = stringValue(FROM_CATEGORY_ID_FIELD)
    val returnedTo = stringValue(TO_CATEGORY_ID_FIELD)
    val amount = this[AMOUNT_MINOR_FIELD]?.jsonPrimitive?.longOrNull
    val sides = if (returnedFrom != null && returnedTo != null) returnedFrom to returnedTo else null
    return if (restore.isEmpty() || sides == null || amount == null) {
        null
    } else {
        val (from, to) = sides
        MovedMoney(to, from, amount, restore[to] ?: 0L, restore[from] ?: 0L, optionalString(NOTE_AMOUNT_FIELD))
    }
}

internal fun JsonObject.goalTemplateCategoryIds(): List<String>? =
    (this[CATEGORY_IDS_FIELD] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

internal fun JsonObject.goalTemplateSkippedIds(): Set<String> =
    (this[SKIPPED_CATEGORY_IDS_FIELD] as? JsonArray)?.mapNotNullTo(mutableSetOf()) { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()

internal fun JsonObject.requiredStatementItems(): List<StatementImportItem> =
    (this[TRANSACTIONS_FIELD] as? JsonArray)
        ?.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val date = item.stringValue(DATE_FIELD) ?: return@mapNotNull null
            val amount = item[AMOUNT_MINOR_FIELD]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            val payeeName = item.stringValue(PAYEE_NAME_FIELD) ?: return@mapNotNull null
            val importedId = item.stringValue(IMPORTED_ID_FIELD) ?: return@mapNotNull null
            StatementImportItem(date, amount, payeeName, item.optionalString(NOTES_FIELD), importedId, item.optionalString(MATCH_ID_FIELD))
        }.orEmpty()

internal fun rewriteAccountIds(
    element: JsonElement,
    temporaryId: String,
    actualId: String,
): JsonElement =
    when (element) {
        is JsonObject -> {
            JsonObject(
                element.mapValues { (key, value) ->
                    if (key in ACCOUNT_REFERENCE_FIELDS && (value as? JsonPrimitive)?.contentOrNull == temporaryId) {
                        JsonPrimitive(actualId)
                    } else {
                        rewriteAccountIds(value, temporaryId, actualId)
                    }
                },
            )
        }

        is JsonArray -> {
            JsonArray(element.map { rewriteAccountIds(it, temporaryId, actualId) })
        }

        else -> {
            element
        }
    }

internal val ACCOUNT_REFERENCE_FIELDS = setOf(ACCOUNT_FIELD, ACCOUNT_ID_FIELD, TARGET_ACCOUNT_ID_FIELD, TRANSFER_ACCOUNT_ID_FIELD)
