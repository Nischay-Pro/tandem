package app.tandemforactual.data.regions

import app.tandemforactual.data.planning.AccountMovement
import app.tandemforactual.data.planning.MovementKind
import app.tandemforactual.data.planning.RetirementContributions
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.RetirementRoom
import app.tandemforactual.data.planning.UkAllowanceInputs
import app.tandemforactual.data.planning.UkPensionPayees
import app.tandemforactual.data.regions.india.retirement.ppf.Ppf
import app.tandemforactual.data.regions.uk.pension.UkStatePension
import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.uk.retirement.lisa.Lisa
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import app.tandemforactual.data.regions.us.retirement.k401.K401
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UkTaxYearTest {
    @Test
    fun ukTaxYearStartsOnSixthApril() {
        listOf(UkPension, Sipp, Isa, Lisa).forEach { plan ->
            assertEquals(6, plan.yearStartDay, plan.id)
            assertEquals(2025, plan.planYear("2026-03-31"), plan.id)
            assertEquals(2025, plan.planYear("2026-04-05"), plan.id)
            assertEquals(2026, plan.planYear("2026-04-06"), plan.id)
            assertEquals(2026, plan.planYear("2026-05-01"), plan.id)
            assertEquals(2026, plan.planYear("2027-04-05"), plan.id)
        }
        assertEquals(1, Ppf.yearStartDay)
        assertEquals(2026, Ppf.planYear("2026-04-01"))
        assertEquals(2026, K401.planYear("2026-01-01"))
    }

    @Test
    fun depositsOnFifthAprilCountTowardTheEndingTaxYear() {
        val totals =
            RetirementContributions.byPlanYear(
                Isa,
                listOf(AccountMovement("2026-04-05", 100_000, "Transfer"), AccountMovement("2026-04-06", 50_000, "Transfer")),
                emptyMap(),
            )
        assertEquals(100_000, totals.getValue(2025).ownMinor)
        assertEquals(50_000, totals.getValue(2026).ownMinor)
    }

    @Test
    fun statePensionRateSwitchesOnSixthApril() {
        assertEquals(25_070, UkStatePension.fullWeeklyIn(2027))
        assertEquals(24_130, UkStatePension.fullWeeklyIn(UkPension.planYear("2027-04-05")))
        assertEquals(25_070, UkStatePension.fullWeeklyIn(UkPension.planYear("2027-04-06")))
    }

    @Test
    fun lifetimeIsaPaymentsUseTheIsaAllowance() {
        assertTrue(Lisa.usesRoomOf(Isa.id))
        assertTrue(Sipp.usesRoomOf(UkPension.id))
        assertFalse(Isa.usesRoomOf(Lisa.id))
        val isa = RetirementContributions.byPlanYear(Isa, listOf(AccountMovement("2026-05-01", 1_500_000, "Transfer")), emptyMap())
        val lisa =
            RetirementContributions.byPlanYear(
                Isa,
                listOf(
                    AccountMovement("2026-05-01", 400_000, "Transfer"),
                    AccountMovement("2026-06-01", 100_000, "HMRC LISA bonus"),
                ),
                emptyMap(),
            )
        val room = RetirementRoom.forYear(Isa, RetirementProfile(Isa.id), 2026, RetirementRoom.merge(listOf(isa, lisa)), 2026)
        assertEquals(1_900_000, room.yoursMinor)
        assertEquals(100_000, room.roomMinor)
    }

    @Test
    fun lifetimeIsaShowsNoRoomOnceClosed() {
        val years = RetirementContributions.byPlanYear(Lisa, listOf(AccountMovement("2026-05-01", 100_000, "Transfer")), emptyMap())
        assertEquals(0, RetirementRoom.forYear(Lisa, RetirementProfile(Lisa.id, birthYear = 1976), 2026, years, 2026).roomMinor)
        assertEquals(0, RetirementRoom.forYear(Lisa, RetirementProfile(Lisa.id, birthYear = 2010), 2026, years, 2026).roomMinor)
        assertEquals(300_000, RetirementRoom.forYear(Lisa, RetirementProfile(Lisa.id, birthYear = 1977), 2026, years, 2026).roomMinor)
        assertEquals(300_000, RetirementRoom.forYear(Lisa, RetirementProfile(Lisa.id), 2026, years, 2026).roomMinor)
    }

    @Test
    fun aSippPaymentNamedTransferCountsWithItsReliefOnce() {
        fun kind(payee: String) = RetirementContributions.kind(AccountMovement("2026-05-01", 20_000, payee), Sipp, emptyMap())
        assertEquals(MovementKind.OWN, kind("HMRC tax relief"))
        assertEquals(MovementKind.GROWTH, kind("HMRC LISA bonus"))
        assertEquals(MovementKind.GROWTH, kind("Lifetime ISA bonus"))
        assertEquals(MovementKind.GROWTH, kind("HMRC bonus"))
        val profile =
            RetirementProfile(Sipp.id, accountIds = listOf("sipp"), ukAllowance = UkAllowanceInputs(2026, reliefPayeeIds = listOf("hmrc")))
        val movements =
            mapOf(
                "sipp" to
                    listOf(
                        AccountMovement("2026-05-01", 80_000, "Transfer"),
                        AccountMovement("2026-06-22", 20_000, "HMRC tax relief", payeeId = "hmrc"),
                    ),
            )
        val planAccounts = RetirementContributions.linkedPlans(listOf(profile))
        val payees = UkPensionPayees.of(listOf(profile), movements)
        val years = RetirementContributions.acrossAccounts(Sipp, profile.accountIds, movements, planAccounts, payees)
        val room = RetirementRoom.forYear(Sipp, profile, 2026, years, 2026)
        assertEquals(100_000, room.yoursMinor)
        assertEquals(5_900_000, room.roomMinor)
    }
}
