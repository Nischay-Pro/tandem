package app.tandemforactual.android

import android.content.Context
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import app.tandemforactual.data.store.AccountBalancesWidgetSummary
import app.tandemforactual.data.store.WidgetAccount
import app.tandemforactual.data.store.WidgetAccountBalance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AccountBalancesWidgetTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun setupOffersTheOpenAccountsAndKeepsThoseChosen() {
        val content = accountsContent(context, listOf(WidgetAccount("checking", "Checking"), WidgetAccount("card", "Card")), listOf("card"))
        assertEquals(listOf("checking", "card"), content.options!!.map { it.id })
        assertEquals(setOf("card"), content.initial)
        assertTrue(content.multiple)
        assertTrue(accountsContent(context, null, emptyList()).emptyMessage.contains("app lock"))
        assertTrue(accountsContent(context, emptyList(), emptyList()).emptyMessage.contains("no open accounts"))
    }

    @Test
    fun theWidgetSaysWhyItShowsNoBalances() {
        val open = AccountBalancesWidgetSummary("Home", listOf(WidgetAccountBalance("card", "Card", -4_050)), false, null)
        assertNull(accountsMessage(open))
        assertEquals(R.string.widget_choose_accounts, accountsMessage(open.copy(accounts = emptyList())))
        assertEquals(R.string.widget_see_accounts, accountsMessage(open.copy(amountsHidden = true)))
        assertEquals(R.string.widget_locked, accountsMessage(open.copy(amountsHidden = true, locked = true)))
        assertEquals(R.string.widget_choose_budget, accountsMessage(null))
    }

    @Test
    fun widgetsAreMeasuredAtTheSizesTheLauncherShows() {
        val shown = listOf(SizeF(164f, 135f), SizeF(300f, 120f))
        val sizes = widgetLayoutSizes(shown + SizeF(0f, 0f))

        assertEquals(shown, sizes.take(2))
        assertEquals(16, sizes.size)
        assertEquals(listWidgetSizes, widgetLayoutSizes(emptyList()))
    }

    @Test
    fun theDefaultSizeShowsBalances() {
        val balances = listOf(WidgetAccountBalance("cash", "Cash wallet", 4_050), WidgetAccountBalance("card", "Rewards card", -2_575))
        val summary = AccountBalancesWidgetSummary("Home", balances, false, null)
        val shown = spokenText(accountBalancesViews(context, 0, summary, SizeF(180f, 180f)).apply(context, FrameLayout(context)))

        assertTrue(shown.containsAll(listOf("Cash wallet", "Rewards card")))
    }

    @Test
    fun talkBackNeverHearsAnAmountTheWidgetHides() {
        val open = AccountBalancesWidgetSummary("Home", List(6) { WidgetAccountBalance("a$it", "Account $it", -4_050) }, false, null)
        val read = { summary: AccountBalancesWidgetSummary ->
            spokenText(accountBalancesViews(context, 0, summary, SizeF(110f, 110f)).apply(context, FrameLayout(context)))
        }

        assertTrue(read(open).any { "40.50" in it })
        assertFalse(read(open.copy(amountsHidden = true)).any { "40.50" in it })
    }

    private fun spokenText(view: View): List<String> {
        if (view.visibility != View.VISIBLE) return emptyList()
        val own = listOfNotNull(view.contentDescription, (view as? TextView)?.text).map { it.toString() }
        val children = (view as? ViewGroup)?.let { group -> (0 until group.childCount).flatMap { spokenText(group.getChildAt(it)) } }
        return own + children.orEmpty()
    }
}
