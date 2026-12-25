package app.tandemforactual.data.store

import app.tandemforactual.data.database.SEARCH_TAG_MARK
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
): List<String> {
    val options = mutableListOf<String>()
    if (text.payeeIds.isNotEmpty()) options += inList(parts, "payeeId", text.payeeIds)
    if (text.payeeNone) options += "payeeId IS NULL"
    if (text.payeeDeleted) options += deleted(parts, "payeeId", parts.labels.payees)
    return options
}

internal fun accountOptions(
    parts: SqlParts,
    text: ActivitySearchText,
): List<String> {
    val options = mutableListOf<String>()
    if (text.accountIds.isNotEmpty()) options += inList(parts, "accountId", text.accountIds)
    if (text.accountNone) options += "accountId IS NULL"
    if (text.accountDeleted) options += deleted(parts, "accountId", parts.labels.accounts)
    return options
}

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
): String = deletedIn(parts, { column }, held)

/** As [deleted] for a column whose SQL has values to bind, so each place it is written binds its own. */
internal fun deletedIn(
    parts: SqlParts,
    column: () -> String,
    held: Set<String>,
): String = "(${column()} IS NOT NULL AND ${column()} NOT IN ${ofIds(parts, held)})"

internal fun hasTag(
    parts: SqlParts,
    tag: String,
): String = "instr(searchTags, ${parts.text("$SEARCH_TAG_MARK$tag$SEARCH_TAG_MARK")}) > 0"

internal fun ofIds(
    parts: SqlParts,
    ids: Set<String>,
): String = "(SELECT value FROM json_each(${parts.idList(ids)}))"

internal fun inList(
    parts: SqlParts,
    column: String,
    ids: Set<String>,
): String = "$column IN ${ofIds(parts, ids)}"
