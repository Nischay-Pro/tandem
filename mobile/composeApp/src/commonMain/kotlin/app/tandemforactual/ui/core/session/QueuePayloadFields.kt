package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.StatementImportItem
import app.tandemforactual.data.actual.MovedMoney
import app.tandemforactual.data.actual.bankImportedId
import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.data.queued.queuedAssignments
import app.tandemforactual.data.queued.queuedUndoneMove
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.ACCOUNT_ID_FIELD
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.CATEGORY_IDS_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.FILE_AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.IMPORTED_ID_FIELD
import app.tandemforactual.ui.core.MATCH_ID_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PAYEE_NAME_FIELD
import app.tandemforactual.ui.core.SKIPPED_CATEGORY_IDS_FIELD
import app.tandemforactual.ui.core.TARGET_ACCOUNT_ID_FIELD
import app.tandemforactual.ui.core.TRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSFER_ACCOUNT_ID_FIELD
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

internal fun JsonObject.requiredAssignments(): List<Pair<String, Long>> = queuedAssignments()

/** The move a queued Move money undoes, or null for a plain move; see [queuedUndoneMove]. */
internal fun JsonObject.undoneMove(): MovedMoney? = queuedUndoneMove()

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
            // An import an earlier version queued has its own hash here, never the bank's id.
            val importedId = bankImportedId(item.optionalString(IMPORTED_ID_FIELD))
            StatementImportItem(
                date,
                amount,
                payeeName,
                item.optionalString(NOTES_FIELD),
                importedId,
                item.optionalString(MATCH_ID_FIELD),
                item[FILE_AMOUNT_MINOR_FIELD]?.jsonPrimitive?.longOrNull ?: amount,
            )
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
