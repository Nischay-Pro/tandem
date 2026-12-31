package app.tandemforactual.ui.core.session

import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.planning.PlanningMessagePage
import app.tandemforactual.data.planning.PlanningRecordDao
import app.tandemforactual.data.planning.PlanningStartOverRefused
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.PlanningTransport
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.SealedPlanningMessage
import app.tandemforactual.data.planning.WrappedPlanningKey
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.data.store.countWrites
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.planning.planningExchangeLock
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_download_again_keep_failed
import app.tandemforactual.ui.generated.resources.session_download_again_sync_running
import app.tandemforactual.ui.generated.resources.session_download_again_unlock_first
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val BUDGET_ID = "budget-1"

/** What a lock, a storage failure or a late edit does while an encrypted budget's vault is being replaced. */
private const val MANY = 250
private const val LIMIT = 60_000L

@RunWith(RobolectricTestRunner::class)
class PlansVaultSwapTest {
    private var oldHook: (String) -> Unit = {}
    private var newHook: (String) -> Unit = {}
    private var commitHook: () -> Unit = {}
    private var committed = false
    private var deleted = false
    private var discarded = false
    private var keyKept = false

    /** The driver the vault's behaves like: one with its own pool, where a transaction belongs to a thread. */
    private class Hooked(
        private val hook: (String) -> Unit,
        private val driver: SQLiteDriver = AndroidSQLiteDriver(),
    ) : SQLiteDriver by driver {
        override fun open(fileName: String): SQLiteConnection {
            val connection = driver.open(fileName)
            return object : SQLiteConnection by connection {
                override fun prepare(sql: String): SQLiteStatement {
                    hook(sql)
                    return connection.prepare(sql)
                }
            }
        }
    }

    private fun database(hook: (String) -> Unit) = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>(), Hooked(hook))

    private inner class Rig(
        val session: TandemMobileSession,
        val main: TandemDatabase,
        val old: TandemDatabase,
        private val fresh: TandemDatabase,
    ) {
        val plans =
            PlanningStore(old.planningRecordDao(), BUDGET_ID, { session.planning.keyring.cipherFor(BUDGET_ID) }, UnlockedWriteLock) {
                1_000L
            }

        private val vault =
            object : EncryptedBudgetVault {
                override fun hasStore(budgetId: String) = true

                override suspend fun open(
                    budgetId: String,
                    password: String,
                ): TandemDatabase? = null

                override suspend fun create(
                    budgetId: String,
                    password: String,
                ) = object : PendingEncryptedBudget {
                    override val database = fresh

                    override suspend fun commit() {
                        commitHook()
                        committed = true
                        keyKept = true
                    }

                    override suspend fun discard() {
                        discarded = true
                    }
                }

                override fun forgetKey(budgetId: String) {
                    keyKept = false
                }

                override fun delete(budgetId: String) {
                    deleted = true
                }

                override fun deleteAll() = Unit
            }

        fun newPlans() = fresh.planningRecordDao()

        suspend fun downloadAgain() = session.downloadBudgetAgain(BUDGET_ID, vault, password = "secret")

        fun lock() = runBlocking { session.bindEncryptedBudgetDatabase(BUDGET_ID, null) }

        suspend fun assertNothingChanged() {
            assertFalse(committed)
            assertFalse(deleted)
            assertEquals(1, old.planningRecordDao().all(BUDGET_ID).size)
            plans.put("goal-2", SavingsGoal.TYPE, JsonObject(emptyMap()))
        }
    }

    private fun swap(
        withPendingWrite: Boolean = false,
        test: suspend Rig.() -> Unit,
    ) = runBlocking {
        val main = database {}
        val old = database { oldHook(it) }
        val fresh = database { newHook(it) }
        val session = TandemMobileSession(TandemApiClient(), main, { 2_000L })
        try {
            seedCachedBudget(LocalBudgetRepository(old) { 1_000L }, AppPreferencesStore(old), withPendingWrite)
            session.bindEncryptedBudgetDatabase(BUDGET_ID, old)
            val rig = Rig(session, main, old, fresh)
            rig.plans.put("goal-1", SavingsGoal.TYPE, JsonObject(emptyMap()))
            rig.test()
        } finally {
            session.stopWork()
            listOf(main, old, fresh).forEach { it.close() }
        }
    }

    /** Every column of the three tables, byte arrays as lists, which the entities' own equality doesn't all compare. */
    private suspend fun rows(dao: PlanningRecordDao): List<Set<List<Any>>> =
        listOf(
            dao.all(BUDGET_ID).mapTo(mutableSetOf()) {
                listOf(
                    it.budgetId,
                    it.recordId,
                    it.recordType,
                    it.updatedAtEpochMs,
                    it.deleted,
                    it.iv.toList(),
                    it.ciphertext.toList(),
                )
            },
            dao.allMessages(BUDGET_ID).mapTo(mutableSetOf()) {
                listOf(
                    it.budgetId,
                    it.cell,
                    it.shared,
                    it.timestamp,
                    it.recordType,
                    it.recordId,
                    it.field,
                    it.iv.toList(),
                    it.ciphertext.toList(),
                    it.pending,
                )
            },
            dao.allHistory(BUDGET_ID).mapTo(mutableSetOf()) {
                listOf(
                    it.budgetId,
                    it.timestamp,
                    it.shared,
                    it.recordType,
                    it.recordId,
                    it.field,
                    it.iv.toList(),
                    it.ciphertext.toList(),
                )
            },
        )

    private fun once(
        matching: (String) -> Boolean,
        action: () -> Unit,
    ): (String) -> Unit {
        var done = false
        return {
            if (!done && matching(it)) {
                done = true
                action()
            }
        }
    }

    @Test(timeout = LIMIT)
    fun aVaultLockedWhileItsPlansAreLookedUpIsNotReplacedByAnEmptyOne() =
        swap {
            oldHook = once({ "planning_messages" in it }) { lock() }

            assertNull(downloadAgain())

            assertEquals(uiText(Res.string.session_download_again_unlock_first), session.syncPresentation.error)
            assertNothingChanged()
        }

    @Test(timeout = LIMIT)
    fun aVaultLockedWithEditsWaitingSendsNoneToTheOtherStorageAndStaysMarked() =
        swap(withPendingWrite = true) {
            session.markVaultUnsentEdits(BUDGET_ID, unsent = true)
            oldHook = once({ "COUNT(*) FROM sync_outbox" in it }) { lock() }

            assertNull(downloadAgain())

            assertEquals(0, LocalBudgetRepository(main) { 1_000L }.countWrites(BUDGET_ID, QUEUED_STATUS))
            assertEquals(setOf(BUDGET_ID), session.vaultsWithUnsentEdits())
            assertNothingChanged()
        }

    @Test(timeout = LIMIT)
    fun aVaultLockedDuringTheCopyIsNotSwapped() =
        swap {
            newHook = once({ it.startsWith("INSERT") && "planning_messages" in it }) { lock() }

            assertNull(downloadAgain())

            assertNothingChanged()
        }

    @Test(timeout = LIMIT)
    fun aStorageFailureDuringTheCopyLeavesTheOldVaultInUse() =
        swap {
            newHook = { check(!(it.startsWith("INSERT") && "planning_messages" in it)) { "disk full" } }

            assertNull(downloadAgain())

            assertEquals(uiText(Res.string.session_download_again_keep_failed), session.syncPresentation.error)
            assertEquals(BUDGET_ID, session.boundEncryptedBudgetId)
            assertNothingChanged()
        }

    @Test(timeout = LIMIT)
    fun aVaultLockedAsTheNewOneIsSavedKeepsNoKeyOfIt() =
        swap {
            commitHook = { lock() }

            assertEquals(0, downloadAgain())

            assertTrue(committed)
            assertFalse(keyKept)
        }

    @Test(timeout = LIMIT)
    fun aFailedSaveOfTheNewVaultLeavesTheOldOneInUse() =
        swap {
            commitHook = { error("disk full") }

            assertNull(downloadAgain())

            assertEquals(BUDGET_ID, session.boundEncryptedBudgetId)
            assertNothingChanged()
        }

    @Test(timeout = LIMIT)
    fun hundredsOfPlansMoveIntoTheNewVaultWhileExtensionSyncIsHeldOff() =
        swap {
            repeat(MANY) { plans.put("goal-$it", SavingsGoal.TYPE, JsonObject(mapOf("target" to JsonPrimitive(it)))) }
            val before = rows(old.planningRecordDao())
            commitHook = { assertTrue(planningExchangeLock.isLocked) }

            assertEquals(0, downloadAgain())

            assertTrue(before.all { it.size >= MANY })
            assertEquals(before, rows(newPlans()))
        }

    @Test(timeout = LIMIT)
    fun aSyncThatDoesNotStopLeavesTheVaultAsItWasAndSaysSo() =
        swap {
            var left: Int? = 0

            // Virtual time: the wait for the sync ends at once.
            runTest { planningExchangeLock.withLock { left = downloadAgain() } }

            assertNull(left)
            assertEquals(uiText(Res.string.session_download_again_sync_running), session.syncPresentation.error)
            assertNothingChanged()
        }

    @Test(timeout = LIMIT)
    fun aPlanSavedOnceTheVaultIsSetAsideNeverLandsInTheMainDatabase() =
        swap {
            assertEquals(0, downloadAgain())

            assertNull(session.planning.writableStore(BUDGET_ID))
            assertNull(session.planning.planningStore(BUDGET_ID))
            assertEquals(0, main.planningRecordDao().all(BUDGET_ID).size)
        }

    @Test(timeout = LIMIT)
    fun aVaultLockedWhileStartingOverWaitsLeavesNoPlanningSyncOverTheMainDatabase() =
        swap {
            lock()

            assertFailsWith<IllegalStateException> { session.planning.planningSync(BUDGET_ID, NoTransport) }
        }

    @Test(timeout = LIMIT)
    fun aPlanSavedDuringTheSwapIsKeptInTheNewVault() =
        swap {
            var late: Deferred<Unit>? = null
            commitHook = {
                late = CoroutineScope(Dispatchers.Default).async { plans.put("goal-2", SavingsGoal.TYPE, JsonObject(emptyMap())) }
            }

            assertEquals(0, downloadAgain())

            checkNotNull(late).await()
            assertNotNull(newPlans().find(BUDGET_ID, "goal-2"))
        }
}

private object NoTransport : PlanningTransport {
    override suspend fun key(): WrappedPlanningKey? = null

    override suspend fun putKey(
        key: WrappedPlanningKey,
        expectedKeyId: String?,
    ) = false

    override suspend fun resetKey(
        key: WrappedPlanningKey,
        expectedKeyId: String?,
    ): PlanningStartOverRefused? = null

    override suspend fun dropOtherKeys() = Unit

    override suspend fun messages(after: Long) = PlanningMessagePage(emptyList(), after, false, 0)

    override suspend fun send(messages: List<SealedPlanningMessage>) = Unit
}
