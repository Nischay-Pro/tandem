package app.tandemforactual.data.store

import androidx.sqlite.SQLiteException
import dev.whyoleg.cryptography.CryptographyException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

class SyncStepsTest : BudgetSyncCoordinatorFixtures() {
    @Test
    fun eachKnownFailureComesBackAsTheResult() =
        runBlocking {
            val failures =
                listOf(
                    BudgetSyncRemoteException("remote-error"),
                    BudgetSyncTransportException(IllegalStateException("offline")),
                    BudgetSyncProtocolException("bad page"),
                    SQLiteException("disk I/O error"),
                    PlatformSecurityException("bad tag"),
                    CryptographyException("no provider"),
                    IllegalStateException("state"),
                    IllegalArgumentException("argument"),
                    UnsupportedOperationException("unsupported"),
                    NoSuchElementException("missing"),
                    ClassCastException("cast"),
                    ArithmeticException("overflow"),
                )
            failures.forEach { failure ->
                assertSame(failure, syncStep<Unit> { throw failure }.exceptionOrNull())
            }
            assertEquals(7, syncStep { 7 }.getOrThrow())
        }

    @Test
    fun cancellationAndUnknownFailuresPassThrough() =
        runBlocking {
            assertFailsWith<CancellationException> { syncStep<Unit> { throw CancellationException("stopped") } }
            assertFailsWith<IndexOutOfBoundsException> { syncStep<Unit> { throw IndexOutOfBoundsException("bug") } }
            Unit
        }

    @Test
    fun anUnfinishedSyncIsMarkedFailedWhateverStoppedIt() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = emptyList()))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                remote.snapshotHandler = { _, _ -> throw IndexOutOfBoundsException("bug") }

                assertFailsWith<IndexOutOfBoundsException> { coordinator.synchronize(BUDGET, sendQueuedWrites = false) }

                assertEquals("sync-request-failed", repository.readSyncState(BUDGET)?.lastErrorCode)
            } finally {
                database.close()
            }
        }

    @Test
    fun aTransportFailureReachesTheCallerAsTheRemotesOwnError() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = emptyList()))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                val offline = IllegalStateException("offline")
                remote.snapshotHandler = { _, _ -> throw BudgetSyncTransportException(offline) }

                val thrown = assertFailsWith<IllegalStateException> { coordinator.synchronize(BUDGET, sendQueuedWrites = false) }

                assertSame(offline, thrown)
                assertEquals("sync-request-failed", repository.readSyncState(BUDGET)?.lastErrorCode)
            } finally {
                database.close()
            }
        }
}
