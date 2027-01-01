package app.tandemforactual.data.store

import androidx.room3.withWriteTransaction
import app.tandemforactual.data.database.OutboxOperationEntity

/** Marks every in-flight write as uncertain. Call only when no sender in this process can still own one. */
suspend fun LocalBudgetRepository.recoverInterruptedWrites(): Int =
    database.withWriteTransaction {
        database.outboxDao().markInterruptedSendsUncertain(now())
    }

/**
 * Recovers writes that the sync coordinator sends while holding its process-wide lock.
 *
 * Budget mutations and schedule actions are sent by their own queues outside that lock, so a
 * `sending` row of those types can belong to a request that is still in flight. Their queues
 * recover them once when they load, before sending anything.
 */
suspend fun LocalBudgetRepository.recoverInterruptedSyncWrites(): Int =
    database.withWriteTransaction {
        database.outboxDao().markInterruptedSendsUncertainExceptRecordTypes(QUEUE_OWNED_RECORD_TYPES, now())
    }

/**
 * Puts interrupted budget mutations back in the queue when the device's copy can say whether it [saved] them, as sending
 * one again never applies it twice. One the copy can't be read for is marked uncertain.
 */
suspend fun LocalBudgetRepository.recoverInterruptedBudgetMutations(saved: suspend (OutboxOperationEntity) -> Boolean? = { null }): Int {
    database
        .outboxDao()
        .findByRecordType(BUDGET_MUTATION_RECORD_TYPE)
        .filter { it.status == "sending" }
        .forEach { write ->
            saved(write)?.let { returnBudgetMutationToQueue(write.operationId, if (it) SEND_INTERRUPTED else SEND_NOT_APPLIED) }
        }
    return database.withWriteTransaction {
        database.outboxDao().markInterruptedSendsUncertainForRecordTypes(listOf(BUDGET_MUTATION_RECORD_TYPE))
    }
}

/**
 * Puts interrupted schedule actions back in the queue. Sending one again is safe: the device's copy knows the ones it
 * saved, a post finds its own transaction, and a date that has moved on is refused as changed.
 */
suspend fun LocalBudgetRepository.recoverInterruptedScheduleActions(): Int =
    database.withWriteTransaction {
        database
            .outboxDao()
            .findByRecordType(SCHEDULE_ACTION_RECORD_TYPE)
            .filter { it.status == "sending" }
            .onEach { returnScheduleActionToQueue(it.operationId, SEND_INTERRUPTED) }
            .size
    }

/** Actual has [operationId], as the device's copy shows, so nothing sends it again. */
suspend fun LocalBudgetRepository.completeConfirmedWrite(operationId: String) {
    database.withWriteTransaction {
        val outbox = database.outboxDao()
        outbox.find(operationId)?.takeIf { it.status in UNSETTLED_WRITE_STATUSES }?.let { write ->
            outbox.put(
                write.copy(
                    status = LocalWriteStatus.COMMITTED.name.lowercase(),
                    lastErrorCode = null,
                    updatedAtEpochMs = now(),
                ),
            )
        }
    }
}

private const val SEND_NOT_APPLIED = "send-not-applied"
