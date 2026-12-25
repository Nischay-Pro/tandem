package app.tandemforactual.data.store

import app.tandemforactual.data.counting.Counting
import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.counting.FlowKind
import app.tandemforactual.data.counting.RowReader
import app.tandemforactual.data.counting.countingBook
import app.tandemforactual.data.counting.flowKinds
import app.tandemforactual.data.database.BudgetRecordEntity
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val COUNTED_CHUNK = 500

/**
 * A search that keeps only the rows counting sees as one of [kinds], decided by the counting rule on each step's matches
 * so no list of every row is held. Counting reads a row, its account, its category and the transfer its payee makes.
 */
data class ActivityCountedRule(
    val sources: CountingSources,
    val options: CountingOptions,
    val kinds: Set<FlowKind>? = null,
    val uncategorizedNeedCategory: Boolean = false,
) {
    private val reader by lazy { RowReader(sources.payees) }
    private val book: CountingBook by lazy { countingBook(sources, emptyMap(), emptyMap(), emptyList()) }

    fun admits(rows: List<BudgetRecordEntity>): Set<String> {
        if (rows.isEmpty() || kinds?.isEmpty() == true) return emptySet()
        val read =
            rows.mapNotNull {
                reader.read(it.recordId, it.recordDate, it.accountId, it.categoryId, it.payeeId, it.amountMinor, it.isParent)
            }
        val counted = book.copy(transactions = read)
        val byKind = kinds?.let { wanted -> counted.flowKinds(options).filterValues { it in wanted }.keys }
        val needing =
            read.takeIf { uncategorizedNeedCategory }?.filter { Counting.needsCategory(counted, it) }?.mapTo(HashSet()) { it.id }
        return rows
            .filter { row ->
                (byKind == null || row.recordId in byKind) &&
                    (needing == null || row.categoryId != null || row.recordId in needing)
            }.mapTo(HashSet()) { it.recordId }
    }
}

internal suspend fun LocalBudgetRepository.keepCounted(
    spec: ActivitySearchSpec,
    budgetId: String,
    matches: List<ActivityScanKey>,
): List<ActivityScanKey> {
    val rule = spec.counted ?: return matches
    val admitted = HashSet<String>()
    for (chunk in matches.chunked(COUNTED_CHUNK)) {
        currentCoroutineContext().ensureActive()
        admitted += rule.admits(findRecordsByIds(budgetId, "transaction", chunk.map(ActivityScanKey::recordId)))
    }
    return matches.filter { it.recordId in admitted }
}
