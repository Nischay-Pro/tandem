package app.tandemforactual.data.store

import app.tandemforactual.data.actual.tagInNotes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Actual's tag for a transaction still to approve; it lives in the notes, so it syncs like any other edit. */
const val UNREVIEWED_TAG = "unreviewed"

private val unreviewedPattern = tagInNotes(UNREVIEWED_TAG)

/** Whether [notes] carry the whole, unescaped `#unreviewed` tag, matched case-sensitively as Actual does. */
fun isUnreviewed(notes: String?): Boolean = notes != null && unreviewedPattern.containsMatchIn(notes)

/** Actual's `addTag`: appends `#unreviewed` after the notes, unless it is already there. */
fun markUnreviewed(notes: String?): String {
    if (notes != null && isUnreviewed(notes)) return notes
    val trimmed = notes?.trimEnd().orEmpty()
    return if (trimmed.isEmpty()) "#$UNREVIEWED_TAG" else "$trimmed #$UNREVIEWED_TAG"
}

/**
 * Actual's `removeTag`: takes every `#unreviewed` out with the spaces or tabs next to it, keeping one separator only
 * where the tag sat between other text, so it undoes [markUnreviewed]. Empty when nothing but whitespace is left.
 */
fun markReviewed(notes: String?): String {
    if (notes.isNullOrEmpty()) return ""
    val cleaned = StringBuilder()
    var lastEnd = 0
    for (match in unreviewedPattern.findAll(notes)) {
        val tagStart = match.range.first
        val tagEnd = match.range.last + 1
        var start = tagStart
        while (start > lastEnd && notes[start - 1].isSpaceOrTab()) start--
        var end = tagEnd
        while (end < notes.length && notes[end].isSpaceOrTab()) end++
        val before = notes.substring(start, tagStart)
        val after = notes.substring(tagEnd, end)
        cleaned.append(notes, lastEnd, start)
        cleaned.append(separatorFor(before, after, notes.getOrNull(start - 1), notes.getOrNull(end)))
        lastEnd = end
    }
    cleaned.append(notes, lastEnd, notes.length)
    return if (cleaned.isBlank()) "" else cleaned.toString()
}

private fun Char.isSpaceOrTab() = this == ' ' || this == '\t'

private fun separatorFor(
    before: String,
    after: String,
    previous: Char?,
    next: Char?,
): String =
    when {
        after.isEmpty() && next != '#' -> ""
        before.isNotEmpty() -> before
        previous != null && !previous.isWhitespace() -> after
        else -> ""
    }

/** Visible transactions in [budgetId] whose notes carry `#unreviewed`, kept current; with an [accountId], only that account's. */
fun LocalBudgetRepository.observeUnreviewedTransactionIds(
    budgetId: String,
    accountId: String?,
): Flow<Set<String>> =
    database
        .budgetRecordDao()
        .observeVisibleTransactionsLike(budgetId, "%#$UNREVIEWED_TAG%")
        .map { records ->
            records
                .filter { accountId == null || it.accountId == accountId }
                .filter { isUnreviewed((it.body()?.get("notes") as? JsonPrimitive)?.contentOrNull) }
                .mapTo(HashSet()) { it.recordId }
        }.distinctUntilChanged()
