package app.tandemforactual.ui.core.ui

import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.CardReadiness
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.ui.core.format.BudgetCurrencyConverter
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CardReadinessRowsTest {
    private val today = "2026-12-05"
    private val visa = LiveAccountSummary("visa", "Visa", -100_000, AccountKind.CREDIT_CARD, offBudget = false)
    private val euro = LiveAccountSummary("euro", "Euro card", -10_000, AccountKind.CREDIT_CARD, offBudget = false)
    private val checking = LiveAccountSummary("checking", "Checking", 500_000, AccountKind.BANK, offBudget = false)
    private val terms = listOf(DebtTerms("t", "visa", kind = DebtKind.CARD, debtCategoryId = "visa-debt"))
    private val converter = BudgetCurrencyConverter(mapOf("euro" to "EUR"), "USD", emptyList())

    @Test
    fun cardsCompareTheirBalanceWithTheirDebtCategory() {
        val rows = cardReadinessRows(listOf(visa, checking), terms, converter, false, mapOf("visa-debt" to -40_000L), today)
        assertEquals(listOf(CardReadiness(100_000, 60_000, 40_000, null)), rows.map { it.readiness })
    }

    @Test
    fun cardsWithoutARateAreFlaggedNotCountedOneToOne() {
        val row = cardReadinessRows(listOf(euro), emptyList(), converter, false, null, today).single()
        assertNull(row.readiness)
        assertEquals("EUR", row.missingRate)
        val rated = converter.copy(rates = listOf(ExchangeRate("EUR", "USD", "2", "2025-01-01")))
        assertEquals(20_000, cardReadinessRows(listOf(euro), emptyList(), rated, false, null, today).single().readiness?.owedMinor)
    }

    @Test
    fun trackingBudgetsAndOffBudgetCardsHaveNoEnvelopes() {
        val tracking = cardReadinessRows(listOf(visa), terms, converter, true, mapOf("visa-debt" to -40_000L), today).single()
        assertEquals(false, tracking.envelope)
        assertNull(tracking.readiness?.coveredMinor)
        val offBudget = cardReadinessRows(listOf(visa.copy(offBudget = true)), terms, converter, false, emptyMap(), today).single()
        assertEquals(false, offBudget.envelope)
    }

    @Test
    fun aCardCanBeMarkedByItsTermsAndClosedOrUnknownBalancesAreLeftOut() {
        val bank = checking.copy(balanceMinor = -5_000)
        val asCard = listOf(DebtTerms("c", "checking", kind = DebtKind.CARD))
        assertEquals(1, cardReadinessRows(listOf(bank), asCard, converter, false, null, today).size)
        assertEquals(
            0,
            cardReadinessRows(listOf(visa.copy(closed = true), visa.copy(balanceMinor = null)), terms, converter, false, null, today).size,
        )
    }

    @Test
    fun onlyThisMonthsCategoryBalancesCount() {
        val month =
            LiveBudgetMonthSummary(
                null,
                null,
                null,
                null,
                listOf(LiveCategoryGroupSummary("g", "Debt", listOf(LiveCategorySummary("visa-debt", "Visa debt", 0, 0, -40_000)))),
            )
        assertEquals(mapOf("visa-debt" to -40_000L), currentCategoryBalances("2026-12", month, "2026-12"))
        assertNull(currentCategoryBalances("2026-11", month, "2026-12"))
        assertNull(currentCategoryBalances("2026-12", null, "2026-12"))
    }
}
