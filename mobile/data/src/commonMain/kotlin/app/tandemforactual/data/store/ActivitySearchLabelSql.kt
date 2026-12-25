package app.tandemforactual.data.store

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The category a row shows, which a queued category transfer may have moved. */
internal fun categoryOf(parts: SqlParts): String =
    if (parts.labels.categoryRemap.isEmpty()) {
        "categoryId"
    } else {
        val remap = JsonObject(parts.labels.categoryRemap.mapValues { JsonPrimitive(it.value) })
        "COALESCE((SELECT value FROM json_each(${parts.text(remap.toString())}) WHERE key = categoryId), categoryId)"
    }

internal fun payeeOptions(
    parts: SqlParts,
    text: ActivitySearchText,
): List<String> =
    listOfNotNull(
        inList(parts, "payeeId", text.payeeIds).takeIf { text.payeeIds.isNotEmpty() },
        "payeeId IS NULL".takeIf { text.payeeNone },
        deleted(parts, "payeeId", parts.labels.payees).takeIf { text.payeeDeleted },
    )

internal fun accountOptions(
    parts: SqlParts,
    text: ActivitySearchText,
): List<String> =
    listOfNotNull(
        inList(parts, "accountId", text.accountIds).takeIf { text.accountIds.isNotEmpty() },
        "accountId IS NULL".takeIf { text.accountNone },
        deleted(parts, "accountId", parts.labels.accounts).takeIf { text.accountDeleted },
    )

internal fun categoryOptions(
    parts: SqlParts,
    text: ActivitySearchText,
): List<String> {
    val options = mutableListOf<String>()
    if (text.categoryIds.isNotEmpty()) options += "(isParent = 0 AND ${categoryOf(parts)} IN ${ofIds(parts, text.categoryIds)})"
    if (text.categoryNone) options += "(isParent = 0 AND ${categoryOf(parts)} IS NULL AND ${notOffBudget(parts)})"
    if (text.categoryDeleted) {
        val held = parts.labels.categories
        options += "(isParent = 0 AND ${categoryOf(parts)} IS NOT NULL AND ${categoryOf(parts)} NOT IN ${ofIds(parts, held)})"
    }
    return options
}

private fun notOffBudget(parts: SqlParts): String =
    "(accountId IS NULL OR accountId NOT IN ${ofIds(parts, parts.labels.offBudgetAccounts)})"

/** The column names something the budget no longer holds. */
internal fun deleted(
    parts: SqlParts,
    column: String,
    held: Set<String>,
): String = "($column IS NOT NULL AND $column NOT IN ${ofIds(parts, held)})"
