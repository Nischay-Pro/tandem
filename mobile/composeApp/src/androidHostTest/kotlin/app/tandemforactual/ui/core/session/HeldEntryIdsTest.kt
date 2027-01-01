package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.CopyEdit
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.session.transactions.updateTransaction
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** An entry the server takes long after the device gave up on sending it. */
@RunWith(RobolectricTestRunner::class)
internal class HeldEntryIdsTest : HeldChangeFixtures() {
    @Test
    fun aTransferTakenAfterDownloadingAgainStaysOne() = takenLate(transfer = true, downloaded = true)

    @Test
    fun aSplitTakenAfterDownloadingAgainStaysOne() = takenLate(transfer = false, downloaded = true)

    @Test
    fun aTransferTakenAfterARestartStaysOne() = takenLate(transfer = true, downloaded = false)

    @Test
    fun aSplitTakenAfterARestartStaysOne() = takenLate(transfer = false, downloaded = false)

    @Test
    fun anEditMadeBeforeTheServerTakesTheEntryWins() = takenLate(transfer = true, downloaded = true, edited = true)

    private fun takenLate(
        transfer: Boolean,
        downloaded: Boolean,
        edited: Boolean = false,
    ) = withBudget {
        val payee = if (transfer) transferPayee() else null
        server.down = true
        if (payee == null) queueSplit() else queueTransfer(payee)
        server.down = false
        val writes: List<OutboxOperationEntity> = markSending()
        server.holdsUploads = true
        keepInCopy(writes)
        server.holdsUploads = false
        assertCopy(CopyEdit.UNSENT, writes)
        if (downloaded) {
            server.syncFails = true
            assertNotNull(downloadAgain() ?: downloadAnyway())
            server.syncFails = false
        }
        startAgain()
        sendUntil(writes, locked = false) { statuses -> statuses.all { it == "committed" } }
        if (edited) editAmount()
        server.deliverLate()

        val amount = if (edited) EDITED else EXPENSE
        val once = if (transfer) "amounts=[$amount, ${-amount}] food=0 rent=0" else SPLIT
        assertEquals(once, entries())
    }

    private suspend fun Rig.editAmount() {
        val entry = repository().findRecords(BUDGET, "transaction").single { it.amountMinor == EXPENSE }.recordId
        assertTrue(session.transactions.updateTransaction(BUDGET, entry, "8.88", "", EXPENSE, "Spending"))
        val edit = repository().readPendingWrites(BUDGET)
        sendUntil(edit, locked = false) { statuses -> statuses.all { it == "committed" } }
    }

    private companion object {
        const val EDITED = -888L
        const val SPLIT = "amounts=[$EXPENSE, $FOOD_PART, $RENT_PART] food=$FOOD_PART rent=$RENT_PART"
    }
}
