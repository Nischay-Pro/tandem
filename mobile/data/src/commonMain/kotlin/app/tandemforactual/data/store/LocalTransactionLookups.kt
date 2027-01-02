package app.tandemforactual.data.store

import app.tandemforactual.data.actual.LAST_TEXT_DATE

private const val MAX_RECENT_PAYEES = 50

/** The account's balance on this device through [throughDate], or across every date when it is null, as Actual's account list counts it: a split by its own total. */
suspend fun LocalBudgetRepository.readAccountBalance(
    budgetId: String,
    accountId: String,
    throughDate: String? = null,
): Long = database.budgetRecordDao().findAccountBalanceThrough(budgetId, accountId, throughDate ?: LAST_TEXT_DATE)

/** The balance Actual's close-account check reads, through [throughDate] or across every date: a split counts by its parts. */
suspend fun LocalBudgetRepository.readAccountClosingBalance(
    budgetId: String,
    accountId: String,
    throughDate: String? = null,
): Long = database.budgetRecordDao().findAccountPartsBalanceThrough(budgetId, accountId, throughDate ?: LAST_TEXT_DATE)

/** Every account's balance on this device across every date, as Actual's account list shows it; accounts without transactions are left out. */
suspend fun LocalBudgetRepository.readAccountBalances(budgetId: String): Map<String, Long> =
    database
        .budgetRecordDao()
        .findAccountBalancesThrough(budgetId, LAST_TEXT_DATE)
        .associate { it.accountId to it.amountMinor }

suspend fun LocalBudgetRepository.latestCategoryForPayee(
    budgetId: String,
    payeeId: String,
): String? {
    requireIdentifier(budgetId, "budgetId")
    requireIdentifier(payeeId, "payeeId")
    return database.budgetRecordDao().findLatestCategoryForPayee(budgetId, payeeId)
}

/** Payees of the most recent transactions, newest first, for putting likely choices at the top of a picker. */
suspend fun LocalBudgetRepository.recentPayeeIds(
    budgetId: String,
    limit: Int,
): List<String> {
    requireIdentifier(budgetId, "budgetId")
    require(limit in 1..MAX_RECENT_PAYEES) { "limit must be between 1 and $MAX_RECENT_PAYEES" }
    return database.budgetRecordDao().findRecentPayeeIds(budgetId, limit)
}

/**
 * Which of [keys] still name a transaction on this device, by its id or the one an earlier version of Tandem added it
 * with. A deletion that hasn't synced yet still counts, so it can be undone with everything that belongs to it.
 */
suspend fun LocalBudgetRepository.knownTransactionKeys(
    budgetId: String,
    keys: Collection<String>,
): Set<String> {
    requireIdentifier(budgetId, "budgetId")
    if (keys.isEmpty()) return emptySet()
    val dao = database.budgetRecordDao()
    return keys.distinct().chunked(QUERY_ID_CHUNK).flatMapTo(mutableSetOf()) { dao.findKnownTransactionKeys(budgetId, it) }
}

/** The [keys] of transactions this copy has seen deleted; one it simply doesn't hold isn't among them. */
suspend fun LocalBudgetRepository.deletedTransactionKeys(
    budgetId: String,
    keys: Collection<String>,
): Set<String> {
    requireIdentifier(budgetId, "budgetId")
    val dao = database.budgetRecordDao()
    return keys.distinct().chunked(QUERY_ID_CHUNK).flatMapTo(mutableSetOf()) { dao.findDeletedTransactionKeys(budgetId, it) }
}
