package app.tandemforactual.data.planning

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CardReadinessTest {
    private val today = "2026-12-05"
    private val terms = DebtTerms("t", "card", aprBasisPoints = 2_400, kind = DebtKind.CARD)

    @Test
    fun theDebtCategoryHoldsWhatIsCarriedAndTheRestIsCovered() {
        val card = CardReadinessMath.readiness(-219_096, envelope = true, debtCategoryBalanceMinor = -96_825, terms, today)
        assertEquals(CardReadiness(219_096, 122_271, 96_825, 1_937), card)
        assertEquals(CardStatus.CARRYING, card.status)
    }

    @Test
    fun aFundedDebtCategoryCoversEverythingButNeverMoreThanIsOwed() {
        val funded = CardReadinessMath.readiness(-50_000, envelope = true, debtCategoryBalanceMinor = 10_000, terms, today)
        assertEquals(CardReadiness(50_000, 50_000, 0, 0), funded)
        assertEquals(CardStatus.COVERED, funded.status)
        val deeper = CardReadinessMath.readiness(-50_000, envelope = true, debtCategoryBalanceMinor = -80_000, null, today)
        assertEquals(CardReadiness(50_000, 0, 50_000, null), deeper)
    }

    @Test
    fun withoutADebtCategoryOnlyCardsPaidInFullAreKnownCovered() {
        val inFull = CardReadinessMath.readiness(-30_000, envelope = true, null, terms.copy(paysInFull = true), today)
        assertEquals(CardReadiness(30_000, 30_000, 0, 0), inFull)
        val unknown = CardReadinessMath.readiness(-30_000, envelope = true, null, terms, today)
        assertEquals(CardReadiness(30_000, null, null, 600), unknown)
        assertEquals(CardStatus.UNKNOWN, unknown.status)
    }

    @Test
    fun trackingBudgetsHaveNoEnvelopesToCoverTheCard() {
        val tracking = CardReadinessMath.readiness(-30_000, envelope = false, -10_000, terms.copy(paysInFull = true), today)
        assertEquals(CardReadiness(30_000, null, null, 0), tracking)
    }

    @Test
    fun aCardInCreditIsClear() {
        val credit = CardReadinessMath.readiness(2_000, envelope = true, null, null, today)
        assertEquals(CardReadiness(0, null, null, null), credit)
        assertEquals(CardStatus.CLEAR, credit.status)
    }

    @Test
    fun aPromotionalRateAppliesUntilItEnds() {
        val promo = terms.copy(promoAprBasisPoints = 0, promoEndsOn = "2027-01-01")
        assertEquals(0, CardReadinessMath.aprOn(promo, today))
        assertEquals(2_400, CardReadinessMath.aprOn(promo, "2027-01-01"))
        assertEquals(2_400, CardReadinessMath.aprOn(terms.copy(promoAprBasisPoints = 0), today))
        assertNull(CardReadinessMath.aprOn(DebtTerms("t", "card"), today))
        assertEquals(0, CardReadinessMath.monthlyInterest(-5_000, 2_400))
    }

    @Test
    fun totalsAddUpOnlyWhatEveryCardKnows() {
        val a = CardReadiness(100, 60, 40, 5)
        val b = CardReadiness(50, 50, 0, null)
        assertEquals(CardReadiness(150, 110, 40, 5), CardReadinessMath.total(listOf(a, b)))
        assertEquals(
            CardReadiness(150, null, null, 5),
            CardReadinessMath.total(listOf(a, b.copy(coveredMinor = null, carriedMinor = null))),
        )
        assertEquals(CardReadiness(150, null, null, 5), CardReadiness(50, null, null, null) + a)
        assertEquals(CardReadiness(0, 0, 0, null), CardReadinessMath.total(emptyList()))
    }
}
