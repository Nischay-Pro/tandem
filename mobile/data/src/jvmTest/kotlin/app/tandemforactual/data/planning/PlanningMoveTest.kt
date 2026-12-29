package app.tandemforactual.data.planning

import androidx.room3.Room
import app.tandemforactual.data.database.DraftPhotoEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.SELECTED_BUDGET_PREFERENCE
import app.tandemforactual.data.store.removeUnneededBudget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val OLD = "budget-before-reset"
private const val NEW = "budget-after-reset"

class PlanningMoveTest {
    @Test
    fun recordsMoveSealedForTheNewBudgetAndWaitToBeSentAgain(): Unit =
        withBudgets {
            old.put("goal-1", SavingsGoal.TYPE, named("Holiday"))
            dao.pendingMessages(OLD).forEach { dao.markSent(OLD, it.cell, it.timestamp) }

            move()
            move()

            assertEquals(named("Holiday"), new.find("goal-1"))
            assertTrue(dao.pendingMessages(NEW).isNotEmpty())
            assertTrue(new.history(10).changes.isNotEmpty())
            assertEquals(0L, dao.clock(NEW)?.cursor)
            assertNothingLeft()
        }

    @Test
    fun whatTheNewBudgetHoldsDifferentlyStays(): Unit =
        withBudgets {
            old.put("goal-1", SavingsGoal.TYPE, named("Holiday"))
            old.put("goal-2", SavingsGoal.TYPE, named("Bicycle"))
            new.put("goal-1", SavingsGoal.TYPE, named("Summer holiday"))

            move()

            assertEquals(named("Summer holiday"), new.find("goal-1"))
            assertEquals(named("Holiday"), old.find("goal-1"))
            assertEquals(named("Bicycle"), new.find("goal-2"))
            assertNull(old.find("goal-2"))
        }

    @Test
    fun theSameContentIsNotKeptTwiceAndRecentCurrenciesGiveWay(): Unit =
        withBudgets {
            old.put("goal-1", SavingsGoal.TYPE, named("Holiday"))
            new.put("goal-1", SavingsGoal.TYPE, named("Holiday"))
            old.put("recent", RecentCurrencies.TYPE, named("EUR"))
            new.put("recent", RecentCurrencies.TYPE, named("GBP"))

            move()

            assertEquals(named("GBP"), new.find("recent"))
            assertNothingLeft()
        }

    @Test
    fun aRecordTheOldKeyCantOpenStays(): Unit =
        withBudgets {
            old.put("goal-1", SavingsGoal.TYPE, named("Holiday"))

            database.movePlanning(OLD, newCipher, NEW, newCipher)

            assertEquals(named("Holiday"), old.find("goal-1"))
            assertTrue(dao.all(NEW).isEmpty())
        }

    @Test
    fun receiptPhotosStayWhenAskedTo(): Unit =
        withBudgets {
            old.put("receipt-1", ReceiptPhotos.TYPE, named("Grocer"))
            old.put("goal-1", SavingsGoal.TYPE, named("Holiday"))

            database.movePlanning(OLD, oldCipher, NEW, newCipher, photos = false)

            assertEquals(named("Grocer"), old.find("receipt-1"))
            assertNull(new.find("receipt-1"))
            assertEquals(named("Holiday"), new.find("goal-1"))
        }

    @Test
    fun aDeletedPrivateRecordKeepsItsHistory(): Unit =
        withBudgets {
            old.put("bill-1", SharedBill.TYPE, JsonObject(named("Dinner") + ("private" to JsonPrimitive(true))))
            old.delete("bill-1", SharedBill.TYPE)

            move()

            assertTrue(dao.allHistory(NEW).any { it.recordId == "bill-1" })
            assertNothingLeft()
        }

    @Test
    fun aBudgetIsRemovedOnlyWhenNothingHereNeedsIt(): Unit =
        withBudgets {
            val repository = LocalBudgetRepository(database) { 1L }
            val preferences = AppPreferencesStore(database)

            preferences.putValue(SELECTED_BUDGET_PREFERENCE, OLD)
            assertFalse(repository.removeUnneededBudget(OLD), "chosen")
            preferences.putValue(SELECTED_BUDGET_PREFERENCE, NEW)

            database.outboxDao().insert(queuedEdit())
            assertFalse(repository.removeUnneededBudget(OLD), "unsent edit")
            database.outboxDao().deleteBudget(OLD)

            database.draftPhotoDao().put(DraftPhotoEntity(OLD, "draft-1", 1L, byteArrayOf(1)))
            assertFalse(repository.removeUnneededBudget(OLD), "unsaved photo")
            database.draftPhotoDao().deleteBudget(OLD)

            old.put("goal-1", SavingsGoal.TYPE, named("Holiday"))
            assertFalse(repository.removeUnneededBudget(OLD), "planning")
            move()

            assertTrue(repository.removeUnneededBudget(OLD))
        }

    private fun queuedEdit() =
        OutboxOperationEntity(
            operationId = "edit-1",
            idempotencyKey = "edit-1-key",
            budgetId = OLD,
            recordType = "transaction",
            recordId = "txn-1",
            action = "UPDATE",
            baseRevision = "revision-1",
            baseSnapshotJson = "{}",
            patchJson = "{}",
            optimisticJson = "{}",
            optimisticRecordDate = null,
            optimisticAccountId = null,
            optimisticCategoryId = null,
            optimisticPayeeId = null,
            optimisticAmountMinor = null,
            optimisticBudgetMonth = null,
            status = "queued",
            attemptCount = 0,
            serverOperationId = null,
            lastErrorCode = null,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )

    private fun named(name: String) = JsonObject(mapOf("name" to JsonPrimitive(name)))

    private class Budgets(
        val database: TandemDatabase,
    ) {
        val dao = database.planningRecordDao()
        val oldCipher = PlanningCipher(PlanningCipher.newKey())
        val newCipher = PlanningCipher(PlanningCipher.newKey())
        val old = PlanningStore(dao, OLD, oldCipher) { 1L }
        val new = PlanningStore(dao, NEW, newCipher) { 2L }

        suspend fun move() = database.movePlanning(OLD, oldCipher, NEW, newCipher)

        suspend fun assertNothingLeft() {
            assertTrue(dao.all(OLD).isEmpty())
            assertTrue(dao.allMessages(OLD).isEmpty())
            assertTrue(dao.allHistory(OLD).isEmpty())
            assertNull(dao.clock(OLD))
        }
    }

    private fun withBudgets(block: suspend Budgets.() -> Unit): Unit =
        runBlocking {
            val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                Budgets(database).block()
            } finally {
                database.close()
            }
        }
}
