package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import kotlin.test.Test
import kotlin.test.assertEquals

class ReliefAtSourceTest {
    private fun kind(
        payee: String?,
        notes: String? = null,
        amountMinor: Long = 2_000,
    ) = RetirementContributions.kind(AccountMovement("2026-05-01", amountMinor, payee, notes), Sipp, emptyMap(), true)

    @Test
    fun yourNetPaymentGrossesUpByAQuarter() {
        assertEquals(10_000, UkPension.grossUp(8_000))
        assertEquals(8_000, UkPension.netCost(UkPension.grossUp(8_000)))
    }

    @Test
    fun onlyRealReliefCreditsReadAsRelief() {
        listOf("HMRC", "Tax relief", "Basic rate tax relief", "Basic-rate relief", "Tax reclaimed", "Government top-up")
            .forEach { assertEquals(MovementKind.RELIEF, kind(it), it) }
        assertEquals(MovementKind.RELIEF, kind(null, "Tax relief"))
        assertEquals(MovementKind.OWN, kind("Vanguard", "Relief at source"))
        assertEquals(MovementKind.OWN, kind("Vanguard", "Contribution, tax relief to follow"))
        assertEquals(MovementKind.OWN, kind("Payroll", "No tax relief"))
        assertEquals(MovementKind.EMPLOYER, kind("Employer contribution", "No tax relief"))
        assertEquals(MovementKind.WITHDRAWAL, kind("HMRC", amountMinor = -2_000))
        val fromCurrent = AccountMovement("2026-05-01", 2_000, notes = "HMRC", otherAccountId = "current")
        val linked = RetirementContributions.kind(fromCurrent, Sipp, emptyMap(), true)
        assertEquals(MovementKind.OWN, linked)
        assertEquals(MovementKind.OWN, RetirementContributions.kind(AccountMovement("2026-05-01", 2_000, "HMRC"), Sipp, emptyMap()))
    }

    @Test
    fun eachPlanHandlesReliefItsOwnWay() {
        assertEquals(ReliefAtSource.GROSS_UP, RetirementContributions.reliefAtSource(Sipp, setOf(Sipp.id, Isa.id)))
        assertEquals(ReliefAtSource.GROSS_UP, RetirementContributions.reliefAtSource(UkPension, setOf(Sipp.id)))
        assertEquals(ReliefAtSource.BY_PAYMENT_YEAR, RetirementContributions.reliefAtSource(UkPension, setOf(UkPension.id)))
        assertEquals(ReliefAtSource.NONE, RetirementContributions.reliefAtSource(UkPension, emptySet()))
        assertEquals(ReliefAtSource.NONE, RetirementContributions.reliefAtSource(Isa, setOf(Sipp.id, Isa.id)))
    }

    @Test
    fun aSippCountsEightyAsAHundredAndSkipsTheReliefCredit() {
        val movements =
            listOf(
                AccountMovement("2026-05-01", 8_000, otherAccountId = "current"),
                AccountMovement("2026-05-02", 5_000, "Employer contribution"),
                AccountMovement("2026-06-20", 2_000, "HMRC"),
            )
        val years = RetirementContributions.byPlanYear(Sipp, movements, emptyMap(), ReliefAtSource.GROSS_UP)
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 10_000, employerMinor = 5_000)), years)
    }

    @Test
    fun aSippNeverGrossesUpTransfersIn() {
        val movements =
            listOf(
                AccountMovement("2026-05-01", 5_000_000, "Pension transfer from Aviva"),
                AccountMovement("2026-05-02", 100_000, otherAccountId = "tfsa"),
                AccountMovement("2026-05-03", 8_000, "Monthly contribution"),
            )
        val years = RetirementContributions.byPlanYear(Sipp, movements, mapOf("tfsa" to setOf(Tfsa.id)), ReliefAtSource.GROSS_UP)
        assertEquals(5_110_000, years.getValue(2026).ownMinor)
    }

    @Test
    fun aWorkplaceReliefCreditCountsInTheYearOfThePaymentBeforeIt() {
        val movements =
            listOf(
                AccountMovement("2026-04-10", 2_500, "HMRC"),
                AccountMovement("2027-03-25", 13_000, "Payroll"),
                AccountMovement("2027-05-12", 2_000, "HMRC tax relief"),
            )
        val years = RetirementContributions.byPlanYear(UkPension, movements, emptyMap(), ReliefAtSource.BY_PAYMENT_YEAR)
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 17_500)), years)
    }

    @Test
    fun aSippAndAnIsaOnOneAccountGrossUpOnlyForTheSipp() {
        val profiles =
            listOf(
                RetirementProfile(Sipp.id, accountIds = listOf("shared")),
                RetirementProfile(Isa.id, accountIds = listOf("shared")),
            )
        val movements = mapOf("shared" to listOf(AccountMovement("2026-05-01", 8_000, otherAccountId = "current")))
        val planAccounts = RetirementContributions.linkedPlans(profiles)
        val sipp = RetirementContributions.acrossAccounts(Sipp, listOf("shared"), movements, planAccounts)
        val isa = RetirementContributions.acrossAccounts(Isa, listOf("shared"), movements, planAccounts)
        assertEquals(10_000, sipp.getValue(2026).ownMinor)
        assertEquals(8_000, isa.getValue(2026).ownMinor)
    }

    @Test
    fun aSippSharingAWorkplacePensionGrossesUpOnlyItsOwnPayments() {
        val profiles =
            listOf(
                RetirementProfile(UkPension.id, accountIds = listOf("work")),
                RetirementProfile(Sipp.id, accountIds = listOf("sipp")),
            )
        val movements =
            mapOf(
                "work" to listOf(AccountMovement("2026-05-01", 13_000, "Payroll")),
                "sipp" to
                    listOf(AccountMovement("2026-05-01", 8_000, otherAccountId = "current"), AccountMovement("2026-06-20", 2_000, "HMRC")),
            )
        val planAccounts = RetirementContributions.linkedPlans(profiles)
        val years = RetirementContributions.acrossAccounts(UkPension, listOf("work", "sipp"), movements, planAccounts)
        val room = RetirementRoom.forYear(UkPension, profiles.first(), 2026, years, 2026)
        assertEquals(23_000, room.yoursMinor)
        assertEquals(5_977_000, room.roomMinor)
    }
}
