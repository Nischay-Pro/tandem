package app.tandemforactual.ui.core.session

import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readBudgetMutationQueue
import app.tandemforactual.data.store.replaceBudgetMutationQueue
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.persistBudgetReorderQueueMutation
import app.tandemforactual.ui.core.session.budget.persistCurrentBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_change_save_failed
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Other storage opened while the queue of one is being read or written never gets that queue's contents, nor loses its own. */
@RunWith(RobolectricTestRunner::class)
class QueueRestoreRebindTest {
    private val mainReads = HeldStatement()
    private val vaultReads = HeldStatement()
    private val main = database(mainReads)
    private val vault = database(vaultReads)
    private val session = TandemMobileSession(TandemApiClient(), main, System::currentTimeMillis)

    @AfterTest
    fun close() {
        runBlocking { session.stopWork() }
        main.close()
        vault.close()
    }

    @Test
    fun unlockingWhileTheQueueIsReadNeitherLosesNorCopiesWaitingEdits() =
        runBlocking {
            queueInBoth()
            val restore = holding(mainReads, METADATA_READ) { session.budgetQueue.restoreBudgetReorderQueue() }
            val unlock = launch(Dispatchers.Default) { session.bindEncryptedBudgetDatabase(VAULT_BUDGET, vault) }
            awaitBound(VAULT_BUDGET)

            finish(mainReads, restore, unlock)
            saveAgain()

            assertEquals(listOf(MAIN_EDIT) to listOf(VAULT_EDIT), queued(main) to queued(vault))
            assertEquals(listOf(VAULT_EDIT), shown())
        }

    @Test
    fun lockingWhileTheQueueIsReadNeitherLosesNorCopiesWaitingEdits() =
        runBlocking {
            queueInBoth()
            session.bindEncryptedBudgetDatabase(VAULT_BUDGET, vault)
            // Opening reads the queue at once; the read held here is a later one.
            withTimeout(WAIT_MILLIS) { while (!session.budgetQueue.budgetQueueLoaded) delay(POLL_MILLIS) }
            session.budgetQueue.budgetQueueLoaded = false
            val restore = holding(vaultReads, METADATA_READ) { session.budgetQueue.restoreBudgetReorderQueue() }
            val lock = launch(Dispatchers.Default) { session.bindEncryptedBudgetDatabase(VAULT_BUDGET, null) }
            awaitBound(null)
            // Keeps the locked copy open, so it can still be read below.
            session.stopWork()

            finish(vaultReads, restore, lock)
            saveAgain()

            assertEquals(listOf(MAIN_EDIT) to listOf(VAULT_EDIT), queued(main) to queued(vault))
            assertEquals(listOf(MAIN_EDIT), shown())
        }

    @Test
    fun anEditMadeWhileOtherStorageIsOpenedJoinsItsQueue() =
        runBlocking {
            queueInBoth()
            assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
            val edit = holding(mainReads, CREATED_IDS_READ) { save(VAULT_BUDGET) }
            val unlock = launch(Dispatchers.Default) { session.bindEncryptedBudgetDatabase(VAULT_BUDGET, vault) }
            awaitBound(VAULT_BUDGET)

            finish(mainReads, edit, unlock)

            assertEquals(listOf(MAIN_EDIT) to listOf(VAULT_EDIT, NEW_EDIT), queued(main) to queued(vault))
            assertEquals(listOf(VAULT_EDIT, NEW_EDIT), shown())
        }

    @Test
    fun anEditMadeWhileItsBudgetIsLockedIsRefusedAndQueuedNowhere() =
        runBlocking {
            queueInBoth()
            // The message belongs to the screen open when the edit is refused.
            session.feedback.setBudgetActionRoute(AppRouteEntry(AppRoute.BUDGET, 1))
            session.bindEncryptedBudgetDatabase(VAULT_BUDGET, vault)
            assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
            val edit = holding(vaultReads, CREATED_IDS_READ) { save(VAULT_BUDGET) }
            val lock = launch(Dispatchers.Default) { session.bindEncryptedBudgetDatabase(VAULT_BUDGET, null) }
            awaitBound(null)
            // Keeps the locked copy open, so it can still be read below.
            session.stopWork()

            assertFalse(finished(vaultReads, edit, lock))

            assertEquals(uiText(Res.string.session_change_save_failed), session.budgetActionMessage)
            assertEquals(listOf(MAIN_EDIT) to listOf(VAULT_EDIT), queued(main) to queued(vault))
        }

    @Test
    fun anEditMadeWhileAnotherBudgetIsUnlockedStaysInItsOwnQueueAndOrder() =
        runBlocking {
            queueInBoth()
            assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
            val edit = holding(mainReads, CREATED_IDS_READ) { save(MAIN_BUDGET) }
            val unlock = launch(Dispatchers.Default) { session.bindEncryptedBudgetDatabase(VAULT_BUDGET, vault) }
            awaitBound(VAULT_BUDGET)

            assertTrue(finished(mainReads, edit, unlock))
            saveAgain()

            assertEquals(listOf(MAIN_EDIT, NEW_EDIT) to listOf(VAULT_EDIT), queued(main) to queued(vault))
            assertEquals(listOf(VAULT_EDIT), shown())

            session.bindEncryptedBudgetDatabase(VAULT_BUDGET, null)
            saveAgain()

            assertEquals(listOf(MAIN_EDIT, NEW_EDIT), shown())
            assertEquals(listOf(MAIN_EDIT, NEW_EDIT), queued(main))
        }

    @Test
    fun theStoredQueueIsReadAsSoonAsOtherStorageIsOpened() =
        runBlocking {
            queueInBoth()

            session.bindEncryptedBudgetDatabase(VAULT_BUDGET, vault)
            awaitShown(VAULT_EDIT)
            session.bindEncryptedBudgetDatabase(VAULT_BUDGET, null)
            awaitShown(MAIN_EDIT)

            assertEquals(1, session.waitingEditCount(MAIN_BUDGET))
        }

    @Test
    fun aPlainBudgetWithAnUnsentEditStaysWhileAnotherBudgetIsUnlocked() =
        runBlocking {
            queueInBoth()
            session.bindEncryptedBudgetDatabase(VAULT_BUDGET, vault)

            assertEquals(1, session.unsentChangeCount(MAIN_BUDGET))
        }

    @Test
    fun aChangeBeingSentWhenTheQueueIsReadIsRecoveredOnceTheSendIsOver() =
        runBlocking {
            queueInBoth()
            assertTrue(repository(main).beginBudgetMutation(MAIN_EDIT))
            session.budgetQueue.sendMutex.lock()

            assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
            assertEquals(SENDING_STATUS, repository(main).findWrite(MAIN_EDIT)?.status)
            session.budgetQueue.sendMutex.unlock()

            withTimeout(WAIT_MILLIS) { while (repository(main).findWrite(MAIN_EDIT)?.status == SENDING_STATUS) delay(POLL_MILLIS) }
        }

    private suspend fun awaitShown(operationId: String) =
        withTimeout(WAIT_MILLIS) { while (shown() != listOf(operationId)) delay(POLL_MILLIS) }

    private suspend fun save(budgetId: String) =
        session.budgetQueue.persistBudgetReorderQueueMutation { it.enqueue(move(NEW_EDIT, budgetId)) }

    private suspend fun queueInBoth() {
        listOf(Triple(main, MAIN_EDIT, MAIN_BUDGET), Triple(vault, VAULT_EDIT, VAULT_BUDGET)).forEach { (database, id, budgetId) ->
            val edit = move(id, budgetId)
            val metadata = encodeBudgetReorderQueueMetadata(BudgetReorderQueueState().enqueue(edit))
            repository(database).replaceBudgetMutationQueue(listOf(budgetMutationItem(edit)), metadata)
        }
    }

    private suspend fun <T> CoroutineScope.holding(
        statement: HeldStatement,
        sql: String,
        work: suspend () -> T,
    ): Deferred<T> {
        statement.hold(sql)
        val running = async(Dispatchers.Default) { work() }
        withTimeout(WAIT_MILLIS) { while (!statement.isHeld) delay(POLL_MILLIS) }
        return running
    }

    private suspend fun awaitBound(budgetId: String?) =
        withTimeout(WAIT_MILLIS) { while (session.boundEncryptedBudgetId != budgetId) delay(POLL_MILLIS) }

    private suspend fun finish(
        statement: HeldStatement,
        work: Deferred<Boolean>,
        rebind: Job,
    ) = assertTrue(finished(statement, work, rebind))

    private suspend fun finished(
        statement: HeldStatement,
        work: Deferred<Boolean>,
        rebind: Job,
    ): Boolean {
        statement.release()
        return withTimeout(WAIT_MILLIS) {
            rebind.join()
            work.await()
        }
    }

    /** What the sender and any change to the queue do next. */
    private suspend fun saveAgain() {
        assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
        session.budgetQueue.persistCurrentBudgetReorderQueue()
    }

    private fun shown() =
        session.budgetQueue.budgetReorderQueue.moves
            .map { it.operationId }

    private suspend fun queued(database: TandemDatabase) = repository(database).readBudgetMutationQueue().items.map { it.operationId }

    private fun repository(database: TandemDatabase) = LocalBudgetRepository(database) { System.currentTimeMillis() }

    private fun move(
        operationId: String,
        budgetId: String,
    ) = QueuedBudgetReorder(
        budgetId = budgetId,
        scopeId = "group-everyday",
        kind = BudgetReorderKind.HIDE_CATEGORY,
        itemId = "category-groceries",
        targetId = null,
        desiredOrder = emptyList(),
        encryptionPassword = null,
        operationId = operationId,
    )

    private fun database(held: HeldStatement): TandemDatabase =
        Room
            .inMemoryDatabaseBuilder<TandemDatabase>()
            .setDriver(HoldingDriver(AndroidSQLiteDriver(), held))
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
}

/** Stops the first matching query, once, until released. */
private class HeldStatement {
    @Volatile
    private var sql: String? = null

    @Volatile
    var isHeld = false
        private set

    private val released = CountDownLatch(1)

    fun hold(part: String) {
        sql = part
    }

    fun release() = released.countDown()

    fun beforeStep(query: String) {
        val wanted = sql ?: return
        if (wanted !in query) return
        sql = null
        isHeld = true
        released.await(WAIT_MILLIS, TimeUnit.MILLISECONDS)
    }
}

private class HoldingDriver(
    private val driver: SQLiteDriver,
    private val held: HeldStatement,
) : SQLiteDriver by driver {
    override fun open(fileName: String): SQLiteConnection {
        val connection = driver.open(fileName)
        return object : SQLiteConnection by connection {
            override fun prepare(sql: String): SQLiteStatement = HoldingStatement(connection.prepare(sql), sql, held)
        }
    }
}

/** A query is named by its text and, for the queue's own row, the id it asks for. */
private class HoldingStatement(
    private val statement: SQLiteStatement,
    private var query: String,
    private val held: HeldStatement,
) : SQLiteStatement by statement {
    override fun bindText(
        index: Int,
        value: String,
    ) {
        query = "$query $value"
        statement.bindText(index, value)
    }

    override fun step(): Boolean {
        held.beforeStep(query)
        return statement.step()
    }
}

private const val MAIN_BUDGET = "household-2026"
private const val VAULT_BUDGET = "savings-2026"
private const val MAIN_EDIT = "hide-in-household"
private const val VAULT_EDIT = "hide-in-savings"
private const val NEW_EDIT = "hide-again-in-savings"
private const val METADATA_READ = "operationId = ? tandem-budget-mutation-metadata"
private const val CREATED_IDS_READ = "createdId"
private const val WAIT_MILLIS = 10_000L
private const val POLL_MILLIS = 5L
