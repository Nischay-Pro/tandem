package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.budgetWrites
import app.tandemforactual.ui.core.FILE_HAS_RESET_ERROR_CODE
import app.tandemforactual.ui.core.VAULTS_WITH_UNSENT_EDITS_KEY
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.saveFileImportFlip
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BudgetCopyStateTest {
    private val database: TandemDatabase = newDatabase()
    private val shown = listOf(BudgetCatalogItem("budget-1", "Household", false), BudgetCatalogItem("budget-2", "Travel", false))

    @Test
    fun aSyncedCopyIsDownloadedAndAnotherBudgetIsnt() =
        runBlocking {
            val states = states(session(withPendingWrite = false)) { it["budget-1"]?.downloaded == true }

            assertEquals(BudgetCopyState(downloaded = true, lastSyncedAtEpochMs = 1_000L), states["budget-1"])
            assertEquals(BudgetCopyState(downloaded = false), states["budget-2"])
        }

    @Test
    fun anUnsentEditCountsAsWaiting() =
        runBlocking {
            val states = states(session(withPendingWrite = true)) { it["budget-1"]?.hasUnsent == true }

            assertEquals(1, states["budget-1"]?.waiting)
            assertEquals(false, states["budget-1"]?.needsReview)
        }

    @Test
    fun unsentEditsOfABudgetTheServerReplacedNeedReview() =
        runBlocking {
            val session = session(withPendingWrite = true)
            session.replacedBudgets.report("budget-1", FILE_HAS_RESET_ERROR_CODE)

            assertEquals(true, states(session) { true }["budget-1"]?.needsReview)
        }

    @Test
    fun aLockedCopySaysSoUnlessItsVaultIsKnownToHoldChanges() =
        runBlocking {
            val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
            val savings = listOf(BudgetCatalogItem("savings", "Savings", true))

            val quiet = session.observeBudgetCopies(savings, LockedVault).first()["savings"]
            assertEquals(BudgetCopyState(downloaded = true, locked = true), quiet)

            AppPreferencesStore(database).putValue(VAULTS_WITH_UNSENT_EDITS_KEY, "savings")
            val waiting = session.observeBudgetCopies(savings, LockedVault).first()["savings"]
            assertEquals(BudgetCopyState(downloaded = true, locked = true, waitingUncounted = true), waiting)
        }

    @Test
    fun aCopyWithChangesOnlyInItHasNoLineYetAndNeverSaysItsSynced() =
        runBlocking {
            val session = session(withPendingWrite = false, files = ChangedCopy())
            val repository = LocalBudgetRepository(database) { 1_000L }
            var first = true

            val seen =
                withTimeout(5_000) {
                    session
                        .observeBudgetCopies(shown, vault = null)
                        .onEach {
                            if (first) repository.enqueueSeedWrite()
                            first = false
                        }.transformWhile { copies ->
                            emit(copies)
                            (copies["budget-1"]?.waiting ?: 0) == 0
                        }.toList()
                }

            assertFalse("budget-1" in seen.first())
            assertEquals(BudgetCopyState(downloaded = false), seen.first()["budget-2"])
            assertEquals(1, seen.count { "budget-1" in it })
        }

    @Test
    fun theOpenBudgetKnowsWhatOnlyItsCopyHolds() =
        runBlocking {
            val copy = ChangedCopy(apart = true)
            val session = session(withPendingWrite = false, files = copy)

            session.refreshUnsentInCopy("budget-1")
            assertEquals(2, session.waitingEditCount("budget-1"))

            copy.changes = 0
            session.refreshUnsentInCopy("budget-1")
            assertEquals(0, session.waitingEditCount("budget-1"))
        }

    @Test
    fun theListCountsAnEditTheCopyAppliedOnceWithTheCopysChanges() =
        runBlocking {
            val session = session(withPendingWrite = true, files = ChangedCopy(apart = true, applied = setOf("edit-1")))

            val states = states(session) { it["budget-1"]?.waiting == 2 }

            assertEquals(2, states["budget-1"]?.waiting)
        }

    @Test
    fun queuedEditsAreAddedToWhatOnlyTheCopyHoldsOnEveryScreen() = assertCountedEverywhere(applied = emptySet(), expected = 5)

    @Test
    fun aQueuedEditTheCopyAlreadyHoldsIsCountedOnceOnEveryScreen() = assertCountedEverywhere(applied = setOf("edit-1"), expected = 4)

    /** Two queued edits beside three changes in the copy, in the chooser, the Sync Center and the opened budget. */
    private fun assertCountedEverywhere(
        applied: Set<String>,
        expected: Int,
    ) = runBlocking {
        val session = session(withPendingWrite = true, files = ChangedCopy(changes = 3, apart = true, applied = applied))
        database.outboxDao().put(pendingTransactionWrite())
        session.budgets = shown

        assertEquals(expected, states(session) { it["budget-1"]?.waiting == expected }["budget-1"]?.waiting)
        assertEquals(expected, session.budgetSyncOverview("budget-2").first().waiting)

        session.pendingWrites = LocalBudgetRepository(database) { 1_000L }.budgetWrites("budget-1")
        session.refreshUnsentInCopy("budget-1")
        assertEquals(expected, session.waitingEditCount("budget-1"))
    }

    @Test
    fun aCopyThatNeverConfirmedASyncCountsItsOwnChanges() =
        runBlocking {
            val session = session(withPendingWrite = false, files = ChangedCopy(exact = false, apart = true))

            session.refreshUnsentInCopy("budget-1")

            assertEquals(2, session.waitingEditCount("budget-1"))
            assertEquals(2, states(session) { it["budget-1"]?.waiting == 2 }["budget-1"]?.waiting)
        }

    @Test
    fun theSyncCenterListsItsRowsBeforeCountingAndOpensOnlyCopiesItShowsCountsFor() =
        runBlocking {
            val copy = ChangedCopy(apart = true)
            val session = session(withPendingWrite = false, files = copy)
            session.budgets = shown + BudgetCatalogItem("savings", "Savings", true)
            val seen = mutableListOf<List<BudgetSyncOverview>>()

            val rows = session.budgetSyncOverview("budget-3") { seen += it }

            assertEquals(listOf("budget-1", "budget-2", "savings"), seen.first().map { it.budgetId })
            assertEquals(0, seen.first().first().waiting)
            assertFalse(seen.first().first().counted)
            assertEquals(2, rows.first().waiting)
            assertTrue(rows.first().counted)
            assertTrue(rows.last().locked)
            assertNull(rows.last().lastSyncedAtEpochMs)
            assertEquals(listOf("budget-1"), copy.opened)
        }

    @Test
    fun aCopyReplacedUnderItsReadIsReadAgain() =
        runBlocking {
            val copy = ChangedCopy()
            var failures = 1
            val files =
                object : ActualBudgetFiles by copy {
                    override fun open(budgetId: String) = if (failures-- > 0) error("The copy was replaced") else copy.open(budgetId)
                }
            val session = session(withPendingWrite = false, files = files)
            session.budgetQueue.restoreBudgetReorderQueue()

            session.refreshUnsentInCopy("budget-1")

            assertEquals(UnsentRead.DONE, session.unsentRead("budget-1"))
        }

    @Test
    fun theOpenBudgetsRowIsNotCountedBeforeItsQueueIsRead() =
        runBlocking {
            val session = session(withPendingWrite = false, files = ChangedCopy(changes = 0, apart = true))
            session.budgets = shown

            assertFalse(session.budgetSyncOverview("budget-1").first { it.open }.counted)
        }

    @Test
    fun anImportSettingSavedToTheCopyIsCountedAtOnce() =
        runBlocking {
            val session = session(withPendingWrite = false, files = ChangedCopy(apart = true))

            session.budgetEdits.saveFileImportFlip("budget-1", "checking", "csv", flip = true, encryptionPassword = null)

            assertEquals(2, session.unsentInCopy["budget-1"])
        }

    @Test
    fun aBankSyncThatFailsLeavesTheCopyCounted() =
        runBlocking {
            val session = session(withPendingWrite = false, files = ChangedCopy(apart = true))

            assertFalse(session.banking.runBankSync("budget-1", null))

            assertEquals(2, session.unsentInCopy["budget-1"])
        }

    @Test
    fun aLockedCopyIsReadFromTheVaultOnce() =
        runBlocking {
            val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
            val vault = CountingVault()

            session.observeBudgetCopies(listOf(BudgetCatalogItem("savings", "Savings", true)), vault).first()

            assertEquals(1, vault.reads)
        }

    private class CountingVault : EncryptedBudgetVault by LockedVault {
        var reads = 0

        override fun hasStore(budgetId: String): Boolean {
            reads++
            return true
        }
    }

    /** Holds a copy of every budget and opens none. */
    private object LockedVault : EncryptedBudgetVault {
        override fun hasStore(budgetId: String) = true

        override suspend fun open(
            budgetId: String,
            password: String,
        ): TandemDatabase? = null

        override suspend fun create(
            budgetId: String,
            password: String,
        ): PendingEncryptedBudget = error("not used")

        override fun delete(budgetId: String) = Unit

        override fun deleteAll() = Unit
    }

    private suspend fun states(
        session: TandemMobileSession,
        until: (Map<String, BudgetCopyState>) -> Boolean,
    ) = withTimeout(5_000) { session.observeBudgetCopies(shown, vault = null).first(until) }

    private suspend fun session(
        withPendingWrite: Boolean,
        files: ActualBudgetFiles? = null,
    ): TandemMobileSession {
        val repository = LocalBudgetRepository(database) { 1_000L }
        seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite, saveOwner = false)
        return TandemMobileSession(TandemApiClient(budgetFiles = files), database, { 1_000L })
    }
}
