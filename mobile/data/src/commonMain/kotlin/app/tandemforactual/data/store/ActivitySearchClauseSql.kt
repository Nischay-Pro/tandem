package app.tandemforactual.data.store

internal fun searchClauseSql(
    parts: SqlParts,
    clause: ActivitySearchClause,
): String =
    when (clause) {
        is ActivitySearchClause.Text -> anyText(parts, clause.text)
        is ActivitySearchClause.PayeeContains -> payeeContains(parts, clause)
        is ActivitySearchClause.NotesContain -> notesContain(parts, clause.needle)
        is ActivitySearchClause.Tag -> hasTag(parts, clause.tag)
        is ActivitySearchClause.TagSet -> tagSet(parts, clause)
        is ActivitySearchClause.Ids -> ids(parts, clause)
        is ActivitySearchClause.Dates -> dates(parts, clause.dates)
        is ActivitySearchClause.DatePrefix -> prefix(parts, clause.prefix)
        is ActivitySearchClause.Amount -> amount(parts, clause)
        is ActivitySearchClause.Status -> flag(clause.column.column, clause.value)
        is ActivitySearchClause.Transfer -> transfer(parts, clause.value)
        ActivitySearchClause.Never -> "0"
    }

private fun transfer(
    parts: SqlParts,
    value: Boolean,
): String {
    val payees = parts.labels.transferPayees
    val isTransfer =
        if (payees.isEmpty()) {
            "COALESCE(transfer, 0) = 1"
        } else {
            "(COALESCE(transfer, 0) = 1 OR (isParent = 0 AND COALESCE(payeeId IN ${ofIds(parts, payees)}, 0)))"
        }
    return if (value) isTransfer else "NOT $isTransfer"
}

private fun flag(
    column: String,
    value: Boolean,
): String = "$column = ${if (value) 1 else 0}"

private fun notesContain(
    parts: SqlParts,
    needle: String,
): String = if (needle.isEmpty()) "1" else "instr($NOTES_TEXT, ${parts.text(needle)}) > 0"

private fun tagSet(
    parts: SqlParts,
    clause: ActivitySearchClause.TagSet,
): String =
    (clause.included.map { hasTag(parts, it) } + clause.excluded.map { "NOT ${hasTag(parts, it)}" })
        .joinToString(" AND ")
        .ifEmpty { "1" }

private fun payeeContains(
    parts: SqlParts,
    clause: ActivitySearchClause.PayeeContains,
): String {
    if (clause.needle.isEmpty()) return "1"
    val options = mutableListOf<String>()
    if (clause.payeeIds.isNotEmpty()) options += inList(parts, "payeeId", clause.payeeIds)
    if (clause.payeeNone) options += "payeeId IS NULL"
    if (clause.payeeDeleted) options += deleted(parts, "payeeId", parts.labels.payees)
    return options.joinToString(" OR ").ifEmpty { "0" }
}

private fun ids(
    parts: SqlParts,
    clause: ActivitySearchClause.Ids,
): String {
    fun column() = if (clause.column == ActivityIdColumn.CATEGORY) categoryOf(parts) else clause.column.column
    if (clause.negate) {
        return if (clause.ids.isEmpty()) "1" else "${column()} IS NULL OR ${column()} NOT IN ${ofIds(parts, clause.ids)}"
    }
    val options = mutableListOf<String>()
    if (clause.ids.isNotEmpty()) options += inList(parts, column(), clause.ids)
    if (clause.orNull) options += "${column()} IS NULL"
    if (clause.orDeleted) options += deletedIn(parts, ::column, heldIds(parts, clause.column))
    if (clause.orUncategorized) options += "(isParent = 0 AND ${column()} IS NULL)"
    return options.joinToString(" OR ").ifEmpty { "0" }
}

private fun heldIds(
    parts: SqlParts,
    column: ActivityIdColumn,
): Set<String> =
    when (column) {
        ActivityIdColumn.ACCOUNT -> parts.labels.accounts
        ActivityIdColumn.CATEGORY -> parts.labels.categories
        else -> parts.labels.payees
    }

private fun amount(
    parts: SqlParts,
    clause: ActivitySearchClause.Amount,
): String {
    val direction = if (clause.outflow) "COALESCE(amountMinor, 0) < 0" else "COALESCE(amountMinor, 0) > 0"
    val comparison =
        when (clause.bound) {
            ActivityAmountBound.IS -> "="
            ActivityAmountBound.AT_LEAST -> ">="
            ActivityAmountBound.AT_MOST -> "<="
        }
    return "$direction AND ABS(COALESCE(amountMinor, 0)) $comparison ${parts.whole(clause.minor)}"
}
