package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.CopyEdit
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_api_invalid_device_credential
import app.tandemforactual.ui.generated.resources.session_discard_saved_cannot_upload
import app.tandemforactual.ui.generated.resources.session_discard_saved_in_budget
import app.tandemforactual.ui.generated.resources.session_discard_saved_signed_out
import io.ktor.http.HttpStatusCode
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What a saved change says and does while the server won't take it, and what "Download anyway" leaves behind. */
@RunWith(RobolectricTestRunner::class)
internal class HeldChangeFailureTest : HeldChangeFixtures() {
    private class Answer(
        val name: String,
        val refusal: String? = null,
        val status: HttpStatusCode = HttpStatusCode.BadRequest,
        val disagrees: Boolean = false,
    )

    @Test
    fun aCopyThatCanNeverUploadSaysToDownloadAgainAndIsReplaced() =
        listOf(
            Answer("reset", "file-has-reset"),
            Answer("new key", "file-has-new-key"),
            Answer("needs upload", "file-needs-upload"),
            Answer("gone", "file-not-found"),
            Answer("out of sync", disagrees = true),
        ).forEach { answer ->
            withBudget {
                cutOff(move)
                val write = saveWithoutUpload().single().operationId
                answer(answer)
                session.conflicts.discardWrite(BUDGET, write, SEALED_COPY_PASSWORD)

                assertEquals(uiText(Res.string.session_discard_saved_cannot_upload), session.transactionWriteMessage, answer.name)
                assertNotNull(downloadAgain(), answer.name)
                assertNull(session.stoppedDownload, answer.name)
            }
        }

    @Test
    fun aFailureThatCanPassKeepsTheCopyAndSaysTheChangeWillBeUploaded() {
        val later = uiText(Res.string.session_discard_saved_in_budget)
        val reason = uiText(Res.string.session_api_invalid_device_credential)
        val signedOut = uiText(Res.string.session_discard_saved_signed_out, reason)
        keeps(Answer("signed out", "unauthorized", HttpStatusCode.Unauthorized), signedOut)
        keeps(Answer("busy", "", HttpStatusCode.TooManyRequests), later)
        keeps(Answer("sign-in page", "<html><body>Sign in to this network</body></html>", HttpStatusCode.OK), later)
        keeps(Answer("unavailable", "", HttpStatusCode.ServiceUnavailable), later)
        keeps(Answer("unknown", "something-new"), later)
    }

    private fun keeps(
        answer: Answer,
        said: UiText,
    ) = withBudget {
        cutOff(move)
        val write = saveWithoutUpload().single().operationId
        answer(answer)
        session.conflicts.discardWrite(BUDGET, write, SEALED_COPY_PASSWORD)

        assertEquals(said, session.transactionWriteMessage, answer.name)
        assertNull(downloadAgain(), answer.name)
        assertEquals(BUDGET, session.stoppedDownload, answer.name)
        answer(Answer("working"))
        downloadAgain()
        startAgain()
        assertMadeOnce(move)
    }

    private fun Rig.answer(answer: Answer) {
        server.refusal = answer.refusal
        server.refusalStatus = answer.status
        server.disagrees = answer.disagrees
    }

    @Test
    fun aServerThatIsDownBehindItsProxyIsNeverOfferedAFreshCopy() =
        withBudget {
            cutOff(move)
            saveWithoutUpload()
            server.syncFails = true
            assertNull(downloadAgain())
            assertEquals(BUDGET, session.stoppedDownload)
            server.gateway = true
            assertNull(downloadAnyway())
            assertNull(session.stoppedDownload)
            assertNull(downloadAgain())
            assertNull(session.stoppedDownload)
            server.gateway = false
            server.syncFails = false
            downloadAgain()
            startAgain()

            assertMadeOnce(move)
        }

    @Test
    fun aTransferActualAlreadyHasStaysOneAfterDownloadingAnyway() =
        withBudget {
            val payee = transferPayee()
            server.down = true
            queueTransfer(payee)
            server.down = false
            sentAgainAfterDownloadingAnyway("amounts=[$EXPENSE, ${-EXPENSE}] food=0 rent=0")
        }

    @Test
    fun aSplitActualAlreadyHasStaysOneAfterDownloadingAnyway() =
        withBudget {
            server.down = true
            queueSplit()
            server.down = false
            sentAgainAfterDownloadingAnyway("amounts=[$EXPENSE, $FOOD_PART, $RENT_PART] food=$FOOD_PART rent=$RENT_PART")
        }

    /** The server takes the entry and its answer is lost, so the fresh copy's next syncs send it again. */
    private suspend fun Rig.sentAgainAfterDownloadingAnyway(once: String) {
        val writes: List<OutboxOperationEntity> = markSending()
        server.answersLost = true
        keepInCopy(writes)
        server.answersLost = false
        assertCopy(CopyEdit.UNSENT, writes)
        assertEquals(once, entries())
        val arrived = server.received().size
        server.syncFails = true
        assertNull(downloadAgain())
        downloadAnyway()
        server.syncFails = false
        startAgain()
        sendUntil(writes, locked = false) { statuses -> statuses.all { it == "committed" } }

        assertEquals(emptyList(), repository().readPendingWrites(BUDGET).map { it.status })
        assertEquals(once, entries())
        // The fresh copy finds the entry by its id, so sending it again writes nothing.
        assertEquals(arrived, server.received().size)
    }
}
