package app.tandemforactual.data.store

import app.tandemforactual.data.database.SEARCH_TAG_MARK
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

internal sealed interface SqlBind {
    data class Text(
        val value: String,
    ) : SqlBind

    data class Whole(
        val value: Long,
    ) : SqlBind

    data class Real(
        val value: Double,
    ) : SqlBind
}

/** The values to bind to the `?`s of a statement, in the order the statement's text asks for them. */
internal class SqlParts(
    val labels: ActivitySearchLabels = ActivitySearchLabels(),
) {
    val binds = mutableListOf<SqlBind>()

    fun text(value: String): String {
        binds += SqlBind.Text(value)
        return "?"
    }

    fun whole(value: Long): String {
        binds += SqlBind.Whole(value)
        return "?"
    }

    fun real(value: Double): String {
        binds += SqlBind.Real(value)
        return "?"
    }

    fun idList(ids: Set<String>): String = text(JsonArray(ids.sorted().map(::JsonPrimitive)).toString())
}

private const val NO_DATE = "COALESCE(recordDate, '')"
internal const val NOTES_TEXT = "COALESCE(NULLIF(searchText, ''), notes)"

private const val VISIBLE_PART =
    "c.localDeleted = 0 AND (c.localJson IS NOT NULL OR (c.remoteJson IS NOT NULL AND c.remoteDeleted = 0)) AND c.amountMinor IS NOT NULL"

private fun partsOfRow(condition: String): String =
    "SELECT 1 FROM budget_records AS c WHERE c.budgetId = s.budgetId AND c.recordType = 'transaction' " +
        "AND c.parentId = s.recordId AND $condition"

/** The condition of [this] over the columns of a transaction row, as SQL that holds exactly when the search finds it. */
internal fun ActivitySearchSpec.predicate(parts: SqlParts): String {
    if (impossible) return "0"
    val own = "(amountMinor IS NOT NULL AND ${matches(parts)})"
    val everything = text == null && dates == null && tag == null && clauses.isEmpty()
    val partsAlone = splits == ActivitySplits.PARTS_ONLY || everything || partsOnly
    return if (partsAlone) "isParent = 0 AND $own" else "$own AND ${parentRule(parts)}"
}

/** A split is found by itself only when it has parts and none of them is found. */
private fun ActivitySearchSpec.parentRule(parts: SqlParts): String {
    val hasPart = "EXISTS (${partsOfRow(VISIBLE_PART)})"
    val partFound = "EXISTS (${partsOfRow("$VISIBLE_PART AND ${matches(parts)}")})"
    return "(isParent = 0 OR ($hasPart AND NOT $partFound))"
}

private fun ActivitySearchSpec.matches(parts: SqlParts): String {
    val tagSql = tag?.let { hasTag(parts, it) }
    val datesSql = dates?.let { dates(parts, it) }
    val query =
        when {
            datesSql == null -> textSql(parts)
            explicitDate -> datesSql
            else -> "($datesSql OR ${textSql(parts)})"
        }
    return (listOfNotNull(tagSql, query) + clauses.map { searchClauseSql(parts, it) }).joinToString(" AND ") { "($it)" }
}

private fun ActivitySearchSpec.textSql(parts: SqlParts): String = text?.let { anyText(parts, it) } ?: "1"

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

internal fun anyText(
    parts: SqlParts,
    text: ActivitySearchText,
): String {
    if (text.needle.isEmpty()) return "1"
    val options = mutableListOf<String>()
    options += payeeOptions(parts, text)
    options += accountOptions(parts, text)
    options += categoryOptions(parts, text)
    options += "instr($NOTES_TEXT, ${parts.text(text.needle)}) > 0"
    options += "instr($NO_DATE, ${parts.text(text.needle)}) > 0"
    text.amount?.let { options += "ABS(COALESCE(amountMinor, 0)) = ${parts.whole(it)}" }
    text.datePrefixes.forEach { options += prefix(parts, it) }
    return options.joinToString(" OR ")
}

internal fun prefix(
    parts: SqlParts,
    prefix: String,
): String = "substr($NO_DATE, 1, ${prefix.length}) = ${parts.text(prefix)}"

internal fun dates(
    parts: SqlParts,
    dates: ActivitySearchDates,
): String =
    when {
        dates.monthOfYear != null -> "CAST(substr(recordDate, 6, 2) AS INTEGER) = ${parts.whole(dates.monthOfYear.toLong())}"
        dates.monthDay != null -> "substr(recordDate, 6, 5) = ${parts.text(dates.monthDay)}"
        else -> dateRange(parts, dates)
    }

private fun dateRange(
    parts: SqlParts,
    dates: ActivitySearchDates,
): String =
    listOfNotNull(
        dates.start?.let { "$NO_DATE >= ${parts.text(it)}" },
        dates.end?.let { "$NO_DATE <= ${parts.text(it)}" },
    ).joinToString(" AND ").ifEmpty { "1" }
