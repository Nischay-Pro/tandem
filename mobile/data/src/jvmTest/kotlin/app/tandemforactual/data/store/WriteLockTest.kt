package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class WriteLockTest {
    private var reason: ReadOnlyReason? = null
    private val lock = WriteLock { reason }

    @Test
    fun savedSettingsDecideTheLock() {
        assertNull(readOnlyReason(emptyMap()))
        assertEquals(ReadOnlyReason.LOCKED, readOnlyReason(mapOf("readOnlyMode" to "true")))
        assertEquals(ReadOnlyReason.ACTUAL_UNSUPPORTED, readOnlyReason(mapOf("readOnlyMode" to "true", "actualUnsupported" to "true")))
        assertEquals(ReadOnlyReason.SAMPLE_BUDGET, readOnlyReason(mapOf("selectedBudgetId" to "demo-1", "actualUnsupported" to "true")))
        assertNull(readOnlyReason(mapOf("selectedBudgetId" to "budget-1", "readOnlyMode" to "false")))
    }

    @Test
    fun thePreferenceLockFollowsTheSavedSetting(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val saved = PreferenceWriteLock(database)
                assertFalse(saved.isLocked())
                saved.requireWritable()
                AppPreferencesStore(database).putValue("readOnlyMode", "true")
                assertTrue(saved.isLocked())
                assertEquals(ReadOnlyReason.LOCKED, assertFailsWith<BudgetReadOnlyException> { saved.requireWritable() }.reason)
            } finally {
                database.close()
            }
        }

    @Test
    fun theSampleBudgetIsAlwaysReadOnly(): Unit =
        runBlocking {
            assertNull(UnlockedWriteLock.reasonFor(BUDGET))
            assertEquals(ReadOnlyReason.SAMPLE_BUDGET, UnlockedWriteLock.reasonFor("demo-budget"))
            UnlockedWriteLock.requireWritable(BUDGET)
            assertFailsWith<BudgetReadOnlyException> { UnlockedWriteLock.requireWritable("demo-budget") }
            assertEquals(ReadOnlyReason.LOCKED, ReadingOnly.reason())
        }

    @Test
    fun theOutboxRefusesNewWritesAndHoldsQueuedOnesUntilUnlocked(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database, writeLock = lock) { 100L }
                repository.enqueueWrite(create("a"))
                reason = ReadOnlyReason.LOCKED
                assertFailsWith<BudgetReadOnlyException> { repository.enqueueWrite(create("b")) }
                assertFailsWith<BudgetReadOnlyException> { repository.enqueueWrites(listOf(create("c"))) }
                assertNull(repository.claimNextWrite(BUDGET))
                assertEquals(1, repository.heldWriteCount(BUDGET))
                reason = null
                val claimed = assertNotNull(repository.claimNextWrite(BUDGET))
                repository.markWriteUncertain(claimed.operationId, "timeout")
                reason = ReadOnlyReason.LOCKED
                assertFailsWith<BudgetReadOnlyException> { repository.retryUncertainWrite(claimed.operationId) }
                reason = null
                assertEquals("queued", repository.retryUncertainWrite(claimed.operationId).status)
            } finally {
                database.close()
            }
        }

    @Test
    fun aDiscardedNewRecordComesBackOnlyOnceUnlocked(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database, writeLock = lock) { 100L }
                val write = repository.enqueueWrite(create("a")).operation
                repository.discardWrite(write.operationId)
                reason = ReadOnlyReason.LOCKED
                assertFailsWith<BudgetReadOnlyException> { repository.restoreDiscardedCreate(write.operationId) }
                reason = null
                assertEquals("queued", repository.restoreDiscardedCreate(write.operationId).status)
                assertFailsWith<BudgetReadOnlyException> { repository.enqueueWrite(create("demo", budgetId = "demo-1")) }
            } finally {
                database.close()
            }
        }

    @Test
    fun budgetMutationsWaitWhileLocked(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database, writeLock = lock) { 100L }
                val rename =
                    LocalBudgetMutationOutboxItem("mutation-1", BUDGET, "RENAME_CATEGORY", "category-1", """{"name":"Food"}""", 100L)
                repository.replaceBudgetMutationQueue(listOf(rename), "{}")
                reason = ReadOnlyReason.LOCKED
                repository.replaceBudgetMutationQueue(listOf(rename), "{}")
                val added = rename.copy(operationId = "mutation-2", recordId = "category-2")
                assertFailsWith<BudgetReadOnlyException> { repository.replaceBudgetMutationQueue(listOf(rename, added), "{}") }
                assertFalse(repository.beginBudgetMutation(rename.operationId))
                reason = null
                assertTrue(repository.beginBudgetMutation(rename.operationId))
                repository.markBudgetMutationUncertain(rename.operationId, "timeout")
                reason = ReadOnlyReason.LOCKED
                assertFailsWith<BudgetReadOnlyException> { repository.retryBudgetMutationAfterReview(rename.operationId) }
                reason = null
                assertEquals("queued", repository.retryBudgetMutationAfterReview(rename.operationId).status)
            } finally {
                database.close()
            }
        }

    @Test
    fun scheduleActionsWaitWhileLocked(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database, writeLock = lock) { 100L }
                val post =
                    LocalScheduleActionOutboxItem("post-1", BUDGET, "schedule-1", "post", """{"expectedNextDate":"2026-12-15"}""", 100L)
                reason = ReadOnlyReason.LOCKED
                assertFailsWith<BudgetReadOnlyException> { repository.enqueueScheduleAction(post) }
                reason = null
                repository.enqueueScheduleAction(post)
                assertFailsWith<BudgetReadOnlyException> {
                    repository.enqueueScheduleAction(
                        post.copy(operationId = "post-2", budgetId = "demo-1"),
                    )
                }
                reason = ReadOnlyReason.LOCKED
                assertFalse(repository.beginScheduleAction(post.operationId))
                reason = null
                assertTrue(repository.beginScheduleAction(post.operationId))
                repository.markScheduleActionUncertain(post.operationId, "timeout")
                reason = ReadOnlyReason.LOCKED
                assertFailsWith<BudgetReadOnlyException> { repository.retryScheduleActionCheck(post.operationId) }
                reason = null
                assertEquals("queued", repository.retryScheduleActionCheck(post.operationId).status)
            } finally {
                database.close()
            }
        }

    @Test
    fun aRefusedScheduleActionIsQueuedAgainAsMadeNowUnlessLocked(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                var time = 100L
                val repository = LocalBudgetRepository(database, writeLock = lock) { time }
                val edit = LocalScheduleActionOutboxItem("edit-1", BUDGET, "schedule-1", "edit", """{"fields":{}}""", 100L)
                repository.enqueueScheduleAction(edit)
                assertTrue(repository.beginScheduleAction(edit.operationId))
                assertEquals(100L, repository.markScheduleActionRejected(edit.operationId, "refused").createdAtEpochMs)
                time = 500L
                reason = ReadOnlyReason.LOCKED
                assertFailsWith<BudgetReadOnlyException> { repository.sendRejectedScheduleActionAgain(edit.operationId) }
                reason = null
                val again = repository.sendRejectedScheduleActionAgain(edit.operationId)
                assertEquals("queued" to 500L, again.status to again.createdAtEpochMs)
                assertNull(again.lastErrorCode)
            } finally {
                database.close()
            }
        }

    @Test
    fun theReadOnlyNoticeIsCoalescedIntoOneCount(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val store = AppPreferencesStore(database)
                assertNull(store.readOnlyNoticeAfterSync(0))
                assertEquals(ReadOnlyNoticeCounts(0, 2), store.readOnlyNoticeAfterSync(2))
                assertNull(store.readOnlyNoticeAfterSync(2))
                assertEquals(ReadOnlyNoticeCounts(1, 2), store.recordReadOnlyRefusal())
                assertEquals(ReadOnlyNoticeCounts(2, 2), store.recordReadOnlyRefusal())
                assertNull(store.readOnlyNoticeAfterSync(2))
                assertEquals(ReadOnlyNoticeCounts(2, 3), store.readOnlyNoticeAfterSync(3))
                store.clearReadOnlyNotices()
                assertEquals(ReadOnlyNoticeCounts(1, 0), store.recordReadOnlyRefusal())
                assertTrue(store.read().keys.none { it == "internal:read-only-held" })
            } finally {
                database.close()
            }
        }

    private fun newDatabase(): TandemDatabase =
        openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))

    private fun create(
        recordId: String,
        budgetId: String = BUDGET,
    ): LocalWriteRequest {
        val body = """{"id":"$recordId","amount":1200}"""
        return LocalWriteRequest(
            operationId = "op-$recordId",
            idempotencyKey = "key-$recordId",
            budgetId = budgetId,
            recordType = "transaction",
            recordId = recordId,
            action = LocalWriteAction.CREATE,
            baseRevision = null,
            baseSnapshotJson = null,
            patchJson = body,
            optimisticJson = body,
            createdAtEpochMs = 100L,
            optimisticProjection = LocalRecordProjection("2026-10-01", "checking", "food", "market", 1200L, null),
        )
    }

    private companion object {
        const val BUDGET = "budget-1"
    }
}
