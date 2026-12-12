package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.au.retirement.nonconcessional.AuSuperNonConcessional
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.data.regions.ca.retirement.dpsp.Dpsp
import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import app.tandemforactual.data.regions.ca.retirement.grouprrsp.GroupRrsp
import app.tandemforactual.data.regions.ca.retirement.rpp.Rpp
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.de.retirement.riester.Riester
import app.tandemforactual.data.regions.de.retirement.ruerup.Ruerup
import app.tandemforactual.data.regions.eu.retirement.occupational.OccupationalPension
import app.tandemforactual.data.regions.eu.retirement.personal.PrivatePension
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.india.retirement.epf.Epf
import app.tandemforactual.data.regions.india.retirement.nps.Nps
import app.tandemforactual.data.regions.india.retirement.ppf.Ppf
import app.tandemforactual.data.regions.india.retirement.vpf.Vpf
import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.uk.retirement.lisa.Lisa
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import app.tandemforactual.data.regions.us.retirement.gov457b.Governmental457b
import app.tandemforactual.data.regions.us.retirement.hsa.Hsa
import app.tandemforactual.data.regions.us.retirement.ira.Ira
import app.tandemforactual.data.regions.us.retirement.k401.K401
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RetirementRolloverAllowlistTest {
    private val payees = UkPensionPayees(relief = setOf("hmrc"), transfers = setOf("aviva"))

    private fun rollover(
        from: RetirementPlan,
        to: RetirementPlan,
    ) = RetirementContributions.isRollover(from.id, to.id)

    private fun kind(
        plan: RetirementPlan,
        amount: Long,
        other: RetirementPlan,
    ) = RetirementContributions.kind(AccountMovement("2026-05-01", amount, otherAccountId = "o"), plan, mapOf("o" to setOf(other.id)))

    private fun outgoing(
        plan: RetirementPlan,
        payee: String,
        notes: String? = null,
    ) = RetirementContributions.kind(AccountMovement("2026-05-01", -50_000, payee, notes), plan, emptyMap())

    @Test
    fun ukIsaMovesIntoAPensionOrLifetimeIsaAreNewMoney() {
        assertFalse(rollover(Isa, Sipp))
        assertFalse(rollover(Isa, UkPension))
        assertFalse(rollover(Isa, Lisa))
        assertFalse(rollover(Lisa, Sipp))
        assertFalse(rollover(Sipp, Isa))
        assertEquals(MovementKind.OWN, kind(Sipp, 1_000_000, Isa))
        assertEquals(MovementKind.WITHDRAWAL, kind(Isa, -1_000_000, Sipp))
        assertEquals(MovementKind.OWN, kind(Lisa, 400_000, Isa))
        assertEquals(MovementKind.WITHDRAWAL, kind(Isa, -400_000, Lisa))
    }

    @Test
    fun ukPensionTransfersAndIsaTransfersStayRollovers() {
        assertTrue(rollover(Sipp, Sipp))
        assertTrue(rollover(Sipp, UkPension))
        assertTrue(rollover(UkPension, Sipp))
        assertTrue(rollover(Isa, Isa))
        assertTrue(rollover(Lisa, Isa))
        assertEquals(MovementKind.ROLLOVER, kind(Sipp, 5_000_000, UkPension))
        assertEquals(MovementKind.ROLLOVER, kind(UkPension, -5_000_000, Sipp))
        assertEquals(MovementKind.ROLLOVER, kind(Isa, 300_000, Lisa))
        assertEquals(MovementKind.ROLLOVER, kind(Lisa, -300_000, Isa))
    }

    @Test
    fun tenThousandPoundsFromALinkedIsaUseTwelveAndAHalfThousandOfTheSippAllowance() {
        val planAccounts = mapOf("isa" to setOf(Isa.id), "old" to setOf(Sipp.id), "work" to setOf(UkPension.id))
        val movements =
            listOf(
                AccountMovement("2026-05-01", 1_000_000, otherAccountId = "isa"),
                AccountMovement("2026-05-02", 3_000_000, otherAccountId = "old"),
                AccountMovement("2026-05-03", 2_000_000, otherAccountId = "work"),
                AccountMovement("2026-05-04", 4_000_000, "Aviva", payeeId = "aviva"),
                AccountMovement("2026-06-22", 250_000, "HMRC", payeeId = "hmrc"),
            )
        val years = RetirementContributions.byPlanYear(Sipp, movements, planAccounts, ReliefAtSource.GROSS_UP, payees)
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 1_250_000, rolloverMinor = 9_000_000)), years)
        assertEquals(4_750_000, RetirementRoom.forYear(Sipp, RetirementProfile(Sipp.id), 2026, years, 2026).roomMinor)
        val out = listOf(AccountMovement("2026-05-01", -1_000_000, otherAccountId = "sipp"))
        val isa = RetirementContributions.byPlanYear(Isa, out, mapOf("sipp" to setOf(Sipp.id)))
        assertEquals(mapOf(2026 to YearMovements(withdrawnMinor = 1_000_000)), isa)
    }

    @Test
    fun earlierIsaMoneyMovedToALifetimeIsaUsesItsLimitButNotTheIsaAllowanceAgain() {
        val isa = RetirementProfile(Isa.id, accountIds = listOf("isa"))
        val lisa = RetirementProfile(Lisa.id, accountIds = listOf("lisa"))
        val movements =
            mapOf(
                "isa" to listOf(AccountMovement("2026-05-01", -300_000, otherAccountId = "lisa")),
                "lisa" to
                    listOf(
                        AccountMovement("2026-05-01", 300_000, otherAccountId = "isa"),
                        AccountMovement("2026-05-10", 100_000, "Bank transfer"),
                    ),
            )
        val planAccounts = RetirementContributions.linkedPlans(listOf(isa, lisa))
        val lisaYears = RetirementContributions.acrossAccounts(Lisa, listOf("lisa"), movements, planAccounts, UkPensionPayees())
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 400_000)), lisaYears)
        assertEquals(0, RetirementRoom.forYear(Lisa, lisa, 2026, lisaYears, 2026).roomMinor)
        val isaYears = RetirementContributions.acrossAccounts(Isa, listOf("isa", "lisa"), movements, planAccounts, UkPensionPayees())
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 100_000, rolloverMinor = 300_000, withdrawnMinor = 300_000)), isaYears)
        assertEquals(1_900_000, RetirementRoom.forYear(Isa, isa, 2026, isaYears, 2026).roomMinor)
    }

    @Test
    fun usRolloversBetweenRetirementPlansAreNotContributions() {
        val us = listOf(K401 to Ira, Ira to K401, Ira to Ira, K401 to K401)
        (us + listOf(Governmental457b to Ira, Ira to Governmental457b, K401 to Governmental457b))
            .forEach { (from, to) -> assertTrue(rollover(from, to), "${from.id} to ${to.id}") }
        assertFalse(rollover(Ira, Hsa))
        assertFalse(rollover(K401, Hsa))
        assertTrue(rollover(Hsa, Hsa))
        val linked = mapOf("k401" to setOf(K401.id), "roth" to setOf(Ira.id))
        val movements =
            listOf(
                AccountMovement("2026-02-01", 300_000, "Bank transfer"),
                AccountMovement("2026-03-01", 2_000_000, otherAccountId = "k401"),
                AccountMovement("2026-04-01", -1_500_000, otherAccountId = "roth"),
            )
        val years = RetirementContributions.byPlanYear(Ira, movements, linked)
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 300_000, rolloverMinor = 500_000)), years)
        assertEquals(450_000, RetirementRoom.forYear(Ira, RetirementProfile(Ira.id), 2026, years, 2026).roomMinor)
        assertEquals(MovementKind.OWN, kind(Hsa, 400_000, Ira))
    }

    @Test
    fun otherRegionsFollowTheirOwnTransferRules() {
        listOf(
            Rrsp to GroupRrsp,
            GroupRrsp to Rrsp,
            Rrsp to Rpp,
            Rpp to Rrsp,
            Dpsp to Rrsp,
            Dpsp to Rpp,
            Fhsa to Rrsp,
            Tfsa to Tfsa,
            AuSuper to AuSuperNonConcessional,
            AuSuperNonConcessional to AuSuper,
            Epf to Nps,
            Vpf to Epf,
            Vpf to Nps,
            Riester to Riester,
            OccupationalPension to PrivatePension,
            PrivatePension to OccupationalPension,
        ).forEach { (from, to) -> assertTrue(rollover(from, to), "${from.id} to ${to.id}") }
        listOf(Rrsp to Fhsa, Rrsp to Dpsp, Tfsa to Rrsp, Fhsa to Tfsa, Nps to Epf, Ppf to Nps, Riester to Ruerup, Rrsp to Ira)
            .forEach { (from, to) -> assertFalse(rollover(from, to), "${from.id} to ${to.id}") }
        assertEquals(MovementKind.OWN, kind(Fhsa, 800_000, Rrsp))
        assertEquals(MovementKind.WITHDRAWAL, kind(Rrsp, -800_000, Fhsa))
        assertEquals(MovementKind.ROLLOVER, kind(Rrsp, 800_000, Fhsa))
    }

    @Test
    fun moneyTakenOutWithAFeeDeductedIsAWithdrawal() {
        assertEquals(MovementKind.WITHDRAWAL, outgoing(Tfsa, "Cash", "after a 5 dollar fee"))
        assertEquals(MovementKind.WITHDRAWAL, outgoing(Tfsa, "Barclays", "less £10 fee"))
        assertEquals(MovementKind.WITHDRAWAL, outgoing(Tfsa, "Sale", "net of fees"))
        assertEquals(MovementKind.GROWTH, outgoing(Tfsa, "US withholding tax on distribution"))
        assertEquals(MovementKind.GROWTH, outgoing(Tfsa, "Distribution reinvestment"))
        assertEquals(MovementKind.GROWTH, outgoing(Tfsa, "Custody fees excluding trading fees"))
        assertEquals(MovementKind.GROWTH, outgoing(Tfsa, "Fees including platform fee"))
        listOf(
            "Market value change net of fees",
            "Dividend reinvestment net of fees",
            "Reinvested distribution after fees",
            "Interest less fees",
            "Management fee, after fee waiver",
            "Fee refund after fee review",
        ).forEach { assertEquals(MovementKind.GROWTH, outgoing(Tfsa, it), it) }
        listOf(
            "Wire out net of fees, fee $25",
            "Transfer to chequing net of fees (wire fee $15)",
            "EFT out net of fee - fee 1.50",
            "Transfer out less fee of $10, fee charged by bank",
            "Transfer to bank after fees and FX fee",
            "Transfer out after fees: fee waived",
        ).forEach { assertEquals(MovementKind.WITHDRAWAL, outgoing(Tfsa, it), it) }
        assertEquals(MovementKind.GROWTH, outgoing(Tfsa, "Vanguard", "Account service fee"))
        assertEquals(MovementKind.GROWTH, outgoing(Ira, "Distribution fee"))
        assertEquals(MovementKind.GROWTH, outgoing(Tfsa, "Platform fees"))
        assertEquals(MovementKind.GROWTH, outgoing(Tfsa, "Market revaluation"))
        assertEquals(
            MovementKind.GROWTH,
            RetirementContributions.kind(AccountMovement("2026-05-01", 30_000, "Fund distribution"), Ira, emptyMap()),
        )
        val years =
            RetirementContributions.byPlanYear(
                Tfsa,
                listOf(
                    AccountMovement("2026-05-01", -500_000, "Cash", "after a 5 dollar fee"),
                    AccountMovement("2026-06-01", -900, "Questrade", "Annual fee"),
                ),
                emptyMap(),
            )
        assertEquals(mapOf(2026 to YearMovements(growthMinor = -900, withdrawnMinor = 500_000)), years)
    }
}
