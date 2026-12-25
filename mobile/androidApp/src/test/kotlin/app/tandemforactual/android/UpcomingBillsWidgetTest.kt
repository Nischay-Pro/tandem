package app.tandemforactual.android

import app.tandemforactual.data.store.DueSchedule
import app.tandemforactual.data.store.UpcomingBillsWidgetSummary
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UpcomingBillsWidgetTest {
    private val rent = DueSchedule("rent@2026-11-28", "rent", "Rent", "2026-11-28", -150_000, rangeMinor = null, approximate = false)

    @Test
    fun eachBillShowsWhenItsDueThenWhatItIs() {
        assertEquals("Nov 28 · Rent", billLabel(rent, Locale.US))
        assertEquals("28 Nov · Rent", billLabel(rent, Locale.UK))
        assertEquals("soon · Rent", billLabel(rent.copy(date = "soon")))
    }

    @Test
    fun theWidgetSaysWhyItListsNoBills() {
        val open = UpcomingBillsWidgetSummary("Home", listOf(rent), amountsHidden = false, displaySettings = null)
        assertNull(billsMessage(open))
        assertEquals(R.string.widget_no_bills, billsMessage(open.copy(bills = emptyList())))
        assertEquals(R.string.widget_see_bills, billsMessage(open.copy(amountsHidden = true)))
        assertEquals(R.string.widget_locked, billsMessage(open.copy(amountsHidden = true, locked = true)))
        assertEquals(R.string.widget_choose_budget, billsMessage(null))
    }
}
