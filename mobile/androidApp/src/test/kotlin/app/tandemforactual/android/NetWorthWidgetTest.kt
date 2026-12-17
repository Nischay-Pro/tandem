package app.tandemforactual.android

import android.content.Context
import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import app.tandemforactual.data.store.NetWorthWidgetSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class NetWorthWidgetTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val summary = NetWorthWidgetSummary("Home", 210_000, 250_000, 40_000, amountsHidden = false, displaySettings = null)

    @Test
    fun theDetailLineShowsWhatAccountsHoldAndOwe() {
        val detail = netWorthDetail(context, summary)
        assertTrue(detail, detail.startsWith("Assets ") && "2,500" in detail && " · Debts " in detail && "400" in detail)
        assertEquals("Assets — · Debts —", netWorthDetail(context, summary.copy(assetsMinor = null, debtsMinor = null)))
    }

    @Test
    fun aMissingRateIsNotedAsHomeNotesIt() {
        assertNull(missingRatesNotice(context, summary))
        val leftOut = summary.copy(missingRates = listOf("CAD", "GBP"))
        assertEquals("Leaves out CAD, GBP until you add a rate", missingRatesNotice(context, leftOut))

        val roomy = netWorthViews(context, leftOut, SizeF(250f, 180f)).apply(context, FrameLayout(context))
        val notice = roomy.findViewById<TextView>(R.id.widget_net_worth_missing_rates)
        assertEquals(View.VISIBLE, notice.visibility)
        assertEquals("Leaves out CAD, GBP until you add a rate", notice.text.toString())
        val plain = netWorthViews(context, summary, SizeF(250f, 180f)).apply(context, FrameLayout(context))
        assertEquals(View.GONE, plain.findViewById<View>(R.id.widget_net_worth_missing_rates).visibility)
    }

    @Test
    fun aNoticeWithNoRoomIsStillSpoken() {
        val leftOut = summary.copy(missingRates = listOf("CAD"))
        val tiny = netWorthViews(context, leftOut, SizeF(110f, 60f)).apply(context, FrameLayout(context))
        assertEquals(View.GONE, tiny.findViewById<View>(R.id.widget_net_worth_missing_rates).visibility)
        val spoken = tiny.findViewById<View>(R.id.widget_net_worth).contentDescription.toString()
        assertTrue(spoken, spoken.endsWith("Leaves out CAD until you add a rate"))
    }
}
