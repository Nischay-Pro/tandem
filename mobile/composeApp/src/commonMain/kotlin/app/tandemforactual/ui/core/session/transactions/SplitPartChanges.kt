package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.state.unsentWrites

/** The transactions with a change still on its way to Actual, without the ones it refused. */
internal fun List<OutboxOperationEntity>.waitingTransactionIds(): Set<String> =
    unsentWrites().filter { it.recordType == TRANSACTION_RECORD && it.status != REJECTED_STATUS }.mapTo(mutableSetOf()) { it.recordId }
