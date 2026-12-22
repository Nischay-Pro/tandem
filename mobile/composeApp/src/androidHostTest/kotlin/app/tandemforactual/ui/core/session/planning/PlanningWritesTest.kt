package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.Reimbursement
import app.tandemforactual.data.planning.SavedSearch
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.exchangeRates
import app.tandemforactual.data.planning.reimbursements
import app.tandemforactual.data.planning.save
import app.tandemforactual.data.planning.savedSearches
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.setReadOnlyMode
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.feature.activity.components.deleteSavedSearchWithUndo
import app.tandemforactual.ui.feature.currency.replaceExchangeRateOn
import app.tandemforactual.ui.newPlanningTestDatabase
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
class PlanningWritesTest {
    private val sample = "demo-budget"

    @Test
    fun writesSayWhetherAnythingWasSaved(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val planning = TandemMobileSession(TandemApiClient(), database, { 100L }).planning
                val rate = ExchangeRate("EUR", "USD", "1.08", "2026-11-01")
                val bill = SharedBill("bill-1", "Rent", "rent", emptyList(), startMonth = "2026-11")

                assertTrue(planning.replaceExchangeRateOn("b1", rate, delete = false))
                assertTrue(planning.saveAccountCurrency("b1", "acct-1", "EUR"))
                assertTrue(planning.saveReimbursement("b1", Reimbursement("t1", 1_250, null, null, "2026-11-01")))
                assertTrue(planning.saveSharedBill("b1", bill))
                assertEquals(listOf(rate), planning.planningStore("b1")!!.exchangeRates().first())

                assertFalse(planning.replaceExchangeRateOn(sample, rate, delete = false))
                assertFalse(planning.saveAccountCurrency(sample, "acct-1", "EUR"))
                assertFalse(planning.saveReimbursement(sample, Reimbursement("t1", 1_250, null, null, "2026-11-01")))
                assertFalse(planning.deleteExchangeRate(sample, rate))
                assertFalse(planning.saveCustomReport(sample, CustomReport(id = "r1", name = "Food")))
                assertFalse(planning.deleteCustomReport(sample, "r1"))
                assertFalse(planning.saveSharedBill(sample, bill))
                assertFalse(planning.deleteSharedBill(sample, bill.id))
                assertFalse(planning.deleteSavedSearch(sample, "s1"))
            } finally {
                database.close()
            }
        }

    @Test
    fun anEarlierIdStaysWhileActualCannotBeAskedOrTheBudgetIsReadOnly(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), database, { 100L })
                val store = session.planning.planningStore("b1")!!
                val owed = Reimbursement("tandem:00000000-0000-4000-8000-000000000001", 1_250, null, null, "2026-11-01")
                assertTrue(session.planning.saveReimbursement("b1", owed))

                assertFalse(session.adoptTransactionIds("b1"))
                session.setReadOnlyMode(true)
                assertFalse(session.adoptTransactionIds("b1"))

                assertEquals(listOf(owed), store.reimbursements().first())
            } finally {
                database.close()
            }
        }

    @Test
    fun aDeletedSavedSearchCanBeBroughtBack(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), database, { 100L })
                val store = session.planning.planningStore("b1")!!
                val search = SavedSearch("s1", "Coffee", query = "coffee")
                store.save(search)

                assertFalse(session.deleteSavedSearchWithUndo(sample, search, "Saved search Coffee deleted"))
                val refused = session.transactions.undoNotice!!
                assertEquals(InlineMessageKind.WARNING, refused.kind)
                assertNull(refused.undo)

                assertTrue(session.deleteSavedSearchWithUndo("b1", search, "Saved search Coffee deleted"))
                assertEquals(emptyList(), store.savedSearches().first())
                val notice = session.transactions.undoNotice!!
                assertEquals("Saved search Coffee deleted".asUiText(), notice.message)
                notice.undo!!.invoke()
                assertEquals(listOf(search), store.savedSearches().first())
            } finally {
                database.close()
            }
        }
}
