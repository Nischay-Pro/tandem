package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordDao
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.queued.PARENT_ID_FIELD
import app.tandemforactual.data.queued.parseObject
import app.tandemforactual.data.queued.text

internal const val SIDE_SUFFIX = "-transfer"
private const val PAYEE_RECORD_TYPE = "payee"
private const val TRANSFER_ACCOUNT_FIELD = "transfer_acct"

internal fun transferSideId(id: String): String = id + SIDE_SUFFIX

internal fun BudgetRecordEntity.isTransferSide(): Boolean = remoteJson == null && recordId.endsWith(SIDE_SUFFIX)

private fun BudgetRecordEntity.hasLines(): Boolean = !localJson?.let(::parseSubtransactions).isNullOrEmpty()

private fun BudgetRecordEntity.isSplitLine(): Boolean = parseObject(localJson ?: remoteJson)?.text(PARENT_ID_FIELD) != null

/**
 * Shows the other side of a transfer the moment one side is waiting, as Actual creates it (`transfer.ts`): in the account
 * the payee moves money to, with the opposite amount, the date and notes, the payee that moves money back, not cleared
 * and without a category. A transfer Actual already has keeps its other side, which then follows the amount, account,
 * payee and notes. A transaction that is no longer a transfer, is deleted or becomes a split loses its other side. Split
 * lines never have one, as Actual refuses a transfer in a split.
 */
internal suspend fun LocalBudgetRepository.mirrorTransferSides(
    dao: BudgetRecordDao,
    record: BudgetRecordEntity,
) {
    if (record.isTransferSide() || record.isSplitLine() || record.localJson?.contains(POSTED_BILL_FIELD) == true) return
    val shown = record.takeIf { it.localJson != null && !it.localDeleted && !it.isParent && !it.hasLines() }
    val payee = shown?.payeeId?.let { dao.find(record.budgetId, PAYEE_RECORD_TYPE, it) ?: return }
    val target = payee?.let { parseObject(it.localJson ?: it.remoteJson)?.text(TRANSFER_ACCOUNT_FIELD) }
    if (shown == null || target == null) dropTransferSides(dao, record) else showTransferSide(dao, shown, target)
}

private suspend fun LocalBudgetRepository.dropTransferSides(
    dao: BudgetRecordDao,
    row: BudgetRecordEntity,
) {
    dao.deleteLocalOverlay(row.budgetId, TRANSACTION_RECORD_TYPE, transferSideId(row.recordId))
    val partner = transferPartner(row.budgetId, row.remoteJson)
    val changed = row.localDeleted || row.localJson != null
    if (partner != null && changed && !partner.localDeleted) dao.put(partner.copy(localDeleted = true))
}

private suspend fun LocalBudgetRepository.showTransferSide(
    dao: BudgetRecordDao,
    own: BudgetRecordEntity,
    target: String,
) {
    val partner = syncedTransferPartner(own.budgetId, own.remoteJson)
    when {
        partner == null -> showNewSide(dao, own, target)
        !hasOwnChange(partner.first) -> overlayRealSide(dao, own, partner, target)
    }
}

internal suspend fun LocalBudgetRepository.hasOwnChange(partner: BudgetRecordEntity): Boolean =
    database.outboxDao().findNewestUnresolvedForRecord(partner.budgetId, TRANSACTION_RECORD_TYPE, partner.recordId) != null

/** Takes the other sides shown for [operation]'s transactions back out when the change is undone, refused or discarded. */
internal suspend fun LocalBudgetRepository.restoreTransferSides(operation: OutboxOperationEntity) {
    if (operation.recordType != TRANSACTION_RECORD_TYPE) return
    val dao = database.budgetRecordDao()
    dao.deleteLocalOverlay(operation.budgetId, TRANSACTION_RECORD_TYPE, transferSideId(operation.recordId))
    val own = dao.find(operation.budgetId, TRANSACTION_RECORD_TYPE, operation.recordId) ?: return
    val partner = transferPartner(own.budgetId, own.remoteJson) ?: return
    if (!hasOwnChange(partner) && (partner.localJson != null || partner.localDeleted)) dao.put(partner.restoredFromRemote())
}

/** Lets the other side of a transfer go once its transaction is sent: Actual's own arrives with the next sync. */
internal suspend fun LocalBudgetRepository.settleTransferSides(
    budgetId: String,
    recordId: String,
) {
    val dao = database.budgetRecordDao()
    val partner = transferPartner(budgetId, dao.find(budgetId, TRANSACTION_RECORD_TYPE, recordId)?.remoteJson) ?: return
    if (!hasOwnChange(partner) && !partner.localDeleted) dao.clearLocalOverlay(budgetId, TRANSACTION_RECORD_TYPE, partner.recordId)
}

/** Gives every transfer already waiting to be sent its other side, for changes made before Tandem showed it. */
internal suspend fun LocalBudgetRepository.showWaitingTransferSides(budgetId: String) {
    val dao = database.budgetRecordDao()
    database
        .outboxDao()
        .findPending(budgetId)
        .filter { it.recordType == TRANSACTION_RECORD_TYPE && it.action != LocalWriteAction.DELETE.name }
        .mapNotNull { dao.find(budgetId, TRANSACTION_RECORD_TYPE, it.recordId) }
        .forEach { mirrorTransferSides(dao, it) }
}
