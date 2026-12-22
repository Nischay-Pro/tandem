package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.isTandemId
import app.tandemforactual.data.counting.Counting
import app.tandemforactual.data.counting.countingBook
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * Spending of at least [NotificationPolicy.largeTransactionMinor] in the last few days, announced once each. A split
 * counts by its total, transfers between accounts never count, and the first check only notes what is already there.
 */
suspend fun largeTransactionAlert(
    repository: LocalBudgetRepository,
    preferences: AppPreferencesStore,
    budgetId: String,
    today: String,
    policy: NotificationPolicy,
    formatAmount: (Long) -> String,
): LocalAlert? {
    val large =
        repository
            .findRecords(budgetId, "transaction", fromDate = ActualDates.addDays(today, -LARGE_TRANSACTION_WINDOW_DAYS))
            .filter { (it.amountMinor ?: 0) <= -policy.largeTransactionMinor && it.transfer != true && !it.isSplitLine() }
    val key = "internal:announced-large:$budgetId"
    val announced = preferences.announcedTransactions(key)
    preferences.putValue(key, large.joinToString(",") { it.recordId })
    val fresh = announced?.let { seen -> large.filterNot { it.recordId in seen } }.orEmpty()
    val first = fresh.firstOrNull() ?: return null
    val payee = first.payeeId?.let { repository.findRecord(budgetId, "payee", it)?.displayName }
    val message =
        when {
            fresh.size > 1 -> "${fresh.size} large transactions came in. Open Tandem to check them."
            policy.hideAmounts -> "A large transaction${payee?.let { " at $it" }.orEmpty()} came in."
            else -> "${formatAmount(-(first.amountMinor ?: 0))}${payee?.let { " at $it" }.orEmpty()} came in."
        }
    return LocalAlert(AlertKind.LARGE_TRANSACTION, "Large transaction", message)
}

/**
 * New transactions in on-budget accounts from the last couple of weeks that still need a category, announced once each.
 * The first check only notes what is already waiting, so turning this on doesn't announce an old backlog.
 */
suspend fun uncategorizedAlert(
    repository: LocalBudgetRepository,
    preferences: AppPreferencesStore,
    budgetId: String,
    today: String,
    policy: NotificationPolicy,
    minuteOfDay: Int,
    formatAmount: (Long) -> String,
): LocalAlert? = checkUncategorized(repository, preferences, budgetId, today, policy, minuteOfDay, formatAmount).record(preferences)

/** [uncategorizedAlert] without saving anything yet, so a caller can stop it while it reads. */
suspend fun checkUncategorized(
    repository: LocalBudgetRepository,
    preferences: AppPreferencesStore,
    budgetId: String,
    today: String,
    policy: NotificationPolicy,
    minuteOfDay: Int,
    formatAmount: (Long) -> String,
): CheckedAlert {
    val waiting = waitingForCategory(repository, budgetId, today)
    val key = "internal:announced-uncategorized:$budgetId"
    val announced = preferences.announcedTransactions(key)
    val held = announced != null && policy.holds(AlertKind.UNCATEGORIZED, minuteOfDay)
    val seen = waiting.filter { !held || it.recordId in announced }.joinToString(",") { it.recordId }
    val fresh =
        announced
            ?.takeIf { policy.allows(AlertKind.UNCATEGORIZED, minuteOfDay) }
            ?.let { known -> waiting.filterNot { it.recordId in known } }
            .orEmpty()
    val alert =
        when {
            fresh.isEmpty() -> {
                null
            }

            fresh.size > 1 -> {
                LocalAlert(
                    AlertKind.UNCATEGORIZED,
                    "New transactions to categorize",
                    "${fresh.size} new transactions need a category.",
                )
            }

            else -> {
                uncategorizedTransactionAlert(repository, budgetId, fresh.single(), policy, formatAmount)
            }
        }
    return CheckedAlert(alert, key, seen)
}

/** The rows from the last couple of weeks that still need a category, as counting decides it, newest first. */
private suspend fun waitingForCategory(
    repository: LocalBudgetRepository,
    budgetId: String,
    today: String,
): List<SearchableBudgetTransaction> {
    val from = ActualDates.addDays(today, -UNCATEGORIZED_WINDOW_DAYS)
    val rows =
        repository.database
            .budgetRecordDao()
            .findSearchableTransactions(budgetId)
            .filter { it.recordDate.orEmpty() >= from }
    val sources =
        countingSources(emptyList(), emptyList(), repository.findRecords(budgetId, "payee"), repository.findRecords(budgetId, "account"))
    val book = countingBook(rows, sources, emptyMap(), emptyMap())
    val waiting = book.transactions.filter { Counting.needsCategory(book, it) }.mapTo(HashSet()) { it.id }
    return rows.filter { it.recordId in waiting }
}

private suspend fun uncategorizedTransactionAlert(
    repository: LocalBudgetRepository,
    budgetId: String,
    only: SearchableBudgetTransaction,
    policy: NotificationPolicy,
    formatAmount: (Long) -> String,
): LocalAlert {
    val payee = only.payeeId?.let { repository.findRecord(budgetId, "payee", it)?.displayName }
    val at = payee?.let { " at $it" }.orEmpty()
    val message =
        if (policy.hideAmounts) "A transaction$at needs a category." else "${formatAmount(-(only.amountMinor ?: 0))}$at needs a category."
    return LocalAlert(AlertKind.UNCATEGORIZED, "New transaction to categorize", message)
}

/** The transactions already announced. A list an earlier version left names ids they no longer have, so it starts over. */
private suspend fun AppPreferencesStore.announcedTransactions(key: String): Set<String>? =
    announcedIds(key)?.takeIf { ids -> ids.none(::isTandemId) }

private const val LARGE_TRANSACTION_WINDOW_DAYS = 3
private const val UNCATEGORIZED_WINDOW_DAYS = 14

private fun BudgetRecordEntity.isSplitLine(): Boolean {
    val body = body() ?: return false
    return listOf("isChild", "is_child").any { (body[it] as? JsonPrimitive)?.booleanOrNull == true } ||
        listOf("parentId", "parent_id").any { (body[it] as? JsonPrimitive)?.contentOrNull != null }
}
