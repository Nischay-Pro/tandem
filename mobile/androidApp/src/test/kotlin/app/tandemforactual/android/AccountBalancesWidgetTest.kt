package app.tandemforactual.android

import android.content.Context
import app.tandemforactual.data.store.AccountBalancesWidgetSummary
import app.tandemforactual.data.store.WidgetAccount
import app.tandemforactual.data.store.WidgetAccountBalance
import org.junit.Assert.assertEquals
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
}
