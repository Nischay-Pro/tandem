package app.tandemforactual.ui.feature.accounts

import app.tandemforactual.data.actual.CardPayment
import app.tandemforactual.data.actual.CardPaymentCandidate
import app.tandemforactual.data.actual.CardPaymentMatches
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.ui.CardReadinessRow
import app.tandemforactual.ui.core.ui.payableCards
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CardPaymentPlanTest {
    private val intoCard = CardPaymentCandidate("in", "card", "2026-11-20", 5_000, "Payment", true)
    private val outOfChecking = CardPaymentCandidate("out", "checking", "2026-11-19", -5_000, "Card payment", true)

    @Test
    fun suggestsTheStatementTheBalanceAndWhatIsSetAsideOnce() {
        assertEquals(
            listOf(
                CardPaymentSuggestion(CardPaymentChoice.STATEMENT, 30_000),
                CardPaymentSuggestion(CardPaymentChoice.BALANCE, 45_000),
                CardPaymentSuggestion(CardPaymentChoice.SET_ASIDE, 40_000),
            ),
            cardPaymentSuggestions(30_000, 45_000, 40_000),
        )
        assertEquals(listOf(CardPaymentSuggestion(CardPaymentChoice.BALANCE, 45_000)), cardPaymentSuggestions(null, 45_000, null))
        assertEquals(
            listOf(CardPaymentChoice.STATEMENT, CardPaymentChoice.BALANCE),
            cardPaymentSuggestions(30_000, 45_000, 0).map { it.choice },
        )
        assertEquals(listOf(CardPaymentChoice.STATEMENT), cardPaymentSuggestions(45_000, 45_000, 45_000).map { it.choice })
        assertEquals(emptyList(), cardPaymentSuggestions(0, 0, null))
    }

    @Test
    fun aPaymentNeedsAnAmountAndAnotherAccount() {
        assertNull(cardPayment("card", "checking", null, "2026-11-21", null, true))
        assertNull(cardPayment("card", "checking", 0, "2026-11-21", null, true))
        assertNull(cardPayment("card", "", 5_000, "2026-11-21", null, true))
        assertNull(cardPayment("", "checking", 5_000, "2026-11-21", null, true))
        assertNull(cardPayment("card", "card", 5_000, "2026-11-21", null, true))
        assertNull(cardPayment("card", "checking", 5_000, "", null, true))
        assertEquals(CardPayment("card", "checking", 5_000, "2026-11-21"), cardPayment("card", "checking", 5_000, "2026-11-21", null, true))
    }

    @Test
    fun matchesAreKeptOnlyWhenWantedAndStillFitting() {
        val both = CardPaymentMatches(intoCard, outOfChecking)
        assertEquals(
            CardPayment("card", "checking", 5_000, "2026-11-21", "in", "out"),
            cardPayment("card", "checking", 5_000, "2026-11-21", both, true),
        )
        assertEquals(
            CardPayment("card", "checking", 5_000, "2026-11-21"),
            cardPayment("card", "checking", 5_000, "2026-11-21", both, false),
        )
        assertEquals(CardPayment("card", "checking", 6_000, "2026-11-21"), cardPayment("card", "checking", 6_000, "2026-11-21", both, true))
        assertEquals(
            CardPayment("card", "savings", 5_000, "2026-11-21", "in", null),
            cardPayment("card", "savings", 5_000, "2026-11-21", both, true),
        )
        assertEquals(intoCard, both.shown())
        assertEquals(outOfChecking, CardPaymentMatches(null, outOfChecking).shown())
        assertNull(CardPaymentMatches(null, null).shown())
    }

    @Test
    fun onlyOnBudgetCardsThatOweSomethingCanBePaid() {
        fun row(
            id: String,
            balance: Long?,
            offBudget: Boolean = false,
        ) = CardReadinessRow(LiveAccountSummary(id, id, balance, AccountKind.CREDIT_CARD, offBudget), null, null)
        val rows = listOf(row("owes", -100), row("clear", 0), row("credit", 50), row("unknown", null), row("off", -100, offBudget = true))
        assertEquals(listOf("owes"), payableCards(rows).map { it.account.id })
    }

    @Test
    fun theDueDateComesFromTheStatementOrTheDueDay() {
        val today = "2026-11-21"
        val dueDayOnly = DebtTerms("t", "card", dueDay = 5)
        val withClose = dueDayOnly.copy(statementCloseDay = 10)
        val unpaid = CardStatement("2026-10-11", "2026-11-10", "2026-12-05", 10_000, 0, 10_000, 0)
        val cycle = CardCycle("2026-11-11", "2026-12-10", 2_000)
        assertEquals("2026-12-05", cardPaymentDueDate(dueDayOnly, null, null, today))
        assertEquals("2026-12-05", cardPaymentDueDate(withClose, unpaid, cycle, today))
        assertEquals("2027-01-05", cardPaymentDueDate(withClose, unpaid.copy(paidSinceMinor = 10_000), cycle, today))
        assertNull(cardPaymentDueDate(DebtTerms("t", "card"), null, null, today))
        assertNull(cardPaymentDueDate(null, null, null, today))
    }

    @Test
    fun todayAndAFutureDueDateAreTheQuickDates() {
        assertEquals(
            listOf(CardPaymentDateChoice.TODAY to "2026-11-21", CardPaymentDateChoice.DUE to "2026-12-05"),
            cardPaymentDates("2026-11-21", "2026-12-05"),
        )
        assertEquals(listOf(CardPaymentDateChoice.TODAY to "2026-11-21"), cardPaymentDates("2026-11-21", "2026-11-21"))
        assertEquals(listOf(CardPaymentDateChoice.TODAY to "2026-11-21"), cardPaymentDates("2026-11-21", null))
    }
}
