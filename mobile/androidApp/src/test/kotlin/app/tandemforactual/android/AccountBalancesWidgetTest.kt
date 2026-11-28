package app.tandemforactual.android

import app.tandemforactual.data.store.AccountBalancesWidgetSummary
import app.tandemforactual.data.store.WidgetAccount
import app.tandemforactual.data.store.WidgetAccountBalance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountBalancesWidgetTest {
    @Test
    fun setupOffersTheOpenAccountsAndKeepsThoseChosen() {
        val content = accountsContent(listOf(WidgetAccount("checking", "Checking"), WidgetAccount("card", "Card")), listOf("card"))
        assertEquals(listOf("checking", "card"), content.options!!.map { it.id })
        assertEquals(setOf("card"), content.initial)
        assertTrue(content.multiple)
        assertTrue(accountsContent(null, emptyList()).emptyMessage.contains("app lock"))
        assertTrue(accountsContent(emptyList(), emptyList()).emptyMessage.contains("no open accounts"))
    }

    @Test
    fun theWidgetSaysWhyItShowsNoBalances() {
        val open = AccountBalancesWidgetSummary("Home", listOf(WidgetAccountBalance("card", "Card", -4_050)), false, null)
        assertNull(accountsMessage(open))
        assertEquals("Tap to choose accounts.", accountsMessage(open.copy(accounts = emptyList())))
        assertEquals("Open Tandem to see your accounts.", accountsMessage(open.copy(amountsHidden = true)))
        assertEquals(LOCKED_WIDGET_TEXT, accountsMessage(open.copy(amountsHidden = true, locked = true)))
        assertEquals("Open Tandem to choose a budget.", accountsMessage(null))
    }
}
