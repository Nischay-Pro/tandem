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
 * Marks interrupted budget mutations uncertain, except those the device's copy [applied]: they go back to the queue,
 * where sending them again only returns their saved outcome and completes them.
 */
suspend fun LocalBudgetRepository.recoverInterruptedBudgetMutations(applied: suspend (OutboxOperationEntity) -> Boolean = { false }): Int {
    database
        .outboxDao()
        .findByRecordType(BUDGET_MUTATION_RECORD_TYPE)
        .filter { it.status == "sending" && applied(it) }
        .forEach { returnBudgetMutationToQueue(it.operationId, APPLIED_BEFORE_RESTART) }
    return database.withWriteTransaction {
        database.outboxDao().markInterruptedSendsUncertainForRecordTypes(listOf(BUDGET_MUTATION_RECORD_TYPE), now())
    }
}

internal const val APPLIED_BEFORE_RESTART = "applied-before-restart"

suspend fun LocalBudgetRepository.recoverInterruptedScheduleActions(): Int =
    database.withWriteTransaction {
        database.outboxDao().markInterruptedSendsUncertainForRecordTypes(listOf(SCHEDULE_ACTION_RECORD_TYPE), now())
    }
