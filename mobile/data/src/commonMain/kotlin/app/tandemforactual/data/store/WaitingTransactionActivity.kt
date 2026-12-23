package app.tandemforactual.data.store

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.queued.SENDING_STATUSES
import app.tandemforactual.data.queued.TRANSFER_ACCT_COLUMN
import app.tandemforactual.data.queued.TransactionLookups
import app.tandemforactual.data.queued.WaitingActivity
import app.tandemforactual.data.queued.accountId
import app.tandemforactual.data.queued.isOffBudget
import app.tandemforactual.data.queued.parseObject
import app.tandemforactual.data.queued.payeeIds
import app.tandemforactual.data.queued.text
import app.tandemforactual.data.queued.total
import app.tandemforactual.data.queued.transactionActivity
import app.tandemforactual.data.queued.transferId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.JsonObject

/**
 * Whether figures count [write], a transaction change, on top of the months last synced at [syncedAtEpochMs]: one Actual
 * hasn't applied yet, or one this device's copy or Actual applied after those months were read, its answer unknown or
 * not. A change sent before with no answer, or still unknown and not applied here, is left out, as Actual may have it.
 */
private fun countsInFigures(
    write: OutboxOperationEntity,
    syncedAtEpochMs: Long?,
): Boolean {
    val applied = write.appliedAtEpochMs ?: return write.status in SENDING_STATUSES && write.serverOperationId == null
    val held = write.status in SENDING_STATUSES || write.isUncertain() || write.status == LocalWriteStatus.COMMITTED.name.lowercase()
    return held && (syncedAtEpochMs == null || applied > syncedAtEpochMs)
}

internal fun OutboxOperationEntity.isUncertain(): Boolean = status == LocalWriteStatus.UNCERTAIN.name.lowercase()

/**
 * What [budgetId]'s waiting transaction changes that [countsInFigures] add to category activity, per transaction, a
 * split with its parts, keyed by its first change's operation id, and each bill waiting to be posted, keyed by the
 * operation that posts it (see [postedBillTransactions]). Each counts once from the transaction as the months
 * last read it to how its changes leave it. Only the records the changes name are read, so this stays cheap.
 */
suspend fun LocalBudgetRepository.waitingTransactionActivity(budgetId: String): Map<String, WaitingActivity> {
    val syncedAt = database.budgetSyncStateDao().find(budgetId)?.lastSyncedAtEpochMs
    val writes = database.outboxDao().findCountableForBudget(budgetId, TRANSACTION_RECORD_TYPE)
    val counted = writes.filter { countsInFigures(it, syncedAt) }
    val posted = postedBillTransactions(budgetId, syncedAt)
    if (counted.isEmpty() && posted.isEmpty()) return emptyMap()
    val sides = transactionSides(budgetId, writes, counted)
    val transactions = sides.values.flatMap { listOfNotNull(it.first, it.second) } + posted.values
    val lookups = transactionLookups(budgetId, transactions, counted.mapTo(HashSet()) { it.recordId })
    val changes = sides.mapValues { (_, change) -> transactionActivity(change.first, change.second, lookups) }
    return (changes + posted.mapValues { (_, bill) -> transactionActivity(null, bill, lookups) }).filterValues { !it.isEmpty() }
}

/** Everything [waitingTransactionActivity] would add up, in one. */
suspend fun LocalBudgetRepository.waitingActivityTotal(budgetId: String): WaitingActivity =
    waitingTransactionActivity(budgetId).values.total()

/** [waitingActivityTotal], read again off the main thread whenever [budgetId]'s writes or sync state change. */
fun LocalBudgetRepository.observeWaitingActivity(budgetId: String): Flow<WaitingActivity> =
    combine(observePendingWrites(budgetId), observeSyncState(budgetId)) { _, _ -> waitingActivityTotal(budgetId) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

/**
 * The accounts, transfer payees and synced transfer partners [transactions] name. A partner with its own waiting change
 * is left out, as that change already counts it.
 */
private suspend fun LocalBudgetRepository.transactionLookups(
    budgetId: String,
    transactions: List<JsonObject>,
    ownChanges: Set<String>,
): TransactionLookups {
    val dao = database.budgetRecordDao()
    val partners =
        transactions
            .mapNotNullTo(HashSet()) { it.transferId() }
            .minus(ownChanges)
            .mapNotNull { id ->
                dao
                    .find(budgetId, TRANSACTION_RECORD_TYPE, id)
                    ?.takeUnless { it.remoteDeleted }
                    ?.remoteJson
                    ?.let(::parseObject)
                    ?.let { id to it }
            }.toMap()
    val all = transactions + partners.values
    val transferAccounts =
        findRecordsByIds(budgetId, PAYEE_RECORD_TYPE, all.flatMap { it.payeeIds() }.trimmedIds())
            .mapNotNull { payee -> payee.body()?.text(TRANSFER_ACCT_COLUMN)?.let { payee.recordId to it } }
            .toMap()
    val offBudget =
        findRecordsByIds(budgetId, ACCOUNT_RECORD_TYPE, (all.mapNotNull { it.accountId() } + transferAccounts.values).trimmedIds())
            .filter { it.body()?.isOffBudget() == true }
            .mapTo(HashSet()) { it.recordId }
    return TransactionLookups(offBudget, transferAccounts, partners)
}

/** [this] without ids a record can't have, so a malformed change never stops the figures. */
private fun List<String>.trimmedIds(): Set<String> = filterTo(HashSet()) { it == it.trim() }

private const val PAYEE_RECORD_TYPE = "payee"
private const val ACCOUNT_RECORD_TYPE = "account"
