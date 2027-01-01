package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.CopyEdit
import app.tandemforactual.api.client.DirectBudgetSyncRemote
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.budgetCopyEdit
import app.tandemforactual.api.client.retireBudget
import app.tandemforactual.api.client.signInWithPassword
import app.tandemforactual.api.client.withExclusiveSession
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.BudgetSyncCoordinator
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.storeHeldForReview
import app.tandemforactual.ui.core.session.budget.holdingAfter
import app.tandemforactual.ui.core.session.budget.holdingLostWithCopy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A change marked done that only the device's copy holds is still there for review once the copy is replaced. */
@RunWith(RobolectricTestRunner::class)
internal class HeldDoneChangeTest : HeldChangeFixtures() {
    @Test
    fun downloadingAnywayAndTryingAgainLeavesItForReview() = eachChange { change -> tryAgainAfterDownloadingAnyway(change) }

    @Test
    fun downloadingAnywayAnUnencryptedBudgetLeavesItForReview() =
        eachChange(encrypted = false) { change -> tryAgainAfterDownloadingAnyway(change) }

    @Test
    fun aRestartInsteadOfTryingAgainKeepsItForReview() =
        eachChange { change ->
            val writes = onlyInCopy(change)
            val done = writes.filter { isDone(it) }
            assertNull(downloadAgain())
            assertNotNull(downloadAnyway())
            server.syncFails = false
            startAgain()

            assertHeldOrSent(change, done)
        }

    @Test
    fun aResetInActualLeavesADoneChangeForReview() =
        eachChange { change ->
            val writes = onlyInCopy(change)
            val done = writes.filter { isDone(it) }
            server.refusal = "file-has-reset"
            assertNotNull(downloadAgain())
            server.refusal = null
            server.syncFails = false
            startAgain()

            assertHeldOrSent(change, done)
        }

    @Test
    fun aResetToANewIdKeepsTheOldCopyWithItsChangesForReview() = eachChange { change -> resetToANewId(change) }

    @Test
    fun aResetToANewIdKeepsAnUnencryptedCopyWithItsChangesForReview() = eachChange(encrypted = false) { change -> resetToANewId(change) }

    /** The new id never gets what the old copy holds, so the old budget stays listed until each row is dealt with. */
    private suspend fun Rig.resetToANewId(change: Change) {
        val writes = onlyInCopy(change)
        server.syncFails = false
        server.group = "budget-2"
        server.listed = listOf("budget-2")
        server.refusal = "file-has-reset"

        val kept = session.downloadBudgetAgainOrKeepChanges(BUDGET, newVaults(), SEALED_COPY_PASSWORD)
        assertEquals(writes.size, kept, change.name)
        session.stopWork()
        restart()
        unlock()
        session.loadBudgets()
        session.loadLocalRecords(BUDGET)

        assertTrue(session.loadCachedBudgets().any { it.budgetId == BUDGET }, change.name)
        val rows = repository().readPendingWrites(BUDGET)
        assertEquals(writes.map { it.operationId }.toSet(), rows.mapTo(mutableSetOf()) { it.operationId }, change.name)
        assertTrue(rows.none { it.status == "committed" }, change.name)
        assertEquals(writes.size, session.unsentChangeCount(BUDGET), change.name)
        assertNotNull(session.signOutBlocker(), change.name)

        rows.forEach { session.conflicts.discardWrite(BUDGET, it.operationId, SEALED_COPY_PASSWORD) }

        assertEquals(0, session.unsentChangeCount(BUDGET), "${change.name}: ${session.transactionWriteMessage}")
        // A discard can leave a sync running for a moment, which holds signing out up by itself.
        withTimeoutOrNull(WAIT_MILLIS) { while (session.signOutBlocker() != null) delay(100) }
        assertNull(session.signOutBlocker(), change.name)
    }

    /** As when a damaged copy is set aside and downloaded anew without "Download again". */
    @Test
    fun aCopyReplacedAnyOtherWayHoldsItForReviewAtTheNextSync() =
        eachChange { change ->
            val done = onlyInCopy(change).filter { isDone(it) }
            api.retireBudget(BUDGET)
            server.syncFails = false
            startAgain()

            assertHeldOrSent(change, done)
        }

    @Test
    fun aDamagedCopySetAsideHoldsADoneChangeForReview() = eachChange { change -> setAsideAsDamaged(change) }

    @Test
    fun aDamagedUnencryptedCopySetAsideHoldsADoneChangeForReview() = eachChange(encrypted = false) { change -> setAsideAsDamaged(change) }

    @Test
    fun aDamagedCopySetAsideSendsAWaitingChangeOnce() = eachChange { change -> setAsideWhileWaiting(change) }

    @Test
    fun aDamagedUnencryptedCopySetAsideSendsAWaitingChangeOnce() = eachChange(encrypted = false) { change -> setAsideWhileWaiting(change) }

    @Test
    fun aBackgroundSyncThatReplacesADamagedCopyHoldsADoneChange() =
        eachChange { change ->
            val done = onlyInCopy(change).filter { isDone(it) }
            session.stopWork()
            files.damaged = true
            server.syncFails = false
            syncInBackground()
            startAgain()

            assertEquals(1, files.setAsideAsDamaged, change.name)
            assertHeldOrSent(change, done)
        }

    @Test
    fun aSyncThatFailsPartwayStillHoldsADoneChange() =
        withBudget {
            val done = onlyInCopy(move)
            server.syncFails = false
            server.down = true
            queueExpense()
            server.down = false
            files.damaged = true
            session.stopWork()
            restart()
            unlock()
            // The fresh copy's refresh goes through and moves the time on, then the waiting entry can't go out.
            server.uploadsFail = true
            syncWhileUploadsFail()
            server.uploadsFail = false
            startAgain()

            assertEquals(1, files.setAsideAsDamaged)
            assertHeld(done, "after a sync that failed partway")
        }

    @Test
    fun aFailedSyncIsSeenRatherThanAFailureToHold() =
        runBlocking<Unit> {
            val failure = IOException("The sync failed")

            val seen = assertFailsWith<IOException> { holdingAfter({ error("Holding failed") }) { throw failure } }

            assertSame(failure, seen)
            assertFailsWith<IllegalStateException> { holdingAfter({ error("Holding failed") }) {} }
        }

    /** As the platforms' background sync does it, with its own client and no session. */
    private suspend fun Rig.syncInBackground() {
        val client = TandemApiClient(http = server.http, budgetFiles = files)
        client.signInWithPassword(FIRST_SERVER, "test", "Phone")
        val coordinator = BudgetSyncCoordinator(repository(), DirectBudgetSyncRemote(client), client.signedInErasures)
        repository().holdingLostWithCopy(client, BUDGET, SEALED_COPY_PASSWORD) {
            client.withExclusiveSession { coordinator.synchronize(BUDGET, SEALED_COPY_PASSWORD) }
        }
    }

    private suspend fun Rig.setAsideAsDamaged(change: Change) {
        val done = onlyInCopy(change).filter { isDone(it) }
        files.damaged = true
        server.syncFails = false
        startAgain()

        assertEquals(1, files.setAsideAsDamaged, change.name)
        assertHeldOrSent(change, done)
    }

    private suspend fun Rig.setAsideWhileWaiting(change: Change) {
        cutOff(change)
        files.damaged = true
        startAgain()

        assertEquals(1, files.setAsideAsDamaged, change.name)
        assertMadeOnce(change)
    }

    @Test
    fun downloadingAgainBeforeANewCopyHasSyncedKeepsItForReview() =
        eachChange { change ->
            val done = onlyInCopy(change).filter { isDone(it) }
            api.retireBudget(BUDGET)
            server.syncFails = false
            assertNotNull(downloadAgain())
            startAgain()

            assertHeldOrSent(change, done)
        }

    @Test
    fun aDownloadStoppedBeforeTheCopyWentHoldsItOnce() =
        withBudget(encrypted = false) {
            val writes = onlyInCopy(amount)
            repository().storeHeldForReview(session.editsToReplay(BUDGET, SEALED_COPY_PASSWORD))
            assertNull(downloadAgain())
            assertNotNull(downloadAnyway())
            server.syncFails = false
            startAgain()

            assertHeld(writes, "after a stopped download")
        }

    private suspend fun Rig.tryAgainAfterDownloadingAnyway(change: Change) {
        val writes = onlyInCopy(change)
        val done = writes.filter { isDone(it) }
        assertNull(downloadAgain())
        assertEquals(BUDGET, session.stoppedDownload)
        assertNotNull(downloadAnyway())
        unlock()
        if (done.isNotEmpty()) assertHeld(done, "after downloading anyway")
        // The fresh copy's first sync fails, so the budget opens only partly.
        assertNull(session.synchronize(BUDGET, SEALED_COPY_PASSWORD))
        assertCopy(CopyEdit.UNKNOWN, writes)
        server.syncFails = false
        assertNotNull(session.synchronize(BUDGET, SEALED_COPY_PASSWORD))
        session.loadLocalRecords(BUDGET)

        assertHeldOrSent(change, done)
    }

    /** A change marked done is held for review; an entry still waiting just goes to the new copy. */
    private suspend fun Rig.assertHeldOrSent(
        change: Change,
        done: List<OutboxOperationEntity>,
    ) {
        if (done.isEmpty()) {
            startAgain()
            sendAgain(repository().readPendingWrites(BUDGET).filter { it.status == "uncertain" })
        } else {
            assertHeld(done, "once the new copy synced")
            assertEquals(change.before, seen(), change.name)
            sendAgain(done)
        }
        assertMadeOnce(change)
    }

    private suspend fun Rig.isDone(write: OutboxOperationEntity) = repository().findWrite(write.operationId)?.status == "committed"

    /**
     * The copy saves it and its upload fails, then every sync does. The app marks a budget change or a schedule post
     * done all the same, while an entry stays queued until a sync confirms it.
     */
    private suspend fun Rig.onlyInCopy(change: Change): List<OutboxOperationEntity> {
        cutOff(change)
        val writes = repository().readPendingWrites(BUDGET)
        server.uploadsFail = true
        sendUntil(writes, locked = false) { statuses ->
            statuses.indices.all { statuses[it] == "committed" || isSavedEntry(writes[it]) } &&
                repository().readPendingWrites(BUDGET).none { it.status == "sending" }
        }
        server.uploadsFail = false
        server.syncFails = true
        assertCopy(CopyEdit.UNSENT, writes)
        return writes
    }

    private suspend fun Rig.isSavedEntry(write: OutboxOperationEntity): Boolean {
        val stored = repository().findWrite(write.operationId) ?: return false
        return stored.recordType == "transaction" &&
            stored.attemptCount > 0 &&
            api.budgetCopyEdit(BUDGET, stored.operationId, SEALED_COPY_PASSWORD, stored.updatedAtEpochMs) == CopyEdit.UNSENT
    }

    /** One review row each, and nothing else shown as waiting. */
    private suspend fun Rig.assertHeld(
        writes: List<OutboxOperationEntity>,
        step: String,
    ) {
        val named =
            "$step: " + writes.joinToString { "${it.recordType} ${it.action}" } + " rows " +
                writes.map { repository().findWrite(it.operationId)?.status }
        val held = writes.map { it.operationId to "uncertain" }
        assertEquals(held, repository().readPendingWrites(BUDGET).map { it.operationId to it.status }, named)
        session.loadLocalRecords(BUDGET)
        assertEquals(held, session.pendingWrites.map { it.operationId to it.status }, "listed $named")
    }

    /** What the review row's buttons do, for each kind of change. */
    private suspend fun Rig.sendAgain(writes: List<OutboxOperationEntity>) {
        writes.forEach { write ->
            when (write.recordType) {
                "transaction" -> {
                    session.conflicts.retryUncertainWrite(BUDGET, write.operationId, SEALED_COPY_PASSWORD)
                }

                "schedule-action" -> {
                    session.schedules.retryScheduleActionStatus(write.operationId)
                    sendUntil(listOf(write), locked = false) { statuses -> statuses.all { it == "committed" } }
                }

                else -> {
                    askAgainWhereUnsure()
                }
            }
        }
    }

    private fun eachChange(
        encrypted: Boolean = true,
        run: suspend Rig.(Change) -> Unit,
    ) {
        changes.forEach { change -> withBudget(encrypted) { run(change) } }
        withBudget(encrypted) {
            val payee = transferPayee()
            val held = Seen(savingsAccounts = 1)
            run(Change("transfer", held, held.copy(expenses = 1)) { queueTransfer(payee) })
        }
    }
}
