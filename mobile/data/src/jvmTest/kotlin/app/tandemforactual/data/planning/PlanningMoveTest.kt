package app.tandemforactual.data.planning

import androidx.room3.Room
import androidx.room3.useWriterConnection
import app.tandemforactual.data.database.DraftPhotoEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetNeed
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.SELECTED_BUDGET_PREFERENCE
import app.tandemforactual.data.store.budgetNeed
import app.tandemforactual.data.store.removeUnneededBudget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.io.IOException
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

            move(PlanningPlace(database, OLD, newCipher))

            assertEquals(named("Holiday"), old.find("goal-1"))
            assertTrue(dao.all(NEW).isEmpty())
        }

    @Test
    fun aReceiptPhotoMovesOnlyWithItsTransaction(): Unit =
        withBudgets {
            for (key in listOf("known", "unknown")) {
                old.put(key, ReceiptPhotos.TYPE, named("Grocer"))
                old.put("$key.v1.0", ReceiptPhotos.PART_TYPE, named("Part"))
            }
            old.put("goal-1", SavingsGoal.TYPE, named("Holiday"))

            move(known = setOf("known"))

            assertEquals(setOf("known", "known.v1.0", "goal-1"), dao.all(NEW).mapTo(mutableSetOf()) { it.recordId })
            assertEquals(setOf("unknown", "unknown.v1.0"), dao.all(OLD).mapTo(mutableSetOf()) { it.recordId })
        }

    @Test
    fun movingIntoAnotherDatabaseSurvivesDyingBetweenTheTwo(): Unit =
        withBudgets {
            old.put("goal-1", SavingsGoal.TYPE, named("Holiday"))
            database.run("CREATE TRIGGER cut BEFORE DELETE ON planning_messages BEGIN SELECT RAISE(ABORT, 'cut'); END")

            assertFailsWith<Exception> { move(target = vault) }

            assertEquals(named("Holiday"), old.find("goal-1"))
            assertEquals(named("Holiday"), inVault.find("goal-1"))
            val arrived = vault.planningRecordDao().allMessages(NEW)
            val history = vault.planningRecordDao().allHistory(NEW)
            database.run("DROP TRIGGER cut")

            move(target = vault)

            assertEquals(
                arrived.map { it.cell to it.timestamp },
                vault.planningRecordDao().allMessages(NEW).map { it.cell to it.timestamp },
            )
            assertEquals(history.size, vault.planningRecordDao().allHistory(NEW).size)
            assertNothingLeft()
        }

    @Test
    fun aTargetThatCantBeWrittenLosesNothing(): Unit =
        withBudgets {
            old.put("goal-1", SavingsGoal.TYPE, named("Holiday"))
            vault.run("CREATE TRIGGER full BEFORE INSERT ON planning_messages BEGIN SELECT RAISE(ABORT, 'full'); END")

            assertFailsWith<Exception> { move(target = vault) }

            assertEquals(named("Holiday"), old.find("goal-1"))
        }

    @Test
    fun aPlanEditedInTheTargetAfterACutShortMoveStaysInBoth(): Unit =
        withBudgets {
            old.put("goal-1", SavingsGoal.TYPE, named("Holiday"))
            inVault.put("goal-1", SavingsGoal.TYPE, named("Summer holiday"))

            move(target = vault)

            assertEquals(named("Holiday"), old.find("goal-1"))
            assertEquals(named("Summer holiday"), inVault.find("goal-1"))
        }

    @Test
    fun aTargetReplacedSinceItWasChosenTakesNothing(): Unit =
        withBudgets {
            old.put("goal-1", SavingsGoal.TYPE, named("Holiday"))
            val replacement = planningDatabase()
            try {
                vault.handOverPlanning(NEW, replacement, "internal:planning-folder:") {}

                assertFailsWith<IOException> { move(target = vault) }

                assertEquals(named("Holiday"), old.find("goal-1"))
                assertNull(inVault.find("goal-1"))
                assertFalse(replacement.hasPlanning(NEW))
            } finally {
                replacement.closeDatabase()
            }
        }

    @Test
    fun twoDevicesMovingTheSamePlansSendTheSameMessagesAndNothingPrivate(): Unit =
        withBudgets {
            old.put("goal-1", SavingsGoal.TYPE, named("Holiday"))
            old.put("goal-2", SavingsGoal.TYPE, JsonObject(named("Surprise") + (PRIVATE to JsonPrimitive(true))))
            val second = planningDatabase()
            val secondTarget = planningDatabase()
            try {
                database.handOverPlanning(OLD, second, "internal:planning-folder:") {}
                val copy = PlanningPlace(second, OLD, oldCipher)
                movePlanning(copy, PlanningPlace(secondTarget, NEW, newCipher)) { it }
                move(target = vault)

                fun rows(messages: List<PlanningMessageEntity>) = messages.map { listOf(it.cell, it.timestamp, it.shared, it.pending) }
                assertEquals(rows(secondTarget.planningRecordDao().allMessages(NEW)), rows(vault.planningRecordDao().allMessages(NEW)))
                val kept = vault.planningRecordDao().messagesFor(NEW, "goal-2")
                assertTrue(kept.isNotEmpty() && kept.none { it.shared })
            } finally {
                second.closeDatabase()
                secondTarget.closeDatabase()
            }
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
            assertEquals(BudgetNeed.OPEN, repository.budgetNeed(OLD))
            assertFalse(repository.removeUnneededBudget(OLD))
            preferences.putValue(SELECTED_BUDGET_PREFERENCE, NEW)

            database.outboxDao().insert(queuedEdit())
            assertEquals(BudgetNeed.UNSENT, repository.budgetNeed(OLD))
            database.outboxDao().deleteBudget(OLD)

            database.draftPhotoDao().put(DraftPhotoEntity(OLD, "draft-1", 1L, byteArrayOf(1)))
            assertEquals(BudgetNeed.PHOTO, repository.budgetNeed(OLD))
            database.draftPhotoDao().deleteBudget(OLD)

            old.put("receipt-1", ReceiptPhotos.TYPE, named("Grocer"))
            assertEquals(BudgetNeed.PHOTO, repository.budgetNeed(OLD))
            old.put("goal-1", SavingsGoal.TYPE, named("Holiday"))
            assertEquals(BudgetNeed.PLAN, repository.budgetNeed(OLD))
            assertFalse(repository.removeUnneededBudget(OLD))
            move(known = setOf("receipt-1"))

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

    @Test
    fun aKeySwitchedWhileTheMoveWaitsIsTheOneItSealsWith(): Unit =
        withBudgets {
            old.put("goal-1", SavingsGoal.TYPE, named("Holiday"))
            var key = newCipher
            val target = PlanningPlace(database, NEW) { key }
            val switched = PlanningCipher(PlanningCipher.newKey())
            coroutineScope {
                val move =
                    withPlanningLock {
                        val waiting = async(Dispatchers.IO) { movePlanning(PlanningPlace(database, OLD, oldCipher), target) { it } }
                        delay(200)
                        key = switched
                        waiting
                    }
                move.await()
            }
            assertEquals(named("Holiday")["name"], PlanningStore(dao, NEW, switched) { 3L }.find("goal-1")?.get("name"))
        }

    @Test
    fun aMoveAndARemovalAtTheSameTimeBothFinish(): Unit =
        withBudgets {
            old.put("goal-1", SavingsGoal.TYPE, named("Holiday"))
            old.put("receipt-1", ReceiptPhotos.TYPE, named("Grocer"))
            val repository = LocalBudgetRepository(database) { 1_000L }
            coroutineScope {
                var removal: Deferred<Boolean>? = null
                // The photo makes the move ask for transactions while it holds the lock, before its own transaction.
                movePlanning(PlanningPlace(database, OLD, oldCipher), PlanningPlace(database, NEW, newCipher)) { keys ->
                    removal = async(Dispatchers.IO) { repository.removeUnneededBudget("budget-other") }
                    delay(200)
                    keys
                }
                assertTrue(checkNotNull(removal).await())
            }
            assertNothingLeft()
        }

    private fun named(name: String) = JsonObject(mapOf("name" to JsonPrimitive(name)))

    private class Budgets(
        val database: TandemDatabase,
        val vault: TandemDatabase,
    ) {
        val dao = database.planningRecordDao()
        val oldCipher = PlanningCipher(PlanningCipher.newKey())
        val newCipher = PlanningCipher(PlanningCipher.newKey())
        val old = PlanningStore(dao, OLD, oldCipher) { 1L }
        val new = PlanningStore(dao, NEW, newCipher) { 2L }
        val inVault = PlanningStore(vault.planningRecordDao(), NEW, newCipher) { 2L }

        suspend fun move(
            from: PlanningPlace = PlanningPlace(database, OLD, oldCipher),
            target: TandemDatabase = database,
            known: Set<String> = emptySet(),
        ) = movePlanning(from, PlanningPlace(target, NEW, newCipher)) { keys -> keys intersect known }

        suspend fun assertNothingLeft() {
            assertTrue(dao.all(OLD).isEmpty())
            assertTrue(dao.allMessages(OLD).isEmpty())
            assertTrue(dao.allHistory(OLD).isEmpty())
            assertNull(dao.clock(OLD))
        }
    }

    private suspend fun TandemDatabase.run(sql: String) = useWriterConnection { connection -> connection.usePrepared(sql) { it.step() } }

    private fun newDatabase() = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))

    private fun withBudgets(block: suspend Budgets.() -> Unit): Unit =
        runBlocking {
            val database = newDatabase()
            val vault = newDatabase()
            try {
                // A move that waits for itself would otherwise hang the whole run.
                withTimeout(30_000) { Budgets(database, vault).block() }
            } finally {
                database.close()
                vault.close()
            }
        }
}
