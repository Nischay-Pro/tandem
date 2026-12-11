package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import app.tandemforactual.data.regions.ca.retirement.grouprrsp.GroupRrsp
import app.tandemforactual.data.regions.ca.retirement.rpp.Rpp
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.india.retirement.epf.Epf
import app.tandemforactual.data.regions.india.retirement.vpf.Vpf
import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.uk.retirement.lisa.Lisa
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import app.tandemforactual.data.regions.us.retirement.hsa.Hsa
import app.tandemforactual.data.regions.us.retirement.ira.Ira
import app.tandemforactual.data.regions.us.retirement.k401.K401
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RetirementDepositKindsTest {
    private val linked =
        mapOf(
            "tfsa" to setOf(Tfsa.id),
            "rrsp" to setOf(Rrsp.id),
            "fhsa" to setOf(Fhsa.id),
            "ira" to setOf(Ira.id),
            "pf" to setOf(Epf.id, Vpf.id),
        )

    private fun kind(
        amount: Long,
        payee: String?,
        notes: String? = null,
        other: String? = null,
        plan: RetirementPlan = K401,
    ) = RetirementContributions.kind(AccountMovement("2026-05-01", amount, payee, notes, other), plan, linked)

    @Test
    fun keywordsMatchWholeWordsOnly() {
        listOf("Coffee shop", "Matcha Corp", "Marketing Ltd", "Gainesville Credit Union", "Interesting Co", "Feeney Payroll", "Supermarket")
            .forEach { assertEquals(MovementKind.OWN, kind(50_000, it), it) }
        listOf("Dividends", "Interest", "Capital gains", "Distributions", "Reinvestment", "Gains", "Market value", "Annual fees", "Fee")
            .forEach { assertEquals(MovementKind.GROWTH, kind(1_000, it), it) }
        listOf("Employer's match", "Matching contribution", "Company contributions", "Safe harbour", "Non-elective", "Employers")
            .forEach { assertEquals(MovementKind.EMPLOYER, kind(25_000, it), it) }
    }

    @Test
    fun lifetimeIsaBonusesStayGrowth() {
        listOf("HMRC LISA bonus", "Lifetime ISA bonus", "HMRC bonus", "Government bonus")
            .forEach { assertEquals(MovementKind.GROWTH, kind(25_000, "Provider", it, plan = Lisa), it) }
        assertEquals(MovementKind.OWN, kind(25_000, "Bonus", plan = Lisa))
    }

    @Test
    fun withdrawalsCountEvenWithAFeeNote() {
        assertEquals(MovementKind.WITHDRAWAL, kind(-50_000, "Withdrawal", "after a 5 dollar fee", plan = Tfsa))
        assertEquals(MovementKind.WITHDRAWAL, kind(-50_000, "Redemption", "fees deducted", plan = Tfsa))
        assertEquals(MovementKind.WITHDRAWAL, kind(-20_000, "Payout", plan = Tfsa))
        assertEquals(MovementKind.WITHDRAWAL, kind(-20_000, "Withdrawn", "market value", plan = Tfsa))
        assertEquals(MovementKind.WITHDRAWAL, kind(-50_000, "Transfer", "fee", other = "checking", plan = Tfsa))
        assertEquals(MovementKind.GROWTH, kind(-500, "Withdrawal fee", plan = Tfsa))
        assertEquals(MovementKind.GROWTH, kind(-500, "Account fee", plan = Tfsa))
        assertEquals(MovementKind.WITHDRAWAL, kind(-500, "Cash", plan = Tfsa))
        assertEquals(MovementKind.OWN, kind(500, "Withdrawal reversal", plan = Tfsa))
        assertEquals(MovementKind.OWN, kind(25_000, "Employer", other = "checking"))
    }

    @Test
    fun transfersBetweenPlansFollowThePlanPair() {
        assertTrue(RetirementContributions.isRollover(K401.id, Ira.id))
        assertTrue(RetirementContributions.isRollover(Ira.id, K401.id))
        assertTrue(RetirementContributions.isRollover(Rrsp.id, Rpp.id))
        assertTrue(RetirementContributions.isRollover(Sipp.id, UkPension.id))
        assertTrue(RetirementContributions.isRollover(Isa.id, Lisa.id))
        assertTrue(RetirementContributions.isRollover(Tfsa.id, Tfsa.id))
        assertTrue(RetirementContributions.isRollover(Hsa.id, Hsa.id))
        assertTrue(RetirementContributions.isRollover(Fhsa.id, Rrsp.id))
        assertTrue(RetirementContributions.isRollover(Fhsa.id, GroupRrsp.id))
        assertFalse(RetirementContributions.isRollover(Fhsa.id, Tfsa.id))
        assertFalse(RetirementContributions.isRollover(Fhsa.id, Rpp.id))
        assertFalse(RetirementContributions.isRollover(Tfsa.id, Rrsp.id))
        assertFalse(RetirementContributions.isRollover(Tfsa.id, Fhsa.id))
        assertFalse(RetirementContributions.isRollover(Rrsp.id, Fhsa.id))
        assertFalse(RetirementContributions.isRollover(Rrsp.id, Tfsa.id))
        assertFalse(RetirementContributions.isRollover(Ira.id, Hsa.id))
    }

    @Test
    fun aTransferReadsTheDirectionFromTheAmount() {
        assertEquals(MovementKind.WITHDRAWAL, kind(-500_000, "Transfer", other = "rrsp", plan = Tfsa))
        assertEquals(MovementKind.OWN, kind(500_000, "Transfer", other = "tfsa", plan = Rrsp))
        assertEquals(MovementKind.OWN, kind(500_000, "Transfer", other = "rrsp", plan = Fhsa))
        assertEquals(MovementKind.WITHDRAWAL, kind(-500_000, "Transfer", other = "fhsa", plan = Rrsp))
        assertEquals(MovementKind.ROLLOVER, kind(500_000, "Transfer", other = "fhsa", plan = Rrsp))
        assertEquals(MovementKind.ROLLOVER, kind(-500_000, "Transfer", other = "rrsp", plan = Fhsa))
        assertEquals(MovementKind.ROLLOVER, kind(500_000, "Employer match", other = "ira"))
        assertEquals(MovementKind.ROLLOVER, kind(-500_000, "Fee", other = "pf", plan = Epf))
        assertEquals(MovementKind.OWN, kind(500_000, "Transfer", other = "ira", plan = Hsa))
    }

    @Test
    fun aMoveFromTfsaToRrspGivesTfsaRoomBackAndUsesRrspRoom() {
        val pair = mapOf("rrsp" to setOf(Rrsp.id), "tfsa" to setOf(Tfsa.id))
        val tfsa = RetirementContributions.byPlanYear(Tfsa, listOf(AccountMovement("2026-06-01", -700_000, otherAccountId = "rrsp")), pair)
        val rrsp = RetirementContributions.byPlanYear(Rrsp, listOf(AccountMovement("2026-06-01", 700_000, otherAccountId = "tfsa")), pair)
        assertEquals(YearMovements(withdrawnMinor = 700_000), tfsa.getValue(2026))
        assertEquals(YearMovements(ownMinor = 700_000, lastOwnDate = "2026-06-01"), rrsp.getValue(2026))
    }

    @Test
    fun linkedPlansGroupsPlansByAccount() {
        val profiles =
            listOf(
                RetirementProfile(Epf.id, listOf("pf")),
                RetirementProfile(Vpf.id, listOf("pf")),
                RetirementProfile(Tfsa.id, listOf("tfsa")),
                RetirementProfile(Ira.id),
            )
        assertEquals(mapOf("pf" to setOf(Epf.id, Vpf.id), "tfsa" to setOf(Tfsa.id)), RetirementContributions.linkedPlans(profiles))
    }
}
