package app.tandemforactual.ui.core.importing

import app.tandemforactual.api.client.StatementLedgerTransaction
import app.tandemforactual.ui.core.MATCH_WINDOW_DAYS
import app.tandemforactual.ui.core.MAX_DAYS_PER_MONTH
import app.tandemforactual.ui.core.format.parseIsoDate

internal enum class StatementRowStatus {
    MATCHED,
    CHOOSE,
    GROUP,
    NEW,
    DUPLICATE,
    IMPORTED,
}

internal data class StatementCandidate(
    val transaction: StatementLedgerTransaction,
    val days: Int,
    val sharedWords: Int,
)

internal sealed interface StatementNoMatchReason {
    data class OppositeSign(
        val transaction: StatementLedgerTransaction,
    ) : StatementNoMatchReason

    data class TooFarApart(
        val transaction: StatementLedgerTransaction,
        val days: Int,
    ) : StatementNoMatchReason

    data class AlreadyImported(
        val transaction: StatementLedgerTransaction,
    ) : StatementNoMatchReason

    data object NothingNearby : StatementNoMatchReason

    data object NoSameAmount : StatementNoMatchReason
}

internal data class StatementRowReview(
    val index: Int,
    val row: StatementImportDraft,
    val status: StatementRowStatus,
    val candidates: List<StatementCandidate> = emptyList(),
    val existing: StatementLedgerTransaction? = null,
    val group: Int? = null,
    val duplicateOf: Int? = null,
    val provenDuplicate: Boolean = false,
    val reason: StatementNoMatchReason? = null,
    /** Its only candidate may be a different purchase from another import, so it never pairs by itself. */
    val mayBeAnother: Boolean = false,
)

internal data class StatementReview(
    val rows: List<StatementRowReview>,
    val repeatedStatement: Boolean,
    val spendingLooksPositive: Boolean,
) {
    val alreadyImported: Int get() = rows.count { it.status == StatementRowStatus.IMPORTED }
}

internal const val EXPLAIN_WINDOW_DAYS = MAX_DAYS_PER_MONTH

/** The dates to read from the account so every row's matches and its explanation can be found. */
internal fun statementLedgerRange(rows: List<StatementImportDraft>): Pair<String, String>? {
    val days = rows.mapNotNull { isoDayNumber(it.date) }
    if (days.isEmpty()) return null
    return isoDate(days.min() - EXPLAIN_WINDOW_DAYS) to isoDate(days.max() + EXPLAIN_WINDOW_DAYS)
}

/**
 * Pairs statement rows with the account's transactions. Only the exact signed amount within [MATCH_WINDOW_DAYS], or the
 * bank's id on the same date, makes a candidate; a row is matched on its own only when it has one candidate that no other row could take. Shared words
 * rank candidates but never create one.
 */
internal fun reviewStatement(
    rows: List<StatementImportDraft>,
    ledger: List<StatementLedgerTransaction>,
): StatementReview {
    val recognised = RecognisedRows(rows, ledger)
    val existing = recognised.byRow - recognised.missingId.keys
    val claimed =
        recognised.byRow.values
            .map { it.id }
            .toSet()
    val duplicates = statementDuplicates(rows)
    val words = rows.map { meaningfulWords("${it.payeeName} ${it.notes.orEmpty()}") }
    val candidates =
        rows.mapIndexed { index, row ->
            val unsaved = recognised.missingId[index]
            when {
                unsaved != null -> listOfNotNull(candidateFor(row, words[index], unsaved))
                index in existing || duplicates[index]?.second == true -> emptyList()
                else -> candidatesFor(row, words[index], ledger.filter { it.id !in claimed })
            }
        }
    val claims = candidates.flatten().groupingBy { it.transaction.id }.eachCount()
    val groups = sameDayGroups(rows, words, candidates)
    val reviewed =
        rows.mapIndexed { index, row ->
            val own = candidates[index]
            val only = own.singleOrNull()?.transaction
            val another = only != null && index !in recognised.missingId && recognised.mayBeAnother(row, only)
            val pairs = only != null && claims[only.id] == 1 && !another
            existing[index]?.let { StatementRowReview(index, row, StatementRowStatus.IMPORTED, existing = it) }
                ?: reviewedRow(index, row, own, pairs, groups[index], duplicates[index])?.copy(mayBeAnother = another)
                ?: StatementRowReview(index, row, StatementRowStatus.NEW, reason = noMatchReason(row, ledger, claimed))
        }
    val unmatched = reviewed.filter { it.status == StatementRowStatus.NEW }
    val oppositeSign = unmatched.count { it.reason is StatementNoMatchReason.OppositeSign }
    return StatementReview(
        rows = reviewed,
        repeatedStatement = claimed.isNotEmpty() && claimed.size * 5 >= rows.size * 4,
        spendingLooksPositive = oppositeSign >= minOf(2, rows.size) && oppositeSign * 2 >= unmatched.size,
    )
}

/** A row that pairs with, may pair with, or repeats something, or null when it's new. */
private fun reviewedRow(
    index: Int,
    row: StatementImportDraft,
    own: List<StatementCandidate>,
    pairs: Boolean,
    group: Int?,
    duplicate: Pair<Int, Boolean>?,
): StatementRowReview? {
    val status =
        when {
            pairs -> StatementRowStatus.MATCHED
            own.isEmpty() -> StatementRowStatus.DUPLICATE.takeIf { duplicate != null }
            group != null -> StatementRowStatus.GROUP
            else -> StatementRowStatus.CHOOSE
        }
    return status?.let {
        StatementRowReview(
            index,
            row,
            it,
            own,
            group = group.takeUnless { pairs },
            duplicateOf = duplicate?.first,
            provenDuplicate = duplicate?.second == true,
        )
    }
}

/**
 * For each row that repeats an earlier one, that row and whether the bank's own id proves it. An id the file also gives a
 * row with another date or amount proves nothing.
 */
private fun statementDuplicates(rows: List<StatementImportDraft>): Map<Int, Pair<Int, Boolean>> =
    buildMap {
        val uses = rows.groupBy({ it.bankId }, { it.date to it.amountMinor }).mapValues { it.value.toSet().size }
        rows.forEachIndexed { index, row ->
            val earlier =
                (0 until index).firstOrNull { other ->
                    val first = rows[other]
                    first.date == row.date &&
                        first.amountMinor == row.amountMinor &&
                        if (first.bankId != null && row.bankId != null) {
                            first.bankId == row.bankId
                        } else {
                            normalizedText(first) == normalizedText(row)
                        }
                } ?: return@forEachIndexed
            put(index, earlier to (row.bankId != null && rows[earlier].bankId == row.bankId && uses[row.bankId] == 1))
        }
    }

private fun normalizedText(row: StatementImportDraft): String =
    "${row.payeeName} ${row.notes.orEmpty()}".lowercase().filter(Char::isLetterOrDigit)

private fun candidatesFor(
    row: StatementImportDraft,
    rowWords: Set<String>,
    ledger: List<StatementLedgerTransaction>,
): List<StatementCandidate> =
    ledger
        .asSequence()
        .filter { it.amountMinor == row.amountMinor || hasOnlyIdAndDate(row, it) }
        .mapNotNull { transaction -> candidateFor(row, rowWords, transaction)?.takeIf { kotlin.math.abs(it.days) <= MATCH_WINDOW_DAYS } }
        .sortedWith(
            compareByDescending<StatementCandidate> { it.sharedWords }
                .thenBy { kotlin.math.abs(it.days) }
                .thenBy { if (it.transaction.importedId != null) 1 else 0 }
                .thenBy { it.transaction.id },
        ).toList()

private fun candidateFor(
    row: StatementImportDraft,
    rowWords: Set<String>,
    transaction: StatementLedgerTransaction,
): StatementCandidate? {
    val day = isoDayNumber(row.date)
    val other = isoDayNumber(transaction.date)
    return if (day == null || other == null) {
        null
    } else {
        StatementCandidate(transaction, other - day, sharedWordCount(rowWords, ledgerWords(transaction)))
    }
}

/** Rows on one day from one merchant that compete for the same transactions, keyed to the group's first row. */
private fun sameDayGroups(
    rows: List<StatementImportDraft>,
    words: List<Set<String>>,
    candidates: List<List<StatementCandidate>>,
): Map<Int, Int> {
    val parent = IntArray(rows.size) { it }

    fun root(index: Int): Int {
        var current = index
        while (parent[current] != current) current = parent[current]
        return current
    }
    val linked = mutableSetOf<Int>()
    for (first in rows.indices) {
        val firstIds = candidates[first].map { it.transaction.id }.toSet()
        if (firstIds.isEmpty() || words[first].isEmpty()) continue
        for (second in first + 1 until rows.size) {
            val sameMerchant = rows[second].date == rows[first].date && words[second].any(words[first]::contains)
            if (sameMerchant && candidates[second].any { it.transaction.id in firstIds }) {
                val a = root(first)
                val b = root(second)
                if (a != b) parent[maxOf(a, b)] = minOf(a, b)
                linked += first
                linked += second
            }
        }
    }
    return linked.associateWith(::root)
}

private fun noMatchReason(
    row: StatementImportDraft,
    ledger: List<StatementLedgerTransaction>,
    claimed: Set<String>,
): StatementNoMatchReason {
    val day = isoDayNumber(row.date) ?: return StatementNoMatchReason.NoSameAmount
    val nearby =
        ledger.mapNotNull { transaction ->
            isoDayNumber(transaction.date)?.let { transaction to it - day }
        }

    fun closest(test: (StatementLedgerTransaction, Int) -> Boolean) =
        nearby.filter { (transaction, days) -> test(transaction, days) }.minByOrNull { kotlin.math.abs(it.second) }
    return closest { t, days -> t.amountMinor == row.amountMinor && t.id in claimed && kotlin.math.abs(days) <= MATCH_WINDOW_DAYS }
        ?.let { StatementNoMatchReason.AlreadyImported(it.first) }
        ?: closest { t, days -> t.amountMinor == -row.amountMinor && kotlin.math.abs(days) <= MATCH_WINDOW_DAYS }
            ?.let { StatementNoMatchReason.OppositeSign(it.first) }
        ?: closest { t, _ -> t.amountMinor == row.amountMinor }
            ?.let { StatementNoMatchReason.TooFarApart(it.first, it.second) }
        ?: if (nearby.none { kotlin.math.abs(it.second) <= MATCH_WINDOW_DAYS }) {
            StatementNoMatchReason.NothingNearby
        } else {
            StatementNoMatchReason.NoSameAmount
        }
}

private fun ledgerWords(transaction: StatementLedgerTransaction): Set<String> =
    meaningfulWords(listOfNotNull(transaction.payeeName, transaction.importedPayee, transaction.notes).joinToString(" "))
