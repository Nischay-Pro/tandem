package app.tandemforactual.ui.core.ui

import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.debt_terms_error_apr
import app.tandemforactual.ui.generated.resources.debt_terms_error_close_day
import app.tandemforactual.ui.generated.resources.debt_terms_error_due_day
import app.tandemforactual.ui.generated.resources.debt_terms_error_limit
import app.tandemforactual.ui.generated.resources.debt_terms_summary_apr
import app.tandemforactual.ui.generated.resources.debt_terms_summary_due
import app.tandemforactual.ui.generated.resources.debt_terms_summary_minimum
import app.tandemforactual.ui.generated.resources.debt_terms_summary_paid_in_full
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DebtTermsFormTest {
    private val card = DebtTermsForm("19.99", "25", "12", "24", "5000", DebtKind.CARD, paysInFull = true, keepPrivate = false, "debt")

    @Test
    fun aCardKeepsItsClosingDayAndLimit() {
        val terms = card.toTerms("t", "visa").getOrThrow()
        assertEquals(24, terms.statementCloseDay)
        assertEquals(500_000L, terms.creditLimitMinor)
        assertEquals(12, terms.dueDay)
        assertEquals(true, terms.paysInFull)
        assertEquals("debt", terms.debtCategoryId)
    }

    @Test
    fun aLoanDropsCardOnlyDetails() {
        val terms = card.copy(kind = DebtKind.LOAN).toTerms("t", "car").getOrThrow()
        assertNull(terms.statementCloseDay)
        assertNull(terms.creditLimitMinor)
        assertNull(terms.debtCategoryId)
        assertEquals(false, terms.paysInFull)
    }

    @Test
    fun badEntriesSayWhatToFix() {
        fun problem(form: DebtTermsForm) = (form.toTerms("t", "visa").exceptionOrNull() as? DebtTermsProblem)?.text
        assertEquals(Res.string.debt_terms_error_close_day, problem(card.copy(closeDay = "40")))
        assertEquals(Res.string.debt_terms_error_limit, problem(card.copy(limit = "0")))
        assertEquals(Res.string.debt_terms_error_due_day, problem(card.copy(dueDay = "0")))
        assertEquals(Res.string.debt_terms_error_apr, problem(card.copy(apr = "abc")))
        assertNull(problem(card.copy(closeDay = null, limit = null)))
    }

    @Test
    fun decimalsSurviveTheRoundTrip() {
        val saved = DebtTerms("t", "visa", aprBasisPoints = 525, minimumPaymentMinor = 25_075, dueDay = 9, kind = DebtKind.LOAN)
        val form = DebtTermsForm.of(saved, null)
        assertEquals("5.25", form.apr)
        assertEquals("250.75", form.minimum)
        assertEquals(saved, form.toTerms("t", "visa").getOrThrow())
    }

    @Test
    fun creditUseIsWhatIsLeftAndTheShareInUse() {
        assertEquals(350_000L to 30, creditUse(150_000, 500_000))
        assertEquals(0L to 120, creditUse(600_000, 500_000))
        assertEquals(500_000L to 0, creditUse(-2_000, 500_000))
        assertNull(creditUse(150_000, 0))
        assertNull(creditUse(150_000, -500_000))
    }

    @Test
    fun accountsSuggestTheirKindOfDebtAndSummariseTheirTerms() {
        assertEquals(DebtKind.CARD, AccountKind.CREDIT_CARD.debtKind())
        assertEquals(DebtKind.LOAN, AccountKind.MORTGAGE.debtKind())
        assertEquals(DebtKind.UNSPECIFIED, AccountKind.SAVINGS.debtKind())
        assertEquals(DebtKind.UNSPECIFIED, null.debtKind())
        val money = { minor: Long -> "$" + minor / 100 }
        assertEquals(emptyList(), debtTermsSummaryParts(null, money))
        assertEquals(
            listOf(
                uiText(Res.string.debt_terms_summary_apr, "19.99%"),
                uiText(Res.string.debt_terms_summary_minimum, "\$25"),
                uiText(Res.string.debt_terms_summary_due, 12),
            ),
            debtTermsSummaryParts(DebtTerms("t", "card", aprBasisPoints = 1999, minimumPaymentMinor = 2500, dueDay = 12), money),
        )
        assertEquals(
            listOf(uiText(Res.string.debt_terms_summary_paid_in_full)),
            debtTermsSummaryParts(DebtTerms("t", "card", paysInFull = true), money),
        )
    }
}
