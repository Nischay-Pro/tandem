package app.tandemforactual.ui.core.automation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class WalletCardsTest {
    @Test
    fun walletAmountsBecomePlainMoneyOut() {
        assertEquals("-4.50", walletAmountText("$4.50"))
        assertEquals("-1234.56", walletAmountText("1.234,56 €"))
        assertEquals("-1234", walletAmountText("₹1,234"))
        assertEquals("-1234.5", walletAmountText("US$1,234.5"))
        assertEquals("-12", walletAmountText("12"))
        assertEquals("-4.50", walletAmountText("-$4.50"))
        listOf(null, "", "abc", "$0.00", ".,").forEach { assertNull(walletAmountText(it), "for $it") }
    }

    @Test
    fun aCardPaymentGoesToTheLinkedAccount() {
        val cards = WalletCards.encode(WalletCards.withCard(emptyMap(), "home", "Apple Card", "card-account"))
        val preferences = mapOf(WalletCards.PREFERENCE to cards)
        val input = cardPaymentInput(preferences, "home", "$4.50", "Blue Bottle", "apple card")
        assertEquals(
            AutomationTransactionInput(
                amount = "-4.50",
                payee = "Blue Bottle",
                account = "card-account",
                amountFormat = AutomationAmountFormat.PLAIN,
            ),
            input,
        )
        val unread = assertFailsWith<AutomationException> { cardPaymentInput(preferences, "home", "free", null, "Apple Card") }
        assertEquals(AutomationErrorCode.AMOUNT, unread.code)
        val unlinked = assertFailsWith<AutomationException> { cardPaymentInput(preferences, "home", "$1", null, "Debit") }
        assertEquals(AutomationErrorCode.ACCOUNT, unlinked.code)
    }

    @Test
    fun cardsMapToAccountsPerBudgetIgnoringCaseAndSpacing() {
        var cards = WalletCards.withCard(emptyMap(), "home", " Apple  Card ", "card-account")
        cards = WalletCards.withCard(cards, "home", "Debit", "checking")
        cards = WalletCards.withCard(cards, "work", "Debit", "work-checking")
        assertEquals("card-account", WalletCards.accountFor(cards, "home", "apple card"))
        assertEquals("work-checking", WalletCards.accountFor(cards, "work", "DEBIT"))
        assertNull(WalletCards.accountFor(cards, "home", "Other"))
        assertNull(WalletCards.accountFor(cards, "home", " "))
        assertNull(WalletCards.accountFor(cards, "other", "Debit"))
        val stored = WalletCards.decode(WalletCards.encode(cards))
        assertEquals(cards, stored)
        val unmapped = WalletCards.withCard(stored, "home", "APPLE CARD", null)
        assertEquals(mapOf("Debit" to "checking"), unmapped["home"])
        assertEquals(emptyMap(), WalletCards.decode(WalletCards.encode(WalletCards.withCard(emptyMap(), "x", "a", null))))
        listOf(null, "", "[]", "{\"home\":[]}", "{\"home\":{}}").forEach { assertEquals(emptyMap(), WalletCards.decode(it)) }
    }
}
