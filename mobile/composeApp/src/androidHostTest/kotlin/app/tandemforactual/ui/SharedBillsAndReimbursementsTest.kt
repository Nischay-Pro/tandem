package app.tandemforactual.ui

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.Reimbursement
import app.tandemforactual.data.planning.TaggedPayment
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.PendingBillTags
import app.tandemforactual.ui.core.ui.reimbursementOwed
import app.tandemforactual.ui.feature.reimbursements.markReimbursementReceived
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SharedBillsAndReimbursementsTest {
    @Test
    fun taggingTheSamePaymentTwiceCountsItOnce() {
        PendingBillTags.added.clear()
        PendingBillTags.tagged(TaggedPayment("p1", "2026-11-03", 4_000, "#plan #alex"))
        PendingBillTags.tagged(TaggedPayment("p1", "2026-11-03", 4_000, "#plan #sam"))
        PendingBillTags.tagged(TaggedPayment("p2", "2026-11-04", 4_000, "#plan #alex"))
        assertEquals(listOf("#plan #sam", "#plan #alex"), PendingBillTags.added.map { it.notes })
        PendingBillTags.added.clear()
    }

    @Test
    fun aReimbursementNeedsAnAmountThatParses() {
        assertEquals(1_250L, reimbursementOwed(-1_250))
        assertEquals(1_250L, reimbursementOwed(1_250))
        assertNull(reimbursementOwed(null))
        assertNull(reimbursementOwed(0))
    }

    @Test
    fun markingAReimbursementReceivedCanBeUndoneAndIsBlockedWhenReadOnly(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), database, { 100L })
                val store = session.planning.planningStore("b1")!!
                val state = AppState().apply { selectedBudgetId = "b1" }
                val pending = Reimbursement("t1", 1_250, "Sam", "Dinner", "2026-11-01")
                store.save(pending)

                state.readOnlyMode = true
                assertFalse(session.markReimbursementReceived(state, pending, "2026-11-20", "Dinner marked as paid back"))
                assertNull(session.transactions.undoNotice)
                assertEquals(listOf(pending), store.reimbursements().first())

                state.readOnlyMode = false
                assertTrue(session.markReimbursementReceived(state, pending, "2026-11-20", "Dinner marked as paid back"))
                assertEquals(listOf("2026-11-20"), store.reimbursements().first().map { it.receivedOn })
                val notice = session.transactions.undoNotice!!
                assertEquals("Dinner marked as paid back", notice.message)
                notice.undo!!.invoke()
                assertEquals(listOf(pending), store.reimbursements().first())
            } finally {
                database.close()
            }
        }
}
