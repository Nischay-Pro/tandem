package app.tandemforactual.ui.core.ui

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.TRANSFER_ID_FIELD
import app.tandemforactual.ui.core.state.postedByOperation
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue

/**
 * The change a stored transaction waits on, as its row shows it: its own, else the one of the transfer it follows, else the
 * post of the bill that creates it or the split it is a part of.
 */
internal fun recordSyncOperation(
    operations: Map<String, OutboxOperationEntity>,
    record: BudgetRecordEntity?,
    all: List<BudgetRecordEntity>,
): OutboxOperationEntity? {
    record ?: return null
    val owner = record.takeIf { it.localJson != null }?.recordBody()?.stringValue(TRANSFER_ID_FIELD)
    val parent = record.parentId?.let { id -> all.firstOrNull { it.recordId == id } }
    val post = record.postedByOperation() ?: parent?.postedByOperation()
    return operations[record.recordId] ?: owner?.let(operations::get) ?: post?.let(operations::get)
}
