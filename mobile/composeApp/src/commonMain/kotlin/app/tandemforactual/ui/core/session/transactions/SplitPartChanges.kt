package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.state.unsentWrites

/**
 * The transactions with a change still on its way to Actual, without the ones it refused. A split waits for any of its
 * parts among them when its lines are sent or copied, as they would carry what the parts held before.
 */
internal fun List<OutboxOperationEntity>.waitingTransactionIds(): Set<String> = waitingChanges().mapTo(mutableSetOf()) { it.recordId }

/** The transactions whose delete is on its way. A split takes no other change until those of its parts have reached Actual. */
internal fun List<OutboxOperationEntity>.waitingDeleteIds(): Set<String> =
    waitingChanges().filter { it.action == LocalWriteAction.DELETE.name }.mapTo(mutableSetOf()) { it.recordId }

private fun List<OutboxOperationEntity>.waitingChanges(): List<OutboxOperationEntity> =
    unsentWrites().filter { it.recordType == TRANSACTION_RECORD && it.status != REJECTED_STATUS }
