package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.StatementImportItem
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

internal fun JsonObject.requiredAssignments(): List<Pair<String, Long>> =
    (this["assignments"] as? JsonArray)
        ?.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val categoryId = item.stringValue("categoryId") ?: return@mapNotNull null
            val amountMinor = item["amountMinor"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            categoryId to amountMinor
        }.orEmpty()

internal fun JsonObject.goalTemplateCategoryIds(): List<String>? =
    (this["categoryIds"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

internal fun JsonObject.goalTemplateSkippedIds(): Set<String> =
    (this["skippedCategoryIds"] as? JsonArray)?.mapNotNullTo(mutableSetOf()) { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()

internal fun JsonObject.requiredStatementItems(): List<StatementImportItem> =
    (this["transactions"] as? JsonArray)
        ?.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val date = item.stringValue("date") ?: return@mapNotNull null
            val amount = item["amountMinor"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            val payeeName = item.stringValue("payeeName") ?: return@mapNotNull null
            val importedId = item.stringValue("importedId") ?: return@mapNotNull null
            StatementImportItem(date, amount, payeeName, item.optionalString("notes"), importedId, item.optionalString("matchId"))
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

internal val ACCOUNT_REFERENCE_FIELDS = setOf("account", "accountId", "targetAccountId", "transferAccountId")
