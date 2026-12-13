package app.tandemforactual.data.store

import androidx.room3.withWriteTransaction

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

suspend fun LocalBudgetRepository.recoverInterruptedBudgetMutations(): Int =
    database.withWriteTransaction {
        database.outboxDao().markInterruptedSendsUncertainForRecordTypes(listOf(BUDGET_MUTATION_RECORD_TYPE), now())
    }

suspend fun LocalBudgetRepository.recoverInterruptedScheduleActions(): Int =
    database.withWriteTransaction {
        database.outboxDao().markInterruptedSendsUncertainForRecordTypes(listOf(SCHEDULE_ACTION_RECORD_TYPE), now())
    }
