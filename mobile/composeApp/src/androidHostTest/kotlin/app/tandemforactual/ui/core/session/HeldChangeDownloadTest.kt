package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.CopyEdit
import app.tandemforactual.api.client.budgetCopyReachedActual
import app.tandemforactual.api.client.createBudgetCategoryGroup
import app.tandemforactual.api.client.setBudgetCategoryAmount
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_discard_saved_in_budget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A change the device's copy saved reaches Actual exactly once, whatever "Download again" finds. */
@RunWith(RobolectricTestRunner::class)
internal class HeldChangeDownloadTest : HeldChangeFixtures() {
    @Test
    fun aChangeThatNeverArrivedIsSentOnceAndSettled() =
        eachChange { change ->
            cutOff(change)
            saveWithoutUpload()
            assertEquals(change.before, seen(), change.name)
            downloadAgain()
            startAgain()
        }

    @Test
    fun aChangeWhoseAnswerWasLostIsNotSentAgain() =
        eachChange { change ->
            cutOff(change)
            val writes = markSending()
            server.answersLost = true
            keepInCopy(writes)
            server.answersLost = false
            assertCopy(CopyEdit.UNSENT, writes)
            assertEquals(change.after, seen(), change.name)
            leaveUnsure()
            downloadAgain()
            startAgain()
            askAgainWhereUnsure()
        }

    @Test
    fun anUploadedChangeNotYetSettledSurvivesAResetInActual() =
        eachChange { change ->
            cutOff(change)
            val writes = saveWithoutUpload()
            api.budgetCopyReachedActual(BUDGET, SEALED_COPY_PASSWORD)
            assertCopy(CopyEdit.CONFIRMED, writes)
            server.refusal = "file-has-reset"
            downloadAgain()
            server.refusal = null
            startAgain()
        }

    @Test
    fun aRestartWhileUploadsFailKeepsTheChangeForTheCopyToSend() =
        eachChange { change ->
            cutOff(change)
            val writes = markSending()
            server.uploadsFail = true
            keepInCopy(writes)
            assertCopy(CopyEdit.UNSENT, writes)
            session.stopWork()
            restart()
            unlock()
            syncWhileUploadsFail()
            session.stopWork()
            server.uploadsFail = false
            startAgain()
        }

    /** A start that couldn't ask the copy left the change unknown, uploads kept failing, then "Download again" sent it. */
    @Test
    fun aChangeLeftUnknownByAStartIsSentOnceByDownloadingAgain() =
        eachChange { change ->
            cutOff(change)
            val writes = markSending()
            server.uploadsFail = true
            keepInCopy(writes)
            assertCopy(CopyEdit.UNSENT, writes)
            session.stopWork()
            leaveUnsure()
            if (change == move) assertEquals(listOf("uncertain:process-restarted-during-send"), waiting())
            restart()
            unlock()
            syncWhileUploadsFail()
            session.stopWork()
            server.uploadsFail = false
            downloadAgain()
            startAgain()
            askAgainWhereUnsure()
        }

    @Test
    fun withoutAnAnswerFromTheServerNothingIsReplaced() =
        withBudget {
            cutOff(move)
            saveWithoutUpload()
            server.down = true
            assertNull(downloadAgain())
            assertNull(session.stoppedDownload)
            server.down = false
            downloadAgain()
            startAgain()

            assertMadeOnce(move)
        }

    @Test
    fun aResetInActualLeavesAnUnsentChangeForReview() =
        withBudget {
            cutOff(move)
            saveWithoutUpload()
            server.refusal = "file-has-reset"
            downloadAgain()
            server.refusal = null
            assertEquals(move.before, seen(), "uploaded by the download")
            startAgain()

            assertEquals(listOf("uncertain"), repository().readPendingWrites(BUDGET).map { it.status })
            assertEquals(move.before, seen())
        }

    @Test
    fun aServerThatOnlyCantSyncOffersToDownloadAnywayAndTheChangeCanStillBeSent() =
        withBudget {
            cutOff(move)
            saveWithoutUpload()
            server.syncFails = true
            assertNull(downloadAgain())
            assertEquals(BUDGET, session.stoppedDownload)
            downloadAnyway()
            // The fresh copy opens while syncing still fails, and the change waits through it.
            session.stopWork()
            restart()
            unlock()
            syncWhileUploadsFail()
            assertEquals(listOf("uncertain"), repository().readPendingWrites(BUDGET).map { it.status })
            session.stopWork()
            server.syncFails = false
            startAgain()
            assertEquals(listOf("uncertain"), repository().readPendingWrites(BUDGET).map { it.status })
            assertEquals(move.before, seen())
            askAgainWhereUnsure()

            assertMadeOnce(move)
        }

    /** The sender commits a cut-off change that only the copy has, leaving no waiting row to stop a download for. */
    @Test
    fun aChangeOnlyTheCopyHasStopsADownloadAndIsCounted() =
        withBudget {
            cutOff(move)
            val writes = markSending()
            server.uploadsFail = true
            keepInCopy(writes)
            session.stopWork()
            restart()
            unlock()
            // The refresh the send asks for fails too; stopping in the middle of it would leave another row behind.
            sendUntil(writes, locked = false) { statuses ->
                val followUps = repository().readPendingWrites(BUDGET).map { "${it.status}:${it.lastErrorCode}" }
                statuses.all { it == "committed" } && followUps == listOf("queued:refresh-unavailable")
            }
            session.stopWork()

            // One move, which counts twice when its two figures were written in different milliseconds.
            val counted = checkNotNull(session.copyOnlyChanges(BUDGET, SEALED_COPY_PASSWORD))
            assertTrue(counted.exact && counted.count in 1..2, "$counted")
            assertNull(downloadAgain())
            server.uploadsFail = false
            downloadAgain()
            startAgain()

            assertMadeOnce(move)
        }

    @Test
    fun aTransferCutOffAndDownloadedAgainHasTwoSidesOnly() =
        withBudget {
            val payee = transferPayee()
            server.down = true
            queueTransfer(payee)
            server.down = false
            saveWithoutUpload()
            downloadAgain()
            startAgain()

            val sides = elsewhere().filter { it.recordType == "transaction" }.mapNotNull { it.amountMinor }.filter { it != 0L }
            assertEquals(listOf(EXPENSE, -EXPENSE), sides.sorted())
            assertEquals(emptyList(), waiting())
        }

    /** A download that stops has already settled the entry Actual has, which must not then show twice. */
    @Test
    fun anEntryActualHasShowsOnceAfterADownloadThatStopped() =
        withBudget {
            cutOff(expense)
            val writes = saveWithoutUpload()
            api.budgetCopyReachedActual(BUDGET, SEALED_COPY_PASSWORD)
            assertCopy(CopyEdit.CONFIRMED, writes)
            server.uploadsFail = true
            api.setBudgetCategoryAmount(BUDGET, food, month, ASSIGNED, SEALED_COPY_PASSWORD, "assigned")
            assertNull(downloadAgain())
            server.uploadsFail = false
            session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
            session.loadLocalRecords(BUDGET)

            assertEquals(1, repository().findRecords(BUDGET, "transaction").count { it.amountMinor == EXPENSE })
            assertEquals(emptyList(), waiting())
        }

    /** Before unlocking there is nothing to discard from, and after it the copy refuses. */
    @Test
    fun aCutOffChangeOfALockedBudgetIsSentOnce() =
        withBudget {
            cutOff(move)
            val write = saveWithoutUpload().single().operationId
            session.stopWork()
            server.down = true
            restart()
            session.conflicts.discardWrite(BUDGET, write, null)
            unlock()
            session.conflicts.discardWrite(BUDGET, write, SEALED_COPY_PASSWORD)
            assertEquals(uiText(Res.string.session_discard_saved_in_budget), session.transactionWriteMessage)
            server.down = false
            startAgain()

            assertMadeOnce(move)
        }

    @Test
    fun aChangeThatNeedsAnUploadedOneGetsItsActualId() =
        withBudget {
            val group = tablet.createBudgetCategoryGroup(BUDGET, "Travel", false, SEALED_COPY_PASSWORD, "travel")
            session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
            val created = queueFlights(group)
            server.uploadsFail = true
            keepInCopy(created)
            server.uploadsFail = false
            assertCopy(CopyEdit.UNSENT, created)
            downloadAgain()
            startAgain()

            assertFlightsOnce()
        }

    private fun eachChange(run: suspend Rig.(Change) -> Unit) =
        changes.forEach { change ->
            withBudget {
                run(change)
                assertMadeOnce(change)
            }
        }
}
