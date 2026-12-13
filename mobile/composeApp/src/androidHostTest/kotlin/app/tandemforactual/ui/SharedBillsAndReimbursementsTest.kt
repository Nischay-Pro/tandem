package app.tandemforactual.ui

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.Reimbursement
import app.tandemforactual.data.planning.TaggedPayment
import app.tandemforactual.data.planning.reimbursements
import app.tandemforactual.data.planning.save
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.PendingBillTags
import app.tandemforactual.ui.core.ui.reimbursementOwed
import app.tandemforactual.ui.feature.reimbursements.markReimbursement
import app.tandemforactual.ui.feature.sharedbills.cashPaymentMinor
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
        PendingBillTags.tagged("twice", "plan", TaggedPayment("p1", "2026-11-03", 4_000, "#plan #alex"))
        PendingBillTags.tagged("twice", "plan", TaggedPayment("p1", "2026-11-03", 4_000, "#plan #sam"))
        PendingBillTags.tagged("twice", "plan", TaggedPayment("p2", "2026-11-04", 4_000, "#plan #alex"))
        assertEquals(listOf("#plan #alex", "#plan #sam"), PendingBillTags.shown("twice", "plan", emptyList()).map { it.notes })
        assertEquals(emptyList(), PendingBillTags.shown("other-budget", "plan", emptyList()))
    }

    @Test
    fun anotherBillsReloadKeepsAPendingUntag() {
        val payment = TaggedPayment("p1", "2026-11-03", 4_000, "#rent #alex")
        val kept = TaggedPayment("p2", "2026-11-05", 4_000, "#rent #sam")
        PendingBillTags.untagged("untag", "rent", "p1", "local-p1")
        PendingBillTags.reconcile("untag", "phone", emptyList())
        assertEquals(listOf(kept), PendingBillTags.shown("untag", "rent", listOf(payment, kept)))
        PendingBillTags.reconcile("untag", "rent", listOf(kept))
        assertEquals(listOf(payment, kept).sortedByDescending { it.date }, PendingBillTags.shown("untag", "rent", listOf(payment, kept)))
        val recorded = TaggedPayment("new:2026-11-06:4000", "2026-11-06", 4_000, "Cash #rent #alex")
        PendingBillTags.tagged("untag", "rent", recorded)
        PendingBillTags.reconcile("untag", "rent", listOf(recorded.copy(id = "server-id")))
        assertEquals(listOf(kept), PendingBillTags.shown("untag", "rent", listOf(kept)))
    }

    @Test
    fun aCashPaymentMustBeMoneyIn() {
        val dollars = BudgetDisplaySettings("USD", "$", 2, "comma-dot", false, null, false)
        assertEquals(2_000L, cashPaymentMinor("20.00", dollars))
        assertNull(cashPaymentMinor("-20", dollars))
        assertNull(cashPaymentMinor("0", dollars))
        assertNull(cashPaymentMinor("", dollars))
    }

    @Test
    fun aReimbursementNeedsAnAmountThatParses() {
        assertEquals(1_250L, reimbursementOwed(-1_250))
        assertEquals(1_250L, reimbursementOwed(1_250))
        assertNull(reimbursementOwed(null))
        assertNull(reimbursementOwed(0))
    }

    @Test
    fun markingAReimbursementReceivedCanBeUndoneOrReopenedAndIsBlockedWhenReadOnly(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), database, { 100L })
                val store = session.planning.planningStore("b1")!!
                val state = AppState().apply { selectedBudgetId = "b1" }
                val pending = Reimbursement("t1", 1_250, "Sam", "Dinner", "2026-11-01")
                store.save(pending)

                state.lockEditing = true
                assertFalse(session.markReimbursement(state, pending, "2026-11-20", "Dinner marked as paid back"))
                assertNull(session.transactions.undoNotice)
                assertEquals(listOf(pending), store.reimbursements().first())

                state.lockEditing = false
                assertTrue(session.markReimbursement(state, pending, "2026-11-20", "Dinner marked as paid back"))
                assertEquals(listOf("2026-11-20"), store.reimbursements().first().map { it.receivedOn })
                val notice = session.transactions.undoNotice!!
                assertEquals("Dinner marked as paid back".asUiText(), notice.message)
                notice.undo!!.invoke()
                assertEquals(listOf(pending), store.reimbursements().first())

                val received = pending.copy(receivedOn = "2026-11-20")
                store.save(received)
                assertTrue(session.markReimbursement(state, received, null, "Dinner marked as still owed"))
                assertEquals(listOf(pending), store.reimbursements().first())
            } finally {
                database.close()
            }
        }
}
