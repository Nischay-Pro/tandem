package app.tandemforactual.wear

import app.tandemforactual.watch.WatchBill
import app.tandemforactual.watch.WatchState
import app.tandemforactual.watch.WatchSummary
import app.tandemforactual.wear.data.WatchText
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class BillTextTest {
    private val res = RuntimeEnvironment.getApplication().resources
    private val shown = WatchSummary(version = 1, state = WatchState.VISIBLE, budgetName = "Household", sentAtEpochMs = 0)
    private val today = LocalDate.parse("2026-11-26")

    @Test
    fun anExactAmountIsShownAsIs() {
        val text = WatchText.billAmountText(res, shown, WatchBill("Internet", "2026-11-30", -6_000))

        assertEquals(WatchText.billAmount(shown, -6_000), text)
    }

    @Test
    fun aRangeIsWordedFromOneAmountToTheOther() {
        val text = WatchText.billAmountText(res, shown, WatchBill("Power", "2026-11-30", -9_000, -5_000))

        assertEquals("${WatchText.billAmount(shown, -9_000)} to ${WatchText.billAmount(shown, -5_000)}", text)
    }

    @Test
    fun aRoughAmountSaysAbout() {
        val text = WatchText.billAmountText(res, shown, WatchBill("Water", "2026-11-30", -4_000, approximate = true))

        assertEquals("About ${WatchText.billAmount(shown, -4_000)}", text)
    }

    @Test
    fun hiddenAmountsStayHiddenWhateverTheBillSays() {
        val hidden = shown.copy(state = WatchState.AMOUNTS_HIDDEN)

        val text = WatchText.billAmountText(res, hidden, WatchBill("Water", "2026-11-30", null, approximate = true))

        assertEquals(WatchText.billAmount(hidden, null), text)
    }

    @Test
    fun aBillBeforeTodayIsOverdueAndOneTodayIsDueToday() {
        assertEquals("Due today", WatchText.billDue(res, "2026-11-26", today))
        assertTrue(WatchText.billDue(res, "2026-11-24", today, weekday = false).startsWith("Overdue"))
        assertEquals(WatchText.billDate("2026-11-30", Locale.US), WatchText.billDue(res, "2026-11-30", today))
    }
}
