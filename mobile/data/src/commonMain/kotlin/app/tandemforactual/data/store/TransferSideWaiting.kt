package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity

private const val ACCOUNT_RECORD_TYPE = "account"

/**
 * What refuses a change to [record] because it is the other side of a transfer waiting to sync: Actual changes both
 * sides together, so the change belongs to the transaction that waits. Null when [record] is not such a side.
 */
suspend fun LocalBudgetRepository.waitingTransferSideOf(record: BudgetRecordEntity): WaitingTransferSideException? {
    val ownerId = waitingTransferOwnerId(record) ?: return null
    val owner = database.budgetRecordDao().find(record.budgetId, TRANSACTION_RECORD_TYPE, ownerId)
    val account = owner?.accountId?.let { database.budgetRecordDao().find(record.budgetId, ACCOUNT_RECORD_TYPE, it) }
    return WaitingTransferSideException(ownerId, account?.displayName)
}

private suspend fun LocalBudgetRepository.waitingTransferOwnerId(record: BudgetRecordEntity): String? {
    val dao = database.budgetRecordDao()
    if (record.isTransferSide()) {
        val ownerId = record.recordId.removeSuffix(SIDE_SUFFIX)
        return ownerId.takeIf { dao.find(record.budgetId, TRANSACTION_RECORD_TYPE, ownerId)?.localJson != null }
    }
    val ownerId = record.remoteJson?.let(::transferIdOf)?.takeIf { record.localJson != null && !hasOwnChange(record) } ?: return null
    return ownerId.takeIf { database.outboxDao().findNewestUnresolvedForRecord(record.budgetId, TRANSACTION_RECORD_TYPE, it) != null }
}

/** Which of [ids] are the other side of a transfer waiting to sync, with the transaction that waits. */
suspend fun LocalBudgetRepository.waitingTransferSideIds(
    budgetId: String,
    ids: Collection<String>,
): Map<String, String> =
    findRecordsByIds(budgetId, TRANSACTION_RECORD_TYPE, ids)
        .mapNotNull { record -> waitingTransferOwnerId(record)?.let { record.recordId to it } }
        .toMap()
