package app.tandemforactual.android

import android.content.Context
import app.tandemforactual.data.store.NetWorthWidgetSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class NetWorthWidgetTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun theDetailLineShowsWhatAccountsHoldAndOwe() {
        val summary = NetWorthWidgetSummary("Home", 210_000, 250_000, 40_000, amountsHidden = false, displaySettings = null)
        val detail = netWorthDetail(context, summary)
        assertTrue(detail, detail.startsWith("Assets ") && "2,500" in detail && " · Debts " in detail && "400" in detail)
        assertEquals("Assets — · Debts —", netWorthDetail(context, summary.copy(assetsMinor = null, debtsMinor = null)))
    }
}
