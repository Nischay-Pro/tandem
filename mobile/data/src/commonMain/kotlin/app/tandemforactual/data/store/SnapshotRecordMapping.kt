package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetSnapshotRecordEntity

internal fun RemoteBudgetRecord.toSnapshotRecord(snapshotKey: String): BudgetSnapshotRecordEntity {
    val entity = toEntity(localJson = null, localDeleted = false)
    return BudgetSnapshotRecordEntity(
        budgetId = entity.budgetId,
        snapshotKey = snapshotKey,
        recordType = entity.recordType,
        recordId = entity.recordId,
        remoteJson = entity.remoteJson ?: "{}",
        remoteRevision = entity.remoteRevision ?: "",
        generation = entity.syncGeneration,
        recordDate = entity.recordDate,
        accountId = entity.accountId,
        categoryId = entity.categoryId,
        payeeId = entity.payeeId,
        amountMinor = entity.amountMinor,
        budgetMonth = entity.budgetMonth,
        displayName = entity.displayName,
        notes = entity.notes,
        cleared = entity.cleared,
        reconciled = entity.reconciled,
        approved = entity.approved,
        matched = entity.matched,
        transfer = entity.transfer,
        isParent = entity.isParent,
    )
}

internal fun BudgetSnapshotRecordEntity.toRemoteRecord() =
    RemoteBudgetRecord(
        budgetId = budgetId,
        recordType = recordType,
        recordId = recordId,
        revision = remoteRevision,
        bodyJson = remoteJson,
        generation = generation,
        recordDate = recordDate,
        accountId = accountId,
        categoryId = categoryId,
        payeeId = payeeId,
        amountMinor = amountMinor,
        budgetMonth = budgetMonth,
        displayMetadata = BudgetRecordDisplayMetadata(displayName, notes),
    )
