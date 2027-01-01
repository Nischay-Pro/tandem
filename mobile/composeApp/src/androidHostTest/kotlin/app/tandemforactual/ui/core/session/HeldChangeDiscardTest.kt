package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.CopyEdit
import app.tandemforactual.api.client.createBudgetCategoryGroup
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_discard_saved_cannot_upload
import app.tandemforactual.ui.generated.resources.session_discard_saved_in_budget
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** "Discard change" never drops a change the device's copy saved, which the copy's next sync sends anyway. */
@RunWith(RobolectricTestRunner::class)
internal class HeldChangeDiscardTest : HeldChangeFixtures() {
    @Test
    fun aChangeTheCopySavedIsNotDiscardedAndIsSentOnce() =
        changes.forEach { change ->
            withBudget {
                cutOff(change)
                val write = saveWithoutUpload().single().operationId
                leaveUnsure()
                server.down = true
                session.conflicts.discardWrite(BUDGET, write, SEALED_COPY_PASSWORD)
                val message = session.transactionWriteMessage
                server.down = false
                startAgain()

                assertEquals(uiText(Res.string.session_discard_saved_in_budget), message, change.name)
                assertMadeOnce(change)
            }
        }

    @Test
    fun aGroupWithOneSavedChangeIsNotDiscarded() =
        withBudget {
            val group = tablet.createBudgetCategoryGroup(BUDGET, "Travel", false, SEALED_COPY_PASSWORD, "travel")
            session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
            val created = queueFlights(group)
            server.uploadsFail = true
            keepInCopy(created)
            assertCopy(CopyEdit.UNSENT, created)
            session.conflicts.discardWrite(BUDGET, created.single().operationId, SEALED_COPY_PASSWORD)
            server.uploadsFail = false
            startAgain()

            assertFlightsOnce()
        }

    @Test
    fun aSavedChangeTheCopyCantUploadIsDiscardedAfterDownloadingAgain() =
        listOf("file-has-reset", "file-has-new-key").forEach { refusal ->
            withBudget {
                cutOff(move)
                val write = saveWithoutUpload().single().operationId
                server.refusal = refusal
                session.conflicts.discardWrite(BUDGET, write, SEALED_COPY_PASSWORD)
                assertEquals(uiText(Res.string.session_discard_saved_cannot_upload), session.transactionWriteMessage, refusal)
                downloadAgain()
                server.refusal = null
                startAgain()
                session.conflicts.discardWrite(BUDGET, write, SEALED_COPY_PASSWORD)
                startAgain()

                assertEquals(listOf("discarded:discarded-by-user"), waiting(), refusal)
                assertEquals(move.before, seen(), refusal)
            }
        }

    @Test
    fun aChangeOfACopyThatCantBeOpenedCanStillBeDiscarded() =
        withBudget {
            cutOff(move)
            markSending()
            leaveUnsure()
            files.unreadable = true
            session.conflicts.discardWrite(BUDGET, repository().readPendingWrites(BUDGET).single().operationId, SEALED_COPY_PASSWORD)

            assertEquals(listOf("discarded:discarded-by-user"), waiting())
            assertEquals(move.before, seen())
        }
}
